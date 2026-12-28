const vm = require('node:vm'), assert = require('node:assert/strict'), fs = require('node:fs');
const read = file => fs.readFileSync(__dirname+'/../app/src/main/assets/extensions/colabdeck_spike/'+file,'utf8');
const manifest = JSON.parse(read('manifest.json'));
assert.equal(manifest.content_scripts[0].all_frames,true);
assert.equal(manifest.content_scripts[0].match_about_blank,true);
assert(!manifest.permissions.includes('<all_urls>'));
let relay, observer;
const out = [];
const runtime = {
  id:'test', onConnect:{addListener(){}}, onMessage:{addListener(fn){relay=fn}},
  sendNativeMessage:async (name,m)=>{assert.equal(name,'colabdeck_native');out.push(m);return 'ACK'},
  sendMessage:msg=>relay(msg,{id:'test',url:'https://foo.googleusercontent.com/output',frameId:4})
};
const ctx={browser:{runtime},console,URL,setTimeout,window:{top:{}},document:{documentElement:{}},
 MutationObserver:class {constructor(fn){observer=fn} observe(){}}
};
vm.runInNewContext(read('background.js'),ctx);
vm.runInNewContext(read('scanner.js'),ctx);
const url='https://test-spike.trycloudflare.com';
observer([{type:'childList',addedNodes:[{nodeType:3,data:url+' '+url+' https://fake.gradio.live.bad https://ok.gradio.live/?token=secret'}]}]);
setImmediate(()=>{
 assert.deepEqual(out.map(m=>m.type).sort(),['PING_ACK','PING_TEST','TUNNEL','TUNNEL']);
 assert.deepEqual(out.filter(m=>m.url).map(m=>m.url),[url,'https://ok.gradio.live']);
 assert(out.every(m=>m.frame===4 && m.nested && m.host==='foo.googleusercontent.com'));
 console.log('PASS simulated ACK, iframe metadata, mutation, duplicate, suffix and token filtering');
});
