// SPDX-License-Identifier: Apache-2.0

// Walks through the web app in real browsers and pictures every step, at phone, tablet and computer sizes:
//   NODE_PATH=<folder with playwright> node tools/web_walk.cjs <built site> <folder for the pictures> [device …]
// Touch devices are tapped and never clicked. Each step's picture has beside it a .txt with what the page says to a screen
// reader, which is also how the walk finds what to press. A step that cannot be done fails the walk, after its picture.
// With WALK_AS=newcomer it goes the way of somebody who has no font yet and makes their first one, instead of opening one.
const { chromium, webkit } = require('playwright')
const { createServer } = require('node:http')
const { mkdirSync, readFileSync, writeFileSync, existsSync } = require('node:fs')
const { extname, join, normalize } = require('node:path')

const [site, out, ...only] = process.argv.slice(2)
mkdirSync(out, { recursive: true })

const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.mjs': 'text/javascript', '.wasm': 'application/wasm', '.json': 'application/json', '.png': 'image/png', '.webmanifest': 'application/manifest+json' }
const server = createServer((request, response) => {
  const path = normalize(decodeURIComponent(new URL(request.url, 'http://x').pathname)).replace(/\/$/, '/index.html')
  if (path === '/empty.html') return response.writeHead(200, { 'content-type': 'text/html' }).end('<title>empty</title>')
  const file = join(site, path)
  if (!file.startsWith(site) || !existsSync(file)) return response.writeHead(404).end()
  const body = readFileSync(file)
  response.writeHead(200, { 'content-type': TYPES[extname(file)] || 'application/octet-stream', 'content-length': body.length })
  response.end(request.method === 'HEAD' ? undefined : body)
})

/** The devices with [short] see every page and wait for no check and no build: they are there for how the pages are laid out. */
const DEVICES = {
  desktop: { browser: chromium, options: { viewport: { width: 1440, height: 900 } } },
  phone: { browser: webkit, options: { viewport: { width: 393, height: 760 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true } },
  tablet: { browser: webkit, options: { viewport: { width: 1024, height: 768 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true } },
  android: { browser: chromium, options: { viewport: { width: 412, height: 780 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true } },
  small: { short: true, browser: webkit, options: { viewport: { width: 360, height: 620 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true } },
  sideways: { short: true, browser: webkit, options: { viewport: { width: 852, height: 372 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true } },
  fold: { short: true, browser: chromium, options: { viewport: { width: 673, height: 800 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true } },
  ipad: { short: true, browser: webkit, options: { viewport: { width: 820, height: 1140 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true } },
  split: { short: true, browser: webkit, options: { viewport: { width: 507, height: 940 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true } },
}

/** Everything the app tells a screen reader: its words and where they are. Runs in the page. */
function spoken() {
  const found = []
  const walk = (node) => {
    for (const child of node.children || []) {
      const own = child.getAttribute && (child.getAttribute('aria-label') || [...child.childNodes].filter((n) => n.nodeType === 3).map((n) => n.textContent).join(' ')).trim()
      const box = child.getBoundingClientRect && child.getBoundingClientRect()
      if (own && box && child.tagName !== 'STYLE' && child.tagName !== 'SCRIPT') found.push({ text: own, role: child.getAttribute('role') || '', x: box.x, y: box.y, width: box.width, height: box.height })
      walk(child)
      if (child.shadowRoot) walk(child.shadowRoot)
    }
  }
  walk(document.body)
  return found
}

class Walk {
  constructor(name, page, touch, short) {
    Object.assign(this, { name, page, touch, short, count: 0, problems: [] })
  }

  async picture(label) {
    await this.settled()
    const base = join(out, `${this.name}-${String(++this.count).padStart(2, '0')}-${label}`)
    await this.page.screenshot({ path: `${base}.png` })
    const said = await this.page.evaluate(spoken)
    writeFileSync(`${base}.txt`, said.map((s) => `${Math.round(s.x)},${Math.round(s.y)} ${Math.round(s.width)}x${Math.round(s.height)} [${s.role}] ${s.text}`).join('\n'))
  }

  /** Waits until the page stops changing what it says, and then for the frame that draws it. */
  async settled(wait = 12000) {
    const until = Date.now() + wait
    let before = null
    for (let same = 0; same < 3 && Date.now() < until; ) {
      await this.page.waitForTimeout(350)
      const now = JSON.stringify(await this.page.evaluate(spoken))
      same = now === before ? same + 1 : 0
      before = now
    }
    await this.page.waitForTimeout(400)
  }

  async find(text, wait = 8000) {
    const until = Date.now() + wait
    for (;;) {
      const said = await this.page.evaluate(spoken)
      const same = (s) => (text instanceof RegExp ? text.test(s.text) : s.text === text)
      const hit = said.filter(same).filter((s) => s.width > 0 && s.height > 0).at(-1)
      if (hit) return hit
      if (Date.now() > until) return null
      await this.page.waitForTimeout(200)
    }
  }

  async press(text, wait) {
    const hit = await this.find(text, wait)
    if (!hit) throw new Error(`nothing here says ${text}`)
    await this.pressAt(hit.x + hit.width / 2, hit.y + hit.height / 2)
  }

  async pressAt(x, y) {
    if (this.touch) await this.page.touchscreen.tap(x, y)
    else await this.page.mouse.click(x, y)
    await this.page.waitForTimeout(400)
  }

  /** Pictures the page as long as it is, for the eyes only: the window is made taller for a moment. */
  async whole(label) {
    const size = this.page.viewportSize()
    await this.page.setViewportSize({ width: size.width, height: Math.max(size.height * 2.4, 1700) | 0 })
    await this.settled(5000)
    await this.page.screenshot({ path: join(out, `${this.name}-${String(this.count).padStart(2, '0')}-${label}-whole.png`) })
    await this.page.setViewportSize(size)
    await this.settled(5000)
  }

  /** Fails when the drawing page, which stays alive behind every other page, is still read out or can still be reached from here. */
  async withoutTheDrawing() {
    await this.settled()
    const behind = (await this.page.evaluate(spoken)).filter((s) => BEHIND.test(s.text))
    if (behind.length) throw new Error(`a screen reader still meets the drawing page: ${behind.map((s) => s.text).join(', ')}`)
  }

  /** Does [step], then pictures what came of it, whether it worked or not. */
  async step(label, step) {
    try {
      await step()
      await this.picture(label)
      return true
    } catch (error) {
      this.problems.push(`${label}: ${error.message}`)
      await this.picture(`${label}-FAILED`)
      return false
    }
  }
}

/** Every room, and what is pressed to get there from the one before it: a place, a view of it, or an entry of the menu. */
const SECTIONS = { Capture: ['Capture'], Trace: ['Trace'], Draw: ['Draw'], Space: ['Space'], Check: ['Finish'], Export: ['Export'], Learn: ['Menu', /^Learn /], Workbook: ['Menu', /^Workbook /] }

/** What only the drawing page says. */
const BEHIND = /^(Drawing\. .*|ADVANCE|HANDLES)$/

async function walkThrough(walk) {
  await walk.step('opened', async () => {
    if (!(await walk.find(/Projects|Try the sample|New project/, 90000))) throw new Error('the app did not open')
  })
  if (!(await walk.step('font-opened', () => openFont(walk)))) return
  // The licence check is up: the right-hand circle takes the font in.
  if (!(await walk.step('home', async () => {
    if (process.env.WALK_FONT) await walk.press('Import')
    if (!(await walk.find(/of \d+ characters/, 30000))) throw new Error('the font did not come up on Home')
  }))) return
  await walk.step('drawing-curves', () => walk.press(/^Turn its curves into/))
  await walk.step('character-set', async () => {
    await walk.press(/of \d+ characters/, 30000)
    if (!(await walk.find(/^Build (all|it)/, 30000))) throw new Error('the character set did not come up')
  })
  await walk.step('built', () => walk.press(/^Build (all|it)/, 30000))
  await walk.step('back-home', () => walk.press('Back'))
  await walk.step('weights', async () => {
    await walk.press('Weights')
    if (!(await walk.find(/Draw a second weight/, 30000))) throw new Error('the weights did not come up')
  })
  await walk.step('weight-menu', () => walk.press('Add a weight'))
  // The new weight is a copy to draw on, and opens: the header then has a switch on every page.
  await walk.step('second-weight', async () => {
    await walk.press(/^Bold/)
    if (!(await walk.find(/^Weight: Bold/, 60000))) throw new Error('the new weight did not open')
    if (!(await walk.find(/Not drawn yet/, 30000))) throw new Error("a copy does not say that it is one")
  })
  await walk.step('info', () => walk.press('Info'))
  await walk.step('overview', () => walk.press('Overview'))
  await walk.step('words', async () => {
    await walk.press('See it in words')
    if (!(await walk.find('Your words', 30000))) throw new Error('the words did not come up')
  })
  await walk.step('words-left', async () => {
    await walk.press('See it in words')
    if (!(await walk.find(/of \d+ characters/, 30000))) throw new Error('leaving the words did not go back to the overview')
  })
  await walk.step('glyphs', () => walk.press('Letters'))
  await walk.step('menu', () => walk.press('Menu'))
  // A tap beside the menu closes it.
  await walk.pressAt(24, 330)
  for (const [section, presses] of Object.entries(SECTIONS)) {
    await walk.step(section.toLowerCase(), async () => {
      for (const press of presses) await walk.press(press, 30000)
      if (!(await walk.find(SAYS[section], 30000))) throw new Error(`${section} did not come up`)
    })
    if (!['Draw', 'Space'].includes(section)) await walk.step(`${section.toLowerCase()}-alone`, () => walk.withoutTheDrawing())
    // The new weight's letters are nobody's yet, while the opened font's are approved: this is how Draw shows which of the two it is on.
    if (section === 'Draw') await walk.step('draws-the-open-weight', async () => {
      if (!(await walk.find(/not marked as done/, 15000))) throw new Error('Draw is not on the weight the header names')
    })
    if (section === 'Draw' && ['desktop', 'phone'].includes(walk.name)) {
      await walk.step('draw-menu', () => walk.press('Menu'))
      // The menu is longer than a phone and this does not scroll it.
      if (walk.name === 'desktop') await walk.step('rename-letter', async () => {
        await walk.press('Rename letter…')
        if (!(await walk.find(/^What should .* be called\?$/, 15000))) throw new Error('nothing asks for the new name')
        await walk.picture('rename-letter-asked')
        await walk.press('Not now')
      })
      else await walk.pressAt(24, 330)
    }
    if (section === 'Draw') await walk.step('words-from-draw', async () => {
      await walk.press('See it in words')
      if (!(await walk.find(/^With /, 30000))) throw new Error('the words did not start on the letter in hand')
      await walk.picture('words-with-the-letter')
      await walk.press('See it in words')
    })
    if (walk.short) continue
    if (section === 'Check') await walk.step('checked-by-google', () => runGooglesChecks(walk))
    if (section === 'Export') await walk.step('built-font', () => buildFont(walk))
  }
  // A point fewer in the bold's n, and the two no longer match: Draw shows the regular behind it, and Weights says which letter and why.
  // On a phone on its side the menu is longer than the page, and this does not scroll it.
  if (walk.name === 'sideways') return
  // The browser refuses every write from here, as it does when it has no room left.
  await walk.page.evaluate(() => {
    window.realPut = IDBObjectStore.prototype.put
    IDBObjectStore.prototype.put = () => { throw new DOMException('the browser has no room left', 'QuotaExceededError') }
  })
  await walk.step('one-weight-tidied', async () => {
    await walk.press('Draw')
    if (!(await walk.find(SAYS.Draw, 30000))) throw new Error('Draw did not come up')
    await walk.press('Menu')
    await walk.press(/^Tidy its points/)
    await walk.press('Apply', 30000)
  })
  await walk.step('save-failed', async () => {
    if (!(await walk.find(/^Not saved yet/, 15000))) throw new Error('nothing says that the save failed')
  })
  await walk.step('saved-after-all', async () => {
    await walk.page.evaluate(() => { IDBObjectStore.prototype.put = window.realPut })
    await walk.press('Try again')
    await walk.settled()
    if (await walk.find(/^Not saved yet/, 0)) throw new Error('saving again did not work')
  })
  await walk.step('weights-apart', async () => {
    await walk.press('Font')
    await walk.press('Weights')
    if (!(await walk.find(/^● 1 letter does not match Regular yet/, 30000))) throw new Error('the letter that no longer matches is not named')
    await walk.withoutTheDrawing()
  })
  // With a project in the list there is still a way to open the next one, and to keep a copy of this one.
  await walk.step('projects', async () => {
    await walk.press('Menu')
    await walk.press(/^Projects/)
    for (const words of [/^Make a new font/, /^Open a font/, /^Open a font from another editor/, /^Open a Candlepunch project/, /^Try the sample/, /^Save a copy of/]) {
      if (!(await walk.find(words, 15000))) throw new Error(`nothing here says ${words}`)
    }
  })
  await walk.step('project-kept', async () => {
    await walk.press(/^Delete /)
    if (!(await walk.find('Keep it', 15000))) throw new Error('the cross asked nothing')
    await walk.picture('project-asked')
    await walk.press('Keep it')
    await walk.press(/^Hyle Deco/)
    if (!(await walk.find(/^Weights$/, 30000))) throw new Error('the project did not open again')
  })
}

/**
 * Puts everything the browser keeps back as it stood when the app was called Typewright, from a page of the same site on which the
 * app does not run, and opens the app again: the project has to be there.
 */
async function openWhatTheFormerNameKept(walk, address) {
  await walk.page.goto(`${address}empty.html`)
  await walk.page.evaluate(async () => {
    const done = (request) => new Promise((resolve, reject) => {
      request.onsuccess = () => resolve(request.result)
      request.onerror = () => reject(request.error)
    })
    const now = await done(indexedDB.open('candlepunch-projects', 1))
    const files = now.transaction('files').objectStore('files')
    const [keys, values] = await Promise.all([done(files.getAllKeys()), done(files.getAll())])
    now.close()
    const request = indexedDB.open('typewright-projects', 1)
    request.onupgradeneeded = () => request.result.createObjectStore('files')
    const former = await done(request)
    const writing = former.transaction('files', 'readwrite')
    keys.forEach(([project, path], i) => {
      const record = path === 'candlepunch.json'
      const text = () => new TextDecoder().decode(values[i]).replace('candlepunch-project', 'typewright-project')
      writing.objectStore('files').put(record ? new TextEncoder().encode(text()) : values[i], [project, record ? 'typewright.json' : path])
    })
    await new Promise((resolve, reject) => { writing.oncomplete = resolve; writing.onerror = () => reject(writing.error) })
    former.close()
    await done(indexedDB.deleteDatabase('candlepunch-projects'))
    for (const key of Object.keys(localStorage).filter((name) => name.startsWith('candlepunch.'))) {
      localStorage.setItem(key.replace('candlepunch.', 'typewright.'), localStorage.getItem(key).replaceAll('"candlepunch-', '"typewright-'))
      localStorage.removeItem(key)
    }
  })
  await walk.page.goto(address)
  // The app opens where it was left, in the Workbook of the same project; Export says which one that is.
  // The page says its words a moment before it takes a press.
  if (!(await walk.find('Finish', 90000))) throw new Error('the app did not open again')
  await walk.settled()
  await walk.press('Finish')
  // The Workbook's list has a task called Ship too, so Check has to be up first.
  if (!(await walk.find(SAYS.Check, 30000))) throw new Error('Check did not come up')
  await walk.press('Export', 30000)
  if (!(await walk.find(/Hyle Deco/, 30000))) throw new Error('the project kept under the former name did not open')
}

/**
 * The way of somebody who has never seen the app and wants to make a font: from the empty list to a first letter, its words, its check and a
 * font file to try. Every page on it is pictured twice, as the screen shows it and as long as it is.
 */
async function newcomer(walk) {
  const look = async (label, step) => (await walk.step(label, step)) && walk.whole(label)
  await look('opened', async () => {
    if (!(await walk.find(/Projects|Try the sample|New project/, 90000))) throw new Error('the app did not open')
  })
  await look('new-font', async () => {
    await walk.press(/^Make a new font/)
    if (!(await walk.find(/^NAME$/, 30000))) throw new Error('nothing asks for a name')
  })
  await look('made', async () => {
    await walk.press('Create')
    if (!(await walk.find(/^Draw your first letter$/, 30000))) throw new Error('the new font does not say what comes first')
  })
  // Every page of a font with no letters says where to begin.
  for (const page of ['Letters', 'Weights', 'Info', 'Draw', 'Space', 'Finish', 'Export']) {
    await walk.step(`no-letters-${page.toLowerCase()}`, async () => {
      await walk.press(page)
      if (page !== 'Info' && !(await walk.find(/^Pick a letter and draw it here/, 30000))) throw new Error(`${page} leads nowhere`)
    })
  }
  await look('pick', () => walk.press(/^Pick a letter and draw it here/))
  await walk.step('picked', async () => {
    await walk.press(/^Draw n(,|$)/)
    if (!(await walk.find(/^Draw your n$/, 30000))) throw new Error('the letter did not open to be drawn')
  })
  const { width, height } = walk.page.viewportSize()
  const [x, y] = [width / 2, height * 0.42]
  const [w, h] = [Math.min(width, 400) * 0.16, Math.min(height, 700) * 0.14]
  const corners = [[x - w, y + h], [x - w, y - h], [x + w, y - h], [x + w, y + h]]
  await walk.step('pen-begun', async () => { for (const at of corners) await walk.pressAt(...at) })
  await walk.step('pen-closed', () => walk.pressAt(...corners[0]))
  await walk.step('undone', () => walk.press('Undo'))
  await walk.step('closed-again', () => walk.pressAt(...corners[0]))
  await walk.step('filled', () => walk.press('Filled'))
  // On the wider ones the tools are a column beside the letter.
  if (walk.name === 'phone') await walk.step('tools', async () => {
    await walk.press(/^Tool: /)
    await walk.picture('tools-open')
    await walk.press(/^SELECT/)
  })
  await walk.step('approved', async () => {
    await walk.press('Mark as done')
    if (!(await walk.find(/^Draw another/, 5000))) throw new Error('nothing offers the next letter')
  })
  await walk.step('draw-menu', () => walk.press('Menu'))
  await walk.pressAt(24, 330)
  await walk.step('words', () => walk.press('See it in words'))
  await walk.step('words-left', () => walk.press('See it in words'))
  await look('space', () => walk.press('Space'))
  await look('capture', () => walk.press('Capture'))
  await look('sheets', () => walk.press(/^Print the sheets/))
  await walk.step('sheets-left', () => walk.press('Back'))
  await look('trace', () => walk.press('Trace'))
  await look('check', async () => {
    await walk.press('Finish')
    await walk.press('Check')
  })
  await look('ship', () => walk.press('Export'))
  // A font still called Untitled is asked for its name before it leaves, and is then told where it went.
  await walk.step('name-asked', async () => {
    await walk.press(/^Save the font file/)
    if (!(await walk.find(/^What is your font called/, 30000))) throw new Error('nothing asks for the name')
  })
  await look('tried', async () => {
    await walk.press('Font name')
    // As slow as a quick typist, and a breath before the button: the field takes what is typed a picture later.
    await walk.page.keyboard.type('First Light', { delay: 60 })
    await walk.page.waitForTimeout(600)
    await walk.press('Save it under this name')
    if (!(await walk.find(/open the file to install it/, 60000))) throw new Error('nothing says that the font was saved')
    if (!(await walk.find(/^Export · First Light$/, 5000))) throw new Error('the page does not have the name that was typed')
    if (!(await walk.find(/FirstLight-Regular\.ttf/, 5000))) throw new Error('the file does not have the name of the font')
  })
  await look('font-after', () => walk.press('Font'))
  await look('overview-after', async () => {
    // Font opens where it was left, which is at the letters to pick from.
    if (await walk.find('Back', 1000)) await walk.press('Back')
    await walk.press('Overview')
  })
  await walk.step('menu', () => walk.press('Menu'))
  await look('brief', () => walk.press(/^Brief/))
  await walk.step('brief-left', () => walk.press('Back'))
  for (const [label, entry] of [['learn', /^Learn /], ['workbook', /^Workbook /], ['settings', /^Settings /], ['projects', /^Projects /]]) {
    await look(label, async () => {
      await walk.press('Menu')
      await walk.press(entry)
      if (label === 'projects' && (await walk.find(/^Untitled$/, 1000))) throw new Error('the list keeps the old name')
    })
    if (label === 'settings') await walk.step('settings-left', () => walk.press('Back'))
  }
}

/** What each section says once it is up, in words no other section has. */
const SAYS = {
  Capture: /^No sheets yet$/,
  Trace: /Trace/,
  Draw: /^Drawing\. /,
  Space: /^Test word /,
  Check: /^(Report|What these checks do not measure)$/,
  Export: /^Save the font file/,
  Learn: /Learn/,
  Workbook: /Workbook/,
}

/** Google's own checks, which the Check page starts by itself: their findings are in the report when it says which tool ran. */
async function runGooglesChecks(walk) {
  if (!(await walk.find(/Google Fonts' with Fontspector/, 180000))) throw new Error("Google's checks did not finish")
}

/** Export's "Save the font file": a real font file has to come down. */
async function buildFont(walk) {
  const coming = walk.page.waitForEvent('download', { timeout: 180000 }).catch((error) => error)
  await walk.press(/^Save the font file/)
  const download = await coming
  if (download instanceof Error) throw download
  const path = join(out, `${walk.name}-${download.suggestedFilename().replace(/[[\]]/g, '-')}`)
  await download.saveAs(path)
  const font = readFileSync(path)
  if (font.length < 10000 || font.readUInt32BE(0) !== 0x00010000) throw new Error(`${download.suggestedFilename()} is not a font`)
}

/** Opens the font given in WALK_FONT through the app's own file picker, or its sample where there is none. */
async function openFont(walk) {
  const font = process.env.WALK_FONT
  if (!font) return walk.press(/Try the sample/)
  const chosen = walk.page.waitForEvent('filechooser', { timeout: 15000 }).catch((error) => error)
  await walk.press(/^Open a font( ›|$)/)
  const chooser = await chosen
  if (chooser instanceof Error) throw chooser
  await chooser.setFiles(font)
  if (!(await walk.find('Import', 30000))) throw new Error('no licence check came up')
}

;(async () => {
  await new Promise((ready) => server.listen(0, '127.0.0.1', ready))
  const address = `http://127.0.0.1:${server.address().port}/`
  const chosen = Object.entries(DEVICES).filter(([name]) => !only.length || only.includes(name))
  const walked = (devices) => Promise.all(
    devices
      .map(async ([name, { browser, options, short }]) => {
        const running = await browser.launch()
        const page = await (await running.newContext(options)).newPage()
        const walk = new Walk(name, page, !!options.hasTouch, !!short)
        const log = []
        page.on('console', (message) => log.push(`${message.type()}: ${message.text()}`))
        page.on('pageerror', (error) => {
          log.push(`error: ${error.message} ${error.stack || ''}`)
          walk.problems.push(`page error: ${error.message}`)
        })
        try {
          const began = Date.now()
          await page.goto(address)
          if (process.env.WALK_AS === 'newcomer') await newcomer(walk)
          else await walkThrough(walk)
          if (process.env.WALK_AS !== 'newcomer' && ['desktop', 'phone'].includes(name)) await walk.step('kept-under-the-former-name', () => openWhatTheFormerNameKept(walk, address))
          log.push(`walked in ${Date.now() - began} ms`)
        } catch (error) {
          walk.problems.push(error.message)
        }
        writeFileSync(join(out, `${name}-log.txt`), log.join('\n'))
        await running.close()
        return { name, problems: walk.problems }
      }),
  )
  // The short ones wait for the long ones: a machine that draws nine apps at once is late with all of them.
  const verdicts = [...await walked(chosen.filter(([, device]) => !device.short)), ...await walked(chosen.filter(([, device]) => device.short))]
  server.close()
  for (const { name, problems } of verdicts) console.log(problems.length ? `${name}: ${problems.join('; ')}` : `${name}: every step done`)
  process.exit(verdicts.some((v) => v.problems.length) ? 1 : 0)
})()
