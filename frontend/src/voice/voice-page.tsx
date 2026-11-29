import { useEffect, useRef, useState } from 'react';
import { ArrowRight, Check, ChevronDown, CircleStop, ClipboardList, MessageCircle, Mic, Package, Pencil, RotateCcw, Send, Volume2, WifiOff } from 'lucide-react';
import { Link, useLocation } from 'react-router-dom';
import { api, ApiError, errorMessage } from '../api';
import { inr, normalizeCommand, upsertOperations } from '../format.mjs';
import { enqueue, removeJob } from '../offline';
import type { Queued } from '../offline';
import { useApp } from '../state';
import type { Operation, QueryAnswer, Selection, ShopObservation, Source, VoiceChoice, VoiceSession } from '../types';
import { Failure, kinds, Notice, PageTitle, Pill } from '../ui';
import { ActionCard, draftSummary } from './action-card';
import { demoCommand } from './samples';
import { useSpeak, useVoiceCapture } from './speech';

const confirmWords = new Set(['confirm all','confirm the changes','save all','save the changes','save these records',
  'அனைத்தையும் உறுதிசெய்','அனைத்தையும் சேமி','सभी की पुष्टि करें','सब सहेजो']);
const cancelWords = new Set(['cancel all','cancel everything','discard the drafts','அனைத்தையும் ரத்து செய்','सभी रद्द करें']);
const acknowledgments = new Set(['yes','okay','ok','sure','yeah','aama','seri','ஆம்','சரி','हाँ','हां','haan','ठीक है']);
type Message = {text:string; source?:Source; role:'user'|'assistant'; links?:QueryAnswer[]; choices?:VoiceChoice[]; draftIds?:string[]};

export function VoicePage() {
  const {shop,t,language,online,jobs,synced,inform,refresh,refreshQueue}=useApp();
  const location=useLocation();
  const [operations,setOperations]=useState<Operation[]>([]);
  const [activeSession,setActiveSession]=useState<string>();
  const [messages,setMessages]=useState<Message[]>([]);
  const [entry,setEntry]=useState('');
  const [voiceDraft,setVoiceDraft]=useState(false);
  const [unclearVoice,setUnclearVoice]=useState(false);
  const [reviewTranscript,setReviewTranscript]=useState(false);
  const [error,setError]=useState('');
  const [busy,setBusy]=useState(false);
  const [guided,setGuided]=useState(Boolean(location.state?.guided));
  const [externalAI,setExternalAI]=useState(false);
  const [localReady,setLocalReady]=useState(false);
  const [checking,setChecking]=useState(true);
  const [observation,setObservation]=useState<ShopObservation>();
  const transcriptField=useRef<HTMLTextAreaElement>(null);
  const log=useRef<HTMLDivElement>(null);
  const last=useRef<{text:string;source:Source;id:string;uncertain:boolean}>();
  const sent=useRef(new Set<string>());
  const submitted=useRef(new Set<string>());
  const inflight=useRef(false);
  const active=operations.filter(item=>item.session_id===activeSession);
  const other=operations.filter(item=>item.session_id!==activeSession);
  const queuedIds=new Set(jobs.flatMap(job=>job.kind==='confirm'&&!job.failed?job.operations.map(x=>x.id):[]));
  const reviewable=active.filter(item=>item.status==='pending'&&!queuedIds.has(item.id));
  const synth=useSpeak(language);

  function editTranscript(text:string, fromSpeech=false, uncertain=false) {
    setEntry(text);
    setVoiceDraft(fromSpeech);
    setUnclearVoice(uncertain);
    requestAnimationFrame(()=>transcriptField.current?.focus());
  }

  const capture=useVoiceCapture(language,(text,uncertain)=>{
    if(reviewTranscript||uncertain) editTranscript(text,true,uncertain);
    else void submit(text,'speech',uncertain);
  });

  function say(message:string) {
    if(capture.state==='listening'||capture.state==='transcribing') return;
    if(!synth.speak(message))inform(t('Speech playback is unavailable in this browser.'),'error');
  }

  const append=(message:Message)=>setMessages(current=>[...current.slice(-39),message]);
  const update=(incoming:Operation[])=>setOperations(current=>upsertOperations(current,incoming));

  function sessionChanged(session:VoiceSession, source:Source) {
    update(session.operations);
    if(session.operations.length) setActiveSession(session.operations[0].session_id);
    if(session.mode==='local-conversation') setLocalReady(true);
    const currentShop=session.queries.find(query=>query.shop)?.shop;
    if(currentShop) setObservation(currentShop);
    const drafts=session.operations.filter(item=>item.status==='pending');
    const draftReply=drafts.length&&!session.queries.length?[t('I drafted these changes for you. Check the details before saving.'),
      ...drafts.flatMap(item=>item.question?[item.question]:[])].join(' '):'';
    const response=[...session.queries.map(query=>query.text),draftReply,session.reply].filter(Boolean).join('\n\n')
      || t('I didn’t find a clear shop update. What would you like help with?');
    const reply=session.warnings.length&&drafts.length
      ? response+' '+t('Part of your message is still unclear. Only the details shown are in the draft.')
      : response;
    append({text:reply,role:'assistant',links:session.queries.filter(item=>item.type==='plan'&&item.budget),
      choices:session.queries.flatMap(item=>item.choices??[]),draftIds:drafts.map(item=>item.id)});
    if(source==='speech'&&synth.supported) synth.speak(drafts.length&&!session.queries.length
      ? drafts.map(item=>[t(kinds[item.kind]),draftSummary(item.data,t),item.question].filter(Boolean).join('. ')).join('. ')
      : reply);
  }

  useEffect(()=>{
    if(log.current) log.current.scrollTop=log.current.scrollHeight;
  },[messages,busy]);

  useEffect(()=>{
    for(const result of synced) {
      if(sent.current.has(result.job.id)||result.job.scope!==shop?.queue_scope) continue;
      sent.current.add(result.job.id);
      if(result.session&&result.job.kind==='interpret') {
        if(!submitted.current.has(result.job.id)) append({text:result.job.transcript,role:'user',source:result.job.source});
        sessionChanged(result.session,'typed');
      }
      if(result.operations) update(result.operations);
    }
  },[synced,shop?.queue_scope]);

  useEffect(()=>{
    if(!online||!shop) {setChecking(false);return;}
    let mounted=true;
    setChecking(true);
    const loadCapabilities=()=>api<{conversation:boolean}>('/voice/capabilities','GET',undefined,shop.queue_scope,4000)
      .then(info=>{if(mounted)setLocalReady(info.conversation);})
      .catch(()=>{if(mounted)setLocalReady(false);})
      .finally(()=>{if(mounted)setChecking(false);});
    void loadCapabilities();
    const timer=window.setInterval(loadCapabilities,30000);
    void api<Operation[]>('/voice/pending','GET',undefined,shop.queue_scope).then(items=>{
      if(!mounted||!items.length)return;
      setOperations(current=>upsertOperations(items,current));
    }).catch(()=>undefined);
    return ()=>{mounted=false;window.clearInterval(timer);};
  },[online,shop?.queue_scope]);

  function clearEntry() {
    setEntry('');
    setVoiceDraft(false);
    setUnclearVoice(false);
  }

  async function submit(raw:string,source:Source='typed',uncertain=false,retryId?:string) {
    const text=raw.trim().slice(0,3000), command=normalizeCommand(text);
    if(!text||inflight.current||!shop) return;
    if(reviewable.length&&!reviewable.some(item=>item.missing.length)&&acknowledgments.has(command)) {
      append({text,role:'user',source});clearEntry();
      const reply=t('When you’re ready to save these drafts, tap Confirm.');
      append({text:reply,role:'assistant'});
      if(source==='speech') synth.speak(reply);
      return;
    }
    if(!uncertain&&reviewable.length&&(confirmWords.has(command)||cancelWords.has(command))) {
      if(confirmWords.has(command)&&reviewable.some(item=>item.missing.length)) {
        append({text:t('Please finish the missing details before saving.'),role:'assistant'});
      } else {
        append({text,role:'user',source});clearEntry();
        await finalize(reviewable,confirmWords.has(command)?'confirm':'cancel',source==='speech');
      }
      return;
    }
    capture.abort();synth.stop();setError('');clearEntry();setBusy(true);inflight.current=true;
    const id=retryId||crypto.randomUUID();
    submitted.current.add(id);
    last.current={text,source,id,uncertain};
    const relevant=reviewable.find(item=>item.missing.length)?.session_id||reviewable[0]?.session_id;
    const allowExternal=source==='typed'&&online&&externalAI&&Boolean(shop.enhanced_ai)&&!relevant;
    setExternalAI(false);
    const job:Queued={kind:'interpret',id,scope:shop.queue_scope,transcript:text,source,language,uncertain,created:Date.now(),session_id:relevant};
    if(!retryId) append({text,source,role:'user'});
    try {
      if(!navigator.onLine) {
        await enqueue(job);await refreshQueue();inform(t('Queued offline'));return;
      }
      const history=messages.filter(item=>item.source!=='demo').slice(-6).map(item=>({role:item.role,text:item.text.slice(0,700)}));
      const result=await api<VoiceSession>('/voice/interpret','POST',{
        request_id:id,transcript:text,language,source,uncertain,session_id:relevant,
        allow_external_ai:allowExternal,converse:source!=='demo',history,
      },shop.queue_scope,66000);
      sessionChanged(result,source);
    } catch(reason) {
      if (!navigator.onLine) {
        try {await enqueue(job);await refreshQueue();inform(t('Queued offline'));return;}
        catch(storageError){setError(errorMessage(storageError));}
      } else setError(errorMessage(reason));
    } finally {inflight.current=false;setBusy(false);}
  }

  async function save(operation:Operation,values:Record<string,unknown>) {
    if(inflight.current) return;
    inflight.current=true;setBusy(true);setError('');
    try {
      const result=await api<Operation>('/voice/operations/'+operation.id,'PATCH',{version:operation.version,...values});
      update([result]);
    } catch(reason){setError(errorMessage(reason));throw reason;}
    finally {setBusy(false);inflight.current=false;}
  }

  async function finalize(items:Operation[],action:'confirm'|'cancel',speak=false) {
    if(!items.length||inflight.current||!shop) return;
    const selections:Selection[]=items.map(({id,version})=>({id,version}));
    setBusy(true);inflight.current=true;setError('');
    const job:Queued={kind:'confirm',id:crypto.randomUUID(),scope:shop.queue_scope,operations:selections,created:Date.now()};
    const queue=async()=>{await enqueue(job);await refreshQueue();inform(t('Queued offline'));};
    try {
      if(!navigator.onLine&&action==='confirm') {await queue();return;}
      const result=await api<{operations:Operation[];shop?:ShopObservation|null}>('/voice/'+action,'POST',{operations:selections},shop.queue_scope);
      if(result.operations.some(item=>item.kind==='undo'&&item.status==='confirmed')) {
        const targets=new Set(result.operations.map(item=>item.result?.reversed_operation));
        setOperations(current=>current.map(item=>targets.has(item.id)?{...item,status:'reversed'}:item));
      }
      update(result.operations);refresh();
      if(result.shop) setObservation(result.shop);
      const demand=result.operations.find(item=>item.kind==='demand'&&item.result?.estimated_revenue!=null);
      const price=result.operations.find(item=>item.kind==='price_update'&&typeof item.result?.price==='number');
      const message=action==='cancel'?t('No changes have been saved.'):price
        ? t('Selling price saved for {product}: {price}.').replace('{product}',String(price.result?.product??price.data.product_name)).replace('{price}',inr(Number(price.result?.price)))
        : demand
        ? [t('Saved'),t('Estimated missed revenue')+' '+inr(demand.result?.estimated_revenue),t('Estimated missed gross profit')+' '+inr(demand.result?.estimated_profit)].join('. ')
        : t('Saved')+'. '+result.operations.map(item=>t(kinds[item.kind])).join(', ')+'.';
      append({text:message,role:'assistant'});
      inform(t(action==='cancel'?'Cancelled':'Saved'));
      if(speak&&synth.supported)say(message);
    } catch(reason) {
      if(action==='confirm'&&!navigator.onLine&&!(reason instanceof ApiError)) {
        try {await queue();return;}catch(storageError){setError(errorMessage(storageError));}
      } else setError(errorMessage(reason));
    } finally {setBusy(false);inflight.current=false;}
  }

  const listening=capture.state==='listening';
  const transcribing=capture.state==='transcribing';
  const micLabel=t(listening?'Stop listening':'Tap to speak');
  const latestUser=messages.map(message=>message.role).lastIndexOf('user');
  const examples=[t('Do I still have milk on the shelf?'),t('How can I waste less stock?')];
  const cards=(items:Operation[])=>items.map(operation=><ActionCard key={operation.id} operation={operation} detailed
    busy={busy||queuedIds.has(operation.id)} onSave={save} onConfirm={item=>void finalize([item],'confirm')}
    onCancel={item=>void finalize([item],'cancel')} onSpeak={say}/>);

  return <div className="voice-room">
    <PageTitle title={t('Voice Studio')} description={t('Ask a question or tell me what happened at your shop.')}>
      <button className="btn btn-outline" onClick={()=>setGuided(value=>!value)} aria-expanded={guided}>{t('Guided demo')}<ChevronDown size={16}/></button>
    </PageTitle>
    {guided&&<section className="guide-strip"><div><strong>{t('Guided demo')}</strong><p>{t('Try the example with milk, customer credit and a reminder.')}</p></div>
      <button className="btn btn-primary" disabled={busy} onClick={()=>void submit(demoCommand,'demo')}>{t('Use demo text')}</button></section>}
    <div className="voice-workspace"><section className="panel voice-chat" aria-labelledby="conversation-heading">
      <header className="chat-head"><div><span className="chat-symbol"><MessageCircle size={19}/></span><h2 id="conversation-heading">{t('Conversation')}</h2></div>
        <Pill color={online&&localReady?'green':'neutral'}>{t(!online?'Offline':checking?'Checking AI…':localReady?'Local AI ready':'Basic shop help')}</Pill></header>
      <div className="chat-log" ref={log} role="log" aria-label={t('Conversation messages')}>
        {messages.length===0?<div className="chat-welcome"><h3>{t('What’s happening at your shop?')}</h3>
          <p>{t('Speak as you would to a person, or type a message. You decide what gets saved.')}</p>
          {!shop?.quick_voice&&<div className="chat-examples">{examples.map(sample=>
            <button className="btn btn-outline" key={sample} type="button" onClick={()=>editTranscript(sample)}>{sample}</button>)}</div>}
        </div>:messages.map((message,index)=><div className={'chat-turn chat-'+message.role} key={index}>
          <div className="chat-turn-label"><strong>{message.role==='assistant'?'KadaiMind':t(message.source==='demo'?'Demo input':'You')}</strong>
            {message.source==='speech'&&<span>{t('Speech transcript')}</span>}</div>
          <p>{message.text}</p>
          <div className="chat-turn-actions">{message.role==='assistant'?
            <button type="button" className="chat-text-button" onClick={()=>say(message.text)} disabled={listening||transcribing}><Volume2 size={15} aria-hidden="true"/>{t('Read aloud')}</button>:
            index===latestUser&&message.source!=='demo'&&
            <button type="button" className="chat-text-button" onClick={()=>editTranscript(message.text,message.source==='speech')}><Pencil size={14} aria-hidden="true"/>{t('Edit message')}</button>}
            {message.links?.map(answer=><Link key={answer.text} className="text-link" to={'/app/planner?budget='+answer.budget+
              (answer.product_id&&answer.quantity!=null?'&product='+answer.product_id+'&quantity='+answer.quantity:'')}>{t('Open purchase planner')}</Link>)}
            {message.draftIds?.some(id=>operations.some(item=>item.id===id&&item.status==='pending'))&&
              <a className="chat-text-button" href="#voice-review"><ClipboardList size={15}/>{t('Review draft')}<ArrowRight size={13}/></a>}
          </div>
          {!!message.choices?.length&&index===messages.length-1&&<div className="chat-choices">{message.choices.map(choice=>
            <button className="btn btn-outline" key={choice.transcript} type="button" disabled={busy} onClick={()=>void submit(choice.transcript)}>{t(choice.label)}<ArrowRight size={15}/></button>)}</div>}
        </div>)}
        {busy&&<p className="chat-working" role="status"><span aria-hidden="true"/>{t('Working on your message…')}</p>}
      </div>
      <form className="chat-compose" onSubmit={event=>{event.preventDefault();void submit(entry,voiceDraft?'speech':'typed',unclearVoice);}}>
        {(listening||transcribing)&&<div className="chat-live" role="status">
          <div className="audio-wave" aria-hidden="true">{capture.levels.slice(-12).map((level,index)=><i key={index} style={{height:3+level*22}}/>)}</div>
          <span>{capture.text||t(listening?'Listening':'Transcribing')}</span>
        </div>}
        {voiceDraft&&<p className="chat-transcript-note">{t(unclearVoice?'Check any numbers in the transcript before sending.':'This is what I heard. Edit any words before sending.')}</p>}
        <label className="sr-only" htmlFor="voice-entry">{t('Type a message')}</label>
        <div className="chat-input-row">
          <textarea ref={transcriptField} id="voice-entry" rows={2} autoComplete="off" maxLength={3000} value={entry}
            onChange={event=>{setEntry(event.target.value);setUnclearVoice(false);}} placeholder={t('Type a message')} />
          <button className={'chat-mic '+(listening?'is-listening':'')} type="button" disabled={busy||transcribing||!online}
            onClick={()=>{if(listening)capture.stop();else{setError('');synth.stop();void capture.start();}}} aria-label={micLabel} title={micLabel}>
            {listening?<CircleStop size={21}/>:<Mic size={21}/>}<span>{t(listening?'Stop':'Speak')}</span>
          </button>
          <button className="btn btn-primary chat-send" disabled={busy||listening||transcribing||!entry.trim()} type="submit"><Send size={17}/>{t('Send')}</button>
        </div>
        <div className="chat-options">
          <label className="check-label"><input type="checkbox" checked={reviewTranscript} onChange={event=>setReviewTranscript(event.target.checked)}/>{t('Review words before sending')}</label>
          {synth.speaking&&<button className="btn btn-small btn-outline" type="button" onClick={synth.stop}><CircleStop size={16}/>{t('Stop speaking')}</button>}
          <button className="chat-text-button" type="button" disabled={busy||!online} onClick={()=>void submit('Undo my last transaction')}><RotateCcw size={15}/>{t('Undo last')}</button>
        </div>
        {shop?.enhanced_ai&&online&&!localReady&&!reviewable.length&&<label className="check-label"><input type="checkbox" checked={externalAI}
          onChange={event=>setExternalAI(event.target.checked)}/>{t('Allow an external AI service to read this typed command if needed')}</label>}
      </form>
    </section>
    <aside className="voice-context panel" aria-labelledby="shop-record-heading">
      <div className="voice-context-head"><span className="chat-symbol"><Package size={20}/></span><h2 id="shop-record-heading">{t('Shop records')}</h2></div>
      {observation?<div className="voice-context-body" key={observation.product_id}>
        <h3>{observation.product}</h3>
        <dl>
          <div><dt>{t('Available to sell')}</dt><dd>{observation.available}</dd></div>
          <div><dt>{t('Selling price')}</dt><dd>{inr(observation.price)}</dd></div>
          {observation.requested!=null&&<div><dt>{t('Requested units')}</dt><dd>{observation.requested}</dd></div>}
          {observation.shortfall!=null&&<div><dt>{t('Units short')}</dt><dd>{observation.shortfall}</dd></div>}
        </dl>
        <Link className="text-link" to="/app/inventory">{t('Open inventory')}<ArrowRight size={15}/></Link>
      </div>:<p>{t('Ask about a product to see its current stock and selling price here.')}</p>}
      {!!reviewable.length&&<a className="voice-review-state" href="#voice-review"><ClipboardList size={17}/>{t('Review actions')} <strong>{reviewable.length}</strong><ArrowRight size={15}/></a>}
    </aside></div>
    {!online&&<Notice tone="warn"><WifiOff size={17}/> {t('Offline')}. {t('Messages can wait until you’re back online.')}</Notice>}
    {capture.fault&&<Failure message={capture.fault} retry={capture.supported&&online?()=>void capture.start():undefined}/>}
    {error&&<Failure message={error} retry={last.current?()=>{const item=last.current;if(item)void submit(item.text,item.source,item.uncertain,item.id);}:undefined}/>}
    {!!jobs.length&&<section className="panel queue-panel"><h2>{t('Queued offline')}</h2>{jobs.map(job=><div className="queue-row" key={job.id}>
      <span>{job.kind==='interpret'?job.transcript:t('Confirm action')}{job.failed&&<small>{job.failed}</small>}</span>
      <button className="btn btn-small btn-outline" onClick={()=>void removeJob(job.id).then(refreshQueue).catch(reason=>inform(errorMessage(reason),'error'))}>{t('Cancel queued action')}</button>
    </div>)}</section>}
    {!!active.length&&<section className="review-section" id="voice-review"><div className="review-heading">
      <div><ClipboardList size={21}/><h2>{t('Review actions')}</h2></div>
      {!!reviewable.length&&<div className="review-buttons">
        <button className="btn btn-outline" disabled={busy||!online} onClick={()=>void finalize(reviewable,'cancel')}>{t('Cancel all')}</button>
        <button className="btn btn-primary" disabled={busy||reviewable.some(item=>item.missing.length>0)}
          onClick={()=>void finalize(reviewable,'confirm')}><Check size={17}/>{t('Confirm all')}</button>
      </div>}
    </div><div className="action-grid">{cards(active)}</div></section>}
    {!!other.length&&<details className="panel voice-older"><summary>{t('Earlier drafts and activity')} ({other.length})</summary>
      <div className="action-grid">{cards(other)}</div></details>}
  </div>;
}
