// SPDX-License-Identifier: Apache-2.0

// Goes through the web app in the real Safari of a Mac, which the WebKit that Playwright brings does not stand in for:
//   safaridriver -p 4444 & node tools/web_safari.cjs <built site> <folder for the pictures>
// The Macs that can be rented show no WebGL on their screen (a page with one red WebGL square is blank there too), so the pictures are
// read out of the app's own canvas, where everything it drew is.
// Opens the sample, builds its accented letters, visits every page, waits for Google's checks and builds the font. Any error on the
// page fails the run, after a picture.
const { createServer } = require('node:http')
const { existsSync, mkdirSync, readFileSync, writeFileSync } = require('node:fs')
const { extname, join, normalize } = require('node:path')
const { crc32, deflateSync } = require('node:zlib')

const [site, out] = process.argv.slice(2)
mkdirSync(out, { recursive: true })

const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.wasm': 'application/wasm', '.json': 'application/json', '.png': 'image/png' }
const server = createServer((request, response) => {
  const file = join(site, normalize(decodeURIComponent(new URL(request.url, 'http://x').pathname)).replace(/\/$/, '/index.html'))
  if (!file.startsWith(site) || !existsSync(file)) return response.writeHead(404).end()
  response.writeHead(200, { 'content-type': TYPES[extname(file)] || 'application/octet-stream' })
  response.end(file.endsWith('index.html') ? readFileSync(file, 'utf8').replace('<body>', `<body><script>${KEEP}</script>`) : readFileSync(file))
})

/** Keeps what the app drew readable after its frame is over. Only here: the app itself does without. */
const KEEP = `{ const get = HTMLCanvasElement.prototype.getContext
  HTMLCanvasElement.prototype.getContext = function (kind, asked) { return get.call(this, kind, /webgl/.test(kind) ? { ...asked, preserveDrawingBuffer: true } : asked) } }`

/** The app's canvas as [width, height, its pixels from the bottom row up in base64]. Runs in the page, and leaves WebGL as it was. */
const PIXELS = `(function () {
  let canvas = null
  const walk = (node) => {
    for (const child of node.children || []) {
      if (child.tagName === 'CANVAS') canvas = child
      walk(child)
      if (child.shadowRoot) walk(child.shadowRoot)
    }
  }
  walk(document.body)
  const gl = canvas && canvas.getContext('webgl2')
  if (!gl) return null
  const bound = gl.getParameter(gl.READ_FRAMEBUFFER_BINDING)
  const packed = gl.getParameter(gl.PIXEL_PACK_BUFFER_BINDING)
  gl.bindFramebuffer(gl.READ_FRAMEBUFFER, null)
  gl.bindBuffer(gl.PIXEL_PACK_BUFFER, null)
  const bytes = new Uint8Array(canvas.width * canvas.height * 4)
  gl.readPixels(0, 0, canvas.width, canvas.height, gl.RGBA, gl.UNSIGNED_BYTE, bytes)
  gl.bindFramebuffer(gl.READ_FRAMEBUFFER, bound)
  gl.bindBuffer(gl.PIXEL_PACK_BUFFER, packed)
  let text = ''
  for (let i = 0; i < bytes.length; i += 32768) text += String.fromCharCode.apply(null, bytes.subarray(i, i + 32768))
  return [canvas.width, canvas.height, btoa(text)]
})()`

/** A PNG of [pixels], RGBA with the bottom row first. */
function png(width, height, pixels) {
  const rows = Buffer.alloc((width * 4 + 1) * height)
  for (let y = 0; y < height; y++) pixels.copy(rows, y * (width * 4 + 1) + 1, (height - 1 - y) * width * 4, (height - y) * width * 4)
  const chunk = (name, data) => {
    const body = Buffer.concat([Buffer.from(name), data])
    const whole = Buffer.alloc(body.length + 8)
    whole.writeUInt32BE(data.length, 0)
    body.copy(whole, 4)
    whole.writeUInt32BE(crc32(body), body.length + 4)
    return whole
  }
  const head = Buffer.alloc(13)
  head.writeUInt32BE(width, 0)
  head.writeUInt32BE(height, 4)
  head.set([8, 6, 0, 0, 0], 8)
  return Buffer.concat([Buffer.from('89504e470d0a1a0a', 'hex'), chunk('IHDR', head), chunk('IDAT', deflateSync(rows)), chunk('IEND', Buffer.alloc(0))])
}

const DRIVER = 'http://127.0.0.1:4444'
const rest = (ms) => new Promise((done) => setTimeout(done, ms))

async function driver(method, path, body) {
  const answer = await fetch(DRIVER + path, { method, body: body && JSON.stringify(body), headers: { 'content-type': 'application/json' } })
  const { value } = await answer.json()
  if (value && value.error) throw new Error(`${value.error}: ${value.message}`)
  return value
}

/** Everything the page says to a screen reader, with the middle of where it is. Runs in the page. */
const SPOKEN = `(function () {
  const found = []
  const walk = (node) => {
    for (const child of node.children || []) {
      const own = (child.getAttribute('aria-label') || [...child.childNodes].filter((n) => n.nodeType === 3).map((n) => n.textContent).join(' ')).trim()
      const box = child.getBoundingClientRect()
      if (own && box.width && child.tagName !== 'STYLE' && child.tagName !== 'SCRIPT') found.push({ text: own, x: box.x + box.width / 2, y: box.y + box.height / 2 })
      walk(child)
      if (child.shadowRoot) walk(child.shadowRoot)
    }
  }
  walk(document.body)
  return found
})()`
const WATCH = `window.__errors = []
addEventListener('error', (e) => __errors.push(e.message + ' ' + ((e.error && e.error.stack) || '').slice(0, 600)))
addEventListener('unhandledrejection', (e) => __errors.push(String((e.reason && e.reason.stack) || e.reason).slice(0, 700)))`

class Safari {
  static async open(address) {
    const session = await driver('POST', '/session', { capabilities: { alwaysMatch: { browserName: 'safari' } } })
    const safari = new Safari()
    safari.at = `/session/${session.sessionId}`
    console.log(`Safari ${session.capabilities.browserVersion}`)
    await driver('POST', `${safari.at}/window/rect`, { width: 1100, height: 860 })
    await driver('POST', `${safari.at}/url`, { url: address })
    await safari.run(WATCH)
    return safari
  }

  run(script) {
    return driver('POST', `${this.at}/execute/sync`, { script, args: [] })
  }

  async find(text, wait = 60000) {
    for (const until = Date.now() + wait; ; await rest(200)) {
      const errors = await this.run('return window.__errors')
      if (errors.length) throw new Error(errors[0])
      const hit = (await this.run(`return ${SPOKEN}`)).filter((said) => text.test(said.text)).at(-1)
      if (hit) return hit
      if (Date.now() > until) throw new Error(`nothing here says ${text}`)
    }
  }

  async press(text) {
    const { x, y } = await this.find(text)
    const moves = [
      { type: 'pointerMove', duration: 0, x: Math.round(x), y: Math.round(y) },
      { type: 'pointerDown', button: 0 },
      { type: 'pause', duration: 40 },
      { type: 'pointerUp', button: 0 },
    ]
    await driver('POST', `${this.at}/actions`, { actions: [{ type: 'pointer', id: 'mouse', parameters: { pointerType: 'mouse' }, actions: moves }] })
    await rest(400)
  }

  async picture(name) {
    await rest(1500)
    const drawn = await this.run(`return ${PIXELS}`)
    if (!drawn) throw new Error('there is no canvas to picture')
    const [width, height, text] = drawn
    const pixels = Buffer.from(text, 'base64')
    writeFileSync(join(out, `safari-${name}.png`), png(width, height, pixels))
    const colours = new Set()
    for (let i = 0; i < pixels.length; i += 4) colours.add(pixels.readUInt32BE(i))
    if (colours.size < 20) throw new Error(`${name} is blank: ${colours.size} colours in it`)
  }
}

/** Every page: what is pressed to get there from the one before it, and what it says once it is up. */
const PAGES = [
  ['Capture', /^No sheets yet$/],
  ['Trace', /Trace/],
  ['Draw', /^Drawing\. /],
  ['Space', /^Test word /],
  ['Check', /Google Fonts' with Fontspector/],
  ['Export', /^Save the font file/],
  ['Learn', /Learn/],
  ['Workbook', /Workbook/],
]

/** The rooms that are not a place of their own on the navbar: Finish opens on Check, and Learn and the Workbook are in the menu. */
const PRESSED_FIRST = { Check: /^Finish$/, Learn: /^Menu$/, Workbook: /^Menu$/ }

/** An entry of the menu says what it is for after its name. */
const IN_THE_MENU = { Learn: /^Learn /, Workbook: /^Workbook / }

server.listen(0, '127.0.0.1', async () => {
  const safari = await Safari.open(`http://127.0.0.1:${server.address().port}/`)
  let step = 'open'
  try {
    await safari.find(/Try the sample/, 120000)
    await safari.picture('01-opened')
    step = 'sample'
    await safari.press(/Try the sample/)
    await safari.press(/^Import$/)
    step = 'accents'
    await safari.press(/of \d+ characters/)
    await safari.press(/^Build (all|it)/)
    await safari.picture('02-built')
    await safari.press(/^Back$/)
    step = 'words'
    await safari.press(/^See it in words$/)
    await safari.find(/^Your words$/)
    await safari.picture('03-words')
    await safari.press(/^See it in words$/)
    step = 'weights'
    await safari.press(/^Weights$/)
    await safari.find(/Draw a second weight/)
    await safari.press(/^Add a weight$/)
    await safari.press(/^Bold/)
    await safari.find(/^Weight: Bold/)
    await safari.picture('04-weights')
    for (const [index, [page, says]] of PAGES.entries()) {
      step = page
      if (PRESSED_FIRST[page]) await safari.press(PRESSED_FIRST[page])
      if (page !== 'Check') await safari.press(IN_THE_MENU[page] || new RegExp(`^${page}$`))
      await safari.find(says, 240000)
      await safari.picture(`${String(index + 5).padStart(2, '0')}-${page.toLowerCase()}`)
    }
    console.log('Every page came up.')
  } catch (error) {
    console.log(`Stopped at ${step}: ${error.message}`)
    await safari.picture(`stopped-at-${step.toLowerCase()}`).catch(() => {})
    process.exitCode = 1
  }
  await driver('DELETE', safari.at).catch(() => {})
  server.close()
  setTimeout(() => process.exit(), 500)
})
