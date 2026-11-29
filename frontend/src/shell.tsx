import { useEffect, useState } from 'react';
import { Activity, Boxes, CalendarClock, ChartNoAxesCombined, CircleHelp, FlaskConical, LayoutDashboard, Menu, Mic, Moon, ReceiptText, Settings, ShoppingBasket, Store, Sun, TrendingUp, Truck, Wallet, Wifi, WifiOff, X } from 'lucide-react';
import { Link, NavLink, Outlet, useLocation } from 'react-router-dom';
import { errorMessage } from './api';
import { useApp } from './state';
import { Brand, Failure, LanguageSelect, Loading } from './ui';

export const nav = [
  {path:'/app', title:'Overview', mobileTitle:'Shop summary', Icon:LayoutDashboard},
  {path:'/app/voice', title:'Voice Studio', mobileTitle:'Voice', Icon:Mic},
  {path:'/app/demand', title:'Invisible Revenue', Icon:ChartNoAxesCombined},
  {path:'/app/inventory', title:'Inventory', Icon:Boxes},
  {path:'/app/planner', title:'Purchase Planner', Icon:ShoppingBasket},
  {path:'/app/ledger', title:'Transactions', Icon:ReceiptText},
  {path:'/app/credit', title:'Customer Credit', Icon:Wallet},
  {path:'/app/suppliers', title:'Suppliers', Icon:Truck},
  {path:'/app/forecast', title:'Forecast', Icon:TrendingUp},
  {path:'/app/expiry', title:'Expiry & Waste', Icon:CalendarClock},
  {path:'/app/insights', title:'Business Insights', Icon:Activity},
  {path:'/app/simulator', title:'What-if Simulator', Icon:FlaskConical},
  {path:'/app/settings', title:'Settings', Icon:Settings},
  {path:'/app/help', title:'Demo & Help', Icon:CircleHelp},
];

export function ShopShell() {
  const { shop, open, t, online, jobs, preferences, inform, language } = useApp();
  const location = useLocation();
  const [error,setError] = useState('');
  const [menu,setMenu] = useState(false);
  const start=()=>{setError('');void open().catch(error=>setError(errorMessage(error)));};
  useEffect(()=>{if (!shop) start();},[shop,open,online]);
  useEffect(()=>{setMenu(false);window.scrollTo({top:0});},[location.pathname]);
  const current = nav.find(item=>item.path===location.pathname);
  const update = (next: Parameters<typeof preferences>[0]) => void preferences(next).catch(error=>inform(errorMessage(error),'error'));
  const navLink = ({path,title,mobileTitle,Icon}: typeof nav[number], compact=false) =>
    <NavLink end={path==='/app'} key={path} to={path} aria-label={t(title)}><Icon size={19}/><span>{t(compact&&language!=='en'&&mobileTitle?mobileTitle:title)}</span></NavLink>;
  if (!shop) return <main className="gate"><Brand/>{error?<Failure message={error} retry={start}/>:<Loading/>}</main>;
  return <div className="shop-shell">
    <a className="skip-link" href="#main-content">Skip to content</a>
    <aside className={'sidebar '+(menu?'sidebar-open':'')} aria-label="Shop navigation">
      <div className="sidebar-brand"><Brand to="/app" dark/><button className="icon-btn sidebar-close" onClick={()=>setMenu(false)} aria-label="Close navigation"><X size={23}/></button></div>
      <div className="sidebar-shop"><span className="shop-icon"><Store size={20}/></span><div><strong>{shop.name}</strong><span>{shop.demo?t('Demo shop'):t('Shop profile')}</span></div></div>
      <nav className="side-links"><p>{t('Everyday tasks')}</p>{nav.slice(0,5).map(item=>navLink(item))}<p>{t('Records and reports')}</p>{nav.slice(5,12).map(item=>navLink(item))}<p>{t('Help and settings')}</p>{nav.slice(12).map(item=>navLink(item))}</nav>
      <Link to="/" className="side-home" aria-label="KadaiMind AI landing page">KadaiMind AI <small>·</small> Home</Link>
    </aside>
    {menu && <button className="sidebar-backdrop" onClick={()=>setMenu(false)} aria-label="Close navigation"/>}
    <div className="shop-content">
      <header className="app-topbar"><div className="crumb"><button className="icon-btn mobile-menu" aria-label="Open menu" onClick={()=>setMenu(true)}><Menu size={23}/></button><span className="crumb-shop">{shop.name}</span><span className="crumb-divider">/</span><strong>{t(current?.title || 'Overview')}</strong></div>
        <div className="top-controls"><span className={`network ${online?'connected':'disconnected'}`} aria-live="polite">{online?<Wifi size={16}/>:<WifiOff size={16}/>}<span>{online?t('Online'):t('Offline')}</span>{jobs.length>0 && <b title={t('Sync pending')}>{jobs.length}</b>}</span>
          <LanguageSelect className="compact-select" value={language} label={t('Language')} onChange={value=>update({language:value})}/>
          <button className="icon-btn theme-toggle" type="button" aria-label={t('Theme')} title={t('Theme')} onClick={()=>update({theme:shop.theme==='dark'?'light':'dark'})}>{shop.theme==='dark'?<Sun size={19}/>:<Moon size={19}/>}</button>
        </div>
      </header>
      <main id="main-content" className="app-main"><Outlet/></main>
    </div>
    <nav className="bottom-nav" aria-label="Mobile navigation">{nav.slice(0,4).map(item=>navLink(item,true))}<button type="button" onClick={()=>setMenu(true)}><Menu size={20}/><span>{t('More')}</span></button></nav>
  </div>;
}
