// The app's own words for its privacy policy, as this site's build reads them from the repository: the table of
// screen texts (docs/화면-글.md) and where to ask (brands/default/brand.json).
//
// Only the pages can import this file: "?raw" is the build's way of reading a file as text. The tests read the
// same two files themselves (test/policy.test.mjs), so what a page shows is held against the files, not against this.
import brand from '../../brands/default/brand.json' with { type: 'json' }
import markdown from '../../docs/화면-글.md?raw'
import { POLICY_FALLBACK, policyOf, tableOf } from './policy.mjs'

const table = tableOf(markdown)

// Where to ask about privacy; the app leaves the part out when its build names no address, and so does the page.
const mail = brand.about?.email ?? null

export const policy = (page) => policyOf(table, mail, page)

// What the app calls its policy, for the link at the foot of every page. A page in a language the app does not
// speak yet names it in English, and is sent to the policy in English.
export const policyName = (lang) => {
  const row = table.get('about_privacy')
  return row[lang] ?? row[POLICY_FALLBACK]
}
