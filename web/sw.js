// DedokCord web uygulaması: sayfa kabuğunu önbelleğe alır, /api isteklerine hiç dokunmaz.
const KABUK = "dedokistan-v14";
const DOSYALAR = ["/", "/cord.js", "/manifest.webmanifest", "/ikon-180.png", "/ikon-192.png", "/ikon-512.png"];

self.addEventListener("install", e => {
  e.waitUntil(caches.open(KABUK).then(c => c.addAll(DOSYALAR)).then(() => self.skipWaiting()));
});
self.addEventListener("activate", e => {
  e.waitUntil(caches.keys().then(k => Promise.all(k.filter(x => x !== KABUK).map(x => caches.delete(x)))).then(() => self.clients.claim()));
});
self.addEventListener("fetch", e => {
  const u = new URL(e.request.url);
  if (e.request.method !== "GET" || u.origin !== location.origin || u.pathname.startsWith("/api")) return;
  // önce ağ (güncel sürüm), bağlantı yoksa önbellek
  e.respondWith(
    fetch(e.request).then(r => {
      if (r.ok) { const kopya = r.clone(); caches.open(KABUK).then(c => c.put(e.request, kopya)); }
      return r;
    }).catch(() => caches.match(e.request).then(r => r || caches.match("/")))
  );
});
