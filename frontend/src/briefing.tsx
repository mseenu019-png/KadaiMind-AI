import { useState } from 'react';
import { CircleStop, Volume2 } from 'lucide-react';
import { api, errorMessage } from './api';
import { useApp } from './state';
import type { QueryAnswer } from './types';
import { useSpeak } from './voice/speech';

export function BriefingButton({ outline=false }: {outline?:boolean}) {
  const { t,language,inform,online }=useApp();
  const {speak,stop,speaking,supported}=useSpeak(language);
  const [busy,setBusy]=useState(false);
  const [text,setText]=useState('');
  async function play() {
    if(speaking){stop();return;}
    setBusy(true);
    try {
      const result=await api<QueryAnswer>('/briefing');
      setText(result.text);
      if (supported) speak(result.text);
    }catch(reason){inform(errorMessage(reason),'error');}finally{setBusy(false);}
  }
  return <div className="briefing-wrap"><button className={`btn ${outline?'btn-outline':'btn-surface'}`} onClick={()=>void play()} disabled={busy||!online}>{speaking?<CircleStop size={18}/>:<Volume2 size={18}/>}
    {t(speaking?'Stop speaking':'Daily briefing')}</button>{text&&<div className="briefing-popover" role="status"><p>{text}</p><button type="button" className="btn btn-text btn-small" onClick={()=>{stop();setText('');}}>{t('Cancel')}</button></div>}</div>;
}
