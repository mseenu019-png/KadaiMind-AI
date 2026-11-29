import React, { lazy, Suspense } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter, Link, Route, Routes } from 'react-router-dom';
import '@fontsource-variable/manrope/index.css';
import '@fontsource-variable/plus-jakarta-sans/index.css';
import '@fontsource/noto-sans-tamil/tamil-400.css';
import '@fontsource/noto-sans-tamil/tamil-800.css';
import '@fontsource/noto-sans-devanagari/devanagari-400.css';
import '@fontsource/noto-sans-devanagari/devanagari-800.css';
import './styles.css';
import './experience.css';
import { AppProvider } from './state';
import { ShopShell } from './shell';
import { Landing, Onboarding } from './landing';
import { Loading, ToastView } from './ui';
import { VoicePage } from './voice/voice-page';

const Demand = lazy(()=>import('./features/demand'));
const Dashboard = lazy(()=>import('./dashboard'));
const Inventory = lazy(()=>import('./features/inventory'));
const Planner = lazy(()=>import('./features/planning'));
const Business = lazy(()=>import('./features/business'));
const Settings = lazy(()=>import('./features/settings'));

createRoot(document.getElementById('root')!).render(<React.StrictMode><BrowserRouter><AppProvider>
  <Suspense fallback={<div className="gate"><Loading/></div>}>
    <Routes>
      <Route path="/" element={<Landing/>}/>
      <Route path="/onboarding" element={<Onboarding/>}/>
      <Route path="/app" element={<ShopShell/>}>
        <Route index element={<Dashboard/>}/>
        <Route path="voice" element={<VoicePage/>}/>
        <Route path="demand" element={<Demand/>}/>
        <Route path="inventory" element={<Inventory/>}/>
        <Route path="expiry" element={<Inventory expiryOnly/>}/>
        <Route path="planner" element={<Planner view="planner"/>}/>
        <Route path="forecast" element={<Planner view="forecast"/>}/>
        <Route path="simulator" element={<Planner view="simulator"/>}/>
        <Route path="ledger" element={<Business view="ledger"/>}/>
        <Route path="credit" element={<Business view="credit"/>}/>
        <Route path="suppliers" element={<Business view="suppliers"/>}/>
        <Route path="insights" element={<Business view="insights"/>}/>
        <Route path="settings" element={<Settings view="settings"/>}/>
        <Route path="help" element={<Settings view="help"/>}/>
      </Route>
      <Route path="*" element={<main className="gate"><h1>Page unavailable</h1><Link to="/app">Open your shop</Link></main>}/>
    </Routes>
  </Suspense><ToastView/>
</AppProvider></BrowserRouter></React.StrictMode>);
if (import.meta.env.PROD && 'serviceWorker' in navigator) {
  window.addEventListener('load', () => { void navigator.serviceWorker.register('/sw.js').catch(() => undefined); });
}
