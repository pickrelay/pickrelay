// The page for people in the United Kingdom. It is written, not translated from the page of the United States: the
// banks and apps of that country, the way its banks tell a phone about money coming in (a notification from the
// bank's app, rarely a text), and its English (pounds, 12 Jun, 10:42, "grey", "reference", "bank transfer").
// Nothing of another country is shown here: no letter of another script, no bank or example from elsewhere
// (test/content.test.mjs looks for them).
//
// There is no recipe for UK banks yet. So this page never says the app sorts a UK notification into fields: it shows
// the notification going out as it arrived, and the screens are the ones of custom setup.
//
// UK banks call what their app sends a "notification"; "alert" is their word for texts about a balance or an
// overdraft. So this page says "notification" for the first and "text" for the second.
// "SMS" is the word people search with, so the page says "texts (SMS)" once, early; the app itself says "texts".
// Only the fields whose names end in Html may hold markup (a link, strong words). Everything else comes out as written.
// The words inside the phones are not here: they are the app's own words, in app-texts.mjs.
import gb, { sources } from '../countries/gb.mjs'
import { LINKS, MIN_ANDROID, REPO_URL, STATUS_URL } from '../site.mjs'

export default {
  path: '/uk/',
  country: gb,
  // the language of the app's words in the phones; the page itself is written in British English (hreflang)
  lang: 'en',
  hreflang: 'en-GB',
  ogLocale: 'en_GB',
  appName: 'PickyRelay',
  image: { src: '/og-uk.png', alt: 'PickyRelay. When you’re paid, your server knows.' },

  meta: {
    title: 'PickyRelay – Forward bank payment notifications to your server',
    description:
      'Open source Android app that sends only the notifications and texts (SMS) you choose, like your bank’s ‘You received £85.00’, to your webhook. No account, no server in between.',
  },

  ui: {
    skip: 'Skip to the content',
    menu: 'On this page',
    more: 'More',
    nav: [
      { href: '#how', text: 'How it works' },
      { href: '#banks', text: 'Banks' },
      { href: '#dev', text: 'Developers' },
      { href: '#faq', text: 'FAQ' },
    ],
    // what the way to the other countries' pages is called, and what the links to them say here
    lands: 'Country',
    pages: { '/': 'United States', '/ko/': 'South Korea' },
    foot: 'The code is Apache-2.0 and the recipes are CC0 1.0. This site has no scripts and no cookies. Bank and app names belong to their owners; PickyRelay isn’t affiliated with any of them.',
    code: 'Code',
    status: 'Status',
    fix: 'Fix this site',
  },

  hero: {
    title: ['When you’re paid,', 'your server knows.'],
    lead: [
      'An Android app that passes on only the app notifications and texts (SMS) you choose to an address you enter. No account, and no server of ours in between.',
    ],
    primary: 'View the code on GitHub',
    secondary: 'See how it works',
    note: 'Not released yet. All of the code is public today.',
    // what a screen reader says for the picture of the phone
    phone: 'PickyRelay’s first screen on a phone in the United Kingdom. What do you want to send? Suggested recipes: Messenger notifications. Below them, Custom setup.',
  },

  what: {
    title: ['Your bank’s app already tells you.', 'Now it tells your server too.'],
    lead: 'When money comes in, your bank’s app sends your phone a notification. PickyRelay passes it on to your server, word for word, seconds after it arrives. A few lines of code there pick out the amount, the name and the reference.',
    text: 'A notification on the phone',
    server: 'What your server receives',
    // the example of the United Kingdom (countries/gb.mjs), said for people
    rows: [
      { k: 'Came as', v: 'App notification' },
      { k: 'App', v: 'Starling' },
      { k: 'Text', v: 'Business • You received £85.00 from Jo Lee (2087)' },
      { k: 'Received', v: '12 Jun, 10:42' },
    ],
    captionHtml:
      'A made-up payment, in the wording Starling shows on <a href="https://www.starlingbank.com/features/instant-notifications/">its instant notifications page</a>. No recipe sorts UK notifications into fields yet, so your server gets the notification as it arrived, and <a href="#dev">a few lines of code</a> read the rest.',
    uses: [
      { title: 'Confirm bank transfers', text: 'A customer pays by bank transfer and your server knows seconds later. Match the reference to the order and mark it paid.' },
      { title: 'Bookkeeping', text: 'Every payment in or out adds a row to your own spreadsheet or database.' },
      { title: 'Rent, subs, deposits', text: 'See who paid and how much, the moment the notification lands.' },
    ],
  },

  how: {
    title: ['Switch on your bank’s app,', 'enter an address. That’s it.'],
    lead: 'You set it up once. The app asks for two things only: to read notifications and to read texts.',
    steps: [
      {
        phone: 'The saved notifications screen. 412 saved notifications from 23 apps, each app with a Send switch. Starling and PayPal are switched on.',
        title: 'Pick what to send',
        text: 'Save notifications on the phone for a few days, then switch on the apps you want. If your bank texts you, pick its texts too.',
      },
      {
        phone: 'The ‘Where should it go?’ screen. Enter your server address and see what will be sent.',
        title: 'Enter where to send',
        text: 'The app shows what will be sent, and you can send a test first.',
      },
      {
        phone: 'The home screen. Sending as usual. Only 6 of today’s 48 alerts left this phone.',
        title: 'Then it runs on its own',
        text: 'No need to open the app again. If a send fails, it tries again.',
      },
    ],
    noteHtml:
      '<b>A recipe makes this one tap.</b> It knows a bank’s apps and the numbers it texts from, so you only choose your bank. There are none for UK banks yet: <a href="#banks">here’s how one starts</a>.',
  },

  control: {
    title: ['Only what you choose is sent.', 'The rest stays on your phone.'],
    caption:
      'This picture is always on the app’s home screen. Tall blue marks are notifications sent to your server; short grey marks are ones that stayed on the phone.',
    facts: [
      ['Account, sign-in', 'None'],
      ['Servers in between', 'None. Straight from your phone to your address'],
      ['Usage statistics, crash reports', 'Never sent'],
      ['Where it sends', 'Only the address you enter. Recipes can’t change it'],
      ['Permissions', 'Reading notifications and texts. No accessibility access'],
      ['Code', 'All public'],
    ],
    keep: {
      title: 'Or just save them',
      text: 'Keep app notifications on this phone without sending anything. See what arrives first, then choose.',
    },
  },

  banks: {
    title: ['Any bank that notifies your phone.', 'These six say theirs does.'],
    lead: 'PickyRelay passes on whatever notification or text reaches your phone, so the only question is whether your bank sends one. Six banks say, on their site or on their app’s Google Play page, that their app tells you when money comes in. If yours does too, it works the same way.',
    head: ['Bank or app', 'Texts', 'App notifications'],
    // in this country the app's notification is the usual way, so it is the column next to the name
    first: 'apps',
    // the rows in two parts: the banks that say their app tells you when money comes in, then the other apps
    groups: [
      { label: 'Banks that say their app tells you when money comes in', size: sources.filter((one) => one.paidIn).length },
      { label: 'Other apps people are paid through', size: sources.filter((one) => !one.paidIn).length },
    ],
    // the table is made from the list of the country (countries/gb.mjs): no bank or app is named here
    rows: sources.map((one) => ({
      name: one.name,
      texts: one.texts ? [{ name: 'Text alerts', sorted: false }] : [],
      apps: [{ name: one.app.title, sorted: false }],
    })),
    notes: [
      ['Original text', 'No recipe yet, so the notification goes out as it arrived. A few lines of code on your server read it.'],
      ['With a recipe', 'It’s sorted into money in or out, amount, name, balance and time, the same way for every bank.'],
      ['App notifications', 'The names are the ones on Google Play. Turn on notifications in the app first, or none will arrive.'],
      ['Texts', 'Listed where the bank says a text can tell you you’ve been paid. To read texts, use the GitHub or F‑Droid version: the Google Play version reads app notifications only.'],
    ],
    missing: {
      title: 'Bank not in the table?',
      text: 'If its app or a text tells you when money arrives, PickyRelay can pass that on today, just as it arrives. To get a recipe started for your bank, contribute a sample from the app: names and numbers are masked before it leaves the phone. The status page shows what’s covered and what’s waiting.',
      button: 'See the status page',
      href: STATUS_URL,
    },
  },

  dev: {
    title: ['What your server receives'],
    lead: 'One request per notification, over HTTPS POST. Add a secret key and every request is signed, so your server can check that it came from your phone.',
    facts: [
      ['The notification', 'In raw: the app or number it came from, its title if it has one, its text and when it arrived.'],
      ['Missing values', 'null. Nothing is guessed.'],
      ['Retries', 'The same eventId. Use it to drop what you already have.'],
      ['Signature', 'HMAC-SHA256. Added only when you set a secret key.'],
      ['Shapes', 'transaction.v1 · message.v1 · raw.v1'],
    ],
    contracts: 'Read the contracts',
    // what a screen reader calls the two pieces of code
    request: 'The request the app sends',
    diy: {
      title: ['Reading the amount, the name', 'and the reference: a few lines'],
      text: 'One regular expression on your server turns the notification into an amount, a name and a reference. Or write the rule as a recipe, and the parsers in the repository (JavaScript and Python) run it for you, and for everyone else with your bank.',
      // The regular expression in the code, the names the code gives to what it finds, and what it finds in the
      // example of the page (countries/gb.mjs): test/example.test.mjs reads the example with it.
      code: 'Code that reads the notification',
      pattern: String.raw`/You received £([\d,]+\.\d\d) from (.+) \((.+)\)$/`,
      names: ['amount', 'name', 'reference'],
      found: ['85.00', 'Jo Lee', '2087'],
    },
  },

  open: {
    title: ['Anyone can make it better'],
    lead: 'Banks change their wording, and no one team can keep up with every bank. So the part that differs from bank to bank lives in files anyone can fix: recipes.',
    ways: [
      { title: 'Contribute a sample', text: 'A few taps in the app. Names and numbers are masked before anything leaves the phone.', href: LINKS.contribution },
      { title: 'Write a recipe', text: 'A JSON file of rules and test texts. It’s CC0, so anyone can use it without conditions.', href: LINKS.recipes },
      { title: 'Fix the code', text: 'The app is Kotlin; the parsers are JavaScript and Python. Apache-2.0.', href: REPO_URL },
      { title: 'Fix this page', text: 'Know how UK banks word their notifications? This page is a file in the repository too.', href: LINKS.www },
    ],
  },

  faq: {
    title: ['Questions'],
    items: [
      {
        q: 'Does PickyRelay see my messages?',
        a: 'No. What you choose goes straight from your phone to the address you entered. There’s no PickyRelay server in between, no account, and no usage statistics or crash reports.',
      },
      {
        q: 'How is this different from Open Banking?',
        a: 'With Open Banking, a regulated firm connects to your bank and reads your account, once you’ve given your consent. PickyRelay never connects to your bank. It only passes on the notification your bank’s app already sends to your phone, straight to the address you entered.',
      },
      {
        q: 'Does it work with bank transfers?',
        a: 'Yes, if your bank tells your phone when one arrives. The six banks in the table say their app notifies you when money comes in. Turn on notifications in your bank’s app, then switch that app on in PickyRelay.',
      },
      {
        q: 'What about PayPal, Revolut or Wise?',
        a: 'They’re apps on your phone like any other: if an app notifies you when you’re paid, PickyRelay can pass that notification on. Turn on notifications in the app first.',
      },
      {
        q: 'Do I need the version that reads texts?',
        a: 'Often not. The banks in the table tell you about money coming in with a notification from their app, and the Google Play version reads those. Barclays also sends alerts by text as standard: to read texts, use the GitHub or F‑Droid version.',
      },
      {
        q: 'What can it read?',
        a: 'App notifications and texts (SMS). It doesn’t use Android’s accessibility access, so it can’t read what’s inside other apps.',
      },
      {
        q: 'Do I need my own server?',
        a: 'You need one HTTPS address. Your own server, a serverless function or a webhook address from an automation tool all work. The repository also has code for receiving into a Google Sheet; it’s still being checked on a real sheet.',
      },
      {
        q: 'Will it send my one-time passcodes?',
        a: 'Only if you choose a sender or an app that sends them, and the app tells you first when that’s the case. You decide.',
      },
      {
        q: 'Does it work on iPhone?',
        a: 'No. iOS doesn’t let an app read texts or other apps’ notifications. PickyRelay is an Android app.',
      },
      { q: 'Which Android versions?', a: `Android ${MIN_ANDROID} and later. No root needed.` },
      { q: 'Is it free?', a: 'Yes. It’s open source: the code is Apache-2.0 and the recipes are CC0 1.0.' },
      {
        q: 'When can I install it?',
        a: 'It isn’t released yet. The code is public, so you can build it yourself today. Releases on GitHub, F‑Droid and Google Play are being prepared.',
      },
    ],
  },

  end: {
    title: ['Not released yet.'],
    lead: 'All of the code is public today. Releases on GitHub, F‑Droid and Google Play are being prepared.',
    primary: 'View the code on GitHub',
    secondary: 'See the status page',
  },

  notFound: {
    title: 'There is no page at this address',
    text: 'It may have moved, or the address may be mistyped.',
    home: 'Go to the first page',
  },
}
