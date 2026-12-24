// SPDX-License-Identifier: Apache-2.0

// Goes through the web app in the real Safari of a Mac, which the WebKit that Playwright brings does not stand in for:
//   safaridriver -p 4444 & node tools/web_safari.cjs <built site> <folder for the pictures>
// Opens the sample, builds its accented letters, visits every page, waits for Google's checks and builds the font. Any error on the
// page fails the run, after a picture.
const { createServer } = require('node:http')
const { existsSync, mkdirSync, readFileSync, writeFileSync } = require('node:fs')
const { extname, join, normalize } = require('node:path')

const [site, out] = process.argv.slice(2)
mkdirSync(out, { recursive: true })

const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.wasm': 'application/wasm', '.json': 'application/json', '.png': 'image/png' }
const server = createServer((request, response) => {
  const file = join(site, normalize(decodeURIComponent(new URL(request.url, 'http://x').pathname)).replace(/\/$/, '/index.html'))
  if (!file.startsWith(site) || !existsSync(file)) return response.writeHead(404).end()
  response.writeHead(200, { 'content-type': TYPES[extname(file)] || 'application/octet-stream' })
  response.end(readFileSync(file))
})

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
    writeFileSync(join(out, `safari-${name}.png`), Buffer.from(await driver('GET', `${this.at}/screenshot`), 'base64'))
  }
}

const PAGES = [
  ['Capture', /^No sheets yet$/],
  ['Trace', /Trace/],
  ['Draw', /^Drawing\. /],
  ['Space', /^Control string /],
  ['Check', /Layer one: Fontspector/],
  ['Ship', /^Save a font to try/],
  ['Learn', /Learn/],
  ['Workbook', /Workbook/],
]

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
    await safari.press(/Latin Core: /)
    await safari.press(/^Build (all|it)/)
    await safari.picture('02-built')
    await safari.press(/^Back$/)
    step = 'proof'
    await safari.press(/^Proof$/)
    await safari.find(/^Your words$/)
    await safari.picture('03-proof')
    for (const [index, [page, says]] of PAGES.entries()) {
      step = page
      await safari.press(new RegExp(`^${page}$`))
      await safari.find(says, 240000)
      await safari.picture(`${String(index + 4).padStart(2, '0')}-${page.toLowerCase()}`)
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
