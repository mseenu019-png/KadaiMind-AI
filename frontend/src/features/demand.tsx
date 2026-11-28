import { useState } from 'react';
import { ArrowDownRight, CircleDollarSign, ClipboardList, Mic, PackageSearch, ShoppingBag } from 'lucide-react';
import { Link } from 'react-router-dom';
import { TrendChart } from '../charts';
import { businessDate, inr } from '../format.mjs';
import { descriptions, localize } from '../i18n';
import { useApp, useResource } from '../state';
import type { Alternative, DemandEntry, DemandReport, Draft, Period } from '../types';
import { DataState, DataTable, DetailLink, Empty, formValues, Metric, Modal, Notice, PageTitle, Panel, PeriodSelect, Pill, reasons } from '../ui';
import { QuickReview } from '../voice/quick-review';

function Alternatives({ entry, close }: {entry:DemandEntry;close:()=>void}) {
  const {t}=useApp();
  const state=useResource<Alternative[]>('/demand/'+entry.id+'/alternatives');
  const [draft,setDraft]=useState<Draft>();
  if(draft)return <QuickReview draft={draft} close={close}/>;
  return <Modal title={t('Available substitutes')+' · '+entry.product_name} close={close}>
    <p className="muted">{entry.outstanding} {t('Units still unmet').toLowerCase()}.</p>
    <DataState state={state}>{items=>items.length?<div className="alternative-list">{items.map(item=><article key={item.id} className="alternative">
      <div><h3>{item.name}</h3><p>{item.brand} · {item.size} · {inr(item.price)} · {item.available} {t('In stock').toLowerCase()}</p><small>{t('Expiry date')} {businessDate(item.nearest_expiry)}</small></div>
      <form className="inline-form" onSubmit={event=>{
        const accepted=(event.nativeEvent as SubmitEvent).submitter?.getAttribute('value')==='yes';
        const values=formValues(event);
        setDraft({kind:'recovery',demand_id:entry.id,product_id:item.id,quantity:Number(values.quantity),accepted});
      }}><label>{t('Quantity')}<input name="quantity" type="number" min={1} max={item.max_quantity} defaultValue={1} required/></label>
        <button className="btn btn-primary btn-small" type="submit" value="yes">{t('Customer accepted')}</button>
        <button className="btn btn-outline btn-small" type="submit" value="no">{t('Customer declined')}</button>
      </form>
    </article>)}</div>:<Empty description="No matching alternative has saleable stock and a known price."/ >}</DataState>
  </Modal>;
}

export default function Demand() {
  const {t,language}=useApp();
  const [period,setPeriod]=useState<Period>('today');
  const [search,setSearch]=useState<DemandEntry>();
  const state=useResource<DemandReport>('/demand?period='+period);
  return <>
    <PageTitle title={t('Invisible Revenue')} description={localize(language,descriptions.demand)}>
      <Link className="btn btn-primary" to="/app/voice"><Mic size={17}/>{t('Open Voice Studio')}</Link>
    </PageTitle>
    <div className="filter-line"><PeriodSelect value={period} onChange={setPeriod}/><Pill color="amber">{t('Estimated opportunity')}</Pill></div>
    <DataState state={state}>{data=><>
      <div className="metrics-grid">
        <Metric label={t('Requested units')} value={String(data.quantity)} icon={<ClipboardList size={20}/>}/>
        <Metric label={t('Estimated missed revenue')} value={data.estimated_revenue} color="saffron" icon={<CircleDollarSign size={21}/>}/>
        <Metric label={t('Estimated missed gross profit')} value={data.estimated_profit} color="saffron" icon={<ArrowDownRight size={21}/>}/>
        <Metric label={t('Recovered units')} value={String(data.recovered)} icon={<ShoppingBag size={21}/>}/>
      </div>
      {(data.unpriced>0||data.unknown_margin>0)&&<Notice>{data.unpriced} units lack a selling price. {data.unknown_margin} units lack a complete margin estimate.</Notice>}
      <div className="feature-grid gap-top"><Panel title={t('Unmet demand trend')}><TrendChart data={data.trend} demandOnly/></Panel>
        <Panel title={t('Top missed opportunities')} actions={<DetailLink to="/app/planner">{t('Open purchase planner')}</DetailLink>}>
          {data.by_product.length?<ul className="rank-list">{data.by_product.map(([name,quantity],index)=><li key={name}><span className="rank">{index+1}</span><strong>{name}</strong><span>{quantity}</span></li>)}</ul>:<Empty/>}
        </Panel></div>
      <Panel className="gap-top" title={t('Unmet demand')} actions={<Pill>{data.outstanding} {t('Units still unmet').toLowerCase()}</Pill>}>
        <DataTable headers={[t('Product'),t('Reason'),t('Requested units'),t('Recovered units'),t('Estimated opportunity'),t('Date'),'']}
          rows={data.items.map(item=>[<strong>{item.product_name}</strong>,t(reasons[item.reason]||item.reason),item.quantity,item.recovered,inr(item.estimated_revenue),businessDate(item.day),
            item.outstanding&&item.product_id?<button type="button" className="btn btn-small btn-outline" onClick={()=>setSearch(item)}><PackageSearch size={15}/>{t('Find substitutes')}</button>:null])}/>
      </Panel>
      <div className="feature-grid equal gap-top"><Panel title={t('Demand by category')}><DataTable headers={[t('Category'),t('Units still unmet')]} rows={Object.entries(data.by_category)}/></Panel>
        <Panel title={t('Missed sale reasons')}><DataTable headers={[t('Reason'),t('Requested units')]} rows={Object.entries(data.by_reason).map(([reason,qty])=>[t(reasons[reason]||reason),qty])}/></Panel></div>
      <Panel className="gap-top" title={t('Substitute sale')}><DataTable headers={[t('Product'),t('Quantity'),t('History')]} rows={data.recovery_log.map(item=>[item.product,item.quantity,
        <Pill color={item.accepted?'green':'neutral'}>{t(item.accepted?'Customer accepted':'Customer declined')}</Pill>])}/></Panel>
    </>}</DataState>
    {search&&<Alternatives entry={search} close={()=>setSearch(undefined)}/>}
  </>;
}
