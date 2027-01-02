// The example of each page: one alert of the page's country (src/countries/). It has to stay true in every place
// it is told. In South Korea: the app (the text of its test send), the recipe (what the text is read as) and the
// page. In the United States and the United Kingdom, where no recipe reads an alert yet: the contract (what goes
// out for an alert as it arrived) and the page. The README of the repository shows the same alerts.
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { test } from 'node:test'

import { address, texts } from '../src/app-texts.mjs'
import gb from '../src/countries/gb.mjs'
import kr from '../src/countries/kr.mjs'
import us from '../src/countries/us.mjs'
import { requestBody, requestHead, snippet } from '../src/lib/code.mjs'
import { bank } from '../src/lib/recipes.mjs'
import { pages } from '../src/pages.mjs'
import { decode, inside, read, repo, words } from './support/built.mjs'

// the parser of this repository, the one the pages tell servers to use
const { parse } = createRequire(import.meta.url)(repo('parsers/js/index.js'))
// what the app may send (contracts/event/)
const contract = JSON.parse(readFileSync(repo('contracts/event/event.schema.json'), 'utf8'))

const plain = (html) => decode(html.replace(/<[^>]*>/g, ''))

// ---- South Korea: the app's own test send, read by the recipe ----------------------------------------------------

// The app's test send sends the example alert of the phone's country, which comes with the recipe list
// (contracts/list.md §2-3): recipes/<country>/example.json.
const appAlert = (country) => JSON.parse(readFileSync(repo(`recipes/${country}/example.json`), 'utf8')).alert

test('South Korea: the example is the text of the app’s test send', () => {
  const alert = appAlert('kr')
  assert.equal(alert.source, kr.example.source)
  assert.equal(kr.example.text, alert.text)
  assert.equal(kr.example.from, alert.from)
})

test('the United States: the example is the notification of the app’s test send', () => {
  const alert = appAlert('us')
  assert.equal(alert.source, us.example.source)
  assert.deepEqual([us.example.app, us.example.title, us.example.text], [alert.app, alert.title, alert.text])
})

test('the United Kingdom: the example is the notification of the app’s test send', () => {
  const alert = appAlert('gb')
  assert.equal(alert.source, gb.example.source)
  // it has no title: the app sends null for one
  assert.deepEqual([gb.example.app, gb.example.title, gb.example.text], [alert.app, alert.title ?? null, alert.text])
})

test('South Korea: the recipe reads the example as the page says', () => {
  const { example } = kr
  const read = parse({ via: 'sms', from: example.from, text: example.text, receivedAt: example.receivedAt })
  assert.deepEqual(read.recipe, example.recipe)
  assert.deepEqual(read.parsed, example.parsed)
  assert.equal(example.parsed.direction, 'in')
})

test('South Korea: the example is one of the recipe’s own senders', () => {
  const { example } = kr
  const source = bank.sources.sms.find((one) => one.from === example.from)
  assert.ok(source, `${example.from} is not a number of ${bank.id}`)
  assert.equal(source.institution, example.parsed.institution)
  assert.equal(bank.id, example.recipe.id)
  for (const field of kr.readFromText) assert.ok(field in example.parsed, field)
})

// ---- a country without a recipe: an alert as it arrived ---------------------------------------------------------

for (const country of [us, gb]) {
  const { code, sources } = country

  test(`${code}: no recipe reads the example, as the page says`, () => {
    // The page says that no recipe sorts this country's alerts into fields yet. When one does, this fails: the
    // page, the screens it shows and the file of the country (src/countries/) have to be written again.
    const read = parse(country.body)
    assert.equal(read.recipe, null)
    assert.equal(read.parsed.type, 'unparsed')
    assert.equal(country.example.recipe, null)
    assert.ok(!('parsed' in country.body))
  })

  test(`${code}: the request is one the contract allows for an app notification`, () => {
    const { raw } = country.body
    const shape = contract.$defs.raw
    assert.deepEqual(Object.keys(raw).sort(), [...shape.required].sort())
    assert.equal(raw.type, shape.properties.type.const)
    assert.ok(shape.properties.source.enum.includes(raw.source))
    // an app notification names its app and has no sender; the time carries its offset
    assert.equal(raw.source, 'push')
    assert.equal(raw.from, null)
    assert.match(raw.app, /^[a-z][a-z0-9_]*(\.[a-z0-9_]+)+$/)
    assert.match(raw.receivedAt, new RegExp(contract.$defs.time.pattern))
    assert.equal(raw.redacted, false)
    // a title, or none: a notification may come without one, and then the page shows no title either
    assert.ok(raw.title === null || raw.title.length > 0)
    assert.equal(typeof raw.text, 'string')
    for (const field of country.readFromText) assert.ok(raw[field] !== null && field in raw, field)
  })

  test(`${code}: the app of the example is in the page’s own list, under the name Google Play gives it`, () => {
    const listed = sources.find((one) => one.app.id === country.example.app)
    assert.ok(listed, `${country.example.app} is not in the list of the country (src/countries/)`)
    assert.ok(listed.app.title.startsWith(country.sender), `"${country.sender}" is not how "${listed.app.title}" begins`)
  })
}

test('the United Kingdom: the line of the request that carries the text fits the block of code', () => {
  // A longer line runs out of the block on a wide screen. The example is made up, so it is made to fit.
  const line = plain(requestBody(gb.body, gb.readFromText)).split('\n').find((one) => one.includes('"text"'))
  assert.ok(line.length <= 64, `${line.length} letters: ${line}`)
})

// ---- every page ---------------------------------------------------------------------------------------------------

test('code on a page cannot become markup', () => {
  const html = snippet({ alertLabel: 'An <alert>:', alert: 'a <b> & "c"', pattern: '/<(.+)>/', found: ['<x>'], names: ['a<b'] })
  assert.doesNotMatch(html.replace(/<\/?[bi]>/g, ''), /<|>/)
  assert.ok(plain(html).includes('// "a <b> & \\"c\\""'))
  assert.ok(plain(html).includes('/<(.+)>/'))
  assert.ok(plain(html).includes('const [, a<b] = hit'))
})

// What a server receives for the example, said for people, in the words of each page.
const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec']
const grouped = (digits) => digits.replace(/\B(?=(\d{3})+$)/g, ',')
const clock = (moment) => /^\d{4}-(\d\d)-(\d\d)T(\d\d):(\d\d)/.exec(moment).slice(1).map(Number)

const said = {
  // South Korea: what the recipe read, with the 24-hour clock of the alert itself
  KR: () => {
    const { parsed } = kr.example
    const [month, day] = clock(parsed.occurredAt)
    const institution = bank.institutions.find((one) => one.id === parsed.institution)
    return [
      texts.ko.money_in,
      `${grouped(parsed.amount)}원`,
      parsed.counterparty,
      institution.name.ko,
      `${grouped(parsed.balance)}원`,
      `${month}월 ${day}일 ${parsed.occurredAt.slice(11, 16)}`,
    ]
  },
  // the United States: the alert as it arrived, with the 12-hour clock people there read
  US: () => {
    const { raw } = us.body
    const [month, day, hour, minute] = clock(raw.receivedAt)
    return [
      'App notification',
      us.sources.find((one) => one.app.id === raw.app).app.title,
      raw.title,
      raw.text,
      `${MONTHS[month - 1]} ${day}, ${hour % 12 || 12}:${String(minute).padStart(2, '0')} ${hour < 12 ? 'AM' : 'PM'}`,
    ]
  },
  // the United Kingdom: the notification as it arrived (it has no title), the day before the month, the 24-hour clock
  GB: () => {
    const { raw } = gb.body
    const [month, day, hour, minute] = clock(raw.receivedAt)
    return [
      'App notification',
      gb.sources.find((one) => one.app.id === raw.app).app.title,
      raw.text,
      `${day} ${MONTHS[month - 1]}, ${String(hour).padStart(2, '0')}:${String(minute).padStart(2, '0')}`,
    ]
  },
}

for (const page of pages) {
  const { country } = page
  const { example, body, readFromText } = country

  test(`${page.path}: the time in the header is the moment the alert arrived`, () => {
    assert.equal(example.timestamp, Date.parse(example.receivedAt) / 1000)
  })

  test(`${page.path}: the request on the page is the request`, () => {
    assert.deepEqual(JSON.parse(plain(requestBody(body, readFromText))), body)
    assert.deepEqual(plain(requestHead(example)).split('\n'), [
      `POST ${example.address}`,
      'Content-Type: application/json',
      `Idempotency-Key: ${example.eventId}`,
      `X-PickyRelay-Timestamp: ${example.timestamp}`,
      'X-PickyRelay-Signature: v1=…',
    ])
    assert.equal(body.eventId, example.eventId)
    assert.equal(example.address, address.url)
    // what every request carries, and the alert in one of the two places the contract gives it
    for (const name of contract.required) assert.ok(name in body, name)
    assert.ok('parsed' in body || 'raw' in body)
  })

  test(`${page.path}: the fields shown in blue are fields of the request`, () => {
    const html = requestBody(body, readFromText)
    const strong = [...html.matchAll(/"(\w+)": <b>/g)].map((match) => match[1])
    assert.deepEqual(strong, readFromText)
  })

  test(`${page.path} says what its server receives for the example`, () => {
    const expected = said[country.code]
    assert.ok(expected, `no way to say the example of ${country.code} yet: add it to this test`)
    assert.deepEqual(page.what.rows.map((row) => row.v), expected())
  })

  test(`${page.path} shows the example, where it came from and the request`, () => {
    const html = read(page.path)
    const text = words(html)
    assert.ok(text.includes(example.text), 'the text of the example')
    if (example.title) assert.ok(text.includes(example.title), 'the title of the notification')
    assert.ok(text.includes(country.sender), 'the number or the app it came from')
    assert.ok(text.includes(country.sample.heroLine), 'the line that leaves')
    const blocks = inside(html, 'pre').map(plain)
    assert.equal(blocks.length, 3, 'the head of the request, its body, and the code that reads an alert')
    assert.deepEqual(JSON.parse(blocks[1]), body)
  })

  test(`${page.path}: the code that reads an alert finds what it says it finds`, () => {
    const { alert, pattern, found, names = ['amount', 'name'] } = page.dev.diy
    const [, source, flags] = /^\/(.*)\/([a-z]*)$/.exec(pattern)
    const hit = (alert ?? example.text).match(new RegExp(source, flags))
    assert.ok(hit, `${pattern} does not match the alert`)
    assert.deepEqual(hit.slice(1), found)
    assert.equal(names.length, found.length, 'a name for everything the expression finds')
    // and the page shows that same expression
    assert.ok(inside(read(page.path), 'pre').map(plain)[2].includes(pattern))
  })
}

// ---- the README of the repository --------------------------------------------------------------------------------

/** The JSON a README shows as what a server receives. */
const shownIn = (file) => JSON.parse(readFileSync(repo(file), 'utf8').match(/```json\n([\s\S]*?)```/)[1])

test('README.md shows what goes out for the alert of the United States', () => {
  assert.deepEqual(shownIn('README.md'), us.body)
})

test('README.ko.md shows what goes out for the alert of South Korea: the fields and, as a phone is set at first, the text itself', () => {
  const { raw, ...rest } = shownIn('README.ko.md')
  const { raw: _, ...body } = kr.body
  assert.deepEqual(rest, body)
  const { example } = kr
  assert.deepEqual(raw, {
    type: 'raw.v1',
    source: example.source,
    from: example.from,
    app: null,
    title: null,
    text: example.text,
    receivedAt: example.receivedAt,
    redacted: false,
  })
})
