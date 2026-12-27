// The pages as `npm test` builds them (dist-test/, at the address below), and a few ways to read them.
// The pages are plain HTML that this project writes itself, so a few patterns read them; no HTML library is needed.
import { existsSync, readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

// the address tools/astro.mjs gives a test build
export const SITE = 'https://pickyrelay.test'

// a file of the built site, and a file of the repository this site is part of
export const dist = (path) => fileURLToPath(new URL(`../../dist-test/${path}`, import.meta.url))
export const repo = (path) => fileURLToPath(new URL(`../../../${path}`, import.meta.url))

// The file an address inside the site is served from: '/ko/' → ko/index.html, '/og.png' → og.png.
export const fileOf = (path) => {
  const clean = path.replace(/[#?].*$/, '').replace(/^\//, '')
  return dist(clean === '' || clean.endsWith('/') ? `${clean}index.html` : clean)
}

export function read(path) {
  const file = fileOf(path)
  if (!existsSync(file)) throw new Error(`${file} is missing: the tests read a fresh build (npm test makes one)`)
  return readFileSync(file, 'utf8')
}

const NAMED = { amp: '&', lt: '<', gt: '>', quot: '"', apos: "'", nbsp: '\u00a0' }

// '&amp;' → '&', '&#39;' → "'"
export const decode = (text) =>
  text.replace(/&(#x[0-9a-f]+|#\d+|[a-z]+);/gi, (whole, name) => {
    if (name[0] !== '#') return NAMED[name.toLowerCase()] ?? whole
    const code = name[1].toLowerCase() === 'x' ? parseInt(name.slice(2), 16) : parseInt(name.slice(1), 10)
    return String.fromCodePoint(code)
  })

// (a name may have a colon in it: the sitemap's <xhtml:link>)
const START_TAG = /<([a-zA-Z][a-zA-Z0-9:-]*)((?:[^>"']|"[^"]*"|'[^']*')*)>/g
const ATTRIBUTE = /([^\s"'=<>/]+)(?:\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+)))?/g

// Every start tag of a page, in order: { name, attributes }. An attribute without a value is ''.
export function tags(html) {
  const found = []
  for (const [, name, rest] of html.matchAll(START_TAG)) {
    const attributes = {}
    for (const [, key, double, single, bare] of rest.matchAll(ATTRIBUTE)) {
      attributes[key.toLowerCase()] = decode(double ?? single ?? bare ?? '')
    }
    found.push({ name: name.toLowerCase(), attributes })
  }
  return found
}

export const named = (html, name) => tags(html).filter((tag) => tag.name === name).map((tag) => tag.attributes)

// Every link of a page with its words: { attributes, text }.
export const anchors = (html) =>
  [...html.matchAll(/<a\s((?:[^>"']|"[^"]*"|'[^']*')*)>([\s\S]*?)<\/a>/g)].map(([, attributes, text]) => ({
    attributes: tags(`<a ${attributes}>`)[0].attributes,
    text: words(text),
  }))

// What is between <name …> and </name>, for every such element (they are not nested on these pages).
export function inside(html, name) {
  const pattern = new RegExp(`<${name}(?:\\s(?:[^>"']|"[^"]*"|'[^']*')*)?>([\\s\\S]*?)</${name}>`, 'gi')
  return [...html.matchAll(pattern)].map((match) => match[1])
}

// The words of a piece of HTML, the way a reader gets them: no tags, single spaces.
export const words = (html) =>
  decode(html.replace(/<[^>]*>/g, ''))
    .replace(/\s+/g, ' ')
    .trim()

// The data blocks for search engines (application/ld+json), read.
export function data(html) {
  const pattern = /<script type="application\/ld\+json">([\s\S]*?)<\/script>/g
  return [...html.matchAll(pattern)].map((match) => JSON.parse(match[1]))
}

// How wide a line is where it is cut off in search results: a Korean letter takes about two Latin ones.
export const columns = (text) => [...text].reduce((sum, letter) => sum + (letter.codePointAt(0) >= 0x1100 && letter.codePointAt(0) <= 0xd7ff ? 2 : 1), 0)
