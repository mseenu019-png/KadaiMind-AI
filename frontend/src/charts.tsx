import { Area, AreaChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { businessDate, inr } from './format.mjs';
import { useApp } from './state';
import type { Trend } from './types';

export function TrendChart({ data, demandOnly=false }: {data:Trend[];demandOnly?:boolean}) {
  const { t }=useApp();
  const series=demandOnly?[['demand',t('Unmet demand'),'#d39a49']]:[['sales',t('Recorded sales'),'#23856d'],['missed',t('Missed revenue'),'#d39a49']];
  return <>
    <div className="chart-key">{series.map(([key,name,color])=><span key={key}><i style={{background:color}}/>{name}</span>)}</div>
    <div className="chart-canvas" role="img" aria-label={series.map(series=>series[1]).join(', ')}>
      <ResponsiveContainer width="100%" height="100%" minWidth={0} minHeight={0}>
        <AreaChart data={data} margin={{left:0,right:14,top:10,bottom:0}}>
          <defs>{series.map(([key,,color])=><linearGradient key={key} id={`trend-${key}`} x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stopColor={color} stopOpacity=".22"/><stop offset="100%" stopColor={color} stopOpacity=".015"/></linearGradient>)}</defs>
          <CartesianGrid stroke="var(--line)" vertical={false} strokeDasharray="3 5"/>
          <XAxis dataKey="date" tickLine={false} axisLine={false} tick={{fontSize:11,fill:'var(--muted)'}} tickFormatter={value=>businessDate(value)}
            minTickGap={30} tickMargin={11} padding={{left:data.length===1?12:3,right:8}}/>
          <YAxis tickLine={false} axisLine={false} width={demandOnly?36:66} tick={{fontSize:11,fill:'var(--muted)'}} tickFormatter={value=>demandOnly?String(value):inr(value)} allowDecimals={false}/>
          <Tooltip contentStyle={{background:'var(--surface)',borderColor:'var(--line)',borderRadius:'12px',color:'var(--text)'}} labelFormatter={value=>businessDate(value)}
            formatter={(value:number,name:string)=>[demandOnly?String(value):inr(value),series.find(item=>item[0]===name)?.[1]||name]}/>
          {series.map(([key,,color])=><Area key={key} type="monotone" dataKey={key} stroke={color} strokeWidth={2.6}
            isAnimationActive={false} fill={`url(#trend-${key})`} dot={data.length===1?{r:5,fill:color,stroke:'var(--surface)',strokeWidth:2}:false}/>)}
        </AreaChart>
      </ResponsiveContainer>
    </div>
    <details className="chart-data"><summary>{t('View all')} · {t('Date')}</summary>
      <ul>{data.map(row=><li key={row.date}>{businessDate(row.date)} · {demandOnly?row.demand:inr(row.sales)+' / '+inr(row.missed)}</li>)}</ul>
    </details>
  </>;
}
