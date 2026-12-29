// What the hosting is told: the settings Cloudflare is given (wrangler.toml), the headers it adds to what it serves
// (public/_headers) and the addresses it sends on (public/_redirects), the last two built into dist-test/.
// Nothing here goes online: tools/check-live.mjs reads the published site.
import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { test } from 'node:test'

import { REPO_URL } from '../src/site.mjs'
import { address, covers, headerRules, headersFor, redirectRules, settings } from '../tools/hosting.mjs'
import { dist, fileOf, repo } from './support/built.mjs'

const config = settings()
const own = (name) => readFileSync(new URL(`../public/${name}`, import.meta.url), 'utf8')
const brand = JSON.parse(readFileSync(repo('brands/default/brand.json'), 'utf8'))

test('the site is put up as files only: no program runs for a visitor', () => {
  assert.equal(config[''].main, undefined, 'a program would answer the requests')
  assert.deepEqual(config.assets, { directory: './dist', html_handling: 'auto-trailing-slash', not_found_handling: '404-page' })
  // Nothing that could keep data is bound to it: no database, no key-value store, no queue, no analytics.
  assert.deepEqual(Object.keys(config).sort(), ['', 'assets', 'observability', 'observability.logs', 'routes'])
  assert.deepEqual(Object.keys(config['']).sort(), ['compatibility_date', 'logpush', 'name', 'preview_urls', 'send_metrics', 'workers_dev'])
})

test('the site has one address', () => {
  assert.deepEqual(config.routes, [{ pattern: 'pickyrelay.com', custom_domain: true }])
  assert.equal(address(), 'https://pickyrelay.com')
  // neither the workers.dev address nor an address for each upload: the same pages would be found twice
  assert.equal(config[''].workers_dev, false)
  assert.equal(config[''].preview_urls, false)
})

test('no record of the visits is kept, and the tool that puts the site up sends no usage figures', () => {
  assert.equal(config.observability.enabled, false)
  assert.equal(config['observability.logs'].enabled, false)
  assert.equal(config['observability.logs'].invocation_logs, false)
  assert.equal(config[''].logpush, false)
  assert.equal(config[''].send_metrics, false)
})

test('the headers file and the redirects file are built into the site, and they are the ones of this folder', () => {
  for (const name of ['_headers', '_redirects']) {
    assert.ok(existsSync(dist(name)), `dist-test/${name} is missing: Cloudflare reads it from the built site`)
    assert.equal(readFileSync(dist(name), 'utf8'), own(name))
  }
})

test('every page is served with the headers a page cannot say itself', () => {
  const rules = headerRules()
  for (const path of ['/', '/ko/', '/no-such-page', '/og.png', '/_astro/site.css']) {
    const headers = headersFor(rules, path)
    // no other site may show these pages inside its own
    assert.equal(headers['Content-Security-Policy'], "frame-ancestors 'none'", path)
    assert.equal(headers['X-Content-Type-Options'], 'nosniff', path)
    assert.equal(headers['Referrer-Policy'], 'strict-origin-when-cross-origin', path)
    // https only, for a year. Not for the names under this one: what is served there is not this site's to promise.
    assert.equal(headers['Strict-Transport-Security'], 'max-age=31536000', path)
  }
})

test('only the files whose names change with their content are kept for long', () => {
  const rules = headerRules()
  assert.equal(headersFor(rules, '/_astro/site.css')['Cache-Control'], 'public, max-age=31536000, immutable')
  // a page, a picture or the sitemap keeps its name when it changes: Cloudflare's own answer (ask again every time) stays
  for (const path of ['/', '/ko/', '/og.png', '/icon.svg', '/sitemap.xml', '/robots.txt', '/fonts/OFL.txt']) {
    assert.equal(headersFor(rules, path)['Cache-Control'], undefined, path)
  }
})

test('the headers file stays inside what Cloudflare reads', () => {
  const text = own('_headers')
  const rules = headerRules(text)
  assert.ok(rules.length <= 100, 'Cloudflare reads at most 100 rules')
  for (const line of text.split('\n')) assert.ok(line.length <= 2000, 'Cloudflare reads at most 2,000 letters of a line')
  // Two rules that cover the same path do not set the same header: Cloudflare would join the two values.
  for (const rule of rules) {
    for (const other of rules) {
      if (rule === other || !covers(other, rule.path.replace(/\*$/, 'x'))) continue
      for (const name of Object.keys(rule.headers)) assert.ok(!(name in other.headers), `${name} is set by ${rule.path} and ${other.path}`)
    }
  }
})

test('the redirects file stays inside what Cloudflare reads', () => {
  const text = own('_redirects')
  const rules = redirectRules(text)
  assert.ok(rules.length <= 2000, 'Cloudflare reads at most 2,000 rules')
  for (const line of text.split('\n')) assert.ok(line.length <= 1000, 'Cloudflare reads at most 1,000 letters of a line')
  assert.equal(new Set(rules.map((rule) => rule.from)).size, rules.length, 'an address has two rules: Cloudflare leaves out the second')
  // every address is written out: a * or a :name would be read as a pattern, and could cover pages of the site
  for (const { from } of rules) assert.match(from, /^(\/[a-z0-9-]+)+\/?$/, `${from} is not one address, written out`)
})

test('an address that is sent on hides no page, and is sent on with its last / and without it', () => {
  const rules = redirectRules()
  for (const { from, to, status } of rules) {
    const bare = from.replace(/\/$/, '')
    // a rule wins over a page at the same address: nobody would ever see that page
    assert.ok(!existsSync(fileOf(`${bare}/`)), `${bare}/ is a page of the site, and a line of _redirects hides it`)
    // Cloudflare matches an address letter by letter
    for (const form of [bare, `${bare}/`]) assert.equal(rules.find((rule) => rule.from === form)?.to, to, `${form} is not sent on to where ${from} is`)
    // 'for now': a browser keeps a 301 or a 308, and would go to the old place after the rule has changed
    assert.equal(status, 302, `${from} is sent on with ${status}`)
  }
})

// What a line of _redirects leads to, as a file of this repository. (The address of the repository is written in
// src/site.mjs, and once more in that file, which Cloudflare reads as it is.)
const FILES = `${REPO_URL}/blob/main/`

test('an address that is sent on leads to a file of the repository that is there', () => {
  for (const { from, to } of redirectRules()) {
    assert.ok(to.startsWith(FILES), `${from} leads to ${to}, which is not a file of ${REPO_URL}`)
    assert.ok(existsSync(repo(to.slice(FILES.length))), `${from} leads to ${to}, and the repository has no such file`)
  }
})

test('the addresses the app opens for its guide are answered, in the language of the app', () => {
  // brands/default/brand.json, about.guideUrl: an address for every language that has a guide of its own, and "default"
  // for all the others, which read it in English. These two are inside every released app from version code 2 on, whatever
  // that file says later: never renamed, never taken away.
  const given = brand.about?.guideUrl ?? {}
  assert.equal(given.default, `${address()}/guide/google-sheets/`)
  assert.equal(given.ko, `${address()}/ko/guide/google-sheets/`)
  for (const [language, url] of Object.entries(given)) {
    assert.ok(url.startsWith(`${address()}/`), `${url} is not an address of this site`)
    const path = url.slice(address().length)
    const rule = redirectRules().find(({ from }) => from === path)
    if (!rule) {
      // a guide with a page of its own here
      assert.ok(existsSync(fileOf(path)), `the app opens ${url}: no page is there, and no line of _redirects sends it on`)
      continue
    }
    const [title] = readFileSync(repo(rule.to.slice(FILES.length)), 'utf8').split('\n')
    assert.equal(/[가-힣]/.test(title), language === 'ko', `${url} leads to "${title}"`)
  }
})

test('the page for an address that does not exist is where Cloudflare looks for it', () => {
  assert.ok(existsSync(dist('404.html')))
})
