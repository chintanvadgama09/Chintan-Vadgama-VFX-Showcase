/* Lets the game open without internet once it has been opened with internet.
   The page itself always comes from the network first, so a new version shows up on the next refresh.
   Files with ?v=N in their address never change, so those come from the copy on the device. */
const CACHE = 'chess-arena';
const LIBS = ['fonts.googleapis.com', 'fonts.gstatic.com', 'cdn.jsdelivr.net', 'unpkg.com', 'cdnjs.cloudflare.com'];
const PAGE = new URL('./', self.registration.scope).href;

async function keep(cache, req, res) {
  if (!res || !(res.ok || res.type === 'opaque')) return;
  await cache.put(req, res);
  const u = new URL(typeof req === 'string' ? req : req.url);
  if (!u.searchParams.has('v')) return;
  for (const k of await cache.keys()) { const o = new URL(k.url); if (o.origin === u.origin && o.pathname === u.pathname && o.search !== u.search) await cache.delete(k); } // the older version of this file
}

self.addEventListener('install', (e) => {
  e.waitUntil((async () => {
    const cache = await caches.open(CACHE), res = await fetch(PAGE, { cache: 'no-cache' }), html = await res.clone().text();
    await keep(cache, PAGE, res);
    const files = [...html.matchAll(/(?:src|href)="((?:js|css|icons)\/[^"]+|manifest\.webmanifest)"/g)].map((m) => new URL(m[1], PAGE).href);
    await Promise.all(files.map(async (f) => keep(cache, f, await fetch(f)).catch(() => {})));
    await self.skipWaiting();
  })());
});
self.addEventListener('activate', (e) => e.waitUntil(self.clients.claim()));

self.addEventListener('fetch', (e) => {
  const { request: req } = e, u = new URL(req.url);
  if (req.method !== 'GET') return;
  if (req.mode === 'navigate') {
    e.respondWith((async () => {
      const cache = await caches.open(CACHE), old = await cache.match(PAGE);
      const net = fetch(PAGE, { cache: 'no-cache' }).then(async (r) => { if (r.ok) await keep(cache, PAGE, r.clone()); return r; });
      if (!old) return net;
      net.catch(() => {});
      return Promise.race([net.catch(() => old), new Promise((ok) => setTimeout(ok, 5000, old))]); // a very slow connection: start with the copy
    })());
    return;
  }
  const mine = u.origin === location.origin && u.href.startsWith(self.registration.scope);
  if (!mine && !LIBS.includes(u.hostname)) return;
  e.respondWith((async () => {
    const cache = await caches.open(CACHE), hit = await cache.match(req);
    if (hit) return hit;
    const res = await fetch(req);
    e.waitUntil(keep(cache, req, res.clone()).catch(() => {}));
    return res;
  })());
});
