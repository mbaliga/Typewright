const { chromium, webkit } = require('playwright')
const { createServer } = require('node:http')
const { readFileSync, existsSync } = require('node:fs')
const { extname, join, normalize } = require('node:path')
const [site, out] = process.argv.slice(2)
const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.mjs': 'text/javascript', '.wasm': 'application/wasm', '.json': 'application/json', '.png': 'image/png' }
const server = createServer((q, r) => { const f = join(site, normalize(decodeURIComponent(new URL(q.url, 'http://x').pathname)).replace(/\/$/, '/index.html')); if (!existsSync(f)) return r.writeHead(404).end(); r.writeHead(200, { 'content-type': TYPES[extname(f)] || 'application/octet-stream' }); r.end(readFileSync(f)) })
function spoken() { const o = []; const w = (n) => { for (const c of n.children || []) { const t = c.getAttribute && (c.getAttribute('aria-label') || [...c.childNodes].filter((x) => x.nodeType === 3).map((x) => x.textContent).join(' ')).trim(); const b = c.getBoundingClientRect(); if (t && b.width && c.tagName !== 'STYLE' && c.tagName !== 'SCRIPT') o.push({ t, x: b.x + b.width / 2, y: b.y + b.height / 2 }); w(c); if (c.shadowRoot) w(c.shadowRoot) } }; w(document.body); return o }
const spy = () => {
  window.__n = { raf: 0, ran: 0, gl: 0, long: [] }
  const raf = window.requestAnimationFrame.bind(window)
  window.requestAnimationFrame = (f) => { window.__n.raf++; return raf((t) => { window.__n.ran++; f(t) }) }
  for (const C of [window.WebGL2RenderingContext, window.WebGLRenderingContext]) if (C) for (const m of ['drawArrays', 'drawElements', 'clear', 'flush', 'drawArraysInstanced', 'drawElementsInstanced', 'drawRangeElements']) { const o = C.prototype[m]; if (o) C.prototype[m] = function (...a) { window.__n.gl++; return o.apply(this, a) } }
  try { new PerformanceObserver((l) => { for (const e of l.getEntries()) window.__n.long.push(Math.round(e.duration)) }).observe({ type: 'longtask', buffered: true }) } catch {}
}
const DEV = { desktop: [chromium, { viewport: { width: 1440, height: 900 } }], phone: [webkit, { viewport: { width: 393, height: 760 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true }] }
;(async () => {
  await new Promise((k) => server.listen(0, '127.0.0.1', k))
  const url = `http://127.0.0.1:${server.address().port}/`
  for (const [name, [b, o]] of Object.entries(DEV)) for (const [fname, font] of [['deco', 'fonts/HyleDeco-Regular.ttf'], ['poppins', 'data/learn-faces/poppins/Poppins-Regular.ttf']]) {
    const br = await b.launch(); const p = await (await br.newContext(o)).newPage(); await p.addInitScript(spy)
    const say = (...a) => console.log(name, fname, ...a)
    p.on('pageerror', (e) => say('PAGEERROR', e.message)); p.on('console', (m) => m.type() === 'error' && say('ERR', m.text().slice(0, 300)))
    const n = () => p.evaluate(() => { const c = window.__n; window.__n = { raf: 0, ran: 0, gl: 0, long: [] }; return JSON.stringify(c) })
    let i = 0; const shot = async (l) => { await p.screenshot({ path: join(out, `${name}-${fname}-${++i}-${l}.png`) }) }
    const find = async (re, ms = 30000) => { const e = Date.now() + ms; for (;;) { const h = (await p.evaluate(spoken)).filter((s) => re.test(s.t)).at(-1); if (h) return h; if (Date.now() > e) throw new Error('no ' + re); await p.waitForTimeout(100) } }
    const tap = async (re) => { const h = await find(re); if (o.hasTouch) await p.touchscreen.tap(h.x, h.y); else await p.mouse.click(h.x, h.y) }
    try {
      let t = Date.now(); await p.goto(url); await find(/Try the sample/, 90000); say('open', Date.now() - t)
      const ch = p.waitForEvent('filechooser'); await tap(/^Open a font/); await (await ch).setFiles(join(process.env.REPO, font)); await find(/^Import$/); await n()
      t = Date.now(); await tap(/^Import$/); await find(/Latin Core: /); say('home', Date.now() - t, await n())
      await shot('said'); say('after shot', await n()); await p.waitForTimeout(1500); await shot('1500ms'); say('idle 1.5s', await n())
      await p.waitForTimeout(1500); say('idle 1.5s', await n())
      if (!o.hasTouch) { await p.mouse.move(700, 300); await p.waitForTimeout(400); await shot('moved'); say('mouse moved', await n()) }
      await p.setViewportSize({ width: o.viewport.width, height: o.viewport.height - 1 }); await p.waitForTimeout(500); await shot('resized'); say('resized', await n())
      for (const s of ['Capture', 'Draw', 'Space', 'Check', 'Ship']) { t = Date.now(); await tap(new RegExp(`^${s}$`)); await p.waitForTimeout(1500); say(s, await n()); await shot(s) }
    } catch (e) { say('STOPPED', e.message); await shot('stopped') }
    await br.close()
  }
  server.close(); process.exit(0)
})()
