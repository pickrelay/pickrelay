// A contributed format as the app sends it (contribution.v1), and the issue it becomes.
// The rules are written down in contracts/contribution.md; the app follows the same document
// (app/.../give/Contribution.kt), and contracts/contribution/vectors.json holds both to the same answers.

export const TYPE = 'contribution.v1'

/** A request body is never longer than this many bytes. */
export const MAX_BYTES = 16 * 1024

export const MAX_SAMPLES = 10
export const MAX_LABEL = 60
export const MAX_APP = 150
export const MAX_TITLE = 200
export const MAX_TEXT = 2000

const FIELDS = new Set(['type', 'via', 'app', 'label', 'from', 'country', 'language', 'samples', 'removal'])
const SAMPLE_FIELDS = new Set(['title', 'text'])

const PACKAGE = /^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+$/
// A sender that is surely no person's number (contracts/contribution.md §2-1): a sender name with a letter in it,
// a short number, or a number of a shape that a country gives to businesses only.
const SENDER_NAME = /^[A-Za-z0-9][A-Za-z0-9 ._&-]{0,13}[A-Za-z0-9]$/
const SHORT_NUMBER = /^[0-9]{3,6}$/
const BUSINESS_NUMBER = {
  // Nationwide numbers of businesses: 15xx-xxxx, 16xx-xxxx, 18xx-xxxx.
  KR: /^1[568][0-9]{6}$/,
}
const COUNTRY = /^[A-Z]{2}$/
const LANGUAGE = /^[a-z]{2,3}(-[A-Za-z0-9]{2,8}){0,3}$/
const MARK = /^[0-9a-f]{64}$/

/**
 * What is wrong with a contribution: the name of the first rule it breaks, or null when it can be posted.
 * The rules are checked in the order of contracts/contribution.md §2.
 */
export function problem(c) {
  if (c === null || typeof c !== 'object' || Array.isArray(c)) return 'shape'
  for (const key of Object.keys(c)) if (!FIELDS.has(key)) return 'unknown-field'
  if (c.type !== TYPE) return 'type'
  if (c.via !== 'push' && c.via !== 'sms') return 'via'
  if (typeof c.country !== 'string' || !COUNTRY.test(c.country)) return 'country'
  if (typeof c.language !== 'string' || !LANGUAGE.test(c.language)) return 'language'
  if (c.via === 'push') {
    if (typeof c.app !== 'string' || c.app.length > MAX_APP || !PACKAGE.test(c.app)) return 'app'
    if (!isLabel(c.label)) return 'label'
    if (c.from !== undefined) return 'from'
  } else {
    if (typeof c.from !== 'string' || !isSender(c.from, c.country)) return 'from'
    if (c.app !== undefined) return 'app'
    if (c.label !== undefined) return 'label'
  }
  if (!Array.isArray(c.samples) || c.samples.length < 1 || c.samples.length > MAX_SAMPLES) return 'samples'
  for (const sample of c.samples) {
    if (sample === null || typeof sample !== 'object' || Array.isArray(sample)) return 'samples'
    for (const key of Object.keys(sample)) if (!SAMPLE_FIELDS.has(key)) return 'samples'
    const title = sample.title
    if (title !== undefined && title !== null) {
      if (c.via !== 'push') return 'title'
      if (typeof title !== 'string' || !isOneLine(title) || !lengthWithin(title, 1, MAX_TITLE)) return 'title'
    }
    const text = sample.text
    if (typeof text !== 'string' || !isText(text) || !lengthWithin(text, 1, MAX_TEXT)) return 'text'
  }
  if (typeof c.removal !== 'string' || !MARK.test(c.removal)) return 'removal'
  // What the app always hides must never arrive: a link or a mail address means the words were not masked by the app.
  const words = []
  if (c.via === 'push') words.push(c.label)
  for (const sample of c.samples) {
    if (typeof sample.title === 'string') words.push(sample.title)
    words.push(sample.text)
  }
  for (const text of words) if (hasLink(text)) return 'link'
  for (const text of words) if (hasMailAddress(text)) return 'mail'
  return null
}

function isLabel(label) {
  return typeof label === 'string' && isOneLine(label) && lengthWithin(label, 1, MAX_LABEL) &&
    !label.includes('`') && !label.startsWith(' ') && !label.endsWith(' ')
}

function isSender(from, country) {
  if (SHORT_NUMBER.test(from)) return true
  if (SENDER_NAME.test(from) && /[A-Za-z]/.test(from)) return true
  return BUSINESS_NUMBER[country]?.test(from) === true
}

/** Lengths are counted in characters (Unicode code points), as JSON Schema counts them: an emoji is one. */
function lengthWithin(text, min, max) {
  // No text of more than `max` characters has more than twice as many UTF-16 units.
  if (text.length > max * 2) return false
  let count = 0
  for (const _ of text) count++
  return count >= min && count <= max
}

/** No control character, no line break of any kind, and no half of a UTF-16 pair. */
function isOneLine(text) {
  return isText(text) && !text.includes('\n')
}

/** As [isOneLine], but a line feed (U+000A) is fine: the words of a text or a notification may have lines. */
function isText(text) {
  for (let i = 0; i < text.length; i++) {
    const c = text.charCodeAt(i)
    if (c === 0x0a) continue
    if (c < 0x20 || c === 0x7f || c === 0x85 || c === 0x2028 || c === 0x2029) return false
    if (c >= 0xd800 && c <= 0xdbff) {
      const next = i + 1 < text.length ? text.charCodeAt(i + 1) : 0
      if (next < 0xdc00 || next > 0xdfff) return false
      i++
    } else if (c >= 0xdc00 && c <= 0xdfff) {
      return false
    }
  }
  return true
}

/**
 * "://" anywhere, "www." in any case, or a name with a dot and a path right after it ("han.gl/x"): a short link
 * can lead to one person's parcel or bill.
 */
export function hasLink(text) {
  return text.includes('://') || text.toLowerCase().includes('www.') || /[A-Za-z0-9]\.[A-Za-z]{2,}\//.test(text)
}

/**
 * A word (what stands between spaces and line feeds) with an "@" that has something before it, and after it a "."
 * that has something on both sides.
 */
export function hasMailAddress(text) {
  for (const word of text.split(/[ \n]/)) {
    const at = word.indexOf('@')
    if (at < 1) continue
    const dot = word.indexOf('.', at + 2)
    if (dot >= 0 && dot < word.length - 1) return true
  }
  return false
}

/** The title of the issue a contribution becomes. */
export function issueTitle(c) {
  const what = c.via === 'push' ? `${c.label} (${c.app})` : c.from
  return `모양 기부 · Format: ${what} · ${c.country}`
}

/** The first line of every issue the app or the relay makes: tools find contributions by it. */
export const MARKER = '<!-- pickyrelay:contribution.v1 -->'

/** The first line once the contributor asked for removal and the words were taken out. */
export const REMOVED_MARKER = '<!-- pickyrelay:contribution.v1 removed -->'

const MARK_LINE = '- 지움 표식 · Removal mark: `'

/** The line of an issue that carries its removal mark. */
export function markLine(mark) {
  return MARK_LINE + mark + '`'
}

/**
 * The body of the issue a contribution becomes.
 *
 * @param named it is posted under the contributor's own GitHub name (by the app, never by the relay)
 */
export function issueBody(c, named) {
  const lines = [MARKER]
  if (c.via === 'push') {
    lines.push('- 종류 · Kind: 앱 알림 · app notification')
    lines.push('- 앱 · App: `' + c.app + '`')
    lines.push('- 앱 이름 · App name: `' + c.label + '`')
  } else {
    lines.push('- 종류 · Kind: 문자 · text message')
    lines.push('- 보낸 번호 · Sender: `' + c.from + '`')
  }
  lines.push('- 나라 · Country: `' + c.country + '`')
  lines.push('- 언어 · Language: `' + c.language + '`')
  c.samples.forEach((sample, index) => {
    lines.push('', `### 예시 ${index + 1} · Sample ${index + 1}`)
    if (typeof sample.title === 'string') lines.push('', '제목 · Title', '', ...fenced(sample.title))
    lines.push('', '내용 · Text', '', ...fenced(sample.text))
  })
  lines.push(
    '',
    '---',
    '',
    '- 숫자는 다른 숫자로 바꾼 것이고, ○○○는 가린 낱말입니다. · Digits were replaced, and ○○○ stands for hidden words.',
    '- 올린 길 · Posted: ' + (named ? '내 GitHub 이름으로 · with a GitHub name' : '이름 없이 · without a name'),
    markLine(c.removal),
  )
  return lines.join('\n') + '\n'
}

/** The words in a code block whose fence is longer than any run of backticks in them, so nothing in them is read as Markdown. */
function fenced(text) {
  let longest = 0
  let run = 0
  for (const ch of text) {
    run = ch === '`' ? run + 1 : 0
    if (run > longest) longest = run
  }
  const fence = '`'.repeat(Math.max(3, longest + 1))
  return [fence, text, fence]
}

/** What an issue shows after its contributor asked for removal: nothing of what was contributed. */
export function removedTitle() {
  return '지워 달라고 한 기부 · Removal requested'
}

export function removedBody(mark) {
  return [
    REMOVED_MARKER,
    '올린 사람이 지워 달라고 해서 글을 가렸습니다. 관리자가 이 이슈를 지웁니다. · Hidden at the contributor’s request. A maintainer will delete this issue.',
    '',
    markLine(mark),
  ].join('\n') + '\n'
}

/** The removal mark of a secret: the SHA-256 of its UTF-8 bytes, in lower-case hex. */
export async function markOf(secret) {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(secret))
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, '0')).join('')
}

/** A removal secret as the app makes it: 32 random bytes in Base64 for URLs, without padding. */
export function isSecret(secret) {
  return typeof secret === 'string' && /^[A-Za-z0-9_-]{43}$/.test(secret)
}
