import {
  EmailAuthProvider, reauthenticateWithCredential, updatePassword,
  linkWithCredential, sendPasswordResetEmail, sendEmailVerification
} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-auth.js";
import {
  addDoc, collection, deleteDoc, doc, getDoc, getDocs, onSnapshot, orderBy, query, runTransaction,
  serverTimestamp, updateDoc, where
} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js";

const make=(tag,text)=>{const n=document.createElement(tag);if(text!==undefined&&text!==null)n.textContent=text;return n;};
const action=(label,fn,report)=>{const b=make("button",label);b.type="button";b.onclick=()=>Promise.resolve().then(fn).catch(e=>{if(report)report(e);else window.alert(e?.message||String(e));});return b;};
const field=(label,type="text",value="")=>{const wrap=make("label",label),input=make("input");input.type=type;input.value=value??"";wrap.append(input);return {wrap,input};};
const note=text=>{const n=make("p",text);n.className="settings-note";return n;};
const readImage=file=>new Promise((resolve,reject)=>{const r=new FileReader();r.onload=()=>resolve(String(r.result).split(",")[1]);r.onerror=reject;r.readAsDataURL(file);});

export function createSettings({auth,db,user,getProfile,setProfile,go,fail}){
 const host=document.getElementById("view");
 const back=()=>action("العودة للإعدادات",()=>render("home"),fail);
 function shell(title,description=""){
  host.replaceChildren();
  const card=make("section");card.className="panel settings-panel";
  const top=make("div");top.className="settings-heading";
  top.append(make("h2",title),action("رجوع",()=>render("home"),fail));
  card.append(top);if(description)card.append(note(description));host.append(card);return card;
 }
 function status(parent){const s=make("p","");s.className="settings-status";s.setAttribute("role","status");parent.append(s);return s;}
 function row(parent,label,control){const l=make("label",label);l.className="settings-row";l.append(control);parent.append(l);return l;}
 async function render(which="home"){
  if(!user){go("feed");return;}
  if(which==="home"){
   const p=shell("الإعدادات والخصوصية","كل إعدادات حسابك على DOOSHAT من الكمبيوتر، مع حفظ الخيارات المرتبطة بالحساب على Firebase.");
   const items=[
    ["الملف الشخصي","profile","تعديل الاسم والنبذة والصورة"],
    ["بيانات الحساب","account","اسم المستخدم والبريد وكلمة المرور"],
    ["الخصوصية","privacy","الجمهور الافتراضي وتنزيل صور المنشورات"],
    ["الأمان وتسجيل الدخول","security","تأكيد البريد وإعادة تعيين كلمة المرور"],
    ["اللغة","language","العربية أو English"],
    ["الإشعارات","notifications","إذن إشعارات المتصفح والتنبيهات"],
    ["اختبار أجهزة الكمبيوتر","devices","اختبار الميكروفون والكاميرا ومشاركة الشاشة"],
    ["المستخدمون المحظورون","blocked","إدارة قائمة الحظر"],
    ["مشاركة DOOSHAT","share","إرسال رابط المنصة للآخرين"],
    ["المساعدة والدعم","support","إرسال طلب ومتابعة الرد"],
    ["حول DOOSHAT","about","معلومات المنصة وإصدار الويب"]
   ];
   const grid=make("div");grid.className="settings-grid";
   for(const [title,key,desc] of items){const b=action("",()=>render(key),fail);b.className="settings-tile";b.append(make("b",title),make("small",desc),make("span","فتح ←"));grid.append(b);}
   p.append(grid);
   const theme=action(document.documentElement.dataset.theme==="dark"?"تفعيل المظهر الفاتح":"تفعيل المظهر الداكن",()=>{
    const next=document.documentElement.dataset.theme==="dark"?"light":"dark";
    document.documentElement.dataset.theme=next;localStorage.setItem("dooshat-theme",next);
    updateDoc(doc(db,"users",user.uid),{preferredTheme:next}).catch(fail);render("home");
   },fail);p.append(theme);
   getDoc(doc(db,"admins",user.uid)).then(s=>{
    if(s.exists()&&s.data()?.active===true)p.append(action("مركز إدارة DOOSHAT",()=>location.href="../admin/",fail));
   }).catch(()=>{});
   return;
  }
  if(which==="profile"){
   const p=shell("تعديل الملف الشخصي","التغييرات تُحفظ على نفس ملفك الموجود في التطبيق.");
   const profile=getProfile()||{};
   const name=field("الاسم الظاهر","text",profile.displayName||user.displayName||"");
   const bio=field("نبذة عنك","text",profile.bio||"");
   const photo=field("الصورة الشخصية","file");photo.input.accept="image/*";
   const s=status(p);
   p.append(name.wrap,bio.wrap,photo.wrap,action("حفظ الملف الشخصي",async()=>{
    if(!name.input.value.trim())throw Error("اكتب الاسم الظاهر.");
    const changes={displayName:name.input.value.trim(),bio:bio.input.value.trim(),updatedAt:serverTimestamp()};
    if(photo.input.files[0]){
     const f=photo.input.files[0];if(!f.type.startsWith("image/")||f.size>650000)throw Error("اختر صورة أقل من 650 كيلوبايت.");
     changes.photoData=await readImage(f);
    }
    await updateDoc(doc(db,"users",user.uid),changes);setProfile({...getProfile(),...changes});s.textContent="تم حفظ الملف الشخصي.";
   }),back());return;
  }
  if(which==="account"){
   const p=shell("بيانات الحساب","تغيير اسم المستخدم يتم بحجز الاسم الجديد وتحديث سجل الحساب في عملية واحدة.");
   const profile=getProfile()||{};
   p.append(note("البريد الإلكتروني: "+(user.email||"غير مضاف")));
   const username=field("اسم المستخدم (3–20 حرفًا إنجليزيًا أو رقمًا أو _)","text",profile.username||"");username.input.dir="ltr";username.input.autocomplete="off";
   const s=status(p);
   p.append(username.wrap,action("حفظ اسم المستخدم",async()=>{
    const next=username.input.value.trim().replace(/^@/,"").toLowerCase();
    if(!/^[a-z0-9_]{3,20}$/.test(next))throw Error("اسم المستخدم يجب أن يكون من 3 إلى 20 حرفًا إنجليزيًا صغيرًا أو رقمًا أو _.");
    const userRef=doc(db,"users",user.uid),newRef=doc(db,"usernames",next),old=(profile.username||"").toLowerCase(),oldRef=old?doc(db,"usernames",old):null;
    await runTransaction(db,async tx=>{
     const [u,n,o]=await Promise.all([tx.get(userRef),tx.get(newRef),oldRef&&old!==next?tx.get(oldRef):Promise.resolve(null)]);
     if(!u.exists())throw Error("ملف الحساب غير موجود.");
     if(n.exists()&&n.data().uid!==user.uid)throw Error("اسم المستخدم محجوز؛ اختر اسمًا آخر.");
     if(oldRef&&old!==next&&o?.exists()&&o.data().uid===user.uid)tx.delete(oldRef);
     tx.set(newRef,{uid:user.uid,username:next,createdAt:serverTimestamp()});
     tx.set(userRef,{username:next,updatedAt:serverTimestamp()},{merge:true});
    });
    setProfile({...getProfile(),username:next});s.textContent="تم تحديث اسم المستخدم.";
   }));
   p.append(make("h3","كلمة المرور"));
   const providers=user.providerData.map(x=>x.providerId);
   const hasPassword=providers.includes("password");
   if(hasPassword){
    const current=field("كلمة المرور الحالية","password"),next=field("كلمة المرور الجديدة (6 أحرف على الأقل)","password"),confirm=field("تأكيد كلمة المرور الجديدة","password");
    p.append(current.wrap,next.wrap,confirm.wrap,action("تحديث كلمة المرور",async()=>{
     if(next.input.value.length<6)throw Error("كلمة المرور الجديدة يجب ألا تقل عن 6 أحرف.");
     if(next.input.value!==confirm.input.value)throw Error("تأكيد كلمة المرور غير مطابق.");
     if(!user.email)throw Error("لا يوجد بريد إلكتروني مرتبط بالحساب.");
     await reauthenticateWithCredential(user,EmailAuthProvider.credential(user.email,current.input.value));
     await updatePassword(user,next.input.value);s.textContent="تم تغيير كلمة المرور بنجاح.";
     current.input.value=next.input.value=confirm.input.value="";
    }));
   }else{
    const email=field("البريد الإلكتروني لربط كلمة مرور","email",user.email||"");
    const pass=field("كلمة مرور جديدة (6 أحرف على الأقل)","password");
    p.append(note("حسابك لا يحتوي على تسجيل دخول بكلمة مرور. يمكنك ربط كلمة مرور بنفس حسابك بدل إنشاء حساب جديد."),email.wrap,pass.wrap,action("ربط كلمة المرور بالحساب الحالي",async()=>{
     if(!email.input.value.trim()||pass.input.value.length<6)throw Error("أدخل بريدًا صحيحًا وكلمة مرور من 6 أحرف على الأقل.");
     const credential=EmailAuthProvider.credential(email.input.value.trim(),pass.input.value);
     await linkWithCredential(user,credential);await sendEmailVerification(user);s.textContent="تم ربط بيانات الدخول. أرسلنا رسالة لتأكيد البريد.";
    }));
   }
   p.append(back());return;
  }
  if(which==="privacy"){
   const p=shell("الخصوصية","هذه الإعدادات مرتبطة بحسابك، وتُستخدم على الويب والتطبيق عند قراءة الحقول المشتركة.");
   const profile=getProfile()||{};
   const audience=make("select");
   for(const [v,t] of [["public","عام — الكل"],["friends","الأصدقاء فقط"],["private","أنا فقط"]]){const o=make("option",t);o.value=v;audience.append(o);}
   audience.value=profile.defaultPostVisibility||"public";
   row(p,"الجمهور الافتراضي للمنشورات الجديدة",audience);
   const downloads=make("input");downloads.type="checkbox";downloads.checked=profile.allowPostImageDownloads!==false;
   row(p,"السماح للآخرين بتحميل صور منشوراتي",downloads);
   p.append(note("لا يشمل هذا الخيار صورة الملف الشخصي أو صورة الغلاف. يظل تنزيل صور المنشورات خاضعًا لصلاحيات رؤية المنشور."));
   const s=status(p);
   p.append(action("حفظ إعدادات الخصوصية",async()=>{
    const changes={defaultPostVisibility:audience.value,allowPostImageDownloads:downloads.checked,updatedAt:serverTimestamp()};
    await updateDoc(doc(db,"users",user.uid),changes);setProfile({...getProfile(),...changes});s.textContent="تم حفظ إعدادات الخصوصية.";
   }),action("إدارة المستخدمين المحظورين",()=>render("blocked")),back());return;
  }
  if(which==="security"){
   const p=shell("الأمان وتسجيل الدخول","إجراءات آمنة من Firebase للحساب الحالي.");
   p.append(note("طريقة الدخول: "+user.providerData.map(x=>x.providerId).join("، ")));
   if(user.email){
    p.append(note("البريد: "+user.email+(user.emailVerified?" — مؤكد ✓":" — غير مؤكد")));
    p.append(action("إرسال رابط إعادة تعيين كلمة المرور",async()=>{await sendPasswordResetEmail(auth,user.email);s.textContent="تم إرسال رابط إعادة التعيين إلى بريدك.";}));
    if(!user.emailVerified)p.append(action("إعادة إرسال تأكيد البريد",async()=>{await sendEmailVerification(user);s.textContent="تم إرسال رسالة تأكيد جديدة.";}));
   }else p.append(note("الحساب لا يحتوي على بريد إلكتروني. أضف بريدًا من صفحة بيانات الحساب إذا كانت طريقة الدخول تسمح بذلك."));
   const s=status(p);p.append(action("تسجيل الخروج من هذا المتصفح",async()=>{if(confirm("هل تريد تسجيل الخروج؟"))await auth.signOut();}),back());return;
  }
  if(which==="language"){
   const p=shell("لغة التطبيق","اختيار اللغة يُحفظ في هذا المتصفح وعلى ملف الحساب.");
   const select=make("select");for(const [v,t] of [["ar","العربية"],["en","English"]]){const o=make("option",t);o.value=v;select.append(o);}
   select.value=localStorage.getItem("dooshat-language")||getProfile()?.uiLanguage||"ar";row(p,"لغة الواجهة",select);
   const s=status(p);p.append(action("حفظ اللغة",async()=>{
    const value=select.value;localStorage.setItem("dooshat-language",value);
    await updateDoc(doc(db,"users",user.uid),{uiLanguage:value});
    document.documentElement.lang=value;document.documentElement.dir=value==="ar"?"rtl":"ltr";s.textContent="تم حفظ اللغة. بعض النصوص ستظهر بالإنجليزية بعد تحديث الواجهة.";
   }),back());return;
  }
  if(which==="notifications"){
   const p=shell("إشعارات المتصفح","يمكنك استقبال تنبيهات أثناء استخدام DOOSHAT، والسماح بإشعارات النظام من إعدادات المتصفح.");
   const state=make("p","حالة الإذن: "+(("Notification" in window)?Notification.permission:"هذا المتصفح لا يدعم الإشعارات"));
   p.append(state);
   const s=status(p);
   p.append(action("تفعيل إشعارات هذا المتصفح",async()=>{
    if(!("Notification" in window))throw Error("المتصفح لا يدعم إشعارات الويب.");
    const permission=await Notification.requestPermission();state.textContent="حالة الإذن: "+permission;
    if(permission==="granted"){const reg=await navigator.serviceWorker?.ready;if(reg)await reg.showNotification("DOOSHAT",{body:"تم تفعيل إشعارات المتصفح بنجاح.",icon:"./dooshat-logo-black.png"});s.textContent="تم تفعيل الإشعارات على هذا المتصفح.";}
    else s.textContent="لم يتم منح إذن الإشعارات.";
   }));
   p.append(note("تظهر الإشعارات الحية داخل الموقع، ويمكن للمتصفح عرض تنبيهات أثناء فتح الموقع. إشعارات الدفع عند إغلاق المتصفح تحتاج إعداد Web Push/VAPID مستقلًا ولم يتم تفعيلها بعد."));
   p.append(back());return;
  }
  if(which==="devices"){
   const p=shell("اختبار أجهزة الكمبيوتر","اختبر الأجهزة من المتصفح بأذونات واضحة. الاختبار لا يبدأ إلا بعد ضغطك على الزر.");
   const preview=make("video");preview.autoplay=true;preview.playsInline=true;preview.muted=true;preview.className="device-preview";preview.hidden=true;
   const state=note("لم يبدأ أي اختبار بعد.");p.append(preview,state);
   let activeStream=null;
   const stop=()=>{activeStream?.getTracks().forEach(t=>t.stop());activeStream=null;preview.srcObject=null;preview.hidden=true;};
   p.append(action("اختبار الميكروفون",async()=>{
    stop();if(!navigator.mediaDevices?.getUserMedia)throw Error("الميكروفون غير متاح في هذا المتصفح.");
    activeStream=await navigator.mediaDevices.getUserMedia({audio:true});
    state.textContent="الميكروفون يعمل: "+(activeStream.getAudioTracks()[0]?.label||"تم منح الإذن")+". اضغط إيقاف الاختبار بعد الانتهاء.";
   }));
   p.append(action("اختبار الكاميرا",async()=>{
    stop();if(!navigator.mediaDevices?.getUserMedia)throw Error("الكاميرا غير متاحة في هذا المتصفح.");
    activeStream=await navigator.mediaDevices.getUserMedia({video:true});preview.srcObject=activeStream;preview.hidden=false;
    state.textContent="الكاميرا تعمل. تأكد من ظهور صورتك في المعاينة.";
   }));
   p.append(action("اختبار مشاركة الشاشة",async()=>{
    stop();if(!navigator.mediaDevices?.getDisplayMedia)throw Error("مشاركة الشاشة غير مدعومة في هذا المتصفح.");
    activeStream=await navigator.mediaDevices.getDisplayMedia({video:true});preview.srcObject=activeStream;preview.hidden=false;
    activeStream.getVideoTracks()[0].addEventListener("ended",()=>{stop();state.textContent="انتهت مشاركة الشاشة."},{once:true});
    state.textContent="مشاركة الشاشة تعمل. يمكنك إيقافها من المتصفح أو من الزر أدناه.";
   }));
   p.append(action("إيقاف الاختبار وإغلاق الكاميرا والميكروفون",()=>{stop();state.textContent="تم إيقاف جميع الأجهزة.";}),back());
   return;
  }
  if(which==="share"){
   const p=shell("مشاركة DOOSHAT","شارك رابط نسخة الويب مع أصدقائك.");
   const base=location.pathname.endsWith("/")?location.pathname.slice(0,-1):location.pathname;
    const link=location.origin+base+"/";
   p.append(note(link),action("مشاركة الرابط",async()=>{
    if(navigator.share)await navigator.share({title:"DOOSHAT",text:"انضم إلى مجتمع DOOSHAT",url:link});
    else{await navigator.clipboard.writeText(link);window.alert("تم نسخ رابط DOOSHAT.");}
   }),action("نسخ رابط DOOSHAT",async()=>{await navigator.clipboard.writeText(link);window.alert("تم نسخ الرابط.");}),back());
   return;
  }
  if(which==="blocked"){
   const p=shell("المستخدمون المحظورون","يمكنك مراجعة الأشخاص المحظورين وإلغاء الحظر.");
   const list=make("div");p.append(list);
   const s=status(p);
   try{
    const snap=await getDocs(query(collection(db,"blocks"),where("blockerUid","==",user.uid)));
    if(!snap.size)list.append(note("لا يوجد مستخدمون محظورون."));
    for(const d of snap.docs){const target=d.data().blockedUid;const item=make("article");item.className="settings-blocked";
     item.append(make("b",target||"مستخدم"));
     item.append(action("إلغاء الحظر",async()=>{await deleteDoc(d.ref);item.remove();s.textContent="تم إلغاء الحظر."; }));list.append(item);
    }
   }catch(e){s.textContent="تعذر تحميل قائمة الحظر: "+(e.message||e);}
   p.append(back());return;
  }
  if(which==="support"){
   const p=shell("مركز المساعدة والدعم","أرسل المشكلة وتابع رد فريق الإدارة من نفس الحساب.");
   const subject=field("عنوان المشكلة","text"),body=make("textarea");body.placeholder="اشرح المشكلة بالتفصيل…";
   p.append(subject.wrap,body);
   const s=status(p);
   p.append(action("إرسال طلب الدعم",async()=>{
    if(subject.input.value.trim().length<3||body.value.trim().length<5)throw Error("اكتب عنوانًا وتفاصيل أوضح للمشكلة.");
    await addDoc(collection(db,"supportTickets"),{
     userUid:user.uid,userName:getProfile()?.displayName||"مستخدم DOOSHAT",email:user.email||"",
     subject:subject.input.value.trim(),message:body.value.trim(),status:"new",createdAt:serverTimestamp(),appVersion:"web"
    });subject.input.value="";body.value="";s.textContent="تم إرسال طلب الدعم.";
   }));
   const history=make("div");p.append(make("h3","طلبات الدعم السابقة"),history);
   
   const stop=onSnapshot(query(collection(db,"supportTickets"),where("userUid","==",user.uid)),snap=>{
    history.replaceChildren();const rows=snap.docs.sort((a,b)=>(b.data().createdAt?.toMillis?.()||0)-(a.data().createdAt?.toMillis?.()||0)).slice(0,30);
    if(!rows.length)history.append(note("لا توجد طلبات دعم سابقة."));
    for(const d of rows){const t=d.data(),a=make("article");a.className="settings-ticket";a.append(make("b",t.subject||"طلب دعم"),make("small","الحالة: "+({resolved:"تم الحل",in_progress:"قيد المتابعة",new:"جديد"}[t.status]||t.status||"جديد")),make("p",t.message||""));if(t.adminReply)a.append(make("p","رد الإدارة: "+t.adminReply));history.append(a);}
   },e=>{s.textContent=e.message;});
   window.addEventListener("pagehide",stop,{once:true});
   p.append(back());return;
  }
  if(which==="about"){
   const p=shell("حول DOOSHAT","مساحتك للتواصل والمشاركة.");
   p.append(make("h3","DOOSHAT"),note("نسخة الويب — متصلة بمشروع Firebase نفسه المستخدم في التطبيق."),note("المتاح: تسجيل الدخول، المنشورات، القصص، الأصدقاء، المحادثات، المجموعات، الفيديوهات، الملف الشخصي، المكالمات الصوتية الفردية، والإعدادات الأساسية."),note("يمكنك اختبار الميكروفون والكاميرا ومشاركة الشاشة من قسم اختبار الأجهزة. أما المكالمات الجماعية ومشاركة الشاشة داخل المكالمة وإشعارات الدفع عند إغلاق المتصفح فتحتاج تنفيذًا إضافيًا."),action("تحميل تطبيق Android",()=>window.open("https://github.com/dooshat/dooshat/releases/latest","_blank"),fail));
   p.append(back());return;
  }
 }
 return {render};
}
