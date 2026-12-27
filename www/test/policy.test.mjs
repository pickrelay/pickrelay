// The pages of the privacy policy (src/policy.mjs). Each says what the policy screen of the app says, in the words
// and in the order of that screen. The screen (PrivacyScreen.kt), the table of screen texts (docs/화면-글.md) and
// the brand of the app (brands/default/brand.json) are read here and held against the built pages, so that a page
// cannot say more, less or something else than the app does. `npm test` builds the pages first (dist-test/).
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { test } from 'node:test'

import { fallback, pages } from '../src/pages.mjs'
import { POLICY_FALLBACK, dayIn, inOtherLanguages, ofEdition, policyFor, policyOf, policyPages, tableOf, words as asked } from '../src/policy.mjs'
import { address } from '../tools/hosting.mjs'
import { SITE, anchors, data, inside, named, read, repo, tags, words } from './support/built.mjs'
import { everyLinkLeadsSomewhere, runsNothing } from './support/rules.mjs'

const SCREEN = 'app/src/main/kotlin/io/github/pickyrelay/ui/screens/PrivacyScreen.kt'

const table = tableOf(readFileSync(repo('docs/화면-글.md'), 'utf8'))
const brand = JSON.parse(readFileSync(repo('brands/default/brand.json'), 'utf8'))
// where to ask about privacy: the screen leaves that part out when the build names no address, and so does a page
const mail = brand.about?.email ?? null

const at = (path) => `${SITE}${path}`
const one = (list, what) => {
  assert.equal(list.length, 1, `expected one ${what}, found ${list.length}`)
  return list[0]
}
const meta = (html, key, value) => named(html, 'meta').filter((tag) => tag[key] === value).map((tag) => tag.content)
const links = (html, rel) => named(html, 'link').filter((tag) => tag.rel === rel)
const classed = (list, name) => list.filter((link) => (link.attributes.class ?? '').split(' ').includes(name))
// what is inside the element that is called `id`
const called = (html, id) =>
  one([...html.matchAll(new RegExp(`<([a-z0-9]+)\\s[^>]*\\bid="${id}"[^>]*>([\\s\\S]*?)</\\1>`, 'g'))], `element called ${id}`)[2]

// The function of the screen that draws the policy, from its first line to the brace that closes it.
function drawn() {
  const source = readFileSync(repo(SCREEN), 'utf8')
  const from = source.indexOf('private fun PrivacyPage(')
  const to = source.indexOf('\n}\n', from)
  assert.ok(from >= 0 && to > from, `${SCREEN} no longer has the function that draws the policy (PrivacyPage)`)
  return source.slice(from, to)
}

// Where the block that `opening` opens begins and ends in `code`: its { and the } that closes it.
function block(code, opening) {
  assert.equal(code.split(opening).length - 1, 1, `the screen is expected to say "${opening}" once`)
  const from = code.indexOf(opening) + opening.length - 1
  let depth = 0
  for (let index = from; index < code.length; index += 1) {
    if (code[index] === '{') depth += 1
    else if (code[index] === '}' && (depth -= 1) === 0) return [from, index]
  }
  throw new Error(`the block after "${opening}" is not closed`)
}

// Every text the screen names, in the order it draws them: { name, heading, texts, mail }.
//   heading  drawn as the heading of a part
//   texts    drawn only by the app that reads texts: the one from Google Play leaves it out
//   mail     drawn only when the build names where to ask
function textsOfTheScreen() {
  const code = drawn()
  const within = ([from, to], index) => index > from && index < to
  const readsTexts = block(code, 'if (Edition.readsTexts) {')
  const hasMail = block(code, 'if (mail != null) {')
  return [...code.matchAll(/(Policy(?:Heading|Section)\(t\()?R\.string\.([a-z][a-z0-9_]*)/g)].map((found) => ({
    name: found[2],
    heading: found[1] !== undefined,
    texts: within(readsTexts, found.index),
    mail: within(hasMail, found.index),
  }))
}

// What the screen draws and a page does not: the way back to the screen before, and the button that opens this page.
const ONLY_ON_THE_SCREEN = ['common_back', 'policy_web']
// Named by the screen, and not a sentence of its own: the day that is written into policy_date.
const THE_DAY = 'policy_day'

test('the table of screen texts and the policy screen were read', () => {
  assert.ok(table.size > 400, `only ${table.size} rows found in docs/화면-글.md: has the table changed its shape?`)
  const names = textsOfTheScreen().map((text) => text.name)
  assert.ok(names.length > 40, `only ${names.length} texts found in ${SCREEN}: has the screen changed its shape?`)
  for (const name of [...ONLY_ON_THE_SCREEN, THE_DAY, 'about_privacy', 'policy_date']) assert.ok(names.includes(name), `the screen no longer names ${name}`)
  for (const name of names) assert.ok(table.has(name), `the screen names ${name}, and docs/화면-글.md has no such text`)
})

test('the table is read the way the build of the app reads it', () => {
  // build-logic, ScreenTexts.java: four cells, and a pipe inside a cell is written \|
  const read = tableOf('| `a_b` | 가\\|나 | A\\|B | a note |\n| `short` | 가 | A |\n| not a name | 가 | A | |\nno table here')
  assert.deepEqual([...read], [['a_b', { ko: '가|나', en: 'A|B' }]])
})

test('a day is written the way the app writes it', () => {
  // the same day and the same two sentences the app's own test names (AboutScreensTest.kt)
  assert.equal(dayIn('en', '2026-12-25'), 'December 25, 2026')
  assert.equal(dayIn('ko', '2026-12-25'), '2026년 12월 25일')
  // the table has one day for both languages: a policy does not change on two days
  assert.equal(table.get(THE_DAY).ko, table.get(THE_DAY).en)
  for (const wrong of ['25 December 2026', '2026-12-25T00:00', '2026-13-01', '2026-02-30', '']) {
    assert.throws(() => dayIn('en', wrong), /not a day/, wrong)
  }
  assert.throws(() => dayIn('fr', '2026-12-25'), /not known/)
})

test('a text of the policy that is more than a plain sentence is refused, not shown wrong', () => {
  // strong words, a value to fill in or a line break would be shown as written: the page has to be taught first
  for (const more of ['**strong** words', 'a {value} to fill in', 'two<br>lines']) {
    const changed = new Map(table).set('policy_else_none', { ko: more, en: more })
    assert.throws(() => policyOf(changed, mail, policyPages[0]), /plain sentences only/, more)
  }
  assert.throws(() => policyOf(new Map(table).set('policy_date', { ko: '날짜 없음', en: 'no date' }), mail, policyPages[0]), /no place for the date/)
})

for (const page of policyPages) {
  const { lang } = page
  const play = page.edition === 'play'
  const html = read(page.path)
  const main = one(inside(html, 'main'), '<main>')
  const own = asked[lang]
  // the frame of the page is the one of the country page in the same language (components/PolicyPage.astro)
  const frame = pages.find((other) => other.lang === lang) ?? fallback
  // a text of the app; one called X_play stands in for X in the app from Google Play
  const text = (name) => {
    const row = (play && table.get(`${name}_play`)) || table.get(name)
    assert.ok(row, `docs/화면-글.md has no text called ${name}`)
    return row[lang]
  }
  const title = `${text('about_privacy')} — ${frame.appName}${play ? ` (${own.play})` : ''}`
  // the same policy in every language of the app, and the one readers of any other language are sent to
  const same = policyPages.filter((other) => other.edition === page.edition)
  const inEnglish = one(same.filter((other) => other.lang === POLICY_FALLBACK), 'page in English')
  // what this app's screen draws, without what only a screen has
  const ofThisApp = textsOfTheScreen().filter(
    (each) => !ONLY_ON_THE_SCREEN.includes(each.name) && !(each.texts && play) && !(each.mail && mail === null),
  )

  test(`${page.path} says its language, and is named and described in the app's words`, () => {
    assert.equal(one(named(html, 'html'), '<html>').lang, lang)
    assert.equal(words(one(inside(html, 'title'), '<title>')), title)
    assert.equal(one(meta(html, 'name', 'description'), 'description'), text('policy_lead'))
    assert.equal(one(meta(html, 'name', 'viewport'), 'viewport'), 'width=device-width, initial-scale=1')
  })

  test(`${page.path} says what the policy screen of the app says, in its order, and nothing more`, () => {
    const said = words(main)
    const more = []
    let from = 0
    for (const { name } of ofThisApp) {
      if (name === THE_DAY) continue
      const sentence = name === 'policy_date' ? text(name).replace('{date}', dayIn(lang, text(THE_DAY))) : text(name)
      const found = said.indexOf(sentence, from)
      assert.ok(found >= 0, `"${name}" is not on the page, or not where the screen has it: ${sentence}`)
      if (said.slice(from, found).trim() !== '') more.push(said.slice(from, found).trim())
      from = found + sentence.length
    }
    if (said.slice(from).trim() !== '') more.push(said.slice(from).trim())
    // All a page has beside the texts of the screen: the question about the two apps, and the address to write to
    // (the screen shows that address as well; it comes from the build, not from the table).
    assert.deepEqual(more, [`${own.which} ${own.direct} ${own.play}`, ...(mail === null ? [] : [mail])])
  })

  test(`${page.path} has one h1, the name of the policy, and a heading wherever the screen has one`, () => {
    assert.equal(words(one(inside(html, 'h1'), 'h1')), text('about_privacy'))
    const levels = tags(html).filter((tag) => /^h[1-6]$/.test(tag.name)).map((tag) => Number(tag.name[1]))
    assert.deepEqual(levels, [1, ...levels.slice(1).map(() => 2)], 'the title, then one level for every part')
    assert.deepEqual(inside(html, 'h2').map(words), ofThisApp.filter((each) => each.heading).map((each) => text(each.name)))
  })

  test(`${page.path} names the day the policy last changed, the way the app writes a day`, () => {
    const day = text(THE_DAY)
    assert.equal(one(named(main, 'time'), '<time>').datetime, day)
    assert.equal(words(one(inside(main, 'time'), '<time>')), dayIn(lang, day))
  })

  test(`${page.path} asks which of the two apps the reader has, and leads to the policy of the other one`, () => {
    const picks = classed(anchors(main), 'pol-pick')
    assert.deepEqual(
      picks.map((link) => [link.attributes.href, link.text, link.attributes['aria-current']]),
      ['direct', 'play'].map((edition) => [ofEdition(page, edition).path, own[edition], edition === page.edition ? 'page' : undefined]),
    )
    // the question is what a screen reader calls the two links
    const group = one(named(main, 'nav'), '<nav>')
    assert.equal(words(called(main, group['aria-labelledby'])), own.which)
  })

  test(`${page.path}: where to ask is the address the build of the app names`, () => {
    const written = named(html, 'a').filter((link) => (link.href ?? '').startsWith('mailto:'))
    assert.deepEqual(written.map((link) => link.href), mail === null ? [] : [`mailto:${mail}`])
  })

  test(`${page.path} runs nothing and styles nothing inline`, () => runsNothing(html))

  test(`${page.path}: every link leads somewhere`, () => everyLinkLeadsSomewhere(html, mail))

  test(`${page.path} tells search engines where it is, and names the same policy in the other languages`, () => {
    assert.equal(one(links(html, 'canonical'), 'canonical link').href, at(page.path))
    const alternates = Object.fromEntries(links(html, 'alternate').map((link) => [link.hreflang, link.href]))
    const expected = Object.fromEntries(same.map((other) => [other.lang, at(other.path)]))
    assert.deepEqual(alternates, { ...expected, 'x-default': at(inEnglish.path) })
    // a policy is to be found: it is not kept out of search results
    assert.equal(meta(html, 'name', 'robots').length, 0)
  })

  test(`${page.path} has words and the picture of the site for a shared link`, () => {
    const og = (name) => one(meta(html, 'property', `og:${name}`), `og:${name}`)
    assert.equal(og('title'), title)
    assert.equal(og('description'), text('policy_lead'))
    assert.equal(og('url'), at(page.path))
    assert.equal(og('locale'), frame.ogLocale)
    assert.equal(og('image'), at(frame.image.src))
    assert.equal(og('image:alt'), frame.image.alt)
    assert.equal(one(meta(html, 'name', 'twitter:card'), 'twitter:card'), 'summary_large_image')
  })

  test(`${page.path} describes itself as data: a page of the site, and the day it last changed`, () => {
    const graph = one(data(html), 'data block')['@graph']
    // not the app and its questions: those are what a country's page describes
    assert.deepEqual(graph.map((item) => item['@type']), ['WebSite', 'WebPage'])
    const [site, described] = graph
    assert.equal(site.url, at(fallback.path))
    assert.equal(described.url, at(page.path))
    assert.equal(described.name, title)
    assert.equal(described.description, text('policy_lead'))
    assert.equal(described.inLanguage, lang)
    assert.equal(described.dateModified, text(THE_DAY))
    assert.equal(described.isPartOf['@id'], site['@id'])
  })

  test(`${page.path}: the link to the same policy in another language says so in the words of this page`, () => {
    const others = inOtherLanguages(page)
    assert.ok(others.length > 0)
    for (const other of others) {
      const to = anchors(html).filter((link) => link.attributes.href === other.path)
      assert.ok(to.length > 0, `no link to ${other.path}`)
      for (const link of to) {
        assert.equal(link.attributes.hreflang, other.lang)
        // the words of the link are in the language of this page, so they are not marked as another one
        assert.equal(link.attributes.lang, undefined)
        assert.equal(link.text, own.languages[other.lang])
      }
    }
  })

  test(`${page.path}: the name at the top leads to the first page in its language, and the foot names this page`, () => {
    const name = one(classed(anchors(html), 'brand'), 'name at the top')
    assert.equal(name.attributes.href, frame.path)
    assert.equal(name.text, frame.appName)
    const here = one(anchors(one(inside(html, 'footer'), '<footer>')).filter((link) => link.attributes.href === page.path), 'link to this page at the foot')
    assert.equal(here.text, text('about_privacy'))
    assert.equal(here.attributes['aria-current'], 'page')
  })

  test(`${page.path} shows nothing that belongs to one country`, () => {
    // It is the policy of the app, wherever its reader is: none of the words that mark a country's page
    // (src/countries/) is on it, in what is read, read aloud or shown with a shared link.
    const shown = [words(html), ...tags(html).flatMap(({ attributes }) => [attributes.content ?? '', attributes['aria-label'] ?? ''])].join('\n')
    for (const { country } of pages) {
      for (const mark of country.marks) assert.ok(!shown.includes(mark), `"${mark}" belongs to ${country.code} and is on ${page.path}`)
    }
  })
}

test('the addresses of the policy are the four that the app and the store listing are given', () => {
  // They are inside every released app (brand.json) and in the listing on Google Play: never renamed.
  assert.deepEqual(
    policyPages.map((page) => [page.path, page.lang, page.edition]),
    [
      ['/privacy/', 'en', 'direct'],
      ['/privacy/play/', 'en', 'play'],
      ['/ko/privacy/', 'ko', 'direct'],
      ['/ko/privacy/play/', 'ko', 'play'],
    ],
  )
  // a reader whose language has no page of its own is sent to the one in English
  assert.equal(policyFor('ko').path, '/ko/privacy/')
  assert.equal(policyFor('fr').path, '/privacy/')
  // every language of the app has its words for the question, and for the way to each other language
  for (const page of policyPages) {
    for (const name of ['which', 'direct', 'play']) assert.equal(typeof asked[page.lang][name], 'string', `${page.lang}: ${name}`)
    for (const other of inOtherLanguages(page)) assert.equal(typeof asked[page.lang].languages[other.lang], 'string', `${page.lang}: ${other.lang}`)
  }
})

test('every page of the site leads to the policy in its own language, called what the app calls it', () => {
  const name = table.get('about_privacy')
  for (const page of [...pages, { path: '/404.html', lang: fallback.lang }]) {
    const to = policyFor(page.lang)
    const foot = one(inside(read(page.path), 'footer'), `<footer> of ${page.path}`)
    const link = one(anchors(foot).filter((each) => each.attributes.href === to.path), `link to ${to.path} at the foot of ${page.path}`)
    assert.equal(link.text, name[page.lang] ?? name[POLICY_FALLBACK])
    // it leads to another page, so it is not marked as the page the reader is on
    assert.equal(link.attributes['aria-current'], undefined)
  }
})

test('the sitemap names each page of the policy with the same policy in the other languages', () => {
  const entries = inside(read('/sitemap.xml'), 'url')
  for (const page of policyPages) {
    const entry = one(entries.filter((each) => one(inside(each, 'loc'), 'loc') === at(page.path)), `entry for ${page.path}`)
    const same = policyPages.filter((other) => other.edition === page.edition)
    const inEnglish = same.find((other) => other.lang === POLICY_FALLBACK)
    const alternates = named(entry, 'xhtml:link').map((link) => [link.hreflang, link.href])
    assert.deepEqual(alternates, [...same.map((other) => [other.lang, at(other.path)]), ['x-default', at(inEnglish.path)]])
  }
})

test('the addresses the app is given for its policy are these pages', (t) => {
  // brands/default/brand.json: about.privacyUrl is for the app from GitHub and F-Droid, about.privacyUrlPlay for the
  // one from Google Play; each names an address for every language ("default": a language without a page of its own).
  const about = brand.about ?? {}
  const given = { direct: about.privacyUrl ?? null, play: about.privacyUrlPlay ?? null }
  if (given.direct === null && given.play === null) {
    // until the pages are published the app is given no address, and its policy screen shows no button
    t.skip('brand.json names no address for the policy yet')
    return
  }
  for (const edition of ['direct', 'play']) {
    // (a brand that names one address for both apps would send readers of the Play app to the policy of the other one)
    const expected = Object.fromEntries(
      policyPages.filter((page) => page.edition === edition).map((page) => [page.lang === POLICY_FALLBACK ? 'default' : page.lang, `${address()}${page.path}`]),
    )
    assert.deepEqual(given[edition], expected, `about.${edition === 'play' ? 'privacyUrlPlay' : 'privacyUrl'}`)
  }
})
