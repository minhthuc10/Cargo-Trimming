const CACHE_NAME = "draft-trim-pwa-v4.1.3";
const PRECACHE_URLS = [
  "./",
  "./index.html",
  "./seasonal-effects.css",
  "./seasonal-effects.js",
  "./manifest.webmanifest",
  "./icons/apple-touch-icon.png",
  "./icons/icon-192.png",
  "./icons/icon-512.png",
  "./icons/icon-512-maskable.png"
];

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME)
      .then((cache) => cache.addAll(PRECACHE_URLS))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k))))
      .then(() => self.clients.claim())
  );
});

const NAV_TIMEOUT_MS = 3000;

self.addEventListener("fetch", (event) => {
  const req = event.request;
  if (req.method !== "GET") return;
  const url = new URL(req.url);
  if (url.origin !== self.location.origin) return;

  // Navigation requests: network-first with 3s timeout & captive-portal guard so updates arrive in port,
  // while remaining fast and resilient on weak VSAT or fully offline at sea.
  if (req.mode === "navigate") {
    event.respondWith((async () => {
      const controller = typeof AbortController === "function" ? new AbortController() : null;
      const timer = controller ? setTimeout(() => controller.abort(), NAV_TIMEOUT_MS) : null;
      try {
        const res = await fetch(req, controller ? { signal: controller.signal } : undefined);
        if (timer) clearTimeout(timer);
        const ct = (res && res.headers && res.headers.get("content-type")) || "";
        // Guard against captive portals returning 200 OK login HTML or redirected pages
        if (res && res.status === 200 && !res.redirected && ct.toLowerCase().includes("text/html")) {
          const text = await res.clone().text();
          if (text.includes("Mariner's Draft &amp; Trim") || text.includes("appHeader")) {
            const cache = await caches.open(CACHE_NAME);
            cache.put("./index.html", res.clone()).catch(() => {});
            cache.put("./", res.clone()).catch(() => {});
            return res;
          }
        }
        const fallback = await caches.match("./index.html") || await caches.match("./");
        return fallback || res;
      } catch (_) {
        if (timer) clearTimeout(timer);
        const hit = await caches.match("./index.html") || await caches.match("./");
        return hit || new Response("Offline", { status: 503, statusText: "Offline" });
      }
    })());
    return;
  }

  // Static assets: cache-first with safe offline fallback (never cache captive-portal text/html as static asset)
  event.respondWith(
    caches.match(req).then((cached) => {
      if (cached) return cached;
      return fetch(req)
        .then((res) => {
          const ct = ((res && res.headers && res.headers.get("content-type")) || "").toLowerCase();
          if (res && res.status === 200 && !res.redirected && !ct.includes("text/html")) {
            const copy = res.clone();
            caches.open(CACHE_NAME).then((cache) => cache.put(req, copy)).catch(() => {});
          }
          return res;
        })
        .catch(() => new Response("", { status: 503, statusText: "Offline" }));
    })
  );
});
