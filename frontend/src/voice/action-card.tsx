import { useState } from 'react';
import { AlertCircle, Check, ClipboardList, Pencil, Volume2, X } from 'lucide-react';
import { businessDate, inr, toPaise } from '../format.mjs';
import { useApp } from '../state';
import type { Draft, Kind, Operation } from '../types';
import { formValues, kinds, Pill, reasons, statuses } from '../ui';

export function draftSummary(draft: Draft, t: (key:string)=>string) {
  const values = [draft.product_name || draft.customer || draft.key || ''];
  if (draft.quantity !== undefined) values.push(t('Quantity') + ' ' + draft.quantity);
  if (draft.stock_target !== undefined) values.push(t('New stock count') + ' ' + draft.stock_target);
  if (draft.amount !== undefined) values.push(inr(draft.amount));
  if (draft.cost !== undefined) values.push(t('Unit cost (₹)') + ' ' + inr(draft.cost));
  if (draft.kind==='price_update' && draft.price !== undefined) values.push(t('New selling price (₹)') + ' ' + inr(draft.price));
  if (draft.customers) values.push(t('Customer count') + ' ' + draft.customers);
  if (draft.supplier) values.push(draft.supplier);
  if (draft.due) values.push(t('Due date') + ' ' + draft.due);
  if (draft.expires) values.push(t('Expiry date') + ' ' + draft.expires);
  if (draft.reason) values.push(t(reasons[draft.reason] || draft.reason));
  if (draft.accepted !== undefined) values.push(t(draft.accepted ? 'Customer accepted' : 'Customer declined'));
  if (draft.state) values.push(t(draft.state==='accepted'?'Accepted':'Dismissed'));
  if (draft.waste_state) values.push(t(draft.waste_state==='damaged'?'Damaged':'Expired'));
  if (draft.batch_id) values.push(t('Batch')+' #'+draft.batch_id);
  return values.filter(Boolean).join(' · ');
}

const labels: Record<string,string> = {
  product_name:'Product', quantity:'Quantity', amount:'Amount (₹)', stock_target:'New stock count', cost:'Unit cost (₹)',
  customer:'Customer', customer_id:'Customer', due:'Due date', expires:'Expiry date', supplier:'Supplier', price:'New selling price (₹)',
};
const editable: Partial<Record<Kind,string[]>> = {
  demand:['product_name','quantity'], sale:['product_name','quantity'], credit:['customer','amount','due'],
  repayment:['customer','amount'], inventory:['product_name','quantity','cost','expires'],
  stock_update:['product_name','stock_target'], purchase:['product_name','quantity','supplier','cost','expires'],
  reminder:['product_name','quantity','due'], recovery:['quantity'], waste:['quantity'], price_update:['price'],
};
const moneyFields=['amount','cost','price'];
const numbers=['quantity','stock_target','customer_id'];

export function ActionCard({ operation:o, busy, onSave, onConfirm, onCancel, onSpeak, detailed=false }: {
  operation: Operation; busy:boolean; onSave:(operation:Operation, values:Record<string, unknown>)=>Promise<void>;
  onConfirm:(operation:Operation)=>void; onCancel:(operation:Operation)=>void; onSpeak?:(message:string)=>void; detailed?:boolean;
}) {
  const { t }=useApp();
  const [editing,setEditing]=useState(false);
  const queued=o.status==='pending' && busy;
  const isPending=o.status==='pending';
  const estimates=o.result || o.preview;
  const fields=Array.from(new Set([...(editing?editable[o.kind]||[]:[]),...o.missing])).filter(field=>field in labels && !(field==='customer' && o.data.customer_choices));
  const summary=o.preview.target_data?draftSummary(o.preview.target_data,t):draftSummary(o.data,t);
  const data=o.preview.target_data||o.data;
  const details=[
    ['Product',data.product_name],['Customer',data.customer],['Quantity',data.quantity],
    ['Customer count',data.customers],['New stock count',data.stock_target],
    ['Amount (₹)',data.amount==null?null:inr(data.amount)],['Unit cost (₹)',data.cost==null?null:inr(data.cost)],
    ['Previous selling price',data.price_before==null?null:inr(data.price_before)],
    ['New selling price (₹)',data.kind!=='price_update'||data.price==null?null:inr(data.price)],
    ['Reason',data.reason?t(reasons[data.reason]||data.reason):null],['Supplier',data.supplier],
    ['Due date',data.due?businessDate(data.due):null],['Expiry date',data.expires?businessDate(data.expires):null],
  ].filter(([,value])=>value!=null);
  return <article className={`action-card action-${o.status}${detailed?' action-detailed':''}`} aria-label={t(kinds[o.kind])}>
    <header><span className="action-icon">{o.status==='confirmed'?<Check size={19}/>:<ClipboardList size={19}/>}</span><div><h3>{t(kinds[o.kind])}{o.preview.target_kind ? ' · '+t(kinds[o.preview.target_kind]) : ''}</h3>{(!detailed||!details.length)&&<p>{summary || t('Review actions')}</p>}</div>
      <Pill color={o.status==='confirmed'?'green':o.missing.length && isPending?'amber':'neutral'}>{t(statuses[o.status])}</Pill></header>
    {detailed&&details.length>0&&<dl className="draft-facts">{details.map(([label,value])=>
      <div key={String(label)}><dt>{t(String(label))}</dt><dd>{value}</dd></div>)}</dl>}
    {o.question && isPending && <div className="action-question"><AlertCircle size={16}/><strong>{o.question}</strong>{onSpeak && <button className="icon-btn" type="button" onClick={()=>onSpeak(o.question!)} aria-label={t('Read aloud')}><Volume2 size={16}/></button>}</div>}
    {isPending && o.data.uncertain && <p className="muted">{t('That number needs a second look. Check the amount or quantity before confirming.')}</p>}
    {estimates.estimated_revenue != null && <div className="action-estimates"><div><small>{t('Estimated missed revenue')}</small><strong>{inr(estimates.estimated_revenue)}</strong></div><div><small>{t('Estimated missed gross profit')}</small><strong>{inr(estimates.estimated_profit)}</strong></div></div>}
    {isPending && fields.length>0 && <form className="inline-form" key={o.version} onSubmit={event=>{
      const values=formValues(event);
      const patch: Record<string,unknown>={};
      for(const [field,value] of Object.entries(values)) {
        if(value==='') continue;
        patch[field]=moneyFields.includes(field)?toPaise(value):numbers.includes(field)?Number(value):value;
      }
      if(Object.keys(patch).length) void onSave(o,patch).then(()=>setEditing(false)).catch(()=>undefined);
    }}>{fields.map(field=><label key={field}>{t(labels[field])}{field==='customer_id'
      ? <select name={field} required defaultValue=""><option value="" disabled>{t('Customer')}</option>{o.data.customer_choices?.map(person=><option key={person.id} value={person.id}>{person.name} · #{person.id}</option>)}</select>
      : <input name={field} type={moneyFields.includes(field)||numbers.includes(field)?'number':['due','expires'].includes(field)?'date':'text'}
        min={moneyFields.includes(field)?0.01:numbers.includes(field)?field==='stock_target'?0:1:undefined}
        step={moneyFields.includes(field)?'.01':undefined} maxLength={80} required={o.missing.includes(field)}
        defaultValue={(()=>{const value=o.data[field as keyof Draft];return typeof value==='number'?(moneyFields.includes(field)?value/100:value):typeof value==='string'?value:'';})()}/>}</label>)}
      {o.missing.includes('quantity') && o.data.customers && <button type="button" disabled={queued} className="btn btn-small btn-outline" onClick={()=>void onSave(o,{quantity:o.data.customers}).catch(()=>undefined)}>{t('One each')}</button>}
      <button type="submit" disabled={queued} className="btn btn-small btn-soft">{t('Save correction')}</button>
    </form>}
    {isPending && <footer className="action-buttons">
      <button type="button" className="btn btn-small btn-primary" disabled={queued || o.missing.length>0} onClick={()=>onConfirm(o)}><Check size={15}/>{t('Confirm')}</button>
      {editable[o.kind]?.length && <button type="button" className="btn btn-small btn-outline" disabled={queued} onClick={()=>setEditing(!editing)}><Pencil size={14}/>{t('Edit')}</button>}
      <button type="button" className="btn btn-small btn-text" disabled={queued} onClick={()=>onCancel(o)}><X size={16}/>{t('Cancel')}</button>
    </footer>}
  </article>;
}
