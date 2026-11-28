import { useEffect, useState } from 'react';
import { Activity, ArrowDownRight, ArrowUpRight, AudioLines, Boxes, CircleStop, Mic, ReceiptText, Sparkles, TrendingUp, Volume2, Wallet } from 'lucide-react';
import { Link } from 'react-router-dom';
import { api, errorMessage } from './api';
import { TrendChart } from './charts';
import { businessDate, inr } from './format.mjs';
import { insightCopy } from './insight-copy';
import { useApp, useResource } from './state';
import type { Dashboard, Insight, Period, QueryAnswer, Transaction } from './types';
import { DataState, DetailLink, Empty, kinds, Metric, PageTitle, Panel, PeriodSelect, Pill } from './ui';
import { useSpeak } from './voice/speech';

function greeting() {
  const hour=Number(new Intl.DateTimeFormat('en-GB',{hour:'2-digit',hourCycle:'h23',timeZone:'Asia/Kolkata'}).format(new Date()));
  return hour<12?'Good morning':hour<17?'Good afternoon':'Good evening';
}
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
    {t(speaking?'Stop speaking':'Daily briefing')}</button>{text&&<div className="briefing-popover" role="status"><p>{text}</p><button type="button" className="btn btn-text btn-small" onClick={()=>setText('')}>{t('Cancel')}</button></div>}</div>;
}

export function ActivityList({ items }: {items:Transaction[]}) {
  const { t }=useApp();
  if(!items.length)return <Empty/>;
  return <ul className="activity-list">{items.map(item=><li key={item.type+item.id}><span className={`activity-icon ${item.type==='demand'?'activity-warn':''}`}>{item.type==='demand'?<ArrowDownRight size={18}/>:item.type==='credit'||item.type==='repayment'?<Wallet size={17}/>:<ReceiptText size={17}/>}</span>
    <div><strong>{item.name}</strong><small>{t(kinds[item.type])} · {businessDate(item.day)}</small></div><strong className="activity-amount">{inr(item.amount)}</strong></li>)}</ul>;
}

export function Decision({ item }: {item?:Insight}) {
  const {t,language}=useApp();
  const copy=item&&insightCopy(item,language);
  const to=item?.type==='rotate'?'/app/expiry':item?.type==='credit'?'/app/credit':item?.type==='supplier'||item?.type==='margin'?'/app/suppliers':'/app/planner';
  return <section className="decision-card"><span className="decision-icon"><Sparkles size={23}/></span><div><p>{t('Your next best business decision')}</p>
    <h2>{copy?.title||t('All clear for now')}</h2>{copy&&<p className="decision-description">{copy.description}</p>}
    {copy&&<DetailLink to={to}>{t(to==='/app/planner'?'Open purchase planner':'View all')}</DetailLink>}</div></section>;
}

export function DashboardPage() {
  const {t,shop}=useApp();
  const [period,setPeriod]=useState<Period>('today');
  const state=useResource<Dashboard>('/dashboard?period='+period);
  const [greet,setGreet]=useState(greeting);
  useEffect(()=>{const timer=window.setInterval(()=>setGreet(greeting()),60000);return()=>window.clearInterval(timer);},[]);
  return <>
    <PageTitle title={t(greet)} description={t('Here’s what’s happening in your shop.')} eyebrow={state.data?businessDate(state.data.date,{weekday:'long',day:'numeric',month:'long'}):shop?.name}>
      {shop?.demo&&<Pill color="amber">{t('Demo data')}</Pill>}<BriefingButton outline/>
    </PageTitle>
    <DataState state={state}>{data=><>
      <div className="dashboard-hero">
        <section className="voice-cta"><div className="cta-text"><p><AudioLines size={17}/> {t('Voice Studio')}</p><h2>{t('Speak to KadaiMind')}</h2>
          <p className="cta-desc">{t('Record a sale, report a stockout, or ask what to buy.')}</p>
          <Link className="btn btn-cream" to="/app/voice"><Mic size={17}/>{t('Open Voice Studio')}</Link></div>
          <Link className="cta-mic" to="/app/voice" aria-label={t('Speak to KadaiMind')}><Mic size={39}/></Link></section>
        <Decision item={data.recommendations[0]}/>
      </div>
      <header className="data-heading"><div><h2>{t('Overview')}</h2><p>{shop?.name}</p></div><PeriodSelect value={period} onChange={setPeriod}/></header>
      <div className="metrics-grid dashboard-metrics">
        <Metric label={t('Recorded sales')} value={data.totals.sales} note={t('Recorded')} icon={<ReceiptText size={20}/>}/>
        <Metric label={t('Missed revenue')} value={data.totals.missed_revenue} note={t('Estimated')} color="saffron" icon={<TrendingUp size={21}/>}/>
        <Metric label={t('Missed gross profit')} value={data.totals.missed_profit} note={t('Estimated')} color="saffron" icon={<ArrowDownRight size={21}/>}/>
        <Metric label={t('Gross profit')} value={data.totals.gross_profit} note={data.totals.sales_missing_cost?'Known costs only':t('Recorded')} icon={<Activity size={21}/>}/>
        <Metric label={t('Outstanding credit')} value={data.totals.credit} note={t('Current balance')} color="blue" icon={<Wallet size={20}/>}/>
        <Metric label={t('Inventory at risk')} value={data.risk_total} note={t('Purchase cost')} color="saffron" icon={<Boxes size={20}/>}/>
      </div>
      <div className="dashboard-grid">
        <Panel title={t('Sales & missed demand')}><TrendChart data={data.trend}/></Panel>
        <Panel title={t('Top missed opportunities')} actions={<DetailLink to="/app/demand">{t('View all')}</DetailLink>}>
          {data.top.filter(([,qty])=>qty>0).length?<ul className="rank-list">{data.top.filter(([,qty])=>qty>0).map(([name,qty],index)=><li key={name}><span className="rank">{String(index+1).padStart(2,'0')}</span><strong>{name}</strong><span>{qty} {t('Units still unmet').toLowerCase()}</span></li>)}</ul>:<Empty label={t('All clear for now')}/>}
          {data.unpriced>0&&<small className="muted">{data.unpriced} units have no catalog price.</small>}
        </Panel>
        <Panel title={t('Recent activity')} actions={<DetailLink to="/app/ledger">{t('View all')}</DetailLink>}><ActivityList items={data.recent}/></Panel>
        <div className="panel-stack"><Panel title={t('Low stock')} actions={<DetailLink to="/app/inventory">{t('View all')}</DetailLink>}>{data.low.length>0?<ul className="rank-list compact">{data.low.slice(0,4).map(item=><li key={item.id}><Boxes size={17}/><strong>{item.name}</strong><Pill color="amber">{item.stock} {t('In stock')}</Pill></li>)}</ul>:<Empty label={t('All clear for now')}/>}</Panel>
          <Panel title={t('Expiry alerts')} actions={<DetailLink to="/app/expiry">{t('View all')}</DetailLink>}>{data.expiry.length>0?<ul className="rank-list compact">{data.expiry.slice(0,4).map(item=><li key={item.id}><ArrowUpRight size={17}/><strong>{item.product}</strong><Pill color={item.state==='expired'?'red':'amber'}>{t(item.state[0].toUpperCase()+item.state.slice(1))}</Pill></li>)}</ul>:<Empty label={t('All clear for now')}/>}</Panel></div>
      </div>
    </>}</DataState>
  </>;
}
