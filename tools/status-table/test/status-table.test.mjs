import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { test } from 'node:test'
import { fileURLToPath } from 'node:url'
import { issueBody, problem } from '../../../relay/src/contribution.mjs'
import { LANGUAGES, fileIn, keptPage, page, readContribution, readRecipes, rowsOf, signOf, stateOf, waiting } from '../status-table.mjs'

const ROOT = new URL('../../../', import.meta.url)
const TOOL = fileURLToPath(new URL('../status-table.mjs', import.meta.url))
const vectors = JSON.parse(readFileSync(new URL('contracts/contribution/vectors.json', ROOT), 'utf8'))

test('the pages kept in the repository are the ones the recipes give now, one in every language', () => {
  const kept = LANGUAGES.map((language) => fileIn(language, 'STATUS'))
  assert.deepEqual(kept, ['STATUS.md', 'STATUS.ko.md'])
  assert.deepEqual(readdirSync(new URL('recipes/', ROOT)).filter((name) => name.startsWith('STATUS')).sort(), [...kept].sort())
  for (const language of LANGUAGES) {
    // When this fails, a recipe changed: node tools/status-table/status-table.mjs --write
    const text = readFileSync(new URL(`recipes/${fileIn(language, 'STATUS')}`, ROOT), 'utf8')
    assert.equal(text, keptPage(readRecipes(), language), language)
    // The line under the title leads to the same page in the other languages.
    for (const other of LANGUAGES) assert.equal(text.includes(`](${fileIn(other, 'STATUS')})`), other !== language, `${language} → ${other}`)
  }
})

test('a page is in one language: the same lines in each, and no Korean in the English one', () => {
  const pages = LANGUAGES.map((language) => page(readRecipes(), undefined, language))
  // Every language says the same things in the same order: the same headings, and tables of the same shape.
  const shape = (text) => text.split('\n').map((line) => (line.startsWith('|') ? line.split(' | ').length : /^#*/.exec(line)[0].length))
  for (const text of pages) assert.deepEqual(shape(text), shape(pages[0]))
  assert.ok(!/[\uac00-\ud7a3]/.test(pages[0]), pages[0].match(/.*[\uac00-\ud7a3].*/)?.[0])
  assert.match(pages[1], /[\uac00-\ud7a3]/)
  // An app whose name is in Korean letters is shown by its package name alone in English, and with its name in Korean.
  assert.ok(pages[0].includes('| App notification | `com.wooribank.smart.npib` |'))
  assert.ok(pages[1].includes('| 앱 알림 | 우리WON뱅킹 `com.wooribank.smart.npib` |'))
  assert.ok(pages.every((text) => text.includes('i-ONE Bank `com.ibk.android.ionebank`')))
})

test('every source of every recipe of the repository has its line', () => {
  const book = readRecipes()
  const text = page(book)
  for (const recipe of book.recipes) {
    assert.ok(text.includes('`' + recipe.id + '`'), recipe.id)
    for (const source of recipe.sources.push ?? []) assert.ok(text.includes('`' + source.app + '`'), source.app)
    for (const source of recipe.sources.sms ?? []) assert.ok(text.includes('`' + source.from + '`'), source.from)
    assert.equal(rowsOf(recipe).length, (recipe.sources.push ?? []).length + (recipe.sources.sms ?? []).length)
  }
  assert.ok(text.endsWith('\n') && !text.endsWith('\n\n'))
})

const rule = (id, institution, via, readiness) => ({ id, institution, via, readiness })
const bank = {
  id: 'xx.bank',
  output: 'transaction.v1',
  readiness: 'parsed',
  institutions: [{ id: 'one' }, { id: 'one-local', sameAs: 'one' }, { id: 'two' }, { id: 'three' }],
  parse: [
    rule('one-1', 'one', ['sms', 'push'], 'parsed'),
    rule('two-1', 'two', ['sms'], 'draft'),
    rule('two-2', 'two', ['sms'], 'draft'),
    rule('three-1', 'three', ['push'], 'draft'),
    rule('three-2', 'three', ['push'], 'parsed'),
  ],
}

test('a source has a rule when a confirmed rule reads it, a draft when only drafts do, and its format is wanted otherwise', () => {
  const state = (channel, source, recipe = bank) => {
    const { state, rules } = stateOf(recipe, channel, source)
    return state + ':' + rules.map((r) => r.id).join(',')
  }
  assert.equal(state('sms', { institution: 'one' }), 'parsed:one-1')
  assert.equal(state('push', { institution: 'one' }), 'parsed:one-1')
  // A bank that is read like another one (sameAs) has that bank's rules.
  assert.equal(state('push', { institution: 'one-local' }), 'parsed:one-1')
  assert.equal(state('sms', { institution: 'two' }), 'draft:two-1,two-2')
  // No rule for this way of this bank: what comes is sent as it came.
  assert.equal(state('push', { institution: 'two' }), 'wanted:')
  assert.equal(state('sms', { institution: 'three' }), 'wanted:')
  // One confirmed rule among drafts is enough.
  assert.equal(state('push', { institution: 'three' }), 'parsed:three-1,three-2')
  // The source says that it is sent as received: no rule is tried, whatever rules there are.
  assert.equal(state('sms', { institution: 'one', readiness: 'raw' }), 'wanted:')
  // A source says nothing: the recipe's own word counts.
  assert.equal(state('sms', { institution: 'one' }, { ...bank, readiness: 'raw' }), 'wanted:')
  assert.equal(state('sms', { institution: 'one', readiness: 'parsed' }, { ...bank, readiness: 'raw' }), 'parsed:one-1')
  assert.equal(state('sms', { institution: 'one' }, { ...bank, output: 'raw.v1' }), 'wanted:')
  // A rule for no bank in particular reads every source of its way.
  const any = { id: 'xx.any', output: 'transaction.v1', readiness: 'parsed', parse: [rule('any-1', undefined, ['push'], 'parsed')] }
  assert.equal(state('push', {}, any), 'parsed:any-1')
  assert.equal(state('sms', {}, any), 'wanted:')
  // Without the list of banks, the names are compared as they are written.
  assert.equal(state('sms', { institution: 'one-local' }, { ...bank, institutions: undefined }), 'wanted:')
  // A messenger is sent as it came and no format is wanted — but a rule, should it ever have one, counts as a rule.
  assert.equal(state('push', {}, { id: 'xx.chat', category: 'messages', output: 'raw.v1', readiness: 'raw', parse: [] }), 'chat:')
  assert.equal(state('push', {}, { ...any, category: 'messages' }), 'parsed:any-1')
  assert.equal(state('sms', {}, { ...any, category: 'messages' }), 'chat:')
})

test('the sign of a place: a rule, samples only, format wanted, messenger', () => {
  assert.equal(signOf('parsed'), '✅')
  assert.equal(signOf('parsed', 5), '✅')
  assert.equal(signOf('draft'), '🟡')
  assert.equal(signOf('wanted'), '❌')
  // Contributed formats wait: there is something to write the rule from.
  assert.equal(signOf('wanted', 1), '🟡')
  assert.equal(signOf('chat'), '💬')
  assert.equal(signOf('chat', 3), '💬')
})

test('the lines go bank by bank, texts before apps', () => {
  const recipe = {
    ...bank,
    sources: {
      sms: [{ from: '200', institution: 'two' }, { from: '100', institution: 'one' }],
      push: [{ app: 'com.example.two', institution: 'two' }, { app: 'com.example.one', institution: 'one' }, { app: 'com.example.none' }],
    },
  }
  assert.deepEqual(
    rowsOf(recipe).map((row) => row.source.from ?? row.source.app),
    ['100', 'com.example.one', '200', 'com.example.two', 'com.example.none'],
  )
})

const withoutNullTitles = (c) => ({ ...c, samples: c.samples.map((s) => (s.title == null ? { text: s.text } : s)) })

test('an issue the app or the relay wrote is read back word for word', () => {
  let named = 0
  for (const v of vectors.valid) {
    const read = readContribution(v.body)
    assert.ok(read, v.name)
    assert.deepEqual(read.contribution, withoutNullTitles(v.contribution), v.name)
    assert.equal(read.named, false, v.name)
    // Saved once in a browser: the line ends of Windows.
    assert.deepEqual(readContribution(v.body.replaceAll('\n', '\r\n'))?.contribution, read.contribution, v.name)
    if (v.bodyNamed) {
      named++
      assert.deepEqual(readContribution(v.bodyNamed), { contribution: read.contribution, named: true }, v.name)
    }
  }
  assert.ok(named > 0)
})

test('an issue that is not word for word a contribution is not read as one', () => {
  const body = vectors.valid[0].body
  assert.ok(readContribution(body))
  for (const [what, changed] of [
    ['nothing', ''],
    ['not a string', null],
    ['a line before the first', 'Hello\n' + body],
    ['a line after the last', body + 'One more line\n'],
    ['no line end at the end', body.trimEnd()],
    ['another kind', body.replace('앱 알림 · app notification', '전화 · call')],
    ['a link where the name of the app stands', body.replace('`NH올원뱅크`', '`[NH](https://example.com/x)`')],
    ['words outside the block', body.replace('### 예시 1', 'Call me\n\n### 예시 1')],
    ['a package name that is none', body.replace('`com.nonghyup.nhallonebank`', '`not a package`')],
    ['a mark that is none', body.replace(/`[0-9a-f]{64}`\n$/, '`abc`\n')],
    ['removed', '<!-- pickyrelay:contribution.v1 removed -->\n' + body.split('\n').slice(1).join('\n')],
    ['a sample without words', body.replace(/\n내용 · Text\n\n```\n[^\n]*\n```\n/, '\n')],
    ['an open block', body.replace(/```\n\n---/, '\n\n---')],
  ]) {
    assert.equal(readContribution(changed), null, what)
  }
  // What the rules refuse is refused here too, even when it is laid out like the app lays it out. (Some of the
  // refused examples are wrong only in what an issue does not show, such as a field too many: laid out, they are
  // the issue of a good contribution, and it is that good one that is read.)
  let refused = 0
  for (const v of vectors.invalid) {
    let made
    try {
      made = issueBody(v.contribution, false)
    } catch {
      continue
    }
    if (typeof made !== 'string') continue
    const read = readContribution(made)
    if (read === null) refused++
    else assert.equal(problem(read.contribution), null, v.name)
  }
  assert.ok(refused > 20, 'most of the refused examples can be laid out as an issue: ' + refused)
})

const contribution = (over) => ({
  type: 'contribution.v1',
  via: 'push',
  app: 'com.example.shop',
  label: 'Example Shop',
  country: 'KR',
  language: 'ko',
  samples: [{ text: '주문 58,214원 ○○○' }],
  removal: '9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08',
  ...over,
})
const text = (from, country = 'KR') => {
  const c = contribution({ via: 'sms', from, country })
  delete c.app
  delete c.label
  return c
}
const issue = (number, body, labels = ['contribution'], more = {}) => ({ number, title: 'title ' + number, body, labels: labels.map((name) => ({ name })), ...more })

test('the contributions that wait are counted by the place they come from', () => {
  const found = waiting([
    issue(11, issueBody(contribution(), false), ['contribution', 'anonymous']),
    issue(14, issueBody(contribution({ label: 'Example Shop KR' }), true)),
    issue(12, issueBody(contribution({ app: 'com.example.other' }), false)),
    issue(13, issueBody(contribution({ country: 'JP' }), false)),
    issue(20, issueBody(text('15882100'), false)),
    issue(21, issueBody(text('15882100'), true)),
    issue(22, issueBody(text('EXBANK'), false)),
    issue(23, issueBody(text('ExBank'), false)),
    // Not counted: closed, asked to be removed, not labelled, not an issue, by hand.
    issue(30, issueBody(contribution(), false), ['contribution'], { state: 'CLOSED' }),
    issue(31, issueBody(contribution(), false), ['contribution', 'remove-requested']),
    issue(32, issueBody(contribution(), false), []),
    { title: 'no number', body: issueBody(contribution(), false), labels: [{ name: 'contribution' }] },
    issue(33, '### 받은 길 · Channel\n\n앱 알림 · App notification\n'),
    issue(34, issueBody(contribution(), false) + 'edited', ['contribution'], { state: 'OPEN' }),
    issue(40, 'Please read this bank', ['format-wanted']),
    issue(41, issueBody(contribution(), false), ['format-wanted', 'remove-requested']),
    issue(43, 'It stopped reading', ['rule-broken']),
    issue(42, 'It reads the wrong name', ['rule-broken']),
  ])
  const places = [...found.places.values()].map((p) => `${p.channel} ${p.app ?? p.from} ${p.country} ${p.issues.join('+')}`).sort()
  assert.deepEqual(places, [
    'push com.example.other KR 12',
    'push com.example.shop JP 13',
    'push com.example.shop KR 11+14',
    'sms 15882100 KR 20+21',
    'sms EXBANK KR 22+23',
  ])
  assert.deepEqual(found.byHand, [33, 34])
  assert.deepEqual(found.wanted, [{ number: 40, title: 'title 40' }])
  assert.deepEqual(found.broken, [{ number: 42, title: 'title 42' }, { number: 43, title: 'title 43' }])
  assert.deepEqual(waiting('not a list'), { places: new Map(), byHand: [], wanted: [], broken: [] })
})

const book = {
  version: 7,
  published: '2027-01-02',
  recipes: [
    {
      id: 'xx.bank',
      version: 3,
      name: { ko: '은행 | 거래', en: 'Bank *transactions*' },
      category: 'transactions',
      country: ['KR'],
      output: 'transaction.v1',
      readiness: 'parsed',
      institutions: [
        { id: 'one', name: { ko: '하나<b>', en: 'One [x](y)' } },
        { id: 'two', name: { ko: '둘', en: 'Two' } },
      ],
      sources: {
        // A recipe may write a number with a dash; a contribution always has its digits only.
        sms: [{ from: '1588-2100', institution: 'one' }, { from: '1599-0000', institution: 'two' }],
        push: [
          { app: 'com.example.shop', label: 'Shop `x`', institution: 'one', readiness: 'raw' },
          { app: 'com.example.quiet', label: 'Quiet', institution: 'one', readiness: 'raw' },
        ],
      },
      parse: [rule('one-1', 'one', ['sms', 'push'], 'parsed'), rule('two-1', 'two', ['sms'], 'draft')],
    },
    {
      id: 'global.chat',
      version: 1,
      name: { en: 'Chat' },
      category: 'messages',
      country: [],
      output: 'raw.v1',
      readiness: 'raw',
      sources: { push: [{ app: 'com.example.chat', label: 'Chat' }] },
      parse: [],
    },
  ],
}

test('the page tells where contributions wait, what is wanted and what is reported broken', () => {
  const issues = [
    issue(11, issueBody(contribution(), false)),
    issue(14, issueBody(contribution(), true)),
    issue(13, issueBody(contribution({ country: 'JP' }), false)),
    issue(20, issueBody(text('15882100'), false)),
    issue(50, issueBody(contribution({ app: 'com.example.new', label: 'New | <b>App</b> @someone' }), false)),
    issue(51, issueBody(contribution({ app: 'com.example.new', label: 'New App' }), false)),
    issue(54, issueBody(contribution({ app: 'com.example.new', label: 'New App' }), false)),
    issue(52, issueBody(contribution({ app: 'com.example.rare', label: 'Rare' }), false)),
    issue(53, issueBody(contribution({ app: 'com.example.chat', label: 'Chat', country: 'BR' }), false)),
    issue(33, 'by hand'),
    issue(40, 'x', ['format-wanted'], { title: 'Bank `of` <script>alert(1)</script> | [link](https://example.com/a) \n# big' }),
    issue(45, 'x', ['rule-broken'], { title: 'One stopped' }),
  ]
  const lines = page(book, issues).split('\n')
  const line = (start) => lines.filter((l) => l.startsWith(start))
  assert.deepEqual(line('| One'), [
    '| One \\[x\\](y) | Text | `1588-2100` | ✅ | `one-1` | 1 · #20 |',
    // No rule, but formats wait: samples only. The contribution from another country is not this recipe's.
    '| One \\[x\\](y) | App notification | Shop \\`x\\` `com.example.shop` | 🟡 |  | 2 · #11 #14 |',
    // No rule and nothing waits: the format is wanted.
    '| One \\[x\\](y) | App notification | Quiet `com.example.quiet` | ❌ |  |  |',
  ])
  // Only a draft rule: samples only, even with nothing waiting.
  assert.deepEqual(line('| Two'), ['| Two | Text | `1599-0000` | 🟡 | `two-1` (draft) |  |'])
  // A recipe for every country takes them from everywhere; a messenger stays a messenger.
  assert.deepEqual(line('| App notification | Chat'), ['| App notification | Chat `com.example.chat` | 💬 |  | 1 · #53 |'])
  assert.deepEqual(line('## '), ['## Contributions waiting', '## Bank \\*transactions\\*', '## Chat', '## Formats wanted', '## Rules reported broken'])
  const at = lines.indexOf('## Contributions waiting')
  assert.deepEqual(lines.slice(at + 4, at + 14), [
    '| Contributions | Status | Arrives as | Sender or app | Country | Recipe | Issues |',
    '|---|---|---|---|---|---|---|',
    // Places without a rule first, the most contributions first. What an issue says of itself is shown as
    // characters: no bar ends the cell, nothing is markup, nobody is called.
    '| 3 | 🟡 | App notification | `New \\| <b>App</b> @someone` `com.example.new` | KR |  | #50 #51 #54 |',
    '| 2 | 🟡 | App notification | `Example Shop` `com.example.shop` | KR | `xx.bank` | #11 #14 |',
    // An app a recipe reads, but in a country that recipe is not for: no recipe reads it there.
    '| 1 | 🟡 | App notification | `Example Shop` `com.example.shop` | JP |  | #13 |',
    '| 1 | 🟡 | App notification | `Rare` `com.example.rare` | KR |  | #52 |',
    // Then the places that have their rule: what waits there may be a new kind of message, or one already read.
    '| 1 | ✅ | Text | `15882100` | KR | `xx.bank` | #20 |',
    '| 1 | 💬 | App notification | `Chat` `com.example.chat` | BR | `global.chat` | #53 |',
    '',
    'Written or changed by hand, to be read by a person (1): #33',
  ])
  assert.deepEqual(line('| #40'), ["| #40 | `Bank 'of' <script>alert(1)</script> \\| [link](https://example.com/a) # big` |"])
  assert.deepEqual(line('| #45'), ['| #45 | `One stopped` |'])
  assert.ok(lines.includes('Recipe list 7 (2027-01-02) · 2 recipes · ✅ 1 · 🟡 2 · ❌ 1 · 💬 1'))
  assert.ok(!lines.some((l) => l.startsWith('This page is made from the recipes alone')))

  // The same in Korean, with the Korean names. A name a recipe has in one language only is shown in that one.
  const korean = page(book, issues, 'ko').split('\n')
  assert.ok(korean.includes('| 하나&lt;b&gt; | 앱 알림 | Shop \\`x\\` `com.example.shop` | 🟡 |  | 2건 · #11 #14 |'))
  assert.ok(korean.includes('| 둘 | 문자 | `1599-0000` | 🟡 | `two-1` (초안) |  |'))
  assert.deepEqual(korean.filter((l) => l.startsWith('## ')), ['## 기다리는 기부', '## 은행 \\| 거래', '## Chat', '## 구하는 모양', '## 규칙이 깨졌다는 알림'])
  assert.ok(korean.includes('레시피 목록 7판(2027-01-02) · 레시피 2개 · ✅ 1곳 · 🟡 2곳 · ❌ 1곳 · 💬 1곳'))
  assert.ok(korean.includes('양식으로 올렸거나 손으로 고친 기부 1건은 사람이 읽어야 합니다: #33'))
  assert.equal(korean.length, lines.length)
})

test('when a place is read by several lines, the line that sorts it best speaks for it', () => {
  const two = {
    version: 1,
    published: '2027-01-02',
    recipes: [
      {
        ...book.recipes[1],
        sources: { push: [{ app: 'com.example.shop', label: 'Shop' }] },
      },
      {
        ...book.recipes[0],
        sources: { push: [{ app: 'com.example.shop', label: 'Shop', institution: 'one', readiness: 'raw' }, { app: 'com.example.shop', label: 'Shop', institution: 'one' }] },
      },
    ],
  }
  const lines = page(two, [issue(11, issueBody(contribution(), false))]).split('\n')
  assert.ok(lines.includes('| 1 | ✅ | App notification | `Example Shop` `com.example.shop` | KR | `xx.bank` | #11 |'), lines.join('\n'))
})

test('without the issues the page tells only what the recipes tell, and with none it says so', () => {
  const alone = page(book)
  assert.ok(!alone.includes('Waiting') && !alone.includes('Formats wanted') && !alone.includes('Contributions waiting'))
  assert.ok(alone.includes('This page is made from the recipes alone.'))
  // Nothing is known of what waits: a place without a rule is a place whose format is wanted.
  assert.ok(alone.includes('| One \\[x\\](y) | App notification | Shop \\`x\\` `com.example.shop` | ❌ |  |'))
  assert.ok(alone.split('\n').includes('2 recipes · ✅ 1 · 🟡 1 · ❌ 2 · 💬 1'))
  // Publishing a list (a new number, a new day, the states of contributions) does not change the kept page.
  assert.equal(page({ ...book, version: 99, published: '2031-05-06', contributions: { 128: { state: 'making' } } }), alone)
  const none = page(book, [])
  assert.ok(none.includes('| Waiting |'))
  assert.equal(none.split('\n').filter((l) => l === 'None.').length, 3)
  // Many issues of one place: the first ten are named.
  const many = page(book, Array.from({ length: 12 }, (_, i) => issue(100 + i, issueBody(contribution(), false))))
  assert.ok(many.includes('| 12 · #100 #101 #102 #103 #104 #105 #106 #107 #108 #109 … |'))
})

test('the command writes the page, reads an issues file, and refuses what it does not know', () => {
  const dir = mkdtempSync(join(tmpdir(), 'pickyrelay-status-'))
  try {
    const run = (...args) => spawnSync(process.execPath, [TOOL, ...args], { encoding: 'utf8' })
    const printed = run()
    assert.equal(printed.status, 0, printed.stderr)
    assert.equal(printed.stdout, page(readRecipes()))
    assert.equal(run('--lang', 'ko').stdout, page(readRecipes(), undefined, 'ko'))
    const out = join(dir, 'STATUS.md')
    const issues = join(dir, 'issues.json')
    writeFileSync(issues, JSON.stringify([issue(11, issueBody(contribution({ app: 'com.kakao.talk', label: '카카오톡' }), false))]))
    const written = run('--issues', issues, '--out', out)
    assert.equal(written.status, 0, written.stderr)
    assert.equal(written.stdout, '')
    assert.ok(readFileSync(out, 'utf8').includes('| 1 · #11 |'))
    assert.equal(run('--publish').status, 2)
    assert.equal(run('--out').status, 2)
    assert.equal(run('--lang', 'xx').status, 2)
    assert.equal(run('--write', '--issues', issues).status, 2, 'the kept copies are never made with the issues of one day')
    writeFileSync(issues, '{"not":"a list"}')
    assert.equal(run('--issues', issues).status, 2)
  } finally {
    rmSync(dir, { recursive: true, force: true })
  }
})
