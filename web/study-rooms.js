import {
  collection, doc, getDocs, query, where, orderBy, limit, onSnapshot,
  addDoc, setDoc, updateDoc, deleteDoc, serverTimestamp
} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js";
import { createRoomSessionId, STUDY_ROOMS, PARTICIPANTS, ROOM_VISIBILITY, ROOM_STATUS, PARTICIPANT_STATE, PLATFORM, DEFAULT_ROOM_SESSION_CAP } from "./study-room-protocol.js";

export function createStudyRooms({db, getUser, getProfile, report, addCleanup}) {
  let active = null, stopParticipants = null, heartbeat = null;
  const el = (tag, text) => { const n=document.createElement(tag); if(text!=null)n.textContent=text; return n; };
  const btn = (text, fn) => { const b=el("button",text); b.type="button"; b.onclick=()=>Promise.resolve().then(fn).catch(report); return b; };
  const stopSession = async () => {
    if(heartbeat) clearInterval(heartbeat); heartbeat=null;
    if(stopParticipants) stopParticipants(); stopParticipants=null;
    if(active){ const old=active; active=null;
      try { await updateDoc(doc(db,STUDY_ROOMS,old.roomId,PARTICIPANTS,old.sessionId),{state:PARTICIPANT_STATE.LEFT,lastSeenAt:serverTimestamp()}); } catch(e) { console.warn("Room session cleanup",e); }
    }
  };
  async function join(roomId, roomData, root) {
    await stopSession();
    const u=getUser(), p=getProfile()||{};
    if(!u) throw Error("سجّل الدخول أولًا.");
    const sessionId=createRoomSessionId();
    const session={uid:u.uid,sessionId,platform:PLATFORM.WEB,displayName:p.displayName||u.displayName||"عضو DOOSHAT",
      photoUrl:p.photoUrl||u.photoURL||"",micEnabled:false,cameraEnabled:false,screenSharing:false,
      speaking:false,pingMs:null,joinedAt:serverTimestamp(),lastSeenAt:serverTimestamp(),state:PARTICIPANT_STATE.JOINING};
    const ref=doc(db,STUDY_ROOMS,roomId,PARTICIPANTS,sessionId);
    await setDoc(ref,session);
    active={roomId,sessionId};
    root.replaceChildren(el("h2",roomData.name||"غرفة الدراسة"),el("p","تم تسجيل جلسة هذا المتصفح. الاتصال الصوتي الجماعي لم يُفعّل بعد."));
    const roster=el("section");roster.className="panel";roster.append(el("h3","المشاركون"));root.append(roster);
    stopParticipants=onSnapshot(collection(db,STUDY_ROOMS,roomId,PARTICIPANTS),snap=>{
      roster.replaceChildren(el("h3","المشاركون"));
      snap.docs.filter(d=>d.data().state!=="left").forEach(d=>{
        const v=d.data(), row=el("p",(v.displayName||"عضو")+" — "+(v.platform==="android"?"أندرويد":"الويب")+(v.micEnabled?" · الميكروفون مفتوح":" · مكتوم"));
        roster.append(row);
      });
    },report);
    heartbeat=setInterval(()=>updateDoc(ref,{lastSeenAt:serverTimestamp()}).catch(report),25000);
    root.append(btn("مغادرة الغرفة",async()=>{await stopSession();render(root);}));
  }
  async function create(root, name, visibility) {
    const u=getUser(); if(!u) throw Error("سجّل الدخول أولًا.");
    const clean=name.trim(); if(clean.length<3||clean.length>60) throw Error("اسم الغرفة يجب أن يكون من 3 إلى 60 حرفًا.");
    const ref=await addDoc(collection(db,STUDY_ROOMS),{
      schemaVersion:1,ownerUid:u.uid,name:clean,visibility,status:ROOM_STATUS.OPEN,
      invitedUids:visibility===ROOM_VISIBILITY.PRIVATE?[u.uid]:[],
      maxParticipants:DEFAULT_ROOM_SESSION_CAP,createdAt:serverTimestamp(),updatedAt:serverTimestamp()
    });
    await join(ref.id,{name:clean},root);
  }
  async function render(root) {
    await stopSession();
    root.replaceChildren();
    const head=el("section");head.className="panel";
    head.append(el("h2","غرف الدراسة الصوتية"),el("p","غرف مشتركة بين تطبيق DOOSHAT ونسخة الويب. لكل جهاز جلسة مستقلة."));
    const name=el("input");name.placeholder="اسم الغرفة";name.maxLength=60;
    const visibility=el("select");visibility.append(new Option("غرفة عامة","public"),new Option("غرفة خاصة","private"));
    head.append(name,visibility,btn("إنشاء غرفة",()=>create(root,name.value,visibility.value)));
    root.append(head);
    const list=el("div");root.append(list);
    const q=query(collection(db,STUDY_ROOMS),where("visibility","==","public"),where("status","==","open"),orderBy("createdAt","desc"),limit(30));
    const stop=onSnapshot(q,snap=>{
      list.replaceChildren(el("h3","الغرف العامة"));
      if(!snap.size)list.append(el("p","لا توجد غرف عامة مفتوحة حاليًا."));
      snap.docs.forEach(d=>{
        const v=d.data(),card=el("article");card.append(el("b",v.name||"غرفة"),el("p","الحد الأقصى: "+(v.maxParticipants||DEFAULT_ROOM_SESSION_CAP)+" جلسات"));
        card.append(btn("دخول",()=>join(d.id,v,root)));list.append(card);
      });
    },report);
    addCleanup(stop);
  }
  return {render};
}
