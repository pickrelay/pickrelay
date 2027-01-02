#!/usr/bin/env node
// The status table (docs/구상.md §4-6): which places the recipes of this repository read, and how far they sort
// what comes from each. It is the page people look at to see whether their bank is covered and what is still wanted.
//
//   node tools/status-table/status-table.mjs --write                   writes the copies kept in the repository:
//                                                                      recipes/STATUS.md and one for every other language
//   node tools/status-table/status-table.mjs                           prints the page in English
//   node tools/status-table/status-table.mjs --lang ko                 prints it in Korean
//   node tools/status-table/status-table.mjs --issues issues.json      also counts the contributions that wait
//   node tools/status-table/status-table.mjs --out page.md             writes the page to a file instead
//
// The page is made in every language of WORDS below. To add one, add its words there: the copies in recipes/ and the
// pages of the site (site/build.mjs) follow.
//
// It reads files only and connects nowhere. The issues file is what a maintainer (or a workflow) saved with
//   gh issue list --state open --limit 1000 --json number,title,body,labels
// What people wrote into issues is never trusted: a contribution counts only when its text is exactly what the app
// and the relay write (contracts/contribution.md §3), and every other word of an issue is shown as plain characters.

import { readFileSync, writeFileSync } from 'node:fs'
import { pathToFileURL } from 'node:url'
import { MARKER, TYPE, issueBody, problem } from '../../relay/src/contribution.mjs'

const ROOT = new URL('../../', import.meta.url)

/** The labels of the issues this page counts (relay/README.md: the table of labels). */
const CONTRIBUTION = 'contribution'
const REMOVE_REQUESTED = 'remove-requested'
const WANTED = 'format-wanted'
const BROKEN = 'rule-broken'

/** The category of the recipes that read conversations: the app takes no contribution from the apps they read. */
const MESSAGES = 'messages'

/**
 * The signs of the page. The first three are those of docs/구상.md §4-6: a rule / samples only / format wanted.
 * The fourth is for messengers, where there is no format to ask for.
 */
const SIGN = { rule: '✅', samples: '🟡', wanted: '❌', chat: '💬' }

const LATIN = '\\p{Script=Latin}\\p{Script=Common}\\p{Script=Inherited}'

/** The command that writes the kept copies: the first line of each of them names it. */
const WRITE = 'node tools/status-table/status-table.mjs --write'

/**
 * The words of the page in every language it is made in, the main language of the repository first.
 *
 * letters: the letters somebody who reads the page can read. The name an app has on phones is left out of the page
 * when it is written in others: the package name beside it says which app it is.
 */
const WORDS = {
  en: {
    language: 'English',
    letters: new RegExp(`^[${LATIN}]*$`, 'u'),
    generated: `Generated, do not edit. To make it again: ${WRITE}`,
    title: 'Status',
    lead: 'Which texts and app notifications the recipes read, and how far they sort them.',
    sign: 'Sign',
    meaning: 'Meaning',
    signs: {
      rule: '**Has a rule**: sorted into fields, such as the amount and the name',
      samples: '**Samples only**: contributed formats are waiting for a rule, or the rule is still a draft',
      wanted: '**Format wanted**: no rule yet, sent as the original text',
      chat: '**Messenger**: the chats you choose, sent as the original text. No format is wanted',
    },
    contribute: [
      `A place marked ${SIGN.wanted}, or one that isn't listed, gets a rule once its format is contributed: with "Contribute this format" in the app, or with an issue form of this repository.`,
      'One-time codes, texts from personal numbers and conversations with people are not taken.',
    ],
    alone: [
      'This page is made from the recipes alone. Contributions that are waiting are not counted here: see the issues labeled `contribution`.',
    ],
    list: (version, published) => `Recipe list ${version} (${published})`,
    recipes: (count) => `${count} ${count === 1 ? 'recipe' : 'recipes'}`,
    places: (sign, count) => `${sign} ${count}`,
    recipe: (id, version, countries, output) => `${id} version ${version} · Country: ${countries} · Sends: ${output}`,
    everywhere: 'every country',
    institution: 'Institution',
    channel: 'Arrives as',
    sms: 'Text',
    push: 'App notification',
    source: 'Sender or app',
    state: 'Status',
    rules: 'Rules',
    draft: 'draft',
    waiting: 'Waiting',
    count: (count) => String(count),
    contributionsWaiting: 'Contributions waiting',
    order: 'Places without a rule first, and among them the ones with the most contributions.',
    contributions: 'Contributions',
    country: 'Country',
    recipeName: 'Recipe',
    issues: 'Issues',
    byHand: (count, list) => `Written or changed by hand, to be read by a person (${count}): ${list}`,
    formatsWanted: 'Formats wanted',
    rulesBroken: 'Rules reported broken',
    issue: 'Issue',
    issueTitle: 'Title',
    none: 'None.',
  },
  ko: {
    language: '한국어',
    letters: new RegExp(`^[${LATIN}\\p{Script=Hangul}]*$`, 'u'),
    generated: `이 파일은 도구가 만든다. 손으로 고치지 않는다. 다시 만들 때: ${WRITE}`,
    title: '현황표',
    lead: '레시피가 어느 곳의 문자 · 앱 알림을 읽고, 어디까지 정리해서 보내는지 보여 줍니다.',
    sign: '표시',
    meaning: '뜻',
    signs: {
      rule: '**규칙 있음** — 금액 · 이름까지 나눠서 보냅니다',
      samples: '**예시만 있음** — 기부된 모양이 규칙을 기다리고 있거나, 규칙이 아직 초안입니다',
      wanted: '**모양 구함** — 규칙이 없어서 받은 글 그대로 보냅니다',
      chat: '**메신저** — 고른 대화방의 알림을 받은 글 그대로 보냅니다. 모양을 구하지 않습니다',
    },
    contribute: [
      `${SIGN.wanted}인 곳과 여기에 없는 곳은 **모양을 기부**받으면 규칙을 만들 수 있습니다 — 앱의 '이 알림 모양 기부하기'나 이 저장소의 이슈 양식으로.`,
      '인증번호, 개인 번호에서 온 문자, 사람과 나눈 대화는 받지 않습니다.',
    ],
    alone: ['레시피만 보고 만든 표입니다. 올라와서 기다리는 기부는 세지 않았습니다 — 이슈 목록의 `contribution` 이름표에서 봅니다.'],
    list: (version, published) => `레시피 목록 ${version}판(${published})`,
    recipes: (count) => `레시피 ${count}개`,
    places: (sign, count) => `${sign} ${count}곳`,
    recipe: (id, version, countries, output) => `${id} ${version}판 · 나라: ${countries} · 보내는 모양: ${output}`,
    everywhere: '모든 나라',
    institution: '기관',
    channel: '받는 길',
    sms: '문자',
    push: '앱 알림',
    source: '보낸 곳',
    state: '상태',
    rules: '규칙',
    draft: '초안',
    waiting: '기다리는 기부',
    count: (count) => `${count}건`,
    contributionsWaiting: '기다리는 기부',
    order: '규칙이 없는 곳부터, 그 안에서는 기부가 많은 곳부터 적었습니다.',
    contributions: '기부',
    country: '나라',
    recipeName: '레시피',
    issues: '이슈',
    byHand: (count, list) => `양식으로 올렸거나 손으로 고친 기부 ${count}건은 사람이 읽어야 합니다: ${list}`,
    formatsWanted: '구하는 모양',
    rulesBroken: '규칙이 깨졌다는 알림',
    issue: '이슈',
    issueTitle: '제목',
    none: '없습니다.',
  },
}

/** The languages the page is made in. The first is the main one. */
export const LANGUAGES = Object.keys(WORDS)

/** What a language calls itself. */
export const languageName = (language) => WORDS[language].language

/** The name a page has in [language]: NAME.md is in the main language, NAME.<language>.md in another one. */
export const fileIn = (language, name) => (language === LANGUAGES[0] ? `${name}.md` : `${name}.${language}.md`)

/** The recipes of the repository in the order of the list, with the number and the day of that list. */
export function readRecipes(root = ROOT) {
  const list = JSON.parse(readFileSync(new URL('recipes/list.json', root), 'utf8'))
  return {
    version: list.version,
    published: list.published,
    recipes: list.recipes.map((folder) => JSON.parse(readFileSync(new URL(`recipes/${folder}/recipe.json`, root), 'utf8'))),
  }
}

/**
 * How far a recipe sorts what comes from one of its sources (contracts/recipe/reading.md §5).
 *
 * @param channel 'sms' or 'push'
 * @returns state: 'parsed' (a rule that was confirmed with a real message reads it), 'draft' (only rules that were
 *   not), 'wanted' (no rule is tried: it is sent as it came, and its format is wanted), 'chat' (no rule is tried
 *   and none is wanted: a messenger, sent as it came); rules: the rules that are tried, in their order
 */
export function stateOf(recipe, channel, source) {
  const none = { state: recipe.category === MESSAGES ? 'chat' : 'wanted', rules: [] }
  const readiness = source.readiness ?? recipe.readiness
  if (recipe.output === 'raw.v1' || readiness === 'raw') return none
  const same = (id) => recipe.institutions?.find((row) => row.id === id)?.sameAs ?? id
  const rules = (recipe.parse ?? []).filter(
    (rule) => rule.via.includes(channel) && (rule.institution == null || rule.institution === same(source.institution)),
  )
  if (rules.length === 0) return none
  return { state: rules.some((rule) => rule.readiness === 'parsed') ? 'parsed' : 'draft', rules }
}

/** The sign of a source in [state] for which [waiting] contributions wait. */
export function signOf(state, waiting = 0) {
  if (state === 'parsed') return SIGN.rule
  if (state === 'chat') return SIGN.chat
  // A draft rule, or formats that were contributed and wait for their rule: something to build on.
  return state === 'draft' || waiting > 0 ? SIGN.samples : SIGN.wanted
}

/**
 * One line of the page for every source of [recipe]: bank by bank in the order of the recipe's banks, and for each
 * bank its texts first, then its apps.
 */
export function rowsOf(recipe) {
  const rows = []
  for (const channel of ['sms', 'push']) {
    for (const source of recipe.sources?.[channel] ?? []) {
      const index = recipe.institutions?.findIndex((row) => row.id === source.institution) ?? -1
      const institution = index >= 0 ? recipe.institutions[index] : null
      rows.push({ channel, source, institution, order: index >= 0 ? index : Number.MAX_SAFE_INTEGER, ...stateOf(recipe, channel, source) })
    }
  }
  // (Array.prototype.sort keeps the order of equal lines.)
  return rows.sort((a, b) => a.order - b.order)
}

/**
 * The contribution an issue holds, when the issue is word for word what the app and the relay write; null for
 * everything else (an issue somebody wrote or changed by hand, a removed one, any other issue).
 *
 * @returns { contribution, named }
 */
export function readContribution(body) {
  if (typeof body !== 'string') return null
  // An issue that was saved in a browser has the line ends of Windows.
  const text = body.replace(/\r\n/g, '\n')
  const lines = text.split('\n')
  let at = 0
  if (lines[at++] !== MARKER) return null
  const value = (prefix) => {
    const line = lines[at] ?? ''
    if (!line.startsWith(prefix + '`') || !line.endsWith('`') || line.length < prefix.length + 2) return undefined
    at++
    return line.slice(prefix.length + 1, -1)
  }
  const block = () => {
    const fence = lines[at] ?? ''
    if (!/^`{3,}$/.test(fence)) return null
    const end = lines.indexOf(fence, at + 1)
    if (end < 0) return null
    const words = lines.slice(at + 1, end).join('\n')
    at = end + 1
    return words
  }
  const c = { type: TYPE }
  const kind = lines[at++]
  if (kind === '- 종류 · Kind: 앱 알림 · app notification') {
    c.via = 'push'
    c.app = value('- 앱 · App: ')
    c.label = value('- 앱 이름 · App name: ')
  } else if (kind === '- 종류 · Kind: 문자 · text message') {
    c.via = 'sms'
    c.from = value('- 보낸 번호 · Sender: ')
  } else {
    return null
  }
  c.country = value('- 나라 · Country: ')
  c.language = value('- 언어 · Language: ')
  c.samples = []
  while (lines[at] === '' && /^### 예시 [0-9]+ · Sample [0-9]+$/.test(lines[at + 1] ?? '')) {
    at += 2
    const sample = {}
    if (lines[at] === '' && lines[at + 1] === '제목 · Title' && lines[at + 2] === '') {
      at += 3
      const title = block()
      if (title === null) return null
      sample.title = title
    }
    if (lines[at] !== '' || lines[at + 1] !== '내용 · Text' || lines[at + 2] !== '') return null
    at += 3
    const words = block()
    if (words === null) return null
    sample.text = words
    c.samples.push(sample)
  }
  const rest = lines.slice(at)
  const posted = rest.find((line) => line.startsWith('- 올린 길 · Posted: ')) ?? ''
  const named = posted.includes('GitHub')
  const mark = /^- 지움 표식 · Removal mark: `([0-9a-f]{64})`$/.exec(rest.filter((line) => line !== '').at(-1) ?? '')
  if (!mark) return null
  c.removal = mark[1]
  // Read loosely, checked strictly: it is a contribution only when writing it again gives the very same issue.
  try {
    if (problem(c) !== null || issueBody(c, named) !== text) return null
  } catch {
    return null
  }
  return { contribution: c, named }
}

/** A sender as it is compared: the digits of a number, the letters of a name without their case. */
function senderKey(from) {
  const digits = String(from).replace(/[^0-9]/g, '')
  return /[A-Za-z]/.test(from) || digits === '' ? String(from).toLowerCase() : digits
}

function sourceKey(channel, source) {
  return channel === 'push' ? 'push\n' + source.app : 'sms\n' + senderKey(source.from)
}

const labelsOf = (issue) => (Array.isArray(issue?.labels) ? issue.labels.map((label) => (typeof label === 'string' ? label : label?.name)) : [])

/**
 * What waits in the open issues: the contributions the app made, counted by the place they come from, and the
 * formats people asked for.
 *
 * @returns places: Map of key → { channel, app | from, label, country, issues: number[] };
 *   byHand: the numbers of contributions that are not word for word the app's;
 *   wanted, broken: [{ number, title }] of the issues that ask for a format and that report a broken rule
 */
export function waiting(issues) {
  const places = new Map()
  const byHand = []
  const wanted = []
  const broken = []
  for (const issue of Array.isArray(issues) ? issues : []) {
    if (!Number.isSafeInteger(issue?.number) || issue.number < 1) continue
    if (typeof issue.state === 'string' && issue.state.toLowerCase() !== 'open') continue
    const labels = labelsOf(issue)
    if (labels.includes(REMOVE_REQUESTED)) continue
    const title = typeof issue.title === 'string' ? issue.title : ''
    if (labels.includes(WANTED)) wanted.push({ number: issue.number, title })
    if (labels.includes(BROKEN)) broken.push({ number: issue.number, title })
    if (!labels.includes(CONTRIBUTION)) continue
    const read = readContribution(issue.body)
    if (!read) {
      byHand.push(issue.number)
      continue
    }
    const c = read.contribution
    const key = (c.via === 'push' ? sourceKey('push', c) : sourceKey('sms', c)) + '\n' + c.country
    const place = places.get(key) ?? { channel: c.via, app: c.app, from: c.from, label: c.label, country: c.country, issues: [] }
    place.issues.push(issue.number)
    places.set(key, place)
  }
  for (const place of places.values()) place.issues.sort((a, b) => a - b)
  byHand.sort((a, b) => a - b)
  wanted.sort((a, b) => a.number - b.number)
  broken.sort((a, b) => a.number - b.number)
  return { places, byHand, wanted, broken }
}

// ── writing the page ──

const CONTROL = /[\u0000-\u001f\u007f\u0085\u2028\u2029]+/g

/**
 * Words of this repository's own files (the name of a recipe, of a bank, of an app) in a table cell: the characters
 * that would begin Markdown or HTML are written so that they stay characters.
 */
function plain(text) {
  return String(text)
    .replace(CONTROL, ' ')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/[\\`*_\[\]|~]/g, (ch) => '\\' + ch)
    .trim()
}

/**
 * Words shown exactly as they are, in a code span of a table cell: a package name, a number, and everything that
 * comes from an issue. Nothing inside is read as Markdown, as HTML or as a link. A backtick would end the span, so
 * it is shown as an apostrophe; words that are empty are shown as a dash.
 */
function code(text) {
  const words = String(text).replace(CONTROL, ' ').replace(/ {2,}/g, ' ').replace(/`/g, "'").trim()
  // (Inside a code span a backslash is a character like any other; only the bar that would end the cell is escaped.)
  return words === '' ? '-' : '`' + words.replace(/\|/g, '\\|') + '`'
}

/** The name of a recipe or a bank in [language], or in the main language when it has none in that one. */
const nameIn = (language, name) => plain(name?.[language] ?? name?.[LANGUAGES[0]] ?? Object.values(name ?? {})[0] ?? '')

function sourceCell(row, words) {
  if (row.channel === 'sms') return code(row.source.from)
  const label = row.source.label
  return label && words.letters.test(label) ? `${plain(label)} ${code(row.source.app)}` : code(row.source.app)
}

const issueList = (numbers) => {
  const shown = numbers.slice(0, 10).map((n) => '#' + n).join(' ')
  return numbers.length > 10 ? `${shown} …` : shown
}

/**
 * The page.
 *
 * @param book what [readRecipes] gave
 * @param issues the open issues, when they were saved; without them the page tells only what the recipes tell
 * @param language one of LANGUAGES
 */
export function page(book, issues, language = LANGUAGES[0]) {
  const words = WORDS[language]
  const counted = issues === undefined ? null : waiting(issues)
  const sections = book.recipes.map((recipe) => ({ recipe, rows: rowsOf(recipe) }))
  // A recipe for the whole world (no country) takes the contributions of every country; a recipe of some countries
  // does not read what the same app sends in another one.
  const takes = (recipe, country) => !Array.isArray(recipe.country) || recipe.country.length === 0 || recipe.country.includes(country)

  // Every place contributions wait for, with the line of a recipe that reads it, when one does: the line that
  // sorts it best.
  const rank = { parsed: 3, draft: 2, wanted: 1, chat: 0 }
  const places = []
  for (const [key, place] of counted?.places ?? []) {
    const at = key.slice(0, key.lastIndexOf('\n'))
    let reader = null
    for (const { recipe, rows } of sections) {
      if (!takes(recipe, place.country)) continue
      for (const row of rows) {
        if (sourceKey(row.channel, row.source) === at && (reader === null || rank[row.state] > rank[reader.row.state])) reader = { recipe, row }
      }
    }
    places.push({ at, place, reader, sign: reader ? signOf(reader.row.state, place.issues.length) : SIGN.samples })
  }
  const waitingAt = (recipe, row) =>
    places
      .filter((p) => p.at === sourceKey(row.channel, row.source) && takes(recipe, p.place.country))
      .flatMap((p) => p.place.issues)
      .sort((a, b) => a - b)

  const total = { [SIGN.rule]: 0, [SIGN.samples]: 0, [SIGN.wanted]: 0, [SIGN.chat]: 0 }
  for (const { recipe, rows } of sections) {
    for (const row of rows) {
      row.waiting = waitingAt(recipe, row)
      row.sign = signOf(row.state, row.waiting.length)
      total[row.sign]++
    }
  }

  const out = []
  const table = (head, rows) => {
    const line = (cells) => '| ' + cells.join(' | ') + ' |'
    out.push(line(head), '|' + head.map(() => '---').join('|') + '|', ...rows.map(line), '')
  }
  out.push(`# ${words.title}`, '', words.lead, '')
  table([words.sign, words.meaning], Object.entries(SIGN).map(([sign, drawn]) => [drawn, words.signs[sign]]))
  out.push(...words.contribute, '')
  if (!counted) out.push(...words.alone, '')
  // The number and the day of the list are told only together with the issues. The copies kept in the repository
  // leave them out, so that they change when a recipe changes and not every time a list is published.
  out.push(
    [
      ...(counted ? [words.list(book.version, plain(book.published))] : []),
      words.recipes(book.recipes.length),
      ...Object.values(SIGN).map((drawn) => words.places(drawn, total[drawn])),
    ].join(' · '),
    '',
  )

  if (counted) {
    // The count is the order of work (docs/구상.md §4-9): the place with the most contributions and no rule is first.
    const order = { [SIGN.samples]: 0, [SIGN.wanted]: 0, [SIGN.rule]: 1, [SIGN.chat]: 2 }
    places.sort((a, b) => order[a.sign] - order[b.sign] || b.place.issues.length - a.place.issues.length || a.place.issues[0] - b.place.issues[0])
    out.push(`## ${words.contributionsWaiting}`, '')
    if (places.length === 0) {
      out.push(words.none, '')
    } else {
      out.push(words.order, '')
      table(
        [words.contributions, words.state, words.channel, words.source, words.country, words.recipeName, words.issues],
        places.map(({ place, reader, sign }) => [
          place.issues.length,
          sign,
          words[place.channel],
          // What a contribution says of itself (the name of the app) is shown as it is, never as markup.
          place.channel === 'push' ? `${code(place.label)} ${code(place.app)}` : code(place.from),
          plain(place.country),
          reader ? code(reader.recipe.id) : '',
          issueList(place.issues),
        ]),
      )
    }
    if (counted.byHand.length > 0) out.push(words.byHand(counted.byHand.length, issueList(counted.byHand)), '')
  }

  for (const { recipe, rows } of sections) {
    out.push(`## ${nameIn(language, recipe.name)}`, '')
    const countries = Array.isArray(recipe.country) && recipe.country.length > 0 ? recipe.country.map(plain).join(', ') : words.everywhere
    out.push(words.recipe(code(recipe.id), recipe.version, countries, code(recipe.output)), '')
    const withBanks = rows.some((row) => row.institution)
    table(
      [...(withBanks ? [words.institution] : []), words.channel, words.source, words.state, words.rules, ...(counted ? [words.waiting] : [])],
      rows.map((row) => [
        ...(withBanks ? [row.institution ? nameIn(language, row.institution.name) : ''] : []),
        words[row.channel],
        sourceCell(row, words),
        row.sign,
        row.rules.map((rule) => code(rule.id) + (rule.readiness === 'parsed' ? '' : ` (${words.draft})`)).join(' · '),
        ...(counted ? [row.waiting.length === 0 ? '' : `${words.count(row.waiting.length)} · ${issueList(row.waiting)}`] : []),
      ]),
    )
  }

  if (counted) {
    for (const [title, list] of [
      [words.formatsWanted, counted.wanted],
      [words.rulesBroken, counted.broken],
    ]) {
      out.push(`## ${title}`, '')
      // The title is somebody's words: shown as it is, never as markup.
      if (list.length === 0) out.push(words.none, '')
      else table([words.issue, words.issueTitle], list.map((issue) => [`#${issue.number}`, code(cut(issue.title, 120))]))
    }
  }
  return out.join('\n')
}

/**
 * The copy of the page kept in the repository (recipes/): made from the recipes alone. In front of it stands a line for
 * whoever opens the file to edit it, and under its title the line that leads to the same page in the other languages.
 */
export function keptPage(book, language) {
  const [title, ...rest] = page(book, undefined, language).split('\n')
  const links = LANGUAGES.map((one) => (one === language ? `**${languageName(one)}**` : `[${languageName(one)}](${fileIn(one, 'STATUS')})`))
  return [`<!-- ${WORDS[language].generated} -->`, title, '', links.join(' · '), ...rest].join('\n')
}

/** [text] cut to [length] characters (code points). */
function cut(text, length) {
  const points = [...String(text)]
  return points.length > length ? points.slice(0, length).join('') + '…' : points.join('')
}

// ── the command ──

function main(args) {
  if (args.length === 1 && args[0] === '--write') {
    const book = readRecipes()
    for (const language of LANGUAGES) {
      const path = `recipes/${fileIn(language, 'STATUS')}`
      writeFileSync(new URL(path, ROOT), keptPage(book, language))
      process.stdout.write(path + '\n')
    }
    return 0
  }
  let issuesFile = null
  let outFile = null
  let language = LANGUAGES[0]
  for (let i = 0; i < args.length; i++) {
    if (args[i] === '--issues' && args[i + 1]) issuesFile = args[++i]
    else if (args[i] === '--out' && args[i + 1]) outFile = args[++i]
    else if (args[i] === '--lang' && LANGUAGES.includes(args[i + 1])) language = args[++i]
    else {
      process.stderr.write(`usage: status-table.mjs --write\n       status-table.mjs [--lang ${LANGUAGES.join('|')}] [--issues <issues.json>] [--out <file>]\n`)
      return 2
    }
  }
  const issues = issuesFile === null ? undefined : JSON.parse(readFileSync(issuesFile, 'utf8'))
  if (issues !== undefined && !Array.isArray(issues)) {
    process.stderr.write('the issues file must hold a list of issues\n')
    return 2
  }
  const text = page(readRecipes(), issues, language)
  if (outFile === null) process.stdout.write(text)
  else writeFileSync(outFile, text)
  return 0
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) process.exitCode = main(process.argv.slice(2))
