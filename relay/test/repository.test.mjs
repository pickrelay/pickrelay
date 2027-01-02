// What the repository itself has to hold for contributions to work: the labels, the issue forms and the workflow
// that labels a contribution posted under a GitHub name. They are files GitHub reads, so nothing can run them here
// but this test: it reads them as text and runs the workflow's script with a stand-in for the `gh` command.
import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { chmodSync, existsSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs'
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
  const dir = mkdtempSync(join(tmpdir(), 'pickyrelay-workflow-'))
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
    '<!-- pickyrelay:contribution.v1 removed -->\nremoved',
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
  assert.deepEqual(found.map((w) => w.name), ['checks.yml', 'label-contributions.yml', 'site.yml'], 'a new workflow is looked at here first')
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
  assert.equal(checkouts, 4)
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
  for (const folder of ['parsers/js', 'receivers/google-sheets', 'relay', 'tools/status-table', 'tools/release', 'tools/docs', 'site', 'parsers/python', 'www']) {
    assert.ok(code.includes(`working-directory: ${folder}\n`), folder)
  }
})

test('the site is built by a job that only reads, and put up by a job that runs no code of the repository', () => {
  const text = readFileSync(new URL('site.yml', WORKFLOWS), 'utf8')
  const code = lines(text).join('\n')
  // On main, once a day and by hand. Never for a pull request: its code would be the code that builds the site.
  assert.match(code, /^on:\n {2}push:\n {4}branches: \[main\]\n {2}schedule:\n {4}- cron: '\d+ \d+ \* \* \*'\n {2}workflow_dispatch:\n\npermissions:\n {2}contents: read\n\n/m)
  assert.ok(!code.includes('pull_request'))
  const at = code.indexOf('\n  deploy:\n')
  assert.ok(code.indexOf('\n  build:\n') > 0 && at > code.indexOf('\n  build:\n'))
  const build = code.slice(code.indexOf('\n  build:\n'), at)
  const deploy = code.slice(at)
  assert.equal([...code.matchAll(/^ {2}[a-z-]+:\n {4}name: /gm)].length, 2, 'two jobs')

  // The job that runs the code of the repository reads the code and the issues, and can write nowhere.
  assert.match(build, /\n {4}permissions:\n {6}contents: read\n {6}issues: read\n {4}steps:\n/)
  assert.match(build, /uses: actions\/checkout@[0-9a-f]{40}[^\n]*\n {8}with:\n {10}persist-credentials: false\n/)
  // It runs in the repository the app names as its source, and not in a copy of it (a fork has no site to put up).
  const source = JSON.parse(read('../../brands/default/brand.json')).about.sourceUrl
  assert.equal(build.match(/\n {4}if: github\.repository == '([^']+)'\n/)?.[1], source.replace('https://github.com/', ''))
  // The issues are saved with the command the status tool names, into a file; the builder is handed that file.
  const saved = read('../../tools/status-table/status-table.mjs').match(/^\/\/ {3}gh issue list (--state open --limit \d+ --json [a-z,]+)$/m)[1]
  assert.ok(build.includes(`run: gh issue list --repo "$GITHUB_REPOSITORY" ${saved} > "$RUNNER_TEMP/issues.json"\n`))
  assert.ok(build.includes('run: node site/build.mjs --issues "$RUNNER_TEMP/issues.json" --out "$RUNNER_TEMP/site"\n'))
  assert.match(build, /uses: actions\/upload-pages-artifact@[0-9a-f]{40}[^\n]*\n {8}with:\n {10}path: \$\{\{ runner\.temp \}\}\/site\n/)

  // The job that may write to the site runs nothing of the repository: no checkout, no command, one action of GitHub.
  assert.match(deploy, /\n {4}needs: build\n/)
  assert.match(deploy, /\n {4}permissions:\n {6}pages: write\n {6}id-token: write\n {4}environment:\n {6}name: github-pages\n/)
  assert.ok(!deploy.includes('run:') && !deploy.includes('actions/checkout'))
  assert.deepEqual([...deploy.matchAll(/uses: ([^@\s]+)@/g)].map((m) => m[1]), ['actions/deploy-pages'])
  assert.equal([...code.matchAll(/: write\n/g)].length, 2, 'nothing else may write')
  assert.equal([...code.matchAll(/permissions:/g)].length, 3)

  // Nothing a stranger can write is put into a command line: no line that runs a command has a ${{ }}, and every
  // ${{ }} of the file is one of these.
  let expressions = 0
  for (const line of lines(text)) {
    if (/^\s*(- )?run:/.test(line)) assert.ok(!line.includes('${{'), line.trim())
    for (const [, inside] of line.matchAll(/\$\{\{(.*?)\}\}/g)) {
      expressions++
      assert.match(inside, /^ (github\.token|runner\.temp|steps\.deployment\.outputs\.page_url) $/, line.trim())
    }
  }
  assert.equal(expressions, 3)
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
  assert.equal([...code.matchAll(/if: \$\{\{ matrix\.node != '18' \}\}/g)].length, 6)
  const python = read('../../parsers/python/pyproject.toml').match(/^requires-python = ">=(\d+\.\d+)"$/m)[1]
  assert.equal(list('python')[0], python, 'the oldest Python the parser names is tried')
  // The tests read src/ without installing the package, so what the package would bring along is installed by name.
  // Without it a new Ubuntu lacks the names an older time zone database had (Asia/Calcutta): seen on the first run.
  const needs = JSON.parse(read('../../parsers/python/pyproject.toml').match(/^dependencies = (\[[^\]]*\])$/m)[1])
  assert.ok(needs.length > 0 && code.includes(`run: python -m pip install ${needs.join(' ')}\n`), 'what the Python package depends on is there when its tests run')
})

test('the homepage is checked with the packages its lock file names, and no script of a package runs', () => {
  const code = lines(readFileSync(new URL('checks.yml', WORKFLOWS), 'utf8')).join('\n')
  const at = code.indexOf('\n  www:\n')
  assert.ok(at > 0, 'the checks have a job for www/')
  const next = code.slice(at + 1).search(/\n {2}[a-z-]+:\n/)
  const job = next < 0 ? code.slice(at) : code.slice(at, at + 1 + next)
  // Two commands, both in www/. `npm ci` takes the versions and the fingerprints of the lock file and stops when
  // package.json asks for anything else; --ignore-scripts keeps a package from running a command while it is installed.
  assert.deepEqual([...job.matchAll(/\n {8}working-directory: ([^\n]+)\n {8}run: ([^\n]+)\n/g)].map((m) => `${m[1]}: ${m[2]}`), ['www: npm ci --ignore-scripts', 'www: npm test'])
  assert.equal([...job.matchAll(/^\s*(- )?run:/gm)].length, 2, 'nothing else is run')

  // One tool, at one exact version, and the lock file is the lock file of that version.
  const pkg = JSON.parse(read('../../www/package.json'))
  const lock = JSON.parse(read('../../www/package-lock.json'))
  assert.deepEqual(Object.keys(pkg.dependencies), ['astro'])
  assert.match(pkg.dependencies.astro, /^\d+\.\d+\.\d+$/)
  assert.ok(!pkg.devDependencies && !pkg.optionalDependencies)
  assert.deepEqual(lock.packages[''].dependencies, pkg.dependencies)
  assert.deepEqual(lock.packages[''].engines, pkg.engines)
  assert.equal(lock.packages['node_modules/astro'].version, pkg.dependencies.astro)
  // Every package comes from the npm registry and has a fingerprint that `npm ci` checks.
  const packages = Object.entries(lock.packages).filter(([path]) => path !== '')
  assert.ok(packages.length > 50)
  for (const [path, entry] of packages) {
    assert.match(entry.resolved ?? '', /^https:\/\/registry\.npmjs\.org\//, path)
    assert.match(entry.integrity ?? '', /^sha512-/, path)
  }
  // The job names a line of Node.js later than the oldest version the tool runs on, so every version of it will do.
  const oldest = Number(pkg.engines.node.match(/^>=(\d+)\.\d+\.\d+$/)[1])
  assert.ok(Number(job.match(/\n {10}node-version: '(\d+)'\n/)[1]) > oldest)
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
  // is there already. What it keeps is what was downloaded: libraries (the Android jar Robolectric runs on is one of
  // them, see the test below) and the Gradle distribution. Nothing that was built and no result of a test: the build
  // cache of Gradle (caches/build-cache-1) is not among the paths.
  const cache = [...code.matchAll(/uses: actions\/cache@[0-9a-f]{40}[^\n]*\n {8}with:\n {10}path: \|\n((?: {12}[^\n]+\n)+) {10}key: ([^\n]+)\n {10}restore-keys: ([^\n]+)\n/g)]
  assert.equal(cache.length, 1)
  assert.equal([...code.matchAll(/uses: actions\/cache[@\/]/g)].length, 1, 'one step keeps things, and it is this one')
  const [, paths, key, before] = cache[0]
  assert.deepEqual(paths.trim().split(/\n\s*/), ['~/.gradle/caches/modules-2', '~/.gradle/wrapper'])
  // The name changes when a file changes that says what is downloaded; the job then starts from an earlier name.
  const named = [...key.matchAll(/'([^']+)'/g)].map((m) => m[1])
  assert.deepEqual(named, ['**/*.gradle.kts', 'gradle/libs.versions.toml', 'gradle/wrapper/gradle-wrapper.properties'])
  for (const file of named) {
    // A file that was moved would drop out of the name without a word.
    if (!file.includes('*')) assert.ok(existsSync(new URL(`../../${file}`, import.meta.url)), `${file} is there`)
  }
  assert.ok(key.startsWith(before) && key.length > before.length, 'the job starts from the downloads of an earlier name')
  assert.ok(!code.includes('save-always'), 'nothing is saved by a job that failed')
})

test('the tests download nothing: the build hands Robolectric the Android jar it runs on', () => {
  // Left alone, Robolectric fetches that jar (200 MB) in the middle of the tests, over a connection without a time
  // limit: when the other side stops answering, the tests wait for ever and print nothing (made to happen on
  // 2026-12-23, with a server that stops in the middle of the file). So the jar is a library of the build like any
  // other (Gradle gives up and tries again, and it is kept with the other downloads), and the tests are pointed at
  // the folder the build puts it in. With that property set Robolectric never takes its own way to Maven Central
  // (4.18.1, LegacyDependencyResolver), and no test goes outside for anything.
  const catalog = read('../../gradle/libs.versions.toml')
  assert.match(catalog, /^robolectricAndroidAll = "\d+(\.\d+)*-robolectric-[\w-]+-i\d+"$/m)
  assert.match(catalog, /^robolectric-android-all = \{ group = "org\.robolectric", name = "android-all-instrumented", version\.ref = "robolectricAndroidAll" \}$/m)
  const build = read('../../app/build.gradle.kts')
  assert.match(build, /^ {4}robolectricAndroidAll\(libs\.robolectric\.android\.all\)$/m)
  assert.match(build, /^ {16}test\.systemProperty\("robolectric\.dependency\.dir", robolectricAndroidAllDir\.get\(\)\.asFile\.absolutePath\)$/m, 'the tests look for the jar in a folder of the build')
  assert.match(build, /^ {16}test\.inputs\.files\(copyRobolectricAndroidAll\)/m, 'and that folder is filled before they run')
  assert.ok(!lines(readFileSync(new URL('checks.yml', WORKFLOWS), 'utf8')).join('\n').includes('.m2'), 'the checks keep no folder Robolectric would fill by itself')
  // The build fetches the jar of one version of Android, the one robolectric.properties names. A test that asked for
  // another would not find its jar ("Path is not a file"): this says so before the tests are run.
  const version = read('../../app/src/test/resources/robolectric.properties').match(/^sdk=(\d+)$/m)[1]
  const tests = new URL('../../app/src/', import.meta.url)
  const walk = (dir) => readdirSync(dir, { withFileTypes: true }).flatMap((entry) => (entry.isDirectory() ? walk(new URL(`${entry.name}/`, dir)) : [new URL(entry.name, dir)]))
  let asked = 0
  for (const folder of readdirSync(tests).filter((name) => name.startsWith('test'))) {
    for (const file of walk(new URL(`${folder}/`, tests)).filter((url) => url.pathname.endsWith('.kt'))) {
      for (const [, inside] of readFileSync(file, 'utf8').matchAll(/@(?:org\.robolectric\.annotation\.)?Config\(([^)]*)\)/g)) {
        for (const [, word, value] of inside.matchAll(/\b(sdk|minSdk|maxSdk)\s*=\s*(\[[^\]]*\]|[\w.]+)/g)) {
          asked++
          assert.equal(`${word} = ${value.replace(/\s/g, '')}`, `sdk = [${version}]`, `${decodeURIComponent(file.pathname.split('/app/src/')[1])}: the build fetches the Android jar of one version (gradle/libs.versions.toml)`)
        }
      }
    }
  }
  assert.ok(asked > 0, 'the tests were read')
})

test('a check that stops is cut short, and its record says where every Gradle process stood', () => {
  // Tests that wait for ever print nothing: on 2026-12-23 the record of three checks ended with the names of the test
  // tasks, and the first one sat until the limit of the job, an hour. The step is cut long before the job is, and
  // the step after it runs only then: it writes down what the computer is, which test tasks had written their
  // results, and for every Java process that is still there which threads used the processor and what each thread
  // was doing (jstack, a tool of the JDK). After a build that ended by itself there is no process left.
  const { job, limit, script } = afterTheTests()
  assert.ok(limit >= 15 && limit < job, 'the step is cut before the job is, and not while it may still be working')
  assert.match(script, /^ +for results in \*\/build\/test-results\/\*\/; do$/m, 'a task without result files had not ended')
  assert.match(script, /^ +for pid in \$\(pgrep -x java\); do$/m, 'every Java process, whatever its command line looks like')
  assert.match(script, /^ +timeout \d+ jstack "\$pid" \|\| true$/m, 'a process that is gone, or does not answer, does not hide the others')
  assert.match(script, /^ +ps -L -o tid=,time=,stat=,comm= -p "\$pid" \| sort -k2,2r \| head -\d+ \|\| true$/m, 'when a process does not answer jstack, the processor time of its threads still shows which one runs')
  // The errors of the failed tests are read from the result files before the processes are looked at (the test
  // below), by a program that is handed to python3. Whatever becomes of it, the lines after it still run.
  assert.ok(failedTestsProgram().length > 0)
  assert.ok(script.indexOf("python3 - <<'EOF' || true\n") < script.search(/^ +for pid in /m), 'the errors come before the long lists of threads')
  // "Ran after" is read from the result files too: the classes of a task by the time they started, the tests of a
  // class in the order of its file. That is the order they ran in as long as a task runs its tests in one process.
  for (const file of ['build.gradle.kts', 'app/build.gradle.kts', 'contracts/build.gradle.kts', 'build-logic/build.gradle.kts']) {
    assert.ok(!read(`../../${file}`).includes('maxParallelForks'), `${file}: the tests of a task run one after the other`)
  }
})

/**
 * The step of the checks that runs Gradle and the step after it, which runs when the first one failed or was cut:
 * the limit of the job, the limit of the first step, and the lines of the second.
 */
function afterTheTests() {
  const code = lines(readFileSync(new URL('checks.yml', WORKFLOWS), 'utf8')).join('\n')
  const app = code.slice(code.indexOf('\n  app:\n'), code.indexOf('\n  javascript:\n'))
  const step = app.match(/\n {6}- name: [^\n]+\n {8}timeout-minutes: (\d+)\n {8}run: >-\n {10}\.\/gradlew\n(?: {10}[^\n]+\n)+ {6}- name: [^\n]+\n {8}if: failure\(\) \|\| cancelled\(\)\n {8}run: \|\n((?: {10}[^\n]*\n)+)/)
  assert.ok(step, 'the step that runs Gradle has a limit of its own, and the next step runs when it failed or was cut')
  return { job: Number(app.match(/\n {4}timeout-minutes: (\d+)\n/)[1]), limit: Number(step[1]), script: step[2] }
}

/** The program of that step that reads the result files: the lines handed to python3, without their indent. */
function failedTestsProgram() {
  const found = afterTheTests().script.match(/^( +)python3 - <<'EOF' \|\| true\n((?:\1[^\n]*\n)+?)\1EOF\n/m)
  assert.ok(found, 'the step reads the result files with python3, and goes on when that fails')
  return found[2].split('\n').map((line) => line.slice(found[1].length)).join('\n')
}

/**
 * A result file the way Gradle writes one for a class (looked at on 2026-12-25, Gradle 8.14.9, tests made to fail):
 * the tests in the order they ran, each either passed (only a name), left out (null) or failed (its stack trace),
 * and after them what the whole class printed.
 */
function resultFile(name, started, tests, { out = '', err = '' } = {}) {
  const xml = (text) => text.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;').replaceAll('"', '&quot;')
  const cases = tests.map(([test, trace]) => {
    const open = `  <testcase name="${test}" classname="${name}" time="0.01"`
    if (trace === undefined) return `${open}/>\n`
    if (trace === null) return `${open}>\n    <skipped/>\n  </testcase>\n`
    const first = trace.split('\n')[0]
    return `${open}>\n    <failure message="${xml(first)}" type="${first.split(': ')[0]}">${xml(trace)}\n</failure>\n  </testcase>\n`
  })
  const count = (kind) => tests.filter(([, trace]) => (kind === 'skipped' ? trace === null : typeof trace === 'string')).length
  return (
    '<?xml version="1.0" encoding="UTF-8"?>\n' +
    `<testsuite name="${name}" tests="${tests.length}" skipped="${count('skipped')}" failures="${count('failures')}" errors="0" timestamp="${started}" hostname="example" time="0.1">\n` +
    `  <properties/>\n${cases.join('')}  <system-out><![CDATA[${out}]]></system-out>\n  <system-err><![CDATA[${err}]]></system-err>\n</testsuite>\n`
  )
}

/** Runs the program in a folder that holds these result files, the way the step does: from the top of the repository. */
function printFailedTests(files) {
  const dir = mkdtempSync(join(tmpdir(), 'pickyrelay-results-'))
  try {
    for (const [path, text] of Object.entries(files)) {
      mkdirSync(join(dir, path, '..'), { recursive: true })
      writeFileSync(join(dir, path), text)
    }
    const done = spawnSync('python3', ['-'], { cwd: dir, input: failedTestsProgram(), encoding: 'utf8' })
    assert.equal(done.status, 0, done.stderr)
    return done.stdout
  } finally {
    rmSync(dir, { recursive: true, force: true })
  }
}

/** The program needs what GitHub's machines have: python3. Where it is missing, running it is skipped. */
const python = process.platform !== 'win32' && spawnSync('python3', ['--version']).status === 0

test('the record of a failed check has the whole error of every failed test, and the test that ran before it', { skip: !python }, () => {
  // Gradle prints one line for a failed test: the class of the exception and the line it was thrown at. The rest is
  // in the result files, and they are gone with the machine. On 2026-12-25 a test failed once with
  // UncaughtExceptionsBeforeTest (kotlinx-coroutines-test: an exception nobody caught had arrived before the test
  // began). The exception itself hangs on that one as "Suppressed", so the record could not say what had gone wrong.
  // The step now prints what the result file holds, and with it the test that ran before and what the class printed:
  // an error like that one is left behind by an earlier test.
  const wrapped =
    'kotlinx.coroutines.test.UncaughtExceptionsBeforeTest: There were uncaught exceptions before the test started.\n' +
    '\tat kotlinx.coroutines.test.TestScopeImpl.enter(TestScope.kt:231)\n' +
    '\tSuppressed: java.lang.IllegalStateException: the real error <tag> & "quotes" 한글\n' +
    '\t\tat sample.Screen.read(Screen.kt:7)\n' +
    '\tCaused by: java.io.IOException: its cause'
  const compared = 'org.junit.ComparisonFailure: expected:<line one\nline [two]> but was:<line one\nline [2]>\n\tat sample.AScreenTest.flipsTheSwitch(AScreenTest.kt:9)'
  const direct = 'app/build/test-results/testDirectDefaultDebugUnitTest'
  const printed = printFailedTests({
    // By its name this class comes last, by the time it started first: it ran before the class that failed.
    [`${direct}/TEST-sample.ZFirstTest.xml`]: resultFile('sample.ZFirstTest', '2026-12-25T09:21:30.250Z', [['leavesWorkBehind']], { err: 'printed by a class that passed\n' }),
    [`${direct}/TEST-sample.AScreenTest.xml`]: resultFile(
      'sample.AScreenTest',
      '2026-12-25T09:21:31.500Z',
      [['opensTheList', wrapped], ['isLeftOut', null], ['flipsTheSwitch', compared], ['passes']],
      { out: Array.from({ length: 250 }, (_, i) => `line ${i + 1}\n`).join(''), err: 'one line\n' },
    ),
    [`${direct}/TEST-sample.Cut.xml`]: '<?xml version="1.0" encoding="UTF-8"?>\n<testsuite name="sample.Cut" tests="1"',
    // Another task has result files of its own: what ran there did not run before the tests above, nor after them.
    'contracts/build/test-results/test/TEST-sample.ContractTest.xml': resultFile('sample.ContractTest', '2026-12-25T09:20:00.000Z', [['keepsItsShape', 'java.lang.AssertionError: no\n\tat sample.ContractTest.keepsItsShape(ContractTest.kt:3)'], ['passes']]),
  }).split('\n')
  // A file that was cut in the middle is named, and does not keep the others from being read.
  assert.match(printed[0], /^app\/build\/test-results\/testDirectDefaultDebugUnitTest\/TEST-sample\.Cut\.xml could not be read: \S/)
  assert.deepEqual(printed.slice(1), [
    '::group::failed: sample.AScreenTest > opensTheList (ran after sample.ZFirstTest > leavesWorkBehind)',
    ...wrapped.split('\n'),
    '::endgroup::',
    // A test that was left out ran nothing: the one before it is the one that ran.
    '::group::failed: sample.AScreenTest > flipsTheSwitch (ran after sample.AScreenTest > opensTheList)',
    ...compared.split('\n'),
    '::endgroup::',
    '::group::system-out of sample.AScreenTest, the last 200 of 250 lines',
    ...Array.from({ length: 200 }, (_, i) => `line ${i + 51}`),
    '::endgroup::',
    '::group::system-err of sample.AScreenTest',
    'one line',
    '::endgroup::',
    '::group::failed: sample.ContractTest > keepsItsShape (ran first)',
    'java.lang.AssertionError: no',
    '\tat sample.ContractTest.keepsItsShape(ContractTest.kt:3)',
    '::endgroup::',
    '',
  ])

  // When nearly everything fails, the record stays one a person can read: twenty errors, and what a class printed once.
  const play = 'app/build/test-results/testPlayDefaultDebugUnitTest'
  const many = printFailedTests({
    [`${play}/TEST-sample.ManyTest.xml`]: resultFile('sample.ManyTest', '2026-12-25T09:21:30.250Z', Array.from({ length: 23 }, (_, i) => [`fails${i}`, `java.lang.AssertionError: ${i}`]), { err: 'printed once\n' }),
  }).split('\n')
  assert.equal(many.filter((line) => line.startsWith('::group::failed: ')).length, 20)
  assert.equal(many.filter((line) => line === 'printed once').length, 1)
  assert.deepEqual(many.slice(-2), ['3 more failed tests are not printed: the step above names them', ''])

  // Nothing failed, or nothing was written yet: nothing is printed, and the step goes on.
  assert.equal(printFailedTests({ [`${play}/TEST-sample.FineTest.xml`]: resultFile('sample.FineTest', '2026-12-25T09:21:30.250Z', [['passes'], ['isLeftOut', null]], { out: 'said something\n' }) }), '')
  assert.equal(printFailedTests({}), '')
})

test('every file the build downloads is checked against a fingerprint kept in the repository', () => {
  // Gradle checks every file it fetches for a build (libraries, plugins, and the .pom and .module files that say
  // what else to fetch) against the SHA-256 written in gradle/verification-metadata.xml, and stops the build when a
  // file differs or is not written there. A library that was swapped where it is served from, or on the way, does
  // not get into the app unseen (docs/구상.md §8). The Android jar Robolectric runs on is among them, because the
  // build fetches it (the test above). The list is made by tools/update-verification-metadata.sh, never by hand.
  const list = read('../../gradle/verification-metadata.xml')
  // What is checked: the metadata files too. What is let through without a look: only the two kinds of file an IDE
  // fetches to show beside the code (sources and javadoc). No build puts them into an app, and Gradle's guide says
  // to let them through because opening a project stops on them otherwise ('Skipping Javadocs and sources').
  // Signatures are not looked at. This pins what there is: a change of these lines is looked at here first.
  const settings = list.match(/\n {3}<configuration>\n((?: {6,}[^\n]+\n)+) {3}<\/configuration>\n {3}<components>\n/)
  assert.ok(settings, 'the settings stand before the fingerprints')
  assert.deepEqual(settings[1].trimEnd().split('\n').map((line) => line.trim()), [
    '<verify-metadata>true</verify-metadata>',
    '<verify-signatures>false</verify-signatures>',
    '<trusted-artifacts>',
    '<trust file=".*-javadoc[.]jar" regex="true"/>',
    '<trust file=".*-sources[.]jar" regex="true"/>',
    '</trusted-artifacts>',
  ])
  // Every file has one SHA-256 that Gradle wrote, and the list holds no line of another kind: no weaker checksum,
  // no second value that is taken as well ("also-trust"), no module and no key that is trusted as a whole.
  const files = new Map()
  let module = null
  let file = null
  for (const line of list.slice(list.indexOf('   <components>\n')).split('\n').map((each) => each.trim())) {
    const component = /^<component group="([^"]+)" name="([^"]+)" version="([^"]+)">$/.exec(line)
    const artifact = /^<artifact name="([^"]+)">$/.exec(line)
    if (component) {
      module = component.slice(1).join(':')
    } else if (artifact) {
      file = `${module} ${artifact[1]}`
      assert.ok(!files.has(file), `${file} is written once`)
      files.set(file, 0)
    } else if (/^<sha256 value="[0-9a-f]{64}" origin="Generated by Gradle"\/>$/.test(line)) {
      files.set(file, files.get(file) + 1)
    } else {
      assert.ok(['<components>', '</artifact>', '</component>', '</components>', '</verification-metadata>', ''].includes(line), `a line of another kind: ${line}`)
    }
  }
  assert.ok(files.size > 500, 'the list was read')
  for (const [name, checksums] of files) assert.equal(checksums, 1, `${name} has one SHA-256`)
  // aapt2 comes as one jar for each operating system, and a build fetches only its own. The list is made on one
  // computer and has to do for all three: GitHub's checks and F-Droid build on Linux.
  const aapt2 = [...files.keys()].filter((name) => name.startsWith('com.android.tools.build:aapt2:'))
  assert.ok(aapt2.length > 0, 'aapt2 is in the list')
  const version = aapt2[0].split(' ')[0].split(':')[2]
  assert.deepEqual(
    aapt2.map((name) => name.split(' ')[1]).sort(),
    [`aapt2-${version}-linux.jar`, `aapt2-${version}-osx.jar`, `aapt2-${version}-windows.jar`, `aapt2-${version}.pom`],
  )
  // The versions the catalog names are the ones in the list. A version that was changed without making the list
  // again is told here by name, before a build stops on it.
  const catalog = read('../../gradle/libs.versions.toml')
  const versions = Object.fromEntries([...catalog.matchAll(/^(\w+) = "([^"]+)"$/gm)].map((found) => [found[1], found[2]]))
  const modules = new Set([...files.keys()].map((name) => name.split(' ')[0]))
  const again = 'tools/update-verification-metadata.sh makes the list again'
  let named = 0
  for (const [, group, name, ref] of catalog.matchAll(/^[\w-]+ = \{ group = "([^"]+)", name = "([^"]+)", version\.ref = "(\w+)" \}$/gm)) {
    named++
    assert.ok(modules.has(`${group}:${name}:${versions[ref]}`), `${group}:${name}:${versions[ref]} is not in the list (${again})`)
  }
  for (const [, id, ref] of catalog.matchAll(/^[\w-]+ = \{ id = "([^"]+)", version\.ref = "(\w+)" \}$/gm)) {
    named++
    assert.ok(modules.has(`${id}:${id}.gradle.plugin:${versions[ref]}`), `the plugin ${id} ${versions[ref]} is not in the list (${again})`)
  }
  assert.ok(named >= 15, 'the catalog was read')
  // A module is in the list as soon as its .pom is, and its file may still be missing: Gradle wrote a list without
  // the Android jar Robolectric runs on, and said nothing, when Maven Central refused that one file (seen
  // 2026-12-24). It is the biggest file of the build and the first one to be refused, so it is asked for by name.
  const androidAll = versions.robolectricAndroidAll
  assert.ok(
    files.has(`org.robolectric:android-all-instrumented:${androidAll} android-all-instrumented-${androidAll}.jar`),
    `the Android jar the tests run on is not in the list (${again})`,
  )
  // Nothing turns the check off or makes it a warning: not the properties of the build, not a workflow, not a tool.
  // The one line that names it in gradle.properties makes a stopped build say which file it was and why. Gradle
  // writes that into a report beside the build otherwise, and nobody can open that report on GitHub.
  const properties = read('../../gradle.properties')
  assert.match(properties, /^org\.gradle\.dependency\.verification\.console=verbose$/m)
  const off = /dependency[.-]verification(?!\.console=verbose$)/m
  assert.ok(!off.test(lines(properties).join('\n')), 'gradle.properties')
  for (const { name, text } of workflows()) assert.ok(!off.test(lines(text).join('\n')), name)
  const tools = new URL('../../tools/', import.meta.url)
  for (const name of readdirSync(tools).filter((each) => each.endsWith('.sh'))) {
    assert.ok(!off.test(lines(readFileSync(new URL(name, tools), 'utf8')).join('\n')), `tools/${name}`)
  }
  // The tool that makes the list starts from a new Gradle folder that remembers nothing, like a computer that builds
  // for the first time. Such a computer reads files that one with a used folder does not: a .pom that another .pom
  // names (seen 2026-12-24 with nine files, docs/이어서-개발하기.md). A list made from a used folder lacks them, and
  // the build then stops on F-Droid, for a new contributor, and in a check whose kept downloads were dropped.
  const tool = read('../../tools/update-verification-metadata.sh')
  assert.match(tool, /^home=\$\(mktemp -d "\$\{TMPDIR:-\/tmp\}\/pickyrelay-gradle-home\.XXXXXX"\)$/m)
  assert.match(tool, /^ {2}GRADLE_USER_HOME="\$home" \.\/gradlew --no-daemon --no-build-cache --no-configuration-cache --write-verification-metadata sha256 "\$@"$/m)
  // The files this computer already fetched are linked into the new folder, the files only: Gradle then asks the
  // source about each one and uses it when the source's SHA-1 is the same. Fetching all of them again is 800MB, and
  // Maven Central refuses a big file for a day once it was asked for too often (seen 2026-12-24).
  assert.match(tool, /^store="caches\/modules-2\/files-2\.1"$/m)
  assert.match(tool, /^ {2}if cp -Rl "\$usual\/\$store" "\$home\/\$store" 2>\/dev\/null; then$/m)
  // First everything a build file names is resolved by a task, so that a file that could not be fetched stops the
  // tool. Gradle resolves all of it by itself when it writes the list, but passes over what it could not fetch
  // without a word, and the list then lacks that fingerprint and looks complete (seen 2026-12-24).
  assert.match(tool, /^if ! record --quiet --continue --init-script "\$work\/resolve-everything\.init\.gradle\.kts" resolveEverything :build-logic:resolveEverything; then$/m)
  assert.match(tool, /^ {16}throw GradleException\(/m)
  // Then both editions and the bundles are built, every task for real: the two things the Android plugin fetches
  // while it works, aapt2 and lint, are written down only when a task runs. No test is run, so the list can be made
  // while a test fails. One thing at a time: the Kotlin compiler ran out of memory, and neither ended nor failed,
  // when the four compilations ran at once (seen 2026-12-24). Last, the aapt2 of every operating system.
  assert.match(tool, /^if ! record --max-workers=1 --rerun-tasks assemble bundle; then$/m)
  assert.match(tool, /^ {16}\*listOf\("linux", "osx", "windows"\)$/m)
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

/** The boxes of an issue form, in their order: what kind each is, its id, and whether it has to be filled in. */
function formBoxes(text) {
  return text
    .slice(text.indexOf('\nbody:\n'))
    .split('\n  - type: ')
    .slice(1)
    .map((part) => ({
      type: part.slice(0, part.indexOf('\n')),
      id: /^ {4}id: (.+)$/m.exec(part)?.[1],
      choices: [...part.matchAll(/^ {8}- /gm)].length,
      required: [...part.matchAll(/^ +required: (true|false)$/gm)].map((match) => match[1]),
      verbatim: part.includes('render: text'),
    }))
}

/** What each form is for, by the end of its file name, and the label the tools look for. */
const FORM_LABELS = { '1-format-wanted.yml': 'format-wanted', '2-format-contribution.yml': LABELS[0], '3-rule-broken.yml': 'rule-broken' }

/**
 * The languages the forms are in, by what their file names begin with. GitHub shows the forms in the order of their
 * names, so English (the main language of this repository) comes first, and every other language after it.
 */
const FORM_LANGUAGES = {
  '': { public: 'public and hard to delete' },
  'ko-': { public: '모두에게 공개되고 지우기 어렵' },
}

test('the issue forms are the three the plan names, in every language, each with the label the tools look for', () => {
  const files = readdirSync(FORMS).sort()
  const names = Object.keys(FORM_LANGUAGES).flatMap((language) => Object.keys(FORM_LABELS).map((name) => language + name))
  assert.deepEqual(files, [...names, 'config.yml'].sort())
  assert.deepEqual(files.slice(0, 3), Object.keys(FORM_LABELS), 'the English forms are shown first')
  for (const [language, words] of Object.entries(FORM_LANGUAGES)) {
    for (const [name, label] of Object.entries(FORM_LABELS)) {
      const file = language + name
      const text = readFileSync(new URL(file, FORMS), 'utf8')
      const top = formTop(text)
      // GitHub does not show a form without these, or with a name of three characters or fewer.
      assert.ok(typeof top.name === 'string' && top.name.length > 3, file)
      assert.ok(typeof top.description === 'string' && top.description !== '', file)
      assert.ok(typeof top.title === 'string' && top.title.endsWith(': '), file)
      assert.match(text, /\nbody:\n {2}- type: markdown\n/, file)
      assert.deepEqual(top.labels, [label], file)
      // One form in another language asks the same questions: the same boxes, in the same order.
      const boxes = formBoxes(text)
      assert.deepEqual(boxes, formBoxes(readFileSync(new URL(name, FORMS), 'utf8')), file)
      // What people write into a box for a message is shown as it is, never read as markup.
      const samples = boxes.filter((box) => box.id === 'sample')
      assert.ok(samples.every((box) => box.type === 'textarea' && box.verbatim), file)
      // "Format wanted" asks for no message at all. The other two do, and say that what is written is public.
      assert.equal(samples.length, label === 'format-wanted' ? 0 : 1, file)
      if (samples.length > 0) assert.ok(text.includes(words.public), file)
      // A form is in one language: no Korean in the forms of another one.
      if (language !== 'ko-') assert.ok(!/[\uac00-\ud7a3]/.test(text), file)
    }
  }
})

test('the README tells to make every label that is used', () => {
  const readme = read('../README.md')
  const table = readme.slice(readme.indexOf('### 1. 저장소에 이름표 만들기'), readme.indexOf('### 2.'))
  const told = [...table.matchAll(/^\| `([a-z-]+)` \|/gm)].map((m) => m[1]).sort()
  assert.deepEqual(told, [...LABELS, REMOVE_LABEL, 'format-wanted', 'rule-broken'].sort())
})
