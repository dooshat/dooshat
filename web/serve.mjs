import http from "node:http";
import {readFile} from "node:fs/promises";
const root=new URL("./",import.meta.url);
const types={"index.html":"text/html; charset=utf-8","styles.css":"text/css","app.js":"text/javascript","calls.js":"text/javascript","auth-ui.js":"text/javascript","terms.js":"text/javascript","studio.js":"text/javascript","brand.js":"text/javascript","firebase-config.js":"text/javascript","sw.js":"text/javascript","manifest.webmanifest":"application/manifest+json","icon.svg":"image/svg+xml","dooshat-logo-black.png":"image/png","dooshat-logo-white.png":"image/png","DOOSHAT-Symbol.ttf":"font/ttf"};
http.createServer(async(req,res)=>{
 const path=new URL(req.url,"http://localhost").pathname;
 const name=path==="/"?"index.html":path.slice(1);
 if(!Object.hasOwn(types,name)){res.writeHead(404).end();return;}
 try{const data=await readFile(new URL(name,root));res.writeHead(200,{"Content-Type":types[name]});res.end(data);}
 catch{res.writeHead(500).end();}
}).listen(4173,"127.0.0.1",()=>console.log("DOOSHAT: http://127.0.0.1:4173"));
