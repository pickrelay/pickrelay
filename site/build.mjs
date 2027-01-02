#!/usr/bin/env node
// The site of the project (GitHub Pages): every file it serves is made here, from files of this repository.
//
//   node site/build.mjs --out build/site                        makes the site in that folder
//   node site/build.mjs --out build/site --issues issues.json   the status page also counts the contributions that wait
//
// It reads files only and connects nowhere. The issues file is the one tools/status-table reads, saved with
//   gh issue list --state open --limit 1000 --json number,title,body,labels
//
// What the site serves, below its address (README.md of this folder):
//   index.html             the name of the project and the sentence that says what it is (the top of /README.md)
//   status/index.html      the status table (tools/status-table), written as a web page
//   ko/…                   the same two pages in Korean, and so on for every other language the status tool knows
//   recipes/v1/list.json   the signed recipe list the apps download (contracts/list.md §3), once one is published
//
// The pages run no script and load nothing from another site: no font, no picture, no counter. Opening them tells
// nobody but the place that serves them.

import { createPublicKey, verify } from 'node:crypto'
import { existsSync, mkdirSync, readFileSync, readdirSync, writeFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { LANGUAGES, fileIn, languageName, page as statusPage, readRecipes } from '../tools/status-table/status-table.mjs'

const ROOT = new URL('../', import.meta.url)

/**
 * Where the signed recipe list is served, below the address of the site. This address is written into apps that are
 * already on phones (brand.json: recipes.listUrl), so it never changes: a list of another shape gets another address
 * (contracts/list.md §5), and this one stays for the apps that know it.
 */
export const LIST_PATH = 'recipes/v1/list.json'

/** Where the status table is, below the first page of its language. */
export const STATUS_PATH = 'status/'

/**
 * Where the pages in [language] are: those in the main language at the top of the site, and those in another one in a
 * folder of its own. Links from elsewhere lead to these addresses, so a language that has pages keeps its folder.
 */
export const folderOf = (language) => (language === LANGUAGES[0] ? '' : `${language}/`)

/** The words of the pages that come neither from README.md nor from the status tool. */
const WORDS = { en: { made: 'Made' }, ko: { made: '만든 때' } }

/** The files of site/static/ the site may serve as they are. A file that is not named here stops the build. */
const SERVED = new Set([LIST_PATH])

// ── the address ──

/**
 * Where GitHub Pages serves the site of the repository the brand names as its source: https://<owner>.github.io/<name>/
 *
 * @param brand what brands/default/brand.json holds
 */
export function siteUrl(brand) {
  const found = /^https:\/\/github\.com\/([A-Za-z0-9-]+)\/([A-Za-z0-9._-]+)$/.exec(brand?.about?.sourceUrl ?? '')
  if (!found) throw new Error('brand.json: about.sourceUrl is not a repository on GitHub, so the address of its site is not known')
  return `https://${found[1].toLowerCase()}.github.io/${found[2]}/`
}

// ── reading the Markdown this repository writes ──
//
// The status tool writes its page as Markdown, for GitHub. Here the same page becomes HTML. Only the few forms that
// tool writes are read (a heading, lines of words, a table; inside a line **strong**, `code`, a backslash in front of
// a sign, and &amp; &lt; &gt;). A line of any other form stops the build: the page is never guessed at.
//
// Words of strangers reach this page: the title of an issue, the name an app gave itself. So nothing that is read
// is ever written out as it came. Every piece goes through escape(), and the only tags are the ones written below.

const escape = (text) => String(text).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')

/** The signs the status tool writes a backslash in front of (its plain()). */
const ESCAPED = '\\`*_[]|~'

/**
 * The pieces of one line: { words }, { code }, and { strong: true | false } where strong words begin and end.
 *
 * @param cells when true the line is the row of a table: what comes back is the pieces of each cell, and of what
 *   stands in front of the first bar and after the last one
 */
function read(line, cells = false) {
  const rows = [[]]
  let words = ''
  let strong = false
  const put = (piece) => rows[rows.length - 1].push(piece)
  const flush = () => {
    if (words !== '') put({ words })
    words = ''
  }
  for (let i = 0; i < line.length; ) {
    const ch = line[i]
    if (ch === '`') {
      // The status tool lets no backtick into a code span, so the next one ends it. A bar inside was written \|.
      const end = line.indexOf('`', i + 1)
      if (end < 0) throw new Error(`a code span that does not end: ${line}`)
      flush()
      put({ code: line.slice(i + 1, end).replace(/\\\|/g, '|') })
      i = end + 1
    } else if (ch === '\\') {
      if (i + 1 >= line.length || !ESCAPED.includes(line[i + 1])) throw new Error(`a backslash in front of something else than a sign: ${line}`)
      words += line[i + 1]
      i += 2
    } else if (cells && ch === '|') {
      if (strong) throw new Error(`strong words that do not end in their cell: ${line}`)
      flush()
      rows.push([])
      i++
    } else if (line.startsWith('**', i)) {
      flush()
      strong = !strong
      put({ strong })
      i += 2
    } else if (ch === '&') {
      const named = /^&(amp|lt|gt);/.exec(line.slice(i, i + 5))
      words += named ? { amp: '&', lt: '<', gt: '>' }[named[1]] : '&'
      i += named ? named[0].length : 1
    } else if ('*_[]~<>'.includes(ch)) {
      throw new Error(`a sign this page does not read (${ch}): ${line}`)
    } else {
      words += ch
      i++
    }
  }
  flush()
  if (strong) throw new Error(`strong words that do not end: ${line}`)
  return cells ? rows : rows[0]
}

/** The cells of the row of a table, each without the blanks around it. */
function row(line) {
  const cells = read(line, true)
  const blank = (cell) => cell.every((piece) => 'words' in piece && piece.words.trim() === '')
  // A row begins and ends with a bar: nothing stands in front of the first one or after the last one.
  if (cells.length < 3 || !blank(cells[0]) || !blank(cells[cells.length - 1])) throw new Error(`not the row of a table: ${line}`)
  return cells.slice(1, -1).map((cell) => {
    const out = cell.map((piece) => ({ ...piece }))
    if (out.length > 0 && 'words' in out[0]) out[0].words = out[0].words.trimStart()
    if (out.length > 0 && 'words' in out[out.length - 1]) out[out.length - 1].words = out[out.length - 1].words.trimEnd()
    return out.filter((piece) => !('words' in piece) || piece.words !== '')
  })
}

/** How a line begins when it is Markdown this page does not read: a list, a quote, a rule, a fence, raw HTML, an indent. */
const UNREAD = /^(\s|#|>|[-+*] |[-=_*]{3,}\s*$|\d+[.)] |```|~~~|<)/

/**
 * The blocks of a page the status tool wrote: { heading: 1 | 2, pieces }, { lines: [pieces, …] } for lines of words
 * that stand together, and { head: [cell, …], body: [[cell, …], …] } for a table.
 */
export function blocksOf(markdown) {
  const lines = String(markdown).split('\n')
  const blocks = []
  let i = 0
  while (i < lines.length) {
    const line = lines[i]
    if (line === '') {
      i++
      continue
    }
    const heading = /^(#{1,2}) (\S.*)$/.exec(line)
    if (heading) {
      blocks.push({ heading: heading[1].length, pieces: read(heading[2]) })
      i++
      continue
    }
    if (line.startsWith('|')) {
      const head = row(line)
      if ((lines[i + 1] ?? '') !== '|' + '---|'.repeat(head.length)) throw new Error(`a table without the line under its head: ${line}`)
      i += 2
      const body = []
      while (i < lines.length && lines[i].startsWith('|')) {
        const cells = row(lines[i])
        if (cells.length !== head.length) throw new Error(`a row with ${cells.length} cells in a table of ${head.length}: ${lines[i]}`)
        body.push(cells)
        i++
      }
      blocks.push({ head, body })
      continue
    }
    const together = []
    while (i < lines.length && lines[i] !== '' && !lines[i].startsWith('|') && !/^#{1,2} \S/.test(lines[i])) {
      if (UNREAD.test(lines[i])) throw new Error(`a line this page does not read: ${lines[i]}`)
      together.push(read(lines[i]))
      i++
    }
    blocks.push({ lines: together })
  }
  return blocks
}

/** The characters of pieces, without what marks them. */
const wordsOf = (pieces) => pieces.map((piece) => piece.words ?? piece.code ?? '').join('')

/**
 * Words as HTML. With [issuesUrl], "#12" becomes a link to the issue of that number. Only the page's own words are
 * looked at for that, never what stands in a code span: the words of a stranger are always in one.
 */
function wordsHtml(words, issuesUrl) {
  if (!issuesUrl) return escape(words)
  let out = ''
  let from = 0
  for (const found of words.matchAll(/(?<![0-9A-Za-z#])#([1-9][0-9]{0,8})(?![0-9A-Za-z])/g)) {
    out += escape(words.slice(from, found.index)) + `<a href="${escape(issuesUrl)}/${found[1]}">#${found[1]}</a>`
    from = found.index + found[0].length
  }
  return out + escape(words.slice(from))
}

function piecesHtml(pieces, issuesUrl) {
  return pieces
    .map((piece) => {
      if ('code' in piece) return `<code>${escape(piece.code)}</code>`
      if ('strong' in piece) return piece.strong ? '<strong>' : '</strong>'
      return wordsHtml(piece.words, issuesUrl)
    })
    .join('')
}

/**
 * Blocks as HTML.
 *
 * @param issuesUrl where the issues of the repository are (brand.json: about.issuesUrl), or null for no links
 */
export function htmlOf(blocks, issuesUrl = null) {
  return blocks
    .map((block) => {
      if ('heading' in block) return `<h${block.heading}>${piecesHtml(block.pieces, null)}</h${block.heading}>`
      if ('lines' in block) return `<p>${block.lines.map((pieces) => piecesHtml(pieces, issuesUrl)).join('<br>\n')}</p>`
      const head = block.head.map((cell) => `<th scope="col">${piecesHtml(cell, null)}</th>`).join('')
      const body = block.body.map((cells) => `<tr>${cells.map((cell) => `<td>${piecesHtml(cell, issuesUrl)}</td>`).join('')}</tr>`)
      // The box around a table lets a wide one be moved sideways on a narrow screen.
      return `<div class="table"><table>\n<thead><tr>${head}</tr></thead>\n<tbody>\n${body.join('\n')}\n</tbody>\n</table></div>`
    })
    .join('\n')
}

// ── the signed recipe list ──

/** The same numbers as the app's ListSignature.kt (contracts/list.md §3). */
const MAX_BYTES = 2 * 1024 * 1024
const MAX_SIGNATURES = 8
const PREFIX = Buffer.from('pickyrelay-recipes/1\n', 'ascii')

/** Standard Base64 with its padding and nothing else: Node would quietly skip what is not Base64. */
function decode(base64) {
  if (typeof base64 !== 'string' || !/^(?:[A-Za-z0-9+/]{4})*(?:[A-Za-z0-9+/]{2}==|[A-Za-z0-9+/]{3}=)?$/.test(base64)) return null
  return Buffer.from(base64, 'base64')
}

/** The key of one line of brand.json's recipes.publicKeys, or null when the line is no P-256 key. */
function publicKey(line) {
  const der = decode(String(line).trim())
  if (der === null) return null
  try {
    const key = createPublicKey({ key: der, format: 'der', type: 'spki' })
    return key.asymmetricKeyType === 'ec' && key.asymmetricKeyDetails?.namedCurve === 'prime256v1' ? key : null
  } catch {
    return null
  }
}

/**
 * The bytes of the list inside a downloaded file, when an app built with [publicKeys] would take the file; else null.
 * It is the check the app makes (ListSignature.kt), made here before a file is served: a file no phone would take
 * is not put on the site.
 *
 * @param file the bytes of the file
 * @param publicKeys X.509 SubjectPublicKeyInfo in Base64, one line each
 */
export function accepts(file, publicKeys) {
  if (!Buffer.isBuffer(file) || file.length > MAX_BYTES || !Array.isArray(publicKeys)) return null
  const keys = publicKeys.map(publicKey).filter((key) => key !== null)
  if (keys.length === 0) return null
  let wrapping
  try {
    wrapping = JSON.parse(new TextDecoder('utf-8', { fatal: true }).decode(file))
  } catch {
    return null
  }
  if (wrapping === null || typeof wrapping !== 'object' || Array.isArray(wrapping)) return null
  if (wrapping.schema !== 1 || !Array.isArray(wrapping.signatures)) return null
  const list = decode(wrapping.list)
  if (list === null) return null
  const signed = Buffer.concat([PREFIX, list])
  for (const entry of wrapping.signatures.slice(0, MAX_SIGNATURES)) {
    const signature = decode(entry)
    if (signature === null) continue
    for (const key of keys) {
      try {
        if (verify('sha256', signed, key, signature)) return list
      } catch {
        // A signature that is not one: the next is tried.
      }
    }
  }
  return null
}

/**
 * The files of site/static/ with what they hold, by the address they are served at. A file nobody decided to serve
 * stops the build, and so does a recipe list the apps of this brand would not take.
 */
function served(root, brand) {
  const out = new Map()
  const walk = (folder, below) => {
    if (!existsSync(folder)) return
    for (const entry of readdirSync(folder, { withFileTypes: true }).sort((a, b) => (a.name < b.name ? -1 : 1))) {
      // Names that begin with a dot are never served: the step that uploads the site leaves them out too.
      if (entry.name.startsWith('.')) continue
      const path = below + entry.name
      if (entry.isDirectory()) walk(join(folder, entry.name), path + '/')
      else if (!entry.isFile()) throw new Error(`site/static/${path} is neither a file nor a folder`)
      else if (!SERVED.has(path)) throw new Error(`site/static/${path}: nobody decided that the site serves this file (site/build.mjs: SERVED)`)
      else out.set(path, readFileSync(join(folder, entry.name)))
    }
  }
  walk(fileURLToPath(new URL('site/static/', root)), '')
  const list = out.get(LIST_PATH)
  if (list !== undefined && accepts(list, brand.recipes?.publicKeys ?? []) === null) {
    throw new Error(
      `site/static/${LIST_PATH} is not a list the app would take: no signature in it is by a key of brands/default/brand.json (recipes.publicKeys). ` +
        'It is made by tools/sign-recipe-list.sh and never changed by hand.',
    )
  }
  return out
}

// ── the pages ──

/**
 * The sentence of a README that says what this is. It stands alone in a line, under the title and the line that leads
 * to the other languages.
 */
function intro(readme, file) {
  const [title, languages, what] = readme.split(/\n{2,}/)
  if (!/^# \S[^\n]*$/.test(title) || !/^[^\n]*\*\*[^\n]+\*\*[^\n]*$/.test(languages ?? '') || !languages.includes('](') || !/^\p{L}[^\n]*$/u.test(what ?? '')) {
    throw new Error(`${file} is expected to begin with its title, the line of its languages, and a line that says what this is`)
  }
  return read(what)
}

/** The way from one page to another. A page is named by the folder it is in: '', 'status/', 'ko/', 'ko/status/'. */
const way = (from, to) => '../'.repeat(from.split('/').length - 1) + to || './'

/**
 * A whole page.
 *
 * @param at the folder the page is in
 * @param language the language it is in
 * @param inLanguage gives the folder the same page is in, in another language
 * @param site what every page of this language shares: its name and what its links are called
 */
function shell({ at, language, inLanguage, title, description, site, main }) {
  const others = LANGUAGES.filter((other) => other !== language)
  return `<!doctype html>
<html lang="${language}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'self'; img-src 'self'; base-uri 'none'; form-action 'none'">
<title>${escape(title)}</title>
<meta name="description" content="${escape(description)}">
${LANGUAGES.map((one) => `<link rel="alternate" hreflang="${one}" href="${escape(site.url + inLanguage(one))}">`).join('\n')}
<link rel="alternate" hreflang="x-default" href="${escape(site.url + inLanguage(LANGUAGES[0]))}">
<link rel="icon" href="${way(at, 'icon.svg')}" type="image/svg+xml">
<link rel="stylesheet" href="${way(at, 'site.css')}">
</head>
<body>
<header>
<a class="brand" href="${way(at, folderOf(language))}"><img src="${way(at, 'icon.svg')}" alt="" width="28" height="28">${escape(site.name)}</a>
<nav><a href="${way(at, folderOf(language) + STATUS_PATH)}">${escape(site.statusName)}</a> <a href="${escape(site.sourceUrl)}">GitHub</a>${others
    .map((other) => ` <a href="${way(at, inLanguage(other))}" hreflang="${other}" lang="${other}">${escape(languageName(other))}</a>`)
    .join('')}</nav>
</header>
<main>
${main}
</main>
</body>
</html>
`
}

/**
 * Makes the site.
 *
 * @param root the repository, as a file URL that ends with a slash
 * @param out the folder to make the site in: a new one or an empty one
 * @param issues the open issues, when they were saved (see the top of this file)
 * @param now when the site is made: the status page says so
 * @returns the files that were written, by the address they are served at
 */
export function build({ root = ROOT, out, issues, now = new Date() }) {
  const brand = JSON.parse(readFileSync(new URL('brands/default/brand.json', root), 'utf8'))
  const url = siteUrl(brand)
  const sourceUrl = brand.about.sourceUrl
  const issuesUrl = /^https:\/\/[^\s"<>]+$/.test(brand.about.issuesUrl ?? '') ? brand.about.issuesUrl : null
  const made = now.toISOString().slice(0, 16).replace('T', ' ') + ' UTC'
  const book = readRecipes(root)

  const files = new Map()
  for (const language of LANGUAGES) {
    const words = WORDS[language]
    if (words === undefined) throw new Error(`site/build.mjs has no words in "${language}": add them to WORDS`)
    const status = blocksOf(statusPage(book, issues, language))
    if (status.length < 2 || status[0].heading !== 1 || !('lines' in status[1])) throw new Error('the status page is expected to begin with its title and what it shows')
    const lead = status[1].lines
    const readme = fileIn(language, 'README')
    const what = intro(readFileSync(new URL(readme, root), 'utf8'), readme)
    // The name of the project as it is everywhere, and after it the one it has in this language, when that is another one.
    const own = brand.name[language]
    const name = own === undefined || own === brand.name.default ? brand.name.default : `${brand.name.default} · ${own}`
    const site = { url, name, statusName: wordsOf(status[0].pieces), sourceUrl }

    const home = folderOf(language)
    files.set(
      home + 'index.html',
      shell({
        at: home,
        language,
        inLanguage: folderOf,
        site,
        title: name,
        description: wordsOf(what),
        main: [
          `<h1>${escape(name)}</h1>`,
          `<p>${piecesHtml(what, null)}</p>`,
          `<p class="next"><a href="${STATUS_PATH}">${escape(site.statusName)}</a><br>\n${lead.map((pieces) => piecesHtml(pieces, null)).join('<br>\n')}</p>`,
        ].join('\n'),
      }),
    )
    files.set(
      home + STATUS_PATH + 'index.html',
      shell({
        at: home + STATUS_PATH,
        language,
        inLanguage: (other) => folderOf(other) + STATUS_PATH,
        site,
        title: `${site.statusName} — ${name}`,
        description: lead.map(wordsOf).join(' '),
        main: htmlOf(status, issuesUrl) + `\n<p class="made">${escape(words.made)}: ${escape(made)}</p>`,
      }),
    )
  }
  files.set('site.css', readFileSync(new URL('site/site.css', root)))
  files.set('icon.svg', readFileSync(new URL('brands/default/icon/icon.svg', root)))
  for (const [path, bytes] of served(root, brand)) {
    if (files.has(path)) throw new Error(`two files for ${path}`)
    files.set(path, bytes)
  }

  if (existsSync(out) && readdirSync(out).length > 0) throw new Error(`${out} is not empty: the site is made in a folder of its own`)
  for (const [path, bytes] of files) {
    const file = join(out, ...path.split('/'))
    mkdirSync(dirname(file), { recursive: true })
    writeFileSync(file, bytes)
  }
  return [...files.keys()].sort()
}

// ── the command ──

function main(args) {
  let out = null
  let issuesFile = null
  let known = true
  for (let i = 0; i < args.length; i++) {
    if (args[i] === '--out' && args[i + 1]) out = args[++i]
    else if (args[i] === '--issues' && args[i + 1]) issuesFile = args[++i]
    else known = false
  }
  if (!known || out === null) {
    process.stderr.write('usage: build.mjs --out <folder> [--issues <issues.json>]\n')
    return 2
  }
  const issues = issuesFile === null ? undefined : JSON.parse(readFileSync(issuesFile, 'utf8'))
  if (issues !== undefined && !Array.isArray(issues)) {
    process.stderr.write('the issues file must hold a list of issues\n')
    return 2
  }
  for (const path of build({ out, issues })) process.stdout.write(path + '\n')
  return 0
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) process.exitCode = main(process.argv.slice(2))
