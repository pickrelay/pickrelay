// The United Kingdom: what a phone there shows in the app, and the example its page tells.
// Everything a page draws that differs from country to country is in these files, never in a component.
// (GB is the code Android gives the country; people, and the address of the page, say UK.)
//
// There is no recipe for UK banks yet. So the screens are the ones of custom setup, and the example goes out as it
// arrived (raw.v1): nothing here says the app sorts a UK notification into fields.
//
// The example is an app notification. Its wording is the one Starling shows for money received on its own page
// (https://www.starlingbank.com/features/instant-notifications/, the picture of a lock screen, read 2026-12-27):
// the account, a dot, then "You received £<amount> from <name> (<reference>)". The name, the amount and the
// reference are made up, and the page says so.
// The picture is of an iPhone: one line under the name of the app. The picture of an Android lock screen on the
// app's page on Google Play shows one line too ("You spent …"). Whether an Android phone also gets a title is not
// known, so the example has none; the code on the page reads the text only.
import { address } from '../app-texts.mjs'
import { suggestedIn } from '../lib/recipes.mjs'

// The app the example comes from: its package name and title on Google Play (checked 2026-12-27; what follows the
// dash of "Starling - Mobile Banking" is left out), and the name a phone shows for it.
const app = { id: 'com.starlingbank.android', title: 'Starling', name: 'Starling' }

export const example = {
  lang: 'en',
  source: 'push',
  app: app.id,
  title: null,
  // (short enough for its line of the request to fit the block of code on the page: lib/code.mjs)
  text: 'Business • You received £85.00 from Jo Lee (2087)',
  // a morning in London, in June (British Summer Time, UTC+1)
  receivedAt: '2026-06-12T10:42:19+01:00',
  // the same moment in seconds since 1970, as the X-PickyRelay-Timestamp header carries it
  timestamp: 1781257339,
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

// Banks and payment apps people in the United Kingdom use, for the table of the page. Read on 2026-12-27, and
// nothing about what a notification looks like:
//   paidIn — the bank itself says that its app tells you when money comes into your account. Where it says so:
//              Barclays     barclays.co.uk/ways-to-bank/mobile-banking-services/alerts/
//              HSBC UK      hsbc.co.uk/ways-to-bank/mobile/ and …/mobile/money-management/
//              Lloyds Bank  its app's page on Google Play (the bank's own description)
//              NatWest      natwest.com/support-centre/bank-accounts-and-supporting-information/general/what-are-transaction-notifications.html
//              Monzo        its app's page on Google Play (the bank's own description)
//              Starling     starlingbank.com/features/instant-notifications/
//            Revolut, Wise and PayPal are apps people are paid through: nothing is said about what they notify.
//   texts  — the bank says that an alert about money coming in can also come by text message. Only Barclays
//            does (the same page: alerts come by text as standard, or as notifications from its app).
//            Other banks send texts about other things (a balance, an overdraft); those are not listed.
//   app    — the package name and the title on Google Play as a reader in the United Kingdom sees it
//            (play.google.com/store/apps/details?id=<id>&hl=en_GB&gl=GB); what follows a dash in a title
//            ("Monzo Bank - Mobile Banking", "Revolut — Banking & Beyond") is left out
// Not listed, because their own pages do not say that an alert comes when money arrives (the pages read:
// santander.co.uk/personal/support/understanding-our-services/account-alerts,
// nationwide.co.uk/current-accounts/help/text-alerts): Santander, Nationwide.
// Before adding a bank or an app, read both on its own pages: a name from memory is not enough
// (CLAUDE.md: package names only as Google Play shows them).
export const sources = [
  { name: 'Barclays', paidIn: true, texts: true, app: { id: 'com.barclays.android.barclaysmobilebanking', title: 'Barclays' } },
  { name: 'HSBC UK', paidIn: true, texts: false, app: { id: 'uk.co.hsbc.hsbcukmobilebanking', title: 'HSBC UK Mobile Banking' } },
  { name: 'Lloyds Bank', paidIn: true, texts: false, app: { id: 'com.grppl.android.shell.CMBlloydsTSB73', title: 'Lloyds Mobile Banking' } },
  { name: 'NatWest', paidIn: true, texts: false, app: { id: 'com.rbs.mobile.android.natwest', title: 'NatWest Mobile Banking' } },
  { name: 'Monzo', paidIn: true, texts: false, app: { id: 'co.uk.getmondo', title: 'Monzo Bank' } },
  { name: 'Starling Bank', paidIn: true, texts: false, app: { id: app.id, title: app.title } },
  { name: 'Revolut', paidIn: false, texts: false, app: { id: 'com.revolut.revolut', title: 'Revolut' } },
  { name: 'Wise', paidIn: false, texts: false, app: { id: 'com.transferwise.android', title: 'Wise' } },
  { name: 'PayPal', paidIn: false, texts: false, app: { id: 'com.paypal.android.p2pmobile', title: 'PayPal' } },
]

export default {
  code: 'GB',
  // what Android calls the country, in the language of the phone
  name: { en: 'United Kingdom' },
  // the app is on Google Play, but not open in this country yet
  onPlay: false,
  // the recipes the app's first screen suggests here: only the one that is for every country
  suggested: suggestedIn('GB'),
  // no recipe of its own, so the three screens of "how" are the ones of custom setup
  recipe: null,
  // The line that leaves on the app's first screen: the one of the app's example for the United Kingdom
  // (recipes/gb/example.json), which test/app-texts.test.mjs holds this file to.
  sample: { lang: 'en', heroLine: 'You received £85.00' },
  // The hours under the chart of the home screen, as Android writes them on a phone set to this country: the
  // 24-hour clock (Times.hour in the app). Noon is left out on the home screen, where it would touch 'Now'.
  hours: { midnight: '00:00', noon: '12:00', noonOnHome: false },
  example,
  body,
  // the fields a server reads first; the request on the page shows these in blue
  readFromText: ['app', 'text', 'receivedAt'],
  // how the sender of the example is written on a phone here: the name of the app
  sender: app.name,
  // What this phone has saved, app by app, as the app's screen 8 lists it: the names a phone here shows (each is
  // how the app's title on Google Play begins, read 2026-12-27), how many notifications each sent and when the last
  // one came. `on` is an app whose notifications are sent.
  saved: {
    total: 412,
    apps: 23,
    rows: [
      { name: 'WhatsApp', count: 186, when: 'just now' },
      { name: 'Gmail', count: 64, when: '12 minutes ago' },
      { name: 'Instagram', count: 58, when: '1 hour ago' },
      { name: app.name, count: 31, when: '56 minutes ago', on: true },
      { name: 'PayPal', count: 22, when: '3 minutes ago', on: true },
      { name: 'BBC News', count: 19, when: '3 hours ago' },
      { name: 'Deliveroo', count: 6, when: 'yesterday' },
    ],
  },
  sources,
  // Words that belong to this country only. No page of another country may show one of them (test/content.test.mjs).
  marks: ['Starling', 'Monzo', 'Barclays', 'NatWest', 'Lloyds', 'HSBC', 'BBC News', 'Open Banking', '£'],
}
