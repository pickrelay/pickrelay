#!/usr/bin/env node
// The status table (docs/구상.md §4-6): which places the recipes of this repository read, and how far they sort
// what comes from each. It is the page people look at to see whether their bank is covered and what is still wanted.
//
//   node tools/status-table/status-table.mjs                           prints the page
//   node tools/status-table/status-table.mjs --out recipes/STATUS.md   writes it (the copy kept in the repository)
//   node tools/status-table/status-table.mjs --issues issues.json      also counts the contributions that wait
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

const both = (name) => (name?.ko && name?.en && name.ko !== name.en ? `${plain(name.ko)} · ${plain(name.en)}` : plain(name?.ko ?? name?.en ?? ''))

function sourceCell(row) {
  if (row.channel === 'sms') return code(row.source.from)
  return row.source.label ? `${plain(row.source.label)} ${code(row.source.app)}` : code(row.source.app)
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
 */
export function page(book, issues) {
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
  out.push('<!-- 이 파일은 도구가 만든다. 손으로 고치지 않는다 · Generated, do not edit: node tools/status-table/status-table.mjs --out recipes/STATUS.md -->')
  out.push('# 현황표 · Status', '')
  out.push('레시피가 어느 곳의 문자 · 앱 알림을 읽고, 어디까지 정리해서 보내는지 보여 준다.')
  out.push('Which texts and app notifications the recipes read, and how far they sort them.', '')
  out.push('| 표시 · Sign | 뜻 · Meaning |', '|---|---|')
  out.push(`| ${SIGN.rule} | **규칙 있음** — 금액 · 이름까지 나눠서 보낸다 · **Has a rule**: sorted into fields |`)
  out.push(`| ${SIGN.samples} | **예시만 있음** — 기부된 모양이 규칙을 기다리고 있거나, 규칙이 아직 초안이다 · **Samples only**: contributed formats wait for a rule, or the rule is still a draft |`)
  out.push(`| ${SIGN.wanted} | **모양 구함** — 규칙이 없어서 받은 글 그대로 보낸다 · **Format wanted**: no rule yet, sent as received |`)
  out.push(`| ${SIGN.chat} | **메신저** — 고른 대화방의 알림을 받은 글 그대로 보낸다. 모양을 구하지 않는다 · **Messenger**: the chats you choose, sent as received. No format is wanted |`, '')
  out.push(`${SIGN.wanted}인 곳과 여기에 없는 곳은 **모양을 기부**받으면 규칙을 만들 수 있다 — 앱의 '이 알림 모양 기부하기'나 이 저장소의 이슈 양식으로.`)
  out.push('인증번호, 개인 번호에서 온 문자, 사람과 나눈 대화는 받지 않는다.')
  out.push(`A place marked ${SIGN.wanted}, or one that is not listed, gets a rule once its format is contributed — with "Contribute this format" in the app or an issue form of this repository.`)
  out.push('One-time codes, texts from personal numbers and conversations with people are not taken.', '')
  if (!counted) {
    out.push('이 파일은 레시피만 보고 만든다. 올라와서 기다리는 기부는 세지 않았다 — 이슈 목록의 `contribution` 이름표에서 본다.')
    out.push('This file is made from the recipes alone. Contributions that wait are not counted here: see the issues labelled `contribution`.', '')
  }
  // The number and the day of the list are told only together with the issues. The copy kept in the repository
  // leaves them out, so that it changes when a recipe changes and not every time a list is published.
  out.push(
    (counted ? `레시피 목록 ${book.version}판(${plain(book.published)}) · ` : '') +
      `레시피 ${book.recipes.length}개 · ` +
      `${SIGN.rule} ${total[SIGN.rule]}곳 · ${SIGN.samples} ${total[SIGN.samples]}곳 · ${SIGN.wanted} ${total[SIGN.wanted]}곳 · ${SIGN.chat} ${total[SIGN.chat]}곳`,
    '',
  )

  if (counted) {
    // The count is the order of work (docs/구상.md §4-9): the place with the most contributions and no rule is first.
    const order = { [SIGN.samples]: 0, [SIGN.wanted]: 0, [SIGN.rule]: 1, [SIGN.chat]: 2 }
    places.sort((a, b) => order[a.sign] - order[b.sign] || b.place.issues.length - a.place.issues.length || a.place.issues[0] - b.place.issues[0])
    out.push('## 기다리는 기부 · Contributions waiting', '')
    if (places.length === 0) {
      out.push('없다 · None.', '')
    } else {
      out.push('규칙이 없는 곳부터, 그 안에서는 기부가 많은 곳부터. · Places without a rule first, and among them the most contributions first.', '')
      const head = ['기부 · Contributions', '상태 · Status', '받는 길 · Channel', '보낸 곳 · Source', '나라 · Country', '레시피 · Recipe', '이슈 · Issues']
      out.push('| ' + head.join(' | ') + ' |', '|' + head.map(() => '---').join('|') + '|')
      for (const { place, reader, sign } of places) {
        // What a contribution says of itself (the name of the app) is shown as it is, never as markup.
        const source = place.channel === 'push' ? `${code(place.label)} ${code(place.app)}` : code(place.from)
        const cells = [
          place.issues.length,
          sign,
          place.channel === 'sms' ? '문자 · Text' : '앱 알림 · App',
          source,
          plain(place.country),
          reader ? code(reader.recipe.id) : '',
          issueList(place.issues),
        ]
        out.push('| ' + cells.join(' | ') + ' |')
      }
      out.push('')
    }
    if (counted.byHand.length > 0) {
      out.push(`양식으로 올렸거나 손으로 고친 기부 ${counted.byHand.length}건은 사람이 읽어야 한다 · Written or changed by hand, to be read by a person: ${issueList(counted.byHand)}`, '')
    }
  }

  for (const { recipe, rows } of sections) {
    out.push(`## ${both(recipe.name)}`, '')
    const countries = Array.isArray(recipe.country) && recipe.country.length > 0 ? recipe.country.map(plain).join(', ') : '모든 나라 · every country'
    out.push(`${code(recipe.id)} ${recipe.version}판 · 나라 · Country: ${countries} · 보내는 모양 · Output: ${code(recipe.output)}`, '')
    const withBanks = rows.some((row) => row.institution)
    const head = [
      ...(withBanks ? ['기관 · Institution'] : []),
      '받는 길 · Channel',
      '보낸 곳 · Source',
      '상태 · Status',
      '규칙 · Rules',
      ...(counted ? ['기다리는 기부 · Waiting'] : []),
    ]
    out.push('| ' + head.join(' | ') + ' |', '|' + head.map(() => '---').join('|') + '|')
    for (const row of rows) {
      const rules = row.rules.map((rule) => code(rule.id) + (rule.readiness === 'parsed' ? '' : ' (초안 · draft)')).join(' · ')
      const cells = [
        ...(withBanks ? [row.institution ? both(row.institution.name) : ''] : []),
        row.channel === 'sms' ? '문자 · Text' : '앱 알림 · App',
        sourceCell(row),
        row.sign,
        rules,
        ...(counted ? [issueCell(row.waiting)] : []),
      ]
      out.push('| ' + cells.join(' | ') + ' |')
    }
    out.push('')
  }

  if (counted) {
    for (const [title, list] of [
      ['## 구하는 모양 · Formats wanted', counted.wanted],
      ['## 규칙이 깨졌다는 알림 · Rules reported broken', counted.broken],
    ]) {
      out.push(title, '')
      if (list.length === 0) {
        out.push('없다 · None.', '')
      } else {
        out.push('| 이슈 · Issue | 제목 · Title |', '|---|---|')
        // The title is somebody's words: shown as it is, never as markup.
        for (const issue of list) out.push(`| #${issue.number} | ${code(cut(issue.title, 120))} |`)
        out.push('')
      }
    }
  }
  return out.join('\n')
}

function issueCell(numbers) {
  return numbers.length === 0 ? '' : `${numbers.length}건 · ${issueList(numbers)}`
}

/** [text] cut to [length] characters (code points). */
function cut(text, length) {
  const points = [...String(text)]
  return points.length > length ? points.slice(0, length).join('') + '…' : points.join('')
}

// ── the command ──

function main(args) {
  let issuesFile = null
  let outFile = null
  for (let i = 0; i < args.length; i++) {
    if (args[i] === '--issues' && args[i + 1]) issuesFile = args[++i]
    else if (args[i] === '--out' && args[i + 1]) outFile = args[++i]
    else {
      process.stderr.write('usage: status-table.mjs [--issues <issues.json>] [--out <file>]\n')
      return 2
    }
  }
  const issues = issuesFile === null ? undefined : JSON.parse(readFileSync(issuesFile, 'utf8'))
  if (issues !== undefined && !Array.isArray(issues)) {
    process.stderr.write('the issues file must hold a list of issues\n')
    return 2
  }
  const text = page(readRecipes(), issues)
  if (outFile === null) process.stdout.write(text)
  else writeFileSync(outFile, text)
  return 0
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) process.exitCode = main(process.argv.slice(2))
