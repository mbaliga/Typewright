// SPDX-License-Identifier: Apache-2.0

// The page's side of the compiler and the checker: globalThis.candlepunchEngine, which BrowserFontc.kt (:compile) and
// BrowserFontspector.kt (:qa) call. Files cross as text, "path NUL base64 NUL path NUL base64", the bridge the rest of
// the app uses for bytes. Everything runs in a worker of this page, from files this site serves.
;(function () {
  'use strict'
  const here = document.currentScript.src
  let worker = null
  let serial = 0
  const waiting = new Map()

  function start() {
    if (worker) return worker
    worker = new Worker(new URL('engine-worker.js', here), { type: 'module' })
    worker.onmessage = ({ data }) => {
      const job = waiting.get(data.id)
      if (!job) return
      if (data.kind === 'progress') return
      waiting.delete(data.id)
      if (data.kind === 'done') job.resolve(data)
      else job.reject(new Error(data.text))
    }
    worker.onerror = (event) => stop(event.message || 'the worker could not start')
    return worker
  }

  /** Ends the worker and everything it was doing; the next job starts a fresh one. */
  function stop(why) {
    if (worker) worker.terminate()
    worker = null
    for (const job of waiting.values()) job.reject(new Error(why || 'stopped'))
    waiting.clear()
  }

  const ask = (kind, files) =>
    new Promise((resolve, reject) => {
      const id = ++serial
      waiting.set(id, { resolve, reject })
      start().postMessage({ id, kind, files })
    })

  function unpack(packed) {
    const files = new Map()
    const parts = packed === '' ? [] : packed.split('\u0000')
    for (let i = 0; i < parts.length; i += 2) files.set(parts[i], bytesOf(parts[i + 1]))
    return files
  }

  function bytesOf(base64) {
    const binary = atob(base64)
    const bytes = new Uint8Array(binary.length)
    for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i)
    return bytes
  }

  function base64Of(bytes) {
    let binary = ''
    for (let i = 0; i < bytes.length; i += 0x8000) binary += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000))
    return btoa(binary)
  }

  const there = (name) =>
    fetch(new URL(`${name}.wasm`, here), { method: 'HEAD' })
      .then((response) => response.ok)
      .catch(() => false)

  globalThis.candlepunchEngine = {
    /** Whether this site has the module `name` ("compile" or "check"). Asked once, without downloading it. */
    has(name) {
      this.known = this.known || {}
      return (this.known[name] = this.known[name] || there(name))
    },
    /** fontc's report, NUL, and the font in base64 (nothing when it wrote none). */
    async compile(packed) {
      const { text, font } = await ask('compile', unpack(packed))
      return text + '\u0000' + (font ? base64Of(font) : '')
    },
    /** One line for each finding, NUL, and the ids of checks that broke down, one to a line. */
    async check(packed) {
      const { text, broken } = await ask('check', unpack(packed))
      return text + '\u0000' + broken
    },
    stop,
  }
})()
