// Reads the site where it is served and holds it against the pages built here (dist/). It only reads.
//
//   node tools/check-live.mjs                        the published site: the address in wrangler.toml
//   node tools/check-live.mjs http://localhost:8787  the same build served on this computer by `wrangler dev`
//
// Run it after every deploy, in the folder the deploy was made from. It tells whether
//   - every file is served with the bytes that were built: nothing was added on the way (a script, a changed link)
//   - the headers of public/_headers arrive, also with the page for an address that does not exist
//   - an address that does not exist answers 404 with the 404 page, and /ko is sent on to /ko/
//   - the addresses of public/_redirects are sent on to where that file says, and what they lead to opens
//   - http:// and www. are sent on to the one address (only at the published address)
//   - no cookie is set
//
// Every file is asked for twice: as a plain client asks, and as a browser asks for a page. The host can answer
// the two differently — Cloudflare adds its visit-counting script to a page only when the request says it wants
// a page (Accept: text/html). A check that asks one way only reports "as built" while browsers get more.
import { existsSync, readFileSync, readdirSync } from 'node:fs'
import { join, relative, sep } from 'node:path'
import { fileURLToPath } from 'node:url'

import { address, headerRules, headersFor, redirectRules } from './hosting.mjs'

const dist = fileURLToPath(new URL('../dist/', import.meta.url))
const published = address()
const site = new URL(process.argv[2] ?? published).origin
const live = site === published

let failed = 0
const say = (ok, what, detail = '') => {
  if (!ok) failed += 1
  console.log(`${ok ? 'ok  ' : 'FAIL'}  ${what}${detail ? `: ${detail}` : ''}`)
}
const stop = (why) => {
  console.error(why)
  process.exit(2)
}

if (!existsSync(join(dist, 'sitemap.xml'))) stop(`There is no build in dist/. Build first: PICKYRELAY_SITE_URL=${published} npm run build`)
if (!readFileSync(join(dist, 'sitemap.xml'), 'utf8').includes(`<loc>${published}/</loc>`)) {
  stop(`dist/ was built for another address. Build again: PICKYRELAY_SITE_URL=${published} npm run build`)
}

const rules = headerRules(readFileSync(join(dist, '_headers'), 'utf8'))
const redirects = redirectRules(readFileSync(join(dist, '_redirects'), 'utf8'))
const built = readdirSync(dist, { recursive: true, withFileTypes: true })
  .filter((entry) => entry.isFile())
  .map((entry) => relative(dist, join(entry.parentPath, entry.name)).split(sep).join('/'))
  .sort()
// two files are read by the host and not served, and the 404 page is served at the addresses that do not exist (below)
const READ_BY_THE_HOST = ['_headers', '_redirects']
const files = built.filter((path) => !READ_BY_THE_HOST.includes(path) && path !== '404.html')

// the two ways of asking: what a plain client sends, and what a browser sends when someone opens a page
const PLAIN = { name: 'a plain client', headers: {} }
const BROWSER = {
  name: 'a browser',
  headers: {
    accept: 'text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8',
    'accept-language': 'en-US,en;q=0.9,ko;q=0.8',
    'sec-fetch-dest': 'document',
    'sec-fetch-mode': 'navigate',
    'sec-fetch-site': 'none',
    'upgrade-insecure-requests': '1',
    'user-agent': 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36',
  },
}
const ASKERS = [PLAIN, BROWSER]

const get = (url, asker = PLAIN) => fetch(url, { redirect: 'manual', headers: asker.headers })
const bytes = async (response) => Buffer.from(await response.arrayBuffer())
// the hosts named in what was served and not in what was built: who the added part talks to
function strangers(served, file) {
  const hosts = (buffer) => new Set([...buffer.toString('latin1').matchAll(/https?:\/\/([a-z0-9.-]+)/gi)].map((found) => found[1].toLowerCase()))
  const known = hosts(file)
  return [...hosts(served)].filter((host) => !known.has(host))
}
// what is wrong with the body of an answer that should be the built file, as a list of words
function wrongBody(served, file, what) {
  if (served.equals(file)) return []
  const added = strangers(served, file)
  const size = `${served.length - file.length >= 0 ? '+' : ''}${served.length - file.length} bytes`
  return [`${what} (${size}${added.length > 0 ? `, names ${added.join(' and ')}` : ''})`]
}
// what is wrong with the headers of an answer, as a list of words (empty when nothing is)
function wrongHeaders(response, path) {
  const wrong = []
  for (const [name, value] of Object.entries(headersFor(rules, path))) {
    if (response.headers.get(name) !== value) wrong.push(`${name} is ${JSON.stringify(response.headers.get(name))}`)
  }
  return [...wrong, ...addedHeaders(response)]
}
// the headers of an answer that nobody here asked for, as a list of words
function addedHeaders(response) {
  const wrong = []
  if (response.headers.get('set-cookie') !== null) wrong.push('a cookie is set')
  // either would make a browser fetch something the page did not ask for
  for (const name of ['link', 'speculation-rules', 'refresh']) {
    if (response.headers.get(name) !== null) wrong.push(`${name} is sent`)
  }
  // these make a browser report to the host about the reader's connection (Cloudflare: Network Error Logging)
  for (const name of ['nel', 'report-to', 'reporting-endpoints']) {
    if (response.headers.get(name) !== null) wrong.push(`${name} is sent`)
  }
  return wrong
}
// where an answer sends the reader, as a whole address
const sentTo = (response, from) => (response.headers.get('location') === null ? null : new URL(response.headers.get('location'), from).href)

console.log(`${site}  against  ${dist}\n`)

// 1. every file, byte for byte
let same = 0
const folders = []
for (const path of files) {
  const served = `/${path.endsWith('index.html') ? path.slice(0, -'index.html'.length) : path}`
  if (served !== '/' && served.endsWith('/')) folders.push(served)
  let asBuilt = true
  for (const asker of ASKERS) {
    const response = await get(`${site}${served}`, asker)
    const wrong = wrongHeaders(response, served)
    if (response.status !== 200) wrong.unshift(`answers ${response.status}`)
    else wrong.unshift(...wrongBody(await bytes(response), readFileSync(join(dist, path)), 'is not the file that was built'))
    if (wrong.length === 0) continue
    asBuilt = false
    say(false, `${served} asked as ${asker.name}`, wrong.join(', '))
  }
  if (asBuilt) same += 1
}
say(
  same === files.length,
  `${same} of ${files.length} files are served as they were built, to a plain client and to a browser, with their headers and without a cookie`,
)

// 2. an address that does not exist
for (const missing of [`/no-such-page-${Date.now().toString(36)}/`, `/ko/no-such-page-${Date.now().toString(36)}`]) {
  const wrong = []
  for (const asker of ASKERS) {
    const response = await get(`${site}${missing}`, asker)
    const found = wrongHeaders(response, missing)
    if (response.status !== 404) found.unshift(`answers ${response.status}`)
    else found.unshift(...wrongBody(await bytes(response), readFileSync(join(dist, '404.html')), 'is not the 404 page'))
    if (found.length > 0) wrong.push(`asked as ${asker.name}: ${found.join(', ')}`)
  }
  say(wrong.length === 0, `${missing} answers 404 with the 404 page`, wrong.join('; '))
}
for (const name of READ_BY_THE_HOST) {
  const { status } = await get(`${site}/${name}`)
  say(status === 404, `${name} itself is not served`, status === 404 ? '' : `answers ${status}`)
}

// 3. the address of a page without its last /
for (const folder of folders) {
  const from = `${site}${folder.slice(0, -1)}`
  const response = await get(from)
  const ok = [301, 307, 308].includes(response.status) && sentTo(response, from) === `${site}${folder}`
  say(ok, `${folder.slice(0, -1)} is sent on to ${folder}`, `${response.status} → ${sentTo(response, from)}`)
}

// 4. the addresses that are no pages: sent on to where _redirects says, and something is there
for (const rule of redirects) {
  const from = `${site}${rule.from}`
  const wrong = []
  for (const asker of ASKERS) {
    const response = await get(from, asker)
    const found = addedHeaders(response)
    if (response.status !== rule.status || sentTo(response, from) !== rule.to) found.unshift(`${response.status} → ${sentTo(response, from)}`)
    if (found.length > 0) wrong.push(`asked as ${asker.name}: ${found.join(', ')}`)
  }
  say(wrong.length === 0, `${rule.from} is sent on to ${rule.to}`, wrong.join('; '))
}
for (const place of new Set(redirects.map((rule) => rule.to))) {
  try {
    const { status } = await fetch(place)
    say(status === 200, `${place} opens`, status === 200 ? '' : `answers ${status}`)
  } catch (error) {
    say(false, `${place} opens`, `no answer (${error.cause?.code ?? error.message})`)
  }
}

// 5. the one address: only the published site can tell
if (live) {
  const { host } = new URL(site)
  const plain = `http://${host}/`
  const first = await get(plain)
  say([301, 308].includes(first.status) && sentTo(first, plain) === `${site}/`, `${plain} is sent on to https`, `${first.status} → ${sentTo(first, plain)}`)

  const page = `${folders[0] ?? '/'}?from=www`
  const www = `https://www.${host}${page}`
  try {
    const second = await get(www)
    say(second.status === 301 && sentTo(second, www) === `${site}${page}`, `${www} is sent on to ${site}${page}`, `${second.status} → ${sentTo(second, www)}`)
  } catch (error) {
    say(false, `${www} is sent on to ${site}${page}`, `no answer (${error.cause?.code ?? error.message})`)
  }
} else {
  console.log(`      (http:// and www. are not checked here: only ${published} can tell)`)
}

// 6. for the reader of this report: everything that came with the first page, as a browser gets it
const home = await get(`${site}/`, BROWSER)
console.log(`\nWhat came with ${site}/ (${home.status}), asked as ${BROWSER.name}:`)
for (const [name, value] of [...home.headers].sort()) console.log(`  ${name}: ${value}`)

console.log(failed === 0 ? '\nAll as built.' : `\n${failed} thing(s) are not as built.`)
process.exit(failed === 0 ? 0 : 1)
