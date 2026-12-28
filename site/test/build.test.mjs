// The site: which files it serves, that its pages say what the repository says, that a recipe list is served only
// when the app would take it, and that nothing a stranger wrote can become markup on a page.
import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { cpSync, existsSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, statSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { dirname, join } from 'node:path'
import { test } from 'node:test'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { issueBody } from '../../relay/src/contribution.mjs'
import { page, readRecipes } from '../../tools/status-table/status-table.mjs'
import { LIST_PATH, STATUS_PATH, accepts, blocksOf, build, htmlOf, siteUrl } from '../build.mjs'

const ROOT = new URL('../../', import.meta.url)
const TOOL = fileURLToPath(new URL('../build.mjs', import.meta.url))
const read = (path) => readFileSync(new URL(path, ROOT), 'utf8')
const brand = JSON.parse(read('brands/default/brand.json'))
const vectors = JSON.parse(read('contracts/list/signature-vectors.json'))
const ISSUES = 'https://example.test/issues'

/** A folder of its own for one test, gone afterwards. */
function inFolder(run) {
  const dir = mkdtempSync(join(tmpdir(), 'pickyrelay-site-'))
  try {
    return run(dir)
  } finally {
    rmSync(dir, { recursive: true, force: true })
  }
}

/** Every tag htmlOf() writes. What is left of a page once they are taken away must hold no tag at all. */
const OWN_TAGS = /<\/?(?:h1|h2|p|strong|code|table|thead|tbody|tr|td|th|div|a)>|<br>|<div class="table">|<th scope="col">|<a href="https:\/\/[a-z.]+\/[a-z/]+\/[1-9][0-9]*">/g
const withoutOwnTags = (html) => html.replace(OWN_TAGS, '')
const unescape = (html) => html.replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"').replace(/&amp;/g, '&')

// ── the status page ──

test('the status page of the repository is written whole: every heading, every table and every name', () => {
  const book = readRecipes()
  const markdown = page(book)
  const blocks = blocksOf(markdown)
  const html = htmlOf(blocks, ISSUES)
  const lines = markdown.split('\n')
  assert.equal(blocks.filter((b) => b.heading === 1).length, 1)
  assert.equal([...html.matchAll(/<h2>/g)].length, lines.filter((l) => l.startsWith('## ')).length)
  const tables = lines.filter((l) => /^\|(---\|)+$/.test(l)).length
  assert.ok(tables >= 2, 'the page has its tables')
  assert.equal([...html.matchAll(/<table>/g)].length, tables)
  // Every line of a table but its head and the line under it is a row.
  assert.equal([...html.matchAll(/<tr><td>/g)].length, lines.filter((l) => l.startsWith('|')).length - 2 * tables)
  for (const recipe of book.recipes) {
    assert.ok(html.includes(`<code>${recipe.id}</code>`), recipe.id)
    for (const source of recipe.sources.push ?? []) assert.ok(html.includes(`<code>${source.app}</code>`), source.app)
    for (const source of recipe.sources.sms ?? []) assert.ok(html.includes(`<code>${source.from}</code>`), source.from)
  }
  // The line that tells people not to edit the file in the repository is not for the page.
  assert.ok(markdown.startsWith('<!--') && !html.includes('<!--') && !html.includes('Generated'))
  assert.ok(!/[<>]/.test(withoutOwnTags(html)), 'no tag but the ones the page writes')
})

const rule = (id, institution, via, readiness) => ({ id, institution, via, readiness })
/** Recipes whose own names try to be markup. */
const book = {
  version: 7,
  published: '2027-01-02',
  recipes: [
    {
      id: 'xx.bank',
      version: 3,
      name: { ko: '은행 | 거래 <img src=x onerror=alert(1)>', en: 'Bank *transactions* & [more](https://example.com) #5' },
      category: 'transactions',
      country: ['KR'],
      output: 'transaction.v1',
      readiness: 'parsed',
      institutions: [{ id: 'one', name: { ko: '하나<b>', en: 'One `x` \\ ~y~ _z_' } }],
      sources: {
        sms: [{ from: '1588-2100', institution: 'one' }],
        push: [{ app: 'com.example.shop', label: 'Shop `x` </td><script>alert(2)</script>', institution: 'one', readiness: 'raw' }],
      },
      parse: [rule('one-1', 'one', ['sms'], 'parsed')],
    },
  ],
}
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
const issue = (number, body, labels = ['contribution'], more = {}) => ({ number, title: 'title ' + number, body, labels: labels.map((name) => ({ name })), ...more })

/** Titles a stranger could give an issue, each short enough to be shown whole. */
const TITLES = [
  'Bank <script>alert(1)</script>',
  '</code></td></tr></table><script src=https://example.com/x.js></script>',
  '"><img src=x onerror=alert(1)>',
  'a | b || c \\| d \\\\| e',
  'ends with a backslash \\',
  '** strong ** and **more',
  '[link](javascript:alert(1)) ![picture](https://example.com/p.png)',
  '&lt;b&gt; &amp;amp; &#60;i&#62; &quot;',
  '<!-- a comment --> <![CDATA[x]]>',
  'see #12 and #7',
  '# a heading',
  '| a | row |',
  '---',
  "it's `quoted`",
]
/** What the status tool shows of a title (its code()): backticks become apostrophes. */
const shown = (title) => title.replace(/`/g, "'")

test('what a stranger wrote stays characters: no tag, no link and no script comes of it', () => {
  const issues = [
    // (A name with a backtick is not a contribution the app could have written: the status tool sets it aside.)
    issue(11, issueBody(contribution({ label: '<b onmouseover=alert(1)>Shop</b> | x \\| y' }), false)),
    issue(12, issueBody(contribution({ app: 'com.example.new', label: '</code><script>alert(3)</script>' }), false)),
    issue(33, 'by hand'),
    ...TITLES.map((title, i) => issue(100 + i, 'x', [i % 2 ? 'format-wanted' : 'rule-broken'], { title })),
  ]
  const html = htmlOf(blocksOf(page(book, issues)), ISSUES)
  const left = withoutOwnTags(html)
  assert.ok(!/[<>]/.test(left), 'no tag but the ones the page writes: ' + left.match(/.{0,40}[<>].{0,40}/)?.[0])
  assert.ok(!/<a (?!href="https:\/\/example\.test\/issues\/[1-9][0-9]*">)/.test(html), 'every link is one to an issue of the repository')
  // Each title is in the page as the characters it was written with, inside a code span.
  const codes = [...html.matchAll(/<code>([^<]*)<\/code>/g)].map((m) => unescape(m[1]))
  for (const title of TITLES) assert.ok(codes.includes(shown(title)), title)
  assert.ok(codes.includes('<b onmouseover=alert(1)>Shop</b> | x \\| y'))
  assert.ok(codes.includes('</code><script>alert(3)</script>'))
  // The names of the recipe file, with the signs that would have begun markup.
  const text = unescape(left)
  assert.ok(text.includes('은행 | 거래 <img src=x onerror=alert(1)> · Bank *transactions* & [more](https://example.com) #5'))
  assert.ok(text.includes('하나<b> · One `x` \\ ~y~ _z_'))
  assert.ok(text.includes('Shop `x` </td><script>alert(2)</script>'))
})

test('"#12" in the words of the page leads to that issue, and never when a stranger wrote it', () => {
  const issues = [
    issue(11, issueBody(contribution(), false)),
    issue(14, issueBody(contribution(), true)),
    issue(33, 'by hand'),
    issue(40, 'x', ['format-wanted'], { title: 'see #12 and #7' }),
  ]
  const html = htmlOf(blocksOf(page(book, issues)), ISSUES)
  const links = [...html.matchAll(/<a href="([^"]*)">([^<]*)<\/a>/g)].map((m) => `${m[2]} ${m[1]}`)
  // Where two contributions wait, by hand, and the number of the wanted format; its title is left alone.
  for (const n of [11, 14, 33, 40]) assert.ok(links.includes(`#${n} ${ISSUES}/${n}`), `#${n}`)
  assert.ok(links.every((link) => /^#(11|14|33|40) /.test(link)), links.join(', '))
  assert.ok(html.includes('<code>see #12 and #7</code>'))
  // A heading is not a place for links: "#5" in the name of a recipe stays words.
  assert.match(html, /<h2>[^<]*#5<\/h2>/)
  // Without the address of the issues there are no links at all.
  assert.ok(!htmlOf(blocksOf(page(book, issues))).includes('<a '))
})

test('a form of Markdown the page does not read stops the build instead of being guessed at', () => {
  const unread = [
    '- a list',
    '* a list',
    '1. a numbered list',
    '> a quote',
    '### a deeper heading',
    '    an indented line',
    '```',
    '---',
    '<b>raw HTML</b>',
    'words with <b>raw HTML</b>',
    'a [link](https://example.com)',
    '![a picture](https://example.com/p.png)',
    '*emphasis*',
    '_emphasis_',
    '~~struck~~',
    'a `code span that does not end',
    '**strong words that do not end',
    'a backslash before a \\letter',
    'a backslash at the end \\',
    '| a table | without |\n| the line | under its head |',
    '| a | b |\n|---|---|\n| one cell too few |',
    '| a | b |\n|---|---|\n| one | cell | too many |',
    '| **strong | across cells** |\n|---|---|',
    'no bar at the end | of a row |\n|---|---|',
  ]
  for (const text of unread) assert.throws(() => blocksOf('# Title\n\n' + text + '\n'), Error, text)
  // And what it does read.
  assert.deepEqual(blocksOf('# Title\n\nOne line\nand `another \\| one` with **strong** words &amp; a sign \\*\n\n| a | b |\n|---|---|\n|  | `x` |\n'), [
    { heading: 1, pieces: [{ words: 'Title' }] },
    {
      lines: [
        [{ words: 'One line' }],
        [{ words: 'and ' }, { code: 'another | one' }, { words: ' with ' }, { strong: true }, { words: 'strong' }, { strong: false }, { words: ' words & a sign *' }],
      ],
    },
    { head: [[{ words: 'a' }], [{ words: 'b' }]], body: [[[], [{ code: 'x' }]]] },
  ])
})

// ── the signed recipe list ──

test('a file is a recipe list for the site exactly when the app would take it', () => {
  // The values the app's own test reads (contracts/list.md §3).
  let taken = 0
  for (const v of vectors.vectors) {
    const got = accepts(Buffer.from(v.file, 'utf8'), v.keys.map((name) => vectors.publicKeys[name]))
    assert.equal(got !== null, v.accept, v.name)
    if (v.accept) {
      taken++
      assert.equal(got.toString('utf8'), v.list, v.name)
    }
  }
  assert.ok(taken >= 5 && vectors.vectors.length - taken >= 10)
  const good = vectors.vectors[0]
  const keys = [vectors.publicKeys.a]
  assert.ok(accepts(Buffer.from(good.file, 'utf8'), keys))
  // Bigger than an app downloads; a key that is not one; no bytes.
  const padded = Buffer.from(JSON.stringify({ ...JSON.parse(good.file), more: 'x'.repeat(2 * 1024 * 1024) }), 'utf8')
  assert.equal(accepts(padded, keys), null)
  assert.equal(accepts(Buffer.from(good.file, 'utf8'), ['not a key', '']), null)
  assert.equal(accepts(good.file, keys), null, 'the bytes of the file, not its text')
  // Base64 is read strictly: Node alone would skip the sign that does not belong.
  const wrapping = JSON.parse(good.file)
  assert.equal(accepts(Buffer.from(JSON.stringify({ ...wrapping, list: wrapping.list.replace(/^(.)/, '$1\n') }), 'utf8'), keys), null)
})

/** A copy of what the site is made from, with the brand changed by [change] and [files] put under site/static/. */
function repositoryWith(dir, change, files = {}) {
  const root = join(dir, 'repository')
  for (const path of ['README.md', 'brands/default/icon/icon.svg', 'site/site.css']) {
    mkdirSync(dirname(join(root, path)), { recursive: true })
    cpSync(fileURLToPath(new URL(path, ROOT)), join(root, path))
  }
  cpSync(fileURLToPath(new URL('recipes/', ROOT)), join(root, 'recipes'), { recursive: true })
  const changed = structuredClone(brand)
  change(changed)
  writeFileSync(join(root, 'brands/default/brand.json'), JSON.stringify(changed))
  for (const [path, text] of Object.entries(files)) {
    mkdirSync(dirname(join(root, 'site/static', path)), { recursive: true })
    writeFileSync(join(root, 'site/static', path), text)
  }
  return pathToFileURL(root + '/')
}

test('a published list is served byte for byte, and only a list the apps of this brand would take', () => {
  const signedWithA = vectors.vectors.find((v) => v.name === 'signed with the key the app has')
  const changedAfter = vectors.vectors.find((v) => v.name === 'the list was changed after signing')
  assert.ok(signedWithA?.accept === true && changedAfter?.accept === false)
  const withKey = (name) => (b) => (b.recipes.publicKeys = name ? [vectors.publicKeys[name]] : [])
  inFolder((dir) => {
    const out = join(dir, 'out')
    const root = repositoryWith(dir, withKey('a'), { [LIST_PATH]: signedWithA.file, '.DS_Store': 'not served', 'recipes/.hidden/x': 'not served' })
    const written = build({ root, out })
    assert.deepEqual(written, ['icon.svg', 'index.html', LIST_PATH, 'site.css', STATUS_PATH + 'index.html'].sort())
    assert.ok(readFileSync(join(out, LIST_PATH)).equals(Buffer.from(signedWithA.file, 'utf8')))
    assert.ok(!existsSync(join(out, '.DS_Store')) && !existsSync(join(out, 'recipes/.hidden')))
  })
  const refused = [
    ['a key the app does not have', withKey('b'), { [LIST_PATH]: signedWithA.file }, /not a list the app would take/],
    ['no key at all', withKey(null), { [LIST_PATH]: signedWithA.file }, /not a list the app would take/],
    ['changed after signing', withKey('a'), { [LIST_PATH]: changedAfter.file }, /not a list the app would take/],
    ['the bare list', withKey('a'), { [LIST_PATH]: signedWithA.list }, /not a list the app would take/],
    ['a file nobody decided to serve', withKey('a'), { [LIST_PATH]: signedWithA.file, 'hello.html': '<script>alert(1)</script>' }, /nobody decided/],
    ['a list at another address', withKey('a'), { 'recipes/v2/list.json': signedWithA.file }, /nobody decided/],
    ['a source that is not on GitHub', (b) => (b.about.sourceUrl = 'https://example.com/code'), {}, /address of its site is not known/],
  ]
  for (const [name, change, files, why] of refused) {
    inFolder((dir) => {
      const out = join(dir, 'out')
      assert.throws(() => build({ root: repositoryWith(dir, change, files), out }), why, name)
      // A build that stops leaves nothing behind that could be put up.
      assert.ok(!existsSync(out), name)
    })
  }
})

test('the address of the list is the one promised to apps, and brand.json names no other', () => {
  const list = JSON.parse(read('recipes/list.json'))
  // The number in the address is the schema of the list: a list of another shape gets another address, and this
  // one stays for the apps that know it (contracts/list.md §5). When this fails, add the new address; keep the old.
  assert.equal(LIST_PATH, `recipes/v${list.schema}/list.json`)
  assert.equal(siteUrl(brand), 'https://pickyrelay.github.io/pickyrelay/')
  assert.equal(siteUrl(brand) + LIST_PATH, 'https://pickyrelay.github.io/pickyrelay/recipes/v1/list.json')
  // Empty until the maintainer's key exists and a list is published; then exactly this address.
  assert.ok(brand.recipes.listUrl === null || brand.recipes.listUrl === siteUrl(brand) + LIST_PATH, String(brand.recipes.listUrl))
  // An app is not sent to a list that is not there, and a list is not left where no app looks.
  const published = existsSync(new URL('site/static/' + LIST_PATH, ROOT))
  if (brand.recipes.listUrl !== null) assert.ok(published, 'brand.json names the address of a list that was not published')
  if (published) assert.ok(brand.recipes.publicKeys.length > 0, 'a list was published but brand.json has no key to check it with')
  // The command that signs a list puts the file where the site serves it from.
  const sign = read('tools/sign-recipe-list.sh')
  assert.ok(sign.includes(`\npublished="site/static/${LIST_PATH}"\nmkdir -p "$root/site/static/${dirname(LIST_PATH)}"\ncp "$signed" "$root/$published"\n`))
  assert.equal(siteUrl({ about: { sourceUrl: 'https://github.com/Some-One/a.repo_1' } }), 'https://some-one.github.io/a.repo_1/')
  for (const not of [undefined, 'http://github.com/a/b', 'https://github.com/a', 'https://github.com/a/b/', 'https://github.com/a/b/c', 'https://gitlab.com/a/b']) {
    assert.throws(() => siteUrl({ about: { sourceUrl: not } }), /not a repository on GitHub/, String(not))
  }
})

// ── the whole site ──

/** Where the links and pictures of a page lead: [address, …]. */
const leadsTo = (html) => [...html.matchAll(/\s(?:href|src)="([^"]*)"/g)].map((m) => m[1])

test('the site of the repository: its files, its words, and no way out but the links it means', () => {
  inFolder((dir) => {
    const out = join(dir, 'site')
    const written = build({ out, now: new Date('2026-12-24T03:23:45Z') })
    const expected = ['icon.svg', 'index.html', 'site.css', STATUS_PATH + 'index.html']
    if (existsSync(new URL('site/static/' + LIST_PATH, ROOT))) expected.push(LIST_PATH)
    assert.deepEqual(written, expected.sort())
    const files = []
    const walk = (folder, below) => {
      for (const entry of readdirSync(folder, { withFileTypes: true })) {
        if (entry.isDirectory()) walk(join(folder, entry.name), below + entry.name + '/')
        else files.push(below + entry.name)
      }
    }
    walk(out, '')
    assert.deepEqual(files.sort(), written, 'nothing is written that is not told')
    assert.ok(readFileSync(join(out, 'icon.svg')).equals(readFileSync(new URL('brands/default/icon/icon.svg', ROOT))))
    assert.ok(readFileSync(join(out, 'site.css')).equals(readFileSync(new URL('site/site.css', ROOT))))

    const home = readFileSync(join(out, 'index.html'), 'utf8')
    const status = readFileSync(join(out, STATUS_PATH, 'index.html'), 'utf8')
    // The first page says what the top of README.md says, in the same words.
    const [korean, english] = read('README.md').split('\n').slice(2, 4)
    assert.ok(/[가-힣]/.test(korean) && /^[\x20-\x7e]+$/.test(english), 'README.md: the title, an empty line, a Korean line, an English line')
    assert.ok(home.includes(`<p>${korean.replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>')}</p>`))
    assert.ok(home.includes(`<p lang="en">${english}</p>`))
    assert.ok(home.includes(`<h1>${brand.name.default} · ${brand.name.ko}</h1>`))
    // The status page is the status tool's page, and says when it was made.
    assert.ok(status.includes(htmlOf(blocksOf(page(readRecipes())), brand.about.issuesUrl)))
    assert.ok(status.includes('<p class="made">만든 때 · Made: 2026-12-24 03:23 UTC</p>'))

    for (const [path, html] of [['index.html', home], [STATUS_PATH + 'index.html', status]]) {
      assert.ok(html.startsWith('<!doctype html>\n<html lang="ko">\n'), path)
      // The pages run nothing and load nothing from elsewhere; the browser is told to refuse it, too.
      assert.ok(html.includes(`<meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'self'; img-src 'self'; base-uri 'none'; form-action 'none'">`), path)
      assert.ok(!/<script|<iframe|<object|<embed|<form|<style|\sstyle=|\son[a-z]+=|javascript:|@import|url\(/i.test(html), path)
      for (const address of leadsTo(html)) {
        if (address === brand.about.sourceUrl) continue
        // Everything else is a file of the site itself, named from where the page is.
        assert.ok(!/^[a-z][a-z0-9+.-]*:|^\/\//i.test(address), `${path}: ${address}`)
        const target = join(out, dirname(path), address)
        assert.ok(existsSync(target), `${path}: ${address}`)
        if (statSync(target).isDirectory()) assert.ok(existsSync(join(target, 'index.html')), `${path}: ${address}`)
      }
      assert.ok(leadsTo(html).includes(brand.about.sourceUrl), path)
    }
    assert.ok(!/url\(|@import|https?:/i.test(read('site/site.css')), 'the style sheet loads nothing')

    // The site is made in a folder of its own: a folder that holds something is left as it is.
    assert.throws(() => build({ out }), /is not empty/)
    assert.deepEqual(files.sort(), written)
  })
})

test('with the open issues the status page counts what waits, and a title stays characters all the way to the file', () => {
  inFolder((dir) => {
    const out = join(dir, 'site')
    const issuesFile = join(dir, 'issues.json')
    const issues = [
      issue(11, issueBody(contribution({ app: 'com.kakaobank.channel', label: '</code><script>alert(1)</script>' }), false)),
      issue(40, 'x', ['format-wanted'], { title: '"><script src=https://example.com/x.js></script>' }),
    ]
    writeFileSync(issuesFile, JSON.stringify(issues))
    const ran = spawnSync(process.execPath, [TOOL, '--out', out, '--issues', issuesFile], { encoding: 'utf8' })
    assert.equal(ran.status, 0, ran.stderr)
    assert.deepEqual(ran.stdout.trim().split('\n'), build({ out: join(dir, 'again'), issues }))
    const status = readFileSync(join(out, STATUS_PATH, 'index.html'), 'utf8')
    const main = status.slice(status.indexOf('<main>\n') + 7, status.indexOf('\n<p class="made">'))
    assert.equal(main, htmlOf(blocksOf(page(readRecipes(), issues)), brand.about.issuesUrl))
    assert.ok(main.includes('<h2>기다리는 기부 · Contributions waiting</h2>'))
    assert.ok(main.includes(`<a href="${brand.about.issuesUrl}/40">#40</a>`))
    assert.ok(main.includes('<code>&quot;&gt;&lt;script src=https://example.com/x.js&gt;&lt;/script&gt;</code>'))
    assert.ok(main.includes('<code>&lt;/code&gt;&lt;script&gt;alert(1)&lt;/script&gt;</code>'))
    assert.ok(!/<script/i.test(status))
    assert.ok(!/[<>]/.test(withoutOwnTags(main)))
  })
})

test('the command says how it is used, and refuses what it does not know', () => {
  inFolder((dir) => {
    const run = (...args) => spawnSync(process.execPath, [TOOL, ...args], { encoding: 'utf8' })
    for (const args of [[], ['--issues', join(dir, 'issues.json')], ['--out'], ['--out', join(dir, 'a'), '--publish'], [join(dir, 'a')]]) {
      const ran = run(...args)
      assert.equal(ran.status, 2, args.join(' '))
      assert.match(ran.stderr, /^usage: build\.mjs --out <folder> \[--issues <issues\.json>\]\n$/)
      assert.equal(ran.stdout, '')
    }
    writeFileSync(join(dir, 'issues.json'), '{"not":"a list"}')
    const notAList = run('--out', join(dir, 'b'), '--issues', join(dir, 'issues.json'))
    assert.equal(notAList.status, 2)
    assert.match(notAList.stderr, /must hold a list of issues/)
    assert.ok(!existsSync(join(dir, 'a')) && !existsSync(join(dir, 'b')))
  })
})
