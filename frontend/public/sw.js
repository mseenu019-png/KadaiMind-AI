const version = 'kadai-shell-v1';
const shell = ['/', '/manifest.webmanifest', '/icons/kadai.svg', '/icons/kadai-192.png', '/icons/kadai-512.png', '/icons/kadai-maskable.png', '/images/kirana.webp'];
const appChunks = [] /* app chunks */;

self.addEventListener('install', event => event.waitUntil((async () => {
  const cache = await caches.open(version);
  const response = await fetch('/', { cache: 'reload' });
  if (!response.ok) throw new Error('Application shell unavailable');
  const html = await response.clone().text();
  const assets = Array.from(html.matchAll(/(?:href|src)="(\/assets\/[^"]+)"/g), match => match[1]);
  await cache.put('/', response);
  await cache.addAll([...new Set([...shell.slice(1), ...assets, ...appChunks])]);
  await self.skipWaiting();
})()));

self.addEventListener('activate', event => event.waitUntil((async () => {
  for (const key of await caches.keys()) {
    if (key.startsWith('kadai-shell-') && key !== version) await caches.delete(key);
  }
  await self.clients.claim();
})()));

self.addEventListener('fetch', event => {
  const req = event.request;
  const url = new URL(req.url);
  if (req.method !== 'GET' || url.origin !== self.location.origin || url.pathname.startsWith('/api/')) return;
  if (req.mode === 'navigate') {
    event.respondWith((async () => {
      try { return await fetch(req); }
      catch { return (await caches.open(version)).match('/'); }
    })());
    return;
  }
  if (!/^\/(assets|images|icons)\//.test(url.pathname) && url.pathname !== '/manifest.webmanifest') return;
  event.respondWith((async () => {
    const cache = await caches.open(version);
    const cached = await cache.match(req);
    if (cached) return cached;
    const response = await fetch(req);
    if (response.ok) await cache.put(req, response.clone());
    return response;
  })());
});
