// Every page of the site: one for each country. The main page (/) is the page of the United States.
// A new country is a file in countries/, a file in content/, a folder in pages/ and a line here; the links between
// the pages, hreflang and the sitemap follow from this list.
import en from './content/en.mjs'
import ko from './content/ko.mjs'

export const pages = [en, ko]

// The page search engines show when no page fits the reader, and the one the address without a country leads to.
export const fallback = en
