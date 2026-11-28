import { useEffect, useState } from 'react';
import { api, errorMessage } from '../api';
import { useApp } from '../state';
import type { Draft, Operation } from '../types';
import { Failure, Loading, Modal } from '../ui';
import { ActionCard } from './action-card';

export function QuickReview({ draft, close, onSaved }: { draft:Draft;close:()=>void;onSaved?:()=>void }) {
  const {t,language,refresh,inform}=useApp();
  const [op,setOp]=useState<Operation>();
  const [error,setError]=useState('');
  const [busy,setBusy]=useState(false);
  const [request]=useState(()=>crypto.randomUUID());
  const [attempt,setAttempt]=useState(0);
  useEffect(()=>{
    let active=true;
    void api<Operation>('/voice/prepare','POST',{request_id:request,language,draft})
      .then(value=>{if(active)setOp(value);}).catch(reason=>{if(active)setError(errorMessage(reason));});
    return ()=>{active=false;};
  },[draft,language,request,attempt]);
  const run=async (task:()=>Promise<unknown>)=>{
    setBusy(true);setError('');
    try { await task(); } catch(reason){setError(errorMessage(reason));throw reason;} finally{setBusy(false);}
  };
  return <Modal title={t('Review actions')} close={()=>{if(!busy)close();}}>
    {error&&<Failure message={error} retry={!op?()=>{setError('');setAttempt(value=>value+1);}:undefined}/>}
    {!op && !error && <Loading/>}
    {op && <ActionCard operation={op} busy={busy} onSave={(current,values)=>run(async()=>setOp(await api<Operation>('/voice/operations/'+current.id,'PATCH',{version:current.version,...values})))}
      onConfirm={current=>void run(async()=>{
        await api('/voice/confirm','POST',{operations:[{id:current.id,version:current.version}]});
        refresh();inform(t('Saved'));onSaved?.();close();
      }).catch(()=>undefined)}
      onCancel={current=>void run(async()=>{
        await api('/voice/cancel','POST',{operations:[{id:current.id,version:current.version}]});close();
      }).catch(()=>undefined)}/>}
  </Modal>;
}
