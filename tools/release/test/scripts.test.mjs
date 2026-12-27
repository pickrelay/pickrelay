// The four commands of a release (tools/build-release.sh, tools/new-app-key.sh, tools/sign-release.sh,
// tools/sign-play-bundle.sh), as far as they can be tried without an Android SDK, a key or a build: what they
// refuse, and what they never do.
import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { mkdtempSync, readFileSync, readdirSync, rmSync, symlinkSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { test } from 'node:test'
import { fileURLToPath } from 'node:url'

const ROOT = fileURLToPath(new URL('../../../', import.meta.url))
const TOOLS = join(ROOT, 'tools')

/** Runs a tool with nothing to read: one that went on to ask for a password would end at once. */
const run = (name, ...args) => {
  const { status, stdout, stderr } = spawnSync('sh', [join(TOOLS, name), ...args], { encoding: 'utf8', input: '', timeout: 60000 })
  return { status, stdout, stderr }
}

/** The lines of a script that are commands: no comments, no empty lines. */
const commands = (path) =>
  readFileSync(join(ROOT, path), 'utf8')
    .split('\n')
    .filter((line) => line.trim() !== '' && !/^\s*(#|\/\/)/.test(line))
    .join('\n')

/** The two that sign: the app people install themselves, and the bundle that goes to Google Play. */
const SIGNING = ['sign-release.sh', 'sign-play-bundle.sh']
const ALL = ['build-release.sh', 'new-app-key.sh', ...SIGNING]

function withFolder(body) {
  const folder = mkdtempSync(join(tmpdir(), 'pickyrelay-release-'))
  try {
    body(folder)
  } finally {
    rmSync(folder, { recursive: true, force: true })
  }
}

test('a key that lies inside the repository is refused, and a folder inside it gets no key', () => {
  withFolder((folder) => {
    symlinkSync(TOOLS, join(folder, 'usb'))

    // To sign with: any file of the repository, named as it is or through a folder that only points there.
    for (const tool of SIGNING) {
      for (const key of [join(TOOLS, 'sign-release.sh'), join(ROOT, '.gitignore'), join(folder, 'usb', 'sign-release.sh')]) {
        const { status, stdout, stderr } = run(tool, key)
        assert.equal(status, 2, `${tool} ${key}`)
        assert.equal(stdout, '', `${tool} ${key}`)
        assert.match(stderr, /^키 파일이 저장소 폴더 안에 있습니다: /, `${tool} ${key}`)
      }
    }
    // To make a key in.
    for (const place of [ROOT, TOOLS, join(ROOT, 'docs'), join(folder, 'usb')]) {
      const { status, stdout, stderr } = run('new-app-key.sh', place)
      assert.equal(status, 2, place)
      assert.equal(stdout, '', place)
      assert.match(stderr, /^저장소 폴더 안에는 키를 만들지 않습니다\./, place)
    }
    assert.deepEqual(readdirSync(TOOLS).filter((name) => /\.(p12|jks|keystore|pem)$/.test(name)), [])
  })
})

test('a tool that is told nothing, or something that is not there, says so and does nothing', () => {
  withFolder((folder) => {
    const missing = join(folder, 'not-there')

    for (const tool of SIGNING) {
      for (const args of [[], [missing, 'more']]) {
        assert.deepEqual(run(tool, ...args), { status: 2, stdout: '', stderr: `쓰는 법: tools/${tool} <키 파일>\n` })
      }
      assert.equal(run(tool, missing).status, 2, tool)
      assert.match(run(tool, missing).stderr, /^키 파일이 없습니다: /, tool)
    }

    for (const args of [[], [folder, 'PickyRelay', 'more']]) {
      assert.deepEqual(run('new-app-key.sh', ...args), {
        status: 2,
        stdout: '',
        stderr: '쓰는 법: tools/new-app-key.sh <USB 메모리의 폴더> [<키에 적을 이름>]\n',
      })
    }
    assert.equal(run('new-app-key.sh', missing).status, 2)
    assert.match(run('new-app-key.sh', missing).stderr, /^폴더가 없습니다: /)
    // The name goes into every signed app, where anybody reads it, and into a command: plain letters only.
    for (const name of ['Picky"Relay', 'Picky,Relay', 'O=PickyRelay', '피키릴레이', 'a'.repeat(65)]) {
      const { status, stdout, stderr } = run('new-app-key.sh', folder, name)
      assert.equal(status, 2, name)
      assert.equal(stdout, '', name)
      assert.match(stderr, /^키에 적을 이름/, name)
    }
    assert.deepEqual(readdirSync(folder), [])

    // A release is made of one commit. A name that is no commit is refused before anything is built.
    const built = run('build-release.sh', 'no-such-commit')
    assert.equal(built.status, 2)
    assert.equal(built.stdout, '')
    assert.match(built.stderr, /^(커밋을 찾지 못했습니다: no-such-commit|git 저장소가 아닙니다\.)/)
  })
})

test('a password typed at a terminal is not shown: what asks for it writes straight to the terminal', () => {
  // Java hides what is typed only when it can write to the terminal itself. A program whose output is piped on, kept
  // in a variable or sent to a file shows the password as it is typed (seen with keytool, 2026-12-25).
  const asking = { 'new-app-key.sh': /-keystore /, 'sign-release.sh': /"\$apksigner" "\$@"/, 'sign-play-bundle.sh': /"\$jarsigner" "\$@"/ }
  for (const [name, asks] of Object.entries(asking)) {
    const lines = commands(`tools/${name}`).split('\n').filter((line) => asks.test(line))
    assert.ok(lines.length > 0, name)
    for (const line of lines) assert.doesNotMatch(line, /\||\$\(|`|(^|[^2])>/, line)
    // jarsigner writes its question where errors go. Sent elsewhere, nobody would see that it is asking.
    if (name === 'sign-play-bundle.sh') for (const line of lines) assert.doesNotMatch(line, />/, line)
    // And a person who sends the output of the tool elsewhere is stopped before anything asks.
    const code = commands(`tools/${name}`)
    const guard = code.indexOf('if [ -t 0 ] && [ ! -t 1 ]; then')
    assert.ok(guard > 0 && guard < code.indexOf(lines[0]), name)
  }
})

test('no password and no key passes through a script or through the build', () => {
  // The programs that use the key ask for its password themselves. A script that read it, or handed one over as an
  // option, would leave it where others can read it: in the list of running programs, in a history, in a log.
  const handed = /-storepass|-keypass|--ks-pass|--key-pass|--pass-encoding|\bread\b|\bstty\b/
  for (const name of ALL) {
    assert.doesNotMatch(commands(`tools/${name}`), handed, name)
  }
  // The build makes unsigned files and knows of no key; signing is a step of its own, after it.
  assert.doesNotMatch(commands('app/build.gradle.kts'), /signingConfig/i)
  assert.doesNotMatch(commands('tools/build-release.sh'), /apksigner|jarsigner|keytool/)
  assert.match(commands('tools/build-release.sh'), /apk\.mjs" unsigned "\$apk"/)
  // What is signed is looked at before it is handed out: nothing changed but the signature, and it verifies.
  const sign = commands('tools/sign-release.sh')
  const order = ['apk.mjs unsigned "$unsigned"', '"$apksigner" "$@" --out "$signed" "$unsigned"', 'apk.mjs same "$unsigned" "$signed"', '"$apksigner" verify --print-certs "$signed"']
  const places = order.map((step) => sign.indexOf(step))
  assert.ok(places.every((place) => place >= 0), JSON.stringify(places))
  assert.deepEqual([...places].sort((a, b) => a - b), places)
  // Only the kinds of signature that put no file into the app, so that it can be compared with what anybody builds.
  assert.match(sign, /--v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled true --v4-signing-enabled false/)
  // The bundle for Google Play likewise: it is the file the build made, signed, with the same files in it, and it
  // verifies. A bundle that is not all of that is not left where it could be taken for one to upload.
  const play = commands('tools/sign-play-bundle.sh')
  const steps = [
    'apk.mjs unsigned "$unsigned"',
    '"$jarsigner" "$@" -signedjar "$signed" "$unsigned" "$alias"',
    'apk.mjs bundle "$unsigned" "$signed"',
    '-verify "$signed"',
    'finished=1',
  ]
  const stand = steps.map((step) => play.indexOf(step))
  assert.ok(stand.every((place) => place >= 0), JSON.stringify(stand))
  assert.deepEqual([...stand].sort((a, b) => a - b), stand)
  assert.match(play, /trap '\[ "\$finished" = 1 \] \|\| rm -f "\$signed"' EXIT/)
  // The digests Google Play takes; the oldest ones (SHA-1) it turns away.
  assert.match(play, /-sigalg SHA256withRSA -digestalg SHA-256/)
  // None of them sends anything anywhere.
  for (const name of ALL) {
    assert.doesNotMatch(commands(`tools/${name}`), /\b(curl|wget|gh|scp|rsync|git push)\b/, name)
  }
})
