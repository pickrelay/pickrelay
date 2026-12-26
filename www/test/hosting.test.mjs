// What the hosting is told: the settings Cloudflare is given (wrangler.toml) and the headers it adds to what it
// serves (public/_headers, built into dist-test/). Nothing here goes online: tools/check-live.mjs reads the published site.
import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { test } from 'node:test'

import { address, covers, headerRules, headersFor, settings } from '../tools/hosting.mjs'
import { dist } from './support/built.mjs'

const config = settings()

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

test('the headers file is built into the site, and it is the one of this folder', () => {
  assert.ok(existsSync(dist('_headers')), 'dist-test/_headers is missing: Cloudflare reads it from the built site')
  assert.equal(readFileSync(dist('_headers'), 'utf8'), readFileSync(new URL('../public/_headers', import.meta.url), 'utf8'))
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
  const text = readFileSync(new URL('../public/_headers', import.meta.url), 'utf8')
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

test('the page for an address that does not exist is where Cloudflare looks for it', () => {
  assert.ok(existsSync(dist('404.html')))
})
