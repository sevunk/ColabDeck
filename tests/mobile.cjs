const fs=require('node:fs'),vm=require('node:vm'), assert=require('node:assert/strict');
const code=fs.readFileSync('app/src/main/assets/extensions/colabdeck_spike/scanner.js','utf8');
let receive,watch,tick,events={},style={},messages=[],banner='';
const window={dispatchEvent(){}};window.top=window;
const document={
 documentElement:{append(){}},createElement(){return style},
 addEventListener(e,f){events[e]=f},querySelectorAll(){return [{innerText:banner,getClientRects:()=>[1],closest:()=>false}]}
};
const runtime={connect:()=>({onMessage:{addListener(f){receive=f}}}),sendMessage:async m=>{messages.push(m);return 'ACK'}};
vm.runInNewContext(code,{console,window,document,browser:{runtime},location:{hostname:'colab.research.google.com'},
 Event:class{},setInterval(f){tick=f},MutationObserver:class{constructor(f){watch=f}observe(){}}});
for(const mode of ['editor','outside','output']){
 const parentElement={closest:x=>mode==='editor'?x.includes('monaco'):mode==='output'&&x.includes('colab-output')};
 watch([{type:'characterData',target:{nodeType:3,parentElement,data:'https://'+mode+'.gradio.live/?key=redacted'}}]);
}
assert.deepEqual(messages.filter(m=>m.url).map(m=>m.url),['https://output.gradio.live']);
assert.equal(messages.at(-1).type,'TUNNEL_OUTPUT');
receive({compact:true,focus:true});assert(style.textContent.includes('#sidebar'));
assert(!/font-size|letter-spacing|line-height|transform/.test(style.textContent));
receive({compact:false,focus:false});assert.equal(style.textContent,'');
banner='Runtime terputus';tick();tick();banner='';tick();
assert.equal(messages.filter(m=>m.type==='UI_LOST').length,1);
assert(!messages.some(m=>m.type==='UI_BACK'));
banner='Terhubung';tick();assert.equal(messages.at(-1).type,'UI_BACK');
console.log('PASS simulated editor exclusion, output-only scan, reversible CSS, UI signal transitions');
