const CACHE="dooshat-web-shell-v10";
const FILES=["./","./index.html","./about.html","./styles.css","./app.js","./calls.js","./auth-ui.js","./terms.js","./studio.js","./settings.js","./firebase-config.js","./manifest.webmanifest","./dooshat-logo-black.png","./dooshat-logo-white.png"];
self.addEventListener("install",e=>e.waitUntil(caches.open(CACHE).then(c=>c.addAll(FILES)).then(()=>self.skipWaiting())));
self.addEventListener("activate",e=>e.waitUntil(caches.keys().then(keys=>Promise.all(keys.filter(k=>k.startsWith("dooshat-web-shell-")&&k!==CACHE).map(k=>caches.delete(k)))).then(()=>self.clients.claim())));
self.addEventListener("fetch",e=>{
 const u=new URL(e.request.url);
 if(e.request.method!=="GET"||u.origin!==self.location.origin||!u.pathname.startsWith(new URL("./",self.location.href).pathname))return;
 e.respondWith(fetch(e.request).catch(()=>caches.match(e.request).then(r=>r||Response.error())));
});
self.addEventListener("notificationclick",e=>{
 e.notification.close();const url=new URL("./?page=notifications",self.location.href).href;
 e.waitUntil(self.clients.matchAll({type:"window",includeUncontrolled:true}).then(async clients=>{
  const client=clients.find(c=>c.url.startsWith(new URL("./",self.location.href).href));
  if(client){await client.navigate(url);return client.focus();}return self.clients.openWindow(url);
 }));
});
