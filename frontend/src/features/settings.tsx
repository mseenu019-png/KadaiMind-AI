import { useState } from 'react';
import { CirclePlay, DatabaseBackup, Mic, ShieldCheck, Trash2, WifiOff } from 'lucide-react';
import { Link, useNavigate } from 'react-router-dom';
import { api, errorMessage } from '../api';
import { BriefingButton } from '../dashboard';
import { localize } from '../i18n';
import { removeJob } from '../offline';
import { useApp } from '../state';
import { Failure, LanguageSelect, Modal, Notice, PageTitle, Panel, Pill } from '../ui';

function SettingsPage() {
  const {t,language,shop,preferences,inform,online,refresh,refreshQueue,jobs}=useApp();
  const [action,setAction]=useState<'reset'|'clear'>();
  const [busy,setBusy]=useState(false);
  const [error,setError]=useState('');
  const update=(value:Parameters<typeof preferences>[0])=>void preferences(value).then(()=>inform(t('Saved'))).catch(reason=>inform(errorMessage(reason),'error'));
  async function confirm() {
    setBusy(true);setError('');
    try {
      await api(action==='reset'?'/session/reset-demo':'/session/voice-data',action==='reset'?'POST':'DELETE');
      await Promise.all(jobs.map(job=>removeJob(job.id)));
      await refreshQueue();refresh();inform(t('Saved'));setAction(undefined);
    }catch(reason){setError(errorMessage(reason));}finally{setBusy(false);}
  }
  return <><PageTitle title={t('Settings')} description={localize(language,['Set your language, display, and voice privacy preferences.', 'மொழி, தோற்றம் மற்றும் குரல் தனியுரிமையைத் தேர்ந்தெடுங்கள்.', 'भाषा, स्क्रीन और वॉइस गोपनीयता चुनें।'])}/>
    <div className="feature-grid equal">
      <Panel title={t('Shop profile')}><div className="setting-row"><strong>{shop?.name}</strong>{shop?.demo&&<Pill color="amber">{t('Demo data')}</Pill>}</div>
        <div className="setting-row"><span>{t('Language')}</span><LanguageSelect value={language} label={t('Language')} onChange={value=>update({language:value})}/></div>
        <div className="setting-row"><span>{t('Theme')}</span><select aria-label={t('Theme')} value={shop?.theme||'light'} onChange={event=>update({theme:event.target.value as 'light'|'dark'})}><option value="light">{t('Light')}</option><option value="dark">{t('Dark')}</option></select></div>
        <label className="setting-row"><span>{t('Quick voice mode')}</span><input type="checkbox" checked={shop?.quick_voice||false} onChange={event=>update({quick_voice:event.target.checked})}/></label></Panel>
      <Panel title={t('Voice Studio')} actions={<ShieldCheck size={23}/>}><p className="muted">{localize(language,['The keyless engine can process typed commands locally in this app. Browser speech services may transmit audio to their provider. KadaiMind stores transcript text and business actions.',
      'இந்தச் செயலி சாவி இல்லாமல் தட்டச்சு கட்டளைகளைச் செயலாக்கும். உலாவி ஒலியை அதன் சேவைக்கு அனுப்பலாம். கடைமைண்ட் உரை மற்றும் வணிகச் செயல்களைச் சேமிக்கும்.',
      'बिना API की वाला इंजन लिखे कमांड इसी ऐप में समझता है। ब्राउज़र अपनी सेवा को ऑडियो भेज सकता है। कडईमाइंड टेक्स्ट और व्यापार कार्रवाइयाँ रखता है।'])}</p>
      <div className="setting-row"><span>{t('Deterministic · keyless')}</span><Pill color="green">{t('Ready')}</Pill></div>
      <div className="flex-actions"><button className="btn btn-outline" disabled={!online} onClick={()=>{setError('');setAction('clear');}}><Trash2 size={17}/>{t('Clear voice data')}</button>
        {shop?.demo&&<button className="btn btn-outline" disabled={!online} onClick={()=>{setError('');setAction('reset');}}><DatabaseBackup size={17}/>{t('Reset demo data')}</button>}</div></Panel>
    </div>
    {action&&<Modal title={t(action==='reset'?'Reset demo data':'Clear voice data')} close={()=>{if(!busy)setAction(undefined);}}>
      <p>{action==='reset'?'Replace this demo shop’s recorded transactions, edits, and pending commands with fresh fictional starting data?':'Clear retained transcript text and pending commands? Confirmed business records and audit timestamps are retained.'}</p>
      {error&&<Failure message={error}/>}
      <div className="modal-actions"><button className="btn btn-outline" disabled={busy} onClick={()=>setAction(undefined)}>{t('Cancel')}</button><button className="btn btn-danger" disabled={busy} onClick={()=>void confirm()}>{t('Confirm')}</button></div>
    </Modal>}
  </>;
}

function HelpPage() {
  const {t,language,online}=useApp();
  const navigate=useNavigate();
  return <><PageTitle title={t('Demo & Help')} description={localize(language,['Take the guided tour or troubleshoot voice input.', 'வழிகாட்டிய உதாரணத்தை முயலுங்கள் அல்லது குரல் சிக்கலைச் சரிசெய்யுங்கள்.', 'निर्देशित डेमो चलाएँ या वॉइस इनपुट की समस्या देखें।'])}>
    <button className="btn btn-primary" type="button" onClick={()=>navigate('/app/voice',{state:{guided:true}})}><CirclePlay size={18}/>{t('Guided demo')}</button></PageTitle>
    {!online&&<Notice tone="warn"><WifiOff size={17}/> {t('Offline')}</Notice>}
    <div className="feature-grid equal">
      <Panel title={t('Guided demo')}><ol className="help-steps"><li>Open Voice Studio and choose Tanglish or your preferred language.</li><li>Speak a command or select “Use demo text”.</li><li>Set the milk quantity to one packet per customer. Review each action and confirm.</li><li>Open Invisible Revenue and check the ₹300 and ₹50 estimates. Test a substitute after seeing the original figures.</li><li>Make a ₹2,000 purchase plan, then play the daily briefing.</li></ol>
        <Link className="btn btn-outline gap-top" to="/app/voice" state={{guided:true}}><Mic size={17}/>{t('Open Voice Studio')}</Link></Panel>
      <Panel title={t('Microphone')}><ul className="help-steps"><li>Use localhost or a secure HTTPS origin and allow microphone access in site settings.</li><li>The browser and installed voices determine available speech languages.</li><li>When speech recognition fails, enter the same command in the typed field.</li><li>Authorized pending confirmations and typed drafts can sync when the connection returns. Review newly interpreted drafts before saving.</li></ul><BriefingButton outline/></Panel>
    </div>
  </>;
}

export default function Settings({view}: {view:'settings'|'help'}) {
  return view==='settings'?<SettingsPage/>:<HelpPage/>;
}
