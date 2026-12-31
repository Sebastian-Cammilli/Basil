/* Basil service worker: keeps the whole app on the phone so it opens without the server or internet. */
var CACHE = 'basil-__VERSION__';
var FILES = __FILES__;

self.addEventListener('install', function (e) {
  e.waitUntil(caches.open(CACHE).then(function (c) { // always from the server: a file still in the browser's own cache could belong to the version before
    return c.addAll(FILES.map(function (f) { return new Request(f, { cache: 'reload' }); }));
  }).then(function () { return self.skipWaiting(); }));
});

self.addEventListener('activate', function (e) {
  e.waitUntil(caches.keys().then(function (keys) {
    return Promise.all(keys.filter(function (k) { return k.indexOf('basil-') === 0 && k !== CACHE; }).map(function (k) { return caches.delete(k); }));
  }).then(function () { return self.clients.claim(); }));
});

self.addEventListener('fetch', function (e) {
  var url = new URL(e.request.url);
  if (e.request.method !== 'GET' || url.origin !== self.location.origin) return; // Open Food Facts, maps: straight to the network
  // only the app's own files come from the cache; anything else (the /dav/ sync store, a calendar file) goes to the network
  var scope = new URL(self.registration.scope), rel = url.pathname.indexOf(scope.pathname) === 0 ? url.pathname.slice(scope.pathname.length) : null;
  if (rel === null || (rel !== '' && FILES.indexOf(rel) < 0)) return;
  // app files: cache first, then refresh in the background when the server is reachable
  e.respondWith(caches.open(CACHE).then(function (c) {
    return c.match(e.request, { ignoreSearch: true }).then(function (hit) {
      var net = fetch(e.request.url, { cache: 'no-cache' }).then(function (r) { if (r && r.ok) c.put(e.request, r.clone()); return r; }).catch(function () { return hit; });
      return hit || net;
    });
  }));
});
