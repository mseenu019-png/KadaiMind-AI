import { useState } from 'react';
import { CalendarClock, CircleDollarSign, FlaskConical, Mic, ShoppingBasket, TrendingUp, Wallet } from 'lucide-react';
import { Link, useSearchParams } from 'react-router-dom';
import { api, errorMessage } from '../api';
import { businessDate, inr, toPaise } from '../format.mjs';
import { descriptions, localize } from '../i18n';
import { useApp, useResource } from '../state';
import type { Forecast, Inventory, Plan, Simulation } from '../types';
import { DataState, DataTable, DetailLink, Failure, formValues, Metric, Notice, PageTitle, Panel, Pill } from '../ui';

function ForecastTable({items}: {items:Forecast[]}) {
  const {t,language}=useApp();
  return <DataTable headers={[t('Product'),t('Forecast per day'),t('In stock'),t('Lead time'),t('Suggested purchase')]}
    rows={items.map(item=>[<div><strong>{item.name}</strong>{item.low_confidence&&<small className="block"><Pill color="amber">{t('Low data')}</Pill></small>}</div>,
      <details><summary>{item.daily} {item.unit}</summary><small>{localize(language,[`${item.daily_sales} sales + ${item.daily_unmet} unrecovered units per day. ${item.sample} of 14 days observed.`,
        `தினசரி ${item.daily_sales} விற்பனை + ${item.daily_unmet} நிறைவேறாதவை. 14 இல் ${item.sample} நாள் பதிவுகள்.`,
        `प्रतिदिन ${item.daily_sales} बिक्री + ${item.daily_unmet} बाकी इकाइयाँ। 14 में से ${item.sample} दिन का डेटा।`])}</small></details>,
      item.stock,item.lead_days+' '+t('Days').toLowerCase(),item.quantity+' '+item.unit])}/>;
}

function ForecastPage() {
  const {t,language}=useApp();
  const state=useResource<Forecast[]>('/forecast');
  const intro=localize(language,['Recent sales and unrecovered requests show how much stock you may need.',
    'சமீபத்திய விற்பனையும் நிறைவேறாத தேவையும் உங்கள் இருப்புத் தேவையைக் காட்டுகின்றன.',
    'हाल की बिक्री और बाकी माँग से ज़रूरी स्टॉक का अनुमान मिलता है।']);
  return <><PageTitle title={t('Forecast')} description={intro}><Link className="btn btn-primary" to="/app/planner"><ShoppingBasket size={17}/>{t('Open purchase planner')}</Link></PageTitle>
    <Panel title={t('Forecast per day')}><DataState state={state}>{items=><ForecastTable items={items}/>}</DataState></Panel>
    <Notice>{localize(language,['The last 14 completed days are weighted from 14 (most recent) to 1 (oldest). A suggested purchase covers the shorter of shelf life or lead time plus one day, minus projected saleable stock on arrival.',
      'முடிந்த 14 நாட்களை சமீபத்திய நாளிலிருந்து அதிக எடையுடன் கணக்கிடுகிறோம். காலத்தையும் வரும் நாள் இருப்பையும் கொண்டு வாங்க வேண்டிய அளவு பரிந்துரைக்கப்படுகிறது.',
      'पिछले 14 पूरे दिनों में नवीनतम दिन को सबसे ज़्यादा भार दिया जाता है। आपूर्ति समय, शेल्फ़ लाइफ़ और पहुँचने पर बिक्री योग्य स्टॉक से खरीद तय होती है।'])}</Notice>
  </>;
}

function PlanPage() {
  const { t,language }=useApp();
  const [params,setParams]=useSearchParams();
  const parsed=Number(params.get('budget'));
  const budget=Number.isInteger(parsed)&&parsed>=1&&parsed<=100000000?parsed:200000;
  const capProduct=Number(params.get('product')), capQuantity=Number(params.get('quantity'));
  const cap=capProduct>0 && Number.isInteger(capProduct) && params.has('quantity') && capQuantity>=0 && capQuantity<=10000 && Number.isInteger(capQuantity)?'&product='+capProduct+'&quantity='+capQuantity:'';
  const state=useResource<Plan>('/planner?budget='+budget+cap);
  const [budgetError,setBudgetError]=useState('');
  return <>
    <PageTitle title={t('Purchase Planner')} description={localize(language,descriptions.planner)}>
      <Link className="btn btn-outline" to="/app/voice"><Mic size={17}/>{t('Open Voice Studio')}</Link>
    </PageTitle>
    <Panel className="budget-panel">
      <form className="inline-form" key={budget+cap} onSubmit={event=>{
        const values=formValues(event),amount=toPaise(values.budget);
        if(!amount){setBudgetError('Enter a budget from ₹0.01 to ₹10,00,000.');return;}
        setBudgetError('');setParams({budget:String(amount)});
      }}><label>{t('Budget (₹)')}<input name="budget" type="number" min=".01" max="1000000" step=".01" required defaultValue={budget/100}/></label>
        <button type="submit" className="btn btn-primary"><ShoppingBasket size={17}/>{t('Generate plan')}</button></form>
      {budgetError&&<Failure message={budgetError}/>}
    </Panel>
    <DataState state={state}>{data=><>
      <div className="metrics-grid gap-top">
        <Metric label={t('Available budget')} value={data.budget} icon={<Wallet size={20}/>}/>
        <Metric label={t('Purchase cost')} value={data.spent} icon={<ShoppingBasket size={20}/>}/>
        <Metric label={t('Budget remaining')} value={data.remaining} icon={<CircleDollarSign size={20}/>}/>
        <Metric label={t('Potential gross profit')} value={data.estimated_profit} note={t('Estimated')} color="saffron" icon={<TrendingUp size={20}/>}/>
      </div>
      <Panel className="gap-top" title={t('Suggested purchase')} actions={<DetailLink to="/app/forecast">{t('Forecast')}</DetailLink>}>
        <DataTable headers={[t('Product'),t('Buy'),t('Purchase cost'),t('Potential gross profit'),t('Recommendation')]}
          rows={data.items.map(item=>[<strong>{item.name}</strong>,item.recommended_units+' '+item.unit,inr(item.spend),inr(item.estimated_profit),
            <span>{item.daily} {t('Forecast per day').toLowerCase()} · {item.stock_at_arrival} {t('Remaining stock at arrival').toLowerCase()} · {item.horizon} {t('Days').toLowerCase()}{item.low_confidence&&<> · <Pill color="amber">{t('Low data')}</Pill></>}</span>])}/>
        <Notice>{localize(language,['Lines are prioritized by unmet demand, total demand, margin, and expiry exposure. Gross profit assumes every recommended unit sells at its current list price.',
          'நிறைவேறாத தேவை, மொத்த தேவை, லாபம், காலாவதி ஆபத்து ஆகியவற்றுக்கு ஏற்ப முன்னுரிமை. பரிந்துரைக்கப்பட்டவை அனைத்தும் பட்டியல் விலையில் விற்கும் என்ற மதிப்பீடு.',
          'बाकी माँग, कुल माँग, मार्जिन और समाप्ति जोखिम से प्राथमिकता तय होती है। लाभ का अनुमान मानता है कि सभी सुझाई गई इकाइयाँ मौजूदा कीमत पर बिकेंगी।'])}</Notice>
      </Panel>
      <Panel className="gap-top" title={t('Purchase reminder')} actions={<CalendarClock size={21}/>}><DataTable headers={[t('Product'),t('Quantity'),t('Due date')]}
        rows={data.reminders.map(item=>[<strong>{item.name}</strong>,item.quantity,businessDate(item.due)])}/></Panel>
    </>}</DataState>
  </>;
}

function SimulationPage() {
  const {t,language}=useApp();
  const items=useResource<Inventory>('/inventory');
  const [data,setData]=useState<Simulation>();
  const [error,setError]=useState('');
  const [working,setWorking]=useState(false);
  async function run(values:Record<string,string>) {
    setError('');setWorking(true);
    try {
      setData(await api<Simulation>('/simulator','POST',{
        product_id:Number(values.product),additional_units:Number(values.units),
        supplier_cost:toPaise(values.cost),selling_price:toPaise(values.price),budget:toPaise(values.budget),
      }));
    }catch(reason){setError(errorMessage(reason));}finally{setWorking(false);}
  }
  return <><PageTitle title={t('What-if Simulator')} description={localize(language,['Compare a price or purchase change against your current stock and forecast.',
    'விலை அல்லது கொள்முதல் மாற்றத்தை இருப்பு மற்றும் கணிப்புடன் ஒப்பிடுங்கள்.','कीमत या खरीद में बदलाव की तुलना मौजूदा स्टॉक और पूर्वानुमान से करें।'])}/>
    <Panel><DataState state={items}>{inventory=><form className="inline-form" onSubmit={event=>void run(formValues(event))}>
      <label>{t('Product')}<select name="product" required defaultValue=""><option value="" disabled>{t('Product')}</option>
        {inventory.products.filter(item=>item.price!=null&&item.cost!=null).map(item=><option key={item.id} value={item.id}>{item.name}</option>)}</select></label>
      <label>{t('Additional units')}<input name="units" required type="number" min={0} max={10000} defaultValue={10}/></label>
      {([['cost','Unit cost (₹)'],['price','Selling price (₹)'],['budget','Budget (₹)']] as const).map(([key,label])=><label key={key}>{t(label)}<input name={key} type="number" min=".01" max="1000000" step=".01"/></label>)}
      <button type="submit" className="btn btn-primary" disabled={working}><FlaskConical size={17}/>{t('Run simulation')}</button>
    </form>}</DataState></Panel>
    {error&&<Failure message={error}/>}
    {data&&<><div className="metrics-grid gap-top">
      <Metric label={t('Revenue change')} value={data.revenue_change} icon={<TrendingUp size={20}/>}/>
      <Metric label={t('Gross profit change')} value={data.gross_profit_change} icon={<CircleDollarSign size={20}/>}/>
      <Metric label={t('Purchase cost')} value={data.purchase_cost} icon={<ShoppingBasket size={20}/>}/>
      <Metric label={t('Value at risk')} value={data.at_risk} note={t('Estimated')} color="saffron" icon={<Wallet size={20}/>}/>
      </div><Panel className="gap-top" title={data.product.name}><p>{data.purchased} units at {inr(data.cost)}. Estimated {data.sold} sales at {inr(data.price)} over {data.product.horizon} days against {data.demand} forecast units.</p>
      <p className="muted">The model caps sales at forecast demand. New unsold units are valued at the simulated cost. Existing units keep their current cost.</p></Panel></>}
  </>;
}

export default function Planning({view}: {view:'planner'|'forecast'|'simulator'}) {
  return view==='planner'?<PlanPage/>:view==='forecast'?<ForecastPage/>:<SimulationPage/>;
}
