import {initializeApp} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-app.js";
import {getAuth,signOut,onAuthStateChanged} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-auth.js";
import {getFirestore,collection,doc,getDoc,getDocs,query,where,orderBy,limit,onSnapshot,addDoc,setDoc,updateDoc,deleteDoc,deleteField,arrayUnion,arrayRemove,serverTimestamp,Timestamp} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js";
import {firebaseConfig} from "./firebase-config.js";
import {createCalls} from "./calls.js";
import {createStudyRooms} from "./study-rooms.js";
import {createAuthUI} from "./auth-ui.js";
import {editMedia} from "./studio.js";
import {createSettings} from "./settings.js";

const app=initializeApp(firebaseConfig), auth=getAuth(app), db=getFirestore(app);
const authUI=createAuthUI(auth,db);
const el=id=>document.getElementById(id);
let user=null, profile={}, unsubscribe=null, page="", settingsUI=null;
let notificationStop=null,friendIds=new Set();
let cleanups=[];
const editedFiles=new WeakMap();
const savedTheme=localStorage.getItem("dooshat-theme");
if(savedTheme)document.documentElement.dataset.theme=savedTheme;
function syncThemeIcon(){const dark=document.documentElement.dataset.theme==="dark";const symbol=el("themeToggle")?.querySelector(".theme-symbol");if(symbol){symbol.innerHTML=`<img src="../assets/ui-icons/theme-${dark?"sun":"moon"}.svg" alt="">`;symbol.setAttribute("aria-label",dark?"الوضع الفاتح":"الوضع الداكن");}}
el("themeToggle").onclick=()=>{
 const dark=document.documentElement.dataset.theme?document.documentElement.dataset.theme==="dark":matchMedia("(prefers-color-scheme:dark)").matches;
 const theme=dark?"light":"dark";document.documentElement.dataset.theme=theme;localStorage.setItem("dooshat-theme",theme);syncThemeIcon();
};
el("settingsShortcut").onclick=()=>go("settings");
el("drawerToggle").onclick=()=>{const open=el("leftDrawer").classList.toggle("open");el("drawerBackdrop").hidden=!open;};
el("drawerBackdrop").onclick=()=>{el("leftDrawer").classList.remove("open");el("drawerBackdrop").hidden=true;};
const calls=createCalls(db,()=>user,fail);
const studyRooms=createStudyRooms({db,getUser:()=>user,getProfile:()=>profile,report:fail,addCleanup:stop=>cleanups.push(stop)});
if("serviceWorker" in navigator)window.addEventListener("load",()=>navigator.serviceWorker.register("./sw.js").catch(fail));
const notificationEndpoint="https://script.google.com/macros/s/AKfycby_Y7OsvHr0f1Vv7EPE6LNQn8dcCL6uc2rUS7zk2fApVY197QluFVAflGF315bMTmNAfw/exec";
async function notifyEvent(event){
 try{
  const idToken=await user.getIdToken();
  const response=await fetch(notificationEndpoint,{method:"POST",headers:{"Content-Type":"text/plain;charset=UTF-8"},body:JSON.stringify({...event,idToken})});
  const result=await response.json();
  if(!response.ok||!result.ok)throw Error("تعذر إرسال الإشعار");
 }catch(e){el("error").textContent="تم حفظ التغيير، وتعذر تأكيد إرسال الإشعار.";}
}
function node(tag,text){const n=document.createElement(tag); if(text!=null)n.textContent=text;return n;}
function skeletonRow(){const n=node("div");n.className="skeleton-row";n.append(node("i"),node("span"),node("b"));return n;}
function button(label,fn){const b=node("button",label);b.onclick=async()=>{if(b.disabled)return;b.disabled=true;const idleLabel=label;b.textContent="جارٍ التنفيذ...";try{await fn();}catch(e){fail(e);}finally{if(b.isConnected){b.disabled=false;b.textContent=idleLabel;}}};return b;}
function fail(e){el("error").textContent=e.message||String(e);}
function clear(){if(unsubscribe)unsubscribe();unsubscribe=null;for(const stop of cleanups)stop();cleanups=[];el("view").replaceChildren();el("error").textContent="";}
function watch(q,render,onError=fail){unsubscribe=onSnapshot(q,s=>render(s.docs),onError);}
function labelTime(v){return v?.toDate? v.toDate().toLocaleString("ar-EG"):"";}
function panel(){const p=node("section");p.className="panel";el("view").append(p);return p;}
function reactToPost(id){
 const dialog=node("dialog"),title=node("h3","اختر تفاعلك");dialog.append(title);
 const choices=[["like","👍"],["love","❤️"],["haha","😂"],["wow","😮"],["sad","😢"],["angry","😡"]];
 for(const [reaction,emoji] of choices){const b=button(emoji,async()=>{
  const ref=doc(db,"posts",id,"likes",user.uid);
  await setDoc(ref,{uid:user.uid,reaction,createdAt:serverTimestamp()});dialog.close();dialog.remove();
  await notifyEvent({action:"post_event",postId:id,eventType:"post_reaction",itemId:user.uid});
 });b.setAttribute("aria-label",reaction);dialog.append(b);}
 dialog.append(button("إلغاء التفاعل",async()=>{await deleteDoc(doc(db,"posts",id,"likes",user.uid));dialog.close();dialog.remove();}));
 dialog.addEventListener("close",()=>dialog.remove());document.body.append(dialog);dialog.showModal();
}
async function loadFriends(uid){
 const snaps=await Promise.all(["senderUid","recipientUid"].map(k=>getDocs(query(collection(db,"friendRequests"),where(k,"==",uid)))));
 return new Set(snaps.flatMap(s=>s.docs.filter(d=>d.data().status==="accepted").map(d=>d.data().senderUid===uid?d.data().recipientUid:d.data().senderUid)));
}
function startChat(peer){
 const ids=[user.uid,peer].sort();openChat(ids.join("_"),{participantUids:ids}).catch(fail);
}
function readFile(file){
 return new Promise((resolve,reject)=>{const reader=new FileReader();reader.onload=()=>resolve(String(reader.result).split(",")[1]);reader.onerror=reject;reader.readAsDataURL(file);});
}
function messageMedia(p){
 if(p.mediaType==="image"&&p.imageData){const n=node("img");n.src="data:image/jpeg;base64,"+p.imageData;return n;}
 if(p.mediaType==="audio"&&p.audioData){const n=node("audio");n.controls=true;n.src="data:"+(p.mimeType?.startsWith("audio/")?p.mimeType:"audio/mp4")+";base64,"+p.audioData;return n;}
 if(p.mediaType==="file"&&p.fileData){const n=node("a",p.fileName||"ملف");n.href="data:application/octet-stream;base64,"+p.fileData;n.download=p.fileName||"file";return n;}
 if(p.mediaType==="location")return node("p","الموقع: "+(p.latitude??"")+"، "+(p.longitude??""));
 if(p.mediaType==="contact")return node("p",(p.contactName||"")+" "+(p.contactPhone||""));
 return null;
}
function voiceControl(onFile){
 let recorder=null,stream=null,chunks=[];
 const b=node("button","تسجيل صوتي");
 b.onclick=async()=>{try{
  if(recorder?.state==="recording"){recorder.stop();return;}
  stream=await navigator.mediaDevices.getUserMedia({audio:true});if(!b.isConnected){stream.getTracks().forEach(t=>t.stop());return;}chunks=[];
  const type=["audio/mp4","audio/webm;codecs=opus","audio/webm"].find(t=>MediaRecorder.isTypeSupported(t));
  recorder=new MediaRecorder(stream,type?{mimeType:type}:undefined);
  recorder.ondataavailable=e=>{if(e.data.size)chunks.push(e.data);};
  recorder.onstop=()=>{stream.getTracks().forEach(t=>t.stop());const blob=new Blob(chunks,{type:recorder.mimeType});onFile(new File([blob],"voice", {type:blob.type}));b.textContent="تسجيل صوتي جديد";};
  recorder.start();b.textContent="إيقاف التسجيل";
 }catch(e){stream?.getTracks().forEach(t=>t.stop());fail(e);}};
 cleanups.push(()=>{if(recorder?.state==="recording"){recorder.onstop=null;recorder.stop();}stream?.getTracks().forEach(t=>t.stop());});
 return b;
}
function media(url,type){
 const n=node(type==="video"?"video":"img");
 try{const u=new URL(url);if(u.protocol!=="https:")return node("span","وسائط غير متاحة");n.src=u.href;}catch{return node("span","وسائط غير متاحة");}
 if(type==="video"){n.controls=true;n.playsInline=true;}else n.alt="صورة";return n;
}
async function cloudinaryUpload(file,kind,maxBytes){
 if(!file||file.size>maxBytes)throw Error("حجم الملف أكبر من الحد المسموح");
 const body=new FormData();body.append("upload_preset","dooshat_stories");body.append("file",file);
 const r=await fetch("https://api.cloudinary.com/v1_1/udivymfz/"+kind+"/upload",{method:"POST",body});
 const data=await r.json();if(!r.ok||!data.secure_url)throw Error(data.error?.message||"تعذر رفع الملف إلى مساحة الوسائط");return data.secure_url;
}
async function upload(file){
 if(!file)return "";
 if(!/^(image|video)\//.test(file.type))throw Error("اختر صورة أو فيديو");
 return cloudinaryUpload(file,file.type.startsWith("video/")?"video":"image",100*1024*1024);
}
async function uploadAudio(file){return cloudinaryUpload(file,"video",25*1024*1024);}
function audioDuration(file){return new Promise(resolve=>{const a=new Audio();a.preload="metadata";a.onloadedmetadata=()=>{const n=Number.isFinite(a.duration)?Math.round(a.duration*1000):0;URL.revokeObjectURL(a.src);resolve(n);};a.onerror=()=>resolve(0);a.src=URL.createObjectURL(file);});}
function fileInput(){const f=node("input");f.type="file";f.accept="image/*,video/*";f.onchange=()=>editedFiles.delete(f);return f;}
function mediaTools(input){
 const row=node("div"),status=node("small","");
 input.addEventListener("change",()=>status.textContent="");
 row.append(button("تحرير الصورة أو الفيديو",async()=>{
  const file=await editMedia(editedFiles.get(input)||input.files[0]);
  if(file){editedFiles.set(input,file);status.textContent="تم تجهيز النسخة المعدلة.";}
 }),status);return row;
}
function visibility(){const s=node("select");for(const [v,t] of [["public","عام"],["friends","الأصدقاء"],["private","أنا فقط"]]){const o=node("option",t);o.value=v;s.append(o);}s.value=profile.defaultPostVisibility||"public";return s;}
function storyCard(d){
 const p=d.data(),a=node("article");a.className="story-card";
 const head=node("div"),name=node("b",p.authorName||"قصة");head.className="story-card-head";head.append(name);
 const stage=node("div");stage.className="story-media-stage";stage.append(media(p.mediaUrl,p.mediaType));
 if(p.overlayText){const over=node("span",p.overlayText);over.className="story-overlay";over.style.left=((p.overlayX??.5)*100)+"%";over.style.top=((p.overlayY??.82)*100)+"%";over.style.color=p.overlayColor||"#fff";stage.append(over);}
 a.append(head,stage,node("p",p.caption||""));
 if(p.musicUrl){const audio=node("audio");audio.src=p.musicUrl;audio.controls=true;audio.preload="none";a.append(audio);}
 a.append(button("عرض القصة",()=>viewStory(d)));return a;
}
function viewStory(d){
 clear();const p=d.data(),a=panel();a.append(button("رجوع",()=>go("stories")),node("h2",p.authorName||"قصة"));
 const stage=node("div");stage.className="story-media-stage";stage.append(media(p.mediaUrl,p.mediaType));
 if(p.overlayText){const over=node("span",p.overlayText);over.className="story-overlay";over.style.left=((p.overlayX??.5)*100)+"%";over.style.top=((p.overlayY??.82)*100)+"%";over.style.color=p.overlayColor||"#fff";stage.append(over);}
 a.append(stage,node("p",p.caption||""));
 if(p.musicUrl){const audio=node("audio");audio.src=p.musicUrl;audio.controls=true;audio.autoplay=true;a.append(audio);}
 if(p.ownerUid===user.uid)a.append(button("حذف القصة",async()=>{if(confirm("حذف القصة؟")){await deleteDoc(d.ref);go("stories");}}));
}
function extraPage(next){
 if(next==="support"){
  const p=panel(),subject=node("input"),body=node("textarea"),status=node("p");
  subject.placeholder="عنوان المشكلة";body.placeholder="اكتب تفاصيل المشكلة";
  p.append(node("h2","مركز المساعدة"),subject,body,button("إرسال طلب الدعم",async()=>{
   if(subject.value.trim().length<3||body.value.trim().length<5)throw Error("اكتب عنوانًا وتفاصيل للطلب");
   await addDoc(collection(db,"supportTickets"),{userUid:user.uid,userName:profile.displayName||"مستخدم DOOSHAT",email:user.email||"",subject:subject.value.trim(),message:body.value.trim(),status:"new",createdAt:serverTimestamp(),appVersion:"web"});
   subject.value="";body.value="";status.textContent="تم إرسال طلب الدعم";
  }),status);
  const list=node("div");el("view").append(list);
  watch(query(collection(db,"supportTickets"),where("userUid","==",user.uid)),docs=>{
   list.replaceChildren();for(const d of docs){const t=d.data(),a=node("article");a.append(node("b",t.subject||"طلب دعم"),node("p",t.message||""),node("small",t.status||"new"));if(t.adminReply)a.append(node("p","رد الإدارة: "+t.adminReply));list.append(a);}
  });
 }else if(next==="watch"){
  const list=node("div");el("view").append(node("h2","الفيديوهات"),list);
  watch(query(collection(db,"posts"),limit(150)),docs=>{
   list.replaceChildren();docs.sort((a,b)=>(b.data().createdAt?.toMillis?.()||0)-(a.data().createdAt?.toMillis?.()||0));for(const d of docs){const p=d.data();if(p.mediaType!=="video"||(!p.mediaUrl&&!p.videoUrl))continue;if(p.ownerUid!==user.uid&&p.visibility!=="public"&&!(p.visibility==="friends"&&friendIds.has(p.ownerUid)))continue;
    const card=node("article");card.className="post-card";card.append(node("b",p.authorName||"DOOSHAT"),media(p.mediaUrl||p.videoUrl,"video"),node("p",p.content||""),button("التعليقات",()=>comments(d.id)));list.append(card);
   }if(!list.childElementCount)list.append(node("p","لا توجد فيديوهات للعرض."));
  });
 }else if(next==="stories"){
  const p=panel(),f=fileInput(),caption=node("textarea"),overlay=node("input"),color=node("input"),music=node("input"),vis=visibility();
  caption.placeholder="وصف القصة";overlay.placeholder="النص الذي سيظهر فوق الصورة";color.type="color";color.value="#ffffff";music.type="file";music.accept="audio/*";
  const stage=node("div");stage.className="story-editor-stage";const preview=node("div");preview.className="story-editor-placeholder";preview.textContent="معاينة القصة";
  const overlayBox=node("div");overlayBox.className="story-editor-overlay";overlayBox.textContent="اكتب نص القصة";stage.append(preview,overlayBox);
  let overlayX=.5,overlayY=.78,dragging=false;
  const paintOverlay=()=>{overlayBox.textContent=overlay.value||"اكتب نص القصة";overlayBox.style.left=(overlayX*100)+"%";overlayBox.style.top=(overlayY*100)+"%";overlayBox.style.color=color.value;};
  overlay.oninput=paintOverlay;color.oninput=paintOverlay;
  f.onchange=()=>{editedFiles.delete(f);preview.replaceChildren();const file=f.files[0];if(!file)return;const url=URL.createObjectURL(file),m=node(file.type.startsWith("video/")?"video":"img");m.src=url;if(m.tagName==="VIDEO"){m.controls=true;m.muted=true;m.playsInline=true;}preview.append(m);};
  overlayBox.onpointerdown=e=>{dragging=true;overlayBox.setPointerCapture(e.pointerId);e.preventDefault();};
  overlayBox.onpointermove=e=>{if(!dragging)return;const r=stage.getBoundingClientRect();overlayX=Math.max(.05,Math.min(.95,(e.clientX-r.left)/r.width));overlayY=Math.max(.05,Math.min(.95,(e.clientY-r.top)/r.height));paintOverlay();};
  overlayBox.onpointerup=()=>dragging=false;overlayBox.onpointercancel=()=>dragging=false;
  p.append(node("h2","إنشاء قصة"),f,mediaTools(f),stage,overlay,color,caption,node("label","إضافة موسيقى أو صوت من الكمبيوتر"),music,vis,button("نشر القصة",async()=>{
   const file=editedFiles.get(f)||f.files[0];if(!file)throw Error("اختر صورة أو فيديو");
   const url=await upload(file);let musicUrl="",musicName="",musicDurationMs=0;
   if(music.files[0]){const audioFile=music.files[0];if(!audioFile.type.startsWith("audio/")||audioFile.size>25*1024*1024)throw Error("اختر ملف صوتي لا يتجاوز 25 ميجابايت");musicUrl=await uploadAudio(audioFile);musicName=audioFile.name.slice(0,200);musicDurationMs=await audioDuration(audioFile);}
   const now=serverTimestamp();
   await addDoc(collection(db,"stories"),{ownerUid:user.uid,authorName:profile.displayName||"DOOSHAT",mediaUrl:url,mediaType:file.type.startsWith("video/")?"video":"image",caption:caption.value,overlayText:overlay.value,overlayColor:color.value,overlayX,overlayY,overlaySize:1,visibility:vis.value,durationMs:10000,createdAt:now,updatedAt:now,expiresAt:Timestamp.fromMillis(Date.now()+12*3600000),likesCount:0,viewsCount:0,...(musicUrl?{musicUrl,musicName,musicStartMs:0,musicDurationMs,musicVolume:1}:{})});go("stories");
  }));
  const list=node("div");list.className="story-list";el("view").append(list);
  list.append(...Array.from({length:3},()=>{const sk=node("div");sk.className="skeleton-story";sk.append(node("i"),node("b"),node("span"));return sk;}));
  const tasks=[getDocs(query(collection(db,"stories"),where("ownerUid","==",user.uid),limit(100))),getDocs(query(collection(db,"stories"),where("visibility","==","public"),limit(100)))];
  const friends=[...friendIds].filter(id=>id!==user.uid);
  for(let n=0;n<friends.length;n+=10)tasks.push(getDocs(query(collection(db,"stories"),where("ownerUid","in",friends.slice(n,n+10)),where("visibility","==","friends"),limit(100))));
  Promise.all(tasks.map(task=>task.catch(err=>{console.warn("Friend story query unavailable",err);return null;}))).then(snaps=>{
   const unique=new Map();for(const snap of snaps)if(snap)for(const d of snap.docs)unique.set(d.id,d);
   const docs=[...unique.values()].filter(d=>(d.data().expiresAt?.toMillis?.()||0)>Date.now()).sort((a,b)=>(b.data().createdAt?.toMillis?.()||0)-(a.data().createdAt?.toMillis?.()||0));
   list.replaceChildren();for(const d of docs)list.append(storyCard(d));if(!docs.length)list.append(node("p","لا توجد قصص متاحة حاليًا."));
  }).catch(err=>{list.replaceChildren(node("p","تعذر تحميل القصص: "+(err.code||err.message)));fail(err);});
 }else if(next==="people"){
  const p=panel();p.classList.add("people-search-panel");
  const heading=node("h2","البحث عن الأصدقاء"),searchRow=node("div"),input=node("input"),search=button("بحث",async()=>{
   const term=input.value.trim().replace(/^@/,"").toLowerCase();results.replaceChildren();if(!term)return;
   try{const snap=await getDocs(query(collection(db,"users"),orderBy("username"),where("username",">=",term),where("username","<=",term+"\uf8ff"),limit(30)));
    for(const d of snap.docs){if(d.id===user.uid)continue;const v=d.data(),x=node("article"),line=node("div");line.className="people-result";
     if(v.photoData){const avatar=node("img");avatar.src="data:image/jpeg;base64,"+v.photoData;avatar.className="post-avatar";line.append(avatar);}
     const who=node("b",v.displayName||v.username||"مستخدم");line.append(who,button("عرض الملف",()=>viewPublicProfile(d.id,v)),button("مراسلة",()=>startChat(d.id)),button("طلب صداقة",async()=>{
      const ref=doc(db,"friendRequests",user.uid+"_"+d.id);if((await getDoc(ref)).exists())throw Error("يوجد طلب سابق");
      await setDoc(ref,{senderUid:user.uid,recipientUid:d.id,status:"pending",createdAt:serverTimestamp()});await notifyEvent({action:"friend_event",requestId:ref.id,eventType:"friend_request"});
     }));x.append(line);results.append(x);
    }if(!snap.size)results.append(node("p","لا توجد نتائج مطابقة."));
   }catch(e){fail(e);}
  });
  searchRow.className="people-search-row";input.placeholder="ابحث باسم المستخدم";searchRow.append(input,search);
  const tabs=node("div"),results=node("div");tabs.className="people-tabs";results.className="people-tab-content";
  p.append(heading,searchRow);el("view").append(tabs,results);
  const modes=[["search","الأصدقاء"],["requests","طلبات الصداقة"],["friends","قائمة الأصدقاء"]];
  function activate(mode){
   tabs.replaceChildren();for(const [key,label] of modes){const b=button(label,()=>activate(key));b.className="people-tab"+(key===mode?" active":"");tabs.append(b);}
   results.replaceChildren();
   if(mode==="search"){results.append(node("p","ابحث عن أصدقائك باستخدام اسم المستخدم."));return;}
   if(mode==="requests"){
    const incoming=node("section"),outgoing=node("section");incoming.append(node("h3","الطلبات الواردة"));outgoing.append(node("h3","الطلبات المرسلة"));results.append(incoming,outgoing);
    Promise.all(["recipientUid","senderUid"].map(k=>getDocs(query(collection(db,"friendRequests"),where(k,"==",user.uid))))).then(snaps=>{
     const all=snaps.flatMap(s=>s.docs).filter(d=>d.data().status==="pending");
     for(const d of all){const v=d.data(),row=node("article"),incomingRequest=v.recipientUid===user.uid,other=incomingRequest?v.senderUid:v.recipientUid;
      getDoc(doc(db,"users",other)).then(u=>{const ud=u.data()||{};row.append(node("b",ud.displayName||ud.username||"مستخدم"));if(incomingRequest)row.append(button("قبول",async()=>{await updateDoc(d.ref,{status:"accepted",updatedAt:serverTimestamp()});activate("requests");await notifyEvent({action:"friend_event",requestId:d.id,eventType:"friend_accepted"});}),button("رفض",async()=>{await updateDoc(d.ref,{status:"rejected",updatedAt:serverTimestamp()});activate("requests");}));incomingRequest?incoming.append(row):outgoing.append(row);});
     }
     if(!all.some(d=>d.data().recipientUid===user.uid))incoming.append(node("p","لا توجد طلبات واردة."));
     if(!all.some(d=>d.data().senderUid===user.uid))outgoing.append(node("p","لا توجد طلبات مرسلة."));
    }).catch(fail);return;
   }
   loadFriends(user.uid).then(async ids=>{
    if(!ids.size){results.append(node("p","قائمة أصدقائك فارغة حاليًا."));return;}
    for(const uid of ids){const u=await getDoc(doc(db,"users",uid));if(!u.exists())continue;const v=u.data(),row=node("article"),line=node("div");line.className="people-result";
     if(v.photoData){const avatar=node("img");avatar.src="data:image/jpeg;base64,"+v.photoData;avatar.className="post-avatar";line.append(avatar);}
     line.append(node("b",v.displayName||v.username||"صديق"),button("الملف الشخصي",()=>viewPublicProfile(uid,v)),button("مراسلة",()=>startChat(uid)));row.append(line);results.append(row);
    }
   }).catch(fail);
  }
  activate("search");
 }else if(next==="groups"){
  const p=panel();p.append(button("إنشاء مجموعة",()=>createGroup()));
  const list=node("div");el("view").append(list);
  watch(query(collection(db,"groups"),where("memberUids","array-contains",user.uid)),docs=>{
   list.replaceChildren();for(const d of docs)list.append(button(d.data().name||"مجموعة",()=>groupChat(d)));
  });
 }else if(next==="profile"){
  renderOwnProfile();
 }
}
async function friendsList(){
 clear();el("view").append(button("رجوع",()=>go("people")));const p=panel(),ids=await loadFriends(user.uid);
 for(const id of ids){const d=await getDoc(doc(db,"users",id));const row=node("article",d.data()?.displayName||id);row.append(button("مراسلة",()=>startChat(id)));p.append(row);}
 if(!ids.size)p.append(node("p","لا يوجد أصدقاء بعد."));
}
function friendRequests(){
 clear();el("view").append(button("رجوع",()=>go("people")));
 const list=node("div");el("view").append(list);
 watch(query(collection(db,"friendRequests"),where("recipientUid","==",user.uid),where("status","==","pending")),docs=>{
  list.replaceChildren();for(const d of docs){const p=node("article",d.data().senderUid);for(const [label,status] of [["قبول","accepted"],["رفض","rejected"]])p.append(button(label,async()=>{
   await updateDoc(d.ref,{status,updatedAt:serverTimestamp()});if(status==="accepted")await notifyEvent({action:"friend_event",requestId:d.id,eventType:"friend_accepted"});
  }));list.append(p);}
 });
}
async function createGroup(){
 clear();const p=panel(),name=node("input"),selected=new Set();name.placeholder="اسم المجموعة";p.append(button("رجوع",()=>go("groups")),name);
 const snaps=await Promise.all(["senderUid","recipientUid"].map(k=>getDocs(query(collection(db,"friendRequests"),where(k,"==",user.uid),where("status","==","accepted")))));
 const ids=new Set(snaps.flatMap(s=>s.docs.map(d=>d.data().senderUid===user.uid?d.data().recipientUid:d.data().senderUid)));
 for(const id of ids){const d=await getDoc(doc(db,"users",id)),l=node("label"),c=node("input");c.type="checkbox";c.onchange=()=>c.checked?selected.add(id):selected.delete(id);l.append(c,node("span",d.data()?.displayName||id));p.append(l);}
 p.append(button("إنشاء",async()=>{if(name.value.trim().length<2||!selected.size)throw Error("اكتب الاسم واختر صديقًا");await addDoc(collection(db,"groups"),{name:name.value.trim(),memberUids:[user.uid,...selected],createdBy:user.uid,createdAt:serverTimestamp()});go("groups");}));
}
function groupChat(d){
 clear();el("view").append(button("رجوع",()=>go("groups")),node("h2",d.data().name),button("إعدادات المجموعة",()=>groupSettings(d.id)));
 const list=node("div"),input=node("textarea");el("view").append(list,input,button("إرسال",async()=>{
  if(!input.value.trim())return;await addDoc(collection(db,"groups",d.id,"messages"),{senderUid:user.uid,text:input.value.trim(),createdAt:serverTimestamp()});input.value="";
 }));
 watch(query(collection(db,"groups",d.id,"messages"),orderBy("createdAt","asc"),limit(100)),docs=>{list.replaceChildren();for(const m of docs)list.append(node("article",m.data().text||"مرفق"));});
}
async function groupSettings(id){
 clear();const snap=await getDoc(doc(db,"groups",id));if(!snap.exists())throw Error("المجموعة غير موجودة");
 const g=snap.data(),p=panel(),members=g.memberUids||[];
 p.append(button("رجوع",()=>groupChat(snap)),node("h2",g.name||"المجموعة"),node("h3","الأعضاء"));
 for(const uid of members){const u=await getDoc(doc(db,"users",uid)),row=node("p",u.data()?.displayName||uid);
  if(g.createdBy===user.uid&&uid!==user.uid&&members.length>2)row.append(button("إزالة",async()=>{
   if(confirm("إزالة العضو؟")){await updateDoc(snap.ref,{memberUids:arrayRemove(uid)});await groupSettings(id);}
  }));p.append(row);
 }
 if(g.createdBy===user.uid){
  const name=node("input");name.value=g.name||"";p.append(name,button("حفظ اسم المجموعة",async()=>{
   if(name.value.trim().length<2)throw Error("اكتب اسم المجموعة");await updateDoc(snap.ref,{name:name.value.trim()});
  }));
  const ids=await loadFriends(user.uid);for(const uid of ids){if(members.includes(uid))continue;const u=await getDoc(doc(db,"users",uid));
   p.append(button("إضافة "+(u.data()?.displayName||uid),async()=>{
    if(members.length>=50)throw Error("المجموعة ممتلئة");await updateDoc(snap.ref,{memberUids:arrayUnion(uid)});await groupSettings(id);
   }));
  }
 }
 p.append(button("مغادرة المجموعة",async()=>{
  if(members.length<=2)throw Error("أضف عضوًا آخر أولًا");
  if(confirm("مغادرة المجموعة؟")){await updateDoc(snap.ref,{memberUids:arrayRemove(user.uid)});go("groups");}
 }));
}

const swipePages=Array.from(document.querySelectorAll("#tabs [data-page]"),b=>b.dataset.page);
let swipeState=null;
function closeDrawer(){el("leftDrawer")?.classList.remove("open");if(el("drawerBackdrop"))el("drawerBackdrop").hidden=true;}
function bindPageSwipe(){
 const surface=el("view");
 surface.addEventListener("pointerdown",e=>{
  if(!user||e.pointerType==="mouse"&&e.button!==0||e.target.closest("button,a,input,textarea,select,[contenteditable=true],video,audio,dialog")||e.target.closest(".story-strip,.profile-content-tabs,.post-actions,.chat-list"))return;
  swipeState={id:e.pointerId,x:e.clientX,y:e.clientY,dx:0,dy:0,drag:false,from:page};
 });
 surface.addEventListener("pointermove",e=>{
  if(!swipeState||e.pointerId!==swipeState.id)return;
  const s=swipeState;s.dx=e.clientX-s.x;s.dy=e.clientY-s.y;
  if(!s.drag&&Math.abs(s.dx)>10&&Math.abs(s.dx)>Math.abs(s.dy)*1.2){
   s.drag=true;surface.classList.add("page-dragging");
   try{surface.setPointerCapture(e.pointerId);}catch{}
  }
  if(!s.drag)return;
  const index=swipePages.indexOf(s.from),nextIndex=index+(s.dx<0?1:-1);
  s.target=swipePages[nextIndex]||null;
  surface.style.setProperty("--swipe-x",s.dx+"px");
  surface.style.setProperty("--swipe-progress",Math.min(1,Math.abs(s.dx)/Math.max(1,surface.clientWidth))+"");
  surface.dataset.swipeDirection=s.dx<0?"next":"previous";
  let preview=surface.querySelector(".swipe-neighbor");
  if(s.target){
   if(!preview){preview=node("div");preview.className="swipe-neighbor";surface.append(preview);}
   const tab=document.querySelector('#tabs [data-page="'+s.target+'"]');
   preview.replaceChildren(node("span",tab?.querySelector(".nav-label")?.textContent||""));
   preview.style.transform="translateX(calc("+ (s.dx<0?"100%":"-100%") +" + "+s.dx+"px))";
  }else if(preview)preview.remove();
  surface.style.transform="translateX("+s.dx+"px)";
  surface.style.opacity=String(1-Math.min(.12,Math.abs(s.dx)/surface.clientWidth*.12));
  e.preventDefault();
 });
 const finish=e=>{
  if(!swipeState||e.pointerId!==swipeState.id)return;
  const s=swipeState;swipeState=null;
  if(!s.drag)return;
  const commit=!!s.target&&Math.abs(s.dx)>surface.clientWidth*.22;
  surface.classList.remove("page-dragging");
  surface.style.transition="transform 220ms cubic-bezier(.2,.75,.25,1),opacity 220ms ease";
  surface.style.transform=commit?"translateX("+(s.dx<0?"-":"")+"105%)":"translateX(0)";
  surface.style.opacity=commit?"0":"1";
  surface.querySelector(".swipe-neighbor")?.remove();
  if(commit){
   const target=s.target;setTimeout(()=>{surface.style.transition="none";surface.style.transform="translateX("+(s.dx<0?"105%":"-105%")+")";surface.style.opacity="0";go(target);requestAnimationFrame(()=>{const next=el("view");next.style.transition="transform 220ms cubic-bezier(.2,.75,.25,1),opacity 220ms ease";next.style.transform="translateX(0)";next.style.opacity="1";setTimeout(()=>{next.style.transition="";next.style.transform="";next.style.opacity="";},240);});},190);
  }else setTimeout(()=>{surface.style.transition="";surface.style.transform="";surface.style.opacity="";},230);
 };
 surface.addEventListener("pointerup",finish);
 surface.addEventListener("pointercancel",finish);
}
bindPageSwipe();

function go(next){
 clear();page=next;
 document.querySelectorAll("[data-page]").forEach(b=>b.setAttribute("aria-current",String(b.dataset.page===next)));
 if(!user)return;
 const rail=el("leftDrawer");rail.replaceChildren(node("h3","اختصارات"),button("قائمة الأصدقاء",()=>friendsList()),button("رسائل جديدة",()=>go("chats")),button("إنشاء قصة",()=>go("stories")));
 if(profile.displayName)rail.prepend(node("b",profile.displayName));
 rail.replaceChildren(node("h3","DOOSHAT"),...Array.from(document.querySelectorAll("#tabs [data-page]"),b=>{const x=node("button",b.querySelector(".nav-label")?.textContent||"");x.className="rail-link";x.onclick=()=>{el("leftDrawer").classList.remove("open");el("drawerBackdrop").hidden=true;go(b.dataset.page);};return x;}));
 if(next==="feed"){
  const stories=panel();stories.classList.add("story-shortcut");
   const storyStrip=node("div");storyStrip.className="story-strip";storyStrip.append(...Array.from({length:4},()=>{const sk=node("div");sk.className="skeleton-story";sk.append(node("i"),node("b"),node("span"));return sk;}));stories.append(storyStrip);
   const storyTasks=[getDocs(query(collection(db,"stories"),where("ownerUid","==",user.uid),limit(40))),getDocs(query(collection(db,"stories"),where("visibility","==","public"),limit(40)))];
   const storyFriends=[...friendIds].filter(id=>id!==user.uid);
   for(let n=0;n<storyFriends.length;n+=10)storyTasks.push(getDocs(query(collection(db,"stories"),where("ownerUid","in",storyFriends.slice(n,n+10)),where("visibility","==","friends"),limit(40))));
   Promise.all(storyTasks.map(task=>task.catch(err=>{console.warn("Friend story query unavailable",err);return null;}))).then(snaps=>{if(page!=="feed"||!storyStrip.isConnected)return;const map=new Map();for(const snap of snaps)if(snap)for(const d of snap.docs)map.set(d.id,d);const docs=[...map.values()].filter(d=>(d.data().expiresAt?.toMillis?.()||0)>Date.now()).sort((a,b)=>(b.data().createdAt?.toMillis?.()||0)-(a.data().createdAt?.toMillis?.()||0));storyStrip.replaceChildren();for(const d of docs){const v=d.data(),tile=node("button");tile.className="story-tile";const m=media(v.mediaUrl,v.mediaType);tile.append(m,node("b",v.authorName||"قصة"));tile.onclick=()=>viewStory(d);storyStrip.append(tile);}if(!docs.length){const tile=node("button");tile.className="story-tile story-add-tile";const plus=node("span","+");plus.className="story-add-plus";tile.append(plus,node("b","قصتك"));tile.onclick=()=>go("stories");storyStrip.append(tile);}}).catch(fail);
  const notices=node("div");
  getDocs(query(collection(db,"adminAnnouncements"),orderBy("createdAt","desc"),limit(20))).then(s=>{
   if(page!=="feed"||!notices.isConnected)return;
   for(const d of s.docs){const a=d.data();if(a.active){const card=node("article");card.className="post-card announcement-post";const head=node("div");head.className="post-head";const logo=node("img");logo.className="post-avatar announcement-logo";logo.src="dooshat-logo-black.png";logo.alt="صفحة DOOSHAT";const identity=node("div");identity.className="post-author";const line=node("div");line.className="post-author-line";line.append(node("b",a.title||"صفحة DOOSHAT"));const verified=node("span","✓");verified.className="verified-mark";line.append(verified);identity.append(line,node("small","منشور من الصفحة الرسمية"));head.append(logo,identity);card.append(head);if(a.message)card.append(node("p",a.message));notices.append(card);}}
  }).catch(fail);
  const box=panel(), input=node("input"),f=fileInput(),vis=visibility();box.classList.add("composer-inline");
  const composerRow=node("div");composerRow.className="composer-row";
  const composerAvatar=node("img");composerAvatar.className="post-avatar";composerAvatar.alt="صورتك الشخصية";composerAvatar.src=profile.photoData?"data:image/jpeg;base64,"+profile.photoData:"dooshat-logo-black.png";
  input.type="text";input.placeholder="اكتب منشورًا جديدًا...";input.classList.add("composer-input");
  const publish=button("نشر",async()=>{
   const content=input.value.trim(),file=editedFiles.get(f)||f.files[0];if(!content&&!file)return;
   const data={ownerUid:user.uid,authorName:profile.displayName||"مستخدم DOOSHAT",content,visibility:profile.privateAccount&&vis.value==="public"?"friends":vis.value,createdAt:serverTimestamp()};
   if(file){data.mediaUrl=await upload(file);data.mediaType=file.type.startsWith("video/")?"video":"image";if(data.mediaType==="image")data.imageUrl=data.mediaUrl;}
   await addDoc(collection(db,"posts"),data);input.value="";f.value="";editedFiles.delete(f);
  });
  const attach=button("📎",()=>f.click());attach.className="composer-attach";attach.setAttribute("aria-label","إضافة صورة أو فيديو");
  composerRow.append(composerAvatar,input,publish,attach);box.append(composerRow,f);
  el("view").append(box,notices);
  const list=node("div");el("view").append(list);
  watch(query(collection(db,"posts"),orderBy("createdAt","desc"),limit(100)),docs=>{
   list.replaceChildren();for(const d of docs){const p=d.data();if(p.ownerUid!==user.uid&&p.visibility&&p.visibility!=="public"&&!(p.visibility==="friends"&&friendIds.has(p.ownerUid)))continue;
    const card=node("article");card.className="post-card";
    const headWrap=node("div");headWrap.className="post-head-wrap";
    const head=node("div");head.className="post-head";
    const avatar=node("img");avatar.className="post-avatar";avatar.alt="الصورة الشخصية";
    const author=node("div");author.className="post-author";
    const authorLine=node("div");authorLine.className="post-author-line";authorLine.append(node("span",p.authorName||"DOOSHAT"));
    const privacy=node("small",p.visibility==="friends"?"الأصدقاء فقط":p.visibility==="private"?"خاص":"عام");privacy.className="post-privacy";
    author.append(authorLine,privacy);head.append(avatar,author);
    const more=button("⋮",()=>{const old=headWrap.querySelector(".post-menu");if(old){old.remove();return;}
     const menu=node("div");menu.className="post-menu";
     if(p.ownerUid===user.uid){
      menu.append(button("تعديل المنشور",async()=>{menu.remove();const content=prompt("تعديل المنشور",p.content||"");if(content!==null)await updateDoc(d.ref,{content,updatedAt:serverTimestamp()});}));
      menu.append(button("حذف المنشور",async()=>{menu.remove();if(confirm("هل تريد حذف المنشور؟"))await deleteDoc(d.ref);}));
     }else menu.append(button("الإبلاغ عن المنشور",async()=>{menu.remove();const reason=prompt("سبب الإبلاغ عن المنشور");if(!reason?.trim())return;await addDoc(collection(db,"postReports"),{postId:d.id,reporterUid:user.uid,reason:reason.trim().slice(0,500),status:"new",createdAt:serverTimestamp()});}));
     headWrap.append(menu);
    });more.className="post-more";more.setAttribute("aria-label","خيارات المنشور");head.append(more);headWrap.append(head);card.append(headWrap);
    const content=node("p",p.content||"");content.className="post-content";if(p.content)card.append(content);
    if(p.mediaUrl||p.imageUrl){const m=media(p.mediaUrl||p.imageUrl,p.mediaType);m.classList.add("post-media");card.append(m);}
    else if(typeof p.imageData==="string"&&p.imageData.startsWith("data:image/")){const img=node("img");img.src=p.imageData;img.alt="صورة المنشور";img.className="post-media";card.append(img);}
    const summary=node("div");summary.className="post-summary";summary.append(node("span","👍 ❤️ 😂"),node("span","التفاعلات"));card.append(summary);
    const actions=node("div");actions.className="post-actions";
    const react=button("👍  تفاعل",()=>reactToPost(d.id));react.classList.add("reaction-action");
    actions.append(react,button("💬  تعليق",()=>comments(d.id)),button("↗  مشاركة",async()=>{if(navigator.share){await navigator.share({title:"DOOSHAT",text:p.content||"",url:location.href});}else if(navigator.clipboard){await navigator.clipboard.writeText(location.href);alert("تم نسخ رابط دوشات");}}));
    card.append(actions);
    const countsRef=collection(db,"posts",d.id,"likes");
    const stopCounts=onSnapshot(countsRef,snap=>{summary.replaceChildren();const counts=snap.docs.map(x=>x.data().reaction||"like");const emojis=["love","like","haha","wow","sad","angry"].map(k=>({k,n:counts.filter(x=>x===k).length})).filter(x=>x.n).sort((x,y)=>y.n-x.n).slice(0,3).map(x=>({love:"❤️",like:"👍",haha:"😂",wow:"😮",sad:"😢",angry:"😡"}[x.k]));summary.append(node("span",emojis.join(" ")||""),node("span",String(snap.size)+" تفاعل"));});cleanups.push(stopCounts);
    (async()=>{if(p.ownerUid){try{const u=await getDoc(doc(db,"users",p.ownerUid));if(u.exists()){const ud=u.data();if(ud.photoData)avatar.src="data:image/jpeg;base64,"+ud.photoData;else avatar.src="dooshat-logo-black.png";if(ud.isVerified){const mark=node("span","✓");mark.className="verified-mark";authorLine.append(mark);}const admin=await getDoc(doc(db,"admins",p.ownerUid));if(admin.exists()&&admin.data().active===true&&admin.data().role==="super_admin"&&!authorLine.querySelector(".verified-mark")){const mark=node("span","✓");mark.className="verified-mark";authorLine.append(mark);}}}catch(e){avatar.src="dooshat-logo-black.png";}}})();
    list.append(card);
   }if(!docs.length)list.append(node("p","لا توجد منشورات عامة."));
  });
 }else if(next==="notifications"){
  const controls=panel(),list=node("div");list.className="notification-list";el("view").append(list);list.append(...Array.from({length:3},()=>skeletonRow()));
  controls.append(button("تفعيل إشعارات المتصفح",async()=>{
   if(!("Notification" in window))throw Error("المتصفح لا يدعم الإشعارات");
   const permission=await Notification.requestPermission();
   controls.append(node("p",permission==="granted"?"تم تفعيل إشعارات المتصفح":"لم يتم السماح بالإشعارات"));
  }));
  watch(query(collection(db,"users",user.uid,"notifications"),orderBy("createdAt","desc"),limit(100)),docs=>{
   list.replaceChildren();for(const d of docs){const p=d.data(),a=node("article");a.append(node("b",p.title||"إشعار"),node("p",p.body||""),node("small",labelTime(p.createdAt)));
    if(!p.read)a.append(button("تحديد كمقروء",()=>updateDoc(d.ref,{read:true})));list.append(a);
   }if(!docs.length)list.append(node("p","لا توجد إشعارات."));
  });
 }else if(next==="chats"){
  watch(query(collection(db,"chats"),where("participantUids","array-contains",user.uid)),docs=>{
   el("view").replaceChildren();for(const d of docs){const p=d.data(),a=node("article");a.className="chat-list";const peer=p.participantUids?.find(x=>x!==user.uid);const row=node("div");row.className="chat-row";const title=node("button",p.lastMessage||"ابدأ المحادثة");title.onclick=()=>openChat(d.id,p).catch(fail);row.append(title);a.append(row);el("view").append(a);if(peer)getDoc(doc(db,"users",peer)).then(u=>{if(u.exists()){const ud=u.data();const name=node("b",ud.displayName||"مستخدم");row.prepend(name);if(ud.photoData){const av=node("img");av.src="data:image/jpeg;base64,"+ud.photoData;av.className="post-avatar";row.prepend(av);}}}).catch(fail);}
   if(!docs.length)el("view").append(node("p","لا توجد محادثات حتى الآن. ابحث عن صديق وابدأ محادثة."));
  },err=>{const code=err?.code||"unknown";el("view").replaceChildren(node("p",code==="permission-denied"?"لا تسمح قواعد Firestore الحالية بقراءة محادثات هذا الحساب. يلزم نشر قواعد chats المحدثة من المستودع.":"تعذر تحميل المحادثات: "+code+" — "+(err?.message||"حاول تحديث الصفحة.")));fail(err);});
 }else if(next==="study"){studyRooms.render(el("view"));}else if(next==="settings"){settingsUI?.render();}else extraPage(next);
}
async function openChat(id,chat){
 const parentRef=doc(db,"chats",id),parentSnap=await getDoc(parentRef);
 if(!parentSnap.exists()){
  await setDoc(parentRef,{participantUids:chat.participantUids,lastMessage:"",lastMessageAt:serverTimestamp(),lastSenderUid:user.uid});
 }else{
  const members=parentSnap.data().participantUids||[];
  if(!members.includes(user.uid))throw Error("ليس لديك صلاحية دخول هذه المحادثة.");
  chat=parentSnap.data();
 }
 clear();el("view").append(button("رجوع للمحادثات",()=>go("chats")));
 const peer=chat.participantUids?.find(x=>x!==user.uid);
 const list=node("div"),input=node("textarea"),file=node("input");list.className="chat-list";file.type="file";input.placeholder="اكتب رسالة";
 const wallKey="dooshat-wallpaper-"+user.uid+"-"+id,wall=node("input");wall.type="file";wall.accept="image/*";wall.hidden=true;
 function applyWall(){const url=localStorage.getItem(wallKey);list.style.backgroundImage=url?'url("'+url+'")':"";}
 applyWall();wall.onchange=async()=>{try{const f=wall.files[0];if(!f)return;if(f.size>500000)throw Error("اختر صورة أصغر من 500 كيلوبايت");
  const bytes=await readFile(f);localStorage.setItem(wallKey,"data:"+f.type+";base64,"+bytes);applyWall();
 }catch(e){fail(e);}};
 async function sendData(data,preview){
  if(!peer)return;
  await setDoc(doc(db,"chats",id),{participantUids:chat.participantUids,lastMessage:preview,lastMessageAt:serverTimestamp(),lastSenderUid:user.uid},{merge:true});
  const sent=await addDoc(collection(db,"chats",id,"messages"),{senderUid:user.uid,recipientUid:peer,createdAt:serverTimestamp(),deliveredTo:[],readBy:[],...data});
  await notifyEvent({chatId:id,messageId:sent.id});
 }
 el("view").append(button("خلفية المحادثة",()=>wall.click()),wall,button("إزالة الخلفية",()=>{localStorage.removeItem(wallKey);applyWall();}),
  button("مشاركة الموقع",async()=>{
   if(!navigator.geolocation)throw Error("الموقع غير متاح");
   const pos=await new Promise((r,j)=>navigator.geolocation.getCurrentPosition(r,j));
   await sendData({mediaType:"location",text:"موقع",latitude:pos.coords.latitude,longitude:pos.coords.longitude},"موقع");
  }),button("مشاركة جهة اتصال",async()=>{
   const contactName=prompt("اسم جهة الاتصال");if(!contactName?.trim())return;
   const contactPhone=prompt("رقم الهاتف");if(!contactPhone?.trim())return;
   await sendData({mediaType:"contact",text:"جهة اتصال",contactName:contactName.trim().slice(0,100),contactPhone:contactPhone.trim().slice(0,40)},"جهة اتصال");
  }));
 let voiceFile=null;const voiceStatus=node("small","");
 el("view").append(button("مكالمة صوتية",()=>calls.start(peer)),list,input,file,voiceControl(f=>{voiceFile=f;file.value="";voiceStatus.textContent="التسجيل جاهز للإرسال";}),voiceStatus,button("إرسال",async()=>{
  const text=input.value.trim(),f=voiceFile||file.files[0];if((!text&&!f)||!peer)return;
  const data={text};
  let preview=text;
  if(f){const maxBytes=f.type.startsWith("image/")||f.type.startsWith("audio/")?210000:145000;if(f.size>maxBytes)throw Error("حجم المرفق أكبر من الحد الآمن للمحادثة. الحد الحالي: "+Math.round(maxBytes/1024)+" كيلوبايت.");const bytes=await readFile(f);
   if(f.type.startsWith("image/")){data.mediaType="image";data.imageData=bytes;preview="صورة";}
   else if(f.type.startsWith("audio/")){data.mediaType="audio";data.audioData=bytes;data.mimeType=f.type;preview="رسالة صوتية";}
   else{data.mediaType="file";data.fileData=bytes;data.fileName=f.name;data.mimeType=f.type||"application/octet-stream";preview="ملف";}
  }
  await sendData(data,preview);input.value="";file.value="";voiceFile=null;voiceStatus.textContent="";
 }));
 watch(query(collection(db,"chats",id,"messages"),orderBy("createdAt","asc"),limit(100)),docs=>{
  list.replaceChildren();for(const d of docs){const p=d.data();if(p.deletedFor?.includes(user.uid)&&!p.deleted)continue;
   const a=node("article",p.deleted?"تم حذف الرسالة":p.text||"");const m=p.deleted?null:messageMedia(p);if(m)a.append(m);a.append(node("small",labelTime(p.createdAt)));
   if(!p.deleted){if(p.senderUid!==user.uid&&!p.readBy?.includes(user.uid))updateDoc(d.ref,{readBy:arrayUnion(user.uid)}).catch(()=>{});
    if(p.senderUid===user.uid)a.append(button("حذف لدى الجميع",async()=>{
     if(!confirm("حذف الرسالة لدى الجميع؟"))return;
     const changes={deleted:true,text:"",deletedFor:arrayUnion(user.uid)};
     for(const k of ["imageData","audioData","fileData","fileName","mimeType","contactName","contactPhone","latitude","longitude","mediaType"])changes[k]=deleteField();
     await updateDoc(d.ref,changes);
    }));
    a.append(button("حذف عندي",()=>updateDoc(d.ref,{deletedFor:arrayUnion(user.uid)})));
   }list.append(a);
  }
 });
}
async function renderOwnProfile(){
 const root=node("section");root.className="profile-page";
 const cover=node("div");cover.className="profile-cover";
 if(profile.coverData)cover.style.backgroundImage='url("data:image/jpeg;base64,'+profile.coverData+'")';
 const avatar=node("img");avatar.className="profile-avatar";avatar.alt="الصورة الشخصية";
 if(profile.photoData)avatar.src="data:image/jpeg;base64,"+profile.photoData;else avatar.src="dooshat-logo-black.png";
 const name=node("h2",profile.displayName||"مستخدم DOOSHAT"),handle=node("p",profile.username?"@"+profile.username:"");
 const bio=node("p",profile.bio||"لا توجد نبذة مضافة حتى الآن.");
 const stats=node("div");stats.className="profile-stats";
 const count=node("span","جارٍ تحميل عدد الأصدقاء…");stats.append(count);
 root.append(cover,avatar,name,handle,bio,stats,button("تعديل الملف الشخصي",()=>editOwnProfile()));
 el("view").append(root);
 try{const ids=await loadFriends(user.uid);count.textContent=ids.size+" صديق";}catch(e){count.textContent="";}
 const tabs=node("div");tabs.className="profile-content-tabs";const content=node("div");content.className="profile-posts";root.append(tabs,content);
 for(const [key,label] of [["posts","المنشورات"],["photos","الصور"],["about","حول"]])tabs.append(button(label,()=>loadTab(key)));
 async function loadTab(key){
  tabs.querySelectorAll("button").forEach(b=>b.classList.toggle("active",b.textContent===({posts:"المنشورات",photos:"الصور",about:"حول"}[key])));
  content.replaceChildren();
  if(key==="about"){content.append(node("p",profile.bio||"لا توجد نبذة مضافة."),node("p","اسم المستخدم: @"+(profile.username||"")));return;}
  try{const snap=await getDocs(query(collection(db,"posts"),where("ownerUid","==",user.uid),limit(50)));
   const docs=snap.docs.sort((a,b)=>(b.data().createdAt?.toMillis?.()||0)-(a.data().createdAt?.toMillis?.()||0)).filter(d=>key==="posts"||!!(d.data().imageData||d.data().imageUrl||d.data().mediaUrl));
   if(!docs.length){content.append(node("p",key==="posts"?"لا توجد منشورات حتى الآن.":"لا توجد صور منشورة."));return;}
   for(const d of docs){const v=d.data(),card=node("article");card.className="post-card";card.append(node("p",v.content||""));if(v.mediaUrl||v.imageUrl)card.append(media(v.mediaUrl||v.imageUrl,v.mediaType||"image"));content.append(card);}
  }catch(e){content.append(node("p","تعذر تحميل المنشورات."));fail(e);}
 }
 loadTab("posts");
}
function editOwnProfile(){
 const dialog=node("dialog");dialog.className="comment-dialog";const title=node("h3","تعديل الملف الشخصي"),name=node("input"),bio=node("textarea"),photo=node("input"),cover=node("input"),privateAccount=node("input");
 name.value=profile.displayName||"";bio.value=profile.bio||"";photo.type="file";photo.accept="image/*";cover.type="file";cover.accept="image/*";privateAccount.type="checkbox";privateAccount.checked=!!profile.privateAccount;
 const save=button("حفظ التعديلات",async()=>{
  if(!name.value.trim())throw Error("اكتب الاسم");const changes={displayName:name.value.trim(),bio:bio.value.trim(),privateAccount:privateAccount.checked,updatedAt:serverTimestamp()};
  if(photo.files[0]){if(photo.files[0].size>650000)throw Error("اختر صورة شخصية أصغر من 650 كيلوبايت");changes.photoData=await readFile(photo.files[0]);}
  if(cover.files[0]){if(cover.files[0].size>650000)throw Error("اختر صورة غلاف أصغر من 650 كيلوبايت");changes.coverData=await readFile(cover.files[0]);}
  await updateDoc(doc(db,"users",user.uid),changes);profile={...profile,...changes};dialog.close();go("profile");
 });
 const close=button("إغلاق",()=>dialog.close());dialog.append(title,name,bio,node("label","الصورة الشخصية"),photo,node("label","صورة الغلاف"),cover,node("label","حساب خاص"),privateAccount,save,close);document.body.append(dialog);dialog.addEventListener("close",()=>dialog.remove());dialog.showModal();
}
function viewPublicProfile(uid,data){
 if(data.privateAccount&&!friendIds.has(uid)){alert("هذا الحساب خاص.");return;}
 const old=page;page="profile";clear();const root=node("section");root.className="profile-page";const cover=node("div");cover.className="profile-cover";if(data.coverData)cover.style.backgroundImage='url("data:image/jpeg;base64,'+data.coverData+'")';
 const avatar=node("img");avatar.className="profile-avatar";avatar.alt="الصورة الشخصية";if(data.photoData)avatar.src="data:image/jpeg;base64,"+data.photoData;else avatar.src="dooshat-logo-black.png";
 root.append(cover,avatar,node("h2",data.displayName||"مستخدم DOOSHAT"),node("p",data.username?"@"+data.username:""),node("p",data.bio||""),button("مراسلة",()=>startChat(uid)),button("رجوع",()=>go(old||"people")));el("view").append(root);
}
function comments(id){
 const dialog=node("dialog");dialog.className="comment-dialog";const title=node("h3","التعليقات");const close=button("✕",()=>dialog.close());close.className="post-more";const top=node("div");top.className="settings-heading";top.append(title,close);const list=node("div"),input=node("textarea");input.placeholder="اكتب تعليقك...";const compose=node("div");compose.className="comment-compose";const send=button("إرسال",async()=>{
  if(!input.value.trim())return;
  const sent=await addDoc(collection(db,"posts",id,"comments"),{uid:user.uid,authorName:profile.displayName||"",photoData:profile.photoData||"",content:input.value.trim(),createdAt:serverTimestamp()});input.value="";
  await notifyEvent({action:"post_event",postId:id,eventType:"post_comment",itemId:sent.id});
 });compose.append(input,send);dialog.append(top,list,compose);document.body.append(dialog);dialog.addEventListener("close",()=>dialog.remove());dialog.showModal();
 const stop=onSnapshot(query(collection(db,"posts",id,"comments"),orderBy("createdAt","asc"),limit(100)),docs=>{
  list.replaceChildren();for(const d of docs){const p=d.data(),item=node("article");const who=node("b",p.authorName||"مستخدم");item.append(who,node("p",p.text||p.content||""));list.append(item);}
 });dialog.addEventListener("close",stop,{once:true});
}
el("logout").onclick=()=>signOut(auth).catch(fail);
document.querySelectorAll("[data-page]").forEach(b=>b.onclick=()=>go(b.dataset.page));
syncThemeIcon();
onAuthStateChanged(auth,async u=>{
 await authUI.wait();if(auth.currentUser!==u)return;
 clear();if(notificationStop)notificationStop();notificationStop=null;user=u;profile={};friendIds=new Set();settingsUI=null;calls.listen(null);
 el("welcome").hidden=!!u;el("workspace").hidden=true;el("headerActions").hidden=!u;el("accountSetup").hidden=true;if(el("webFooter"))el("webFooter").hidden=!!u;
 if(u){try{const p=await getDoc(doc(db,"users",u.uid));if(user!==u)return;profile=p.data()||{};
  const profileTab=document.querySelector('[data-page="profile"] .nav-icon');
  if(profileTab&&profile.photoData){profileTab.src="data:image/jpeg;base64,"+profile.photoData;profileTab.alt="الملف الشخصي";profileTab.classList.add("nav-profile-photo");}
  if(!authUI.ensure(u,profile))return;
  settingsUI=createSettings({auth,db,user:u,getProfile:()=>profile,setProfile:v=>{profile=v;},go,fail});
  if(!localStorage.getItem("dooshat-theme")&&profile.preferredTheme){document.documentElement.dataset.theme=profile.preferredTheme;}
  const language=localStorage.getItem("dooshat-language")||profile.uiLanguage||"ar";document.documentElement.lang=language;document.documentElement.dir=language==="ar"?"rtl":"ltr";
  calls.listen(u.uid);
  el("workspace").hidden=false;
  try{friendIds=await loadFriends(u.uid);}catch(e){fail(e);}if(user!==u)return;
  let initial=true;const seen=new Set();
  notificationStop=onSnapshot(query(collection(db,"users",u.uid,"notifications"),orderBy("createdAt","desc"),limit(100)),{includeMetadataChanges:true},s=>{
   const count=s.docs.filter(d=>!d.data().read).length;
   const noticeLabel=document.querySelector('[data-page="notifications"] .nav-label');if(noticeLabel)noticeLabel.textContent="الإشعارات"+(count?" ("+count+")":"");
   for(const d of s.docs){if(!initial&&!seen.has(d.id)&&!d.data().read&&document.hidden&&"Notification" in window&&Notification.permission==="granted"){
    const n=d.data();navigator.serviceWorker?.ready.then(reg=>reg.showNotification(n.title||"DOOSHAT",{body:n.body||"",icon:"icon.svg",data:{page:"notifications"}})).catch(fail);
   }seen.add(d.id);}
   if(!s.metadata.fromCache)initial=false;
  },fail);go(new URL(location.href).searchParams.get("page")==="notifications"?"notifications":"feed");}catch(e){fail(e);}}
});
