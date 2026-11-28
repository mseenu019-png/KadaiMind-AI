import { useState } from 'react';
import { Activity, ArrowDown, AudioLines, BarChart3, CheckCircle2, CirclePlay, Languages, LockKeyhole, Mic, PackageSearch, ShieldCheck, ShoppingBasket, Store, TrendingUp, VolumeX } from 'lucide-react';
import { Link, useNavigate } from 'react-router-dom';
import { errorMessage } from './api';
import { descriptions, localize } from './i18n';
import { useApp } from './state';
import { Brand, Failure, LanguageSelect } from './ui';
import { useSpeak, useVoiceCapture } from './voice/speech';

const sample='Innaiku ten customers milk kettanga, stock illa.';
const wave=[9,15,10,23,14,30,43,65,50,30,50,70,51,33,20,37,62,48,27,16,32,18,11,6];
const process=[
  {name:'Discover', description:'Record what customers asked for when the sale fell through.', Icon:PackageSearch},
  {name:'Recover', description:'Offer a saleable alternative and record what the customer accepts.', Icon:Activity},
  {name:'Optimize', description:'Restock using demand, shelf life, supplier lead times and your budget.', Icon:ShoppingBasket},
  {name:'Learn', description:'Review which actions recovered sales and where demand is still unmet.', Icon:TrendingUp},
];

export function Landing() {
  const { language,localLanguage,t,shop,demo }=useApp();
  const navigate=useNavigate();
  const [busy,setBusy]=useState(false);
  const [error,setError]=useState('');
  const speech=useSpeak('tanglish');
  async function start(guided=false) {
    if(busy)return;
    setBusy(true);setError('');
    try { await demo();navigate(guided?'/app/voice':'/app', {state:guided?{guided:true}:null}); }
    catch(reason){setError(errorMessage(reason));}finally{setBusy(false);}
  }
  const headline=localize(language,['Discover the revenue','உங்கள் கடையில் பதிவாகாத','अपनी दुकान की छूटी हुई']);
  const emphasis=localize(language,['your shop never recorded.','வருவாயைக் கண்டறியுங்கள்.','कमाई का पता लगाएँ।']);
  const support=localize(language,[
    'Your voice-powered business partner that understands your language, discovers missed sales, predicts customer demand and protects your profits.',
    'உங்கள் மொழியைப் புரிந்துகொண்டு, தவறிய விற்பனையைக் கண்டறிந்து, தேவையைக் கணித்து, லாபத்தைப் பாதுகாக்கும் குரல் உதவியாளர்.',
    'आपकी भाषा समझने वाला वॉइस साथी, जो छूटी बिक्री ढूँढे, ग्राहक की माँग का अनुमान लगाए और मुनाफ़ा सुरक्षित रखने में मदद करे।',
  ]);
  return <main className="landing">
    <header className="landing-header"><div className="marketing-wrap landing-nav"><Brand/><nav aria-label="Site navigation"><a href="#how">How it works</a><a href="#impact">Why KadaiMind</a></nav>
      <div className="landing-controls"><span className="landing-language"><Languages size={17}/><LanguageSelect value={language} onChange={localLanguage} label={t('Language')}/></span>
        <Link className="btn btn-primary" to="/app">{shop?t('Go to overview'):'Open app'}</Link></div></div></header>
    <div className="marketing-wrap">
      <section className="hero">
        <div className="hero-copy"><p className="eyebrow"><span></span> Built for India’s neighbourhood shops</p>
          <h1>{headline} <em>{emphasis}</em></h1><p className="hero-support">{support}</p>
          <div className="hero-actions"><button className="btn btn-primary btn-large" type="button" disabled={busy} onClick={()=>void start()}><CirclePlay size={21}/>{t('Try interactive demo')}</button>
            <Link className="btn btn-outline btn-large" to="/onboarding">{t('Start your business')}</Link></div>
          <p className="hero-note"><CheckCircle2 size={17}/> No sign-up <span>·</span> No AI keys <span>·</span> English, தமிழ், हिन्दी</p>
        </div>
        <figure className="hero-visual">
          <img src="/images/kirana.webp" alt="Illustrative Tamil Nadu kirana shopkeeper with a smartphone, speaking with a customer" width="1280" height="853" fetchPriority="high"/>
          <figcaption><span className="hero-mic"><Mic size={23}/></span><div><p>“{sample}”</p><small>Sample voice command in Tanglish</small></div>
            <button className="btn btn-icon hero-play" type="button" onClick={()=>speech.speaking?speech.stop():speech.supported?speech.speak(sample):void start(true)}
              aria-label={speech.speaking?'Stop sample playback':'Play sample voice command'}>{speech.speaking?<VolumeX size={21}/>:<CirclePlay size={23}/>}</button></figcaption>
        </figure>
      </section>
      {error&&<Failure message={error} retry={()=>void start()}/>}
      <section className="hero-proof" aria-label="How a missed sale becomes a record">
        <div><AudioLines size={23}/><span><strong>Speak naturally</strong><small>Use the language you use at your shop</small></span></div>
        <div><BarChart3 size={23}/><span><strong>See unmet demand</strong><small>Track requests as well as transactions</small></span></div>
        <div><ShieldCheck size={23}/><span><strong>Review every action</strong><small>You confirm what enters your records</small></span></div>
      </section>
    </div>
    <section className="landing-impact" id="impact"><div className="marketing-wrap impact-inner">
      <div><p className="eyebrow">Invisible Revenue Intelligence</p><h2>What did customers ask for that you couldn’t sell?</h2><p>A ledger can show how much milk you sold. KadaiMind also keeps track of the customers who left without it.</p><a className="text-link" href="#how">See how it works <ArrowDown size={17}/></a></div>
      <div className="preview-card"><div className="preview-heading"><span className="section-icon"><Store size={20}/></span><div><strong>Sri Lakshmi Stores</strong><small>Illustrative dashboard preview</small></div><span className="preview-tag">Today</span></div>
        <div className="preview-metrics"><article><span>Estimated missed revenue</span><strong>₹300</strong></article><article><span>Estimated missed gross profit</span><strong>₹50</strong></article></div>
        <div className="preview-wave"><button type="button" className="icon-btn" aria-label={speech.speaking?'Stop sample waveform playback':'Play sample waveform'} onClick={()=>speech.speaking?speech.stop():speech.supported?speech.speak(sample):void start(true)}>{speech.speaking?<VolumeX size={18}/>:<CirclePlay size={21}/>}</button><div className={`sample-wave ${speech.speaking?'is-playing':''}`} aria-hidden="true">{wave.map((height,index)=><i key={index} style={{height:height/2,animationDelay:index*36+'ms'}}/>)}</div><small>Example audio</small></div>
        <p className="preview-note">Example assumes 10 confirmed packets, ₹30 selling price and ₹25 cost each.</p>
      </div>
    </div></section>
    <section id="how" className="marketing-wrap steps-section"><p className="eyebrow">How it works</p><h2>Turn a shop conversation into a decision.</h2><div className="step-grid">{process.map(({name,description,Icon})=>
      <article key={name}><span className="section-icon"><Icon size={24}/></span><h3>{name}</h3><p>{description}</p></article>)}</div></section>
    <section className="marketing-wrap retail-promise"><span className="section-icon"><LockKeyhole size={25}/></span><div><h2>Your records stay in your shop session.</h2><p>KadaiMind stores no raw audio. A supported browser may use its own speech service. You can type instead and clear saved transcript text in settings.</p></div><button className="btn btn-primary" type="button" disabled={busy} onClick={()=>void start(true)}><Mic size={17}/> Try Voice Studio</button></section>
    <footer className="landing-footer"><div className="marketing-wrap"><Brand/><p>Speak. Predict. Protect. Prosper.</p><a href="#how">How it works</a><Link to="/app/help">Help</Link><span>Scaler × Wispr Flow · Small Business</span></div></footer>
  </main>;
}

export function Onboarding() {
  const {language,localLanguage,t,onboard,demo}=useApp();
  const navigate=useNavigate();
  const [name,setName]=useState('');
  const [kind,setKind]=useState('kirana');
  const [example,setExample]=useState(false);
  const [busy,setBusy]=useState(false);
  const [error,setError]=useState('');
  const microphone=useVoiceCapture(language,(text)=>{
    if(/^(?:demo|sample data|demo data|மாதிரி தரவு|डेमो डेटा)[.। ]*$/i.test(text))setExample(true);
    else if(/^(?:empty|empty shop|காலியான கடை|खाली दुकान)[.। ]*$/i.test(text))setExample(false);
    else if(/^(?:grocer|grocery|grocery store|மளிகை|किराना)[.। ]*$/i.test(text))setKind('grocer');
    else if(/^(?:vendor|street vendor)[.। ]*$/i.test(text))setKind('street_vendor');
    else if(/^(?:kirana|kirana shop)[.। ]*$/i.test(text))setKind('kirana');
    else if(/^(?:retail|retailer|retail shop)[.। ]*$/i.test(text))setKind('retail');
    else if(/^(?:tamil|தமிழ்)[.। ]*$/i.test(text))localLanguage('ta');
    else if(/^(?:hindi|हिन्दी|हिंदी)[.। ]*$/i.test(text))localLanguage('hi');
    else if(/^english[. ]*$/i.test(text))localLanguage('en');
    else if(/^tanglish[. ]*$/i.test(text))localLanguage('tanglish');
    else if(/^hinglish[. ]*$/i.test(text))localLanguage('hinglish');
    else setName(text.replace(/^(?:my shop ?(?:'s)? name is|my shop is|shop name is)\s+/i,'').replace(/[.।]$/,'').slice(0,100));
  });
  async function start(asDemo=false) {
    setBusy(true);setError('');
    try {
      microphone.abort();
      if(asDemo)await demo();else await onboard({name:name.trim(),kind,demo:example,language});
      navigate('/app');
    }catch(reason){setError(errorMessage(reason));}finally{setBusy(false);}
  }
  return <main className="onboard">
    <header className="marketing-wrap"><Brand/><Link className="text-link" to="/">Home</Link></header>
    <div className="onboard-layout marketing-wrap">
      <aside><img src="/images/kirana.webp" alt="Kirana shop interior" width="1280" height="853"/><div><p>Speak. Predict. Protect. Prosper.</p></div></aside>
      <div className="panel onboard-panel"><span className="section-icon"><Store size={24}/></span><h1>{t('Start your business')}</h1><p>{localize(language,descriptions.onboarding)}</p>
        <form className="form-stack" onSubmit={event=>{event.preventDefault();void start();}}>
          <label>{t('Language')}<LanguageSelect label={t('Language')} value={language} onChange={localLanguage}/></label>
          <label>{t('Shop name')}<input required maxLength={100} value={name} onChange={event=>setName(event.target.value)} placeholder="Sri Lakshmi Stores"/></label>
          <label>{t('Business type')}<select value={kind} onChange={event=>setKind(event.target.value)}><option value="kirana">Kirana shop</option><option value="street_vendor">Street vendor</option><option value="grocer">Grocery merchant</option><option value="retail">Independent retail</option></select></label>
          <fieldset><legend>{t('Training data')}</legend><label><input type="radio" name="seed" checked={!example} onChange={()=>setExample(false)}/>{t('Empty shop')}</label><label><input type="radio" name="seed" checked={example} onChange={()=>setExample(true)}/>{t('Demo data')}</label></fieldset>
          <button type="button" className="btn btn-outline" onClick={()=>microphone.state==='listening'?microphone.stop():void microphone.start()}><Mic size={17}/>{t(microphone.state==='listening'?'Stop listening':'Tap to speak')}</button>
          <small className="muted">Say a language, your shop name, a business type, or “demo data”.</small>
          {microphone.fault&&<Failure message={microphone.fault}/>}
          {error&&<Failure message={error}/>}
          <button type="submit" disabled={busy||!name.trim()} className="btn btn-primary">{t('Open my shop')}</button>
          <button type="button" disabled={busy} className="btn btn-text" onClick={()=>void start(true)}>{t('Try interactive demo')}</button>
        </form>
      </div>
    </div>
  </main>;
}
