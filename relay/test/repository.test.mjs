// What the repository itself has to hold for contributions to work: the labels, the issue forms and the workflow
// that labels a contribution posted under a GitHub name. They are files GitHub reads, so nothing can run them here
// but this test: it reads them as text and runs the workflow's script with a stand-in for the `gh` command.
import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { chmodSync, existsSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { test } from 'node:test'
import { MARKER, issueBody } from '../src/contribution.mjs'
import { LABELS, REMOVE_LABEL } from '../src/relay.mjs'

const read = (path) => readFileSync(new URL(path, import.meta.url), 'utf8')
const WORKFLOW = '../../.github/workflows/label-contributions.yml'
const WORKFLOWS = new URL('../../.github/workflows/', import.meta.url)
const FORMS = new URL('../../.github/ISSUE_TEMPLATE/', import.meta.url)

/** The script of the workflow's one step: the lines under `run: |`, without their indent. */
function script() {
  const lines = read(WORKFLOW).split('\n')
  const at = lines.findIndex((line) => /^\s+run: \|$/.test(line))
  assert.ok(at >= 0, 'the workflow has a run block')
  const indent = lines[at].indexOf('run:') + 2
  const out = []
  for (const line of lines.slice(at + 1)) {
    if (line.trim() !== '' && line.search(/\S/) < indent) break
    out.push(line.slice(indent))
  }
  return out.join('\n')
}

/**
 * Runs the workflow's script the way GitHub does (bash -eo pipefail, the event in a file), with a `gh` that only
 * writes down how it was called.
 */
function runWorkflow(body, number = 131) {
  const dir = mkdtempSync(join(tmpdir(), 'pickrelay-workflow-'))
  try {
    const gh = join(dir, 'gh')
    writeFileSync(gh, '#!/bin/sh\nprintf \'%s\\n\' "$@" > "$GH_SEEN.args"\ncat > "$GH_SEEN.stdin"\n')
    chmodSync(gh, 0o755)
    const seen = join(dir, 'seen')
    const event = join(dir, 'event.json')
    writeFileSync(event, JSON.stringify({ action: 'opened', issue: { number, body, labels: [] } }))
    const done = spawnSync('bash', ['--noprofile', '--norc', '-eo', 'pipefail', '-c', script()], {
      cwd: dir,
      env: {
        PATH: dir + ':' + process.env.PATH,
        GITHUB_EVENT_PATH: event,
        GITHUB_REPOSITORY: 'example-org/example-repo',
        GH_TOKEN: 'not-a-token',
        GH_SEEN: seen,
      },
      encoding: 'utf8',
    })
    return {
      status: done.status,
      stderr: done.stderr,
      called: existsSync(seen + '.args'),
      args: existsSync(seen + '.args') ? readFileSync(seen + '.args', 'utf8').trimEnd().split('\n') : [],
      stdin: existsSync(seen + '.stdin') ? readFileSync(seen + '.stdin', 'utf8') : '',
      left: readdirSync(dir).sort(),
    }
  } finally {
    rmSync(dir, { recursive: true, force: true })
  }
}

const contribution = {
  type: 'contribution.v1',
  via: 'push',
  app: 'com.example.shop',
  label: 'Example Shop',
  country: 'KR',
  language: 'ko',
  samples: [{ title: null, text: '주문 58,214원 ○○○' }],
  removal: '9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08',
}

/** The script needs what GitHub's machines have: bash and jq. Where they are missing, running it is skipped. */
const bash = process.platform !== 'win32' && spawnSync('jq', ['--version']).status === 0 && spawnSync('bash', ['--version']).status === 0

test('the workflow labels an issue the app posted under a GitHub name', { skip: !bash }, () => {
  const seen = runWorkflow(issueBody(contribution, true))
  assert.equal(seen.status, 0, seen.stderr)
  assert.deepEqual(seen.args, ['api', '--method', 'POST', 'repos/example-org/example-repo/issues/131/labels', '--silent', '--input', '-'])
  assert.deepEqual(JSON.parse(seen.stdin), { labels: [LABELS[0]] })
})

test('the workflow reads the first line whatever the line ends, and however long the issue is', { skip: !bash }, () => {
  assert.ok(runWorkflow(issueBody(contribution, true).replaceAll('\n', '\r\n')).called)
  assert.ok(runWorkflow(MARKER).called)
  // As long as GitHub lets an issue be.
  assert.ok(runWorkflow(MARKER + '\n' + '😀'.repeat(65000)).called)
})

test('the workflow leaves every other issue alone', { skip: !bash }, () => {
  for (const body of [
    '',
    'An ordinary issue.\n' + MARKER + '\n',
    ' ' + MARKER,
    MARKER + ' ',
    MARKER.replace('v1', 'v2'),
    '<!-- pickrelay:contribution.v1 removed -->\nremoved',
    null,
  ]) {
    const seen = runWorkflow(body)
    assert.equal(seen.status, 0, seen.stderr)
    assert.equal(seen.called, false, JSON.stringify(body))
  }
})

test('the workflow asks nothing when the number of the issue is not a number', { skip: !bash }, () => {
  for (const number of ['131/../../pulls/1', '', null, '1 2', -1, 1.5]) {
    const seen = runWorkflow(MARKER, number)
    assert.notEqual(seen.status, 0, JSON.stringify(number))
    assert.equal(seen.called, false, JSON.stringify(number))
  }
})

test('words of an issue are never run as a command', { skip: !bash }, () => {
  const tricks = ['$(touch made-1)', '`touch made-2`', '"; touch made-3; "', "'; touch made-4; '", '\n touch made-5']
  for (const trick of tricks) {
    for (const body of [trick, MARKER + trick, trick + '\n' + MARKER, MARKER + '\n' + trick]) {
      const seen = runWorkflow(body)
      assert.deepEqual(seen.left.filter((name) => name.startsWith('made')), [], JSON.stringify(body))
      // Labelled only when the first line is the marker and nothing else.
      assert.equal(seen.called, body.split('\n')[0] === MARKER, JSON.stringify(body))
    }
  }
})

test('the workflow may write to issues and nothing else, and takes the words of the issue only as a value', () => {
  const text = read(WORKFLOW)
  assert.match(text, /\non:\n {2}issues:\n {4}types: \[opened\]\n/)
  assert.match(text, /\npermissions:\n {2}issues: write\n\njobs:/)
  assert.equal([...text.matchAll(/permissions:/g)].length, 1)
  assert.ok(!text.includes('pull_request_target') && !text.includes('uses:'), 'it runs no code but its own lines')
  // Nothing of the issue is written into the script or handed over as a value: the script reads the event file.
  assert.ok(!script().includes('${{'), 'the script has no ${{ }}')
  assert.deepEqual([...text.matchAll(/\$\{\{([^}]*)\}\}/g)].map((m) => m[1].trim()), [
    "!contains(github.event.issue.labels.*.name, 'contribution')",
    'github.token',
  ])
  assert.ok(script().includes(`'${MARKER}'`), 'it looks for the first line the app and the relay write')
  assert.ok(script().includes(JSON.stringify({ labels: [LABELS[0]] })))
})

/** Every workflow of the repository: its file name and its text. */
function workflows() {
  return readdirSync(WORKFLOWS)
    .filter((name) => name.endsWith('.yml') || name.endsWith('.yaml'))
    .sort()
    .map((name) => ({ name, text: readFileSync(new URL(name, WORKFLOWS), 'utf8') }))
}

/** The lines of a workflow that are not a comment, each without what follows a " #". */
const lines = (text) => text.split('\n').filter((line) => !/^\s*#/.test(line))

test('every workflow says what it may do, and none runs with more than the event of a stranger should get', () => {
  const found = workflows()
  assert.deepEqual(found.map((w) => w.name), ['checks.yml', 'label-contributions.yml'], 'a new workflow is looked at here first')
  for (const { name, text } of found) {
    const code = lines(text).join('\n')
    // Without this line a workflow gets whatever the repository's settings give.
    assert.match(code, /^permissions:\n( {2}[a-z-]+: (read|write)\n)+/m, `${name} names its permissions at the top`)
    // These two run with the repository's own rights on code or words a stranger sent.
    assert.ok(!code.includes('pull_request_target') && !code.includes('workflow_run'), name)
    assert.ok(!/\bsecrets\./.test(code), `${name} is handed no secret`)
  }
})

test('code of others is used only by the number of its commit, never by a name that can be moved', () => {
  let used = 0
  for (const { name, text } of workflows()) {
    for (const line of lines(text)) {
      if (!/^\s*(- )?uses:/.test(line)) continue
      used++
      // A tag such as v7 can be pointed at other code later; a commit cannot. The tag stays beside it for people.
      assert.match(line, /^\s*(- )?uses: [A-Za-z0-9_.-]+\/[A-Za-z0-9_.\/-]+@[0-9a-f]{40} # v\d+\.\d+\.\d+$/, `${name}: ${line.trim()}`)
    }
  }
  assert.ok(used >= 5, 'the checks use actions')
})

test('the checks only read: they run the code of a pull request without a right to write and without the token', () => {
  const text = readFileSync(new URL('checks.yml', WORKFLOWS), 'utf8')
  const code = lines(text).join('\n')
  assert.match(code, /^on:\n {2}push:\n {4}branches: \[main\]\n {2}pull_request:\n/m)
  assert.match(code, /^permissions:\n {2}contents: read\n\n/m)
  assert.equal([...code.matchAll(/permissions:/g)].length, 1, 'no job asks for more')
  // The token GitHub hands to a checkout is not left in the folder the tests run in.
  const checkouts = [...code.matchAll(/uses: actions\/checkout@[0-9a-f]{40}[^\n]*\n {8}with:\n {10}persist-credentials: false\n/g)].length
  assert.equal(checkouts, [...code.matchAll(/uses: actions\/checkout@/g)].length)
  assert.equal(checkouts, 3)
  // Nothing a stranger can write (a title, a branch name) is put into a command line: every ${{ }} is one of these.
  // The longer ones pick the computer of a job by its version of Python and name the kept downloads after the build
  // files. All of it is written in this file.
  const allowed = /^ (matrix\.(node|python)( != '18')?|matrix\.python == '3\.9' && 'ubuntu-24\.04' \|\| 'ubuntu-latest'|github\.ref|runner\.os|hashFiles\('[A-Za-z0-9_.*\/-]+'(, '[A-Za-z0-9_.*\/-]+')*\)) $/
  let expressions = 0
  for (const line of lines(text)) {
    for (const [, inside] of line.matchAll(/\$\{\{(.*?)\}\}/g)) {
      expressions++
      assert.match(inside, allowed, line.trim())
    }
    assert.equal([...line.matchAll(/\$\{\{/g)].length, [...line.matchAll(/\$\{\{(.*?)\}\}/g)].length, line.trim())
  }
  assert.ok(expressions >= 10, 'the expressions of the file were looked at')
  // What a person runs by hand is what runs here (docs/이어서-개발하기.md §1).
  for (const task of ['testDirectDefaultDebugUnitTest', 'testPlayDefaultDebugUnitTest', ':contracts:test', ':build-logic:test', ':app:assembleDirectDefaultDebug', ':app:assemblePlayDefaultDebug']) {
    assert.ok(code.includes(task), task)
  }
  for (const folder of ['parsers/js', 'receivers/google-sheets', 'relay', 'tools/status-table', 'parsers/python']) {
    assert.ok(code.includes(`working-directory: ${folder}\n`), folder)
  }
})

test('the checks try the versions the packages say they run on', () => {
  const code = lines(readFileSync(new URL('checks.yml', WORKFLOWS), 'utf8')).join('\n')
  const list = (key) => code.match(new RegExp(`\\n {8}${key}: \\[([^\\]]*)\\]\\n`))[1].split(',').map((v) => v.trim().replace(/'/g, ''))
  const least = (range) => range.match(/^>=(\d+(\.\d+)?)$/)[1]
  const parser = JSON.parse(read('../../parsers/js/package.json'))
  const relay = JSON.parse(read('../package.json'))
  const node = list('node')
  assert.equal(node[0], least(parser.engines.node), 'the oldest Node.js the parser names is tried')
  assert.ok(node.includes(least(relay.engines.node)), 'the oldest Node.js the relay names is tried')
  // The folders that need more than the oldest one are skipped on it, and only on it.
  assert.equal([...code.matchAll(/if: \$\{\{ matrix\.node != '18' \}\}/g)].length, 3)
  const python = read('../../parsers/python/pyproject.toml').match(/^requires-python = ">=(\d+\.\d+)"$/m)[1]
  assert.equal(list('python')[0], python, 'the oldest Python the parser names is tried')
  // The tests read src/ without installing the package, so what the package would bring along is installed by name.
  // Without it a new Ubuntu lacks the names an older time zone database had (Asia/Calcutta): seen on the first run.
  const needs = JSON.parse(read('../../parsers/python/pyproject.toml').match(/^dependencies = (\[[^\]]*\])$/m)[1])
  assert.ok(needs.length > 0 && code.includes(`run: python -m pip install ${needs.join(' ')}\n`), 'what the Python package depends on is there when its tests run')
})

test('what a check keeps for the next one: only downloads, kept by open code, and only after a job that passed', () => {
  const code = lines(readFileSync(new URL('checks.yml', WORKFLOWS), 'utf8')).join('\n')
  // The Gradle action keeps nothing: it is told that another step does ("external", which loads no cache of its own).
  // Left unsaid, it uses a cache whose source is not published and that comes under terms of its own (DISTRIBUTION.md
  // of gradle/actions, read 2026-12-23); its open one ("basic") keeps what was built as well, and saves what a failed
  // job had fetched so far under a name that is never written twice (seen 2026-12-23).
  const gradle = [...code.matchAll(/uses: gradle\/actions\/setup-gradle@[0-9a-f]{40}[^\n]*\n( {8}with:\n {10}cache-provider: external\n)?/g)]
  assert.equal(gradle.length, 1)
  assert.ok(gradle[0][1], 'cache-provider: external')
  assert.ok(!code.includes('cache-disabled'), 'one line says who keeps the downloads')
  // That action stops Gradle before it saves, but only when it saves itself. Here Gradle stops by itself, so the
  // files it downloaded are whole on the disk when the step below keeps them.
  const command = code.match(/run: >-\n {10}\.\/gradlew\n((?: {10}[^\n]+\n)+)/)
  assert.ok(command && /(^|\s)--no-daemon(\s|$)/.test(command[1]), 'Gradle has stopped before its downloads are kept')
  // GitHub's own cache action (MIT) saves at the end of a job only when the job passed, and never under a name that
  // is there already. What it keeps is what was downloaded: libraries, the Gradle distribution, and the Android jar
  // Robolectric fetches by itself when the tests run. Nothing that was built and no result of a test: the build
  // cache of Gradle (caches/build-cache-1) is not among the paths.
  const cache = [...code.matchAll(/uses: actions\/cache@[0-9a-f]{40}[^\n]*\n {8}with:\n {10}path: \|\n((?: {12}[^\n]+\n)+) {10}key: ([^\n]+)\n {10}restore-keys: ([^\n]+)\n/g)]
  assert.equal(cache.length, 1)
  assert.equal([...code.matchAll(/uses: actions\/cache[@\/]/g)].length, 1, 'one step keeps things, and it is this one')
  const [, paths, key, before] = cache[0]
  assert.deepEqual(paths.trim().split(/\n\s*/), ['~/.gradle/caches/modules-2', '~/.gradle/wrapper', '~/.m2/repository/org/robolectric'])
  // The name changes when a file changes that says what is downloaded; the job then starts from an earlier name.
  const named = [...key.matchAll(/'([^']+)'/g)].map((m) => m[1])
  assert.deepEqual(named, ['**/*.gradle.kts', 'gradle/libs.versions.toml', 'gradle/wrapper/gradle-wrapper.properties', 'app/src/test/resources/robolectric.properties'])
  for (const file of named) {
    // A file that was moved would drop out of the name without a word.
    if (!file.includes('*')) assert.ok(existsSync(new URL(`../../${file}`, import.meta.url)), `${file} is there`)
  }
  assert.ok(key.startsWith(before) && key.length > before.length, 'the job starts from the downloads of an earlier name')
  assert.ok(!code.includes('save-always'), 'nothing is saved by a job that failed')
  // Robolectric fetches one Android jar for each version a test asks for, and a name that is there already is not
  // written again: a version asked for only in a test would be downloaded by every check. So there is one version,
  // the one of the file that is part of the name.
  const version = read('../../app/src/test/resources/robolectric.properties').match(/^sdk=(\d+)$/m)[1]
  const tests = new URL('../../app/src/', import.meta.url)
  const walk = (dir) => readdirSync(dir, { withFileTypes: true }).flatMap((entry) => (entry.isDirectory() ? walk(new URL(`${entry.name}/`, dir)) : [new URL(entry.name, dir)]))
  let asked = 0
  for (const folder of readdirSync(tests).filter((name) => name.startsWith('test'))) {
    for (const file of walk(new URL(`${folder}/`, tests)).filter((url) => url.pathname.endsWith('.kt'))) {
      for (const [, inside] of readFileSync(file, 'utf8').matchAll(/@Config\(([^)]*)\)/g)) {
        for (const [, word, value] of inside.matchAll(/\b(sdk|minSdk|maxSdk)\s*=\s*(\[[^\]]*\]|[\w.]+)/g)) {
          asked++
          assert.equal(`${word} = ${value.replace(/\s/g, '')}`, `sdk = [${version}]`, `${decodeURIComponent(file.pathname.split('/app/src/')[1])}: another version of Android is one more download for every check (checks.yml)`)
        }
      }
    }
  }
  assert.ok(asked > 0, 'the tests were read')
})

/** The top of an issue form: its keys that stand at the start of a line. */
function formTop(text) {
  const top = {}
  for (const line of text.split('\n')) {
    const pair = /^([a-z_]+): (.+)$/.exec(line)
    if (pair) top[pair[1]] = JSON.parse(pair[2])
  }
  return top
}

test('the issue forms are the three the plan names, each with the label the tools look for', () => {
  const files = readdirSync(FORMS).sort()
  assert.deepEqual(files, ['1-format-wanted.yml', '2-format-contribution.yml', '3-rule-broken.yml', 'config.yml'])
  const labels = {}
  for (const file of files.filter((name) => name !== 'config.yml')) {
    const text = readFileSync(new URL(file, FORMS), 'utf8')
    const top = formTop(text)
    // GitHub does not show a form without these, or with a name of three characters or fewer.
    assert.ok(typeof top.name === 'string' && top.name.length > 3, file)
    assert.ok(typeof top.description === 'string' && top.description !== '', file)
    assert.match(text, /\nbody:\n {2}- type: markdown\n/, file)
    assert.ok(Array.isArray(top.labels) && top.labels.length === 1, file)
    labels[file] = top.labels[0]
    // Every form says both in Korean and in English what it is, and that what is written is public.
    assert.ok(top.name.includes(' · ') && top.title.includes(' · '), file)
    // What people write into a box for a message is shown as it is, never read as markup.
    for (const box of text.split('\n  - type: ').filter((part) => part.startsWith('textarea') && part.includes('id: sample'))) {
      assert.ok(box.includes('render: text'), file)
    }
  }
  assert.deepEqual(labels, {
    '1-format-wanted.yml': 'format-wanted',
    '2-format-contribution.yml': LABELS[0],
    '3-rule-broken.yml': 'rule-broken',
  })
  for (const file of ['2-format-contribution.yml', '3-rule-broken.yml']) {
    const text = readFileSync(new URL(file, FORMS), 'utf8')
    assert.ok(text.includes('모두에게 공개되고 지우기 어렵') && text.includes('public and hard to delete'), file)
    assert.ok(text.includes('id: sample'), file)
  }
  // "Format wanted" asks for no message at all.
  assert.ok(!readFileSync(new URL('1-format-wanted.yml', FORMS), 'utf8').includes('render: text'))
})

test('the README tells to make every label that is used', () => {
  const readme = read('../README.md')
  const table = readme.slice(readme.indexOf('### 1. 저장소에 이름표 만들기'), readme.indexOf('### 2.'))
  const told = [...table.matchAll(/^\| `([a-z-]+)` \|/gm)].map((m) => m[1]).sort()
  assert.deepEqual(told, [...LABELS, REMOVE_LABEL, 'format-wanted', 'rule-broken'].sort())
})
