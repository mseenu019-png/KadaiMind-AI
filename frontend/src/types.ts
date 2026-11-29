import type { Language } from './i18n';

export type Period = 'today' | 'week' | 'month';
export type Source = 'typed' | 'speech' | 'demo';
export type Kind = 'demand' | 'sale' | 'credit' | 'repayment' | 'inventory' | 'stock_update' | 'purchase' | 'reminder' | 'recovery' | 'undo' | 'decision' | 'waste' | 'price_update';
export type Status = 'pending' | 'confirmed' | 'cancelled' | 'reversed';
export interface Shop {
  name: string; kind: string; demo: boolean; language: Language; theme: 'light' | 'dark'; quick_voice: boolean; queue_scope: string; enhanced_ai: boolean;
}
export interface Draft {
  kind: Kind; product_id?: number; product_name?: string; customer?: string; customer_id?: number;
  customer_choices?: {id: number; name: string}[]; quantity?: number; customers?: number; stock_target?: number;
  reason?: string; amount?: number; cost?: number; price?: number; price_before?: number; supplier?: string; due?: string;
  expires?: string; demand_id?: number; batch_id?:number; waste_state?:'expired'|'damaged'; accepted?: boolean; target?: string; uncertain?: boolean;
  key?: string; state?: 'accepted' | 'dismissed';
}
export interface Operation {
  id: string; session_id: string; kind: Kind; data: Draft; version: number; status: Status;
  missing: string[]; question: string | null;
  preview: {estimated_revenue?: number | null; estimated_profit?: number | null; target_kind?: Kind; target_data?: Draft};
  result: {estimated_revenue?: number | null; estimated_profit?: number | null; balance?: number; revenue?: number; product?: string; [key: string]: unknown} | null;
}
export type Selection = Pick<Operation, 'id' | 'version'>;
export interface ShopObservation {
  product_id:number; product:string; unit:string; available:number; price:number|null; requested?:number; shortfall?:number;
}
export interface VoiceChoice {label:string; transcript:string}
export interface QueryAnswer {
  type: 'briefing' | 'stock' | 'plan' | 'suppliers' | 'metric' | 'price' | 'availability' | 'clarification' | 'order';
  text: string; budget?: number; product_id?:number|null; quantity?:number|null; shop?:ShopObservation|null; choices?:VoiceChoice[];
}
export interface VoiceSession {id: string; language: Language; source: Source; transcript: string; operations: Operation[]; queries: QueryAnswer[]; warnings: string[]; mode: string; reply?:string }
export interface Product {
  id: number; name: string; category: string; brand: string; size: string; unit: string; price: number | null;
  cost: number | null; low_stock: number; shelf_days: number; lead_days: number; stock: number;
}
export interface Batch {
  id: number; product_id: number; product: string; quantity: number; cost: number | null;
  purchased: string; expires: string | null; status: string;
}
export interface Expiry {
  id: number; product_id: number; product: string; quantity: number; purchased: string; expires: string | null;
  state: 'expiring' | 'expired' | 'damaged'; days: number | null; value: number | null;
}
export interface Inventory {products: Product[]; batches: Batch[]; expiry: Expiry[]; low: Product[]; risk_total: number}
export interface DemandEntry {
  id: number; product_id: number | null; product_name: string; quantity: number; customers: number | null;
  reason: string; day: string; outstanding: number; recovered: number; estimated_revenue: number | null;
  estimated_profit: number | null; category: string;
}
export interface Alternative {id: number; name: string; brand: string; size: string; unit: string; price: number; available: number; max_quantity: number; nearest_expiry: string | null}
export interface Trend {date: string; sales: number; missed: number; demand: number}
export interface DemandReport {
  items: DemandEntry[]; quantity: number; outstanding: number; recovered: number; estimated_revenue: number;
  estimated_profit: number; unpriced: number; unknown_margin: number; by_category: Record<string,number>;
  by_reason: Record<string, number>; by_product: [string,number][]; trend: Trend[];
  recovery_log: {id: number; demand_id: number; quantity: number; accepted: boolean; sale_id: number | null; product: string}[];
}
export interface Transaction {id: number; type: Kind; name: string; day: string; quantity: number | null; amount: number | null; profit: number | null; source?: string}
export interface Insight {
  key: string; type: 'restock' | 'rotate' | 'overstock' | 'supplier' | 'margin' | 'credit'; severity: number;
  amount: number; state: 'open' | 'accepted' | 'dismissed'; facts: {product?: string; quantity?: number; daily?: number; stock?: number; days?: number; supplier?: string; pct?: number; margin?: number; old_margin?: number}
}
export interface Dashboard {
  date: string; period: Period; totals: {sales:number; missed_revenue:number; missed_profit:number; gross_profit:number; sales_missing_cost:number; credit:number};
  trend: Trend[]; low: Product[]; expiry: Expiry[]; risk_total: number; top: [string,number][]; recent: Transaction[];
  unpriced: number; recommendations: Insight[];
  voice_activity?: {id:number; kind:Kind; source:'speech'|'typed'; at:string; product:string|null; price:number|null; price_before:number|null; quantity:number|null}[];
}
export interface Forecast {
  id: number; name: string; unit: string; stock: number; price: number | null; cost: number | null; shelf_days: number;
  lead_days: number; stock_at_arrival: number; horizon: number; target: number; expiry_units: number; daily_sales: number;
  daily_unmet: number; daily: number; quantity: number; sample: number; low_confidence: boolean;
}
export interface Plan {
  budget: number; spent: number; remaining: number; estimated_profit: number;
  items: (Forecast & {recommended_units:number; spend:number; estimated_profit:number})[];
  reminders: {id: number; quantity: number; due: string; name: string}[];
}
export interface CreditAccount {
  id:number; name:string; balance:number; overdue:number; oldest:string | null; age_days:number; draft:string;
  transactions:{id:number; amount:number; kind:'credit'|'repayment'; day:string; due:string|null; sale_id:number|null}[];
}
export interface SupplierPrice {
  product_id:number; product:string; size:string; unit:string; supplier:string; lead_days:number; current:number;
  previous:number|null; change:number|null; pct:number|null; margin:number|null; previous_margin:number|null; date:string;
  history:{id:number; quantity:number; cost:number; day:string}[];
}
export interface Ledger {items:Transaction[]; audit:{id:number; operation_id:string | null; action:string; transcript:string; details:{kind?:Kind; data?:Draft; original?:Kind}; timestamp:string}[]}
export interface Simulation {
  product:Forecast; purchased:number; demand:number; cost:number; price:number; sold:number; additional_sold:number;
  purchase_cost:number; revenue_change:number; gross_profit_change:number; at_risk:number; baseline_at_risk:number; remaining_budget:number|null;
}
