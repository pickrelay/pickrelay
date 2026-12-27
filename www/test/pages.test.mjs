// The built pages: what a search engine reads, what a reader can follow, and the promise that nothing runs on them.
// `npm test` builds the pages first (dist-test/).
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { test } from 'node:test'

import { fallback, pages } from '../src/pages.mjs'
import { policyPages } from '../src/policy.mjs'
import { REPO_URL } from '../src/site.mjs'
import { SITE, anchors, data, fileOf, inside, named, read, tags, words } from './support/built.mjs'
import { everyLinkLeadsSomewhere, runsNothing } from './support/rules.mjs'

const at = (path) => `${SITE}${path}`
const one = (list, what) => {
  assert.equal(list.length, 1, `expected one ${what}, found ${list.length}`)
  return list[0]
}
const meta = (html, key, value) => named(html, 'meta').filter((tag) => tag[key] === value).map((tag) => tag.content)
const links = (html, rel) => named(html, 'link').filter((tag) => tag.rel === rel)

// Width and height of a PNG file, from its first chunk.
function pngSize(file) {
  const bytes = readFileSync(file)
  assert.equal(bytes.subarray(1, 4).toString('latin1'), 'PNG', `${file} is not a PNG`)
  return [bytes.readUInt32BE(16), bytes.readUInt32BE(20)]
}

for (const page of pages) {
  const html = read(page.path)
  const address = at(page.path)

  test(`${page.path} says its language, title and description`, () => {
    assert.equal(one(named(html, 'html'), '<html>').lang, page.lang)
    assert.equal(words(one(inside(html, 'title'), '<title>')), page.meta.title)
    assert.equal(one(meta(html, 'name', 'description'), 'description'), page.meta.description)
    assert.equal(one(meta(html, 'name', 'viewport'), 'viewport'), 'width=device-width, initial-scale=1')
  })

  test(`${page.path} has one h1: the title of the first screen`, () => {
    assert.equal(words(one(inside(html, 'h1'), 'h1')), page.hero.title.join(' '))
  })

  test(`${page.path} has a heading for every part, in order`, () => {
    // h2 for a part, h3 inside it: no level is skipped, so the outline reads like a table of contents
    const levels = tags(html).filter((tag) => /^h[1-6]$/.test(tag.name)).map((tag) => Number(tag.name[1]))
    assert.equal(levels[0], 1)
    levels.forEach((level, index) => {
      if (index > 0) assert.ok(level - levels[index - 1] <= 1, `heading ${index + 1} jumps from h${levels[index - 1]} to h${level}`)
    })
    const parts = inside(html, 'h2').map(words)
    for (const part of ['what', 'how', 'control', 'banks', 'dev', 'open', 'faq', 'end']) {
      assert.ok(parts.includes(page[part].title.join(' ')), `the heading of "${part}" is missing`)
    }
  })

  test(`${page.path} runs nothing and styles nothing inline`, () => runsNothing(html))

  test(`${page.path} tells search engines where it is and which languages it has`, () => {
    assert.equal(one(links(html, 'canonical'), 'canonical link').href, address)
    const alternates = Object.fromEntries(links(html, 'alternate').map((link) => [link.hreflang, link.href]))
    const expected = Object.fromEntries(pages.map((other) => [other.hreflang, at(other.path)]))
    assert.deepEqual(alternates, { ...expected, 'x-default': at(fallback.path) })
    assert.equal(meta(html, 'name', 'robots').length, 0)
  })

  test(`${page.path} has a picture and words for a shared link`, () => {
    const og = (name) => one(meta(html, 'property', `og:${name}`), `og:${name}`)
    assert.equal(og('title'), page.meta.title)
    assert.equal(og('description'), page.meta.description)
    assert.equal(og('url'), address)
    assert.equal(og('locale'), page.ogLocale)
    assert.equal(og('image:alt'), page.image.alt)
    assert.equal(og('image'), at(page.image.src))
    assert.deepEqual(pngSize(fileOf(page.image.src)), [Number(og('image:width')), Number(og('image:height'))])
    assert.deepEqual(pngSize(fileOf(page.image.src)), [1200, 630])
    assert.equal(one(meta(html, 'name', 'twitter:card'), 'twitter:card'), 'summary_large_image')
  })

  test(`${page.path} describes the app and its questions as data`, () => {
    const graph = one(data(html), 'data block')['@graph']
    const of = (type) => one(graph.filter((item) => item['@type'] === type), type)
    assert.equal(of('WebSite').url, at(fallback.path))
    const app = of('SoftwareApplication')
    assert.equal(app.url, address)
    assert.equal(app.description, page.meta.description)
    assert.deepEqual(app.sameAs, [REPO_URL])
    // The app is not released: no price, no rating and no download address may be claimed (README, 'When the app is out').
    for (const claim of ['offers', 'aggregateRating', 'review', 'downloadUrl', 'installUrl']) {
      assert.equal(app[claim], undefined, `the app is not released yet, and the data says "${claim}"`)
    }
    const questions = of('FAQPage').mainEntity.map((item) => ({ q: item.name, a: item.acceptedAnswer.text }))
    assert.deepEqual(questions, page.faq.items)
    // the questions the data names are the ones a reader sees
    const seen = inside(html, 'summary').map(words)
    assert.deepEqual(seen, page.faq.items.map((item) => item.q))
  })

  test(`${page.path}: every link leads somewhere`, () => everyLinkLeadsSomewhere(html))

  test(`${page.path}: a link to another country’s page says where it leads, in the words of this page`, () => {
    const others = pages.filter((other) => other.path !== page.path)
    for (const other of others) {
      const to = anchors(html).filter((link) => link.attributes.href === other.path)
      assert.ok(to.length > 0, `no link to ${other.path}`)
      for (const link of to) {
        assert.equal(link.attributes.hreflang, other.hreflang)
        // the words of the link are in the language of this page, so they are not marked as another one
        assert.equal(link.attributes.lang, undefined)
        assert.equal(link.text, page.ui.pages[other.path])
      }
    }
  })

  test(`${page.path}: a picture of the app is one sentence for a screen reader`, () => {
    const phones = tags(html).filter((tag) => (tag.attributes.class ?? '').split(' ').includes('phone'))
    assert.equal(phones.length, 1 + page.how.steps.length)
    const said = phones.map((tag) => tag.attributes)
    assert.deepEqual(said.map((phone) => phone.role), said.map(() => 'img'))
    assert.deepEqual(said.map((phone) => phone['aria-label']), [page.hero.phone, ...page.how.steps.map((step) => step.phone)])
  })
}

test('the page for an address that does not exist stays out of search results', () => {
  const html = read('/404.html')
  assert.deepEqual(named(html, 'meta').filter((tag) => tag.name === 'robots').map((tag) => tag.content), ['noindex'])
  assert.equal(named(html, 'link').filter((tag) => tag.rel === 'canonical' || tag.rel === 'alternate').length, 0)
  assert.equal(data(html).length, 0)
  assert.equal(words(one(inside(html, 'h1'), 'h1')), fallback.notFound.title)
  // it can be shown at any address, so its links start from the top of the site (or stay on the page: #main)
  const ids = new Set(tags(html).map((tag) => tag.attributes.id).filter(Boolean))
  for (const { href } of named(html, 'a')) {
    if (href.startsWith('#')) assert.ok(ids.has(href.slice(1)), `nothing on the page is called ${href}`)
    else assert.match(href, /^(\/|https:\/\/)/, `${href} would lead nowhere from another address`)
  }
  // it is the main page's, and offers the way to every other country's page in the main page's words
  for (const other of pages.filter((page) => page !== fallback)) {
    const to = anchors(html).filter((link) => link.attributes.href === other.path)
    assert.ok(to.length > 0, `no link to ${other.path}`)
    for (const link of to) assert.equal(link.text, fallback.ui.pages[other.path])
  }
})

test('the sitemap lists every page with its other languages, and nothing else', () => {
  const xml = read('/sitemap.xml')
  const entries = inside(xml, 'url')
  // the country pages, then the pages of the privacy policy (policy.test.mjs reads what those name)
  assert.deepEqual(entries.map((entry) => one(inside(entry, 'loc'), 'loc')), [...pages, ...policyPages].map((page) => at(page.path)))
  for (const entry of entries.slice(0, pages.length)) {
    const alternates = named(entry, 'xhtml:link').map((link) => [link.hreflang, link.href])
    assert.deepEqual(alternates, [...pages.map((page) => [page.hreflang, at(page.path)]), ['x-default', at(fallback.path)]])
  }
})

test('robots.txt lets every page be read and names the sitemap', () => {
  const lines = read('/robots.txt').trim().split(/\n+/)
  assert.deepEqual(lines, ['User-agent: *', 'Allow: /', `Sitemap: ${at('/sitemap.xml')}`])
})

test('the addresses of the pages are the ones the site promises', () => {
  // '/' is the main page, the page of the United States; every other country's page is '/<language>/' or
  // '/<language>-<country>/'. Addresses are never renamed once they are public.
  assert.equal(fallback.path, '/')
  assert.equal(new Set(pages.map((page) => page.path)).size, pages.length)
  assert.equal(new Set(pages.map((page) => page.hreflang)).size, pages.length)
  for (const page of pages) assert.match(page.path, /^\/([a-z]{2}(-[a-z]{2})?\/)?$/)
})
