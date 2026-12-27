// The privacy policy of the app as pages of this site. The words are the app's own: its policy screen (screen 51)
// and these pages are made from the same table (docs/화면-글.md), so nothing of the policy is written here.
// components/PolicyPage.astro reads the table and draws the page.
//
// There is a page for each language of the app and for each place the app comes from: the app from Google Play
// reads no texts, so its policy says less. A page says exactly what that app's own screen says.
//
// The four addresses are in every released app (brands/default/brand.json, about.privacyUrl and
// about.privacyUrlPlay) and in the store listing. They are never renamed.

export const policyPages = [
  { path: '/privacy/', lang: 'en', edition: 'direct' },
  { path: '/privacy/play/', lang: 'en', edition: 'play' },
  { path: '/ko/privacy/', lang: 'ko', edition: 'direct' },
  { path: '/ko/privacy/play/', lang: 'ko', edition: 'play' },
]

// The page readers of every other language are sent to: the one in English.
export const POLICY_FALLBACK = 'en'

// The same policy in the other languages, and the policy of the other app in the same language.
export const inOtherLanguages = (page) => policyPages.filter((other) => other.edition === page.edition && other.lang !== page.lang)
export const ofEdition = (page, edition) => policyPages.find((other) => other.lang === page.lang && other.edition === edition)

// The policy a reader of one of the country pages is sent to: in that page's language, of the app that reads the most.
export const policyFor = (lang) =>
  policyPages.find((page) => page.edition === 'direct' && page.lang === lang) ??
  policyPages.find((page) => page.edition === 'direct' && page.lang === POLICY_FALLBACK)

// The only words on these pages that are not the app's: the line that asks which app the reader has, and what the
// link to the same policy in another language says. They are written in the language of the page they are on.
export const words = {
  en: { which: 'Where did you get the app?', direct: 'GitHub · F-Droid', play: 'Google Play', languages: { ko: 'Korean' } },
  ko: { which: '어디에서 받은 앱인가요?', direct: 'GitHub · F-Droid', play: '구글 플레이', languages: { en: 'English' } },
}

// How each language writes a day with its year: the way the app's screen writes it (December 25, 2026).
const LOCALES = { en: 'en-US', ko: 'ko-KR' }

export function dayIn(lang, day) {
  const date = new Date(`${day}T00:00:00Z`)
  // (a day that does not exist, February 30, is read as a day of March: written back, it is not the same day)
  if (!/^\d{4}-\d{2}-\d{2}$/.test(day) || Number.isNaN(date.getTime()) || date.toISOString().slice(0, 10) !== day) {
    throw new Error(`"${day}" is not a day written year-month-day (policy_day in docs/화면-글.md)`)
  }
  if (!LOCALES[lang]) throw new Error(`how "${lang}" writes a day is not known here (LOCALES in src/policy.mjs)`)
  return new Intl.DateTimeFormat(LOCALES[lang], { year: 'numeric', month: 'long', day: 'numeric', timeZone: 'UTC' }).format(date)
}

// The tables of screen texts, read the way the app's build reads them (build-logic, ScreenTexts.java):
// | `name` | 한국어 | English | 참고 |, a pipe inside a cell is written \| and a line break <br>.
export function tableOf(markdown) {
  const table = new Map()
  for (const line of markdown.split('\n')) {
    if (!line.startsWith('|')) continue
    const cells = line.trim().slice(1, -1).split(/(?<!\\)\|/).map((cell) => cell.trim().replaceAll('\\|', '|'))
    const name = /^`([a-z][a-z0-9_]*)`$/.exec(cells[0] ?? '')
    if (name && cells.length === 4) table.set(name[1], { ko: cells[1], en: cells[2] })
  }
  return table
}

// A sentence on each line, as the titles of the site are set.
const sentences = (text) => text.split(/(?<=[.!?])\s+/)

/**
 * What the policy screen shows, in its order (app/src/main/kotlin/…/ui/screens/PrivacyScreen.kt), for one page.
 * test/policy.test.mjs reads that screen and fails when it names a text this does not, or in another order.
 *
 * @param table the screen texts (tableOf)
 * @param mail where to ask about privacy (brand.json, about.email); null leaves that part out, as the screen does
 */
export function policyOf(table, mail, { lang, edition }) {
  const play = edition === 'play'
  // A text called X_play stands in for X in the app from Google Play.
  const text = (name) => {
    const row = (play && table.get(`${name}_play`)) || table.get(name)
    if (!row) throw new Error(`docs/화면-글.md has no text called ${name}`)
    return row[lang]
  }
  // A text of the policy is shown as it is written. One that asks for more (strong words, a value to fill in, a
  // line break) would come out wrong here: the page has to be taught first.
  const plain = (name) => {
    const words = text(name)
    if (/\*\*|[{}<>\n]/.test(words)) throw new Error(`${name}: the policy page shows plain sentences only, and this one has more in it`)
    return words
  }
  const item = (name) => ({ title: plain(name), text: plain(`${name}_why`) })

  // The day the policy last changed is named once, year-month-day; the sentence around it has a place for it.
  const day = text('policy_day')
  const around = text('policy_date').split('{date}')
  if (around.length !== 2) throw new Error('policy_date has no place for the date, or more than one')

  return {
    title: plain('about_privacy'),
    date: { day, before: around[0], written: dayIn(lang, day), after: around[1] },
    lead: sentences(plain('policy_lead')),
    description: plain('policy_lead'),
    // what leaves the phone: the blue box
    out: {
      title: plain('policy_out'),
      items: ['chosen', 'give', 'bug', 'ip'].map((name) => item(`policy_out_${name}`)),
    },
    // what stays on the phone: the yellow box. The one thing that is not encrypted comes after the sentence it is
    // the exception to.
    here: {
      title: plain('policy_here'),
      items: ['saved', 'waiting', 'rest'].map((name) => item(`policy_here_${name}`)),
      safe: plain('policy_here_safe'),
      file: item('policy_here_file'),
    },
    reads: {
      title: plain('policy_reads'),
      items: [
        // the app from Google Play never reads texts, so its policy has no line about them
        ...(play ? [] : [{ title: plain('common_texts'), text: `${plain('perm_texts_why')} ${plain('policy_reads_picking')}` }]),
        { title: plain('common_notifications'), text: `${plain('perm_apps_why')} ${plain('policy_reads_saving')}` },
        item('policy_reads_sim'),
      ],
      all: plain('policy_reads_all'),
    },
    others: { title: plain('policy_else'), text: plain('policy_else_none') },
    remove: {
      title: plain('policy_delete'),
      items: ['phone', 'server', 'give'].map((name) => item(`policy_delete_${name}`)),
    },
    ask: mail ? { title: plain('policy_ask'), text: plain('policy_ask_why'), mail } : null,
    change: { title: plain('policy_change'), text: plain('policy_change_why') },
  }
}
