// SPDX-License-Identifier: Apache-2.0

// fontc and Fontspector (native/web-engine) as two functions. engine-worker.js calls them off the page's own thread, and
// tools/web_engine_test.mjs calls them under Node.

import { MemoryFolder, wasi } from './wasi-memory.js'

async function start(module, files, more = {}) {
  const system = wasi(files)
  const instance = await WebAssembly.instantiate(module, { wasi_snapshot_preview1: system.imports, ...more })
  system.attach(instance)
  return instance
}

const textOf = (bytes) => (bytes ? new TextDecoder().decode(bytes) : null)

/** The compiler's own version, or null. */
export async function compilerVersion(module) {
  const files = new MemoryFolder()
  const instance = await start(module, files)
  instance.exports.candlepunch_compiler_version()
  return textOf(files.read('version.txt'))
}

/**
 * Builds what is in `source`, a map of path to bytes: the files of `source.ufo`, or `source.designspace` and the UFOs it names. Answers the report as
 * native/fontc-jni writes it, and the font when there is one. A panic in fontc traps, and is reported as its `panic` line.
 */
export async function compile(module, source) {
  const files = new MemoryFolder()
  for (const [path, bytes] of source) files.write(path, bytes)
  const instance = await start(module, files)
  try {
    instance.exports.candlepunch_compile()
  } catch (error) {
    return { report: `panic ${String(error.message || error).replace(/\\/g, '\\\\').replace(/\n/g, '\\n')}`, font: null }
  }
  return { report: textOf(files.read('report.txt')), font: files.read('font.ttf') }
}

/**
 * Runs Google Fonts' checks on `fonts`, a map of file name to bytes. `progress(done, total, id)` is called as they run.
 * Answers `{ lines, broken }`: one line for each finding (native/gf-check's `Line`), and the ids of checks that broke down.
 * A check that traps takes its copy of the program with it, so the rest run in a fresh one.
 */
export async function check(module, fonts, progress = () => {}) {
  const lines = []
  const broken = []
  let from = 0
  for (;;) {
    const files = new MemoryFolder()
    for (const [name, bytes] of fonts) files.write(`fonts/${name}`, bytes)
    let instance = null
    let running = null
    const told = (done, total, pointer, length) => {
      const text = new TextDecoder().decode(new Uint8Array(instance.exports.memory.buffer, pointer, length).slice())
      const [id, ...found] = text.split('\n')
      // Each check is told twice: once before it runs, then with what it found.
      if (running && done === running.index + 1) {
        lines.push(...found)
        running = null
        from = done
      } else {
        running = { id, index: done }
      }
      progress(done, total, id)
    }
    instance = await start(module, files, { candlepunch: { progress: told } })
    try {
      const answer = instance.exports.candlepunch_check(from)
      if (answer !== 0) throw new Error(textOf(files.read('error.txt')) || 'the font could not be read')
      return { lines, broken }
    } catch (error) {
      if (!running || !(error instanceof WebAssembly.RuntimeError)) throw error
      broken.push(running.id)
      from = running.index + 1
    }
  }
}
