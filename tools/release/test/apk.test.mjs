import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { createHash } from 'node:crypto'
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { test } from 'node:test'
import { fileURLToPath } from 'node:url'
import { deflateRawSync } from 'node:zlib'
import { bundle, digestLine, layout, main, same, signatures, unsigned } from '../apk.mjs'

const TOOL = fileURLToPath(new URL('../apk.mjs', import.meta.url))

const V2 = 0x7109871a
const V3 = 0xf05368c0
const V31 = 0x1b93ad61
const PADDING = 0x42726577
/** What the Android build tools put beside the signatures unless told not to: the list of libraries, locked. */
const DEPENDENCIES = 0x504b4453

/**
 * A ZIP file as the build makes it: no signature, and every file kept as it is unless `how` says 8 (made smaller the
 * way ZIP files are) or names a way nobody reads. The check sums are left empty.
 */
function zip(files, { comment = '' } = {}) {
  const packed = []
  const listed = []
  let at = 0
  for (const { name, data = '', extra = 0, how = 0 } of files) {
    const nameBytes = Buffer.from(name, 'utf8')
    const whole = Buffer.from(data, 'utf8')
    const body = how === 8 ? deflateRawSync(whole) : whole
    const header = Buffer.alloc(30)
    header.writeUInt32LE(0x04034b50, 0)
    header.writeUInt16LE(20, 4)
    header.writeUInt16LE(how, 8)
    header.writeUInt32LE(body.length, 18)
    header.writeUInt32LE(whole.length, 22)
    header.writeUInt16LE(nameBytes.length, 26)
    header.writeUInt16LE(extra, 28)
    const entry = Buffer.alloc(46)
    entry.writeUInt32LE(0x02014b50, 0)
    entry.writeUInt16LE(20, 4)
    entry.writeUInt16LE(20, 6)
    entry.writeUInt16LE(how, 10)
    entry.writeUInt32LE(body.length, 20)
    entry.writeUInt32LE(whole.length, 24)
    entry.writeUInt16LE(nameBytes.length, 28)
    entry.writeUInt32LE(at, 42)
    packed.push(header, nameBytes, Buffer.alloc(extra), body)
    listed.push(entry, nameBytes)
    at += 30 + nameBytes.length + extra + body.length
  }
  const list = Buffer.concat(listed)
  const note = Buffer.from(comment, 'utf8')
  const end = Buffer.alloc(22)
  end.writeUInt32LE(0x06054b50, 0)
  end.writeUInt16LE(files.length, 8)
  end.writeUInt16LE(files.length, 10)
  end.writeUInt32LE(list.length, 12)
  end.writeUInt32LE(at, 16)
  end.writeUInt16LE(note.length, 20)
  return Buffer.concat([...packed, list, end, note])
}

/** The block a signing tool puts before the list of files: its size, the pairs, its size again, the magic. */
function block(ids, { filler = 0 } = {}) {
  const pairs = ids.map((id, n) => {
    const value = Buffer.alloc(40 + n, id === PADDING ? filler : 0xa0 + n)
    const pair = Buffer.alloc(12)
    pair.writeBigUInt64LE(BigInt(4 + value.length), 0)
    pair.writeUInt32LE(id, 8)
    return Buffer.concat([pair, value])
  })
  const size = Buffer.alloc(8)
  size.writeBigUInt64LE(BigInt(pairs.reduce((sum, pair) => sum + pair.length, 0) + 24))
  return Buffer.concat([size, ...pairs, size, Buffer.from('APK Sig Block 42', 'latin1')])
}

/**
 * The file as a signing tool that changes nothing else leaves it: zeros up to where the block starts (apksigner
 * starts it where a page of 4096 bytes starts), the block, and the place of the list moved.
 */
function sign(plain, ids = [V2, V3, PADDING], { zeros = 7, filler = 0 } = {}) {
  const { offset, end } = layout(plain)
  const put = Buffer.concat([Buffer.alloc(zeros), block(ids, { filler })])
  const signed = Buffer.concat([plain.subarray(0, offset), put, plain.subarray(offset)])
  signed.writeUInt32LE(offset + put.length, end + put.length + 16)
  return signed
}

const FILES = [
  { name: 'AndroidManifest.xml', data: '<manifest/>' },
  { name: 'classes.dex', data: 'dex\n035\0 the code of the app' },
  { name: 'lib/arm64-v8a/libpath.so', data: 'ELF', extra: 3 },
  { name: 'META-INF/androidx.core_core.version', data: '1.0.0' },
  { name: 'res/글.xml', data: '<a/>' },
]
const plain = zip(FILES)

test('a file the build made carries no signature, and a signed one says which kinds', () => {
  assert.equal(unsigned(plain), null)
  assert.deepEqual(signatures(plain), [])
  assert.deepEqual(layout(plain).names, FILES.map((file) => file.name))

  const signed = sign(plain)
  assert.equal(unsigned(signed), 'it holds a signature block (v2, v3, padding)')
  assert.deepEqual(signatures(signed), ['v2', 'v3'])
  assert.deepEqual(signatures(sign(plain, [V2, V3, V31])), ['v2', 'v3', 'v3.1'])

  // The oldest kind of signature is files among the packed ones. A file that only lies in META-INF is none.
  const old = zip([...FILES, { name: 'META-INF/CERT.SF', data: 's' }, { name: 'META-INF/CERT.RSA', data: 'r' }])
  assert.equal(unsigned(old), 'it holds signature files: META-INF/CERT.SF, META-INF/CERT.RSA')
  assert.deepEqual(signatures(old), ['v1'])
  assert.equal(unsigned(zip([{ name: 'META-INF/services/a.RSA', data: 'x' }, { name: 'assets/CERT.RSA', data: 'x' }])), null)
})

test('a signed file is the unsigned one when nothing but the signature was put in', () => {
  assert.equal(same(plain, sign(plain)), null)
  assert.equal(same(plain, sign(plain, [V2])), null)
  assert.equal(same(plain, sign(plain, [V3, V31, PADDING])), null)
  // However many zeros the tool needs to start the block where a page starts: none, or most of a page.
  assert.equal(same(plain, sign(plain, [V2, V3, PADDING], { zeros: 0 })), null)
  assert.equal(same(plain, sign(plain, [V2, V3, PADDING], { zeros: 4095 })), null)
  // With a note at its end too: the end record is found by where the file ends.
  const noted = zip(FILES, { comment: 'a note' })
  assert.equal(same(noted, sign(noted)), null)
  // And with nothing packed at all.
  assert.equal(same(zip([]), sign(zip([]))), null)
})

test('one changed byte anywhere is told, and where', () => {
  const signed = sign(plain)
  const before = 'the packed files differ: the bytes before the signature are not those of the unsigned file'

  // Inside a packed file.
  const code = Buffer.from(signed)
  code[code.indexOf('the code of the app')] ^= 1
  assert.equal(same(plain, code), before)

  // A signing tool that moves the packed files to other places (the filler after a name grows): what apksigner of
  // build-tools 35 does to the libraries unless it is told to keep them where they are.
  const moved = sign(zip(FILES.map((file) => (file.extra ? { ...file, extra: file.extra + 4 } : file))))
  assert.equal(same(plain, moved), before)

  // In the list of files: the same length, one letter of a name.
  const listed = Buffer.from(signed)
  listed[listed.lastIndexOf('classes.dex')] ^= 1
  assert.equal(same(plain, listed), 'the lists of files differ')

  // In the end record: the note.
  const noted = zip(FILES, { comment: 'one' })
  const other = sign(zip(FILES, { comment: 'two' }))
  assert.equal(same(noted, other), 'the end records differ in more than the place of the list of files')

  // A file more (it lies where only zeros may be), or one less.
  const between = 'there is more than zeros between the packed files and the signature'
  assert.equal(same(plain, sign(zip([...FILES, { name: 'assets/more', data: 'x' }]))), between)
  assert.equal(same(plain, sign(zip(FILES.slice(0, -1)))), before)

  // One byte among the zeros before the signature, and one in the filler inside it.
  const { offset } = layout(plain)
  const hidden = Buffer.from(signed)
  hidden[offset + 3] = 1
  assert.equal(same(plain, hidden), between)
  assert.equal(same(plain, sign(plain, [V2, V3, PADDING], { filler: 1 })), 'the filler in the signature block is not blank')
})

test('what is not a signature, or not signed the way that can be compared, is not taken', () => {
  assert.equal(same(plain, plain), 'the second file is not signed')
  assert.equal(same(sign(plain), sign(plain)), 'the first file is not unsigned: it holds a signature block (v2, v3, padding)')
  // The locked list of libraries the Android build tools add when they sign: nobody but Google reads it, and
  // nobody who builds the app again gets the same one.
  assert.equal(
    same(plain, sign(plain, [V2, V3, DEPENDENCIES])),
    'the signature block holds more than signatures: 0x504b4453',
  )
  assert.equal(same(plain, sign(plain, [PADDING])), 'the signature block holds no signature')
  // The oldest kind adds files: the list of files is another one then.
  const old = sign(zip([...FILES, { name: 'META-INF/CERT.SF', data: 's' }, { name: 'META-INF/CERT.EC', data: 'e' }]))
  assert.equal(
    same(plain, old),
    'the second file is signed the oldest way (v1), which adds files: META-INF/CERT.SF, META-INF/CERT.EC',
  )
})

test('bytes that are no APK are refused and never called the same', () => {
  assert.throws(() => layout(Buffer.from('not a zip file at all, only some text')), /no end record/)
  assert.throws(() => layout(Buffer.alloc(0)), /no end record/)

  const signed = sign(plain)
  const { offset, block: found } = layout(signed)
  // The two sizes of the block differ.
  const sizes = Buffer.from(signed)
  sizes.writeBigUInt64LE(sizes.readBigUInt64LE(found.start) + 1n, found.start)
  assert.throws(() => layout(sizes), /signature block is damaged/)
  // A size that reaches before the file.
  const far = Buffer.from(signed)
  far.writeBigUInt64LE(BigInt(far.length) * 2n, offset - 24)
  assert.throws(() => layout(far), /signature block is damaged/)
  // A pair that reaches past the block.
  const pair = Buffer.from(signed)
  pair.writeBigUInt64LE(100000n, found.start + 8)
  assert.throws(() => layout(pair), /signature block is damaged/)

  // The list of files counts one file more than it holds.
  const count = Buffer.from(plain)
  count.writeUInt16LE(FILES.length + 1, count.length - 22 + 8)
  count.writeUInt16LE(FILES.length + 1, count.length - 22 + 10)
  assert.throws(() => layout(count), /list of files is damaged/)
  // The list does not end where the end record begins.
  const gap = Buffer.from(plain)
  gap.writeUInt32LE(gap.readUInt32LE(gap.length - 22 + 16) - 1, gap.length - 22 + 16)
  assert.throws(() => layout(gap), /does not end where the end record begins/)
  // Bigger than an APK can be.
  const big = Buffer.from(plain)
  big.writeUInt32LE(0xffffffff, big.length - 22 + 16)
  assert.throws(() => layout(big), /ZIP64/)
})

/** What a bundle holds: its settings, and the app in parts. */
const PARTS = [
  { name: 'BundleConfig.pb', data: 'the settings of the bundle' },
  { name: 'base/manifest/AndroidManifest.xml', data: '<manifest/>' },
  { name: 'base/dex/classes.dex', data: 'dex\n035\0 the code of the app, the code of the app, the code of the app' },
  { name: 'base/lib/arm64-v8a/libpath.so', data: 'ELF' },
  { name: 'base/root/META-INF/androidx.core_core.version', data: '1.0.0' },
]
const parts = zip(PARTS)

/** The three files one signature of the JAR kind adds, under the name the key goes by. */
const proof = (as = 'APP', kind = 'RSA') => [
  { name: 'META-INF/MANIFEST.MF', data: 'Manifest-Version: 1.0\n' },
  { name: `META-INF/${as}.SF`, data: 'Signature-Version: 1.0\n' },
  { name: `META-INF/${as}.${kind}`, data: 'the signature' },
]

/** The bundle as jarsigner leaves it: written anew, the signature first and every file made smaller. */
const signedParts = (files = PARTS, added = proof()) => zip([...added, ...files.map((file) => ({ ...file, how: 8 }))])

test('a signed bundle is the unsigned one when it holds the same files and one signature beside them', () => {
  assert.equal(bundle(parts, signedParts()), null)
  // In whatever order, and however each file is packed on either side.
  assert.equal(bundle(parts, zip([...[...PARTS].reverse(), ...proof()])), null)
  assert.equal(bundle(zip(PARTS.map((file) => ({ ...file, how: 8 }))), zip([...proof('UPLOAD', 'EC'), ...PARTS])), null)
  // A bundle that came with a list of digests of its own: the signing tool writes into that list, so it is not compared.
  const listed = zip([{ name: 'META-INF/MANIFEST.MF', data: 'Manifest-Version: 1.0\nCreated-By: the build\n' }, ...PARTS])
  assert.equal(unsigned(listed), null)
  assert.equal(bundle(listed, signedParts()), null)
  // A file with nothing in it, and a bundle with no file at all.
  const hollow = [...PARTS, { name: 'base/assets/empty' }]
  assert.equal(bundle(zip(hollow), signedParts(hollow)), null)
  assert.equal(bundle(zip([]), signedParts([])), null)
})

test('a file gone, added or changed in a signed bundle is told, and which', () => {
  assert.equal(bundle(parts, signedParts(PARTS.slice(1))), 'a file is gone: BundleConfig.pb')
  assert.equal(bundle(parts, signedParts([...PARTS, { name: 'base/assets/more', data: 'x' }])), 'a file was added: base/assets/more')
  // One letter inside a file, packed or not.
  const changed = PARTS.map((file) => (file.name.endsWith('.dex') ? { ...file, data: file.data.replace('035', '036') } : file))
  assert.equal(bundle(parts, signedParts(changed)), 'a file differs: base/dex/classes.dex')
  assert.equal(bundle(parts, zip([...proof(), ...changed])), 'a file differs: base/dex/classes.dex')
  // The same bytes under another name are another file.
  const renamed = PARTS.map((file) => (file.name.endsWith('.so') ? { ...file, name: 'base/lib/x86_64/libpath.so' } : file))
  assert.equal(bundle(parts, signedParts(renamed)), 'a file is gone: base/lib/arm64-v8a/libpath.so')
  // What is named like a signature but lies elsewhere is a file like any other.
  const elsewhere = { name: 'base/root/META-INF/APP.RSA', data: 'x' }
  assert.equal(bundle(parts, signedParts([...PARTS, elsewhere])), 'a file was added: base/root/META-INF/APP.RSA')
})

test('a bundle that is not signed the one way bundles are is not taken', () => {
  assert.equal(bundle(parts, parts), 'the second file is not signed')
  assert.equal(
    bundle(signedParts(), signedParts()),
    'the first file is not unsigned: it holds signature files: META-INF/APP.SF, META-INF/APP.RSA',
  )
  // Two keys, or the two files of two different ones.
  assert.equal(
    bundle(parts, signedParts(PARTS, [...proof(), ...proof('OTHER').slice(1)])),
    'the second file is not signed with one key: META-INF/APP.SF, META-INF/APP.RSA, META-INF/OTHER.SF, META-INF/OTHER.RSA',
  )
  assert.equal(
    bundle(parts, signedParts(PARTS, [proof()[0], proof()[1], proof('OTHER')[2]])),
    'the second file is not signed with one key: META-INF/APP.SF, META-INF/OTHER.RSA',
  )
  assert.equal(
    bundle(parts, signedParts(PARTS, proof().slice(1))),
    'the second file has a signature but no list of digests (META-INF/MANIFEST.MF)',
  )
  // Signed the way an app is. Google Play takes no such bundle.
  assert.equal(
    bundle(parts, sign(parts)),
    'the second file holds a signature block: that is how an app (APK) is signed, not a bundle',
  )
})

test('a bundle this tool cannot unpack is never called the same', () => {
  // The same name twice: which of the two is meant is anybody's guess.
  assert.throws(() => bundle(parts, signedParts([...PARTS, PARTS[0]])), /holds a name twice: BundleConfig\.pb/)
  // Packed a way that is neither of the two.
  const odd = zip([...proof(), ...PARTS.map((file) => ({ ...file, how: 99 }))])
  assert.throws(() => bundle(parts, odd), /packed in a way this tool does not read: BundleConfig\.pb/)

  const signed = signedParts()
  const listed = layout(signed).listed.find((file) => file.name === 'BundleConfig.pb')
  // The list of files points to where no packed file begins.
  const lost = Buffer.from(signed)
  lost.writeUInt32LE(1, listed.at + 42)
  assert.throws(() => bundle(parts, lost), /is not where the list of files says: BundleConfig\.pb/)
  // Or past the end of the file.
  const far = Buffer.from(signed)
  far.writeUInt32LE(far.length, listed.at + 42)
  assert.throws(() => bundle(parts, far), /is not where the list of files says: BundleConfig\.pb/)
  // It says the file is longer than what is there.
  const long = Buffer.from(signed)
  long.writeUInt32LE(long.length, listed.at + 20)
  assert.throws(() => bundle(parts, long), /is cut short: BundleConfig\.pb/)
  // It says the file unpacks to another size than it does: bigger, and smaller.
  for (const by of [1, -1]) {
    const sized = Buffer.from(signed)
    sized.writeUInt32LE(sized.readUInt32LE(listed.at + 24) + by, listed.at + 24)
    assert.throws(() => bundle(parts, sized))
  }
  // Locked with a password.
  const locked = Buffer.from(signed)
  locked.writeUInt16LE(1, listed.at + 8)
  assert.throws(() => bundle(parts, locked), /locked with a password: BundleConfig\.pb/)
})

test('the commands answer with their exit code: yes, no, could not tell', () => {
  const folder = mkdtempSync(join(tmpdir(), 'pickyrelay-apk-'))
  try {
    const paths = {}
    const files = {
      plain,
      signed: sign(plain),
      moved: sign(zip(FILES.map((file) => ({ ...file, extra: 8 })))),
      text: Buffer.from('hello\n'),
      parts,
      signedParts: signedParts(),
      fewerParts: signedParts(PARTS.slice(1)),
    }
    for (const [name, bytes] of Object.entries(files)) {
      paths[name] = join(folder, name)
      writeFileSync(paths[name], bytes)
    }
    const run = (...args) => {
      const { status, stdout, stderr } = spawnSync(process.execPath, [TOOL, ...args], { encoding: 'utf8' })
      return { status, stdout, stderr }
    }

    assert.deepEqual(run('unsigned', paths.plain), { status: 0, stdout: '', stderr: '' })
    assert.deepEqual(run('unsigned', paths.signed), { status: 1, stdout: '', stderr: `${paths.signed}: it holds a signature block (v2, v3, padding)\n` })
    assert.deepEqual(run('same', paths.plain, paths.signed), { status: 0, stdout: 'same: v2, v3\n', stderr: '' })
    const no = run('same', paths.plain, paths.moved)
    assert.equal(no.status, 1)
    assert.equal(no.stdout, '')
    assert.match(no.stderr, /^not the same: the packed files differ: /)

    // A bundle: the same files, and the three of one signature.
    assert.deepEqual(run('bundle', paths.parts, paths.signedParts), {
      status: 0,
      stdout: 'same: 5 files, and META-INF/MANIFEST.MF, META-INF/APP.SF, META-INF/APP.RSA\n',
      stderr: '',
    })
    assert.deepEqual(run('bundle', paths.parts, paths.fewerParts), { status: 1, stdout: '', stderr: 'not the same: a file is gone: BundleConfig.pb\n' })
    assert.deepEqual(run('bundle', paths.parts, paths.text), { status: 2, stdout: '', stderr: 'not a ZIP file: it has no end record\n' })

    // What cannot be read is neither yes nor no.
    assert.deepEqual(run('same', paths.plain, paths.text), { status: 2, stdout: '', stderr: 'not a ZIP file: it has no end record\n' })
    assert.equal(run('unsigned', join(folder, 'missing')).status, 2)
    for (const args of [[], ['same', paths.plain], ['bundle', paths.parts], ['unsigned'], ['digest'], ['sign', paths.plain]]) {
      const wrong = run(...args)
      assert.equal(wrong.status, 2, args.join(' '))
      assert.match(wrong.stderr, /^usage: apk\.mjs unsigned <apk>\n/)
    }

    // The line of a file: its SHA-256, its size, the name as it was given.
    const hello = '5891b5b522d5df086d0ff0b110fbd9d21bb4fc7163af34d08286a2e846f6be03'
    assert.equal(createHash('sha256').update('hello\n').digest('hex'), hello)
    assert.equal(digestLine('a name', Buffer.from('hello\n')), `${hello}  6  a name`)
    const digest = run('digest', paths.text, paths.plain)
    assert.equal(digest.status, 0)
    assert.equal(digest.stdout, `${hello}  6  ${paths.text}\n${digestLine(paths.plain, plain)}\n`)
  } finally {
    rmSync(folder, { recursive: true, force: true })
  }
})

test('main writes where it is told to', () => {
  const lines = { out: '', err: '' }
  const out = { write: (text) => (lines.out += text) }
  const err = { write: (text) => (lines.err += text) }
  assert.equal(main(['nothing'], out, err), 2)
  assert.equal(lines.out, '')
  assert.match(lines.err, /^usage: /)
})
