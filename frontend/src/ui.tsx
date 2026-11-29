import { useEffect, useId, useRef } from 'react';
import type { FormEvent, PropsWithChildren, ReactNode } from 'react';
import { AlertCircle, ArrowUpRight, Check, CircleHelp, Inbox, X } from 'lucide-react';
import { Link } from 'react-router-dom';
import { useApp } from './state';
import { languages } from './i18n';
import type { Language } from './i18n';
import type { Kind, Period, Status } from './types';
import { inr } from './format.mjs';

export const kinds: Record<Kind, string> = {
  demand:'Unmet demand', sale:'Sale', credit:'Credit', repayment:'Repayment', inventory:'Receive stock',
  stock_update:'Stock correction', purchase:'Supplier purchase', reminder:'Purchase reminder', recovery:'Substitute sale',
  undo:'Reverse action', decision:'Recommendation', waste:'Record stock loss', price_update:'Selling price change',
};
export const statuses: Record<Status, string> = { pending:'Pending', confirmed:'Confirmed', cancelled:'Cancelled', reversed:'Reversed' };
export const reasons: Record<string, string> = { stockout:'Out of stock', brand:'Brand unavailable', size:'Size unavailable', price:'Price rejected', not_stocked:'Not stocked' };

export function Brand({ to='/', dark=false }: {to?:string;dark?:boolean}) {
  return <Link to={to} className={`brand ${dark ? 'brand-dark' : ''}`} aria-label="KadaiMind AI home"><img src="/icons/kadai.svg" width="43" height="43" alt="" /><span>KadaiMind<span className="brand-ai"> AI</span></span></Link>;
}

export function LanguageSelect({ value, onChange, label, className }: {value: Language; onChange: (value: Language) => void; label: string; className?: string}) {
  return <select className={className} aria-label={label} value={value} onChange={event => onChange(event.target.value as Language)}>
    {Object.entries(languages).map(([key, name]) => <option key={key} value={key}>{name}</option>)}
  </select>;
}

export function PageTitle({ title, description, children, eyebrow }: PropsWithChildren<{title:string; description?:string; eyebrow?:string}>) {
  return <header className="page-title"><div>{eyebrow && <p className="eyebrow">{eyebrow}</p>}<h1>{title}</h1>{description && <p className="page-description">{description}</p>}</div>{children && <div className="page-actions">{children}</div>}</header>;
}

export function Panel({ title, description, actions, children, className='' }: PropsWithChildren<{title?:string; description?:string; actions?:ReactNode; className?:string}>) {
  return <section className={'panel '+className}>{(title || actions) && <header className="panel-head"><div>{title && <h2>{title}</h2>}{description && <p>{description}</p>}</div>{actions}</header>}{children}</section>;
}

export function PeriodSelect({ value, onChange }: {value:Period;onChange:(value:Period)=>void}) {
  const { t } = useApp();
  return <div className="segmented" aria-label="Date range">{([['today','Today'],['week','7 days'],['month','30 days']] as const)
    .map(([period,label])=><button key={period} aria-pressed={period===value} type="button" onClick={()=>onChange(period)}>{t(label)}</button>)}</div>;
}

export function Pill({ children, color='neutral' }: PropsWithChildren<{color?:'neutral'|'green'|'amber'|'red'}>) {
  return <span className={`pill pill-${color}`}>{children}</span>;
}

export function Metric({ label, value, note, icon, color='green' }: {label:string;value:number|string|null;note?:string;icon?:ReactNode;color?:string}) {
  return <article className={'metric metric-'+color}><div className="metric-top"><span>{label}</span>{icon && <i>{icon}</i>}</div>
    <strong>{typeof value === 'string' ? value : inr(value)}</strong>{note && <small>{note}</small>}</article>;
}

export function Empty({ label, description }: {label?:string;description?:string}) {
  const { t } = useApp();
  return <div className="empty"><Inbox size={27} /><strong>{label || t('No records yet')}</strong>{description && <p>{description}</p>}</div>;
}

export function Loading() {
  const { t } = useApp();
  return <div className="skeleton-grid" aria-busy="true" aria-label={t('Loading your records…')}><div/><div/><div/><div/></div>;
}

export function Failure({ message, retry }: {message:string;retry?:()=>void}) {
  const { t } = useApp();
  return <div className="failure" role="alert"><AlertCircle size={20}/><p>{message}</p>{retry && <button className="btn btn-small btn-outline" onClick={retry}>{t('Retry')}</button>}</div>;
}

export function DataState<T>({ state, children }: {state: {data?:T;loading:boolean;error:string;retry:()=>void};children:(data:T)=>ReactNode}) {
  if (!state.data) {
    if (state.error) return <Failure message={state.error} retry={state.retry}/>;
    return <Loading/>;
  }
  return <>{state.error && <Failure message={state.error} retry={state.retry}/>}<div aria-busy={state.loading}>{children(state.data)}</div></>;
}

export function DataTable({ headers, rows, label }: {headers:string[];rows:ReactNode[][];label?:string}) {
  if (!rows.length) return <Empty label={label}/>;
  return <div className="table-scroll" tabIndex={0} role="region" aria-label={label || headers.join(', ')}><table><thead><tr>{headers.map((name,i)=><th key={i} scope="col">{name}</th>)}</tr></thead>
    <tbody>{rows.map((row,i)=><tr key={i}>{row.map((cell,j)=><td key={j}>{cell}</td>)}</tr>)}</tbody></table></div>;
}

export function Modal({ title, close, children }: PropsWithChildren<{title:string;close:()=>void}>) {
  const dialog = useRef<HTMLDialogElement>(null);
  const id = useId();
  useEffect(() => {
    const node = dialog.current;
    node?.showModal();
    return () => node?.close();
  }, []);
  return <dialog ref={dialog} className="modal" aria-labelledby={id} onCancel={event=>{event.preventDefault();close();}} onClick={event=>{if(event.target===dialog.current) close();}}>
    <div className="modal-body"><header><h2 id={id}>{title}</h2><button aria-label="Close" className="icon-btn" type="button" onClick={close}><X size={21}/></button></header>{children}</div>
  </dialog>;
}

export function Notice({ children, tone='info' }: PropsWithChildren<{tone?:'info'|'warn'}>) {
  return <div className={'notice '+tone}>{tone==='warn'?<AlertCircle size={18}/>:<CircleHelp size={18}/>}<div>{children}</div></div>;
}

export function ToastView() {
  const { toast, clearToast }=useApp();
  return toast && <div className={'toast '+toast.kind} role={toast.kind==='error'?'alert':'status'}>{toast.kind==='error'?<AlertCircle size={19}/>:<Check size={19}/>}<span>{toast.text}</span>
    <button className="icon-btn" aria-label="Dismiss notification" onClick={clearToast}><X size={17}/></button></div>;
}

export function DetailLink({ to, children }: PropsWithChildren<{to:string}>) {
  return <Link className="text-link" to={to}>{children}<ArrowUpRight size={15}/></Link>;
}

export function formValues(event: FormEvent<HTMLFormElement>) {
  event.preventDefault();
  return Object.fromEntries(new FormData(event.currentTarget).entries()) as Record<string,string>;
}
