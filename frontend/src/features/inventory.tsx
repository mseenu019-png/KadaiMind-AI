import { useState } from 'react';
import { Boxes, CalendarClock, CircleAlert, Mic, Plus } from 'lucide-react';
import { Link } from 'react-router-dom';
import { api, errorMessage } from '../api';
import { businessDate, inr, toPaise } from '../format.mjs';
import { descriptions, localize } from '../i18n';
import { useApp, useResource } from '../state';
import type { Batch, Draft, Inventory, Product } from '../types';
import { DataState, DataTable, Failure, formValues, Metric, Modal, Notice, PageTitle, Panel, Pill } from '../ui';
import { QuickReview } from '../voice/quick-review';

function ProductForm({close, product}: {close:()=>void;product?:Product}) {
  const {t,inform,refresh}=useApp();
  const [error,setError]=useState('');
  const [busy,setBusy]=useState(false);
  async function save(values:Record<string,string>) {
    setBusy(true);setError('');
    try {
      if(product)await api('/inventory/products/'+product.id+'/aliases','POST',{alias:values.alias});
      else await api('/inventory/products','POST',{
        name:values.name,category:values.category,brand:values.brand,size:values.size,unit:values.unit,
        price:toPaise(values.price),cost:toPaise(values.cost),low_stock:Number(values.low_stock),
        shelf_days:Number(values.shelf_days),lead_days:Number(values.lead_days),
      });
      refresh();inform(t('Saved'));close();
    }catch(reason){setError(errorMessage(reason));}finally{setBusy(false);}
  }
  return <Modal title={t(product?'Add alias':'Add product')+(product?' · '+product.name:'')} close={close}>
    {error&&<Failure message={error}/>}
    <form className="inline-form modal-form" onSubmit={event=>void save(formValues(event))}>
      {product?<label>{t('Local product name')}<input name="alias" required maxLength={80} placeholder="e.g. paal"/></label>:
        <>
          <label>{t('Product')}<input name="name" required maxLength={80}/></label><label>{t('Category')}<input name="category" required maxLength={40}/></label>
          <label>{t('Brand')}<input name="brand" required maxLength={40}/></label><label>{t('Size')}<input name="size" required maxLength={30} placeholder="500 ml"/></label>
          <label>{t('Unit')}<input name="unit" required maxLength={20} placeholder="packet"/></label>
          <label>{t('Selling price (₹)')}<input name="price" type="number" min=".01" max="1000000" step=".01"/></label>
          <label>{t('Unit cost (₹)')}<input name="cost" type="number" min=".01" max="1000000" step=".01"/></label>
          <label>{t('Low stock')}<input name="low_stock" type="number" required min={1} max={10000} defaultValue={5}/></label>
          <label>{t('Shelf life (days)')}<input name="shelf_days" type="number" required min={1} max={1000} defaultValue={30}/></label>
          <label>{t('Lead time')}<input name="lead_days" type="number" required min={1} max={30} defaultValue={1}/></label>
        </>}
      <button className="btn btn-primary" type="submit" disabled={busy}>{t('Save')}</button>
    </form>
  </Modal>;
}

function StockForm({product,close}: {product:Product;close:()=>void}) {
  const {t}=useApp();
  const [kind,setKind]=useState<'inventory'|'stock_update'>('inventory');
  const [draft,setDraft]=useState<Draft>();
  if(draft)return <QuickReview draft={draft} close={close}/>;
  return <Modal title={t('Update stock')+' · '+product.name} close={close}>
    <form className="form-stack" onSubmit={event=>{
      const fields=formValues(event);
      setDraft({kind,product_id:product.id,
        ...(kind==='inventory'?{quantity:Number(fields.quantity),cost:toPaise(fields.cost)}:{stock_target:Number(fields.quantity)}),
        expires:fields.expires||undefined});
    }}>
      <label>{t('Update stock')}<select value={kind} onChange={event=>setKind(event.target.value as typeof kind)}>
        <option value="inventory">{t('Receive stock')}</option><option value="stock_update">{t('Stock correction')}</option></select></label>
      <label>{t(kind==='inventory'?'Quantity':'New stock count')}<input key={kind} name="quantity" type="number" min={kind==='inventory'?1:0} max={10000} defaultValue={kind==='inventory'?1:product.stock} required/></label>
      {kind==='inventory'&&<label>{t('Unit cost (₹)')}<input name="cost" type="number" min=".01" max="1000000" step=".01" defaultValue={product.cost!=null?product.cost/100:undefined}/></label>}
      <label>{t('Expiry date')}<input name="expires" type="date"/></label>
      <button className="btn btn-primary" type="submit">{t('Review actions')}</button>
    </form>
  </Modal>;
}

function WasteForm({batch,close}: {batch:Batch;close:()=>void}) {
  const {t}=useApp();
  const [draft,setDraft]=useState<Draft>();
  if(draft)return <QuickReview draft={draft} close={close}/>;
  return <Modal title={t('Record stock loss')+' · '+batch.product} close={close}>
    <form className="form-stack" onSubmit={event=>{
      const fields=formValues(event);
      setDraft({kind:'waste',product_id:batch.product_id,batch_id:batch.id,quantity:Number(fields.quantity),waste_state:fields.reason as 'damaged'|'expired'});
    }}>
      <label>{t('Reason')}<select name="reason"><option value="damaged">{t('Damaged')}</option><option value="expired">{t('Expired')}</option></select></label>
      <label>{t('Quantity')}<input name="quantity" type="number" min={1} max={Math.min(10000,batch.quantity)} defaultValue={1} required/></label>
      <button className="btn btn-primary" type="submit">{t('Review actions')}</button>
    </form>
  </Modal>;
}

export default function InventoryPage({expiryOnly=false}: {expiryOnly?:boolean}) {
  const {t,language}=useApp();
  const state=useResource<Inventory>('/inventory');
  const [active,setActive]=useState<{type:'add'|'stock'|'alias'; product?:Product}>();
  const [query,setQuery]=useState('');
  const [waste,setWaste]=useState<Batch>();
  return <>
    <PageTitle title={t(expiryOnly?'Expiry & Waste':'Inventory')} description={localize(language,descriptions.inventory)}>
      {!expiryOnly&&<button type="button" className="btn btn-primary" onClick={()=>setActive({type:'add'})}><Plus size={18}/>{t('Add product')}</button>}
    </PageTitle>
    <DataState state={state}>{data=><>
      <div className="metrics-grid">
        <Metric label={t('Low stock')} value={String(data.low.length)} icon={<Boxes size={20}/>}/>
        <Metric label={t('Expiring')} value={String(data.expiry.filter(item=>item.state==='expiring').reduce((total,item)=>total+item.quantity,0))} icon={<CalendarClock size={20}/>} color="saffron"/>
        <Metric label={t('Value at risk')} value={data.risk_total} note={t('Purchase cost')} icon={<CircleAlert size={20}/>} color="saffron"/>
      </div>
      {!expiryOnly&&<Panel className="gap-top" title={t('Inventory')} actions={<input type="search" className="table-filter" aria-label={t('Search products')} placeholder={t('Search products')} value={query} onChange={event=>setQuery(event.target.value)}/>}>
        <DataTable headers={[t('Product'),t('Category'),t('Size'),t('In stock'),t('Selling price (₹)'),t('Unit cost (₹)'),'']}
          rows={data.products.filter(p=>[p.name,p.category,p.brand].some(value=>value.toLocaleLowerCase().includes(query.trim().toLocaleLowerCase()))).map(p=>[
            <div><strong>{p.name}</strong><small className="block muted">{p.brand}</small></div>,p.category,p.size,
            <Pill color={p.stock<=p.low_stock?'amber':'green'}>{p.stock} {p.unit}</Pill>,inr(p.price),inr(p.cost),
            <div className="flex-actions"><button className="btn btn-small btn-outline" onClick={()=>setActive({type:'stock',product:p})}>{t('Update stock')}</button><button className="btn btn-small btn-text" onClick={()=>setActive({type:'alias',product:p})}>{t('Add alias')}</button></div>
          ])}/>
      </Panel>}
      <Panel className="gap-top" title={t('Expiry alerts')}>
        <DataTable headers={[t('Product'),t('Quantity'),t('Date'),t('Expiry date'),t('Value at risk'),t('History')]}
          rows={data.expiry.map(item=>[<strong>{item.product}</strong>,item.quantity,businessDate(item.purchased),businessDate(item.expires),inr(item.value),
            <Pill color={item.state==='expiring'?'amber':'red'}>{t(item.state[0].toUpperCase()+item.state.slice(1))}</Pill>])}/>
        <Notice>{localize(language,['Keep the earliest-expiry saleable batch in front. Expired or damaged goods are excluded from available stock.','முதலில் காலாவதியாகும் நல்ல இருப்பை முன் வையுங்கள். காலாவதியான அல்லது சேதமடைந்த பொருட்கள் விற்பனை இருப்பில் சேராது.','सबसे पहले समाप्त होने वाला बिक्री योग्य बैच आगे रखें। समाप्त या क्षतिग्रस्त सामान उपलब्ध स्टॉक में शामिल नहीं है।'])}</Notice>
      </Panel>
      <Panel className="gap-top" title={t('Inventory batches')} actions={<Link className="btn btn-small btn-outline" to="/app/voice"><Mic size={16}/>{t('Open Voice Studio')}</Link>}>
        <DataTable headers={[t('Product'),t('Quantity'),t('Purchase cost'),t('Date'),t('Expiry date'),'']}
          rows={data.batches.map(batch=>[batch.product,batch.quantity,inr(batch.cost),businessDate(batch.purchased),businessDate(batch.expires),
            batch.status==='active'?<button className="btn btn-small btn-outline" onClick={()=>setWaste(batch)}>{t('Record stock loss')}</button>:
            <Pill color="red">{t(batch.status==='damaged'?'Damaged':'Expired')}</Pill>])}/>
      </Panel>
    </>}</DataState>
    {active?.type==='stock'&&active.product&&<StockForm product={active.product} close={()=>setActive(undefined)}/>}
    {(active?.type==='add'||active?.type==='alias')&&<ProductForm product={active.product} close={()=>setActive(undefined)}/>}
    {waste&&<WasteForm batch={waste} close={()=>setWaste(undefined)}/>}
  </>;
}
