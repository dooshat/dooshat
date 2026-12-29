import { initializeApp } from "https://www.gstatic.com/firebasejs/10.14.1/firebase-app.js";
import { getAuth, GoogleAuthProvider, signInWithPopup, signInWithRedirect, getRedirectResult, onAuthStateChanged, signOut } from "https://www.gstatic.com/firebasejs/10.14.1/firebase-auth.js";
import { getFirestore, doc, getDoc, collection, getDocs, getCountFromServer, query, orderBy, limit, updateDoc, deleteDoc, addDoc, serverTimestamp } from "https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js";
import { firebaseConfig } from "./firebase-config.js";
const app=initializeApp(firebaseConfig),auth=getAuth(app),db=getFirestore(app),provider=new GoogleAuthProvider();
provider.setCustomParameters({prompt:"select_account"});
const $=id=>document.getElementById(id);
const loginPanel=$("loginPanel"),appPanel=$("appPanel"),pageContent=$("pageContent");
let currentAdmin=null,currentPage="overview",cache={users:[],posts:[],reports:[],tickets:[],logs:[]};
const titles={media:["معرض الصور","استعراض الصور الشخصية وصور الغلاف وصور المنشورات."],videos:["معرض الفيديوهات","فيديوهات القصص المنشورة وأصحابها."],overview:["نظرة عامة","متابعة حالة المنصة وأعمال الدعم والإشراف."],users:["إدارة المستخدمين","مراجعة الحسابات وحالات الإيقاف."],verification:["علامة التوثيق","منح علامة التوثيق الزرقاء أو سحبها من الحسابات."],posts:["مراجعة المنشورات","مراجعة المحتوى واتخاذ إجراءات الإشراف."],reports:["مركز البلاغات","متابعة البلاغات الواردة من المستخدمين."],support:["مركز الدعم الفني","متابعة تذاكر الدعم والرد عليها."],announcements:["إعلانات التطبيق","نشر رسائل داخل التطبيق للمستخدمين."],logs:["سجل العمليات","سجل موثق للإجراءات الإدارية."]};
function safeImage(v){const s=String(v||"");return s.startsWith("data:image/")||s.startsWith("https://")?s:"";}
function esc(v){return String(v??"").replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));}
function toast(msg){const t=$("toast");t.textContent=msg;t.classList.add("show");setTimeout(()=>t.classList.remove("show"),2600);}
function setError(msg){$("loginError").textContent=msg;$("loginError").classList.remove("hidden");}
function showLogin(){loginPanel.classList.remove("hidden");appPanel.classList.add("hidden");$("signOut").classList.add("hidden");$("connection").textContent="غير متصل";}
function showApp(user,role){loginPanel.classList.add("hidden");appPanel.classList.remove("hidden");$("signOut").classList.remove("hidden");$("connection").textContent="اتصال آمن · Firebase";$("adminName").textContent=user.displayName||"مدير DOOSHAT";$("adminEmail").textContent=user.email||"";$("avatar").innerHTML=user.photoURL?'<img src="'+esc(user.photoURL)+'" alt="">':esc((user.displayName||"A").slice(0,1));$("avatar").title=role||"super_admin";}
async function verifyAdmin(user){const snap=await getDoc(doc(db,"admins",user.uid));if(!snap.exists())return null;const data=snap.data();return data.active===true?data:null;}
async function audit(action,targetType,targetId,details){try{await addDoc(collection(db,"adminAuditLogs"),{adminUid:currentAdmin.uid,adminEmail:currentAdmin.email||"",action,targetType:targetType||"",targetId:targetId||"",details:details||"",createdAt:serverTimestamp()});}catch(e){console.warn("Audit log failed",e);}}
async function countOf(name){try{return (await getCountFromServer(collection(db,name))).data().count;}catch(e){return "—";}}
function setPage(name){currentPage=name;document.querySelectorAll(".nav-item").forEach(b=>b.classList.toggle("active",b.dataset.page===name));$("pageTitle").textContent=titles[name][0];$("pageSubtitle").textContent=titles[name][1];loadPage(name);}
async function loadPage(name){pageContent.innerHTML='<div class="loading">جارٍ تحميل البيانات…</div>';try{if(name==="overview")await overview();if(name==="users")await users();if(name==="verification")await verification();if(name==="posts")await posts();if(name==="media")await mediaGallery();if(name==="videos")await videoGallery();if(name==="reports")await reports();if(name==="support")await tickets();if(name==="announcements")await announcements();if(name==="logs")await logs();}catch(e){pageContent.innerHTML='<div class="empty">تعذر تحميل البيانات: '+esc(e.message||"تحقق من صلاحيات Firebase")+'</div>';}}
async function overview(){const [u,p,r,s]=await Promise.all([countOf("users"),countOf("posts"),countOf("postReports"),countOf("supportTickets")]);pageContent.innerHTML='<div class="stats"><article class="stat"><small>إجمالي الحسابات</small><strong class="accent">'+u+'</strong></article><article class="stat"><small>المنشورات</small><strong>'+p+'</strong></article><article class="stat"><small>بلاغات المنشورات</small><strong>'+r+'</strong></article><article class="stat"><small>تذاكر الدعم</small><strong>'+s+'</strong></article></div><div class="grid-two"><section class="panel"><h3>مركز العمل</h3><div class="quick-list"><div class="quick-row"><span>الحسابات التي تحتاج مراجعة</span><b>إدارة المستخدمين ←</b></div><div class="quick-row"><span>بلاغات المحتوى</span><b>مركز البلاغات ←</b></div><div class="quick-row"><span>طلبات المساعدة</span><b>الدعم الفني ←</b></div></div></section><section class="panel"><h3>حالة الحماية</h3><p>الدخول مرتبط بحساب Google موثق داخل قائمة admins في Firebase. كل إجراء إداري يسجل في سجل العمليات، وصلاحيات قاعدة البيانات هي المرجع النهائي.</p><span class="status">حساب إداري موثّق</span></section></div>';}
async function readRecent(name,sort="createdAt"){const q=query(collection(db,name),orderBy(sort,"desc"),limit(60));return (await getDocs(q)).docs.map(d=>({id:d.id,...d.data()}));}
function card(title,meta,actions,status){return '<article class="data-card"><div class="data-main"><b>'+esc(title)+'</b><small>'+esc(meta)+'</small></div>'+(status?'<span class="status '+(status==="new"?"new":status==="resolved"?"resolved":"")+'">'+esc(status)+'</span>':"")+'<div class="actions">'+actions+'</div></article>';}
async function users(){
 cache.users=await readRecent("users");
 pageContent.innerHTML='<div class="section-toolbar"><h2>الحسابات ('+cache.users.length+')</h2><input id="filter" class="search" placeholder="ابحث بالاسم أو البريد أو اسم المستخدم"></div><div id="rows" class="list"></div>';
 const draw=filter=>{
  const rows=cache.users.filter(u=>([u.displayName,u.email,u.username,u.uid,u.id].join(" ").toLowerCase()).includes(filter.toLowerCase()));
  $("rows").innerHTML=rows.map(u=>{
   const suspended=u.accountStatus==="suspended";
   const photo=safeImage(u.photoData)||"../assets/dooshat-logo-white.png";
   return '<article class="data-card"><img class="user-thumb" src="'+esc(photo)+'" alt=""><div class="data-main"><b>'+esc(u.displayName||u.username||"مستخدم")+'</b><small>@'+esc(u.username||"بدون اسم مستخدم")+' · '+esc(u.email||u.id)+'</small></div><span class="status">'+(suspended?"موقوف":"نشط")+'</span><div class="actions"><button class="btn small '+(suspended?"good":"danger")+'" data-user="'+esc(u.id)+'" data-action="'+(suspended?"restore":"suspend")+'">'+(suspended?"إعادة تفعيل":"إيقاف الحساب")+'</button></div></article>';
  }).join("")||'<div class="empty">لا توجد حسابات مطابقة.</div>';
 };
 draw("");$("filter").addEventListener("input",e=>draw(e.target.value));
 $("rows").addEventListener("click",async e=>{
  const b=e.target.closest("button[data-user]");if(!b)return;
  const id=b.dataset.user,action=b.dataset.action,status=action==="suspend"?"suspended":"active";
  if(!confirm(action==="suspend"?"تأكيد إيقاف هذا الحساب؟":"إعادة تفعيل هذا الحساب؟"))return;
  await updateDoc(doc(db,"users",id),{accountStatus:status,accountStatusUpdatedAt:serverTimestamp(),accountStatusUpdatedBy:currentAdmin.uid});
  await audit(action,"user",id,"accountStatus="+status);toast("تم تحديث حالة الحساب");await users();
 });
}
async function verification(){
 if(currentAdmin?.role!=="super_admin"){pageContent.innerHTML='<div class="empty">هذه الصفحة متاحة للمسؤول الأعلى فقط.</div>';return;}
 // Load the complete users collection so accounts older than the recent-activity window remain searchable.
 cache.users=(await getDocs(collection(db,"users"))).docs.map(d=>({id:d.id,...d.data()}));
 pageContent.innerHTML='<div class="section-toolbar"><h2>إدارة شارات التوثيق</h2><input id="verifyFilter" class="search" placeholder="ابحث بالاسم أو اسم المستخدم أو البريد"></div><section class="panel"><p>الحساب الموثّق تظهر بجوار اسمه علامة زرقاء في المنشورات والتعليقات والملفات الشخصية والمحادثات وأي مكان يعرض اسمه. لا تظهر العلامة فوق الصورة الشخصية.</p><div id="verificationRows" class="list"></div></section>';
 const draw=filter=>{
  const rows=cache.users.filter(u=>([u.displayName,u.email,u.username,u.uid,u.id].join(" ").toLowerCase()).includes(filter.toLowerCase()));
  $("verificationRows").innerHTML=rows.map(u=>{
   const verified=u.isVerified===true;
   return '<article class="data-card"><img class="user-thumb" src="'+esc(safeImage(u.photoData)||"../assets/dooshat-logo-white.png")+'" alt=""><div class="data-main"><b>'+esc(u.displayName||u.username||"مستخدم")+'</b><small>@'+esc(u.username||"بدون اسم مستخدم")+' · '+esc(u.email||u.id)+'</small></div><span class="status">'+(verified?"موثّق":"غير موثّق")+'</span><div class="actions"><button class="btn small '+(verified?"danger":"good")+'" data-verify-user="'+esc(u.id)+'" data-verified="'+(!verified)+'">'+(verified?"سحب التوثيق":"منح التوثيق")+'</button></div></article>';
  }).join("")||'<div class="empty">لا توجد حسابات مطابقة.</div>';
 };
 draw("");$("verifyFilter").addEventListener("input",e=>draw(e.target.value));
 $("verificationRows").addEventListener("click",async e=>{
  const b=e.target.closest("button[data-verify-user]");if(!b)return;
  const id=b.dataset.verifyUser,verified=b.dataset.verified==="true";
  const user=cache.users.find(x=>x.id===id);if(!user)return;
  if(!confirm(verified?"منح علامة التوثيق لهذا الحساب في جميع أنحاء DOOSHAT؟":"سحب علامة التوثيق من هذا الحساب؟"))return;
  await updateDoc(doc(db,"users",id),{isVerified:verified,verificationUpdatedAt:serverTimestamp(),verificationUpdatedBy:currentAdmin.uid});
  await audit(verified?"grant_verification":"revoke_verification","user",id,"isVerified="+verified);
  toast(verified?"تم منح علامة التوثيق":"تم سحب علامة التوثيق");
  await verification();
 });
}
async function posts(){
 cache.posts=await readRecent("posts");
 const profiles={};
 await Promise.all(cache.posts.map(async p=>{if(p.ownerUid&&!profiles[p.ownerUid]){try{const s=await getDoc(doc(db,"users",p.ownerUid));profiles[p.ownerUid]=s.exists()?s.data():{};}catch(_){profiles[p.ownerUid]={};}}}));
 pageContent.innerHTML='<div class="section-toolbar"><h2>أحدث المنشورات ('+cache.posts.length+')</h2></div><div class="list">'+(cache.posts.map(p=>{const photo=safeImage(profiles[p.ownerUid]?.photoData)||"../assets/dooshat-logo-white.png";return '<article class="data-card"><img class="user-thumb" src="'+esc(photo)+'" alt=""><div class="data-main"><b>'+esc(p.authorName||"منشور")+"</b><small>"+esc((p.content||"منشور بصورة").slice(0,180))+" · "+esc(p.id)+"</small></div>"+(safeImage(p.imageData)?'<img class="media-thumb" src="'+esc(safeImage(p.imageData))+'" alt="">' :"")+'<div class="actions"><button class="btn small" data-comments="'+esc(p.id)+'">التعليقات</button><button class="btn small danger" data-post="'+esc(p.id)+'">حذف المنشور</button></div></article>';}).join("")||'<div class="empty">لا توجد منشورات.</div>')+'</div>';
 pageContent.onclick=async e=>{
  const cb=e.target.closest("button[data-comments]");if(cb){await commentsForPost(cb.dataset.comments);return;}
  const btn=e.target.closest("button[data-post]");if(!btn)return;
  const id=btn.dataset.post;if(!confirm("حذف المنشور نهائيًا؟"))return;
  await deleteDoc(doc(db,"posts",id));await audit("delete_post","post",id,"حذف من لوحة الإدارة");toast("تم حذف المنشور");await posts();
 };
}
async function commentsForPost(postId){
 const snap=await getDocs(query(collection(db,"posts",postId,"comments"),orderBy("createdAt","asc"),limit(100)));
 const rows=snap.docs.map(d=>({id:d.id,...d.data()}));
 pageContent.innerHTML='<div class="section-toolbar"><h2>تعليقات المنشور</h2><button class="btn ghost" id="backPosts">رجوع للمنشورات</button></div><div class="list">'+(rows.map(c=>'<article class="data-card"><img class="user-thumb" src="'+esc(safeImage(c.photoData)||"../assets/dooshat-logo-white.png")+'" alt=""><div class="data-main"><b>'+esc(c.authorName||c.uid||"مستخدم")+'</b><small>'+esc(c.content||"")+'</small></div><button class="btn small danger" data-comment="'+esc(c.id)+'">حذف التعليق</button></article>').join("")||'<div class="empty">لا توجد تعليقات في هذا المنشور.</div>')+'</div>';
 $("backPosts").onclick=()=>posts();
 pageContent.onclick=async e=>{
  const b=e.target.closest("button[data-comment]");if(!b)return;
  const id=b.dataset.comment;if(!confirm("حذف هذا التعليق؟"))return;
  await deleteDoc(doc(db,"posts",postId,"comments",id));await audit("delete_comment","comment",id,"postId="+postId);toast("تم حذف التعليق");await commentsForPost(postId);
 };
}
async function reports(){const [a,b]=await Promise.all([readRecent("postReports"),readRecent("storyReports")]);cache.reports=[...a.map(x=>({...x,kind:"post"})),...b.map(x=>({...x,kind:"story"}))].sort((x,y)=>(y.createdAt?.seconds||0)-(x.createdAt?.seconds||0));pageContent.innerHTML='<div class="section-toolbar"><h2>البلاغات ('+cache.reports.length+')</h2></div><div class="list">'+(cache.reports.map(r=>card((r.kind==="post"?"بلاغ منشور":"بلاغ قصة"),"السبب: "+(r.reason||"غير محدد")+" · المبلّغ: "+(r.reporterUid||"—")+" · الهدف: "+(r.postId||r.storyId||r.id),'<button class="btn small good" data-report="'+esc(r.id)+'" data-kind="'+r.kind+'">تحديد كمراجع</button>',r.status||"new")).join("")||'<div class="empty">لا توجد بلاغات حاليًا.</div>')+'</div>';pageContent.onclick=async e=>{const b=e.target.closest("button[data-report]");if(!b)return;const id=b.dataset.report,kind=b.dataset.kind;await updateDoc(doc(db,kind==="post"?"postReports":"storyReports",id),{status:"reviewed",reviewedAt:serverTimestamp(),reviewedBy:currentAdmin.uid});await audit("review_report",kind+"_report",id,"تمت مراجعة البلاغ");toast("تم تحديث حالة البلاغ");await reports();};}
async function tickets(){cache.tickets=await readRecent("supportTickets");pageContent.innerHTML='<div class="section-toolbar"><h2>تذاكر الدعم ('+cache.tickets.length+')</h2></div><div class="list">'+(cache.tickets.map(t=>card(t.subject||"طلب مساعدة",(t.message||"").slice(0,200)+" · "+(t.userName||t.userUid||"مستخدم")+(t.adminReply?" · رد الإدارة: "+t.adminReply:""),'<button class="btn small" data-ticket="'+esc(t.id)+'" data-reply="1">الرد على الطلب</button><button class="btn small good" data-ticket="'+esc(t.id)+'" data-status="resolved">تم الحل</button><button class="btn small" data-ticket="'+esc(t.id)+'" data-status="in_progress">قيد المتابعة</button>',t.status||"new")).join("")||'<div class="empty">لا توجد تذاكر دعم بعد.</div>')+'</div>';pageContent.onclick=async e=>{const b=e.target.closest("button[data-ticket]");if(!b)return;const id=b.dataset.ticket;if(b.dataset.reply){const reply=prompt("اكتب رد فريق دعم DOOSHAT:");if(!reply||!reply.trim())return;await updateDoc(doc(db,"supportTickets",id),{adminReply:reply.trim().slice(0,4000),repliedAt:serverTimestamp(),repliedBy:currentAdmin.uid,status:"in_progress",updatedAt:serverTimestamp(),handledBy:currentAdmin.uid});await audit("reply_ticket","support_ticket",id,"تم إرسال رد للمستخدم");toast("تم إرسال الرد");await tickets();return;}const status=b.dataset.status;await updateDoc(doc(db,"supportTickets",id),{status,updatedAt:serverTimestamp(),handledBy:currentAdmin.uid});await audit("update_ticket","support_ticket",id,"status="+status);toast("تم تحديث التذكرة");await tickets();};}
async function announcements(){cache.announcements=await readRecent("adminAnnouncements");pageContent.innerHTML='<section class="panel"><h3>إنشاء إعلان داخل DOOSHAT</h3><p>سيظهر الإعلان للمستخدمين داخل التطبيق عند فتح الصفحة الرئيسية. هذه رسائل داخل التطبيق وليست إشعارات Push.</p><form id="announcementForm" class="list"><input id="announcementTitle" class="search" style="width:100%" maxlength="100" placeholder="عنوان الإعلان" required><textarea id="announcementMessage" class="search" style="width:100%;min-height:110px;resize:vertical" maxlength="1000" placeholder="نص الإعلان" required></textarea><button class="btn primary" type="submit">نشر الإعلان</button></form></section><section class="panel" style="margin-top:14px"><h3>الإعلانات السابقة</h3><div class="list">'+(cache.announcements.map(a=>card(a.title||"إعلان",(a.message||"").slice(0,200),'<button class="btn small '+(a.active?"danger":"good")+'" data-announcement="'+esc(a.id)+'" data-active="'+(!a.active)+'">'+(a.active?"إخفاء الإعلان":"تفعيل الإعلان")+'</button>',a.active?"نشط":"مخفي")).join("")||'<div class="empty">لا توجد إعلانات حتى الآن.</div>')+'</div></section>';const form=$("announcementForm");form.addEventListener("submit",async e=>{e.preventDefault();const title=$("announcementTitle").value.trim(),message=$("announcementMessage").value.trim();if(title.length<3||message.length<5)return;await addDoc(collection(db,"adminAnnouncements"),{title,message,active:true,createdBy:currentAdmin.uid,createdAt:serverTimestamp()});await audit("create_announcement","announcement",title,"نشر إعلان داخل التطبيق");toast("تم نشر الإعلان داخل التطبيق");await announcements();});pageContent.onclick=async e=>{const b=e.target.closest("button[data-announcement]");if(!b)return;const id=b.dataset.announcement,active=b.dataset.active==="true";await updateDoc(doc(db,"adminAnnouncements",id),{active});await audit(active?"activate_announcement":"hide_announcement","announcement",id,"active="+active);toast("تم تحديث الإعلان");await announcements();};}
async function logs(){cache.logs=await readRecent("adminAuditLogs");pageContent.innerHTML='<div class="section-toolbar"><h2>آخر العمليات ('+cache.logs.length+')</h2></div><div class="list">'+(cache.logs.map(l=>card(l.action||"عملية إدارية",(l.targetType||"")+" "+(l.targetId||"")+" · "+(l.adminEmail||l.adminUid||""), "",l.createdAt?.toDate?l.createdAt.toDate().toLocaleString("ar-EG"):"سجل")).join("")||'<div class="empty">لا توجد عمليات مسجلة بعد.</div>')+'</div>';}

async function mediaGallery(){
 const [us,ps,ss]=await Promise.all([readRecent("users"),readRecent("posts"),readRecent("stories")]);
 const items=[];
 us.forEach(u=>{if(safeImage(u.photoData))items.push({src:safeImage(u.photoData),title:u.displayName||u.username||"مستخدم",meta:"صورة شخصية · "+(u.username||u.id)});if(safeImage(u.coverData))items.push({src:safeImage(u.coverData),title:u.displayName||u.username||"مستخدم",meta:"صورة غلاف · "+(u.username||u.id)});});
 ps.forEach(p=>{if(safeImage(p.imageData))items.push({src:safeImage(p.imageData),title:p.authorName||"منشور",meta:"صورة منشور · "+p.id});});
 ss.forEach(s=>{if(s.mediaType==="image"&&s.mediaUrl)items.push({src:s.mediaUrl,title:s.authorName||"مستخدم",meta:"صورة ستوري · "+s.id});});
 pageContent.innerHTML='<div class="section-toolbar"><h2>الصور المتاحة ('+items.length+')</h2><span class="muted">صور الحسابات والمنشورات والقصص</span></div><div class="media-grid">'+(items.map(i=>'<article class="media-card"><img src="'+esc(i.src)+'" alt=""><b>'+esc(i.title)+'</b><small>'+esc(i.meta)+'</small></article>').join("")||'<div class="empty">لا توجد صور في آخر 60 حسابًا ومنشورًا وقصة.</div>')+'</div>';
}
async function videoGallery(){
 const stories=await readRecent("stories");
 const videos=stories.filter(s=>s.mediaType==="video"&&typeof s.mediaUrl==="string"&&s.mediaUrl.startsWith("https://"));
 const profiles={};
 await Promise.all(videos.map(async s=>{if(s.ownerUid&&!profiles[s.ownerUid]){try{const p=await getDoc(doc(db,"users",s.ownerUid));profiles[s.ownerUid]=p.exists()?p.data():{};}catch(_){profiles[s.ownerUid]={};}}}));
 pageContent.innerHTML='<div class="section-toolbar"><h2>الفيديوهات المنشورة ('+videos.length+')</h2><span class="muted">فيديوهات القصص</span></div><div class="media-grid">'+(videos.map(v=>'<article class="media-card"><video class="admin-video" controls playsinline preload="metadata" src="'+esc(v.mediaUrl)+'"></video><div class="video-author"><img class="user-thumb" src="'+esc(safeImage(profiles[v.ownerUid]?.photoData)||"../assets/dooshat-logo-white.png")+'" alt=""><div><b>'+esc(v.authorName||"مستخدم")+'</b><small>'+esc(v.caption||"فيديو ستوري")+'</small></div></div></article>').join("")||'<div class="empty">لا توجد فيديوهات قصص في آخر 60 قصة.</div>')+'</div>';
}

$("googleLogin").addEventListener("click",async()=>{try{$("loginError").classList.add("hidden");await signInWithPopup(auth,provider);}catch(e){if(e.code==="auth/popup-blocked"||e.code==="auth/operation-not-supported-in-this-environment"){try{await signInWithRedirect(auth,provider);}catch(redirectError){setError(redirectError.message||"تعذر إكمال تسجيل الدخول");}}else if(e.code==="auth/popup-closed-by-user"){setError("تم إغلاق نافذة Google قبل إكمال تسجيل الدخول.");}else{setError(e.message||"تعذر تسجيل الدخول");}}});
$("signOut").addEventListener("click",()=>signOut(auth));
$("refresh").addEventListener("click",()=>loadPage(currentPage));
$("nav").addEventListener("click",e=>{const b=e.target.closest("[data-page]");if(b)setPage(b.dataset.page);});
getRedirectResult(auth).catch(e=>setError(e.message||"تعذر إكمال تسجيل الدخول"));
onAuthStateChanged(auth,async user=>{if(!user){currentAdmin=null;showLogin();return;}try{const role=await verifyAdmin(user);if(!role){await signOut(auth);showLogin();setError("هذا الحساب غير مصرح له بالدخول إلى مركز الإدارة. اطلب إضافة UID الخاص به في admins داخل Firebase.");return;}currentAdmin=user;showApp(user,role.role||"super_admin");setPage("overview");}catch(e){await signOut(auth);showLogin();setError("تعذر التحقق من صلاحية الأدمن: "+(e.message||"خطأ في Firebase"));}});
