// What every page of the site keeps, whatever it is about: nothing runs on it, nothing is styled inline, and every
// link leads somewhere. The country pages (pages.test.mjs) and the pages of the privacy policy (policy.test.mjs)
// are held to the same rules, so the rules are written once, here.
import assert from 'node:assert/strict'
import { existsSync } from 'node:fs'

import { REPO_URL } from '../../src/site.mjs'
import { fileOf, named, repo, tags } from './built.mjs'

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

// A link into the repository leads to a file or a folder that is there, and a reader finds their own language behind it
// where the repository has it: NAME.md is in English, NAME.ko.md in Korean. The project site keeps Korean in /ko/.
export function linksStayInTheLanguage(html, language) {
  const translated = (path) => existsSync(repo(path.replace(/\.md$/, `.${language}.md`)))
  let looked = 0
  for (const { href } of named(html, 'a')) {
    const [address, anchor] = href.split('#')
    if (address === REPO_URL) {
      // the repository itself; a part of its first page is a part of README.md
      if (anchor) assert.ok(!translated('README.md'), `${href} is in English, and README.${language}.md is there`)
    } else if (address.startsWith(`${REPO_URL}/`)) {
      looked++
      const [, kind, path] = address.slice(REPO_URL.length).match(/^\/(blob|tree)\/main\/(.+)$/) ?? assert.fail(`${href} is no file or folder of the repository`)
      assert.ok(existsSync(repo(path)), `${href} leads to nothing in the repository`)
      const shown = kind === 'tree' ? `${path}/README.md` : path
      if (shown.endsWith('.md')) assert.ok(!translated(shown), `${href} is in English, and the repository has it in "${language}"`)
    } else if (new URL(href, 'https://here.test/').hostname.endsWith('.github.io')) {
      looked++
      assert.equal(/\/([a-z]{2})\/status\/$/.exec(address)?.[1] ?? 'en', translated('recipes/STATUS.md') ? language : 'en', href)
    }
  }
  assert.ok(looked > 0, 'the page leads to the repository or the project site')
}
