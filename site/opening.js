// SPDX-License-Identifier: FSL-1.1-ALv2

// Opens the app: says so when this browser cannot run it, and otherwise shows how much of it has arrived.
;(function () {
  'use strict'
  const text = document.getElementById('opening-text')
  const bar = document.querySelector('#opening .bar')

  // The smallest module with a WebAssembly GC type in it: what Kotlin needs, and the newest thing the app asks of a browser.
  const gc = new Uint8Array([0, 97, 115, 109, 1, 0, 0, 0, 1, 5, 1, 95, 1, 120, 0])
  if (typeof WebAssembly !== 'object' || !WebAssembly.validate(gc)) {
    text.textContent =
      'This browser is too old for Candlepunch. It runs in Chrome, Edge and Firefox from 2024 on, and in Safari 18.2 or newer, ' +
      'which comes with iOS 18.2 and iPadOS 18.2.'
    return
  }

  // Counts the bytes of the two large files as they arrive. Their sizes come from the server; without them the bar stays empty.
  const plain = window.fetch
  const parts = new Map()
  const show = () => {
    let have = 0
    let all = 0
    for (const part of parts.values()) {
      have += part.have
      all += part.all
    }
    if (all) bar.style.transform = `scaleX(${Math.min(1, have / all)})`
  }
  window.fetch = async function (resource, options) {
    const response = await plain.call(this, resource, options)
    const url = String((resource && resource.url) || resource)
    if (!/\.wasm(\?|$)/.test(url) || (options && options.method === 'HEAD') || !response.ok || !response.body) return response
    const part = { have: 0, all: 0 }
    // A compressed answer says its compressed size, and what is counted below is what comes out of it.
    if (!response.headers.get('content-encoding')) part.all = Number(response.headers.get('content-length')) || 0
    parts.set(url, part)
    const counted = response.body.pipeThrough(
      new TransformStream({
        transform(chunk, out) {
          part.have += chunk.length
          show()
          out.enqueue(chunk)
        },
      }),
    )
    return new Response(counted, { status: response.status, headers: response.headers })
  }

  // A stop before the first page is drawn. Safari's engine has been seen to stop there now and then and to open on the next try, so the
  // page tries once more by itself. Nothing is open yet, so nothing can be lost. The app marks the page when its first page is up.
  const AGAIN = 'candlepunch.opening.again'
  const failed = () => {
    if (document.documentElement.dataset.candlepunch === 'open') return
    try {
      if (!sessionStorage.getItem(AGAIN)) {
        sessionStorage.setItem(AGAIN, '1')
        location.reload()
        return
      }
      sessionStorage.removeItem(AGAIN)
    } catch {
      // No storage here, so no telling a first try from a second: say it.
    }
    text.textContent = 'Candlepunch could not open. Reload the page to try again.'
    if (!document.contains(text)) document.getElementById('candlepunch').replaceChildren(text.parentElement)
  }
  // A stop later on: the engine under the app has given up, and nothing on the page answers any more. Projects are saved as they are
  // drawn, so what helps is to open the page again, and to say so.
  const stopped = (event) => {
    const cause = event.error || event.reason
    if (document.documentElement.dataset.candlepunch !== 'open' || !(cause instanceof WebAssembly.RuntimeError)) return
    if (document.getElementById('stopped')) return
    const strip = document.createElement('div')
    strip.id = 'stopped'
    strip.setAttribute('role', 'alert')
    const words = document.createElement('p')
    words.textContent = 'This browser stopped Candlepunch partway. Your project is saved here, as you last drew it.'
    const again = document.createElement('button')
    again.type = 'button'
    again.textContent = 'Open it again'
    again.onclick = () => location.reload()
    strip.append(words, again)
    document.body.appendChild(strip)
    again.focus()
  }
  for (const kind of ['error', 'unhandledrejection']) {
    window.addEventListener(kind, failed)
    window.addEventListener(kind, stopped)
  }
  window.candlepunchOpened = () => {
    document.documentElement.dataset.candlepunch = 'open'
    try {
      sessionStorage.removeItem(AGAIN)
    } catch {
      // As above.
    }
  }
  const app = document.createElement('script')
  app.src = 'candlepunch.js'
  app.onerror = failed
  document.body.appendChild(app)
})()
