// The one example every page shows. It has to stay true in three places at once: the app (the text of its test
// send), the recipe (what the text is read as) and the pages (what they say the server receives).
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { test } from 'node:test'

import { sample, texts } from '../src/app-texts.mjs'
import { requestBody, requestHead, snippet } from '../src/lib/code.mjs'
import { dashed } from '../src/lib/coverage.mjs'
import { body, example, readFromText } from '../src/lib/example.mjs'
import { bank } from '../src/lib/recipes.mjs'
import { pages } from '../src/pages.mjs'
import { decode, inside, read, repo, words } from './support/built.mjs'

// the parser of this repository, the one the pages tell servers to use
const { parse } = createRequire(import.meta.url)(repo('parsers/js/index.js'))

const plain = (html) => decode(html.replace(/<[^>]*>/g, ''))

test('the example is the text of the app’s test send', () => {
  const source = readFileSync(repo('app/src/main/kotlin/io/github/pickyrelay/send/TestSend.kt'), 'utf8')
  const constant = (name) => new RegExp(`const val ${name} = "([^"]*)"`).exec(source)?.[1]
  assert.equal(example.text, constant('TEST_TEXT'))
  assert.equal(example.from, constant('TEST_FROM'))
})

test('the recipe reads the example as the pages say', () => {
  const read = parse({ via: 'sms', from: example.from, text: example.text, receivedAt: example.receivedAt })
  assert.deepEqual(read.recipe, example.recipe)
  assert.deepEqual(read.parsed, example.parsed)
})

test('the time in the header is the moment the text arrived', () => {
  assert.equal(example.timestamp, Date.parse(example.receivedAt) / 1000)
})

test('the request on the page is the request', () => {
  assert.deepEqual(JSON.parse(plain(requestBody(body, readFromText))), body)
  assert.deepEqual(plain(requestHead(example)).split('\n'), [
    `POST ${example.address}`,
    'Content-Type: application/json',
    `Idempotency-Key: ${example.eventId}`,
    `X-PickyRelay-Timestamp: ${example.timestamp}`,
    'X-PickyRelay-Signature: v1=…',
  ])
  assert.equal(body.eventId, example.eventId)
  assert.equal(example.address, sample.address)
})

test('the fields shown in blue are fields of the request, read from the text', () => {
  const html = requestBody(body, readFromText)
  const strong = [...html.matchAll(/"(\w+)": <b>/g)].map((match) => match[1])
  assert.deepEqual(strong, readFromText)
  for (const field of readFromText) assert.ok(field in example.parsed, field)
})

test('code on a page cannot become markup', () => {
  const html = snippet({ alertLabel: 'An <alert>:', alert: 'a <b> & "c"', pattern: '/<(.+)>/', found: ['<x>'] })
  assert.doesNotMatch(html.replace(/<\/?[bi]>/g, ''), /<|>/)
  assert.ok(plain(html).includes('// "a <b> & \\"c\\""'))
  assert.ok(plain(html).includes('/<(.+)>/'))
})

// What the recipe read, said for people, in the words of each page.
const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec']
const grouped = (digits) => digits.replace(/\B(?=(\d{3})+$)/g, ',')
const [, month, day, time] = /^\d{4}-(\d\d)-(\d\d)T(\d\d:\d\d)/.exec(example.parsed.occurredAt)
const institution = bank.institutions.find((one) => one.id === example.parsed.institution)
const said = {
  ko: [
    texts.ko.money_in,
    `${grouped(example.parsed.amount)}원`,
    example.parsed.counterparty,
    institution.name.ko,
    `${grouped(example.parsed.balance)}원`,
    `${Number(month)}월 ${Number(day)}일 ${time}`,
  ],
  en: [
    texts.en.money_in,
    `${grouped(example.parsed.amount)} ${example.parsed.currency}`,
    example.parsed.counterparty,
    institution.name.en,
    `${grouped(example.parsed.balance)} ${example.parsed.currency}`,
    `${MONTHS[Number(month) - 1]} ${Number(day)}, ${time}`,
  ],
}

for (const page of pages) {
  test(`${page.path} shows what the recipe read from the example`, () => {
    const expected = said[page.lang]
    assert.ok(expected, `no way to say the example in "${page.lang}" yet: add it to this test`)
    assert.deepEqual(page.what.rows.map((row) => row.v), expected)
    assert.equal(example.parsed.direction, 'in')
  })

  test(`${page.path} shows the example text, its sender and the request`, () => {
    const html = read(page.path)
    const text = words(html)
    assert.ok(text.includes(example.text), 'the text of the example')
    assert.ok(text.includes(dashed(example.from)), 'the number it came from')
    const blocks = inside(html, 'pre').map(plain)
    assert.equal(blocks.length, 3, 'the head of the request, its body, and the code that reads an alert')
    assert.deepEqual(JSON.parse(blocks[1]), body)
  })

  test(`${page.path}: the code that reads an alert finds what it says it finds`, () => {
    const { alert, pattern, found } = page.dev.diy
    const [, source, flags] = /^\/(.*)\/([a-z]*)$/.exec(pattern)
    const hit = (alert ?? example.text).match(new RegExp(source, flags))
    assert.ok(hit, `${pattern} does not match the alert`)
    assert.deepEqual(hit.slice(1), found)
    // and the page shows that same expression
    assert.ok(inside(read(page.path), 'pre').map(plain)[2].includes(pattern))
  })
}

test('the example is one of the recipe’s own senders', () => {
  const source = bank.sources.sms.find((one) => one.from === example.from)
  assert.ok(source, `${example.from} is not a number of ${bank.id}`)
  assert.equal(source.institution, example.parsed.institution)
  assert.equal(bank.id, example.recipe.id)
})
