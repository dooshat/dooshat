import {collection,doc,setDoc,updateDoc,addDoc,onSnapshot,query,where,serverTimestamp} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js";
import { getIceServers } from "./ice-config.js";

// Audio calls use the same call documents and candidate collections as Android.
export function createCalls(db,getUser,report){
 let pc=null,stream=null,ref=null,stops=[],incomingStop=null,queue=[],ready=false,dialog=null,active=false;
 const stopAll=()=>{for(const stop of stops)stop();stops=[];if(pc)pc.close();pc=null;if(stream)stream.getTracks().forEach(t=>t.stop());stream=null;ref=null;queue=[];ready=false;active=false;if(dialog){dialog.remove();dialog=null;}};
 const end=async(status="ended")=>{const r=ref;stopAll();if(r)try{await updateDoc(r,{status,endedAtMillis:Date.now(),updatedAt:serverTimestamp()});}catch(e){report(e);}};
 function ui(title){
  if(dialog)dialog.remove();dialog=document.createElement("dialog");const text=document.createElement("p");text.textContent=title;dialog.append(text);
  const mute=document.createElement("button");mute.textContent="كتم الصوت";mute.onclick=()=>{if(stream){const t=stream.getAudioTracks()[0];t.enabled=!t.enabled;mute.textContent=t.enabled?"كتم الصوت":"تشغيل الصوت";}};
  const hang=document.createElement("button");hang.textContent="إنهاء";hang.onclick=()=>end();dialog.append(mute,hang);dialog.oncancel=e=>{e.preventDefault();end();};document.body.append(dialog);dialog.showModal();return text;
 }
 async function setup(outgoing){
  stream=await navigator.mediaDevices.getUserMedia({audio:true});pc=new RTCPeerConnection({iceServers:await getIceServers()});
  stream.getTracks().forEach(t=>pc.addTrack(t,stream));
  pc.ontrack=e=>{const a=document.createElement("audio");a.autoplay=true;a.srcObject=e.streams[0];dialog?.append(a);a.play().catch(report);};
  pc.onicecandidate=e=>{if(!e.candidate)return;const c=e.candidate;const data={uid:getUser().uid,candidate:c.candidate,sdpMid:c.sdpMid||"0",sdpMLineIndex:c.sdpMLineIndex||0};
   if(ready&&ref)addDoc(collection(ref,outgoing?"callerCandidates":"calleeCandidates"),data).catch(report);else queue.push(data);
  };
 }
 async function publishQueue(outgoing){
  ready=true;const pending=queue;queue=[];for(const c of pending)await addDoc(collection(ref,outgoing?"callerCandidates":"calleeCandidates"),c);
 }
 function remoteCandidates(outgoing){
  const seen=new Set();stops.push(onSnapshot(collection(ref,outgoing?"calleeCandidates":"callerCandidates"),s=>{
   for(const d of s.docs)if(!seen.has(d.id)){seen.add(d.id);const c=d.data();pc?.addIceCandidate({candidate:c.candidate,sdpMid:c.sdpMid,sdpMLineIndex:c.sdpMLineIndex}).catch(report);}
  },report));
 }
 async function start(peer){
  if(active)throw Error("توجد مكالمة جارية");if(peer===getUser()?.uid)return;
  active=true;try{
   ref=doc(collection(db,"calls"));await setup(true);const status=ui("جاري الاتصال…");
   await pc.setLocalDescription(await pc.createOffer());
   await setDoc(ref,{callerUid:getUser().uid,calleeUid:peer,status:"ringing",offerSdp:pc.localDescription.sdp,offerType:"offer",createdAt:serverTimestamp()});
   await publishQueue(true);let answered=false;
   stops.push(onSnapshot(ref,async s=>{try{const d=s.data();if(!d||!pc)return;
    if(d.status==="accepted"&&!answered&&d.answerSdp){answered=true;await pc.setRemoteDescription({type:"answer",sdp:d.answerSdp});remoteCandidates(true);status.textContent="المكالمة متصلة";}
    if(["ended","rejected","missed"].includes(d.status))stopAll();
   }catch(e){report(e);stopAll();}},report));
  }catch(e){stopAll();throw e;}
 }
 async function accept(r,data){
  if(active)return;active=true;ref=r;
  try{await setup(false);const status=ui("جاري الاتصال…");
   await pc.setRemoteDescription({type:"offer",sdp:data.offerSdp});await pc.setLocalDescription(await pc.createAnswer());
   await updateDoc(ref,{status:"accepted",answerSdp:pc.localDescription.sdp,answerType:"answer",acceptedAtMillis:Date.now(),updatedAt:serverTimestamp()});
   await publishQueue(false);remoteCandidates(false);status.textContent="المكالمة متصلة";
   stops.push(onSnapshot(ref,s=>{if(["ended","rejected","missed"].includes(s.data()?.status))stopAll();},report));
  }catch(e){stopAll();report(e);}
 }
 function listen(uid){
  if(incomingStop)incomingStop();if(!uid){stopAll();return;}
  const seen=new Set();incomingStop=onSnapshot(query(collection(db,"calls"),where("calleeUid","==",uid),where("status","==","ringing")),s=>{
   for(const d of s.docs){if(seen.has(d.id)||active)continue;seen.add(d.id);const data=d.data();
    if(data.createdAt?.toMillis && Date.now()-data.createdAt.toMillis()>120000)continue;
    if(dialog)continue;dialog=document.createElement("dialog");const p=document.createElement("p");p.textContent="مكالمة صوتية واردة";dialog.append(p);
    const yes=document.createElement("button"),no=document.createElement("button");yes.textContent="رد";no.textContent="رفض";
    yes.onclick=()=>{dialog.close();dialog.remove();dialog=null;accept(d.ref,data);};
    no.onclick=async()=>{dialog.close();dialog.remove();dialog=null;try{await updateDoc(d.ref,{status:"rejected",endedAtMillis:Date.now()});}catch(e){report(e);}};
    dialog.append(yes,no);document.body.append(dialog);dialog.showModal();
   }
  },report);
 }
 return {start,listen};
}
