// Service worker: network-first for the app's own files (always fresh when online,
// still opens offline), cache-first for versioned CDN assets (fonts, Firebase SDK).
const CACHE = "cvx-v7";
const SHELL = [
  "./", "./index.html", "./css/app.css", "./manifest.webmanifest", "./icon.svg", "./icons/icon-192.png", "./icons/icon-512.png",
  "./js/main.js", "./js/ctx.js", "./js/config.js", "./js/data.js", "./js/icons.js", "./js/ui.js", "./js/charts.js",
  "./js/store.js", "./js/firebase.js", "./js/txn-sheet.js", "./js/pad.js", "./js/lend.js", "./js/trip.js", "./js/guess.js", "./js/palette.js", "./js/appearance.js", "./js/i18n.js",
  "./js/views/dashboard.js", "./js/views/ledger.js", "./js/views/lending.js", "./js/views/trip.js", "./js/views/analytics.js", "./js/views/budgets.js", "./js/views/settings.js",
];

self.addEventListener("install", (e) => {
  e.waitUntil(caches.open(CACHE).then((c) => c.addAll(SHELL.map((u) => new Request(u, { cache: "reload" })))).then(() => self.skipWaiting()));
});
self.addEventListener("activate", (e) => {
  e.waitUntil(caches.keys().then((ks) => Promise.all(ks.filter((k) => k !== CACHE).map((k) => caches.delete(k)))).then(() => self.clients.claim()));
});
self.addEventListener("fetch", (e) => {
  const req = e.request;
  if (req.method !== "GET") return;
  const url = new URL(req.url);
  if (url.pathname.startsWith("/__/")) return; // Firebase auth helpers
  if (url.origin === location.origin) {
    e.respondWith(
      // "no-cache" revalidates with the server, so new HTML never meets old JS after a deploy
      fetch(req, { cache: "no-cache" }).then((res) => {
        if (res.ok) { const copy = res.clone(); caches.open(CACHE).then((c) => c.put(req, copy)); }
        return res;
      }).catch(() => caches.match(req).then((r) => r || caches.match("./index.html")))
    );
    return;
  }
  const cdn = url.host === "fonts.googleapis.com" || url.host === "fonts.gstatic.com" || (url.host === "www.gstatic.com" && url.pathname.startsWith("/firebasejs/"));
  if (cdn) {
    e.respondWith(caches.match(req).then((hit) => hit || fetch(req).then((res) => {
      if (res.ok || res.type === "opaque") { const copy = res.clone(); caches.open(CACHE).then((c) => c.put(req, copy)); }
      return res;
    })));
  }
});
