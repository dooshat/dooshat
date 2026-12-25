import { initializeApp } from "https://www.gstatic.com/firebasejs/10.14.1/firebase-app.js";
import { getAuth, GoogleAuthProvider, signInWithPopup, onAuthStateChanged, signOut, setPersistence, browserLocalPersistence } from "https://www.gstatic.com/firebasejs/10.14.1/firebase-auth.js";
import { getFirestore, doc, getDoc, collection, getDocs, query, orderBy, limit } from "https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js";
import { firebaseConfig } from "../admin/firebase-config.js";
const app=initializeApp(firebaseConfig),auth=getAuth(app),db=getFirestore(app),provider=new GoogleAuthProvider();
setPersistence(auth,browserLocalPersistence).catch(()=>{});
provider.setCustomParameters({prompt:"select_account"});
const $=id=>document.getElementById(id);
const safe=v=>String(v??"").replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
function showSignedOut(){ $("welcome").classList.remove("hidden");$("feed").classList.add("hidden");$("bottomNav").classList.add("hidden");$("signOut").classList.add("hidden"); }
function showSignedIn(){ $("welcome").classList.add("hidden");$("feed").classList.remove("hidden");$("bottomNav").classList.remove("hidden");$("signOut").classList.remove("hidden"); }
$("googleLogin").addEventListener("click",async()=>{
 $("loginError").textContent="";
 const button=$("googleLogin");button.disabled=true;button.textContent="جارٍ تسجيل الدخول…";
 try{
  const result=await signInWithPopup(auth,provider);
  if(result.user){showSignedIn();await loadFeed();}
 }catch(e){
  const messages={"auth/popup-blocked":"المتصفح منع نافذة Google. اسمح بالنوافذ المنبثقة وحاول مرة أخرى.","auth/popup-closed-by-user":"تم إغلاق نافذة Google قبل إكمال الدخول.","auth/unauthorized-domain":"نطاق الموقع غير مضاف في Firebase Authentication.","auth/operation-not-allowed":"تسجيل الدخول بحساب Google غير مفعّل في Firebase."};
  $("loginError").textContent=messages[e.code]||("تعذر تسجيل الدخول: "+(e.message||"حاول مرة أخرى"));
 }finally{button.disabled=false;button.innerHTML='<span class="g">G</span> المتابعة باستخدام Google';}
});
$("signOut").addEventListener("click",()=>signOut(auth));
$("refresh").addEventListener("click",()=>loadFeed());
function imageUrl(value){const s=String(value||"");return s.startsWith("https://")||s.startsWith("data:image/")?s:"";}
async function loadFeed(){
 const host=$("posts");host.innerHTML='<div class="loading">جارٍ تحميل المنشورات…</div>';
 try{
  const snap=await getDocs(query(collection(db,"posts"),orderBy("createdAt","desc"),limit(40)));
  const rows=snap.docs.map(d=>({id:d.id,...d.data()}));
  if(!rows.length){host.innerHTML='<div class="empty">لسه مفيش منشورات للعرض.</div>';return;}
  host.innerHTML=rows.map(p=>{
   const name=safe(p.authorName||"عضو DOOSHAT"),content=safe(p.content||"");
   const photo=imageUrl(p.authorPhoto||p.photoData||"");
   const media=imageUrl(p.imageData||p.imageUrl||"");
   const video=imageUrl(p.videoUrl||"");
   const date=p.createdAt?.toDate? p.createdAt.toDate().toLocaleString("ar-EG"):"";
   return '<article class="post"><div class="post-author"><img class="avatar" src="'+(photo||"../assets/dooshat-logo-black.png")+'" alt=""><div><b>'+name+'</b><small>'+safe(date)+'</small></div></div>'+(content?'<div class="post-text">'+content+'</div>':"")+(media?'<img class="post-media" loading="lazy" src="'+media+'" alt="صورة المنشور">':"")+(video?'<video class="post-media" controls playsinline preload="metadata" src="'+video+'"></video>':"")+'</article>';
  }).join("");
 }catch(e){host.innerHTML='<div class="empty">تعذر تحميل المنشورات. قد تكون صلاحيات القراءة أو ترتيب البيانات بحاجة للمراجعة.<br><small>'+safe(e.message||"")+'</small></div>';}
}
onAuthStateChanged(auth,async user=>{
 if(!user){showSignedOut();return;}
 showSignedIn();
 try{
  const profile=await getDoc(doc(db,"users",user.uid));
  if(!profile.exists()||profile.data().profileComplete!==true){
   $("profileNotice").classList.remove("hidden");
   $("profileNotice").textContent="حسابك مسجل، لكن إكمال الملف الشخصي مطلوب قبل استخدام المنصة. أكمل إعداد حسابك من تطبيق DOOSHAT على أندرويد حاليًا.";
  }else{$("profileNotice").classList.add("hidden");}
  await loadFeed();
 }catch(e){$("profileNotice").classList.remove("hidden");$("profileNotice").textContent="تعذر التحقق من الحساب: "+(e.message||"");}
});

if("serviceWorker" in navigator){window.addEventListener("load",()=>navigator.serviceWorker.register("./sw.js").catch(()=>{}));}