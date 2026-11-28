import { useState } from 'react';
import { ClipboardList, Mic, Plus, ReceiptText, ShieldCheck, Wallet } from 'lucide-react';
import { Link } from 'react-router-dom';
import { errorMessage } from '../api';
import { businessDate, inr, toPaise } from '../format.mjs';
import { insightCopy } from '../insight-copy';
import { localize } from '../i18n';
import { useApp, useResource } from '../state';
import type { CreditAccount, Draft, Insight, Inventory, Kind, Ledger, Period, SupplierPrice } from '../types';
import { DataState, DataTable, Empty, formValues, kinds, Metric, Modal, Notice, PageTitle, Panel, PeriodSelect, Pill } from '../ui';
import { draftSummary } from '../voice/action-card';
import { QuickReview } from '../voice/quick-review';

function VoiceLink() {
  const {t}=useApp();
  return <Link className="btn btn-outline" to="/app/voice"><Mic size={17}/>{t('Open Voice Studio')}</Link>;
}

function LedgerPage() {
  const {t,language}=useApp();
  const [period,setPeriod]=useState<Period>('month');
  const [kind,setKind]=useState<Kind|'all'>('all');
  const state=useResource<Ledger>('/ledger?period='+period);
  return <><PageTitle title={t('Transactions')} description={localize(language,['Review recorded activity and the history of corrections and reversals.', 'பதிவுகளையும் திருத்தங்கள் மற்றும் மாற்றங்களின் வரலாற்றையும் பாருங்கள்.', 'दर्ज गतिविधि, सुधार और पलटे गए रिकॉर्ड देखें।'])}><VoiceLink/></PageTitle>
    <div className="filter-line"><PeriodSelect value={period} onChange={setPeriod}/><select value={kind} aria-label={t('Filter transactions')} onChange={event=>setKind(event.target.value as typeof kind)}>
      <option value="all">{t('View all')}</option>{(['sale','demand','credit','repayment','purchase'] as const).map(key=><option key={key} value={key}>{t(kinds[key])}</option>)}</select></div>
    <DataState state={state}>{data=><>
      <Panel title={t('History')} actions={<ReceiptText size={19}/>}><DataTable headers={[t('Date'),t('History'),t('Product')+' / '+t('Customer'),t('Quantity'),t('Amount (₹)'),t('Gross profit')]}
        rows={data.items.filter(item=>kind==='all'||item.type===kind).map(item=>[businessDate(item.day),<Pill color={item.type==='demand'?'amber':'neutral'}>{t(kinds[item.type])}</Pill>,<strong>{item.name}</strong>,item.quantity??'—',inr(item.amount),inr(item.profit)])}/></Panel>
      <Panel className="gap-top" title={t('Voice audit')} actions={<ClipboardList size={19}/>}><DataTable headers={[t('Date'),t('History'),t('Review actions'),t('Speech transcript')]}
        rows={data.audit.map(event=>[
          businessDate(event.timestamp,{day:'numeric',month:'short',hour:'2-digit',minute:'2-digit'}),
          <Pill color={event.action==='confirm'?'green':'neutral'}>{t(({confirm:'Confirmed',correct:'Edit',cancel:'Cancelled',reversal:'Reversed'} as Record<string,string>)[event.action]||event.action)}</Pill>,
          event.details.data?draftSummary(event.details.data,t):event.details.original?t(kinds[event.details.original]):event.details.kind?t(kinds[event.details.kind]):'—',
          <span className="ledger-transcript">{event.transcript||'—'}</span>,
        ])}/></Panel>
    </>}</DataState>
  </>;
}

function CreditPage() {
  const {t,language,inform}=useApp();
  const state=useResource<CreditAccount[]>('/credit');
  const [editor,setEditor]=useState<'credit'|'repayment'>();
  const [draft,setDraft]=useState<Draft>();
  const [reminder,setReminder]=useState<CreditAccount>();
  const close=()=>{setEditor(undefined);setDraft(undefined);};
  return <><PageTitle title={t('Customer Credit')} description={localize(language,['Track balances and repayments, and prepare respectful reminder drafts.', 'நிலுவை, திருப்பிச் செலுத்துதல் மற்றும் நினைவூட்டல் வரைவுகளை நிர்வகியுங்கள்.', 'बकाया और अदायगी देखें और विनम्र रिमाइंडर का मसौदा बनाएँ।'])}>
    <button type="button" className="btn btn-outline" onClick={()=>setEditor('repayment')}>{t('Repayment')}</button><button type="button" className="btn btn-primary" onClick={()=>setEditor('credit')}><Plus size={17}/>{t('Credit')}</button></PageTitle>
    <DataState state={state}>{accounts=><>
      <div className="metrics-grid"><Metric label={t('Outstanding credit')} value={accounts.reduce((sum,x)=>sum+x.balance,0)} icon={<Wallet size={20}/>}/>
        <Metric label={t('Overdue')} value={accounts.reduce((sum,x)=>sum+x.overdue,0)} icon={<ReceiptText size={20}/>} color="saffron"/></div>
      <div className="credit-grid gap-top">{accounts.map(account=><Panel title={account.name} key={account.id} actions={account.overdue>0?<Pill color="amber">{t('Overdue')}</Pill>:undefined}>
        <div className="credit-totals"><div><small>{t('Balance')}</small><strong>{inr(account.balance)}</strong></div><div><small>{t('Overdue')}</small><strong>{inr(account.overdue)}</strong></div>
          <div><small>{t('Days overdue')}</small><strong>{account.age_days}</strong></div></div>
        <DataTable headers={[t('Date'),t('History'),t('Amount (₹)'),t('Due date')]} rows={account.transactions.map(tx=>[businessDate(tx.day),t(kinds[tx.kind]),inr(tx.amount),businessDate(tx.due)])}/>
        {account.balance>0&&<button className="btn btn-small btn-outline gap-top" type="button" onClick={()=>setReminder(account)}>{t('Copy reminder')}</button>}
      </Panel>)}</div>
      {!accounts.length&&<Empty/>}
    </>}</DataState>
    {draft?<QuickReview draft={draft} close={close}/>:editor&&<Modal title={t(kinds[editor])} close={close}>
      <form className="form-stack" onSubmit={event=>{
        const fields=formValues(event),amount=toPaise(fields.amount);
        if(amount)setDraft({kind:editor,customer:fields.customer,amount,due:fields.due||undefined});
      }}>
        <label>{t('Customer')}<input required name="customer" maxLength={80} list="known-customers"/><datalist id="known-customers">{state.data?.map(person=><option key={person.id} value={person.name}/>)}</datalist></label>
        <label>{t('Amount (₹)')}<input name="amount" required type="number" min=".01" max="1000000" step=".01"/></label>
        {editor==='credit'&&<label>{t('Due date')}<input name="due" type="date"/></label>}
        <button className="btn btn-primary" type="submit">{t('Review actions')}</button>
      </form>
    </Modal>}
    {reminder&&<Modal title={t('Copy reminder')+' · '+reminder.name} close={()=>setReminder(undefined)}>
      <textarea className="reminder-text" rows={5} readOnly aria-label={t('Purchase reminder')} value={reminder.draft}/>
      <button className="btn btn-primary" onClick={()=>void navigator.clipboard.writeText(reminder.draft).then(()=>inform(t('Saved'))).catch(reason=>inform(errorMessage(reason),'error'))}>{t('Copy reminder')}</button>
    </Modal>}
  </>;
}

function SuppliersPage() {
  const {t,language}=useApp();
  const state=useResource<SupplierPrice[]>('/suppliers');
  const inventory=useResource<Inventory>('/inventory');
  const [product,setProduct]=useState('');
  const [open,setOpen]=useState(false);
  const [draft,setDraft]=useState<Draft>();
  const close=()=>{setOpen(false);setDraft(undefined);};
  return <><PageTitle title={t('Suppliers')} description={localize(language,['Compare recorded costs for the same product and pack size.', 'ஒரே பொருளும் அளவும் கொண்ட கொள்முதல் விலைகளை ஒப்பிடுங்கள்.', 'एक जैसे उत्पाद और पैक की दर्ज लागतों की तुलना करें।'])}>
    <button className="btn btn-primary" type="button" onClick={()=>setOpen(true)}><Plus size={17}/>{t('Supplier purchase')}</button></PageTitle>
    <DataState state={state}>{prices=><Panel title={t('Supplier purchase')} actions={<select aria-label={t('Product')} value={product} onChange={event=>setProduct(event.target.value)}>
      <option value="">{t('View all')}</option>{[...new Map(prices.map(x=>[x.product_id,x.product]))].map(([id,name])=><option key={id} value={id}>{name}</option>)}</select>}>
      <DataTable headers={[t('Product'),t('Supplier'),t('Current cost'),t('Previous cost'),t('Change'),t('Unit margin'),t('History')]}
        rows={prices.filter(x=>!product||String(x.product_id)===product).map(item=>[
          <div><strong>{item.product}</strong><small className="block muted">{item.size} · {item.unit}</small></div>,item.supplier,inr(item.current),inr(item.previous),
          item.change==null?'—':<Pill color={item.change>0?'amber':'neutral'}>{item.change>0?'+':''}{inr(item.change)} ({item.pct}%)</Pill>,inr(item.margin),
          <details><summary>{businessDate(item.date)}</summary><ul className="small-list">{item.history.map(x=><li key={x.id}>{businessDate(x.day)} · {x.quantity} × {inr(x.cost)}</li>)}</ul></details>,
        ])}/>
      <Notice>{localize(language,['Prices come from recorded purchases. Unit margin uses the current selling price and the supplier’s last recorded cost.',
        'விலைகள் கொள்முதல் பதிவுகளிலிருந்து. லாபம் தற்போதைய விற்பனை விலை மற்றும் கடைசி சப்ளையர் செலவில் கணக்கிடப்படுகிறது.',
        'कीमतें खरीद रिकॉर्ड से आती हैं। प्रति इकाई मार्जिन में मौजूदा बिक्री मूल्य और अंतिम दर्ज आपूर्ति लागत लगती है।'])}</Notice>
    </Panel>}</DataState>
    {draft?<QuickReview draft={draft} close={close}/>:open&&<Modal title={t('Supplier purchase')} close={close}>
      <DataState state={inventory}>{data=><form className="form-stack" onSubmit={event=>{
        const fields=formValues(event),cost=toPaise(fields.cost);
        if(cost)setDraft({kind:'purchase',supplier:fields.supplier,product_id:Number(fields.product),quantity:Number(fields.quantity),cost,expires:fields.expires||undefined});
      }}>
        <label>{t('Product')}<select name="product" required defaultValue=""><option value="" disabled>{t('Product')}</option>{data.products.map(item=><option key={item.id} value={item.id}>{item.name}</option>)}</select></label>
        <label>{t('Supplier')}<input name="supplier" required maxLength={80}/></label>
        <label>{t('Quantity')}<input name="quantity" required min={1} max={10000} type="number"/></label>
        <label>{t('Unit cost (₹)')}<input name="cost" required type="number" min=".01" max="1000000" step=".01"/></label>
        <label>{t('Expiry date')}<input name="expires" type="date"/></label><button className="btn btn-primary" type="submit">{t('Review actions')}</button>
      </form>}</DataState>
    </Modal>}
  </>;
}

function InsightsPage() {
  const {t,language}=useApp();
  const state=useResource<Insight[]>('/insights');
  const [draft,setDraft]=useState<Draft>();
  const [showAll,setShowAll]=useState(false);
  return <><PageTitle title={t('Business Insights')} description={localize(language,['Prioritize stock, supplier, expiry and credit decisions using your records.', 'பதிவுகளின் அடிப்படையில் இருப்பு, சப்ளையர், காலாவதி மற்றும் கடனுக்கு முன்னுரிமை தருங்கள்.',
    'अपने रिकॉर्ड से स्टॉक, आपूर्ति, समाप्ति और उधार के फ़ैसलों को प्राथमिकता दें।'])}><VoiceLink/></PageTitle>
    <div className="filter-line"><label className="check-label"><input type="checkbox" checked={showAll} onChange={event=>setShowAll(event.target.checked)}/>{t('View all')}</label></div>
    <DataState state={state}>{items=>{
      const alerts=items.filter(item=>showAll||item.state==='open');
      return alerts.length?<div className="credit-grid">{alerts.map(item=>{
        const copy=insightCopy(item,language);
        return <Panel className="insight" key={item.key} title={copy.title} actions={<span className="section-icon"><ShieldCheck size={20}/></span>}>
          <p>{copy.description}</p><div className="flex-actions"><Pill color={item.severity>=3?'amber':'neutral'}>{item.state==='open'?t(item.severity>=3?'High priority':'Review actions'):t(item.state==='accepted'?'Accepted':'Dismissed')}</Pill>
          {item.state==='open'&&(['accepted','dismissed'] as const).map(status=><button className={`btn btn-small ${status==='accepted'?'btn-outline':'btn-text'}`} type="button" key={status} onClick={()=>setDraft({kind:'decision',key:item.key,state:status})}>{t(status==='accepted'?'Accept':'Dismiss')}</button>)}</div>
        </Panel>;
      })}</div>:<Empty label={t('All clear for now')}/>;
    }}</DataState>
    {draft&&<QuickReview draft={draft} close={()=>setDraft(undefined)}/>}
  </>;
}

export default function Business({view}: {view:'ledger'|'credit'|'suppliers'|'insights'}) {
  return view==='ledger'?<LedgerPage/>:view==='credit'?<CreditPage/>:view==='suppliers'?<SuppliersPage/>:<InsightsPage/>;
}
