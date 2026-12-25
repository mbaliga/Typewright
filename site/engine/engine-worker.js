// SPDX-License-Identifier: Apache-2.0

// Runs the compiler and the checker off the page's own thread, so drawing never waits for them. The page
// (EngineWorker.kt) sends { id, kind, files } and gets { id, kind: 'done' | 'progress' | 'failed', … } back. Each module
// is fetched the first time it is needed, from this site, and nothing is ever sent.

import { check, compile, compilerVersion } from './engine.js'

const modules = new Map()

function moduleOf(name) {
  if (!modules.has(name)) {
    const url = new URL(`./${name}.wasm`, import.meta.url)
    const loaded = fetch(url)
      .then((response) => {
        if (!response.ok) throw new Error(`${name}.wasm answered ${response.status}`)
        return response.arrayBuffer()
      })
      .then((bytes) => WebAssembly.compile(bytes))
    // A failed download is tried again next time.
    loaded.catch(() => modules.delete(name))
    modules.set(name, loaded)
  }
  return modules.get(name)
}

const jobs = {
  async version() {
    return { text: await compilerVersion(await moduleOf('compile')) }
  },
  async compile({ files }) {
    const { report, font } = await compile(await moduleOf('compile'), files)
    return { text: report, font }
  },
  async check({ files }, tell) {
    const { lines, broken } = await check(await moduleOf('check'), files, tell)
    return { text: lines.join('\n'), broken: broken.join('\n') }
  },
}

self.onmessage = async ({ data }) => {
  const { id, kind } = data
  try {
    const answer = await jobs[kind](data, (done, total, name) => self.postMessage({ id, kind: 'progress', done, total, name }))
    self.postMessage({ id, kind: 'done', ...answer }, answer.font ? [answer.font.buffer] : [])
  } catch (error) {
    self.postMessage({ id, kind: 'failed', text: String((error && error.message) || error) })
  }
}
