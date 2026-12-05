const CACHE_NAME = "ask-ramses-v20261209";
const PRECACHE_URLS = [
  "./",
  "./index.html",
  "./favicon.ico",
  "./manifest.webmanifest",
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
  const isCodeOrStyle = url.pathname.endsWith(".js") || url.pathname.endsWith(".css");

  // Network-first for HTML, JS, and CSS so deployed fixes appear immediately
  if (isDocument || isCodeOrStyle) {
    event.respondWith(
      fetch(req)
        .then((res) => {
          if (res && res.ok) {
            const copy = res.clone();
            caches.open(CACHE_NAME).then((cache) => cache.put(req, copy)).catch(() => {});
          }
          return res;
        })
        .catch(() =>
          caches.match(req).then((hit) => hit || (isDocument ? caches.match("./index.html") : Response.error()))
        )
    );
    return;
  }

  // Cache-first for heavy static binary assets (.glb, .pack, icons)
  event.respondWith(
    caches.match(req).then((cached) => {
      if (cached) return cached;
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
