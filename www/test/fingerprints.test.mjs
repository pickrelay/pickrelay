// The fingerprints of the app: long codes that a reader holds against the ones on their own phone. With one letter wrong,
// or one code left out, the real app looks like a fake one. So the codes on the pages are held here against the two
// places of the repository that have them: its README, in every language, and the table of docs/내놓기.md §9.
import assert from 'node:assert/strict'
import { readFileSync, readdirSync } from 'node:fs'
import { test } from 'node:test'

import { answerOf } from '../src/lib/answers.mjs'
import { pages } from '../src/pages.mjs'
import { policyPages } from '../src/policy.mjs'
import { PLAY_APP, PLAY_FINGERPRINTS } from '../src/site.mjs'
import { anchors, inside, named, read, repo, words } from './support/built.mjs'

const { until16, since17 } = PLAY_FINGERPRINTS
const all = [...until16, ...since17]
const codesIn = (text) => text.match(/(?:[0-9A-F]{2}:){31}[0-9A-F]{2}/g) ?? []
const linesOf = (path) => readFileSync(repo(path), 'utf8').split('\n')
// how each README names the phones, and the app the fingerprints belong to
const READMES = {
  'README.md': { until16: 'Android 16 and earlier', since17: 'Android 17 and later', app: `The app from Google Play (\`${PLAY_APP}\`)` },
  'README.ko.md': { until16: '안드로이드 16까지', since17: '안드로이드 17부터', app: `구글 플레이에서 받은 앱(\`${PLAY_APP}\`)` },
}
// the rows of the table: | whose key it is | `the code` |
const table = linesOf('docs/내놓기.md').filter((line) => line.startsWith('|') && codesIn(line).length > 0)

test('every README of the repository is looked at', () => {
  assert.deepEqual(readdirSync(repo('.')).filter((name) => /^README.*\.md$/.test(name)).sort(), Object.keys(READMES).sort())
})

for (const [file, says] of Object.entries(READMES)) {
  test(`the fingerprints on the page are the ones of ${file}, for the same phones`, () => {
    const lines = linesOf(file)
    const said = (phones) => codesIn(lines.find((line) => line.includes(`${phones}:`)) ?? '')
    assert.deepEqual(until16, said(says.until16))
    assert.deepEqual(since17, said(says.since17))
    assert.equal(codesIn(lines.join('\n')).length, all.length, 'and no other')
    assert.ok(lines.some((line) => line.includes(says.app)), `${file} says which app they belong to`)
  })
}

test('the fingerprints on the page are all of Google’s keys, and none of ours', () => {
  const [own, googles] = [true, false].map((mine) => table.filter((line) => line.includes('업로드 키') === mine).flatMap(codesIn))
  assert.deepEqual([...all].sort(), [...googles].sort())
  // Our own key signs what is sent to Google. The app a phone gets from Google Play does not carry it, and the
  // edition it signs for readers is not out yet: a reader who looked for it would find nothing.
  assert.equal(own.length, 1)
  for (const page of [...pages, ...policyPages, { path: '/404.html' }]) assert.ok(!words(read(page.path)).includes(own[0]), page.path)
})

test('a fingerprint is whole', () => {
  assert.equal(all.length, 3)
  assert.equal(new Set(all).size, 3)
  for (const code of all) assert.deepEqual(codesIn(code), [code])
})

for (const page of pages) {
  const html = read(page.path)
  const items = page.faq.items.filter((item) => item.fingerprints)

  if (page.country.onPlay) {
    test(`${page.path}: the app can be installed there, so the page shows its fingerprints`, () => {
      assert.equal(items.length, 1)
      const [block] = [...html.matchAll(/<div class="prints" id="fingerprint">([\s\S]*?)<\/dl>/g)].map((match) => match[1])
      // what a reader sees and copies: the places where a line may break (<wbr>) add nothing
      assert.deepEqual(inside(block, 'code').map((code) => code.replaceAll('<wbr>', '')), [PLAY_APP, ...all])
      const [first, second] = inside(block, 'dt').map(words)
      assert.ok(first.includes('16') && second.includes('17'), 'each group says which phones it is for')
      // the same codes are in what search engines read, and nothing there is missing from the page
      assert.deepEqual(codesIn(answerOf(items[0])), all)
      for (const said of [items[0].a, words(items[0].moreHtml)]) assert.ok(words(html).includes(said), said)
    })
  } else {
    test(`${page.path}: the app cannot be installed there yet, so the page shows no fingerprint`, () => {
      assert.equal(items.length, 0)
      assert.deepEqual(codesIn(words(html)), [])
    })
  }

  test(`${page.path}: the foot of the page leads to the fingerprints where there are any`, () => {
    const there = anchors(html).filter((link) => link.attributes.href.endsWith('#fingerprint'))
    assert.deepEqual(there.map((link) => link.text), page.country.onPlay ? [page.ui.fingerprint] : [])
    assert.equal(named(html, 'div').filter((one) => one.id === 'fingerprint').length, there.length)
  })
}
