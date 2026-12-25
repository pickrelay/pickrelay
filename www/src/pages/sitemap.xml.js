// The list of pages for search engines. Each page names itself and the same page in the other languages
// (hreflang), exactly as the links in each page's head do.
import { fallback, pages } from '../pages.mjs'

export function GET({ site }) {
  const at = (path) => new URL(path, site).href
  const alternates = [
    ...pages.map((page) => `    <xhtml:link rel="alternate" hreflang="${page.hreflang}" href="${at(page.path)}"/>`),
    `    <xhtml:link rel="alternate" hreflang="x-default" href="${at(fallback.path)}"/>`,
  ].join('\n')
  const urls = pages.map((page) => `  <url>\n    <loc>${at(page.path)}</loc>\n${alternates}\n  </url>`).join('\n')
  const xml = `<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9" xmlns:xhtml="http://www.w3.org/1999/xhtml">
${urls}
</urlset>
`
  return new Response(xml, { headers: { 'Content-Type': 'application/xml; charset=utf-8' } })
}
