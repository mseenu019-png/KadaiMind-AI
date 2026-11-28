import { useEffect, useRef, useState } from 'react';
import { AudioLines, Check, ChevronDown, CircleStop, ClipboardList, Keyboard, Mic, Radio, RotateCcw, Send, Sparkles, Volume2, WifiOff } from 'lucide-react';
import { Link, useLocation } from 'react-router-dom';
import { api, ApiError, errorMessage } from '../api';
import { inr, normalizeCommand, upsertOperations } from '../format.mjs';
import { descriptions, localize } from '../i18n';
import { enqueue, removeJob } from '../offline';
import type { Queued } from '../offline';
import { useApp } from '../state';
import type { Operation, QueryAnswer, Selection, Source, VoiceSession } from '../types';
import { Failure, kinds, LanguageSelect, Notice, PageTitle, Pill } from '../ui';
import { ActionCard, draftSummary } from './action-card';
import { demoCommand, sampleCommands } from './samples';
import { useSpeak, useVoiceCapture } from './speech';

const confirmWords=new Set(['yes','confirm','confirm all','save','save all','approve','okay confirm','seri','aama','ஆம்','உறுதி','சரி','हाँ','हां','पुष्टि','theek hai','haan']);
const cancelWords=new Set(['cancel','cancel all','cancel everything','discard','vendam','வேண்டாம்','ரத்து','रद्द','रद्द करो','cancel karo']);
type Phase = 'Ready'|'Interpreting'|'Clarifying'|'Reviewing'|'Confirming'|'Executing'|'Responding'|'Error';
type Message = {text:string; source?:Source; role: 'owner'|'assistant'};

export function VoicePage() {
  const app=useApp();
  const {shop,t,language,online,jobs,synced,inform,refresh,refreshQueue,preferences}=app;
  const location=useLocation();
  const [operations,setOperations]=useState<Operation[]>([]);
  const [messages,setMessages]=useState<Message[]>([]);
  const [answers,setAnswers]=useState<QueryAnswer[]>([]);
  const [entry,setEntry]=useState('');
  const [error,setError]=useState('');
  const [phase,setPhase]=useState<Phase>('Ready');
  const [busy,setBusy]=useState(false);
  const [guided,setGuided]=useState(Boolean(location.state?.guided));
  const [externalAI,setExternalAI]=useState(false);
  const [mode,setMode]=useState('deterministic');
  const [history,setHistory]=useState(false);
  const last=useRef<{text:string;source:Source;uncertain:boolean;id:string}>();
  const sent=useRef(new Set<string>());
  const inflight=useRef(false);
  const pending=operations.filter(item=>item.status==='pending');
  const selectedJobs=new Set(jobs.filter(job=>job.kind==='confirm' && !job.failed).flatMap(job=>job.kind==='confirm'?job.operations.map(x=>x.id):[]));
  const reviewable=pending.filter(item=>!selectedJobs.has(item.id));
  const synth=useSpeak(language);
  const capture=useVoiceCapture(language,(text,uncertain)=>void submit(text,'speech',uncertain));
  const say=(message:string)=>{capture.abort();if(!synth.speak(message))inform('Speech playback is unavailable in this browser.','error');};
  const append=(message:Message)=>setMessages(current=>[...current.slice(-39),message]);
  const update=(incoming:Operation[])=>setOperations(current=>upsertOperations(current,incoming));
  const readback=(incoming:Operation[])=>incoming.filter(op=>op.status==='pending').map(op=>
    [t(kinds[op.kind]), draftSummary(op.data,t), op.question || ''].filter(Boolean).join('. ')).join('. ');
  const sessionChanged=(session:VoiceSession, source:Source)=>{
    setMode(session.mode);
    update(session.operations);
    if(session.queries.length) setAnswers(session.queries);
    const needs=session.operations.some(item=>item.status==='pending'&&item.missing.length);
    const response=[...session.queries.map(query=>query.text),readback(session.operations)].join(' ').trim();
    if(response) append({text:response,role:'assistant'});
    if(!session.operations.length && !session.queries.length) {
      setError(t('No actions recognised. Try one of the suggested commands.'));setPhase('Error');
    } else {
      if (session.warnings.length) setError('Part of the command was unclear. Review the actions that were understood.');
      setPhase(needs?'Clarifying':session.operations.some(item=>item.status==='pending')?'Reviewing':'Responding');
      if (session.operations.length && matchMedia('(max-width: 620px)').matches) {
        requestAnimationFrame(()=>document.getElementById('voice-review')?.scrollIntoView({block:'start'}));
      }
      if(source==='speech'&&response&&synth.supported) say(response);
    }
  };

  useEffect(()=>{
    for(const result of synced) {
      if(sent.current.has(result.job.id) || result.job.scope!==shop?.queue_scope) continue;
      sent.current.add(result.job.id);
      if(result.session) {
        if (result.job.kind==='interpret') append({text:result.job.transcript,role:'owner',source:result.job.source});
        sessionChanged(result.session,result.session.source==='speech'?'typed':result.session.source);
      }
      if(result.operations) { update(result.operations);setPhase('Responding'); }
    }
  },[synced,shop?.queue_scope]);

  useEffect(()=>{
    if(!online || !shop) return;
    let active=true;
    void api<Operation[]>('/voice/pending','GET',undefined,shop.queue_scope).then(items=>{
      if(!active||!items.length)return;
      setOperations(current=>upsertOperations(items,current));
      setPhase(items.some(item=>item.missing.length)?'Clarifying':'Reviewing');
    }).catch(()=>undefined);
    return ()=>{active=false;};
  },[online,shop?.queue_scope]);

  const hasClarification=pending.some(item=>item.missing.length>0);
  useEffect(()=>{
    if(phase!=='Responding'||synth.speaking)return;
    const timer=window.setTimeout(()=>setPhase(hasClarification?'Clarifying':pending.length?'Reviewing':'Ready'),2700);
    return ()=>window.clearTimeout(timer);
  },[phase,synth.speaking,hasClarification,pending.length]);

  async function submit(raw:string,source:Source='typed',uncertain=false,retryId?:string) {
    const text=raw.trim(), command=normalizeCommand(text);
    if(!text || inflight.current || !shop) return;
    const clarifyOne=reviewable.some(item=>item.data.customers&&item.missing.includes('quantity'));
    if(confirmWords.has(command) && !clarifyOne && reviewable.length && !uncertain) {
      if(reviewable.some(item=>item.missing.length)) {
        setError('Complete the missing details before confirming.');setPhase('Clarifying');
      } else {
        append({text,role:'owner',source});setEntry('');await finalize(reviewable,'confirm',source==='speech');
      }
      return;
    }
    if(cancelWords.has(command)&&reviewable.length) {
      append({text,role:'owner',source});setEntry('');await finalize(reviewable,'cancel',source==='speech');return;
    }
    capture.abort();synth.stop();setError('');setEntry('');setBusy(true);inflight.current=true;
    setPhase('Interpreting');
    const id=retryId||crypto.randomUUID();
    last.current={text,source,uncertain,id};
    const relevant=reviewable.find(item=>item.missing.length)?.session_id || reviewable.at(-1)?.session_id;
    const allowExternal=source==='typed' && online && externalAI && Boolean(shop.enhanced_ai) && !relevant;
    setExternalAI(false);
    const job: Queued={kind:'interpret',id,scope:shop.queue_scope, transcript:text, source,language,uncertain,created:Date.now(),session_id:relevant};
    if(!retryId) append({text,source,role:'owner'});
    try {
      if(!navigator.onLine) {
        await enqueue(job);await refreshQueue();inform(t('Queued offline'));setPhase('Ready');return;
      }
      const result=await api<VoiceSession>('/voice/interpret','POST',{request_id:id,transcript:text,language,source,uncertain,session_id:relevant,allow_external_ai:allowExternal}, shop.queue_scope);
      sessionChanged(result,source);
    } catch(reason) {
      if (!navigator.onLine) {
        try {await enqueue(job);await refreshQueue();inform(t('Queued offline'));setPhase('Ready');return;}
        catch(storageError){setError(errorMessage(storageError));}
      } else setError(errorMessage(reason));
      setPhase('Error');
    } finally { inflight.current=false;setBusy(false); }
  }

  async function save(operation:Operation,values:Record<string,unknown>) {
    if (inflight.current) return;
    inflight.current=true;setBusy(true);setError('');
    try {
      const result=await api<Operation>('/voice/operations/'+operation.id,'PATCH',{version:operation.version,...values});
      update([result]);setPhase(result.missing.length?'Clarifying':'Reviewing');
    } catch(reason){setError(errorMessage(reason));throw reason;}
    finally{setBusy(false);inflight.current=false;}
  }

  async function finalize(items:Operation[],action:'confirm'|'cancel',speak=false) {
    if (!items.length || inflight.current || !shop) return;
    const selections:Selection[]=items.map(({id,version})=>({id,version}));
    setBusy(true);inflight.current=true;setError('');setPhase(action==='confirm'?'Confirming':'Executing');
    const job:Queued={kind:'confirm',id:crypto.randomUUID(),scope:shop.queue_scope,operations:selections,created:Date.now()};
    const queue=async()=>{await enqueue(job);await refreshQueue();inform(t('Queued offline'));setPhase('Ready');};
    try {
      if (!navigator.onLine && action==='confirm') { await queue();return; }
      setPhase('Executing');
      const result=await api<{operations:Operation[]}>('/voice/'+action,'POST',{operations:selections},shop.queue_scope);
      if(result.operations.some(item=>item.kind==='undo'&&item.status==='confirmed')) {
        const targets=new Set(result.operations.map(item=>item.result?.reversed_operation));
        setOperations(current=>current.map(item=>targets.has(item.id)?{...item,status:'reversed'}:item));
      }
      update(result.operations);refresh();
      const milk=result.operations.find(item=>item.kind==='demand'&&item.result?.estimated_revenue!=null);
      const message=action==='cancel'?t('No changes have been saved.'):milk
        ? [t('Saved'),t('Estimated missed revenue')+' '+inr(milk.result?.estimated_revenue),t('Estimated missed gross profit')+' '+inr(milk.result?.estimated_profit),t('Open purchase planner')].join('. ')
        : t('Saved')+'. '+result.operations.map(item=>t(kinds[item.kind])).join(', ')+'.';
      append({text:message,role:'assistant'});inform(t(action==='cancel'?'Cancelled':'Saved'));setPhase('Responding');
      if(speak&&synth.supported)say(message);
    } catch(reason){
      if(action==='confirm'&&!navigator.onLine && !(reason instanceof ApiError)) {
        try {await queue();return;}catch(storageError){setError(errorMessage(storageError));}
      } else setError(errorMessage(reason));
      setPhase('Error');
    } finally {setBusy(false);inflight.current=false;}
  }

  const micActive=capture.state==='listening';
  const displayState=!online?'Offline':micActive?'Listening':capture.state==='transcribing'?'Transcribing':synth.speaking?'Speaking':capture.state==='error'?'Error':phase;
  const technique=localize(language,['Speak naturally, then tap again to stop.','இயல்பாகப் பேசுங்கள். நிறுத்த மீண்டும் தொடுங்கள்.','सामान्य तरीके से बोलें। रोकने के लिए फिर दबाएँ।']);
  const setup=localize(language,['Try the mixed-language milk, credit, and purchase reminder example.','பால், கடன் மற்றும் கொள்முதலுக்கான கலப்பு மொழி உதாரணத்தை முயலுங்கள்.','दूध, उधार और खरीद रिमाइंडर वाला मिली-जुली भाषा का उदाहरण आज़माएँ।']);
  return <>
    <PageTitle title={t('Voice Studio')} description={localize(language,descriptions.voice)}>
      <button className="btn btn-outline" onClick={()=>setGuided(value=>!value)} aria-expanded={guided}><Sparkles size={17}/>{t('Guided demo')}<ChevronDown size={15}/></button>
    </PageTitle>
    {guided && <section className="guide-strip"><span className="section-icon"><Sparkles size={20}/></span><div><strong>{t('Guided demo')}</strong><p>{setup}</p></div>
      <button className="btn btn-primary" disabled={busy} onClick={()=>void submit(demoCommand,'demo')}>{t('Use demo text')}</button></section>}
    <div className={'voice-grid '+(shop?.quick_voice?'quick-voice':'')}>
      <section className="voice-console">
        <div className="voice-console-head"><span><AudioLines size={18}/> KadaiMind AI</span><span role="status"><Pill color={micActive?'amber':'green'}><Radio size={13}/>{t(displayState)}</Pill></span></div>
        <div className="mic-center"><div className={'mic-orbit '+(micActive?'is-listening':'')}>
          <button className="mic-button" type="button" disabled={busy||capture.state==='transcribing'||!online} onClick={()=>{if(micActive)capture.stop();else{setError('');synth.stop();void capture.start();}}}
            aria-label={t(micActive?'Stop listening':'Tap to speak')}>{micActive?<CircleStop size={39}/>:<Mic size={42}/>}</button>
        </div>
        <h2>{t(micActive?'Listening':'Tap to speak')}</h2>
        <p>{micActive?(capture.text||technique):capture.state==='transcribing'?t('Transcribing'):technique}</p>
        <div className="audio-wave" aria-label={micActive?'Microphone activity':'Microphone idle'}>{(micActive&&capture.levels.length?capture.levels:new Array<number>(29).fill(0)).map((level,index)=><i key={index} style={{height:micActive?3+level*41:3}}/>)}</div></div>
        <div className="voice-console-foot"><span>{t('Microphone')} · {t(capture.permission==='granted'?'Granted':capture.permission==='denied'?'Blocked':'Browser permission')}</span><span>{t(mode==='enhanced-read-only'?'Enhanced AI · read-only':'Deterministic · keyless')}</span></div>
      </section>
      <section className="panel input-console">
        <div className="panel-head"><div><h2>{t('Type a command')}</h2><p>{t('Your browser can use typed commands.')}</p></div><Keyboard size={22}/></div>
        <form onSubmit={event=>{event.preventDefault();void submit(entry);}}>
          <label className="sr-only" htmlFor="voice-entry">{t('Type a command')}</label>
          <textarea id="voice-entry" rows={3} autoComplete="off" maxLength={3000} value={entry} onChange={event=>setEntry(event.target.value)} placeholder={sampleCommands[language][0]}/>
          {shop?.enhanced_ai&&online&&!pending.length&&<label className="check-label"><input type="checkbox" checked={externalAI} onChange={event=>setExternalAI(event.target.checked)}/>{t('Allow an external AI service to read this typed command if needed')}</label>}
          <div className="voice-form-controls"><LanguageSelect value={language} label={t('Language')} onChange={value=>void preferences({language:value}).catch(reason=>inform(errorMessage(reason),'error'))}/>
            <button className="btn btn-primary" disabled={busy||!entry.trim()} type="submit"><Send size={17}/>{t('Send')}</button></div>
        </form>
        {!shop?.quick_voice && <div className="command-samples"><h3>{t('Suggested commands')}</h3>
          {sampleCommands[language].slice(0,3).map(sample=><button type="button" key={sample} onClick={()=>setEntry(sample)}>{sample}</button>)}</div>}
        <div className="voice-secondary"><button className="btn btn-small btn-outline" type="button" disabled={busy||!online} onClick={()=>void submit('Undo my last transaction')}><RotateCcw size={16}/>{t('Undo last')}</button>
          {synth.speaking&&<button className="btn btn-small btn-outline" type="button" onClick={synth.stop}><CircleStop size={16}/>{t('Stop speaking')}</button>}
        </div>
      </section>
    </div>
    {!online && <Notice tone="warn"><WifiOff size={17}/> {t('Offline')}. Typed drafts and approved actions can wait for reconnection.</Notice>}
    {capture.fault && <Failure message={capture.fault} retry={capture.supported&&online?()=>void capture.start():undefined}/>}
    {error && <Failure message={error} retry={phase==='Error'&&last.current&&!pending.length?()=>{const item=last.current;if(item)void submit(item.text,item.source,item.uncertain,item.id);}:undefined}/>}
    {!!jobs.length&&<section className="panel queue-panel"><h2>{t('Queued offline')}</h2>{jobs.map(job=><div className="queue-row" key={job.id}><span>{job.kind==='interpret'?job.transcript:t('Confirm action')}{job.failed&&<small>{job.failed}</small>}</span>
      <button className="btn btn-small btn-outline" onClick={()=>void removeJob(job.id).then(refreshQueue).catch(reason=>inform(errorMessage(reason),'error'))}>{t('Cancel queued action')}</button></div>)}</section>}
    {!!answers.length && <div className="answer-stack">{answers.map((answer,index)=><section key={index} className="panel answer"><span className="section-icon"><Sparkles size={19}/></span><p>{answer.text}</p>
      <button className="icon-btn" onClick={()=>say(answer.text)} aria-label={t('Read aloud')}><Volume2 size={19}/></button>
      {answer.type==='plan'&&answer.budget&&<Link to={'/app/planner?budget='+answer.budget+(answer.product_id&&answer.quantity!=null?'&product='+answer.product_id+'&quantity='+answer.quantity:'')} className="btn btn-small btn-outline">{t('Open purchase planner')}</Link>}</section>)}</div>}
    {!!operations.length && <section className="review-section" id="voice-review"><div className="review-heading"><div><ClipboardList size={23}/><h2>{t('Review actions')}</h2><Pill>{pending.length}</Pill></div>
      {!!reviewable.length&&<div className="review-buttons"><button className="btn btn-outline" disabled={busy||!online} onClick={()=>void finalize(reviewable,'cancel')}>{t('Cancel all')}</button><button className="btn btn-primary" disabled={busy||reviewable.some(item=>item.missing.length>0)} onClick={()=>void finalize(reviewable,'confirm')}><Check size={17}/>{t('Confirm all')}</button></div>}</div>
      <div className="action-grid">{operations.map(operation=><ActionCard key={operation.id} operation={operation} busy={busy||selectedJobs.has(operation.id)} onSave={save}
        onConfirm={item=>void finalize([item],'confirm')} onCancel={item=>void finalize([item],'cancel')} onSpeak={say}/>)}</div>
    </section>}
    {!!messages.length&&<section className="panel history"><button className="history-toggle" type="button" onClick={()=>setHistory(!history)} aria-expanded={history}><h2>{t('Conversation')}</h2><ChevronDown size={19}/></button>
      {history&&<ol>{messages.map((message,index)=><li key={index} className={message.role}><strong>{message.role==='assistant'?'KadaiMind AI':t(message.source==='demo'?'Demo input':message.source==='speech'?'Speech transcript':'Typed input')}</strong><p>{message.text}</p></li>)}</ol>}
    </section>}
  </>;
}
