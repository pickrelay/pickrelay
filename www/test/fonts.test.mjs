// The font files hold only the letters the pages use (tools/make-fonts.py). This fails, and names the letters,
// when a page has a letter the files do not: the browser would draw that one letter in another font.
import assert from 'node:assert/strict'
import { existsSync, readFileSync, readdirSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { test } from 'node:test'

import { pages } from '../src/pages.mjs'
import { policyPages } from '../src/policy.mjs'
import { decode, dist, named, read } from './support/built.mjs'

const fonts = (name) => fileURLToPath(new URL(`../src/fonts/${name}`, import.meta.url))
const letters = JSON.parse(readFileSync(fonts('letters.json'), 'utf8'))
const WEIGHTS = [400, 500, 600, 700]
// where the Korean files begin; tools/make-fonts.py and styles/site.css split at the same place
const KOREAN_FROM = 0x3000
const KOREAN_TO = 0xd7ff

const HOW_TO_FIX = 'Make the font files again: npm run fonts (README.md, "글꼴").'
const shown = (list) => list.map((one) => `${one} (U+${one.codePointAt(0).toString(16).toUpperCase().padStart(4, '0')})`).join(' ')

// Every character of a built page: its words and its attribute values (some of those are drawn or read aloud).
function lettersOf(html) {
  return new Set([...decode(html)].filter((one) => one.codePointAt(0) >= 0x20))
}

// every page that is built: the country pages, the pages of the privacy policy, the page for an address without one
const everyPage = [...pages, ...policyPages]

for (const path of [...everyPage.map((page) => page.path), '/404.html']) {
  test(`${path}: every letter is in the font files`, () => {
    const html = read(path)
    const lang = named(html, 'html')[0].lang
    const korean = lang.split('-')[0] === 'ko'
    const all = [...lettersOf(html)]
    if (!korean) {
      // a page that is not in Korean is written with another country's examples: it has no Korean letter to draw
      const strays = all.filter((one) => one.codePointAt(0) >= KOREAN_FROM && one.codePointAt(0) <= KOREAN_TO)
      assert.equal(strays.length, 0, `${shown(strays)} — Korean letters on a page that is not in Korean`)
    }
    const absent = all.filter((one) => !letters.missing.includes(one) && !(korean ? letters.ko : letters.latin).includes(one))
    assert.equal(absent.length, 0, `${shown(absent)} — not in the font files. ${HOW_TO_FIX}`)
  })
}

test('the font of the app can draw every letter of the pages', () => {
  // A letter listed here is on a page but not in IBM Plex Sans KR, so readers see it in a font of their own
  // system. Write it another way, or decide that this is fine and say so in README.md.
  assert.equal(letters.missing, '', `${shown([...letters.missing])} — the font has no drawing for these`)
})

test('there is a file for every weight and every part', () => {
  const expected = WEIGHTS.flatMap((weight) => ['latin', 'ko'].map((part) => `relay-sans-${weight}-${part}.woff2`))
  const found = readdirSync(fonts('')).filter((name) => name.endsWith('.woff2'))
  assert.deepEqual(found.sort(), expected.sort())
  for (const name of expected) {
    // 'wOF2' are the first four bytes of the format the styles name
    assert.equal(readFileSync(fonts(name)).subarray(0, 4).toString('latin1'), 'wOF2', name)
  }
})

test('the built styles point at font files that exist, split where the files are split', () => {
  const sheets = readdirSync(dist('_astro')).filter((name) => name.endsWith('.css'))
  assert.equal(sheets.length, 1, 'one stylesheet for the whole site')
  const css = readFileSync(dist(`_astro/${sheets[0]}`), 'utf8')
  // everything the styles load is a file of this site: the pages' policy refuses anything else (data: included)
  for (const [, address] of css.matchAll(/url\(["']?([^"')]+)["']?\)/g)) {
    assert.match(address, /^\/_astro\//, `the styles load ${address.slice(0, 60)}`)
  }
  assert.doesNotMatch(css, /@import/)
  const faces = css.match(/@font-face\s*{[^}]*}/g) ?? []
  assert.equal(faces.length, WEIGHTS.length * 2)
  for (const face of faces) {
    const file = face.match(/url\(["']?([^"')]+)["']?\)/)[1]
    assert.match(file, /^\/_astro\/relay-sans-\d+-(latin|ko)\.[\w-]+\.woff2$/)
    assert.ok(existsSync(dist(file.slice(1))), `${file} is not in the built site`)
    assert.match(face, /font-display:\s*swap/)
    // "U+0-2FFF" → [0, 0x2fff] (a build may write the numbers shorter)
    const written = /unicode-range:\s*u\+([0-9a-f]+)-([0-9a-f]+)\s*[;}]/i.exec(face)
    const range = written && [parseInt(written[1], 16), parseInt(written[2], 16)]
    if (file.includes('-latin.')) assert.deepEqual(range, [0, KOREAN_FROM - 1], file)
    else assert.doesNotMatch(face, /unicode-range/, `${file}: the Korean family is one file, without a range`)
    // the files are renamed parts of IBM Plex Sans KR; the licence reserves the name "Plex" for the original
    assert.doesNotMatch(face, /plex/i)
  }
})

test('the licence of the font is published with the pages', () => {
  const text = read('/fonts/OFL.txt')
  assert.match(text, /SIL OPEN FONT LICENSE Version 1\.1/)
  assert.match(text, /Relay Sans/)
  assert.match(text, /IBM Plex Sans KR/)
})

test('each page asks for the two fonts of its first screen at once', () => {
  for (const page of everyPage) {
    const asked = named(read(page.path), 'link').filter((link) => link.rel === 'preload')
    const part = page.lang === 'ko' ? 'ko' : 'latin'
    assert.deepEqual(
      asked.map((link) => link.href.replace(/\.[\w-]+\.woff2$/, '.woff2')),
      [`/_astro/relay-sans-700-${part}.woff2`, `/_astro/relay-sans-400-${part}.woff2`],
    )
    for (const link of asked) {
      assert.equal(link.as, 'font')
      assert.equal(link.type, 'font/woff2')
      // without this a browser fetches the file twice
      assert.ok('crossorigin' in link, 'a font preload needs crossorigin')
    }
  }
})
