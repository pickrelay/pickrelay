// What every page of the site keeps, whatever it is about: nothing runs on it, nothing is styled inline, and every
// link leads somewhere. The country pages (pages.test.mjs) and the pages of the privacy policy (policy.test.mjs)
// are held to the same rules, so the rules are written once, here.
import assert from 'node:assert/strict'
import { existsSync } from 'node:fs'

import { fileOf, named, tags } from './built.mjs'

// The policy every page carries (layouts/Base.astro). Changing it is a decision: change it here too.
export const POLICY = "default-src 'none'; style-src 'self'; img-src 'self'; font-src 'self'; base-uri 'none'; form-action 'none'"

export function runsNothing(html) {
  const carried = named(html, 'meta').filter((tag) => tag['http-equiv'] === 'Content-Security-Policy').map((tag) => tag.content)
  assert.deepEqual(carried, [POLICY])
  for (const script of named(html, 'script')) {
    assert.equal(script.type, 'application/ld+json', 'a script that would run')
    assert.equal(script.src, undefined)
  }
  assert.equal(named(html, 'style').length, 0, 'a <style> block')
  for (const { name, attributes } of tags(html)) {
    for (const key of Object.keys(attributes)) {
      assert.notEqual(key, 'style', `<${name}> is styled inline`)
      assert.ok(!key.startsWith('on'), `<${name} ${key}> would run a script`)
    }
    for (const key of ['href', 'src', 'action']) {
      assert.ok(!/^\s*(javascript|data):/i.test(attributes[key] ?? ''), `<${name} ${key}="${attributes[key]}">`)
    }
  }
  for (const name of ['iframe', 'form', 'object', 'embed', 'img']) {
    // (pictures on these pages are drawn with HTML and SVG; an <img> would need a description and a size)
    assert.equal(named(html, name).length, 0, `<${name}>`)
  }
}

// `mail` is the one address a page may offer to write to (mailto:…); a page that names none may offer none.
export function everyLinkLeadsSomewhere(html, mail = null) {
  const ids = new Set(tags(html).map((tag) => tag.attributes.id).filter(Boolean))
  for (const { href } of named(html, 'a')) {
    assert.ok(href, 'a link without an address')
    if (href.startsWith('#')) {
      assert.ok(ids.has(href.slice(1)), `nothing on the page is called ${href}`)
    } else if (href.startsWith('/')) {
      assert.ok(existsSync(fileOf(href)), `${href} is not a page of the site`)
      assert.ok(href.replace(/#.*$/, '').endsWith('/'), `${href}: addresses of pages end in "/"`)
    } else if (href.startsWith('mailto:')) {
      assert.equal(href, `mailto:${mail}`, 'an address to write to that this page was not given')
    } else {
      assert.match(href, /^https:\/\//, `${href}: links out of the site are https`)
    }
  }
  for (const link of named(html, 'link')) {
    if (link.href.startsWith('/')) assert.ok(existsSync(fileOf(link.href)), `${link.href} is not in the built site`)
  }
}
