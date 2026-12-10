const CACHE = "smart-health-v2";

self.addEventListener("install", () => self.skipWaiting());

self.addEventListener("activate", e => e.waitUntil(
  caches.keys()
    .then(keys => Promise.all(keys.filter(k => k !== CACHE).map(k => caches.delete(k))))
    .then(() => self.clients.claim())
));

// Réseau d'abord, cache en secours (l'appli reste ouvrable hors ligne)
self.addEventListener("fetch", e => {
  const r = e.request, u = new URL(r.url);
  if (r.method !== "GET" || u.origin !== location.origin) return;
  e.respondWith(
    fetch(r)
      .then(res => { const copie = res.clone(); caches.open(CACHE).then(c => c.put(r, copie)); return res; })
      .catch(() => caches.match(r).then(m => m || caches.match("/")))
  );
});