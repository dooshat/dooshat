import {GoogleAuthProvider,signInWithPopup,signInWithRedirect,signInWithEmailAndPassword,createUserWithEmailAndPassword,sendEmailVerification,sendPasswordResetEmail,reload,signOut} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-auth.js";
import {doc,runTransaction,serverTimestamp} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js";
import {terms} from "./terms.js";

const el=id=>document.getElementById(id);
const make=(tag,text)=>{const n=document.createElement(tag);if(text!=null)n.textContent=text;return n;};
const errors={
 "auth/invalid-credential":"البريد الإلكتروني أو كلمة المرور غير صحيحين.",
 "auth/email-already-in-use":"البريد الإلكتروني مستخدم بالفعل.",
 "auth/weak-password":"اختر كلمة مرور أطول.",
 "auth/invalid-email":"أدخل بريدًا إلكترونيًا صحيحًا.",
 "auth/too-many-requests":"محاولات كثيرة. حاول لاحقًا.",
 "auth/network-request-failed":"تعذر الاتصال بالإنترنت.",
 "auth/unauthorized-domain":"تسجيل Google غير متاح على هذا النطاق حاليًا.",
 "auth/popup-closed-by-user":"تم إغلاق نافذة Google."
};
function message(e){return errors[e?.code]||e?.message||"تعذر إكمال العملية.";}

export function createAuthUI(auth,db){
 let mode="login",operation=Promise.resolve();
 const showMessage=t=>{el("authMessage").textContent=t;};
 function run(fn){
  const buttons=[...el("welcome").querySelectorAll("button")];buttons.forEach(b=>b.disabled=true);
  const task=Promise.resolve().then(fn);
  operation=task.catch(()=>{});
  task.catch(e=>showMessage(message(e))).finally(()=>buttons.forEach(b=>b.disabled=false));
 }
 function setMode(next){
  mode=next;showMessage("");
  const signup=mode==="signup",reset=mode==="reset";
  el("authTitle").textContent=signup?"إنشاء حساب":reset?"استعادة كلمة المرور":"تسجيل الدخول";
  el("submitAuth").textContent=signup?"إنشاء حساب":reset?"إرسال رابط الاستعادة":"دخول";
  el("passwordFields").hidden=reset;el("password").required=!reset;
  el("password").autocomplete=signup?"new-password":"current-password";
  el("confirmField").hidden=!signup;el("confirmPassword").required=signup;
  el("forgot").hidden=reset;el("googleLogin").hidden=reset;
  document.querySelectorAll("[data-auth-mode]").forEach(b=>b.setAttribute("aria-current",String(b.dataset.authMode===next)));
 }
 document.querySelectorAll("[data-auth-mode]").forEach(b=>b.onclick=()=>setMode(b.dataset.authMode));
 el("forgot").onclick=()=>setMode("reset");
 el("authForm").onsubmit=e=>{
  e.preventDefault();run(async()=>{
   const email=el("email").value.trim(),password=el("password").value;
   if(mode==="reset"){await sendPasswordResetEmail(auth,email);showMessage("لو البريد مسجل، هيوصلك رابط استعادة كلمة المرور.");return;}
   if(mode==="signup"){
    if(password!==el("confirmPassword").value)throw Error("كلمتا المرور غير متطابقتين.");
    const result=await createUserWithEmailAndPassword(auth,email,password);
    await sendEmailVerification(result.user);
   }else await signInWithEmailAndPassword(auth,email,password);
  });
 };
 el("googleLogin").onclick=()=>run(async()=>{
  const provider=new GoogleAuthProvider();provider.setCustomParameters({prompt:"select_account"});
  try{await signInWithPopup(auth,provider);}
  catch(e){if(e.code==="auth/popup-blocked")await signInWithRedirect(auth,provider);else throw e;}
 });
 const setup=el("accountSetup");
 function setupBase(title){
  setup.replaceChildren(make("h2",title));setup.hidden=false;el("welcome").hidden=true;el("workspace").hidden=true;
  const exit=make("button","تسجيل الخروج");exit.type="button";exit.onclick=()=>signOut(auth);return exit;
 }
 function field(form,label,type,value,autocomplete){
  const l=make("label",label),input=make("input");input.type=type;input.value=value||"";input.required=true;
  if(autocomplete)input.autocomplete=autocomplete;l.append(input);form.append(l);return input;
 }
 function verification(u){
  const exit=setupBase("تأكيد البريد الإلكتروني"),p=make("p","افتح رابط التأكيد اللي اتبعت إلى "+u.email+"، وبعدها اضغط تم التأكيد.");
  const status=make("p");status.setAttribute("role","status");
  const check=make("button","تم التأكيد"),resend=make("button","إعادة إرسال الرابط");
  check.className="primary";check.onclick=async()=>{try{await reload(u);if(u.emailVerified)location.reload();else status.textContent="البريد لسه غير مؤكد.";}catch(e){status.textContent=message(e);}};
  resend.onclick=async()=>{try{await sendEmailVerification(u);status.textContent="تم إرسال رابط جديد.";}catch(e){status.textContent=message(e);}};
  setup.append(p,check,resend,exit,status);
 }
 function onboarding(u,profile){
  const exit=setupBase("إكمال ملفك الشخصي"),form=make("form");
  const name=field(form,"الاسم","text",profile.displayName||u.displayName,"name");
  const username=field(form,"اسم المستخدم","text",profile.username,"username");
  username.dir="ltr";username.pattern="[a-z0-9_]{3,20}";username.title="من 3 إلى 20 حرفًا إنجليزيًا صغيرًا أو رقمًا أو _";
  const birthday=field(form,"تاريخ الميلاد","date",profile.birthDate,"bday");
  const bio=make("textarea");bio.placeholder="نبذة عنك";form.append(bio);
  const privacy=make("label"),privateBox=make("input");privateBox.type="checkbox";privacy.append(privateBox,document.createTextNode(" حساب خاص"));form.append(privacy);
  const details=make("details"),summary=make("summary","قراءة الشروط والأحكام"),copy=make("pre",terms);details.append(summary,copy);form.append(details);
  const consent=make("label"),agree=make("input");agree.type="checkbox";agree.required=true;consent.append(agree,document.createTextNode(" أوافق على الشروط والأحكام وسياسة الاستخدام"));form.append(consent);
  const save=make("button","حفظ الحساب"),status=make("p");save.type="submit";save.className="primary";status.setAttribute("role","status");form.append(save,status);
  form.onsubmit=async e=>{
   e.preventDefault();save.disabled=true;
   try{
    const handle=username.value.trim().toLowerCase();
    if(!/^[a-z0-9_]{3,20}$/.test(handle))throw Error("اسم المستخدم غير صالح.");
    await runTransaction(db,async tx=>{
     const h=doc(db,"usernames",handle),existing=await tx.get(h);
     if(existing.exists()&&existing.data().uid!==u.uid)throw Error("اسم المستخدم محجوز.");
     tx.set(h,{uid:u.uid,username:handle,createdAt:serverTimestamp()});
     tx.set(doc(db,"users",u.uid),{uid:u.uid,email:u.email||"",phoneNumber:u.phoneNumber||"",displayName:name.value.trim(),username:handle,birthDate:birthday.value,bio:bio.value.trim(),photoUrl:"",photoData:"",photoFullData:"",profileComplete:true,privateAccount:privateBox.checked,defaultPostVisibility:privateBox.checked?"friends":"public",emailVerified:u.emailVerified,termsAccepted:true,termsVersion:"2026-12-25",createdAt:serverTimestamp(),updatedAt:serverTimestamp()},{merge:true});
    });
    location.reload();
   }catch(e){status.textContent=message(e);save.disabled=false;}
  };
  setup.append(form,exit);
 }
 function ensure(u,profile){
  setup.hidden=true;setup.replaceChildren();
  if(u.providerData.some(p=>p.providerId==="password")&&!u.emailVerified){verification(u);return false;}
  if(!profile.profileComplete){onboarding(u,profile);return false;}
  return true;
 }
 return {wait:()=>operation,ensure};
}
