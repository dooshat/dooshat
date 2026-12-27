(function(){
  const script=document.currentScript;
  const fontUrl=new URL('../app/src/main/assets/fonts/DOOSHAT-Symbol.ttf',script&&script.src?script.src:location.href).href;
  const style=document.createElement('style');
  style.textContent=`
    @font-face{font-family:DooshatSymbol;src:url("${fontUrl}") format("truetype");font-display:block}
    .brand-word-display{display:inline-block;white-space:nowrap;direction:ltr;unicode-bidi:isolate}
    .brand-word-display::after{content:"\\e000";display:inline-block;font-family:DooshatSymbol,sans-serif;font-size:.72em;font-weight:normal;vertical-align:middle;margin-left:.12em}
    .brand-d-symbol{position:relative!important;display:inline-block!important;color:transparent!important;-webkit-text-fill-color:transparent!important;vertical-align:baseline}
    .brand-d-symbol::after{content:"\\e000";position:absolute;inset:0;color:var(--doo-letter-color,currentColor);-webkit-text-fill-color:var(--doo-letter-color,currentColor);font-family:DooshatSymbol,sans-serif;font-size:1em;font-weight:normal;font-style:normal;line-height:inherit;text-align:center;pointer-events:none}
    .doo-input-wrap{display:inline-grid;position:relative;vertical-align:middle;min-width:0}
    .doo-input-wrap>.doo-input-mirror,.doo-input-wrap>input,.doo-input-wrap>textarea{grid-area:1/1;box-sizing:border-box;width:100%;height:100%;min-width:0;margin:0}
    .doo-input-wrap>.doo-input-mirror{z-index:0;overflow:hidden;white-space:pre;pointer-events:none;color:var(--doo-input-color);font:var(--doo-input-font);letter-spacing:var(--doo-input-spacing);line-height:var(--doo-input-line);text-align:var(--doo-input-align);direction:var(--doo-input-direction);padding:var(--doo-input-padding);border:var(--doo-input-border);border-radius:var(--doo-input-radius);background:transparent}
    .doo-input-wrap>input,.doo-input-wrap>textarea{position:relative;z-index:1;background:transparent!important;color:transparent!important;-webkit-text-fill-color:transparent!important;caret-color:var(--doo-input-color);text-shadow:none!important}
    .doo-input-wrap>textarea{white-space:pre-wrap!important;overflow-wrap:break-word}
    .doo-input-placeholder{opacity:.58}
  `;
  document.head.appendChild(style);
  const skip='script,style,noscript,textarea,input,select,option,.brand-d-symbol';
  function symbolize(node){
    if(!node||node.nodeType!==Node.TEXT_NODE||!node.nodeValue||!/[Dd]/.test(node.nodeValue)||node.parentElement?.closest(".brand-word-display,.wordmark-text"))return;
    const value=node.nodeValue,fragment=document.createDocumentFragment(),re=/[Dd]/g;let last=0,match;
    while((match=re.exec(value))){
      fragment.appendChild(document.createTextNode(value.slice(last,match.index)));
      const span=document.createElement('span');span.className='brand-d-symbol';span.setAttribute('aria-label',match[0]);
      const color=getComputedStyle(node.parentElement||document.body).color;span.style.setProperty('--doo-letter-color',color);
      span.textContent=match[0];fragment.appendChild(span);last=match.index+1;
    }
    fragment.appendChild(document.createTextNode(value.slice(last)));
    node.parentNode&&node.parentNode.replaceChild(fragment,node);
  }
  function accentWord(node){
    if(!node||node.nodeType!==Node.TEXT_NODE||!node.nodeValue||!/DOOSHAT/i.test(node.nodeValue)||node.parentElement?.closest('.brand-word-display,.wordmark-text'))return;
    const value=node.nodeValue,re=/DOOSHAT/gi,fragment=document.createDocumentFragment();let last=0,match;
    while((match=re.exec(value))){
      fragment.appendChild(document.createTextNode(value.slice(last,match.index)));
      const word=document.createElement('span');word.className='brand-word-display';word.dir='ltr';
      const prefix=document.createElement('span');prefix.className='brand-doo';prefix.textContent=match[0].slice(0,3);
      word.append(prefix,document.createTextNode(match[0].slice(3)));fragment.appendChild(word);last=match.index+match[0].length;
    }
    fragment.appendChild(document.createTextNode(value.slice(last)));node.parentNode&&node.parentNode.replaceChild(fragment,node);
  }
  function scan(root){
    if(!root)return;
    const walker=document.createTreeWalker(root,NodeFilter.SHOW_TEXT,{acceptNode(n){const p=n.parentElement;if(!p||p.closest(skip))return NodeFilter.FILTER_REJECT;return NodeFilter.FILTER_ACCEPT;}});
    const nodes=[];while(walker.nextNode())nodes.push(walker.currentNode);
    nodes.forEach(n=>{accentWord(n);});
    const walker2=document.createTreeWalker(root,NodeFilter.SHOW_TEXT,{acceptNode(n){const p=n.parentElement;if(!p||p.closest(skip))return NodeFilter.FILTER_REJECT;return NodeFilter.FILTER_ACCEPT;}});
    const letters=[];while(walker2.nextNode())letters.push(walker2.currentNode);letters.forEach(symbolize);
  }
  function mirrorInput(input){
    if(input.dataset.dooshatMirror==='1'||input.disabled||input.readOnly||input.type==='password'||input.type==='file'||input.type==='hidden'||/^(button|submit|reset|checkbox|radio|range|color|date|time)$/i.test(input.type))return;
    input.dataset.dooshatMirror='1';
    const cs=getComputedStyle(input),wrap=document.createElement('span'),mirror=document.createElement('div');
    wrap.className='doo-input-wrap';mirror.className='doo-input-mirror';mirror.setAttribute('aria-hidden','true');
    const parent=input.parentNode;if(!parent)return;parent.insertBefore(wrap,input);wrap.appendChild(mirror);wrap.appendChild(input);
    const copy=(name)=>cs.getPropertyValue(name);
    wrap.style.width=copy('width');wrap.style.height=copy('height');wrap.style.flex=copy('flex');wrap.style.alignSelf=copy('align-self');
    wrap.style.margin=copy('margin');wrap.style.maxWidth=copy('max-width');wrap.style.minWidth=copy('min-width');
    mirror.style.setProperty('--doo-input-color',copy('color'));mirror.style.setProperty('--doo-input-font',copy('font'));
    mirror.style.setProperty('--doo-input-spacing',copy('letter-spacing'));mirror.style.setProperty('--doo-input-line',copy('line-height'));
    mirror.style.setProperty('--doo-input-align',copy('text-align'));mirror.style.setProperty('--doo-input-direction',copy('direction'));
    mirror.style.setProperty('--doo-input-padding',copy('padding'));mirror.style.setProperty('--doo-input-border',copy('border-width')+' solid transparent');
    mirror.style.setProperty('--doo-input-radius',copy('border-radius'));
    function update(){
      const value=input.value||input.placeholder||'';
      mirror.replaceChildren();
      if(!input.value&&input.placeholder)mirror.classList.add('doo-input-placeholder');else mirror.classList.remove('doo-input-placeholder');
      const re=/[Dd]/g;let last=0,m;
      while((m=re.exec(value))){mirror.append(document.createTextNode(value.slice(last,m.index)));const span=document.createElement('span');span.className='brand-d-symbol';span.setAttribute('aria-label',m[0]);span.style.setProperty('--doo-letter-color',copy('color'));span.textContent=m[0];mirror.append(span);last=m.index+1;}
      mirror.append(document.createTextNode(value.slice(last)));
      mirror.scrollTop=input.scrollTop;mirror.scrollLeft=input.scrollLeft;
    }
    input.addEventListener('input',update);input.addEventListener('scroll',update);input.addEventListener('focus',update);input.addEventListener('blur',update);update();
  }
  function scanInputs(root){if(root.nodeType===Node.ELEMENT_NODE){if(root.matches('input,textarea'))mirrorInput(root);root.querySelectorAll&&root.querySelectorAll('input,textarea').forEach(mirrorInput);}}
  scan(document.body);scanInputs(document.body);
  new MutationObserver(records=>records.forEach(record=>record.addedNodes.forEach(node=>{if(node.nodeType===Node.TEXT_NODE){accentWord(node);symbolize(node);}else if(node.nodeType===Node.ELEMENT_NODE){scan(node);scanInputs(node);}}))).observe(document.documentElement,{childList:true,subtree:true});
})();