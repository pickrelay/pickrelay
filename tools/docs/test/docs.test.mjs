// The pages of this repository that people outside read are written in more than one language: English, the main one,
// in NAME.md, and every other language beside it in NAME.<language>.md (CONTRIBUTING.md, "Translate these pages").
// These tests keep the languages of a page together, every link leading somewhere, and the examples of the pages true.
import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { createHash, createHmac } from 'node:crypto'
import { existsSync, readFileSync, readdirSync } from 'node:fs'
import { createRequire } from 'node:module'
import { posix } from 'node:path'
import { test } from 'node:test'
import { runInNewContext } from 'node:vm'
import { issueBody, issueTitle, problem } from '../../../relay/src/contribution.mjs'

const ROOT = new URL('../../../', import.meta.url)
const read = (path) => readFileSync(new URL(path.split('/').map(encodeURIComponent).join('/'), ROOT), 'utf8')
const there = (path) => existsSync(new URL(path.split('/').map(encodeURIComponent).join('/'), ROOT))

/** What each language is called in the line at the top of a page. A page in a new language needs its name here. */
const NAMES = { en: 'English', ko: '한국어' }

/**
 * The one page whose NAME.md is not in English. The app that is out leads to these two files through an address of
 * pickyrelay.com (www/public/_redirects), so they keep their names until that page is put up again.
 */
const KOREAN_FIRST = 'receivers/google-sheets/README.md'

// ---- the pages ------------------------------------------------------------------------------------------------------

/** Folders that are not part of the repository, or that a tool makes. */
const SKIPPED = new Set(['.git', '.claude', '.gradle', '.kotlin', '.idea', '.astro', '.wrangler', '.venv', 'node_modules', '__pycache__', 'build', 'dist', 'dist-test', 'private'])

function markdownFiles(folder = '') {
  return readdirSync(new URL(folder.split('/').map(encodeURIComponent).join('/'), ROOT), { withFileTypes: true }).flatMap((entry) => {
    if (entry.isDirectory()) return SKIPPED.has(entry.name) ? [] : markdownFiles(`${folder}${entry.name}/`)
    return entry.name.endsWith('.md') && entry.name !== 'CLAUDE.local.md' ? [(folder + entry.name).normalize('NFC')] : []
  })
}

const files = markdownFiles()

/** The pages with more than one language: for each NAME.md, its languages in order, English first. */
const pages = new Map()
for (const file of files) {
  const translated = file.match(/^(.+)\.([a-z]{2}(?:-[A-Z]{2})?)\.md$/)
  if (!translated) continue
  const main = `${translated[1]}.md`
  if (main === KOREAN_FIRST) continue
  pages.set(main, [...(pages.get(main) ?? ['en']), translated[2]].sort((a, b) => (a === 'en' ? -1 : b === 'en' ? 1 : a < b ? -1 : 1)))
}
const fileOf = (main, language) => (language === 'en' ? main : main.replace(/\.md$/, `.${language}.md`))

/** A page taken apart: its headings, its code blocks, the number of rows of each table, and the rest of its lines. */
function parts(markdown) {
  const headings = []
  const blocks = []
  const tables = []
  const rest = []
  let open = null
  let rows = 0
  for (const line of markdown.split('\n')) {
    if (open) {
      if (new RegExp(`^\\s*\`{${open.ticks},}\\s*$`).test(line)) {
        blocks.push({ language: open.language, text: open.lines.join('\n'), after: rest.length })
        open = null
      } else open.lines.push(line.startsWith(open.indent) ? line.slice(open.indent.length) : line)
      continue
    }
    const fence = line.match(/^(\s*)(`{3,})([a-z]*)\s*$/)
    if (fence) open = { indent: fence[1], ticks: fence[2].length, language: fence[3], lines: [] }
    if (/^\s*\|/.test(line)) rows++
    else if (rows > 0) {
      tables.push(rows)
      rows = 0
    }
    if (fence) continue
    const heading = line.match(/^(#{1,6})\s+(.+?)\s*$/)
    if (heading) headings.push({ level: heading[1].length, text: heading[2] })
    rest.push(line)
  }
  assert.equal(open, null, 'a code block is not closed')
  if (rows > 0) tables.push(rows)
  return { headings, blocks, tables, rest }
}

/** The text without what is written as code. What a link leads to stays. */
const withoutCode = (text) => text.replace(/(`+)(?!`)[\s\S]*?[^`]\1(?!`)/g, ' ')

// ---- the languages of a page ----------------------------------------------------------------------------------------

test('the pages people outside read are there in English and in Korean', () => {
  for (const main of [
    'README.md', 'CONTRIBUTING.md', 'GOVERNANCE.md', 'SECURITY.md',
    'contracts/README.md', 'contracts/signing.md', 'contracts/list.md', 'contracts/contribution.md', 'contracts/settings.md', 'contracts/recipe/reading.md',
    'recipes/README.md', 'recipes/STATUS.md', 'parsers/README.md', 'parsers/js/README.md', 'parsers/python/README.md',
  ]) assert.ok(pages.get(main)?.includes('ko'), main)
  assert.deepEqual(files.filter((file) => file.endsWith('.en.md')), [KOREAN_FIRST.replace(/\.md$/, '.en.md')])
})

for (const [main, languages] of pages) {
  test(`${main}: every language leads to the others, and has the same parts`, () => {
    assert.ok(files.includes(main), `${main} is missing: a translation stands beside the page in English`)
    const english = parts(read(main))
    for (const language of languages) {
      assert.ok(NAMES[language], `tools/docs/test/docs.test.mjs does not know what "${language}" is called`)
      const file = fileOf(main, language)
      const lines = read(file).split('\n')
      const title = lines.findIndex((line) => line.startsWith('# '))
      // A page a tool makes begins with a line that says so (recipes/STATUS.md).
      assert.ok(title === 0 || (title === 1 && /^<!-- .+ -->$/.test(lines[0])), `${file} begins with its title`)
      const line = languages.map((one) => (one === language ? `**${NAMES[one]}**` : `[${NAMES[one]}](${posix.basename(fileOf(main, one))})`)).join(' · ')
      assert.deepEqual(lines.slice(title + 1, title + 4), ['', line, ''], `${file}: the line of languages below the title`)

      const own = parts(read(file))
      assert.deepEqual(own.headings.map((one) => one.level), english.headings.map((one) => one.level), `${file}: the headings of ${main}, in the same order`)
      assert.deepEqual(own.blocks.map((one) => one.language), english.blocks.map((one) => one.language), `${file}: the code blocks of ${main}`)
      assert.deepEqual(own.tables, english.tables, `${file}: the tables of ${main}, with as many rows`)
      // Code and other pages name a part by its number (contracts/signing.md §2): it is the same in every language.
      const numbers = ({ headings }) => headings.map((one) => one.text.match(/^\d+(?:-\d+)?(?=\. )/)?.[0] ?? null)
      assert.deepEqual(numbers(own), numbers(english), `${file}: the numbers of the parts`)
    }
  })
}

test('a page in English has no Korean and no example from South Korea', () => {
  const recipes = JSON.parse(read('recipes/list.json')).recipes.filter((folder) => folder.startsWith('kr/')).map((folder) => JSON.parse(read(`recipes/${folder}/recipe.json`)))
  assert.ok(recipes.length > 0)
  const korean = recipes.flatMap((recipe) => [recipe.id, ...(recipe.sources.sms ?? []).map((one) => one.from), ...(recipe.sources.push ?? []).map((one) => one.app)])
  for (const main of [...pages.keys(), KOREAN_FIRST.replace(/\.md$/, '.en.md')]) {
    const { rest, blocks } = parts(read(main))
    // The line of languages names each language in its own words. Where a link leads is no word of the page.
    const names = new RegExp(`(?<=\\[)${Object.values(NAMES).join('|')}(?=\\]\\()`, 'g')
    let words = rest.join('\n').replace(names, '').replace(/(?<=\])\([^()\s]+\)/g, '')
    if (main === 'contracts/contribution.md') {
      // The labels of a contribution are in both languages, and they are the format itself (§3).
      words = withoutCode(words)
    } else words += '\n' + blocks.map((one) => one.text).join('\n')
    assert.deepEqual(words.match(/[ᄀ-ᇿ㄰-㆏가-힣]+/g), null, main)
    // What the recipes read today is a fact, and the status table is made of it.
    if (main !== 'recipes/STATUS.md') assert.deepEqual(korean.filter((one) => words.includes(one)), [], `${main}: examples are American ones`)
  }
})

// Bold that ends between a sign and a letter isn't bold on GitHub, and its asterisks show: **(HTML)**으로. Languages that
// put no space there run into it. The bold begins or ends one sign earlier then: **401**(HTML)으로.
test('what is written in bold is bold on GitHub', () => {
  const SIGN = /[!-/:-@[-`{-~\p{P}]/u
  const all = [...pages].flatMap(([main, languages]) => languages.map((one) => fileOf(main, one)))
  for (const file of [...all, KOREAN_FIRST, KOREAN_FIRST.replace(/\.md$/, '.en.md')]) {
    // Code may have asterisks of its own. The marks around it are signs like any other.
    const text = parts(read(file)).rest.join('\n').replace(/(`+)(?!`)[\s\S]*?[^`]\1(?!`)/g, '`code`')
    for (const block of text.split(/\n(?=\s*(?:[-|>#]|\d+\.|$))/)) {
      const marks = [...block.matchAll(/\*\*/g)].map((one) => one.index)
      assert.equal(marks.length % 2, 0, `${file}: bold that never ends: ${block.trim()}`)
      marks.forEach((at, nth) => {
        const [outside, inside] = nth % 2 === 0 ? [block[at - 1] ?? ' ', block[at + 2] ?? ' '] : [block[at + 2] ?? ' ', block[at - 1] ?? ' ']
        assert.ok(!/\s/.test(inside) && (!SIGN.test(inside) || /\s/.test(outside) || SIGN.test(outside)), `${file}: the asterisks show: ${block.slice(Math.max(0, at - 24), at + 12)}`)
      })
    }
  }
})

// ---- links ----------------------------------------------------------------------------------------------------------

/** The name GitHub gives a heading, to be led to. */
const anchorOf = (heading) => heading.replace(/\[([^\]]*)\]\([^)]*\)/g, '$1').trim().toLowerCase().replace(/[^\p{L}\p{N}\p{M}\p{Pc} -]/gu, '').replace(/ /g, '-')

function anchorsOf(file) {
  const seen = new Map()
  return parts(read(file)).headings.map(({ text }) => {
    const anchor = anchorOf(text)
    const count = seen.get(anchor) ?? 0
    seen.set(anchor, count + 1)
    return count === 0 ? anchor : `${anchor}-${count}`
  })
}

test('every link to a file of the repository leads to one, and to a part that is there', () => {
  let looked = 0
  for (const file of files) {
    const text = withoutCode(parts(read(file)).rest.join('\n'))
    const targets = [...text.matchAll(/\]\(([^()\s]+)(?: "[^"]*")?\)|(?:src|href)="([^"]+)"/g)].map((match) => match[1] ?? match[2])
    for (const target of targets) {
      if (/^(?:[a-z][a-z0-9+.-]*:|\/\/)/i.test(target)) continue
      looked++
      const [path, anchor] = target.split('#').map(decodeURIComponent)
      const to = path === '' ? file : posix.normalize(posix.join(posix.dirname(file), path))
      assert.ok(!to.startsWith('..') && there(to), `${file} leads to ${target}, which is not there`)
      if (anchor !== undefined && to.endsWith('.md')) assert.ok(anchorsOf(to).includes(anchor), `${file} leads to ${target}: ${to} has no such heading`)
    }
  }
  assert.ok(looked > 300, `${looked} links were looked at`)
})

test('a page leads to the pages of its own language where they have one', () => {
  for (const [main, languages] of pages) {
    for (const language of languages) {
      const file = fileOf(main, language)
      const text = withoutCode(parts(read(file)).rest.slice(4).join('\n'))
      for (const [, target] of text.matchAll(/\]\(([^()\s#]+)(?:#[^()\s]*)?\)/g)) {
        if (/^[a-z]+:/.test(target)) continue
        const path = posix.normalize(posix.join(posix.dirname(file), target))
        // GitHub shows the README.md of a folder below its files.
        const to = /\.[a-z]+$/.test(path) ? path : posix.join(path, 'README.md')
        const other = [...pages].find(([one, has]) => has.includes(language) && has.some((l) => l !== language && fileOf(one, l) === to))
        assert.equal(other, undefined, `${file} leads to ${target}, which is there in its own language, too`)
        assert.ok(language === 'ko' || to !== KOREAN_FIRST, `${file} leads to ${target}, which is in Korean`)
      }
    }
  }
})

// ---- the examples ---------------------------------------------------------------------------------------------------

/** The part of a page below the heading that [heading] fits, up to the next heading. */
function below(file, heading) {
  const markdown = read(file)
  const start = markdown.search(heading)
  assert.ok(start >= 0, `${file}: ${heading}`)
  const rest = markdown.slice(markdown.indexOf('\n', start) + 1)
  const end = parts(rest).headings[0]
  return end ? rest.slice(0, rest.indexOf(`\n${'#'.repeat(end.level)} ${end.text}`) + 1) : rest
}

/** The key of a transaction, as contracts/recipe/reading.md §7 says. */
function dedupeKey({ institution, accountMask, direction, amount, currency, occurredAt, balance }) {
  const at = new Date(occurredAt).toISOString().replace(/\D/g, '').slice(0, 12)
  const lines = ['transaction.v1', institution, (accountMask ?? '').replace(/[^0-9*]/g, ''), direction, amount, currency, at, balance ?? '']
  return createHash('sha256').update(lines.join('\n'), 'utf8').digest('hex').slice(0, 32)
}

for (const language of pages.get('contracts/signing.md')) {
  const file = fileOf('contracts/signing.md', language)
  const said = below(file, /^### (?:Test values|시험 값)$/m)
  const value = {
    key: said.match(/`([0-9A-Z]{16})`/)?.[1],
    time: said.match(/`([0-9]{10})`/)?.[1],
    body: parts(said).blocks[0].text,
    signature: said.match(/`(v1=[0-9a-f]{64})`/)?.[1],
  }

  test(`${file}: the test value is right, and as long as it says`, () => {
    assert.equal(value.signature, 'v1=' + createHmac('sha256', value.key).update(`${value.time}.${value.body}`, 'utf8').digest('hex'))
    assert.match(said, new RegExp(`\\b${Buffer.byteLength(value.body)} ?(?:bytes|바이트)`))
    // A signature shown anywhere else on the page is a real one, too.
    const known = JSON.parse(read('contracts/signing/vectors.json')).vectors.map((one) => one.signature)
    for (const [shown] of read(file).matchAll(/v1=[0-9a-f]{64}/g)) assert.ok(known.includes(shown), `${file} shows ${shown}, which is not in vectors.json`)
  })

  const { blocks } = parts(read(file))
  const [node, appsScript] = blocks.filter((one) => one.language === 'js')
  const python = blocks.find((one) => one.language === 'python')
  const later = (seconds) => class extends Date { static now() { return (Number(value.time) + seconds) * 1000 } }
  /** Requests a server must take, and ones it must turn away, each with how many seconds later it looks. */
  const cases = [
    [true, value, 0],
    [true, value, 299],
    [true, { ...value, key: value.key.replace(/(.{4})(?=.)/g, '$1 ') }, 0],
    [true, { ...value, signature: `v2=00,${value.signature}` }, 0],
    [false, value, 301],
    [false, value, -301],
    [false, { ...value, key: 'W3HN8BVC5JZPM4XK' }, 0],
    [false, { ...value, body: value.body.replace('"schema":1', '"schema": 1') }, 0],
    [false, { ...value, signature: '' }, 0],
    [false, { ...value, time: '' }, 0],
  ]

  test(`${file}: the code for Node.js takes what the phone sent and nothing else`, () => {
    for (const [right, { key, time, body, signature }, seconds] of cases) {
      const check = runInNewContext(`${node.text}\nisFromMyPhone`, { require: createRequire(import.meta.url), Buffer, Date: later(seconds) })
      assert.equal(check(key, time, Buffer.from(body, 'utf8'), signature), right, JSON.stringify([right, seconds, key, time, signature]))
    }
  })

  test(`${file}: the code for a Google Sheet takes what the phone sent and nothing else`, () => {
    // Apps Script gives bytes as numbers from -128 to 127.
    const Utilities = {
      Charset: { UTF_8: 'utf8' },
      computeHmacSha256Signature: (text, key, charset) => [...createHmac('sha256', Buffer.from(key, charset)).update(text, charset).digest()].map((byte) => (byte > 127 ? byte - 256 : byte)),
    }
    for (const [right, { key, time, body, signature }, seconds] of cases) {
      const check = runInNewContext(`${appsScript.text}\nisFromMyPhone`, { Utilities, Date: later(seconds) })
      const e = { parameter: { pickyrelay_ts: time, pickyrelay_sig: signature }, postData: { contents: body } }
      assert.equal(check(e, key), right, JSON.stringify([right, seconds, key, time, signature]))
    }
  })

  const hasPython = spawnSync('python3', ['--version']).status === 0
  test(`${file}: the code for Python takes what the phone sent and nothing else`, { skip: !hasPython && 'there is no python3 here' }, () => {
    const program = `${python.text}\nimport json, sys\nout = []\nfor key, moment, body, signature, now in json.load(sys.stdin):\n    time.time = lambda: now\n    out.append(is_from_my_phone(key, moment, body.encode("utf-8"), signature))\nprint(json.dumps(out))\n`
    const input = JSON.stringify(cases.map(([, { key, time, body, signature }, seconds]) => [key, time, body, signature, Number(value.time) + seconds]))
    const ran = spawnSync('python3', ['-I', '-c', program], { input, encoding: 'utf8' })
    assert.equal(ran.status, 0, ran.stderr)
    assert.deepEqual(JSON.parse(ran.stdout), cases.map(([right]) => right))
  })
}

for (const language of pages.get('contracts/contribution.md')) {
  const file = fileOf('contracts/contribution.md', language)
  test(`${file}: the example is one the relay takes, and becomes the issue that is shown`, () => {
    const sent = JSON.parse(parts(below(file, /^## 1\. /m)).blocks[0].text)
    assert.equal(problem(sent), null)
    const part = below(file, /^## 3\. /m)
    assert.equal(parts(part).blocks[0].text + '\n', issueBody(sent, false))
    assert.ok(issueTitle(sent).startsWith('모양 기부 · Format: ') && part.includes('`모양 기부 · Format: <'), 'the title, too')
    // What differs in an issue posted with a GitHub name.
    const named = issueBody(sent, true).split('\n').find((line) => !issueBody(sent, false).split('\n').includes(line))
    assert.ok(part.includes(`\`${named.split(': ')[1]}\``), named)
  })
}

for (const language of pages.get('contracts/recipe/reading.md')) {
  const file = fileOf('contracts/recipe/reading.md', language)
  test(`${file}: the key of the example is the one its eight lines give`, () => {
    const part = below(file, /^## 7\. /m)
    const example = parts(part).blocks.map((one) => one.text).find((text) => /^transaction\.v1\n[^<]/.test(text))
    assert.equal(example.split('\n').length, 8)
    const key = part.slice(part.indexOf(example)).match(/`([0-9a-f]{32})`/)[1]
    assert.equal(key, createHash('sha256').update(example, 'utf8').digest('hex').slice(0, 32))
  })
}

for (const language of pages.get('parsers/js/README.md')) {
  const file = fileOf('parsers/js/README.md', language)
  const twin = fileOf('parsers/python/README.md', language)
  test(`${file} and ${twin}: the result they show has the key its fields give`, () => {
    const shown = parts(read(file)).blocks.find((one) => /^\{\n {2}recipe:/.test(one.text)).text
    const { parsed } = runInNewContext(`(${shown})`)
    assert.equal(parsed.dedupeKey, dedupeKey(parsed))
    const python = parts(read(twin)).blocks.find((one) => one.text.startsWith('Parsed(\n')).text
    for (const [name, value] of Object.entries(parsed)) {
      if (typeof value === 'string') assert.ok(python.includes(`"${name}": "${value}"`), `${twin}: ${name}`)
    }
  })
}
