// The main page: for people in the United States. It is written with the banks, the apps and the alerts of that
// country, in its English (dollars, 2:14 PM, Nov 4). Every other country has a page of its own, also where the
// language is the same (the United Kingdom, Australia): those pages are written, not translated from this one.
// Nothing of another country is shown here: no letter of another script, no bank or example from elsewhere
// (test/content.test.mjs looks for them).
//
// There is no recipe for US banks yet. So this page never says the app sorts a US alert into fields: it shows the
// alert going out as it arrived, and the screens are the ones of custom setup.
//
// "SMS" is the word people search with, so the page says "texts (SMS)" once, early; the app itself says "texts".
// Only the fields whose names end in Html may hold markup (a link, strong words). Everything else comes out as written.
// The words inside the phones are not here: they are the app's own words, in app-texts.mjs.
import us, { sources } from '../countries/us.mjs'
import { LINKS, MIN_ANDROID, REPO_URL, STATUS_URL } from '../site.mjs'

export default {
  path: '/',
  country: us,
  // the language of the app's words in the phones; the page itself is written in American English (hreflang)
  lang: 'en',
  hreflang: 'en-US',
  ogLocale: 'en_US',
  appName: 'PickyRelay',
  image: { src: '/og.png', alt: 'PickyRelay. Your bank alerts, straight to your own server.' },

  meta: {
    title: 'PickyRelay — Forward bank alerts & notifications to your own server',
    description:
      'An open source Android app that forwards only the texts (SMS) and app notifications you choose, like bank and payment alerts, to your own webhook. No account, no server in between.',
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
    pages: { '/uk/': 'United Kingdom', '/ko/': 'South Korea' },
    foot: 'The code is Apache-2.0 and the recipes are CC0 1.0. This site has no scripts and no cookies. Bank and app names belong to their owners; PickyRelay isn’t affiliated with any of them.',
    code: 'Code',
    status: 'Status',
    fix: 'Fix this site',
  },

  hero: {
    title: ['Your bank alerts,', 'straight to your own server.'],
    lead: [
      'An Android app that sends only the texts (SMS) and app notifications you choose to an address you enter. No account, and no server of ours in between.',
    ],
    primary: 'View the code on GitHub',
    secondary: 'See how it works',
    note: 'Not released yet. All of the code is public today.',
    // what a screen reader says for the picture of the phone
    phone: 'PickyRelay’s first screen on a phone in the United States. What do you want to send? Suggested recipes: Messenger notifications. Below them, Custom setup.',
  },

  what: {
    title: ['Your bank already alerts your phone.', 'Now your server hears it too.'],
    lead: 'When money moves, your bank’s app pings you or your bank texts you. PickyRelay passes that alert on to your server, word for word, seconds after it arrives. A few lines of code there pick out the name and the amount.',
    text: 'A notification on the phone',
    server: 'What your server receives',
    // the example of the United States (countries/us.mjs), said for people
    rows: [
      { k: 'Came as', v: 'App notification' },
      { k: 'App', v: 'U.S. Bank Mobile Banking' },
      { k: 'Title', v: 'You received a Zelle® payment' },
      { k: 'Text', v: 'Jane Doe sent you $120.00. Memo: Order 1042' },
      { k: 'Received', v: 'Nov 4, 2:14 PM' },
    ],
    captionHtml:
      'A made-up payment, in the wording U.S. Bank shows on <a href="https://www.usbank.com/online-mobile-banking/account-alerts.html">its alerts page</a>. No recipe sorts US alerts into fields yet, so your server gets the alert as it arrived, and <a href="#dev">a few lines of code</a> read the rest.',
    uses: [
      { title: 'Confirm Zelle and Venmo payments', text: 'Your server knows seconds after a customer pays. Match the payment to the order and mark it paid.' },
      { title: 'Books and budgets', text: 'Every deposit and every charge adds a row to your own spreadsheet or database.' },
      { title: 'Rent, dues, donations', text: 'See who paid and how much, the moment the alert lands.' },
    ],
  },

  how: {
    title: ['Pick your alerts,', 'enter an address. That’s it.'],
    lead: 'You set it up once. The app asks for two things only: to read notifications and to read texts.',
    steps: [
      {
        phone: 'The saved notifications screen. 412 saved notifications from 23 apps, each app with a Send switch. U.S. Bank and Venmo are switched on.',
        title: 'Pick what to send',
        text: 'Save notifications on the phone for a few days, then switch on the apps you want. For texts, pick the sender numbers.',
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
      '<b>A recipe makes this one tap.</b> It knows a bank’s sender numbers and apps, so you only choose your bank. There are none for US banks yet: <a href="#banks">here’s how one starts</a>.',
  },

  control: {
    title: ['Only what you choose leaves.', 'The rest stays on your phone.'],
    caption:
      'This picture is always on the app’s home screen. Tall blue marks are alerts sent to your server; short gray marks are alerts that stayed on the phone.',
    facts: [
      ['Account, sign-in', 'None'],
      ['Servers in between', 'None. Straight from your phone to your address'],
      ['Usage stats, crash reports', 'Never sent'],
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
    title: ['It works with any bank.', 'Recipes come one by one.'],
    lead: 'PickyRelay reads whatever text or app notification reaches your phone, so it doesn’t depend on which bank you use. These are some of the big ones. Yours works the same way.',
    head: ['Bank or app', 'Texts', 'App notifications'],
    // the table is made from the list of the country (countries/us.mjs): no bank or app is named here
    rows: sources.map((one) => ({
      name: one.name,
      texts: one.texts ? [{ name: 'Text alerts', sorted: false }] : [],
      apps: [{ name: one.app.title, sorted: false }],
    })),
    notes: [
      ['Original text', 'No recipe yet, so the alert goes out as it arrived. A few lines of code on your server read it.'],
      ['With a recipe', 'The alert is sorted into money in or out, amount, name, balance and time, the same way for every bank.'],
      ['App notifications', 'The names are the ones on Google Play. Turn on notifications in the app first, or none will arrive.'],
      ['Google Play version', 'It doesn’t read texts (Google Play’s policy). To read texts too, use the GitHub or F‑Droid version.'],
    ],
    missing: {
      title: 'Want your bank sorted into fields?',
      text: 'You can use PickyRelay today with the alert as it arrives. To get a recipe started for your bank, contribute a sample from the app: names and numbers are masked before it leaves the phone. The status page shows what’s covered and what’s waiting.',
      button: 'See the status page',
      href: STATUS_URL,
    },
  },

  dev: {
    title: ['What your server receives'],
    lead: 'One request per alert, over HTTPS POST. Add a secret key and every request is signed, so your server can check that it came from your phone.',
    facts: [
      ['The alert', 'In raw: the app or number it came from, its title, its text and when it arrived.'],
      ['Missing values', 'null. Nothing is guessed.'],
      ['Retries', 'The same eventId. Use it to drop what you already have.'],
      ['Signature', 'HMAC-SHA256. Added only when you set a secret key.'],
      ['Shapes', 'transaction.v1 · message.v1 · raw.v1'],
    ],
    contracts: 'Read the contracts',
    // what a screen reader calls the two pieces of code
    request: 'The request the app sends',
    diy: {
      title: ['Reading the name and the amount', 'takes a few lines of code'],
      text: 'One regular expression on your server turns the alert into a name, an amount and a memo. Or write the rule as a recipe, and the parsers in the repository (JavaScript and Python) run it for you, and for everyone else with your bank.',
      // The regular expression in the code, the names the code gives to what it finds, and what it finds in the
      // example of the page (countries/us.mjs): test/example.test.mjs reads the example with it.
      code: 'Code that reads the alert',
      pattern: String.raw`/^(.+) sent you \$([\d,]+\.\d\d)\.\s+Memo: (.+)$/`,
      names: ['name', 'amount', 'memo'],
      found: ['Jane Doe', '120.00', 'Order 1042'],
    },
  },

  open: {
    title: ['Anyone can make it better'],
    lead: 'Banks change their wording, and no one team can keep up with every bank. So the part that differs from bank to bank lives in files anyone can fix: recipes.',
    ways: [
      { title: 'Contribute a sample', text: 'A few taps in the app. Names and numbers are masked before anything leaves the phone.', href: LINKS.contribution },
      { title: 'Write a recipe', text: 'A JSON file of rules and test texts. It’s CC0, so anyone can use it without conditions.', href: LINKS.recipes },
      { title: 'Fix the code', text: 'The app is Kotlin; the parsers are JavaScript and Python. Apache-2.0.', href: REPO_URL },
      { title: 'Fix this page', text: 'Know how US banks word their alerts? This page is a file in the repository too.', href: LINKS.www },
    ],
  },

  faq: {
    title: ['Questions'],
    items: [
      {
        q: 'Does PickyRelay see my messages?',
        a: 'No. What you choose goes straight from your phone to the address you entered. There’s no PickyRelay server in between, no account, and no usage stats or crash reports.',
      },
      {
        q: 'How is this different from apps that connect to my bank?',
        a: 'A service that connects to your bank reads your account from its own servers. PickyRelay never touches your bank account. It only passes on the alert your bank already sends to your phone, straight to the address you entered.',
      },
      {
        q: 'Does it work with Zelle, Venmo or Cash App?',
        a: 'A Zelle payment is announced by your bank, in its app or by text, so forward your bank’s alerts. Venmo and Cash App are apps on your phone: if an app notifies you when you’re paid, PickyRelay can forward that notification. Turn on notifications in the app first.',
      },
      {
        q: 'What can it read?',
        a: 'Texts (SMS) and app notifications. It doesn’t use Android’s accessibility access, so it can’t read what’s inside other apps.',
      },
      {
        q: 'Do I need my own server?',
        a: 'You need one HTTPS address. Your own server, a serverless function or a webhook address from an automation tool all work. The repository also has code for receiving into a Google Sheet; it’s still being checked on a real sheet.',
      },
      {
        q: 'Will it send my one-time codes?',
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
