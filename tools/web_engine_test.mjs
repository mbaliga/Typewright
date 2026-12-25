// SPDX-License-Identifier: Apache-2.0

// The browser's compiler and checker (app-web/src/wasmJsMain/resources/engine, native/web-engine) under Node:
//   node tools/web_engine_test.mjs <folder with compile.wasm and check.wasm> <a .ufo> [<where to write the font>]
import assert from 'node:assert/strict'
import { readFileSync, readdirSync, statSync, writeFileSync } from 'node:fs'
import { join, relative } from 'node:path'
import { check, compile, compilerVersion } from '../app-web/src/wasmJsMain/resources/engine/engine.js'

const [engines, ufo, out] = process.argv.slice(2)
const load = (name) => WebAssembly.compile(readFileSync(join(engines, `${name}.wasm`)))

const source = new Map()
const walk = (folder) => {
  for (const name of readdirSync(folder)) {
    const path = join(folder, name)
    if (statSync(path).isDirectory()) walk(path)
    else source.set('source.ufo/' + relative(ufo, path).replaceAll('\\', '/'), new Uint8Array(readFileSync(path)))
  }
}
walk(ufo)

const compiler = await load('compile')
const kotlin = readFileSync(new URL('../compile/src/wasmJsMain/kotlin/com/asoc/candlepunch/compile/BrowserFontc.kt', import.meta.url), 'utf8')
assert.equal(await compilerVersion(compiler), /BROWSER_FONTC_VERSION = "([^"]+)"/.exec(kotlin)[1], 'the version the app prints')

let began = performance.now()
const built = await compile(compiler, source)
assert.match(built.report.split('\n').at(-1), /^ok \d+$/, built.report)
assert.ok(built.font.length > 1000)
console.log(`compiled ${source.size} files to ${built.font.length} bytes in ${Math.round(performance.now() - began)} ms`)
if (out) writeFileSync(out, built.font)

// The same drawing twice makes a font with a weight axis: the designspace is found and read, and the axis is in the font.
const family = new Map()
for (const [path, bytes] of source) for (const n of [1, 2]) family.set(path.replace('source.ufo', `weight-${n}.ufo`), bytes)
const place = (weight) => `<location><dimension name="Weight" xvalue="${weight}"/></location>`
family.set(
  'source.designspace',
  new TextEncoder().encode(`<?xml version="1.0"?><designspace format="4.1"><axes>
<axis tag="wght" name="Weight" minimum="400" maximum="700" default="400"/></axes><sources>
<source filename="weight-1.ufo" name="a">${place(400)}</source><source filename="weight-2.ufo" name="b">${place(700)}</source>
</sources></designspace>`),
)
const variable = await compile(compiler, family)
assert.match(variable.report.split('\n').at(-1), /^ok \d+$/, variable.report)
assert.ok(new TextDecoder('latin1').decode(variable.font.slice(0, 400)).includes('fvar'), 'the font has an axis')

const broken = new Map(source)
const [first] = [...source.keys()].filter((path) => path.endsWith('.glif'))
broken.set(first, new TextEncoder().encode('<glyph name="oops"'))
const refused = await compile(compiler, broken)
assert.match(refused.report, /^(warn .*\n)*(error|panic) /)
assert.equal(refused.font, null)

const checker = await load('check')
began = performance.now()
let seen = 0
const answer = await check(checker, new Map([['HyleDeco-Regular.ttf', built.font]]), (done, total) => (seen = Math.max(seen, done / total)))
assert.equal(seen, 1, 'every check was reached')
const lines = answer.lines.map((line) => line.split('\t'))
assert.ok(lines.length > 100)
assert.ok(lines.every((fields) => fields.length === 5))
const counts = {}
for (const [status] of lines) counts[status] = (counts[status] || 0) + 1
console.log(`checked in ${Math.round(performance.now() - began)} ms:`, counts, answer.broken.length ? `broke down: ${answer.broken}` : 'none broke down')
if (process.env.SHOW) for (const l of lines) if (['FAIL', 'WARN', 'FATAL', 'ERROR'].includes(l[0])) console.log(l[0], l[1], l[2], l[4].slice(0, 160).replace(/\\n/g, ' '))
