const CACHE_NAME = "ask-ramses-v20261204";
const PRECACHE_URLS = [
  "./",
  "./index.html",
  "./favicon.ico",
  "./manifest.webmanifest",
  "./public/styles.css",
  "./public/app.js",
  "./public/icons/icon-192.png",
  "./public/icons/ramses-avatar.jpg"
];

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME).then((cache) =>
      Promise.allSettled(PRECACHE_URLS.map((url) => cache.add(url)))
    ).then(() => self.skipWaiting())
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches.keys().then((keys) =>
      Promise.all(keys.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k)))
    ).then(() => self.clients.claim())
  );
});

self.addEventListener("fetch", (event) => {
  const req = event.request;
  if (req.method !== "GET") return;

  const url = new URL(req.url);
  // Never intercept cross-origin APIs (Gemini API, Google OAuth, Firebase, Analytics)
  if (url.origin !== self.location.origin) return;

  const accept = req.headers.get("accept") || "";
  const isDocument = req.mode === "navigate" || accept.includes("text/html") || url.pathname.endsWith("/") || url.pathname.endsWith("/index.html");

  if (isDocument) {
    event.respondWith(
      fetch(req)
        .then((res) => {
          if (res && res.ok) {
            const copy = res.clone();
            caches.open(CACHE_NAME).then((cache) => cache.put(req, copy)).catch(() => {});
          }
          return res;
        })
        .catch(() => caches.match(req).then((hit) => hit || caches.match("./index.html")))
    );
    return;
  }

  event.respondWith(
    caches.match(req).then((cached) => {
      if (cached) {
        // Stale-while-revalidate for JS/CSS while keeping large .glb/.pack instant
        if (!url.pathname.endsWith(".glb") && !url.pathname.endsWith(".pack")) {
          fetch(req).then((fresh) => {
            if (fresh && fresh.ok) {
              caches.open(CACHE_NAME).then((c) => c.put(req, fresh)).catch(() => {});
            }
          }).catch(() => {});
        }
        return cached;
      }
      return fetch(req).then((res) => {
        if (res && res.ok && res.status === 200) {
          const copy = res.clone();
          caches.open(CACHE_NAME).then((cache) => cache.put(req, copy)).catch(() => {});
        }
        return res;
      });
    })
  );
});
