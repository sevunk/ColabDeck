(() => {
  const nested = window !== window.top;
  const seen = new Set();
  async function emit(type, url = '') {
    for (let i=0; i<3; i++) {
      try {
        if (await browser.runtime.sendMessage({type,url,nested}) === 'ACK') {
          if (type === 'PING_TEST') await emit('PING_ACK');
          return;
        }
      } catch (e) { console.error('Spike relay', e); }
      await new Promise(r => setTimeout(r, 500 * (i+1)));
    }
    seen.delete(url);
  }
  emit('PING_TEST');
  const excluded='script,style,textarea,input,.monaco-editor,.cm-editor,.CodeMirror,[contenteditable=true],colab-code-editor';
  const output='colab-output, colab-output-renderer, .output, .output-area, .output_subarea, .cell-output, [data-output-id]';
  function scan(node) {
    const parent=node.nodeType===1 ? node : node.parentElement;
    if (parent?.closest?.(excluded)) return;
    const inside=nested || parent?.closest?.(output);
    if (node.nodeType === 1) {
      if (node.matches('script,style,textarea,input')) return;
      if (inside && node.matches('a[href]')) inspect(node.href);
      const walk = document.createTreeWalker(node, NodeFilter.SHOW_TEXT);
      while (walk.nextNode()) scan(walk.currentNode);
    } else if (node.nodeType === 3 && inside) {
      inspect(node.data);
    }
  }
  function inspect(text) {
    if (!text || !text.includes('https://')) return;
    for (const m of text.matchAll(/https:\/\/[a-z0-9-]+\.(?:trycloudflare\.com|gradio\.live)(?![\w.@:-])/gi)) {
      // Only report the origin, never query tokens or notebook contents.
      if (seen.size >= 100 || seen.has(m[0])) continue;
      seen.add(m[0]);
      emit(nested?'TUNNEL':'TUNNEL_OUTPUT', m[0]);
    }
  }
  new MutationObserver(records => {
    for (const r of records) {
      if (r.target?.closest?.(excluded)) continue;
      if (r.type === 'characterData') scan(r.target);
      else if (r.type === 'attributes') scan(r.target);
      else for (const n of r.addedNodes) scan(n);
    }
  }).observe(document, {childList:true, subtree:true, characterData:true, attributeFilter:['href']});
  scan(document.documentElement);
  if (nested || location.hostname !== 'colab.research.google.com') return;
  const style=document.createElement('style');
  document.documentElement.append(style);
  const port=browser.runtime.connect({name:'display'});
  port.onMessage.addListener(({compact,focus})=>{
    style.textContent=(compact || focus ? `
      @media(max-width:980px) {
        #notebook-container, #notebook, .notebook-container, .cell-list, colab-cell {
          padding-inline: 4px !important; margin-inline: 0 !important; min-width:0 !important;
        }
        .cell, .cell-content, .cell-input, .inputarea { min-width:0 !important; margin-inline:0 !important; }
        .cell-gutter, .execution-count { min-width:0 !important; }
      }`:'') + (focus ? `
      #top-toolbar, #toolbar, #menubar, #header, #sidebar, #sidebar-container,
      colab-sidebar, colab-left-pane, colab-menu-bar, colab-toolbar, colab-header,
      colab-bottom-bar, #status-bar, .sidebar-container, .notebook-toolbar {
        display:none !important;
      }
      #notebook-container, #notebook, .notebook-container { width:100% !important; max-width:100% !important; }
    `:'');
    window.dispatchEvent(new Event('resize'));
  });
  document.addEventListener('visibilitychange',()=>emit(document.hidden?'HIDDEN':'VISIBLE'));
  for (const event of ['focusin','focusout']) document.addEventListener(event,e=>{
    if (e.composedPath().some(n=>n.matches?.('.monaco-editor,.cm-editor,colab-code-editor')))
      emit(event==='focusin'?'INPUT_CODE':'INPUT_END');
  },true);
  // Colab UI hints only. Never equate a missing banner with a live socket.
  let previous='';
  function check() {
    const items=document.querySelectorAll('[role=alert],[role=status],paper-toast,mat-snack-bar-container,colab-connect-button,#connect,.snackbar');
    for (const el of items) {
      if (!el.getClientRects().length || el.closest(excluded)) continue;
      const t=(el.innerText||'').trim();
      const next=/runtime (terputus|disconnected)|disconnected from runtime/i.test(t)?'UI_LOST':
        /^(terhubung|connected)( to | ke |$)/i.test(t)?'UI_BACK':'';
      if(next) {
        if(previous!==next) emit(next);
        previous=next;
        return;
      }
    }
    previous='';
  }
  setInterval(check,1500);
  check();
})();
