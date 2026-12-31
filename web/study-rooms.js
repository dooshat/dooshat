import {
  collection, doc, getDoc, getDocs, query, where, limit, onSnapshot,
  addDoc, setDoc, updateDoc, runTransaction, serverTimestamp
} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js";
import {
  createRoomSessionId, peerPairId, STUDY_ROOMS, PARTICIPANTS, PEERS,
  ROOM_VISIBILITY, ROOM_STATUS, PARTICIPANT_STATE, PLATFORM, DEFAULT_ROOM_SESSION_CAP
} from "./study-room-protocol.js";

export function createStudyRooms({db, getUser, getProfile, report, addCleanup}) {
  let active = null;
  const el = (tag, text) => { const n=document.createElement(tag); if(text!=null)n.textContent=text; return n; };
  const btn = (text, fn) => { const b=el("button",text); b.type="button"; b.onclick=()=>Promise.resolve().then(fn).catch(report); return b; };

  async function stopSession() {
    const old=active; active=null;
    if(!old)return;
    if(old.heartbeat)clearInterval(old.heartbeat);
    if(old.stops)old.stops.forEach(stop=>{try{stop();}catch{}});
    try{await old.livekit?.disconnect();}catch(e){console.warn("LiveKit disconnect",e);}
    try{
      await updateDoc(doc(db,STUDY_ROOMS,old.roomId,PARTICIPANTS,old.uid),{
        state:PARTICIPANT_STATE.LEFT,micEnabled:false,speaking:false,lastSeenAt:serverTimestamp()
      });
    }catch(e){console.warn("Room session cleanup",e);}
  }

  function setStatus(value){if(active?.status)active.status.textContent=value;}

  async function join(roomId,roomData,root){
    await stopSession();
    const u=getUser(),p=getProfile()||{};
    if(!u)throw Error("سجّل الدخول أولًا.");
    if(!window.isSecureContext)throw Error("اتصال آمن مطلوب لتشغيل الميكروفون.");
    const sessionId=createRoomSessionId();
    const startMuted=false;
    const session={
      uid:u.uid,sessionId,platform:PLATFORM.WEB,displayName:p.displayName||u.displayName||"عضو DOOSHAT",
      photoUrl:p.photoUrl||u.photoURL||"",micEnabled:true,cameraEnabled:false,screenSharing:false,
      speaking:false,pingMs:null,joinedAt:serverTimestamp(),lastSeenAt:serverTimestamp(),state:PARTICIPANT_STATE.JOINING
    };
    const ref=doc(db,STUDY_ROOMS,roomId,PARTICIPANTS,u.uid);
    await setDoc(ref,session);

    const status=el("p","جاري الاتصال بغرفة الصوت الآمنة…");
    status.className="room-live-status";
    const roster=el("section");roster.className="room-roster";
    const audioBox=el("div");audioBox.className="room-audio-box";
    const controls=el("div");controls.className="room-controls";
    const roomHeader=el("div");roomHeader.className="room-live-header";
    const roomTitle=el("h2",roomData.name||"غرفة DOOSHAT");
    const lightButton=el("button","☀");lightButton.type="button";lightButton.className="room-light-toggle";lightButton.setAttribute("aria-label","إضاءة الروم");
    const lightPanel=el("div");lightPanel.className="room-light-panel";lightPanel.hidden=true;
    const lightLabel=el("label","إضاءة الروم");
    const lightRange=el("input");lightRange.type="range";lightRange.min="65";lightRange.max="115";lightRange.value="100";lightRange.step="5";
    const lightValue=el("span","100%");
    lightRange.oninput=()=>{const value=Number(lightRange.value);root.style.setProperty("--room-light",String(value/100));lightValue.textContent=value+"%";};
    lightPanel.append(lightLabel,lightRange,lightValue);
    lightButton.onclick=()=>{lightPanel.hidden=!lightPanel.hidden;};
    roomHeader.append(roomTitle,lightButton);
    root.className="room-live-view";
    root.style.setProperty("--room-light","1");
    root.replaceChildren(roomHeader,lightPanel,status,roster,audioBox,controls);

    const {Room,RoomEvent}=await import("https://cdn.jsdelivr.net/npm/livekit-client@2.26.3/dist/livekit-client.esm.mjs");
    const livekit=new Room({adaptiveStream:false,dynacast:false});
    const audioElements=new Set();
    let micOn=true,speakerMuted=false,lastSpeaking=false;
    active={uid:u.uid,roomId,sessionId,livekit,stops:[],heartbeat:null,status,audioBox,ref,audioElements};

    const control=(icon,label,fn,extra="")=>{
      const b=el("button");b.type="button";b.className="room-control "+extra;
      const img=el("img");img.src="./room-icons/"+icon+".svg";img.alt="";
      const caption=el("span",label);b.append(img,caption);
      b.onclick=()=>Promise.resolve().then(fn).catch(report);return b;
    };
    const mic=control("mic-on","كتم الميكروفون",async()=>{
      micOn=!micOn;
      await livekit.localParticipant.setMicrophoneEnabled(micOn);
      mic.querySelector("img").src="./room-icons/"+(micOn?"mic-on":"mic-off")+".svg";
      mic.querySelector("span").textContent=micOn?"كتم الميكروفون":"فتح الميكروفون";
      mic.classList.toggle("is-active",micOn);
      await updateDoc(ref,{micEnabled:micOn,speaking:false,lastSeenAt:serverTimestamp()});
      setStatus(micOn?"الميكروفون مفتوح.":"الميكروفون مكتوم.");
    });
    mic.classList.add("is-active");
    const speaker=control("speaker","كتم السماعة",()=>{
      speakerMuted=!speakerMuted;
      audioElements.forEach(node=>{node.muted=speakerMuted;});
      speaker.querySelector("span").textContent=speakerMuted?"تشغيل السماعة":"كتم السماعة";
      speaker.classList.toggle("is-active",!speakerMuted);
    },"is-active");
    const video=control("video","الفيديو",()=>setStatus("الفيديو غير مفعّل في الغرف الصوتية حاليًا."));
    const screen=control("screen","مشاركة الشاشة",()=>setStatus("مشاركة الشاشة غير مفعّلة حاليًا."));
    const leave=control("leave","مغادرة الغرفة",async()=>{await stopSession();await render(root);},"room-leave");
    controls.append(mic,speaker,video,screen,leave);

    livekit.on(RoomEvent.TrackSubscribed,(track)=>{
      if(track.kind!=="audio")return;
      setStatus("🟢 تم استقبال مسار صوت مشارك — الاتصال الصوتي نشط.");
      const element=track.attach();
      element.autoplay=true;element.playsInline=true;element.muted=speakerMuted;
      element.className="room-remote-audio";
      audioBox.append(element);audioElements.add(element);
      element.play().catch(()=>setStatus("اضغط على الصفحة للسماح بتشغيل صوت المشاركين."));
    });
    livekit.on(RoomEvent.TrackUnsubscribed,(track)=>{
      track.detach().forEach(element=>{audioElements.delete(element);element.remove();});
      if(!audioElements.size)setStatus("في انتظار وصول صوت المشاركين…");
    });
    livekit.on(RoomEvent.ParticipantConnected,(participant)=>{
      setStatus("انضم "+(participant.name||participant.identity)+" — جاري تهيئة الصوت…");
    });
    livekit.on(RoomEvent.ParticipantDisconnected,()=>{
      setStatus("أحد المشاركين غادر الغرفة.");
    });
    livekit.on(RoomEvent.ActiveSpeakersChanged,(speakers)=>{
      const speaking=speakers.some(participant=>participant.identity===u.uid);
      if(speaking!==lastSpeaking){
        lastSpeaking=speaking;
        updateDoc(ref,{speaking,lastSeenAt:serverTimestamp()}).catch(()=>{});
      }
    });
    livekit.on(RoomEvent.AudioPlaybackStatusChanged,(playing)=>{
      if(!playing)setStatus("اضغط على زر السماعة للسماح بتشغيل الصوت.");
    });
    livekit.on(RoomEvent.ConnectionStateChanged,(state)=>{
      if(state==="reconnecting")setStatus("الاتصال انقطع مؤقتًا — LiveKit بيحاول يعيده…");
      else if(state==="connected")setStatus("اتصال الصوت نشط.");
      else if(state==="disconnected")setStatus("تم فصل اتصال الصوت.");
    });

    try{
      const idToken=await u.getIdToken();
      const response=await fetch("https://dooshat-voice-auth.nanadea00.workers.dev/",{
        method:"POST",
        headers:{"Authorization":"Bearer "+idToken,"Content-Type":"application/json"},
        body:JSON.stringify({roomId})
      });
      const credentials=await response.json();
      if(!response.ok||!credentials.token||!credentials.serverUrl)throw Error(credentials.error||"تعذر إصدار تصريح دخول غرفة الصوت.");
      await livekit.connect(credentials.serverUrl,credentials.token);
      await livekit.localParticipant.setMicrophoneEnabled(true);
      await updateDoc(ref,{state:PARTICIPANT_STATE.CONNECTED,micEnabled:true,lastSeenAt:serverTimestamp()});
      setStatus("الميكروفون مفتوح — اتصال الصوت الآمن جاهز.");
    }catch(error){
      try{await livekit.disconnect();}catch{}
      if(active?.sessionId===sessionId)active=null;
      await updateDoc(ref,{state:PARTICIPANT_STATE.LEFT,micEnabled:false,speaking:false,lastSeenAt:serverTimestamp()}).catch(()=>{});
      throw error;
    }

    const stopRoster=onSnapshot(collection(db,STUDY_ROOMS,roomId,PARTICIPANTS),snap=>{
      if(!active||active.roomId!==roomId)return;
      const members=snap.docs.map(d=>d.data()).filter(v=>v.state!==PARTICIPANT_STATE.LEFT);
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
    },report);
    active.stops.push(stopRoster);
    active.heartbeat=setInterval(()=>updateDoc(ref,{lastSeenAt:serverTimestamp()}).catch(report),25000);
  }

  async function create(root,name,visibility,capacity,startMuted){
    const u=getUser();if(!u)throw Error("سجّل الدخول أولًا.");
    const clean=name.trim();if(clean.length<3||clean.length>60)throw Error("اسم الغرفة يجب أن يكون من 3 إلى 60 حرفًا.");
    const ref=await addDoc(collection(db,STUDY_ROOMS),{
      schemaVersion:1,ownerUid:u.uid,name:clean,visibility,status:ROOM_STATUS.OPEN,
      invitedUids:[u.uid],startMuted:false,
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
            maxParticipants:capacity,startMuted:false,updatedAt:serverTimestamp()},{merge:true});
        }else{
          await setDoc(ref,{schemaVersion:1,ownerUid:uid,name,visibility:ROOM_VISIBILITY.PUBLIC,
            status:ROOM_STATUS.OPEN,invitedUids:[uid],maxParticipants:capacity,startMuted:false,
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
    const mute=el("input");mute.type="checkbox";mute.checked=false;
    muteLabel.append(mute,el("span","ابدأ الغرفة والميكروفون مفتوحًا"));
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
