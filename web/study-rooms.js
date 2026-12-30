import {
  collection, doc, getDoc, getDocs, query, where, limit, onSnapshot,
  addDoc, setDoc, updateDoc, runTransaction, serverTimestamp
} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js";
import {
  createRoomSessionId, peerPairId, STUDY_ROOMS, PARTICIPANTS, PEERS,
  ROOM_VISIBILITY, ROOM_STATUS, PARTICIPANT_STATE, PLATFORM, DEFAULT_ROOM_SESSION_CAP
} from "./study-room-protocol.js";
import { getIceServers } from "./ice-config.js";

export function createStudyRooms({db, getUser, getProfile, report, addCleanup}) {
  let active = null;
  const el = (tag, text) => { const n=document.createElement(tag); if(text!=null)n.textContent=text; return n; };
  const btn = (text, fn) => { const b=el("button",text); b.type="button"; b.onclick=()=>Promise.resolve().then(fn).catch(report); return b; };

  async function stopSession() {
    const old=active; active=null;
    if(!old)return;
    if(old.heartbeat)clearInterval(old.heartbeat);
    if(old.speakingTimer)clearInterval(old.speakingTimer);
    try{await old.meterContext?.close();}catch{}
    old.stops.forEach(stop=>{try{stop();}catch{}});
    old.peers.forEach(p=>{try{p.pc.close();}catch{};p.audio?.remove();});
    old.localStream?.getTracks().forEach(t=>t.stop());
    try{
      await updateDoc(doc(db,STUDY_ROOMS,old.roomId,PARTICIPANTS,old.uid),{
        state:PARTICIPANT_STATE.LEFT,micEnabled:false,speaking:false,lastSeenAt:serverTimestamp()
      });
    }catch(e){console.warn("Room session cleanup",e);}
  }

  function startPeer(room, remote) {
    if(!active || active.peers.has(remote.uid) || remote.uid===active.uid)return;
    const state={
      uid:remote.uid,sessionId:remote.sessionId,pairId:peerPairId(active.sessionId,remote.sessionId),
      pc:new RTCPeerConnection({iceServers:active.iceServers}),docReady:false,remoteSet:false,offerStarting:false,
      pendingLocal:[],pendingRemote:[],seen:new Set(),stops:[],audio:null,offerer:active.sessionId<remote.sessionId,
      offerApplied:false,answerApplied:false,candidateAttached:false
    };
    active.peers.set(remote.uid,state);
    const peerRef=doc(db,STUDY_ROOMS,active.roomId,PEERS,state.pairId);
    state.pc.onicecandidate=e=>{
      if(!active||!e.candidate)return;
      const candidate=e.candidate.toJSON();
      const item={uid:active.uid,sessionId:active.sessionId,candidate:candidate.candidate||"",
        sdpMid:candidate.sdpMid||"0",sdpMLineIndex:Number(candidate.sdpMLineIndex??0)};
      if(state.docReady)writeCandidate(state,item);else state.pendingLocal.push(item);
    };
    state.pc.ontrack=e=>{
      if(!active)return;
      if(!state.audio){state.audio=el("audio");state.audio.autoplay=true;state.audio.playsInline=true;state.audio.className="room-remote-audio";active.audioBox.append(state.audio);}
      const stream=e.streams?.[0];
      if(stream)state.audio.srcObject=stream;
      else {const streamFallback=new MediaStream([e.track]);state.audio.srcObject=streamFallback;}
      state.audio.muted=active.speakerMuted;
      state.audio.play().catch(()=>setStatus("اضغط على زر السماعة للسماح بتشغيل الصوت."));
    };
    active.localStream.getTracks().forEach(track=>state.pc.addTrack(track,active.localStream));
    const stopDoc=onSnapshot(peerRef,snap=>{
      if(!active || !active.peers.has(remote.uid))return;
      if(!snap.exists())return;
      const data=snap.data();state.docReady=true;
      attachCandidates(state,peerRef);
      flushLocal(state);
      if(!state.offerer && data.offerSdp && !state.offerApplied){
        state.offerApplied=true;
        state.pc.setRemoteDescription({type:"offer",sdp:data.offerSdp}).then(async()=>{
          state.remoteSet=true;flushRemote(state);
          const answer=await state.pc.createAnswer();
          await state.pc.setLocalDescription(answer);
          await updateDoc(peerRef,{answerSdp:answer.sdp,updatedAt:serverTimestamp()});
          flushLocal(state);
        }).catch(()=>setStatus("تعذر استقبال اتصال أحد المشاركين."));
      }else if(state.offerer && data.answerSdp && !state.answerApplied){
        state.answerApplied=true;
        state.pc.setRemoteDescription({type:"answer",sdp:data.answerSdp})
          .then(()=>{state.remoteSet=true;flushRemote(state);})
          .catch(()=>setStatus("تعذر إكمال الاتصال الصوتي."));
      }
    },report);
    state.stops.push(stopDoc);
    state.pc.oniceconnectionstatechange=()=>{
      if(state.pc.iceConnectionState==="failed")setStatus("الاتصال تعذّر بسبب الشبكة. جرّب شبكة مختلفة.");
      else if(state.pc.iceConnectionState==="connected"||state.pc.iceConnectionState==="completed")setStatus("الصوت متصل.");
    };
    if(state.offerer && !state.docReady)makeOffer(state,peerRef);
  }

  function attachCandidates(state,peerRef){
    if(state.candidateAttached)return;
    state.candidateAttached=true;
    const name=state.offerer?"calleeCandidates":"callerCandidates";
    const stop=onSnapshot(collection(peerRef,name),snap=>{
      snap.docChanges().forEach(change=>{
        if(change.type!=="added"||state.seen.has(change.doc.id))return;
        state.seen.add(change.doc.id);
        const d=change.doc.data();
        const candidate=new RTCIceCandidate({candidate:d.candidate,sdpMid:d.sdpMid||"0",sdpMLineIndex:Number(d.sdpMLineIndex||0)});
        if(state.remoteSet)state.pc.addIceCandidate(candidate).catch(()=>{});
        else state.pendingRemote.push(candidate);
      });
    },report);
    state.stops.push(stop);
  }

  async function makeOffer(state,peerRef){
    try{
      if(state.docReady||state.offerStarting||!active)return;
      state.offerStarting=true;
      const offer=await state.pc.createOffer();
      await state.pc.setLocalDescription(offer);
      await setDoc(peerRef,{
        offerSessionId:active.sessionId,answerSessionId:state.sessionId,
        offerUid:active.uid,answerUid:state.uid,offerSdp:offer.sdp,
        createdAt:serverTimestamp(),updatedAt:serverTimestamp()
      });
      state.docReady=true;flushLocal(state);
    }catch(e){setStatus("تعذر بدء الاتصال الصوتي مع أحد المشاركين.");console.warn(e);}
    finally{state.offerStarting=false;}
  }
  function writeCandidate(state,item){
    if(!active)return;
    const name=state.offerer?"callerCandidates":"calleeCandidates";
    addDoc(collection(db,STUDY_ROOMS,active.roomId,PEERS,state.pairId,name),item).catch(report);
  }
  function flushLocal(state){if(!state.docReady||!active)return;state.pendingLocal.splice(0).forEach(x=>writeCandidate(state,x));}
  function flushRemote(state){if(!state.remoteSet)return;state.pendingRemote.splice(0).forEach(x=>state.pc.addIceCandidate(x).catch(()=>{}));}
  function setStatus(value){if(active?.status)active.status.textContent=value;}

  async function join(roomId,roomData,root){
    await stopSession();
    const u=getUser(),p=getProfile()||{};
    if(!u)throw Error("سجّل الدخول أولًا.");
    if(!navigator.mediaDevices?.getUserMedia)throw Error("المتصفح لا يدعم الميكروفون أو يحتاج اتصالًا آمنًا.");
    const startMuted=roomData.startMuted!==false;
    const iceServers=await getIceServers();
    const localStream=await navigator.mediaDevices.getUserMedia({audio:true,video:false});
    localStream.getAudioTracks().forEach(t=>t.enabled=!startMuted);
    const sessionId=createRoomSessionId();
    const session={
      uid:u.uid,sessionId,platform:PLATFORM.WEB,displayName:p.displayName||u.displayName||"عضو DOOSHAT",
      photoUrl:p.photoUrl||u.photoURL||"",micEnabled:!startMuted,cameraEnabled:false,screenSharing:false,
      speaking:false,pingMs:null,joinedAt:serverTimestamp(),lastSeenAt:serverTimestamp(),state:PARTICIPANT_STATE.JOINING
    };
    const ref=doc(db,STUDY_ROOMS,roomId,PARTICIPANTS,u.uid);
    try{await setDoc(ref,session);}catch(e){localStream.getTracks().forEach(t=>t.stop());throw e;}
    const status=el("p",startMuted?"تم دخول الغرفة — الميكروفون مكتوم.":"تم دخول الغرفة — الميكروفون مفتوح.");
    status.className="room-live-status";
    const roster=el("section");roster.className="room-roster";
    const audioBox=el("div");audioBox.className="room-audio-box";
    const meterContext=window.AudioContext?new AudioContext():null;
    const meter=meterContext?meterContext.createAnalyser():null;
    let meterSource=null,speakingTimer=null,lastSpeaking=false,lastSpeakingWrite=0;
    if(meter&&meterContext){meter.fftSize=512;meterSource=meterContext.createMediaStreamSource(localStream);meterSource.connect(meter);}
    const meterData=meter?new Uint8Array(meter.fftSize):null;
    const controls=el("div");controls.className="room-controls";
    let micOn=!startMuted,speakerMuted=false;
    const control=(icon,label,fn,extra="")=>{
      const b=el("button");b.type="button";b.className="room-control "+extra;
      const img=el("img");img.src="./room-icons/"+icon+".svg";img.alt="";
      const caption=el("span",label);b.append(img,caption);b.onclick=()=>Promise.resolve().then(fn).catch(report);return b;
    };
    const mic=control(micOn?"mic-on":"mic-off",micOn?"كتم الميكروفون":"فتح الميكروفون",async()=>{
      micOn=!micOn;localStream.getAudioTracks().forEach(t=>t.enabled=micOn);
      mic.querySelector("img").src="./room-icons/"+(micOn?"mic-on":"mic-off")+".svg";
      mic.querySelector("span").textContent=micOn?"كتم الميكروفون":"فتح الميكروفون";
      mic.classList.toggle("is-active",micOn);
      await updateDoc(ref,{micEnabled:micOn,lastSeenAt:serverTimestamp()});
      setStatus(micOn?"الميكروفون مفتوح.":"الميكروفون مكتوم.");
    });
    mic.classList.toggle("is-active",micOn);
    const speaker=control("speaker","كتم السماعة",()=>{
      speakerMuted=!speakerMuted;active.speakerMuted=speakerMuted;
      active.peers.forEach(peer=>{if(peer.audio)peer.audio.muted=speakerMuted;});
      speaker.querySelector("span").textContent=speakerMuted?"تشغيل السماعة":"كتم السماعة";
      speaker.classList.toggle("is-active",!speakerMuted);
    },"is-active");
    const video=control("video","الفيديو",()=>setStatus("الفيديو غير مفعّل في الغرف الصوتية حاليًا."));
    const screen=control("screen","مشاركة الشاشة",()=>setStatus("مشاركة الشاشة غير مفعّلة حاليًا."));
    const leave=control("leave","مغادرة الغرفة",async()=>{await stopSession();await render(root);},"room-leave");
    controls.append(mic,speaker,video,screen,leave);
    root.className="room-live-view";
    root.replaceChildren(el("h2",roomData.name||"غرفة DOOSHAT"),status,roster,audioBox,controls);
    active={uid:u.uid,roomId,sessionId,localStream,iceServers,peers:new Map(),stops:[],heartbeat:null,status,audioBox,speakerMuted:false,meterContext,speakingTimer};
    if(meter&&meterData){speakingTimer=setInterval(()=>{
      if(!active||active.roomId!==roomId||micOn===false)return;
      meter.getByteTimeDomainData(meterData);
      let sum=0;for(const n of meterData){const v=(n-128)/128;sum+=v*v;}
      const level=Math.sqrt(sum/meterData.length);
      const speaking=level>0.035;
      const now=Date.now();
      if(speaking!==lastSpeaking&&now-lastSpeakingWrite>650){
        lastSpeaking=speaking;lastSpeakingWrite=now;
        updateDoc(ref,{speaking,lastSeenAt:serverTimestamp()}).catch(()=>{});
      }
    },220);active.speakingTimer=speakingTimer;}
    const stopRoster=onSnapshot(collection(db,STUDY_ROOMS,roomId,PARTICIPANTS),snap=>{
      if(!active||active.roomId!==roomId)return;
      const members=snap.docs.map(d=>d.data()).filter(v=>v.state!=="left");
      roster.replaceChildren(el("h3","المشاركون · "+members.length));
      const grid=el("div");grid.className="room-member-grid";
      members.forEach(v=>{
        const tile=el("article");tile.className="room-member-tile"+(v.speaking?" is-speaking":"");
        const avatar=el("div");avatar.className="room-member-avatar";
        if(v.photoUrl){const img=el("img");img.src=v.photoUrl;img.alt="";img.referrerPolicy="no-referrer";avatar.append(img);}
        else avatar.append(el("span",(v.displayName||"D").trim().slice(0,1).toUpperCase()));
        const name=el("b",v.displayName||"عضو DOOSHAT");
        const badge=el("small",v.micEnabled?"الميكروفون مفتوح":"الميكروفون مكتوم");
        tile.append(avatar,name,badge);grid.append(tile);
      });
      roster.append(grid);
      const remotes=members.filter(v=>v.uid!==u.uid&&v.sessionId);
      const live=new Map(remotes.map(v=>[v.uid,v.sessionId]));
      [...active.peers.keys()].filter(id=>!live.has(id)||active.peers.get(id).sessionId!==live.get(id)).forEach(id=>{
        const old=active.peers.get(id);old.stops.forEach(stop=>stop());old.pc.close();old.audio?.remove();active.peers.delete(id);
      });
      remotes.forEach(v=>startPeer(roomId,v));
    },report);
    active.stops.push(stopRoster);
    active.heartbeat=setInterval(()=>updateDoc(ref,{lastSeenAt:serverTimestamp()}).catch(report),25000);
    await updateDoc(ref,{state:PARTICIPANT_STATE.CONNECTED,lastSeenAt:serverTimestamp()});
  }

  async function create(root,name,visibility,capacity,startMuted){
    const u=getUser();if(!u)throw Error("سجّل الدخول أولًا.");
    const clean=name.trim();if(clean.length<3||clean.length>60)throw Error("اسم الغرفة يجب أن يكون من 3 إلى 60 حرفًا.");
    const ref=await addDoc(collection(db,STUDY_ROOMS),{
      schemaVersion:1,ownerUid:u.uid,name:clean,visibility,status:ROOM_STATUS.OPEN,
      invitedUids:[u.uid],startMuted:startMuted!==false,
      maxParticipants:capacity,inviteCode:"",createdAt:serverTimestamp(),updatedAt:serverTimestamp()
    });
    await join(ref.id,{name:clean,startMuted:startMuted!==false},root);
  }

  async function ensureDefaultRooms(uid){
    const defaults=[
      ["default_five_1","Room 1 Five Max",5],["default_five_2","Room 2 Five Max",5],["default_five_3","Room 3 Five Max",5],
      ["default_ten_1","Room 1 Ten Max",10],["default_ten_2","Room 2 Ten Max",10],["default_ten_3","Room 3 Ten Max",10],
      ["default_two_1","Room 1 Two Max",2],["default_two_2","Room 2 Two Max",2],["default_everyone","Everyone",10]
    ];
    // Create the shared default rooms directly. A transaction first reads a
    // missing document, which Firestore rules correctly reject for non-members.
    await Promise.all(defaults.map(async([id,name,capacity])=>{
      const ref=doc(db,STUDY_ROOMS,id);
      try{
        const existing=await getDoc(ref);
        if(existing.exists()){
          await setDoc(ref,{name,visibility:ROOM_VISIBILITY.PUBLIC,status:ROOM_STATUS.OPEN,
            maxParticipants:capacity,startMuted:true,updatedAt:serverTimestamp()},{merge:true});
        }else{
          await setDoc(ref,{schemaVersion:1,ownerUid:uid,name,visibility:ROOM_VISIBILITY.PUBLIC,
            status:ROOM_STATUS.OPEN,invitedUids:[uid],maxParticipants:capacity,startMuted:true,
            inviteCode:"",createdAt:serverTimestamp(),updatedAt:serverTimestamp()});
        }
      }catch(error){console.warn("Default room initialization",id,error);}
    }));
  }

  async function render(root){
    await stopSession();root.replaceChildren();
    const u=getUser();if(!u)throw Error("سجّل الدخول أولًا.");
    const head=el("section");head.className="panel room-create-panel";
    head.append(el("h2","غرف DOOSHAT الصوتية"));
    const name=el("input");name.placeholder="اسم الغرفة";name.maxLength=60;
    const settings=el("div");settings.className="room-create-settings";
    const capLabel=el("strong","الحد الأقصى للمشاركين");
    const capOptions=el("div");capOptions.className="room-choice-row";
    let capacity=5;
    const capButtons=[2,5,10].map(value=>{
      const option=btn((value===5?"✓ ":"")+value,()=>{
        capacity=value;
        capButtons.forEach(b=>{const selected=Number(b.dataset.value)===capacity;b.classList.toggle("selected",selected);b.textContent=(selected?"✓ ":"")+b.dataset.value;});
      });
      option.dataset.value=String(value);option.className="room-choice"+(value===5?" selected":"");return option;
    });
    capButtons.forEach(b=>capOptions.append(b));
    const visibilityLabel=el("strong","خصوصية الغرفة");
    const visibilityRow=el("div");visibilityRow.className="room-choice-row";
    let visibility="public";
    const publicButton=btn("✓ عامة",()=>{visibility="public";syncVisibility();});
    const privateButton=btn("خاصة",()=>{visibility="private";syncVisibility();});
    [publicButton,privateButton].forEach(b=>{b.className="room-choice";visibilityRow.append(b);});
    function syncVisibility(){
      publicButton.textContent=(visibility==="public"?"✓ ":"")+"عامة";
      privateButton.textContent=(visibility==="private"?"✓ ":"")+"خاصة";
      publicButton.classList.toggle("selected",visibility==="public");
      privateButton.classList.toggle("selected",visibility==="private");
    }
    syncVisibility();
    const muteLabel=el("label");muteLabel.className="room-setting-check";
    const mute=el("input");mute.type="checkbox";mute.checked=true;
    muteLabel.append(mute,el("span","ابدأ الغرفة والميكروفون مكتومًا"));
    settings.append(capLabel,capOptions,visibilityLabel,visibilityRow,muteLabel);
    head.append(name,settings,btn("إنشاء غرفة",()=>create(root,name.value,visibility,capacity,mute.checked)));
    const invite=el("input");invite.placeholder="كود الغرفة الخاصة";
    head.append(invite,btn("دخول بالكود",async()=>{
      const code=invite.value.trim();if(!/^\\d{6}$/.test(code))throw Error("اكتب كود دعوة مكوّنًا من 6 أرقام.");
      const q=query(collection(db,STUDY_ROOMS),where("visibility","==","private"),where("status","==","open"),where("inviteCode","==",code),where("invitedUids","array-contains",u.uid),limit(1));
      const snap=await getDocs(q);if(!snap.size)throw Error("كود الدعوة غير صحيح أو انتهت صلاحية الغرفة.");
      const d=snap.docs[0];await join(d.id,d.data(),root);
    }));
    root.append(head);
    const list=el("div");list.className="room-card-list";root.append(list);
    try{await ensureDefaultRooms(u.uid);}catch(e){console.warn("Default rooms initialization",e);}
    const rooms=new Map();
    const paint=()=>{
      list.replaceChildren();
      const groups=[
        {key:"five",title:"الحد الأقصى 5",items:[...rooms.values()].filter(v=>Number(v.maxParticipants)===5)},
        {key:"ten",title:"الحد الأقصى 10",items:[...rooms.values()].filter(v=>Number(v.maxParticipants)===10&&v.name!=="Everyone")},
        {key:"two",title:"الحد الأقصى 2",items:[...rooms.values()].filter(v=>Number(v.maxParticipants)===2)},
        {key:"everyone",title:"Everyone",items:[...rooms.values()].filter(v=>v.name==="Everyone")}
      ];
      groups.forEach((group,index)=>{
        if(!group.items.length)return;
        const section=el("section");section.className="room-group";
        if(index>0)section.classList.add("room-group-separated");
        section.append(el("h3",group.title));
        const cards=el("div");cards.className="room-group-cards";
        group.items.sort((a,b)=>(a.name||"").localeCompare(b.name||"")).forEach(v=>{
          const card=el("article");card.className="room-card";
          const info=el("div");info.className="room-card-info";
          info.append(el("b",v.name||"غرفة"),el("p","السعة: "+(v.maxParticipants||DEFAULT_ROOM_SESSION_CAP)+" مشاركين"));
          card.append(info,btn("دخول",()=>join(v.id,v,root)));cards.append(card);
        });
        section.append(cards);list.append(section);
      });
      if(!rooms.size)list.append(el("p","لا توجد غرف متاحة حاليًا."));
    };
    const merge=(docs,source)=>{
      for(const d of docs){const v={...d.data(),id:d.id};rooms.set(d.id,v);}
      paint();
    };
    const publicQ=query(collection(db,STUDY_ROOMS),where("visibility","==","public"),where("status","==","open"),limit(50));
    const ownedQ=query(collection(db,STUDY_ROOMS),where("ownerUid","==",u.uid),where("status","==","open"),limit(50));
    const stopPublic=onSnapshot(publicQ,snap=>merge(snap.docs,"public"),error=>{
      console.warn("Public rooms listener",error);
      list.replaceChildren(el("p","تعذر تحميل الغرف العامة. راجع صلاحيات غرف DOOSHAT في Firestore."));
    });
    const stopOwned=onSnapshot(ownedQ,snap=>merge(snap.docs,"owned"),error=>{
      console.warn("Owned rooms listener",error);
      if(!rooms.size)list.replaceChildren(el("p","تعذر تحميل غرفك. راجع اتصال الموقع وصلاحيات Firestore."));
    });
    addCleanup(()=>{stopPublic();stopOwned();});
  }
  return {render};
}
