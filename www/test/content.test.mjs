// The words of the pages (src/content/): every page has the same parts, plain fields stay plain, and what
// search results show fits where it is shown.
import assert from 'node:assert/strict'
import { test } from 'node:test'

import { bankTable, dashed, isSorted, sortedBanks, sortedIds } from '../src/lib/coverage.mjs'
import { bank, suggested } from '../src/lib/recipes.mjs'
import { fallback, pages } from '../src/pages.mjs'
import { columns, read, words } from './support/built.mjs'

// Every string of a page with the names that lead to it: ['faq', 'items', 0, 'q'] → 'Does PickyRelay…'
function* strings(value, trail = []) {
  if (typeof value === 'string') yield [trail, value]
  else if (Array.isArray(value)) for (const [index, one] of value.entries()) yield* strings(one, [...trail, index])
  else if (value && typeof value === 'object') for (const [name, one] of Object.entries(value)) yield* strings(one, [...trail, name])
}

// The parts a page is made of. A country page lists its banks; the main page lists countries.
const PARTS = ['meta', 'ui', 'hero', 'what', 'how', 'control', 'dev', 'open', 'faq', 'end', 'notFound']

for (const page of pages) {
  test(`${page.path} has every part of a page`, () => {
    for (const name of ['path', 'lang', 'hreflang', 'ogLocale', 'label', 'appName']) assert.equal(typeof page[name], 'string', name)
    for (const part of PARTS) assert.equal(typeof page[part], 'object', part)
    assert.ok(page === fallback ? page.countries : page.banks, 'the list of countries (main page) or of banks (country page)')
    assert.equal(page.how.steps.length, 3, 'three steps, one for each screen of the app')
    assert.equal(page.what.rows.length, 6)
    assert.ok(page.faq.items.length >= 6)
    assert.match(page.ogLocale, /^[a-z]{2}_[A-Z]{2}$/)
    assert.match(page.image.src, /^\/[\w-]+\.png$/)
  })

  test(`${page.path}: only the fields named …Html hold markup`, () => {
    for (const [trail, text] of strings(page)) {
      const name = String(trail.at(-1))
      if (trail.includes('recipe') || trail.includes('rows') && trail[0] === 'banks') continue // read from the recipe files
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

  test(`${page.path} says plainly that the app is not released`, () => {
    // Until the app is out, no page may read as if it could be installed (README, 'When the app is out').
    const text = words(read(page.path))
    assert.ok(text.includes(page.hero.note))
    assert.ok(text.includes(page.end.title.join(' ')))
    assert.doesNotMatch(text, /Get it on Google Play|Download the app|Install now|지금 설치|내려받기/i)
  })

  test(`${page.path}: questions are questions, and none is asked twice`, () => {
    const asked = page.faq.items.map((item) => item.q)
    assert.equal(new Set(asked).size, asked.length)
    for (const item of page.faq.items) {
      assert.match(item.q, /[?？]$/, item.q)
      assert.ok(item.a.length > 20, item.q)
    }
  })
}

test('the table of banks is the recipe, nothing more and nothing less', () => {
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
  assert.equal(sortedBanks(bank), bank.institutions.filter((one) => ready.has(one.id)).length)
  assert.ok(sortedBanks(bank) > 0)
  // the main page says the number in words of its own
  const { countries } = fallback
  assert.ok(words(read(fallback.path)).includes(countries.banks(sortedBanks(bank))))
  assert.equal(countries.banks(1), '1 bank')
})

test('service numbers are written the way people write them', () => {
  assert.equal(dashed('15882100'), '1588-2100')
  assert.equal(dashed('0212345678'), '0212345678')
  assert.equal(dashed('NHBank'), 'NHBank')
})

test('the first screen in the phone suggests the recipes the app suggests', () => {
  assert.deepEqual(suggested.map((recipe) => recipe.id), ['kr.bank.transactions', 'kr.card.payments', 'global.messenger.chat'])
  for (const page of pages) {
    const text = words(read(page.path))
    for (const recipe of suggested) assert.ok(text.includes(recipe.name[page.lang]), `${recipe.name[page.lang]} on ${page.path}`)
  }
})

test('a country page is found from the main page', () => {
  const linked = fallback.countries.rows.filter((row) => row.page).map((row) => row.page.href)
  assert.deepEqual(linked.sort(), pages.filter((page) => page !== fallback).map((page) => page.path).sort())
})
