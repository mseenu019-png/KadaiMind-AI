import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import type { PropsWithChildren } from 'react';
import { api, ApiError, errorMessage } from './api';
import { languages, tr } from './i18n';
import type { Language } from './i18n';
import { getQueue, syncQueue } from './offline';
import type { Queued, QueueResult } from './offline';
import type { Shop } from './types';

const key = 'kadai-display';
function cached(): Partial<Shop> {
  try { return JSON.parse(localStorage.getItem(key) || '{}'); }
  catch { return {}; }
}
const initial = cached();
const previous = initial.queue_scope ? { ...initial, name: 'My shop', kind: 'kirana' } as Shop : null;
type Toast = { text: string; kind: 'success' | 'error' };
type SetPrefs = Partial<Pick<Shop, 'language' | 'theme' | 'quick_voice'>>;

const AppContext = createContext<{
  shop: Shop | null; online: boolean; version: number; jobs: Queued[]; synced: QueueResult[];
  language: Language; t: (text: string) => string; toast: Toast | null;
  inform: (text: string, kind?: Toast['kind']) => void; clearToast: () => void;
  refresh: () => void; refreshQueue: () => Promise<void>; sync: () => Promise<void>;
  open: () => Promise<Shop>; demo: () => Promise<Shop>;
  onboard: (details: {name: string; kind: string; demo: boolean; language: Language}) => Promise<Shop>;
  preferences: (preferences: SetPrefs) => Promise<void>; localLanguage: (language: Language) => void;
} | null>(null);

export function AppProvider({ children }: PropsWithChildren) {
  const [shop, setShop] = useState<Shop | null>(null);
  const [online, setOnline] = useState(navigator.onLine);
  const [version, setVersion] = useState(0);
  const [jobs, setJobs] = useState<Queued[]>([]);
  const [synced, setSynced] = useState<QueueResult[]>([]);
  const [toast, setToast] = useState<Toast | null>(null);
  const [language, setLanguage] = useState<Language>(initial.language && initial.language in languages ? initial.language : 'en');
  const opening = useRef<Promise<Shop>>();
  const timer = useRef<number>();
  const updates = useRef<BroadcastChannel>();
  const refresh = useCallback(() => {
    setVersion(value => value + 1);
    updates.current?.postMessage('refresh');
  }, []);
  const clearToast = useCallback(() => { window.clearTimeout(timer.current); setToast(null); }, []);
  const inform = useCallback((text: string, kind: Toast['kind'] = 'success') => {
    window.clearTimeout(timer.current);
    setToast({ text, kind });
    timer.current = window.setTimeout(() => setToast(null), kind === 'error' ? 6500 : 4300);
  }, []);
  const save = useCallback((current: Shop) => {
    setShop(current);
    setLanguage(current.language);
    const { language, theme, demo, queue_scope, quick_voice } = current;
    localStorage.setItem(key, JSON.stringify({ language, theme, demo, queue_scope, quick_voice }));
    return current;
  }, []);
  const localLanguage = useCallback((language: Language) => {
    setLanguage(language);
    localStorage.setItem(key, JSON.stringify({ ...cached(), language }));
  }, []);
  const demo = useCallback(async () => {
    let next = await api<Shop>('/session/demo', 'POST');
    if (language !== next.language) next = await api<Shop>('/session/preferences', 'PATCH', { language });
    refresh();
    return save(next);
  }, [language, refresh, save]);
  const open = useCallback(() => {
    if (opening.current) return opening.current;
    const current = (async () => {
      if (!navigator.onLine && previous) { setShop(previous); return previous; }
      try { return save(await api<Shop>('/session')); }
      catch (error) {
        if (error instanceof ApiError && error.status === 401) return demo();
        throw error;
      }
    })();
    opening.current = current;
    current.finally(() => { opening.current = undefined; }).catch(() => undefined);
    return current;
  }, [demo, save]);
  const onboard = useCallback(async (details: {name: string; kind: string; demo: boolean; language: Language}) => {
    const current = save(await api<Shop>('/session/onboard', 'POST', details));
    setSynced([]);
    refresh();
    return current;
  }, [refresh, save]);
  const preferences = useCallback(async (preferences: SetPrefs) => {
    save(await api<Shop>('/session/preferences', 'PATCH', preferences));
    refresh();
  }, [refresh, save]);
  const scope = shop?.queue_scope;
  useEffect(() => {
    if (!scope || typeof BroadcastChannel === 'undefined') return;
    const channel = new BroadcastChannel('kadaimind-shop-' + scope);
    updates.current = channel;
    channel.onmessage = event => { if (event.data === 'refresh') setVersion(value => value + 1); };
    return () => { updates.current = undefined; channel.close(); };
  }, [scope]);
  const refreshQueue = useCallback(async () => {
    if (!scope) { setJobs([]); return; }
    try { setJobs(await getQueue(scope)); } catch { setJobs([]); }
  }, [scope]);
  const sync = useCallback(async () => {
    if (!scope || !navigator.onLine) return;
    try {
      await syncQueue(scope, result => {
        setSynced(value => [...value.slice(-29), result]);
        if (result.operations) refresh();
        inform(tr(language, result.operations ? 'Saved' : 'Review actions'));
      });
    } finally { await refreshQueue(); }
  }, [scope, refresh, inform, refreshQueue, language]);
  useEffect(() => {
    const connection = () => setOnline(navigator.onLine);
    window.addEventListener('online', connection);
    window.addEventListener('offline', connection);
    return () => { window.removeEventListener('online', connection); window.removeEventListener('offline', connection); };
  }, []);
  useEffect(() => {
    void refreshQueue();
    if (!online || !scope) return;
    void api<Shop>('/session').then(current => {
      if (current.queue_scope === scope) save(current);
      return sync();
    }).catch(() => undefined);
    const interval = window.setInterval(() => { void sync().catch(() => undefined); }, 20000);
    return () => window.clearInterval(interval);
  }, [online, scope, save, sync, refreshQueue]);
  useEffect(() => {
    document.documentElement.dataset.theme = shop?.theme || 'light';
    document.documentElement.lang = language === 'tanglish' ? 'ta' : language === 'hinglish' ? 'hi' : language;
  }, [shop?.theme, language]);
  const t = useCallback((value: string) => tr(language, value), [language]);
  const value = useMemo(() => ({
    shop, online, version, jobs, synced, language, t, toast, inform, clearToast, refresh, refreshQueue, sync,
    open, demo, onboard, preferences, localLanguage,
  }), [shop, online, version, jobs, synced, language, t, toast, inform, clearToast, refresh, refreshQueue, sync, open, demo, onboard, preferences, localLanguage]);
  return <AppContext.Provider value={value}>{children}</AppContext.Provider>;
}

export function useApp() {
  const value = useContext(AppContext);
  if (!value) throw new Error('AppProvider is missing');
  return value;
}

export function useResource<T>(path: string | null) {
  const { version, online } = useApp();
  const [data, setData] = useState<T>();
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(Boolean(path));
  const [request, setRequest] = useState(0);
  useEffect(() => {
    if (!path) { setData(undefined); setLoading(false); setError(''); return; }
    let active = true;
    setLoading(true);
    setError('');
    api<T>(path).then(value => { if (active) setData(value); })
      .catch(error => { if (active) setError(errorMessage(error)); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [path, version, request, online]);
  return { data, error, loading, retry: () => setRequest(value => value + 1) };
}
