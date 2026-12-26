// The main page, in English, for the whole world. It says what the app is in every country; a country's own page
// (ko.mjs is the first) says it with that country's banks, in that country's language. Those pages are written, not
// translated from this one.
//
// "SMS" is the word people search with, so the page says "texts (SMS)" once, early; the app itself says "texts".
// Only the fields whose names end in Html may hold markup (a link, strong words). Everything else comes out as written.
// The words inside the phones are not here: they are the app's own words, in app-texts.mjs.
import { bank } from '../lib/recipes.mjs'
import { LINKS, MIN_ANDROID, REPO_URL, STATUS_URL } from '../site.mjs'

export default {
  path: '/',
  lang: 'en',
  hreflang: 'en',
  ogLocale: 'en_US',
  // what a link to this page says on the other pages
  label: 'English',
  appName: 'PickyRelay',
  image: { src: '/og.png', alt: 'PickyRelay. Your bank alerts, straight to your own server.' },

  meta: {
    title: 'PickyRelay — Forward bank SMS & app notifications to your own server',
    description:
      'An open source Android app that forwards only the SMS and app notifications you choose, like bank transaction alerts, to your own webhook. No account, no server in between.',
  },

  ui: {
    skip: 'Skip to the content',
    menu: 'On this page',
    more: 'More',
    nav: [
      { href: '#how', text: 'How it works' },
      { href: '#countries', text: 'Countries' },
      { href: '#dev', text: 'Developers' },
      { href: '#faq', text: 'FAQ' },
    ],
    foot: 'The code is Apache-2.0 and the recipes are CC0 1.0. This site has no scripts and no cookies.',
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
    phone: 'PickyRelay’s first screen. What do you want to send? Suggested recipes: Bank transactions, Card payments, Messenger notifications.',
  },

  what: {
    title: ['One bank text becomes', 'one clean record.'],
    lead: 'When money moves, your bank already tells your phone. A recipe picks the amount, the name, the balance and the time out of that text. Banks word it differently; your server always gets the same shape.',
    text: 'A text on the phone',
    server: 'What your server receives',
    // what the recipe read from the example (lib/example.mjs), said for people
    rows: [
      { k: 'Type', v: 'Money in' },
      { k: 'Amount', v: '73,000 KRW' },
      { k: 'Name', v: '홍길동', lang: 'ko' },
      { k: 'Bank', v: 'NH Bank' },
      { k: 'Balance', v: '123,189 KRW' },
      { k: 'Time', v: 'Nov 4, 23:34' },
    ],
    captionHtml:
      'A made-up text in the wording of a Korean bank; the app sends this one when you tap ‘Send a test’. Recipes exist for South Korea so far. <a href="#countries">Everywhere else</a>, your server gets the text as it arrived.',
    uses: [
      { title: 'Confirm bank transfers', text: 'Your server knows seconds after a customer pays. Match the payment to the order and mark it paid.' },
      { title: 'Books and budgets', text: 'Every payment in or out adds a row to your own sheet or database.' },
      { title: 'Dues, deposits, donations', text: 'See who sent how much, by name and amount.' },
    ],
  },

  how: {
    title: ['Choose your banks,', 'enter an address. That’s it.'],
    lead: 'You set it up once. The app asks for two things only: to read notifications and to read texts.',
    steps: [
      {
        phone: 'The Bank transactions screen. Choose what to read, texts or app notifications, and which banks you use.',
        title: 'Choose your banks',
        text: 'The recipe fills in the numbers and apps to read.',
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
    noteHtml: '<b>No recipe for your country yet?</b> Tap ‘Custom setup’ on the first screen and pick the sender numbers and apps yourself.',
  },

  control: {
    title: ['Only what you choose leaves.', 'The rest stays on your phone.'],
    caption:
      'This picture is always on the app’s home screen. Tall blue marks are alerts sent to your server; short grey marks are alerts that stayed on the phone.',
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

  countries: {
    title: ['It works in any country.', 'Recipes come one by one.'],
    lead: 'PickyRelay reads whatever text or app notification reaches your phone, so it doesn’t depend on a country or a bank. What differs is the recipe: with one, your server gets sorted fields; without one, it gets the text as it arrived.',
    head: ['Country', 'For example', 'Today'],
    // A country with a recipe names it (the number of banks is counted from the recipe file) and, when it has one,
    // its own page. The examples are the alerts people in that country usually get; ask someone who lives there.
    rows: [
      {
        name: 'South Korea',
        example: 'Bank texts and bank app notifications',
        recipe: bank,
        page: { href: '/ko/', lang: 'ko', text: '한국어로 보기' },
      },
      { name: 'India', example: 'Texts from your bank about UPI payments' },
      { name: 'Brazil', example: 'Pix notifications from your bank’s app' },
      { name: 'Kenya', example: 'M-PESA texts' },
      { name: 'Indonesia', example: 'Mobile banking and QRIS notifications' },
      { name: 'Japan', example: 'PayPay and bank app notifications' },
      { name: 'Peru', example: 'Yape notifications' },
      { name: 'Anywhere else', example: 'Any text or app notification your phone gets' },
    ],
    banks: (count) => (count === 1 ? '1 bank' : `${count} banks`),
    notes: [
      ['Reads amounts', 'A recipe sorts the alert into money in or out, amount, name, balance and time.'],
      ['Original text', 'No recipe yet, so the alert goes out as it arrived. A few lines of code on your server read it.'],
      ['How a recipe starts', 'Someone contributes a sample from the app. Names and numbers are masked before it leaves the phone.'],
      ['Google Play version', 'It doesn’t read texts (Google Play’s policy). To read texts too, use the GitHub or F‑Droid version.'],
    ],
    missing: {
      title: 'Is your bank missing?',
      text: 'You can use it today: pick the sender number or the app yourself, and the alert goes to your server as it arrived. The status page shows what’s covered and what’s waiting.',
      button: 'See the status page',
      href: STATUS_URL,
    },
  },

  dev: {
    title: ['What your server receives'],
    lead: 'One request per alert, over HTTPS POST. Add a secret key and every request is signed, so your server can check that it came from your phone.',
    facts: [
      ['Amounts', 'Numbers written as strings, so money with decimals stays exact.'],
      ['Missing values', 'null. Nothing is guessed.'],
      ['Retries', 'The same eventId. Use it to drop what you already have.'],
      ['Signature', 'HMAC-SHA256. Added only when you set a secret key.'],
      ['Shapes', 'transaction.v1 · message.v1 · raw.v1'],
    ],
    contracts: 'Read the contracts',
    // what a screen reader calls the two pieces of code
    request: 'The request the app sends',
    diy: {
      title: ['No recipe for your bank?', 'A few lines of code will do'],
      text: 'A recipe is a shortcut. Without one, the app sends the alert as it arrived, and one regular expression on your server does the rest. Or write the rule as a recipe, and the parsers in the repository (JavaScript and Python) run it for you.',
      // The alert the code reads, the regular expression in the code, and what the expression finds in the alert.
      // test/content.test.mjs runs the expression on the alert and fails when it finds something else.
      code: 'Code that reads the alert',
      alertLabel: 'A made-up alert:',
      alert: 'You received $120.00 from J. SMITH',
      pattern: String.raw`/received \$([\d,.]+) from (.+)/`,
      found: ['120.00', 'J. SMITH'],
    },
  },

  open: {
    title: ['Anyone can make it better'],
    lead: 'Banks change their wording, and no one team can keep up with every bank in every country. So the part that differs from bank to bank lives in files anyone can fix: recipes.',
    ways: [
      { title: 'Contribute a sample', text: 'A few taps in the app. Names and numbers are masked before anything leaves the phone.', href: LINKS.contribution },
      { title: 'Fix a recipe', text: 'A JSON file of rules and test texts. It’s CC0, so anyone can use it without conditions.', href: LINKS.recipes },
      { title: 'Fix the code', text: 'The app is Kotlin; the parsers are JavaScript and Python. Apache-2.0.', href: REPO_URL },
      { title: 'Write your country’s page', text: 'Not a translation: your banks and your alerts, in your language.', href: LINKS.www },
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
        q: 'Why not use my bank’s API?',
        a: 'In most countries, getting transactions through an API is open only to licensed companies. For a person or a small shop, the alert the bank already sends to the phone is the closest thing.',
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
        q: 'My bank isn’t covered. Can I still use it?',
        a: 'Yes. Pick the sender number or the app yourself and the alert goes to your server as it arrived. Contribute a sample from the app and a rule can be written; then everyone with that bank gets sorted fields.',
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
