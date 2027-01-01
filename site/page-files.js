// SPDX-License-Identifier: FSL-1.1-ALv2

// The app's own data beside the page (files/: measured faces, lessons and their fonts), read the moment it is asked for, as it is in
// the apps, where it lies in memory. `text` and `base64` answer at once: from what has arrived already, else by a request that waits.
// Once the app has drawn its first page the small files are fetched ahead, so that none of them is waited for.
;(function () {
  'use strict'
  const here = document.currentScript.src
  const kept = new Map()
  // A variable font's name has brackets in it, which not every host serves: app-web/build.gradle.kts writes them as underscores.
  const address = (path) => new URL('files/' + path.replace(/[[\],]/g, '_'), here).href

  /** The file's bytes as text with one character for each byte. */
  function wait(path) {
    const request = new XMLHttpRequest()
    request.open('GET', address(path), false)
    request.overrideMimeType('text/plain; charset=x-user-defined')
    request.send()
    if (request.status !== 200) throw new Error(path + ' answered ' + request.status)
    let bytes = ''
    const text = request.responseText
    for (let i = 0; i < text.length; i += 32768) {
      const part = []
      for (let j = i; j < Math.min(text.length, i + 32768); j++) part.push(text.charCodeAt(j) & 255)
      bytes += String.fromCharCode.apply(null, part)
    }
    return bytes
  }

  function bytesOf(path) {
    if (!kept.has(path)) kept.set(path, wait(path))
    return kept.get(path)
  }

  async function ahead(path) {
    if (kept.has(path)) return
    const response = await fetch(address(path))
    if (!response.ok) return
    const bytes = new Uint8Array(await response.arrayBuffer())
    let text = ''
    for (let i = 0; i < bytes.length; i += 32768) text += String.fromCharCode.apply(null, bytes.subarray(i, i + 32768))
    if (!kept.has(path)) kept.set(path, text)
  }

  const utf8 = (bytes) => new TextDecoder().decode(Uint8Array.from(bytes, (c) => c.charCodeAt(0)))
  const FACES = 'candlepunch/learn-faces/'

  globalThis.candlepunchFiles = {
    text(path) {
      const text = utf8(bytesOf(path))
      // Whoever reads the list of Learn's fonts asks for the fonts next.
      if (path === FACES + 'manifest.json') {
        for (const file of text.matchAll(/"slug"\s*:\s*"([^"]+)"[^}]*?"file"\s*:\s*"([^"]+)"/g)) ahead(FACES + file[1] + '/' + file[2]).catch(() => {})
      }
      return text
    },
    base64: (path) => btoa(bytesOf(path)),
    ahead: (paths) => paths.forEach((path) => ahead(path).catch(() => {})),
  }
})()
