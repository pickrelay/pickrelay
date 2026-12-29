// How the site is hosted, read from the three files that settle it: wrangler.toml (what Cloudflare is told to do),
// public/_headers (the headers Cloudflare adds to what it serves) and public/_redirects (the addresses it sends on).
// The tests and tools/check-live.mjs read them here.
import { readFileSync } from 'node:fs'

const file = (path) => readFileSync(new URL(path, import.meta.url), 'utf8')

// A small reader for the few shapes wrangler.toml uses: [table] and [[list]] headers and key = value lines.
export function settings(text = file('../wrangler.toml')) {
  const tables = { '': {} }
  let current = tables['']
  for (const raw of text.split('\n')) {
    const line = raw.trim()
    if (line === '' || line.startsWith('#')) continue
    const list = /^\[\[([A-Za-z0-9_.]+)\]\]$/.exec(line)
    const table = /^\[([A-Za-z0-9_.]+)\]$/.exec(line)
    if (list) {
      current = {}
      ;(tables[list[1]] ??= []).push(current)
    } else if (table) {
      current = tables[table[1]] ??= {}
    } else {
      const pair = /^([A-Za-z0-9_]+)\s*=\s*(.+)$/.exec(line)
      if (!pair) throw new Error(`wrangler.toml has a line this reader cannot read: ${raw}`)
      current[pair[1]] = JSON.parse(pair[2])
    }
  }
  return tables
}

// The one address the site is served at: the route Cloudflare is given.
export function address(config = settings()) {
  const routes = config.routes ?? []
  if (routes.length !== 1) throw new Error('wrangler.toml names one route: the address of the site')
  return `https://${routes[0].pattern}`
}

// A headers file, read: [{ path: '/*', headers: { Name: 'value' } }]. A path starts at the margin, its headers are
// indented under it, and a line that starts with # is a note.
export function headerRules(text = file('../public/_headers')) {
  const rules = []
  for (const raw of text.split('\n')) {
    if (raw.trim() === '' || raw.trimStart().startsWith('#')) continue
    if (!/^\s/.test(raw)) {
      rules.push({ path: raw.trim(), headers: {} })
      continue
    }
    const pair = /^\s+([A-Za-z0-9-]+):\s*(.+?)\s*$/.exec(raw)
    if (!pair || rules.length === 0) throw new Error(`_headers has a line this reader cannot read: ${raw}`)
    rules.at(-1).headers[pair[1]] = pair[2]
  }
  return rules
}

// Whether a rule covers a path: a rule that ends in * covers everything under it.
export const covers = (rule, path) => (rule.path.endsWith('*') ? path.startsWith(rule.path.slice(0, -1)) : rule.path === path)

// The headers a path is served with: every rule that covers it adds its own.
export const headersFor = (rules, path) => Object.assign({}, ...rules.filter((rule) => covers(rule, path)).map((rule) => rule.headers))

// A redirects file, read: [{ from: '/guide/', to: 'https://…', status: 302 }]. One rule a line, and a line that starts
// with # is a note. (Cloudflare takes a line without a number for a 302; here the number is always written.)
export function redirectRules(text = file('../public/_redirects')) {
  const rules = []
  for (const raw of text.split('\n')) {
    if (raw.trim() === '' || raw.trimStart().startsWith('#')) continue
    const parts = /^(\S+)\s+(\S+)\s+(\d{3})\s*$/.exec(raw)
    if (!parts) throw new Error(`_redirects has a line this reader cannot read: ${raw}`)
    rules.push({ from: parts[1], to: parts[2], status: Number(parts[3]) })
  }
  return rules
}
