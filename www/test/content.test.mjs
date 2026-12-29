// The words of the pages (src/content/) and what each country brings to its page (src/countries/): every page has
// the same parts, plain fields stay plain, what search results show fits where it is shown, and a page shows
// nothing of another country.
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { test } from 'node:test'

import gb from '../src/countries/gb.mjs'
import kr from '../src/countries/kr.mjs'
import us from '../src/countries/us.mjs'
import { bankTable, dashed, isSorted, sortedIds } from '../src/lib/coverage.mjs'
import { bank, suggestedIn } from '../src/lib/recipes.mjs'
import { fallback, pages } from '../src/pages.mjs'
import { policyPages } from '../src/policy.mjs'
import { PLAY_URL } from '../src/site.mjs'
import { anchors, columns, read, repo, tags, words } from './support/built.mjs'

// Every string of a page with the names that lead to it: ['faq', 'items', 0, 'q'] → 'Does PickyRelay…'
function* strings(value, trail = []) {
  if (typeof value === 'string') yield [trail, value]
  else if (Array.isArray(value)) for (const [index, one] of value.entries()) yield* strings(one, [...trail, index])
  else if (value && typeof value === 'object') for (const [name, one] of Object.entries(value)) yield* strings(one, [...trail, name])
}

// The parts a page is made of.
const PARTS = ['meta', 'ui', 'hero', 'what', 'how', 'control', 'banks', 'dev', 'open', 'faq', 'end', 'notFound']

// Everything of a built page that a reader can meet: its words, and what is read aloud or shown elsewhere
// (the labels of the pictures, the descriptions for search results and shared links).
const shown = (html) =>
  [words(html), ...tags(html).flatMap(({ attributes }) => [attributes.content ?? '', attributes['aria-label'] ?? ''])].join('\n')

for (const page of pages) {
  test(`${page.path} has every part of a page`, () => {
    for (const name of ['path', 'lang', 'hreflang', 'ogLocale', 'appName']) assert.equal(typeof page[name], 'string', name)
    for (const part of PARTS) assert.equal(typeof page[part], 'object', part)
    assert.equal(page.how.steps.length, 3, 'three steps, one for each screen of the app')
    assert.ok(page.what.rows.length >= 4)
    assert.ok(page.banks.rows.length > 0, 'the table of banks')
    assert.ok(page.faq.items.length >= 6)
    assert.match(page.ogLocale, /^[a-z]{2}_[A-Z]{2}$/)
    assert.match(page.image.src, /^\/[\w-]+\.png$/)
  })

  test(`${page.path} is the page of one country`, () => {
    const { country } = page
    assert.match(country.code, /^[A-Z]{2}$/)
    assert.equal(page.ogLocale.slice(3), country.code, 'the locale of the page names its country')
    assert.equal(typeof country.name[page.lang], 'string', 'the name of the country in the language of the page')
    assert.equal(typeof country.sample.heroLine, 'string')
    assert.equal(typeof country.example, 'object')
    assert.equal(typeof country.body, 'object')
    // a country without a recipe shows the list of saved notifications and a list of its own banks instead
    assert.ok(country.recipe || (country.saved && country.sources), 'a recipe, or what is shown without one')
    assert.ok(country.marks.length > 0, 'the words that are only this country’s')
    // the way to every other country's page has words in the language of this page
    for (const other of pages.filter((one) => one !== page)) assert.equal(typeof page.ui.pages[other.path], 'string', other.path)
  })

  test(`${page.path}: only the fields named …Html hold markup`, () => {
    for (const [trail, text] of strings(page)) {
      const name = String(trail.at(-1))
      // read from the recipe files and the country's list, and written out by the components
      if (trail[0] === 'country' || (trail[0] === 'banks' && trail.includes('rows'))) continue
      if (name.endsWith('Html')) {
        assert.doesNotMatch(text, /<script|<style|style=|\son\w+=|javascript:/i, trail.join('.'))
        // only links inside the site or to https, and strong words
        for (const [, tag] of text.matchAll(/<\/?([a-z0-9]+)/gi)) assert.ok(['a', 'b'].includes(tag), `<${tag}> in ${trail.join('.')}`)
        for (const [, href] of text.matchAll(/href="([^"]*)"/g)) assert.match(href, /^(#|\/|https:\/\/)/, trail.join('.'))
      } else if (name !== 'pattern') {
        assert.doesNotMatch(text, /[<>]/, `${trail.join('.')} is shown as written: markup in it would be shown as text`)
      }
    }
  })

  test(`${page.path}: the title and the description fit a search result`, () => {
    // About 70 Latin letters of a title and 160 of a description are shown; a Korean letter takes two.
    const title = columns(page.meta.title)
    const description = columns(page.meta.description)
    assert.ok(title >= 30 && title <= 70, `the title is ${title} wide`)
    assert.ok(description >= 70 && description <= 180, `the description is ${description} wide`)
    assert.ok(page.meta.title.includes(page.appName), 'the title names the app')
    // what a result must say even when its end is cut off
    assert.ok(columns(page.meta.description.split(/(?<=[.!?。])\s/)[0]) <= 160, 'the first sentence of the description is shown whole')
  })

  test(`${page.path} says plainly whether the app can be installed in this country`, () => {
    assert.equal(typeof page.country.onPlay, 'boolean', 'a country says whether the app is open there on Google Play')
    const html = read(page.path)
    const text = words(html)
    assert.ok(text.includes(page.hero.note))
    assert.ok(text.includes(page.end.title.join(' ')))
    const toPlay = anchors(html).filter((link) => link.attributes.href === PLAY_URL).map((link) => link.text)
    if (page.country.onPlay) {
      // the first button and the last one lead there, and nothing on the page still says that it is not out
      assert.deepEqual(toPlay, [page.hero.primary, page.end.primary])
      assert.doesNotMatch(text, /내놓기 전|not released|isn’t released/i)
    } else {
      // Until the app is open in a country, its page may not read as if it could be installed there (README).
      assert.deepEqual(toPlay, [])
      assert.doesNotMatch(text, /Get it on Google Play|Download the app|Install now|지금 설치|내려받기/i)
    }
  })

  test(`${page.path}: questions are questions, and none is asked twice`, () => {
    const asked = page.faq.items.map((item) => item.q)
    assert.equal(new Set(asked).size, asked.length)
    for (const item of page.faq.items) {
      assert.match(item.q, /[?？]$/, item.q)
      assert.ok(item.a.length > 20, item.q)
    }
  })

  test(`${page.path}: the first screen in the phone suggests what the app suggests in that country`, () => {
    const { country } = page
    assert.deepEqual(country.suggested, suggestedIn(country.code))
    assert.ok(country.suggested.length > 0)
    const text = words(read(page.path))
    for (const recipe of country.suggested) assert.ok(text.includes(recipe.name[page.lang]), `${recipe.name[page.lang]} on ${page.path}`)
    assert.ok(text.includes(country.name[page.lang]), 'the name of the country, as the phone writes it')
  })

  test(`${page.path} shows nothing of another country`, () => {
    // The first rule of these pages: a reader sees the banks, the alerts and the examples of their own country,
    // and nothing of another one. Each country lists the words that are only its own (src/countries/).
    const text = shown(read(page.path))
    for (const other of pages.filter((one) => one.country !== page.country)) {
      for (const mark of other.country.marks) {
        assert.ok(!text.includes(mark), `"${mark}" belongs to ${other.country.code} and is on ${page.path}`)
      }
    }
    // (and its own list is not empty words: the page does show some of them)
    assert.ok(page.country.marks.some((mark) => text.includes(mark)), `none of the words of ${page.country.code} is on its own page`)
  })
}

test('the button leads to the edition of the app that is on Google Play', () => {
  const { applicationId } = JSON.parse(readFileSync(repo('brands/default/brand.json'), 'utf8'))
  assert.equal(new URL(PLAY_URL).searchParams.get('id'), applicationId.play)
})

test('South Korea: what the edition on Google Play does not read is said wherever a reader decides', () => {
  // That edition never reads texts (app/src/play), and the one that does is not out yet: said under the first button,
  // at the last one, at the table of banks and in the answer to "where do I get it". Delete this test when both are out.
  const page = pages.find((one) => one.country === kr)
  const answer = page.faq.items.find((item) => item.q === '어디서 받나요?').a
  const [, note] = page.banks.notes.find(([name]) => name === '구글 플레이판')
  for (const said of [page.hero.note, page.end.lead, answer]) assert.match(said, /구글 플레이판은 앱 알림만 읽어요\. 문자까지 읽는 판은 .*준비/)
  assert.match(note, /문자를 읽지 않아요/)
})

test('a page that is not in Korean shows no Korean letter', () => {
  // Hangul letters and syllables. Looked for in the whole file, so that a label or a description counts too.
  const korean = /[\u1100-\u11ff\u3130-\u318f\ua960-\ua97f\uac00-\ud7ff]/g
  for (const path of [...[...pages, ...policyPages].filter((page) => page.lang !== 'ko').map((page) => page.path), '/404.html']) {
    const found = [...new Set(read(path).match(korean) ?? [])].join('')
    assert.equal(found, '', `${path} shows Korean letters: ${found}`)
  }
})

test('what the app suggests is read from the list of recipes, as the app reads it', () => {
  // the same two lists the app's own test names (RecipesLiveTest.kt)
  assert.deepEqual(suggestedIn('KR').map((recipe) => recipe.id), ['kr.bank.transactions', 'kr.card.payments', 'global.messenger.chat'])
  for (const code of ['US', 'GB']) {
    assert.deepEqual(suggestedIn(code).map((recipe) => recipe.id), ['global.messenger.chat'], `${code}: a country without recipes of its own`)
  }
  assert.equal(kr.recipe, bank)
  assert.equal(us.recipe, null, 'there is no recipe for US banks: the page may not show one')
  assert.equal(gb.recipe, null, 'there is no recipe for UK banks: the page may not show one')
})

test('the table of banks in South Korea is the recipe, nothing more and nothing less', () => {
  const rows = bankTable(bank, 'ko')
  assert.deepEqual(rows.map((row) => row.name), bank.institutions.map((one) => one.name.ko))
  for (const [index, one] of bank.institutions.entries()) {
    const numbers = bank.sources.sms.filter((source) => source.institution === one.id)
    const apps = bank.sources.push.filter((source) => source.institution === one.id)
    assert.equal(rows[index].texts.map((line) => line.name).join(' · '), numbers.map((source) => dashed(source.from)).join(' · '), one.id)
    assert.deepEqual(rows[index].apps, apps.map((source) => ({ name: source.label, sorted: isSorted(source) })), one.id)
    assert.ok(numbers.length + apps.length > 0, `${one.id} has no number and no app: the table would show an empty row`)
  }
  // the Korean page shows the table as it is
  const html = words(read('/ko/'))
  for (const row of rows) {
    assert.ok(html.includes(row.name), row.name)
    for (const line of [...row.texts, ...row.apps]) assert.ok(html.includes(line.name), line.name)
  }
})

test('a bank counts as read when one of its numbers or apps is sorted into fields', () => {
  const ready = sortedIds(bank)
  assert.ok(ready.size > 0)
  for (const id of ready) assert.ok(bank.institutions.some((one) => one.id === id), id)
})

// A country without a recipe lists its banks and apps itself (src/countries/): the table of its page is that list.
for (const country of [us, gb]) {
  test(`${country.code}: the table is the list of the country, and promises no sorting`, () => {
    const { sources } = country
    const page = pages.find((one) => one.country === country)
    assert.deepEqual(page.banks.rows.map((row) => row.name), sources.map((one) => one.name))
    const text = words(read(page.path))
    for (const [index, one] of sources.entries()) {
      const row = page.banks.rows[index]
      // an app is named as Google Play names it, and by a package name that could be one
      assert.match(one.app.id, /^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z0-9_]+)+$/, one.name)
      assert.deepEqual(row.apps.map((line) => line.name), [one.app.title])
      assert.equal(row.texts.length, one.texts ? 1 : 0, one.name)
      assert.ok(text.includes(one.name), one.name)
      assert.ok(text.includes(one.app.title), one.app.title)
      // no recipe reads these alerts, so no line of the table may say that amounts are read
      for (const line of [...row.texts, ...row.apps]) assert.equal(line.sorted, false, `${one.name}: ${line.name}`)
    }
    assert.equal(new Set(sources.map((one) => one.app.id)).size, sources.length, 'an app is listed once')
    assert.equal(new Set(sources.map((one) => one.name)).size, sources.length, 'a bank is listed once')
  })
}

test('the United Kingdom: the table says which banks say their app tells you, and those come first', () => {
  // The page counts them in a title ("These six…") and draws them as the first part of the table. A bank is among
  // them only when its own page says so (src/countries/gb.mjs names the page); a text is listed only for such a bank.
  const page = pages.find((one) => one.country === gb)
  const said = gb.sources.filter((one) => one.paidIn)
  assert.deepEqual(gb.sources.slice(0, said.length), said, 'the banks that say so come first')
  assert.deepEqual(page.banks.groups.map((group) => group.size), [said.length, gb.sources.length - said.length])
  for (const group of page.banks.groups) assert.ok(group.size > 0 && group.label.length > 0)
  for (const one of gb.sources) assert.ok(one.paidIn || !one.texts, `${one.name}: a text is listed only where the bank says it tells you`)
  const NUMBERS = ['Zero', 'One', 'Two', 'Three', 'Four', 'Five', 'Six', 'Seven', 'Eight', 'Nine', 'Ten']
  const count = NUMBERS[said.length]
  assert.ok(page.banks.title.join(' ').includes(`${count.toLowerCase()} say`), `the title counts ${said.length} banks`)
  assert.ok(page.banks.lead.includes(`${count} banks say`), `the words under it count ${said.length} banks`)
  // the two parts are on the page, in order, each over its own rows
  const html = read(page.path)
  const parts = [...html.matchAll(/<tbody>([\s\S]*?)<\/tbody>/g)].map((match) => match[1])
  assert.equal(parts.length, page.banks.groups.length)
  let from = 0
  for (const [index, group] of page.banks.groups.entries()) {
    const text = words(parts[index])
    assert.ok(text.startsWith(group.label), group.label)
    for (const one of gb.sources.slice(from, (from += group.size))) assert.ok(text.includes(one.name), `${one.name} under "${group.label}"`)
  }
  // the app's notification is the column next to the name
  assert.equal(page.banks.first, 'apps')
  const head = [...html.matchAll(/<th scope="col"[^>]*>([^<]*)<\/th>/g)].map((match) => match[1])
  assert.deepEqual(head, [page.banks.head[0], page.banks.head[2], page.banks.head[1]])
})

test('service numbers are written the way people write them', () => {
  assert.equal(dashed('15882100'), '1588-2100')
  assert.equal(dashed('0212345678'), '0212345678')
  assert.equal(dashed('NHBank'), 'NHBank')
})

test('the main page is the page of the United States', () => {
  assert.equal(fallback.country, us)
  assert.equal(fallback.path, '/')
})
