import { defineConfig } from 'astro/config'

// The address the pages are published at. Canonical links, hreflang links, the sitemap and robots.txt are all made
// from it, so a build that guessed it would publish wrong addresses. A build without it stops instead.
//   PICKYRELAY_SITE_URL=https://example.org npm run build
const site = process.env.PICKYRELAY_SITE_URL
const building = process.argv.includes('build')

if (building && !site) {
  throw new Error('Set PICKYRELAY_SITE_URL to the address the pages are published at (www/README.md).')
}

export default defineConfig({
  site: site ?? 'http://localhost:4321',
  trailingSlash: 'always',
  compressHTML: true,
  devToolbar: { enabled: false },
  build: {
    format: 'directory',
    // Styles go out as files. The pages forbid inline styles and every script (Content-Security-Policy in Base.astro).
    inlineStylesheets: 'never',
  },
  vite: {
    // The pages read the recipes of this repository (../recipes) to list what is covered.
    server: { fs: { allow: ['..'] } },
    // Every file stays a file. A small one written into the styles as a data: address (a font of a few letters)
    // would be refused by the pages' own Content-Security-Policy, which loads fonts from this site only.
    build: { assetsInlineLimit: 0 },
  },
})
