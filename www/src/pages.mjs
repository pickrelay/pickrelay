// Every page of the site: the English main page, then one page for each country.
// A new country is a file in content/, a folder in pages/ and a line here; the language links, hreflang and
// the sitemap follow from this list.
import en from './content/en.mjs'
import ko from './content/ko.mjs'

export const pages = [en, ko]

// The page search engines show when none of the languages fits the reader.
export const fallback = en
