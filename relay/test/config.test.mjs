import assert from 'node:assert/strict'
import { readFileSync, readdirSync } from 'node:fs'
import { test } from 'node:test'

const read = (path) => readFileSync(new URL(path, import.meta.url), 'utf8')

/** A small reader for the few shapes wrangler.toml uses: [table] and [[list]] headers and key = value lines. */
function toml(text) {
  const tables = { '': {} }
  let current = tables['']
  for (const raw of text.split('\n')) {
    const line = raw.trim()
    if (line === '' || line.startsWith('#')) continue
    const list = /^\[\[([A-Za-z0-9_.]+)\]\]$/.exec(line)
    const header = /^\[([A-Za-z0-9_.]+)\]$/.exec(line)
    if (list) {
      current = {}
      ;(tables[list[1]] ??= []).push(current)
      continue
    }
    if (header) {
      current = tables[header[1]] ??= {}
      continue
    }
    const pair = /^([A-Za-z0-9_]+)\s*=\s*(.+)$/.exec(line)
    assert.ok(pair, 'a line this test cannot read: ' + raw)
    current[pair[1]] = JSON.parse(pair[2])
  }
  return tables
}

test('the relay is put up with every kind of log turned off', () => {
  const config = toml(read('../wrangler.toml'))
  // Cloudflare keeps logs of a new Worker unless it is told not to; they hold the address and headers of requests.
  assert.equal(config.observability?.enabled, false)
  assert.equal(config['observability.logs']?.enabled, false)
  assert.equal(config['observability.logs']?.invocation_logs, false)
  assert.equal(config[''].logpush, false)
  assert.equal(config[''].main, 'src/worker.mjs')
  // The tool that puts it up sends no usage figures either.
  assert.equal(config[''].send_metrics, false)
  // Nothing that could keep data is bound to it: no database, no key-value store, no queue, no analytics.
  for (const table of Object.keys(config)) {
    assert.ok(['', 'observability', 'observability.logs', 'routes', 'vars'].includes(table), 'an unexpected table: ' + table)
  }
  assert.deepEqual(Object.keys(config['']).sort(), ['compatibility_date', 'logpush', 'main', 'name', 'preview_urls', 'send_metrics', 'workers_dev'])
})

test('the relay has one address, and it is the one the app sends to', () => {
  const config = toml(read('../wrangler.toml'))
  assert.deepEqual(config.routes, [{ pattern: 'give.pickyrelay.com', custom_domain: true }])
  // Neither the workers.dev address nor an address for each upload: an app knows one address, and it is in every released app.
  assert.equal(config[''].workers_dev, false)
  assert.equal(config[''].preview_urls, false)
  // The app is built with brands/default/brand.json: the address, the repository and the bot are the same there.
  const give = JSON.parse(read('../../brands/default/brand.json')).give
  assert.equal(give.relayUrl, `https://${config.routes[0].pattern}`)
  assert.equal(give.repository, config.vars.GITHUB_REPOSITORY)
  assert.equal(give.githubClientId, config.vars.GITHUB_CLIENT_ID)
})

test('no secret is written in the settings file', () => {
  const config = toml(read('../wrangler.toml'))
  assert.deepEqual(Object.keys(config.vars).sort(), ['GITHUB_CLIENT_ID', 'GITHUB_REPOSITORY', 'HOURLY_CAP'])
  assert.ok(!read('../wrangler.toml').includes('PRIVATE KEY-----'))
})

test('the program writes nothing down and keeps nothing: its source has no way to', () => {
  const dir = new URL('../src/', import.meta.url)
  const files = readdirSync(dir).filter((name) => name.endsWith('.mjs'))
  assert.deepEqual(files.sort(), ['contribution.mjs', 'github.mjs', 'relay.mjs', 'worker.mjs'])
  for (const name of files) {
    const source = readFileSync(new URL(name, dir), 'utf8')
    for (const word of ['console.', 'caches.', 'localStorage', 'waitUntil', 'env.KV', 'env.DB', '.put(', 'node:fs', 'process.']) {
      assert.ok(!source.includes(word), `${name} uses ${word}`)
    }
    // Nothing is imported but the relay's own files: no package to trust, none to install.
    for (const match of source.matchAll(/from\s+'([^']+)'/g)) assert.ok(match[1].startsWith('./'), `${name} imports ${match[1]}`)
  }
})

test('the address of the phone and its headers are read nowhere', () => {
  for (const name of ['relay.mjs', 'github.mjs', 'worker.mjs', 'contribution.mjs']) {
    const source = read('../src/' + name)
    const read_ = [...source.matchAll(/headers\.get\('([^']+)'\)/g)].map((m) => m[1])
    for (const header of read_) assert.ok(['Content-Type', 'Content-Length'].includes(header), `${name} reads the header ${header}`)
    assert.ok(!/request\.cf\b/.test(source), `${name} reads request.cf`)
    assert.ok(!source.includes('CF-Connecting-IP') && !source.includes('X-Forwarded-For'), name)
  }
})
