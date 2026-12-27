// Local media editing. Files are uploaded only when the user publishes.
export function editMedia(file){
 if(!file)return Promise.reject(Error("اختر صورة أو فيديو أولًا"));
 if(!/^(image|video)\//.test(file.type))return Promise.reject(Error("نوع الملف غير مدعوم"));
 return new Promise((resolve,reject)=>{
  const d=document.createElement("dialog");d.className="studio-dialog";
  const make=(tag,text)=>{const n=document.createElement(tag);if(text!=null)n.textContent=text;return n;};
  const title=make("h2","استوديو الوسائط"),canvas=make("canvas"),ctx=canvas.getContext("2d");
  const controls=make("div"),status=make("p"),actions=make("div");actions.className="actions";status.setAttribute("role","status");
  const label=(text,input)=>{const l=make("label",text);l.append(input);controls.append(l);};
  const select=values=>{const s=make("select");for(const [v,t] of values){const o=make("option",t);o.value=v;s.append(o);}return s;};
  const ratio=select([["original","الأصل"],["1","مربع 1:1"],["0.5625","طولي 9:16"],["1.7777778","عرضي 16:9"]]);
  const filter=select([["none","بدون"],["grayscale(1)","أبيض وأسود"],["sepia(.45)","دافئ"],["brightness(1.18)","إضاءة أعلى"],["contrast(1.2)","تباين"]]);
  const text=make("input");text.placeholder="نص فوق الوسائط";
  const color=make("input");color.type="color";color.value="#ffffff";
  let rotation=0,source=null,objectUrl=URL.createObjectURL(file),recording=false,recorder=null,stream=null,audio=null,frame=0,finished=false;
  const video=file.type.startsWith("video/");
  const media=video?make("video"):make("img");if(video){media.playsInline=true;media.preload="auto";}
  label("الأبعاد",ratio);label("التأثير",filter);label("النص",text);label("لون النص",color);
  const start=make("input"),end=make("input");
  if(video){start.type=end.type="number";start.min=end.min="0";start.step=end.step=".1";start.value="0";label("بداية الفيديو بالثواني",start);label("نهاية الفيديو بالثواني",end);}
  const rotate=make("button","تدوير"),save=make("button","حفظ التعديل"),cancel=make("button","إلغاء");
  save.className="primary";rotate.type=save.type=cancel.type="button";actions.append(rotate,save,cancel);d.append(title,canvas,controls,actions,status);document.body.append(d);d.showModal();
  function cleanup(){
   cancelAnimationFrame(frame);if(video)media.pause();
   stream?.getTracks().forEach(t=>t.stop());audio?.close().catch(()=>{});URL.revokeObjectURL(objectUrl);d.remove();
  }
  function finish(value){if(finished)return;finished=true;cleanup();resolve(value);}
  function abort(){if(recording&&recorder?.state==="recording")recorder.stop();finish(null);}
  cancel.onclick=abort;d.oncancel=e=>{e.preventDefault();abort();};
  function draw(){
   if(!source)return;
   const w=video?media.videoWidth:media.naturalWidth,h=video?media.videoHeight:media.naturalHeight;if(!w||!h)return;
   const swap=rotation%180!==0,sw=swap?h:w,sh=swap?w:h;
   const r=ratio.value==="original"?sw/sh:Number(ratio.value);
   const scale=Math.min(1,1920/Math.max(sw,sh)),cw=Math.round((r>=sw/sh?sw:sh*r)*scale),ch=Math.round(cw/r);
   if(canvas.width!==cw||canvas.height!==ch){canvas.width=cw;canvas.height=ch;}
   const fit=Math.max(cw/sw,ch/sh);
   ctx.clearRect(0,0,cw,ch);ctx.save();ctx.translate(cw/2,ch/2);ctx.rotate(rotation*Math.PI/180);ctx.filter=filter.value;
   ctx.drawImage(media,-w*fit/2,-h*fit/2,w*fit,h*fit);ctx.restore();
   if(text.value.trim()){
    ctx.save();ctx.font="bold "+Math.max(18,Math.round(cw*.055))+"px system-ui";ctx.textAlign="center";ctx.direction="rtl";
    ctx.lineWidth=Math.max(3,cw*.005);ctx.strokeStyle="#000a";ctx.fillStyle=color.value;
    ctx.strokeText(text.value,cw/2,ch*.82,cw*.9);ctx.fillText(text.value,cw/2,ch*.82,cw*.9);ctx.restore();
   }
  }
  function animate(){draw();if(recording)frame=requestAnimationFrame(animate);}
  media.onload=()=>{source=media;draw();};
  media.onloadedmetadata=()=>{if(video){source=media;end.value=String(Math.round(media.duration*10)/10);media.currentTime=0;}};
  media.onloadeddata=()=>{source=media;draw();};
  media.onerror=()=>{status.textContent="تعذر قراءة الملف";save.disabled=true;};
  if(video)media.src=objectUrl;else media.src=objectUrl;
  controls.oninput=()=>{if(video&&source&&!recording&&Number(start.value)<media.duration)media.currentTime=Math.max(0,Number(start.value));draw();};
  if(video)media.onseeked=draw;
  rotate.onclick=()=>{rotation=(rotation+90)%360;draw();};
  save.onclick=async()=>{
   if(!source)return;save.disabled=true;
   try{
    if(!video){
     draw();const blob=await new Promise(r=>canvas.toBlob(r,"image/jpeg",.92));
     if(!blob)throw Error("تعذر تصدير الصورة");
     finish(new File([blob],"edited-"+Date.now()+".jpg",{type:"image/jpeg"}));return;
    }
    const from=Number(start.value),to=Number(end.value);
    if(!Number.isFinite(from)||!Number.isFinite(to)||from<0||to<=from||to>media.duration+.2)throw Error("اختر بداية ونهاية صالحتين");
    if(!canvas.captureStream||typeof MediaRecorder==="undefined")throw Error("تصدير الفيديو غير متاح في هذا المتصفح");
    const mime=["video/webm;codecs=vp9,opus","video/webm;codecs=vp8,opus","video/webm"].find(t=>MediaRecorder.isTypeSupported(t));
    if(!mime)throw Error("المتصفح لا يدعم تصدير الفيديو");
    media.currentTime=from;await new Promise(r=>{if(!media.seeking)r();else media.addEventListener("seeked",r,{once:true});});
    stream=canvas.captureStream(30);
    if(typeof AudioContext!=="undefined"){
     audio=new AudioContext();const input=audio.createMediaElementSource(media),dest=audio.createMediaStreamDestination();input.connect(dest);dest.stream.getAudioTracks().forEach(t=>stream.addTrack(t));await audio.resume();
    }
    recorder=new MediaRecorder(stream,{mimeType:mime});const chunks=[];
    recorder.ondataavailable=e=>{if(e.data.size)chunks.push(e.data);};
    recorder.onstop=()=>{if(!finished)finish(new File(chunks,"edited-"+Date.now()+".webm",{type:"video/webm"}));};
    recording=true;status.textContent="جارٍ تجهيز الفيديو…";controls.querySelectorAll("input,select").forEach(n=>n.disabled=true);rotate.disabled=true;
    media.ontimeupdate=()=>{if(media.currentTime>=to&&recorder.state==="recording"){recording=false;recorder.stop();media.pause();}};
    media.onended=()=>{if(recorder.state==="recording"){recording=false;recorder.stop();}};
    recorder.start();await media.play();animate();
   }catch(e){status.textContent=e.message;save.disabled=false;recording=false;if(recorder?.state==="recording")recorder.stop();}
  };
 });
}
