// Opens the sample and goes round the pages again and again, to see how often a browser's engine stops. stress.cjs <site> <pw|safari> <seconds>
const { createServer } = require('node:http')
const { readFileSync, existsSync } = require('node:fs')
const { extname, join, normalize } = require('node:path')
const [site, kind, seconds] = process.argv.slice(2)
const PLAIN = `<!doctype html><body style='background:#ddd'><canvas id=a width=300 height=300></canvas><canvas id=b width=300 height=300></canvas><script>const g=a.getContext('webgl2',{preserveDrawingBuffer:true});g.clearColor(1,0,0,1);g.clear(g.COLOR_BUFFER_BIT);const h=b.getContext('webgl2',{alpha:true,depth:true,stencil:true,antialias:false,preserveDrawingBuffer:true});function f(){h.clearColor(0,0,1,1);h.clear(h.COLOR_BUFFER_BIT);requestAnimationFrame(f)}f()</script>`
const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.mjs': 'text/javascript', '.wasm': 'application/wasm', '.json': 'application/json', '.png': 'image/png' }
const server = createServer((q, r) => { const f = join(site, normalize(decodeURIComponent(new URL(q.url, 'http://x').pathname)).replace(/\/$/, '/index.html')); if (q.url.endsWith('plain.html')) return r.writeHead(200, { 'content-type': 'text/html' }).end(PLAIN); if (!existsSync(f)) return r.writeHead(404).end(); r.writeHead(200, { 'content-type': TYPES[extname(f)] || 'application/octet-stream' }); r.end(f.endsWith('index.html') ? readFileSync(f, 'utf8').replace('<body>', '<body><script>{const g=HTMLCanvasElement.prototype.getContext;HTMLCanvasElement.prototype.getContext=function(k,a){return g.call(this,k,/webgl/.test(k)?{...a,preserveDrawingBuffer:true}:a)}}</script>') : f.endsWith('typewright.js') ? watched(readFileSync(f, 'utf8')) : readFileSync(f)) })
const SPOKEN = `(function(){const o=[];const w=(n)=>{for(const c of n.children||[]){const t=c.getAttribute&&(c.getAttribute('aria-label')||[...c.childNodes].filter((x)=>x.nodeType===3).map((x)=>x.textContent).join(' ')).trim();const b=c.getBoundingClientRect();if(t&&b.width&&c.tagName!=='STYLE'&&c.tagName!=='SCRIPT')o.push({t,x:b.x+b.width/2,y:b.y+b.height/2});w(c);if(c.shadowRoot)w(c.shadowRoot)}};w(document.body);return o})()`
const CATCH = `window.__e=[];addEventListener('error',(e)=>__e.push(e.message+' '+(e.error&&e.error.stack||'').slice(0,900)));addEventListener('unhandledrejection',(e)=>__e.push('rejected '+(e.reason&&(e.reason.stack||e.reason))))`
function watched(t) {
  let n = 0
  const out = t.replace(/\(\.\.\.([\w$]+)\)=>\(([\w$]+)=([\w$]+)\.([\w$]+)\.([\w$]+)\)\(\.\.\.\1\)/g, (all, a, me, m, x, name) => { n++; return `(...${a})=>{const __r=${m}.${x}.${name}(...${a});return __r}` })
  if (!watched.said) { watched.said = 1; console.log('REWRITTEN', n) }
  return out
}
const PROBE = `(function(){const out={ua:navigator.userAgent};const ask={alpha:1,depth:1,stencil:8,antialias:0,premultipliedAlpha:1,preserveDrawingBuffer:0,preferLowPowerToHighPerformance:0,failIfMajorPerformanceCaveat:0,enableExtensionsByDefault:1,explicitSwapControl:0,renderViaOffscreenBackBuffer:0,majorVersion:2};for(const [n,a] of [['plain',undefined],['skiko',ask],['webgl1',null]]){const c=document.createElement('canvas');let why='';c.addEventListener('webglcontextcreationerror',(e)=>{why=e.statusMessage});const g=c.getContext(n==='webgl1'?'webgl':'webgl2',a||undefined);if(!g){out[n]='none '+why;continue}const d=g.getExtension('WEBGL_debug_renderer_info');out[n]=[g.getParameter(g.VERSION),g.getParameter(d?d.UNMASKED_RENDERER_WEBGL:g.RENDERER),g.getParameter(g.MAX_TEXTURE_SIZE),g.getError()].join(' | ')}return out})()`
const sleep = (ms) => new Promise((k) => setTimeout(k, ms))
async function pw() {
  const { webkit } = require('playwright')
  const b = await webkit.launch(); console.log('engine', b.version())
  return { fresh: async () => { const c = await b.newContext({ viewport: { width: 393, height: 760 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true }); const p = await c.newPage(); await p.addInitScript(CATCH)
    return { go: (u) => p.goto(u), js: (s) => p.evaluate(s), tap: (x, y) => p.touchscreen.tap(x, y), close: () => c.close() } }, end: () => b.close() }
}
async function safari() {
  const base = 'http://127.0.0.1:4444'
  const call = async (m, path, body) => { const r = await fetch(base + path, { method: m, body: body && JSON.stringify(body), headers: { 'content-type': 'application/json' } }); const j = await r.json(); if (j.value && j.value.error) throw new Error(j.value.error + ' ' + j.value.message); return j.value }
  return { fresh: async () => {
    const s = await call('POST', '/session', { capabilities: { alwaysMatch: { browserName: 'safari' } } }); const id = '/session/' + s.sessionId; if (!safari.said) { safari.said = 1; console.log('engine', s.capabilities.browserVersion) }
    await call('POST', id + '/window/rect', { width: 900, height: 860 })
    const js = (src) => call('POST', id + '/execute/sync', { script: 'return ' + src, args: [] })
    return { shot: () => call('GET', id + '/screenshot'), go: async (u) => { await call('POST', id + '/url', { url: u }); await call('POST', id + '/execute/sync', { script: CATCH, args: [] }) }, js,
      tap: (x, y) => call('POST', id + '/actions', { actions: [{ type: 'pointer', id: 'm', parameters: { pointerType: 'mouse' }, actions: [{ type: 'pointerMove', duration: 0, x: Math.round(x), y: Math.round(y) }, { type: 'pointerDown', button: 0 }, { type: 'pause', duration: 40 }, { type: 'pointerUp', button: 0 }] }] }),
      close: () => call('DELETE', id).catch(() => {}) } }, end: async () => {} }
}
const ALL = ['Capture', 'Trace', 'Draw', 'Space', 'Check', 'Ship', 'Learn', 'Workbook']
const PAGES = [...ALL, ...ALL.slice(0, -1).reverse()]
server.listen(0, '127.0.0.1', async () => {
  const url = `http://127.0.0.1:${server.address().port}/`
  const engine = await (kind === 'safari' ? safari() : pw())
  const until = Date.now() + Number(seconds) * 1000
  let rounds = 0, stops = 0, presses = 0
  while (Date.now() < until) {
    rounds++
    const p = await engine.fresh(); let last = 'open'
    const said = async () => JSON.parse(JSON.stringify(await p.js(SPOKEN)))
    const find = async (re, ms = 40000) => { const end = Date.now() + ms; for (;;) { const h = (await said()).filter((s) => re.test(s.t)).at(-1); if (h) return h; const e = await p.js('window.__e||[]'); if (e.length) throw new Error('E ' + e.join(' || ')); if (Date.now() > end) throw new Error('silent: no ' + re); await sleep(150) } }
    const press = async (re) => { const h = await find(re); await p.tap(h.x, h.y); presses++; await sleep(300) }
    try {
      await p.go(url); if (rounds === 1) { console.log('PROBE', JSON.stringify(await p.js(PROBE))); await sleep(9000);  if (p.shot) require('node:fs').writeFileSync(process.env.SHOT, Buffer.from(await p.shot(), 'base64')); if (p.shot) { const fs = require('node:fs')
        const look = `(function(){const out=[];const w=(n)=>{for(const x of n.children||[]){if(x.tagName==='CANVAS'){const g=x.getContext('webgl2');const px=new Uint8Array(4);let info=null;if(g){g.bindFramebuffer(g.FRAMEBUFFER,null);const row=new Uint8Array(4*x.width);const seen=new Set();for(let y=0;y<x.height;y+=7){g.readPixels(0,y,x.width,1,g.RGBA,g.UNSIGNED_BYTE,row);for(let i=0;i<row.length;i+=12)seen.add(row[i]+','+row[i+1]+','+row[i+2]+','+row[i+3])}info={lost:g.isContextLost(),error:g.getError(),attrs:g.getContextAttributes(),colours:seen.size,some:[...seen].slice(0,5)}}const d=x.toDataURL('image/png');out.push({w:x.width,h:x.height,css:x.getBoundingClientRect().width,data:d.length,info})}w(x);if(x.shadowRoot)w(x.shadowRoot)}};w(document.body);return out})()`
        console.log('CANVAS', JSON.stringify(await p.js(look)))
        try { require('node:child_process').execFileSync('screencapture', ['-x', process.env.SHOT + '.screen.png'], { timeout: 20000 }) } catch (e) { console.log('SCREEN', String(e.message).slice(0, 200)) }
        await p.go(url + 'plain.html'); await sleep(2500); console.log('PLAIN', JSON.stringify(await p.js(look)))
        fs.writeFileSync(process.env.SHOT + '.plain.png', Buffer.from(await p.shot(), 'base64'))
        await p.go(url); await sleep(3000)
      } }; await press(/Try the sample/); last = 'import'; await press(/^Import$/); await find(/Latin Core: /); last = 'set'; await press(/Latin Core: /); await press(/^Build (all|it)/); await sleep(1500); last = 'back'; await press(/^Back$/); await find(/^(Proof|Glyphs|Specimen)$/); last = 'home'
      for (let turn = 0; turn < 9 && Date.now() < until; turn++) for (const page of PAGES.slice(turn ? 1 : 0)) { last = page; const before = JSON.stringify(await said()); await press(new RegExp(`^${page}$`)); const end = Date.now() + 40000; while (JSON.stringify(await said()) === before) { const e = await p.js('window.__e||[]'); if (e.length) throw new Error('E ' + e.join(' || ')); if (Date.now() > end) throw new Error('silent: page did not change'); await sleep(200) } }
    } catch (e) { stops++; console.log('STOP round', rounds, 'at', last, String(e.message).slice(0, 1500)) }
    await p.close()
  }
  console.log('RESULT', kind, 'rounds', rounds, 'stops', stops, 'presses', presses)
  await engine.end(); process.exit(0)
})
