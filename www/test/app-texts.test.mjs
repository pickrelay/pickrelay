// The words inside the phones are the app's own words (docs/화면-글.md). This fails when a word here and the
// table stop agreeing: change the table first, then src/app-texts.mjs.
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { test } from 'node:test'

import { filled, fromAndroid, sample, strong, texts } from '../src/app-texts.mjs'
import { came, sent } from '../src/lib/day.mjs'
import { repo } from './support/built.mjs'

// | `key` | 한국어 | English | 참고 |
const table = new Map()
for (const line of readFileSync(repo('docs/화면-글.md'), 'utf8').split('\n')) {
  const cells = line.split('|').map((cell) => cell.trim())
  const key = /^`([a-z0-9_]+)`$/.exec(cells[1] ?? '')
  if (key && cells.length >= 5) table.set(key[1], { ko: cells[2], en: cells[3] })
}

// "1 app / {n} apps": the form for one before the slash, the form for more after it (docs/화면-글.md §1).
const formFor = (text, count) => {
  const forms = text.split(' / ')
  return forms.length === 2 ? forms[count === 1 ? 0 : 1] : text
}

// A sentence of the table with its values put in.
function fill(text, values, lang) {
  const sentence = formFor(text, values.n)
  return sentence.replace(/\{(\w+)\}/g, (whole, name) => {
    const value = values[name]
    if (value === undefined) return whole
    return typeof value === 'object' ? value[lang] : String(value)
  })
}

test('the table of screen texts was read', () => {
  assert.ok(table.size > 400, `only ${table.size} rows found in docs/화면-글.md: has the table changed its shape?`)
})

for (const lang of ['ko', 'en']) {
  test(`${lang}: every word in the phones is the app's word`, () => {
    for (const [key, text] of Object.entries(texts[lang])) {
      const row = table.get(key)
      assert.ok(row, `"${key}" is not a name in docs/화면-글.md`)
      const expected = key in filled ? fill(row[lang], filled[key], lang) : row[lang]
      assert.equal(text, expected, `"${key}" (${lang})`)
    }
  })
}

test('both languages have the same words', () => {
  assert.deepEqual(Object.keys(texts.en).sort(), Object.keys(texts.ko).sort())
})

test('no value is left unfilled', () => {
  for (const lang of ['ko', 'en']) {
    for (const [key, text] of Object.entries(texts[lang])) {
      // {sample} is put in by the page (components/Flow.astro), with the language of the sample marked
      assert.doesNotMatch(text.replace('{sample}', ''), /[{}]/, `"${key}" (${lang})`)
    }
  }
})

test('the numbers in the sentences are the sample day of the home screen', () => {
  assert.deepEqual(filled.home_today, { n: came, sent })
  assert.deepEqual(filled.home_chart, { n: came, sent, kept: came - sent })
  assert.equal(filled.home_sent_today.n, sent)
})

test('the strong words of a sentence come out as HTML, the sent ones in blue', () => {
  assert.equal(strong(texts.ko.home_today, sent), '오늘 온 <b>48건</b> 가운데 <b class="sent">6건</b>만 나갔어요.')
  assert.equal(strong(texts.en.home_today, sent), 'Only <b class="sent">6</b> of today’s <b>48</b> alerts left this phone.')
  // 64 alerts of which 6 were sent: "64" starts with a 6 and is still not the sent one
  assert.equal(strong('Only **6** of today’s **64** alerts', 6), 'Only <b class="sent">6</b> of today’s <b>64</b> alerts')
})

test('the sample data is the sample data of the app', () => {
  const samples = readFileSync(repo('app/src/main/kotlin/io/github/pickyrelay/fake/Samples.kt'), 'utf8')
  const preview = readFileSync(repo('app/src/main/kotlin/io/github/pickyrelay/ui/screens/DestinationParts.kt'), 'utf8')
  for (const value of [sample.heroLine, sample.address, sample.host]) assert.ok(samples.includes(`"${value}"`), `${value} is not in Samples.kt`)
  for (const value of [sample.amount, sample.name, sample.bank]) assert.ok(preview.includes(`"${value}"`), `${value} is not in DestinationParts.kt`)
})

test('what Android writes itself is there for every language', () => {
  assert.deepEqual(Object.keys(fromAndroid).sort(), Object.keys(texts).sort())
  for (const words of Object.values(fromAndroid)) {
    assert.deepEqual(Object.keys(words).sort(), ['country', 'midnight', 'noon', 'noonOnHome'])
  }
})
