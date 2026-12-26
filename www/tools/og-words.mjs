// The words of the pictures a shared link shows, taken from the pages themselves so that a picture cannot say
// something its page does not. tools/make-og.py runs this and draws what it prints.
//
//   node tools/og-words.mjs
import { texts } from '../src/app-texts.mjs'
import { pages } from '../src/pages.mjs'

const words = pages.map((page) => ({
  file: page.image.src.replace(/^\//, ''),
  lang: page.lang,
  name: page.appName,
  title: page.hero.title,
  // the line that leaves, as the app's first screen draws it on a phone of the page's country
  flow: texts[page.lang].main_flow.replace('{sample}', page.country.sample.heroLine),
}))

console.log(JSON.stringify(words, null, 2))
