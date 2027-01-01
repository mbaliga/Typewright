// SPDX-License-Identifier: Apache-2.0

// The part of WASI (preview 1) that fontc and Fontspector use, over files that live in memory. There is one folder,
// /work, and nothing outside it: no disk, no network, no environment. A call that has no meaning here answers "not
// supported" instead of pretending.

const OK = 0
const BADF = 8
const EXIST = 20
const INVAL = 28
const ISDIR = 31
const NOENT = 44
const NOTDIR = 54
const NOTSUP = 58
const DIRECTORY = 3
const REGULAR = 4
const ROOT_FD = 3

const O_CREAT = 1
const O_DIRECTORY = 2
const O_EXCL = 4
const O_TRUNC = 8

/** Thrown for proc_exit, so a program that ends itself ends only itself. */
export class Exit extends Error {
  constructor(code) {
    super(`the program ended with code ${code}`)
    this.code = code
  }
}

/** A folder of files in memory. Paths are relative, with "/" between their parts. */
export class MemoryFolder {
  constructor() {
    this.root = folder()
  }

  write(path, bytes) {
    const parts = split(path)
    const name = parts.pop()
    let at = this.root
    for (const part of parts) {
      let next = at.entries.get(part)
      if (!next) at.entries.set(part, (next = folder()))
      if (!next.entries) throw new Error(`"${part}" in ${path} is a file`)
      at = next
    }
    at.entries.set(name, file(bytes))
  }

  read(path) {
    const node = this.find(path)
    return node && !node.entries ? node.bytes.slice(0, node.size) : null
  }

  find(path) {
    let at = this.root
    for (const part of split(path)) {
      if (!at || !at.entries) return null
      at = at.entries.get(part)
    }
    return at || null
  }
}

let serial = 1
const folder = () => ({ id: serial++, entries: new Map() })
const file = (bytes) => ({ id: serial++, bytes, size: bytes.length })

function split(path) {
  const parts = []
  for (const part of path.split('/')) {
    if (part === '' || part === '.') continue
    if (part === '..') parts.pop()
    else parts.push(part)
  }
  return parts
}

/** The imports a module needs, over `files` as /work. `log` gets each line the program prints. */
export function wasi(files, log = () => {}) {
  let memory = null
  const encoder = new TextEncoder()
  const decoder = new TextDecoder()
  const open = new Map([[ROOT_FD, { node: files.root, position: 0 }]])
  let nextFd = ROOT_FD + 1
  let printed = ''

  const view = () => new DataView(memory.buffer)
  const bytesAt = (pointer, length) => new Uint8Array(memory.buffer, pointer, length)
  const text = (pointer, length) => decoder.decode(bytesAt(pointer, length).slice())

  function resolve(fd, pointer, length) {
    const start = open.get(fd)
    if (!start) return { error: BADF }
    if (!start.node.entries) return { error: NOTDIR }
    const parts = split(text(pointer, length))
    const name = parts.pop()
    let at = start.node
    for (const part of parts) {
      at = at.entries.get(part)
      if (!at) return { error: NOENT }
      if (!at.entries) return { error: NOTDIR }
    }
    return { parent: at, name, node: name === undefined ? at : at.entries.get(name) }
  }

  function stat(pointer, node) {
    const v = view()
    v.setBigUint64(pointer, 1n, true)
    v.setBigUint64(pointer + 8, BigInt(node.id), true)
    v.setUint8(pointer + 16, node.entries ? DIRECTORY : REGULAR)
    v.setBigUint64(pointer + 24, 1n, true)
    v.setBigUint64(pointer + 32, BigInt(node.entries ? 0 : node.size), true)
    for (const at of [40, 48, 56]) v.setBigUint64(pointer + at, 0n, true)
    return OK
  }

  function each(vectors, count, use) {
    let total = 0
    for (let i = 0; i < count; i++) {
      const v = view()
      const done = use(v.getUint32(vectors + i * 8, true), v.getUint32(vectors + i * 8 + 4, true))
      total += done
      if (done < v.getUint32(vectors + i * 8 + 4, true)) break
    }
    return total
  }

  function writeNode(node, position, bytes) {
    const end = position + bytes.length
    if (end > node.bytes.length) {
      const larger = new Uint8Array(Math.max(end, node.bytes.length * 2, 1024))
      larger.set(node.bytes.subarray(0, node.size))
      node.bytes = larger
    }
    node.bytes.set(bytes, position)
    node.size = Math.max(node.size, end)
  }

  const calls = {
    args_sizes_get: (count, size) => (view().setUint32(count, 0, true), view().setUint32(size, 0, true), OK),
    args_get: () => OK,
    environ_sizes_get: (count, size) => (view().setUint32(count, 0, true), view().setUint32(size, 0, true), OK),
    environ_get: () => OK,
    clock_time_get(id, precision, out) {
      const now = id === 0 ? Date.now() : performance.now()
      view().setBigUint64(out, BigInt(Math.round(now * 1e6)), true)
      return OK
    },
    clock_res_get: (id, out) => (view().setBigUint64(out, 1000000n, true), OK),
    random_get(pointer, length) {
      for (let at = 0; at < length; at += 65536) {
        crypto.getRandomValues(bytesAt(pointer + at, Math.min(65536, length - at)))
      }
      return OK
    },
    sched_yield: () => OK,
    proc_exit(code) {
      throw new Exit(code)
    },
    fd_prestat_get(fd, out) {
      if (fd !== ROOT_FD) return BADF
      view().setUint32(out, 0, true)
      view().setUint32(out + 4, '/work'.length, true)
      return OK
    },
    fd_prestat_dir_name(fd, pointer, length) {
      if (fd !== ROOT_FD) return BADF
      bytesAt(pointer, length).set(encoder.encode('/work').subarray(0, length))
      return OK
    },
    fd_fdstat_get(fd, out) {
      const entry = open.get(fd)
      if (!entry && fd > 2) return BADF
      const v = view()
      v.setUint8(out, entry ? (entry.node.entries ? DIRECTORY : REGULAR) : 2)
      v.setUint16(out + 2, 0, true)
      v.setBigUint64(out + 8, 0xffffffffffffffffn, true)
      v.setBigUint64(out + 16, 0xffffffffffffffffn, true)
      return OK
    },
    fd_fdstat_set_flags: () => OK,
    fd_filestat_get(fd, out) {
      const entry = open.get(fd)
      return entry ? stat(out, entry.node) : BADF
    },
    fd_filestat_set_size(fd, size) {
      const entry = open.get(fd)
      if (!entry || entry.node.entries) return BADF
      const bytes = new Uint8Array(Number(size))
      bytes.set(entry.node.bytes.subarray(0, Math.min(entry.node.size, bytes.length)))
      entry.node.bytes = bytes
      entry.node.size = bytes.length
      return OK
    },
    fd_close: (fd) => (open.delete(fd) ? OK : BADF),
    fd_sync: () => OK,
    fd_read(fd, vectors, count, out) {
      const entry = open.get(fd)
      if (!entry) return BADF
      if (entry.node.entries) return ISDIR
      const { node } = entry
      const total = each(vectors, count, (pointer, length) => {
        const part = node.bytes.subarray(entry.position, Math.min(entry.position + length, node.size))
        bytesAt(pointer, length).set(part)
        entry.position += part.length
        return part.length
      })
      view().setUint32(out, total, true)
      return OK
    },
    fd_pread(fd, vectors, count, offset, out) {
      const entry = open.get(fd)
      if (!entry) return BADF
      const kept = entry.position
      entry.position = Number(offset)
      const answer = calls.fd_read(fd, vectors, count, out)
      entry.position = kept
      return answer
    },
    fd_write(fd, vectors, count, out) {
      const entry = open.get(fd)
      if (!entry && fd !== 1 && fd !== 2) return BADF
      if (entry && entry.node.entries) return ISDIR
      const total = each(vectors, count, (pointer, length) => {
        const bytes = bytesAt(pointer, length).slice()
        if (entry) {
          writeNode(entry.node, entry.position, bytes)
          entry.position += length
        } else {
          printed += decoder.decode(bytes)
          const lines = printed.split('\n')
          printed = lines.pop()
          lines.forEach(log)
        }
        return length
      })
      view().setUint32(out, total, true)
      return OK
    },
    fd_seek(fd, offset, whence, out) {
      const entry = open.get(fd)
      if (!entry || entry.node.entries) return BADF
      const from = whence === 0 ? 0 : whence === 1 ? entry.position : entry.node.size
      const position = from + Number(offset)
      if (position < 0) return INVAL
      entry.position = position
      view().setBigUint64(out, BigInt(position), true)
      return OK
    },
    fd_tell(fd, out) {
      const entry = open.get(fd)
      if (!entry) return BADF
      view().setBigUint64(out, BigInt(entry.position), true)
      return OK
    },
    fd_readdir(fd, pointer, length, cookie, out) {
      const entry = open.get(fd)
      if (!entry) return BADF
      if (!entry.node.entries) return NOTDIR
      const names = [...entry.node.entries]
      let used = 0
      for (let i = Number(cookie); i < names.length && used < length; i++) {
        const [name, node] = names[i]
        const nameBytes = encoder.encode(name)
        const record = new Uint8Array(24 + nameBytes.length)
        const v = new DataView(record.buffer)
        v.setBigUint64(0, BigInt(i + 1), true)
        v.setBigUint64(8, BigInt(node.id), true)
        v.setUint32(16, nameBytes.length, true)
        v.setUint8(20, node.entries ? DIRECTORY : REGULAR)
        record.set(nameBytes, 24)
        // A record that does not fit is cut off where the buffer ends, which is how the program knows to ask again.
        const part = record.subarray(0, length - used)
        bytesAt(pointer + used, part.length).set(part)
        used += part.length
      }
      view().setUint32(out, used, true)
      return OK
    },
    path_open(fd, dirflags, pointer, length, oflags, rights, inheriting, fdflags, out) {
      const found = resolve(fd, pointer, length)
      if (found.error) return found.error
      let { node } = found
      if (node && oflags & O_CREAT && oflags & O_EXCL) return EXIST
      if (!node) {
        if (!(oflags & O_CREAT)) return NOENT
        found.parent.entries.set(found.name, (node = file(new Uint8Array(0))))
      }
      if (oflags & O_DIRECTORY && !node.entries) return NOTDIR
      if (oflags & O_TRUNC && !node.entries) {
        node.bytes = new Uint8Array(0)
        node.size = 0
      }
      open.set(nextFd, { node, position: 0 })
      view().setUint32(out, nextFd++, true)
      return OK
    },
    path_filestat_get(fd, flags, pointer, length, out) {
      const found = resolve(fd, pointer, length)
      if (found.error) return found.error
      return found.node ? stat(out, found.node) : NOENT
    },
    path_create_directory(fd, pointer, length) {
      const found = resolve(fd, pointer, length)
      if (found.error) return found.error
      if (found.node) return EXIST
      found.parent.entries.set(found.name, folder())
      return OK
    },
    path_unlink_file(fd, pointer, length) {
      const found = resolve(fd, pointer, length)
      if (found.error) return found.error
      if (!found.node) return NOENT
      if (found.node.entries) return ISDIR
      found.parent.entries.delete(found.name)
      return OK
    },
    path_readlink: () => INVAL,
  }

  return {
    // Anything the program asks for that is not above is refused with "not supported".
    imports: new Proxy(calls, { get: (target, name) => target[name] || (() => NOTSUP), has: () => true }),
    attach(instance) {
      memory = instance.exports.memory
      if (instance.exports._initialize) instance.exports._initialize()
    },
  }
}
