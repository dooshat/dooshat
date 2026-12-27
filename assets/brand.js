(function(){
  // Website wordmark styling only: never replace ordinary D/d characters.
  function accentWord(node){
    if(!node||node.nodeType!==Node.TEXT_NODE||!node.nodeValue||!/DOOSHAT/i.test(node.nodeValue))return;
    const value=node.nodeValue,re=/DOOSHAT/gi,fragment=document.createDocumentFragment();
    let last=0,match;
    while((match=re.exec(value))){
      fragment.appendChild(document.createTextNode(value.slice(last,match.index)));
      const span=document.createElement('span');
      span.className='brand-doo';
      span.textContent=match[0].slice(0,3);
      fragment.appendChild(span);
      fragment.appendChild(document.createTextNode(match[0].slice(3)));
      last=match.index+match[0].length;
    }
    fragment.appendChild(document.createTextNode(value.slice(last)));
    node.parentNode&&node.parentNode.replaceChild(fragment,node);
  }
  function scan(root){
    if(!root)return;
    const walker=document.createTreeWalker(root,NodeFilter.SHOW_TEXT,{
      acceptNode(n){
        const p=n.parentElement;
        if(!p||p.closest('script,style,noscript,textarea,input,select,option,.brand-doo'))return NodeFilter.FILTER_REJECT;
        return NodeFilter.FILTER_ACCEPT;
      }
    });
    const nodes=[];
    while(walker.nextNode())nodes.push(walker.currentNode);
    nodes.forEach(accentWord);
  }
  scan(document.body);
  new MutationObserver(records=>records.forEach(record=>record.addedNodes.forEach(node=>{
    if(node.nodeType===Node.TEXT_NODE)accentWord(node);
    else if(node.nodeType===Node.ELEMENT_NODE)scan(node);
  }))).observe(document.documentElement,{childList:true,subtree:true});
})();