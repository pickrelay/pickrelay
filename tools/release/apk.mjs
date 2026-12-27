#!/usr/bin/env node
// What ties a published app to the published code (docs/구상.md §8): the direct edition is built without a signature
// and signed apart from the build, with a key the build never sees. This tool reads such files as bytes. It needs
// neither the Android tools nor a key, and connects nowhere.
//
//   node tools/release/apk.mjs unsigned <apk>             fails when the file carries a signature of any kind
//   node tools/release/apk.mjs same <unsigned> <signed>   fails unless the signed file is the unsigned one with a
//                                                         signature put in, and not a byte else changed
//   node tools/release/apk.mjs bundle <unsigned> <signed>  fails unless the signed bundle holds the files of the
//                                                         unsigned one, each as it was, and one signature
//   node tools/release/apk.mjs digest <file> …            prints SHA-256, size and name of each file
//
// `same` is how anybody checks a published app against the code: build the unsigned file from the same commit
// (tools/build-release.sh) and compare the two. It is also what tools/sign-release.sh asks before it hands out a
// signed file: a signing tool that moves the packed files (apksigner of build-tools 35 and later does, unless told
// to keep their places) would make an app nobody can build again, and F-Droid would not publish it.
//
// An APK is a ZIP file. A signature of the newer kinds (v2, read from Android 7 on; v3, from 9) is one block of bytes put between
// the packed files and the list of files at the end; the end record then says where the list has moved to. The
// signing tool starts the block where a page of 4096 bytes starts and fills the way there with zeros. So a signed
// file is the unsigned one when cutting the zeros and the block out and setting that one number back gives the
// same bytes. (It is what F-Droid's apksigcopier does the other way round: it puts the zeros and the block of the
// published app into the file F-Droid built, and the signature holds only when every other byte is the same.)
//
// The Play edition goes to Google Play as a bundle (AAB), and a bundle is signed the oldest way, the JAR way: the
// signing tool (jarsigner) writes the ZIP file anew and adds three files to it. The bytes of a signed bundle are
// therefore never those of the unsigned one, and `bundle` compares what the two hold instead: the same names, and
// under each name the same bytes once unpacked. (Nobody compares a published Play app this way. Google makes the
// APKs out of the bundle and signs them again. It is what tools/sign-play-bundle.sh asks before it hands a bundle
// out: that what goes to Google is what the build made.)

import { createHash } from 'node:crypto'
import { readFileSync } from 'node:fs'
import { pathToFileURL } from 'node:url'
import { inflateRawSync } from 'node:zlib'

const END_RECORD = 0x06054b50
const LISTED_FILE = 0x02014b50
const PACKED_FILE = 0x04034b50
const MAGIC = Buffer.from('APK Sig Block 42', 'latin1')

const V2 = 0x7109871a
const V3 = 0xf05368c0
const PADDING = 0x42726577

/** What the block of an app signed for people to install may hold: its signatures and the filler beside them. */
const KNOWN = new Map([
  [V2, 'v2'],
  [V3, 'v3'],
  [0x1b93ad61, 'v3.1'],
  [PADDING, 'padding'],
])

/** The files a signature of the oldest kind (v1, the JAR way) adds to the packed ones. */
const V1_FILE = /^META-INF\/[^/]+\.(?:SF|RSA|DSA|EC)$/i
/** The list of every file's digest that such a signature signs. A file may have one without being signed. */
const V1_LIST = 'META-INF/MANIFEST.MF'

const nameOf = (id) => KNOWN.get(id) ?? `0x${id.toString(16).padStart(8, '0')}`

/**
 * Where the parts of a ZIP file are: the list of files (offset, up to end), the end record (from end), the names in
 * the list (and, as listed, where in the list each name stands), and the signature block before the list when there
 * is one (start, the ids of what it holds, and whether its filler is blank). Throws when the bytes are not a ZIP
 * file this tool can read.
 */
export function layout(bytes) {
  let end = -1
  for (let at = bytes.length - 22; at >= 0 && at >= bytes.length - 22 - 0xffff; at--) {
    if (bytes.readUInt32LE(at) === END_RECORD && at + 22 + bytes.readUInt16LE(at + 20) === bytes.length) {
      end = at
      break
    }
  }
  if (end < 0) throw new Error('not a ZIP file: it has no end record')
  const count = bytes.readUInt16LE(end + 10)
  const size = bytes.readUInt32LE(end + 12)
  const offset = bytes.readUInt32LE(end + 16)
  if (count === 0xffff || size === 0xffffffff || offset === 0xffffffff) {
    throw new Error('a ZIP64 file: bigger than an APK this tool reads')
  }
  if (bytes.readUInt16LE(end + 4) !== 0 || bytes.readUInt16LE(end + 6) !== 0 || bytes.readUInt16LE(end + 8) !== count) {
    throw new Error('a ZIP file in several parts')
  }
  if (offset + size !== end) throw new Error('the list of files does not end where the end record begins')

  const listed = []
  let at = offset
  for (let n = 0; n < count; n++) {
    if (at + 46 > end || bytes.readUInt32LE(at) !== LISTED_FILE) throw new Error('the list of files is damaged')
    const length = 46 + bytes.readUInt16LE(at + 28) + bytes.readUInt16LE(at + 30) + bytes.readUInt16LE(at + 32)
    if (at + length > end) throw new Error('the list of files is damaged')
    listed.push({ name: bytes.toString('utf8', at + 46, at + 46 + bytes.readUInt16LE(at + 28)), at })
    at += length
  }
  if (at !== end) throw new Error('the list of files holds more than the files it counts')
  return { offset, end, names: listed.map((file) => file.name), listed, block: blockBefore(bytes, offset) }
}

/** The bytes of one listed file as they were before it was packed. Throws when this tool cannot get at them. */
function unpacked(bytes, { name, at }) {
  const how = bytes.readUInt16LE(at + 10)
  const packed = bytes.readUInt32LE(at + 20)
  const size = bytes.readUInt32LE(at + 24)
  const place = bytes.readUInt32LE(at + 42)
  if (bytes.readUInt16LE(at + 8) & 1) throw new Error(`a file locked with a password: ${name}`)
  if (packed === 0xffffffff || size === 0xffffffff || place === 0xffffffff) {
    throw new Error(`a ZIP64 file: bigger than a bundle this tool reads (${name})`)
  }
  if (place + 30 > bytes.length || bytes.readUInt32LE(place) !== PACKED_FILE) {
    throw new Error(`a packed file is not where the list of files says: ${name}`)
  }
  const start = place + 30 + bytes.readUInt16LE(place + 26) + bytes.readUInt16LE(place + 28)
  if (start + packed > bytes.length) throw new Error(`a packed file is cut short: ${name}`)
  const data = bytes.subarray(start, start + packed)
  // Kept as it is, or made smaller the one way ZIP files are (deflate).
  if (how === 0 && packed === size) return data
  if (how === 8) {
    const whole = inflateRawSync(data, { maxOutputLength: Math.max(size, 1) })
    if (whole.length === size) return whole
  }
  throw new Error(`a file packed in a way this tool does not read: ${name}`)
}

/** What a ZIP file holds, by name: the SHA-256 of each file's bytes once unpacked. Throws when a name comes twice. */
function held(bytes, zip, skip) {
  const digests = new Map()
  for (const file of zip.listed) {
    if (digests.has(file.name)) throw new Error(`the list of files holds a name twice: ${file.name}`)
    digests.set(file.name, skip(file.name) ? null : createHash('sha256').update(unpacked(bytes, file)).digest('hex'))
  }
  return digests
}

/** The signature block that ends where the list of files begins, or null. */
function blockBefore(bytes, list) {
  if (list < 32 || !bytes.subarray(list - 16, list).equals(MAGIC)) return null
  const damaged = new Error('the signature block is damaged')
  // The block is: its size, pairs of (length, id, value), its size again, the magic. The size leaves its first copy out.
  const size = bytes.readBigUInt64LE(list - 24)
  if (size < 24n || size > BigInt(list - 8)) throw damaged
  const start = list - Number(size) - 8
  if (bytes.readBigUInt64LE(start) !== size) throw damaged
  const ids = []
  let blank = true
  const stop = list - 24
  let at = start + 8
  while (at < stop) {
    if (at + 12 > stop) throw damaged
    const length = bytes.readBigUInt64LE(at)
    if (length < 4n || length > BigInt(stop - at - 8)) throw damaged
    const id = bytes.readUInt32LE(at + 8)
    const next = at + 8 + Number(length)
    // The filler that makes the block as long as whole pages: zeros, and nothing to read.
    if (id === PADDING && bytes.subarray(at + 12, next).some((byte) => byte !== 0)) blank = false
    ids.push(id)
    at = next
  }
  return { start, ids, blank }
}

/** The kinds of signature a file carries, as people name them: 'v1', 'v2', 'v3', 'v3.1'. Empty when unsigned. */
export function signatures(bytes) {
  const zip = layout(bytes)
  const inBlock = (zip.block?.ids ?? []).map(nameOf).filter((name) => name !== 'padding')
  return [...(zip.names.some((name) => V1_FILE.test(name)) ? ['v1'] : []), ...inBlock]
}

/** Why a file is not unsigned, or null when it carries no signature of any kind. */
export function unsigned(bytes) {
  return whySigned(layout(bytes))
}

function whySigned(zip) {
  const files = zip.names.filter((name) => V1_FILE.test(name))
  if (files.length > 0) return `it holds signature files: ${files.join(', ')}`
  if (zip.block) return `it holds a signature block (${zip.block.ids.map(nameOf).join(', ')})`
  return null
}

/**
 * Why `signed` is not `plain` with a signature put in, or null when it is exactly that: the same packed files, then
 * nothing but zeros up to the signature block, the same list of files after it, and an end record that differs in
 * nothing but the place of that list.
 */
export function same(plain, signed) {
  const from = layout(plain)
  const already = whySigned(from)
  if (already) return `the first file is not unsigned: ${already}`
  const to = layout(signed)
  const files = to.names.filter((name) => V1_FILE.test(name))
  // A signature of the oldest kind adds files, so the two could not be compared this way. Android 7 and later do
  // not need it, and the app runs on Android 8 and later.
  if (files.length > 0) return `the second file is signed the oldest way (v1), which adds files: ${files.join(', ')}`
  if (!to.block) return 'the second file is not signed'
  const more = to.block.ids.filter((id) => !KNOWN.has(id))
  if (more.length > 0) return `the signature block holds more than signatures: ${more.map(nameOf).join(', ')}`
  if (!to.block.ids.some((id) => id === V2 || id === V3)) return 'the signature block holds no signature'
  if (!to.block.blank) return 'the filler in the signature block is not blank'
  if (to.block.start < from.offset || !signed.subarray(0, from.offset).equals(plain.subarray(0, from.offset))) {
    return 'the packed files differ: the bytes before the signature are not those of the unsigned file'
  }
  if (signed.subarray(from.offset, to.block.start).some((byte) => byte !== 0)) {
    return 'there is more than zeros between the packed files and the signature'
  }
  if (!signed.subarray(to.offset, to.end).equals(plain.subarray(from.offset, from.end))) return 'the lists of files differ'
  const end = Buffer.from(signed.subarray(to.end))
  end.writeUInt32LE(from.offset, 16)
  if (!end.equals(plain.subarray(from.end))) return 'the end records differ in more than the place of the list of files'
  return null
}

/**
 * Why the bundle `signed` is not the bundle `plain` with one signature of the JAR kind put in, or null when it is
 * exactly that: every file of the unsigned bundle under the same name with the same bytes once unpacked, and beside
 * them nothing but the three files of one signature (the list of digests, its signed copy, and the signature).
 *
 * The list of digests (META-INF/MANIFEST.MF) is not compared: the signing tool writes it, or writes more into the
 * one that was there. That it and the signature are right is for the signing tool to tell (jarsigner -verify).
 */
export function bundle(plain, signed) {
  const from = layout(plain)
  const already = whySigned(from)
  if (already) return `the first file is not unsigned: ${already}`
  const to = layout(signed)
  if (to.block) return 'the second file holds a signature block: that is how an app (APK) is signed, not a bundle'
  const added = to.names.filter((name) => V1_FILE.test(name))
  if (added.length === 0) return 'the second file is not signed'
  // One key leaves two files that differ in their ending only: what it signed (.SF) and the signature itself.
  const stems = new Set(added.map((name) => name.slice(0, name.lastIndexOf('.'))))
  if (added.length !== 2 || stems.size !== 1 || added.filter((name) => /\.SF$/i.test(name)).length !== 1) {
    return `the second file is not signed with one key: ${added.join(', ')}`
  }
  if (!to.names.includes(V1_LIST)) return `the second file has a signature but no list of digests (${V1_LIST})`

  const before = held(plain, from, (name) => name === V1_LIST)
  const after = held(signed, to, (name) => name === V1_LIST || V1_FILE.test(name))
  before.delete(V1_LIST)
  for (const name of [V1_LIST, ...added]) after.delete(name)
  for (const [name, digest] of before) {
    if (!after.has(name)) return `a file is gone: ${name}`
    if (after.get(name) !== digest) return `a file differs: ${name}`
  }
  for (const name of after.keys()) {
    if (!before.has(name)) return `a file was added: ${name}`
  }
  return null
}

/** The line `digest` prints for a file: SHA-256, size in bytes, the name as it was given. */
export function digestLine(name, bytes) {
  return `${createHash('sha256').update(bytes).digest('hex')}  ${bytes.length}  ${name}`
}

const USAGE = `usage: apk.mjs unsigned <apk>
       apk.mjs same <unsigned apk> <signed apk>
       apk.mjs bundle <unsigned bundle> <signed bundle>
       apk.mjs digest <file> …
`

/** Runs a command. Returns 0 for yes, 1 for no (the reason is written), 2 when it could not tell. */
export function main(args, out = process.stdout, err = process.stderr) {
  const [command, ...files] = args
  try {
    if (command === 'unsigned' && files.length === 1) {
      const why = unsigned(readFileSync(files[0]))
      if (why === null) return 0
      err.write(`${files[0]}: ${why}\n`)
      return 1
    }
    if (command === 'same' && files.length === 2) {
      const signed = readFileSync(files[1])
      const why = same(readFileSync(files[0]), signed)
      if (why === null) {
        out.write(`same: ${signatures(signed).join(', ')}\n`)
        return 0
      }
      err.write(`not the same: ${why}\n`)
      return 1
    }
    if (command === 'bundle' && files.length === 2) {
      const signed = readFileSync(files[1])
      const why = bundle(readFileSync(files[0]), signed)
      if (why === null) {
        const names = layout(signed).names
        const put = names.filter((name) => name === V1_LIST || V1_FILE.test(name))
        out.write(`same: ${names.length - put.length} files, and ${put.join(', ')}\n`)
        return 0
      }
      err.write(`not the same: ${why}\n`)
      return 1
    }
    if (command === 'digest' && files.length > 0) {
      const lines = files.map((file) => digestLine(file, readFileSync(file)))
      out.write(lines.join('\n') + '\n')
      return 0
    }
  } catch (problem) {
    err.write(`${problem.message}\n`)
    return 2
  }
  err.write(USAGE)
  return 2
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) process.exitCode = main(process.argv.slice(2))
