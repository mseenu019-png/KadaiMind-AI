import { useEffect, useState } from 'react';
import { Activity, ArrowDownRight, ArrowRight, ArrowUpRight, Boxes, Check, Mic, ReceiptText, Sparkles, TrendingUp, Wallet } from 'lucide-react';
import { Link } from 'react-router-dom';
import { BriefingButton } from './briefing';
import { TrendChart } from './charts';
import { businessDate, inr } from './format.mjs';
import { insightCopy } from './insight-copy';
import { useApp, useResource } from './state';
import type { Dashboard, Insight, Period, Transaction } from './types';
import { DataState, DetailLink, Empty, kinds, Metric, PageTitle, Panel, PeriodSelect, Pill } from './ui';

function greeting() {
  const hour=Number(new Intl.DateTimeFormat('en-GB',{hour:'2-digit',hourCycle:'h23',timeZone:'Asia/Kolkata'}).format(new Date()));
  return hour<12?'Good morning':hour<17?'Good afternoon':'Good evening';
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
  return <section className="decision-card"><span className="decision-icon"><Sparkles size={23}/></span><div><p>{t('Next step for your shop')}</p>
    <h2>{copy?.title||t('All clear for now')}</h2>{copy&&<p className="decision-description">{copy.description}</p>}
    {copy&&<DetailLink to={to}>{t(to==='/app/planner'?'Open purchase planner':'View all')}</DetailLink>}</div></section>;
}

export default function DashboardPage() {
  const {t,shop,language}=useApp();
  const [period,setPeriod]=useState<Period>('today');
  const state=useResource<Dashboard>('/dashboard?period='+period);
  const [greet,setGreet]=useState(greeting);
  useEffect(()=>{const timer=window.setInterval(()=>setGreet(greeting()),60000);return()=>window.clearInterval(timer);},[]);
  return <div className="dashboard-home">
    <PageTitle title={t(greet)} description={shop?.name} eyebrow={state.data?businessDate(state.data.date,{weekday:'long',day:'numeric',month:'long'}):undefined}>
      {shop?.demo&&<Pill color="amber">{t('Demo data')}</Pill>}<BriefingButton outline/>
    </PageTitle>
    <DataState state={state}>{data=><>
      <div className="dashboard-hero">
        <section className="voice-cta"><img className="dashboard-shop-image" src="/images/kirana.webp" alt=""/>
          <div className="cta-text"><h2>{t('Speak to KadaiMind')}</h2>
          <p className="cta-desc">{t('Ask a question or tell me what happened at your shop.')}</p>
          <Link className="btn btn-cream" to="/app/voice"><Mic size={18}/>{t('Open Voice Studio')}<ArrowRight size={16}/></Link></div></section>
        <Decision item={data.recommendations[0]}/>
      </div>
      <section className="dashboard-section" aria-labelledby="shop-overview">
        <header className="data-heading"><h2 id="shop-overview">{t('Overview')}</h2><PeriodSelect value={period} onChange={setPeriod}/></header>
        <h3>{t('Money in your shop')}</h3>
        <div className="metrics-grid dashboard-metrics">
          <Metric label={t('Recorded sales')} value={data.totals.sales} note={t('Total from saved sales')} icon={<ReceiptText size={20}/>}/>
          <Metric label={t('Gross profit')} value={data.totals.gross_profit} note={t(data.totals.sales_missing_cost?'Known costs only':'Sales minus the cost of goods')} icon={<Activity size={20}/>}/>
          <Metric label={t('Outstanding credit')} value={data.totals.credit} note={t('Customers still owe this now')} color="blue" icon={<Wallet size={20}/>}/>
        </div>
        <h3>{t('Missed sales and stock risk')}</h3>
        <div className="metrics-grid dashboard-metrics">
          <Metric label={t('Missed revenue')} value={data.totals.missed_revenue} note={t('Estimated value of missed sales')} color="saffron" icon={<TrendingUp size={20}/>}/>
          <Metric label={t('Missed gross profit')} value={data.totals.missed_profit} note={t('Estimated profit from those sales')} color="saffron" icon={<ArrowDownRight size={20}/>}/>
          <Metric label={t('Inventory at risk')} value={data.risk_total} note={t('Current cost of stock nearing expiry')} color="saffron" icon={<Boxes size={20}/>}/>
        </div>
      </section>
      <section className="dashboard-section" aria-labelledby="shop-attention">
        <header className="data-heading"><h2 id="shop-attention">{t('Stock to check')}</h2></header>
        <div className="dashboard-two">
          <Panel title={t('Low stock')} actions={<DetailLink to="/app/inventory">{t('View all')}</DetailLink>}>{data.low.length>0?<ul className="rank-list compact">{data.low.slice(0,4).map(item=><li key={item.id}><Boxes size={17}/><strong>{item.name}</strong><Pill color="amber">{item.stock} {t('In stock')}</Pill></li>)}</ul>:<Empty label={t('All clear for now')}/>}</Panel>
          <Panel title={t('Expiry alerts')} actions={<DetailLink to="/app/expiry">{t('View all')}</DetailLink>}>{data.expiry.length>0?<ul className="rank-list compact">{data.expiry.slice(0,4).map(item=><li key={item.id}><ArrowUpRight size={17}/><strong>{item.product}</strong><Pill color={item.state==='expired'?'red':'amber'}>{t(item.state[0].toUpperCase()+item.state.slice(1))}</Pill></li>)}</ul>:<Empty label={t('All clear for now')}/>}</Panel>
        </div>
      </section>
      <section className="dashboard-section" aria-labelledby="shop-trends">
        <header className="data-heading"><h2 id="shop-trends">{t('Sales and missed orders')}</h2></header>
        <div className="dashboard-grid">
        <Panel title={t('Sales & missed demand')}><TrendChart data={data.trend}/></Panel>
        <Panel title={t('Top missed opportunities')} actions={<DetailLink to="/app/demand">{t('View all')}</DetailLink>}>
          {data.top.filter(([,qty])=>qty>0).length?<ul className="rank-list">{data.top.filter(([,qty])=>qty>0).map(([name,qty],index)=><li key={name}><span className="rank">{String(index+1).padStart(2,'0')}</span><strong>{name}</strong><span>{qty} {t('Units still unmet').toLowerCase()}</span></li>)}</ul>:<Empty label={t('All clear for now')}/>}
          {data.unpriced>0&&<small className="muted">{data.unpriced} units have no catalog price.</small>}
        </Panel>
        </div>
      </section>
      <div className="dashboard-two dashboard-recent">
        <Panel title={t('Recent activity')} actions={<DetailLink to="/app/ledger">{t('View all')}</DetailLink>}><ActivityList items={data.recent}/></Panel>
        <Panel title={t('Saved in Voice Studio')}>
          {data.voice_activity?.length?<ul className="activity-list saved-activity">{data.voice_activity.map(item=><li key={item.id}>
            <span className="activity-icon"><Check size={17}/></span>
            <div><strong>{item.product ?? t(kinds[item.kind])}</strong>
              <small>{item.product?t(kinds[item.kind])+' · ':''}{new Date(item.at).toLocaleString(language==='en'?'en-IN':['ta','tanglish'].includes(language)?'ta-IN':'hi-IN',
                {dateStyle:'medium',timeStyle:'short',timeZone:'Asia/Kolkata'})}</small></div>
            {item.price!=null?<strong className="activity-amount">{item.price_before!=null&&<del>{inr(item.price_before)}</del>}<span>{inr(item.price)}</span></strong>:
              item.quantity!=null?<strong className="activity-amount">{item.quantity}</strong>:null}
          </li>)}</ul>:<Empty label={t('Saved changes from Voice Studio will appear here.')}/>}
        </Panel>
      </div>
    </>}</DataState>
  </div>;
}
