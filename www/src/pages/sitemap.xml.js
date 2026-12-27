// The list of pages for search engines. Each page names itself and the same page for other readers (hreflang),
// exactly as the links in each page's head do: a country's page names every country's page, a page of the privacy
// policy names the same policy in the other languages.
import { fallback, pages } from '../pages.mjs'
import { POLICY_FALLBACK, policyPages } from '../policy.mjs'

export function GET({ site }) {
  const at = (path) => new URL(path, site).href
  const link = (hreflang, path) => `    <xhtml:link rel="alternate" hreflang="${hreflang}" href="${at(path)}"/>`
  const url = (path, alternates) => `  <url>\n    <loc>${at(path)}</loc>\n${alternates.join('\n')}\n  </url>`

  const countries = [...pages.map((page) => link(page.hreflang, page.path)), link('x-default', fallback.path)]
  const urls = pages.map((page) => url(page.path, countries))
  for (const page of policyPages) {
    const same = policyPages.filter((other) => other.edition === page.edition)
    const inEnglish = same.find((other) => other.lang === POLICY_FALLBACK)
    urls.push(url(page.path, [...same.map((other) => link(other.lang, other.path)), link('x-default', inEnglish.path)]))
  }
  const xml = `<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9" xmlns:xhtml="http://www.w3.org/1999/xhtml">
${urls.join('\n')}
</urlset>
`
  return new Response(xml, { headers: { 'Content-Type': 'application/xml; charset=utf-8' } })
}
