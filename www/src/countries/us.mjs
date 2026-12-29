// The United States: what a phone there shows in the app, and the example its page tells.
// Everything a page draws that differs from country to country is in these files, never in a component.
//
// There is no recipe for US banks yet. So the screens are the ones of custom setup, and the example goes out as it
// arrived (raw.v1): nothing here says the app sorts a US alert into fields.
//
// The example is an app notification. Its wording is the one U.S. Bank shows for a received Zelle payment on its own
// page (https://www.usbank.com/online-mobile-banking/account-alerts.html, read 2026-12-26): a title, then
// "<name> sent you $<amount>." and a memo. The name, the amount and the memo are made up, and the page says so.
// Whether the phone gets the memo on a line of its own is not known; the code on the page reads it either way.
import { address } from '../app-texts.mjs'
import { suggestedIn } from '../lib/recipes.mjs'

// The app the example comes from: its package name and title on Google Play (checked 2026-12-26), and the short
// name a phone shows for it.
const app = { id: 'com.usbank.mobilebanking', title: 'U.S. Bank Mobile Banking', name: 'U.S. Bank' }

export const example = {
  lang: 'en',
  source: 'push',
  app: app.id,
  title: 'You received a Zelle® payment',
  text: 'Jane Doe sent you $120.00. Memo: Order 1042',
  // an afternoon in New York, in November (UTC−5)
  receivedAt: '2026-11-04T14:14:07-05:00',
  // the same moment in seconds since 1970, as the X-PickyRelay-Timestamp header carries it
  timestamp: 1793819647,
  // the address in the app's sample screens
  address: address.url,
  // the eventId of the contract's own example of an alert chosen by hand (contracts/event/)
  eventId: '01JF8N5H0V2C4E6G8J0M2P4R6V',
  // chosen by hand: no recipe read it
  recipe: null,
}

// The body of the request the app sends for it (contracts/event/). No recipe, so there is no `parsed`.
export const body = {
  schema: 1,
  eventId: example.eventId,
  test: false,
  recipe: null,
  raw: {
    type: 'raw.v1',
    source: example.source,
    from: null,
    app: example.app,
    title: example.title,
    text: example.text,
    receivedAt: example.receivedAt,
    redacted: false,
  },
}

// Banks and payment apps people in the United States use, for the table of the page. Two facts each, read on
// 2026-12-26, and nothing about what an alert looks like:
//   texts — the bank says on its own site that it sends alerts by text message:
//             chase.com/personal/mobile-online-banking/login-alerts
//             info.bankofamerica.com/en/digital-banking/alerts
//             wellsfargo.com/mobile-online-banking/alerts/
//             capitalone.com/help-center/credit-cards/manage-account-settings/
//             citi.com/banking/personal-banking-guide/basic-finance/banking-alerts
//             usbank.com/online-mobile-banking/account-alerts.html
//   app   — the package name and the title on Google Play (play.google.com/store/apps/details?id=<id>);
//           a sign such as ® in a title, and what follows a dash ("PayPal - Pay, Send, Save"), is left out
// Zelle has no app of its own on Google Play: a Zelle payment is announced by the bank.
// Before adding a bank or an app, read both on its own pages: a name from memory is not enough
// (CLAUDE.md: package names only as Google Play shows them).
export const sources = [
  { name: 'Chase', texts: true, app: { id: 'com.chase.sig.android', title: 'Chase Mobile' } },
  { name: 'Bank of America', texts: true, app: { id: 'com.infonow.bofa', title: 'Bank of America Mobile Banking' } },
  { name: 'Wells Fargo', texts: true, app: { id: 'com.wf.wellsfargomobile', title: 'Wells Fargo Mobile' } },
  { name: 'Capital One', texts: true, app: { id: 'com.konylabs.capitalone', title: 'Capital One Mobile' } },
  { name: 'Citi', texts: true, app: { id: 'com.citi.citimobile', title: 'Citi Mobile' } },
  { name: 'U.S. Bank', texts: true, app: { id: app.id, title: app.title } },
  { name: 'Venmo', texts: false, app: { id: 'com.venmo', title: 'Venmo' } },
  { name: 'Cash App', texts: false, app: { id: 'com.squareup.cash', title: 'Cash App' } },
  { name: 'PayPal', texts: false, app: { id: 'com.paypal.android.p2pmobile', title: 'PayPal' } },
]

export default {
  code: 'US',
  // what Android calls the country, in the language of the phone
  name: { en: 'United States' },
  // the app is on Google Play, but not open in this country yet
  onPlay: false,
  // the recipes the app's first screen suggests here: only the one that is for every country
  suggested: suggestedIn('US'),
  // no recipe of its own, so the three screens of "how" are the ones of custom setup
  recipe: null,
  // The line that leaves on the app's first screen: the one of the app's example for the United States
  // (recipes/us/example.json), which test/app-texts.test.mjs holds this file to.
  sample: { lang: 'en', heroLine: 'You received $120.00' },
  example,
  body,
  // the fields a server reads first; the request on the page shows these in blue
  readFromText: ['app', 'title', 'text', 'receivedAt'],
  // how the sender of the example is written on a phone here: the name of the app
  sender: app.name,
  // What this phone has saved, app by app, as the app's screen 8 lists it: the names a phone here shows, how many
  // notifications each sent and when the last one came. `on` is an app whose notifications are sent.
  saved: {
    total: 412,
    apps: 23,
    rows: [
      { name: 'WhatsApp', count: 186, when: 'just now' },
      { name: 'Gmail', count: 64, when: '12 minutes ago' },
      { name: 'Instagram', count: 58, when: '1 hour ago' },
      { name: app.name, count: 31, when: '56 minutes ago', on: true },
      { name: 'Venmo', count: 22, when: '3 minutes ago', on: true },
      { name: 'Calendar', count: 19, when: '3 hours ago' },
      { name: 'Weather', count: 6, when: 'yesterday' },
    ],
  },
  sources,
  // Words that belong to this country only. No page of another country may show one of them (test/content.test.mjs).
  marks: ['U.S. Bank', 'Zelle', 'Venmo', 'Chase', 'Cash App', 'Jane Doe', '$120', '-05:00'],
}
