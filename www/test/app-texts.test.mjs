// The words inside the phones are the app's own words (docs/화면-글.md). This fails when a word here and the
// table stop agreeing: change the table first, then src/app-texts.mjs.
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { test } from 'node:test'

import { address, filled, filledByPage, fromAndroid, strong, texts } from '../src/app-texts.mjs'
import gb from '../src/countries/gb.mjs'
import kr from '../src/countries/kr.mjs'
import us from '../src/countries/us.mjs'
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

test('no value is left unfilled, but the ones a page fills in itself', () => {
  for (const lang of ['ko', 'en']) {
    for (const [key, text] of Object.entries(texts[lang])) {
      // the sample alert on the line that leaves, and the count and the time of a row of the saved list
      const open = [...text.matchAll(/\{(\w+)\}/g)].map((match) => match[1])
      assert.deepEqual(open.sort(), [...(filledByPage[key] ?? [])].sort(), `"${key}" (${lang})`)
      assert.doesNotMatch(text.replace(/\{\w+\}/g, ''), /[{}]/, `"${key}" (${lang})`)
    }
  }
})

for (const country of [us, gb]) {
  test(`${country.code}: the saved list in the phone is the sample list of its sentences`, () => {
    // the title and the two lines that count apps say the same numbers as the list of the country
    const { saved } = country
    assert.deepEqual(filled.saved_title, { n: saved.total })
    assert.deepEqual(filled.saved_list, { n: saved.apps })
    assert.deepEqual(filled.home_saved_sub, { n: saved.apps })
    // the apps whose notifications are sent are the apps the home screen counts
    assert.equal(saved.rows.filter((row) => row.on).length, filled.common_apps.n)
    // the app of the country's example is one of them
    assert.ok(saved.rows.some((row) => row.on && row.name === country.sender), `${country.sender} is switched on`)
    // most first, as the list says
    const counts = saved.rows.map((row) => row.count)
    assert.deepEqual(counts, [...counts].sort((a, b) => b - a))
    assert.ok(counts.reduce((sum, count) => sum + count, 0) <= saved.total)
  })
}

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

const samples = readFileSync(repo('app/src/main/kotlin/io/github/pickyrelay/fake/Samples.kt'), 'utf8')

// What the app shows before it has read anything follows the country of the phone: the example of each country comes
// with the recipe list (contracts/list.md §2-3), from recipes/<country>/example.json. The list names the countries.
const exampleCountries = JSON.parse(readFileSync(repo('recipes/list.json'), 'utf8')).examples ?? []
const appExample = (country) =>
  exampleCountries.includes(country) ? JSON.parse(readFileSync(repo(`recipes/${country}/example.json`), 'utf8')) : null

test('the address in the phones is the address of the app’s sample screens', () => {
  for (const value of [address.url, address.host]) assert.ok(samples.includes(`"${value}"`), `${value} is not in Samples.kt`)
})

test('South Korea: the sample alert in the phones is the sample alert of the app', () => {
  const { sample } = kr
  const app = appExample('kr')
  assert.equal(app.sample, sample.heroLine, 'the line that leaves on the first screen')
  // the alert as the recipe sorts it: what the preview of 'What will be sent' shows
  assert.equal(app.alert.sorted.direction, 'in')
  assert.deepEqual([app.alert.sorted.amount, app.alert.sorted.counterparty, app.alert.sorted.institution], [sample.amount, sample.name, sample.bank])
})

// The app shows the example of the phone's country (2026-12-27). A country that has a page here has its example in
// the app: the page draws the very screens a phone of that country shows.
test('the United States: the sample alert in the phones is the sample alert of the app', () => {
  const app = appExample('us')
  assert.equal(app.sample, us.sample.heroLine, 'the line that leaves on the first screen')
  // no recipe sorts it: the preview shows the alert as it arrives, under the name of its app
  assert.equal(app.alert.sorted, undefined)
  assert.equal(app.alert.source, us.example.source)
  assert.deepEqual([app.alert.app, app.alert.title, app.alert.text], [us.example.app, us.example.title, us.example.text])
  assert.equal(app.alert.label, us.sender)
})

test('the United Kingdom: the sample alert in the phones is the sample alert of the app', () => {
  const app = appExample('gb')
  assert.equal(app.sample, gb.sample.heroLine, 'the line that leaves on the first screen')
  // no recipe sorts it: the preview shows the alert as it arrives, under the name of its app
  assert.equal(app.alert.sorted, undefined)
  assert.equal(app.alert.source, gb.example.source)
  // the example has no title: whether an Android phone gets one is not known (src/countries/gb.mjs)
  assert.deepEqual([app.alert.app, app.alert.title ?? null, app.alert.text], [gb.example.app, gb.example.title, gb.example.text])
  assert.equal(app.alert.label, gb.sender)
})

// A country that gets a page here before the app has its example is shown the app's own example of no country on
// its phones. Its example is one file, recipes/<country>/example.json, named in recipes/list.json: no new version
// of the app is needed. Until the file is there, the test of that country is marked { todo: … }.

test('what Android writes itself is there for every language', () => {
  assert.deepEqual(Object.keys(fromAndroid).sort(), Object.keys(texts).sort())
  for (const words of Object.values(fromAndroid)) {
    assert.deepEqual(Object.keys(words).sort(), ['midnight', 'noon', 'noonOnHome'])
  }
})

test('a country whose phones write the hours another way says how', () => {
  // The hours under the chart follow the phone's clock (Times.hour in the app): a phone in the United Kingdom is
  // set to 24 hours, so it writes 00:00 where one in the United States writes 12 AM.
  assert.deepEqual(gb.hours, { midnight: '00:00', noon: '12:00', noonOnHome: false })
  for (const country of [us, kr]) assert.equal(country.hours, undefined, `${country.code} writes the hours as its language does`)
  const times = readFileSync(repo('app/src/main/kotlin/io/github/pickyrelay/ui/kit/Times.kt'), 'utf8')
  assert.match(times, /twentyFour -> format\("Hm", at, locale, zone\)/, 'Times.hour no longer writes a 24-hour clock as hours and minutes')
})
