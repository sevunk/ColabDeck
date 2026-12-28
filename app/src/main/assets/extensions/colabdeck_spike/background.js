browser.runtime.onMessage.addListener(async (msg, sender) => {
  if (sender.id !== browser.runtime.id || !['PING_TEST','PING_ACK','TUNNEL','TUNNEL_OUTPUT','UI_LOST','UI_BACK','HIDDEN','VISIBLE','INPUT_CODE','INPUT_END'].includes(msg.type)) return;
  try {
    const ack = await browser.runtime.sendNativeMessage('colabdeck_native', {
      type: msg.type, url: msg.url || '', frame: sender.frameId ?? -1,
      host: new URL(sender.url || 'about:blank').hostname || 'blank',
      nested: msg.nested === true
    });
    if (ack !== 'ACK') throw Error('Missing native ACK');
    return ack;
  } catch (e) {
    console.error('ColabDeck native relay failed', e);
    throw e;
  }
});

// One native configuration port, opened after a real scanner handshake.
let native, config;
const pages = new Set();
function connect() {
  if (native || !pages.size) return;
  native = browser.runtime.connectNative('colabdeck_native');
  native.onMessage.addListener(data => {
    config = data;
    for (const port of pages) {
      try { port.postMessage(config); } catch { pages.delete(port); }
    }
  });
  native.onDisconnect.addListener(() => {
    native = null;
    if (pages.size) setTimeout(connect, 2000);
  });
}
browser.runtime.onConnect.addListener(port => {
  if (port.name !== 'display' || port.sender.id !== browser.runtime.id ||
      port.sender.frameId !== 0 || new URL(port.sender.url).hostname !== 'colab.research.google.com') return;
  pages.add(port);
  port.onDisconnect.addListener(() => pages.delete(port));
  if (config) port.postMessage(config);
  connect();
});
