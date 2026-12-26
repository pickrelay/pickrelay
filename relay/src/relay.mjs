// The relay for contributions posted without a name (contracts/contribution.md §4).
//
// It takes a contribution the app already masked, checks it, and has the project's bot open a GitHub issue for it.
// It stores nothing and logs nothing: no database, no file, no console line. What a request carried is gone when the
// answer is sent. Nothing about the phone is passed on to GitHub: not its address, not its headers.
//
// The handler uses only what every modern JavaScript server has (Request, Response, fetch, crypto.subtle),
// so it can be moved to another host by writing a few lines around `handle`.

import { GitHub, Upstream } from './github.mjs'
import {
  MARKER, MAX_BYTES, REMOVED_MARKER, isSecret, issueBody, issueTitle, markLine, markOf, problem, removedBody, removedTitle,
} from './contribution.mjs'

/**
 * The labels of an issue the relay opens. The second one also counts the contributions of the last hour.
 * They must exist in the repository (README.md: the table of labels to make).
 */
export const LABELS = ['contribution', 'anonymous']

/** The label of an issue whose contributor asked for removal. */
export const REMOVE_LABEL = 'remove-requested'

/** No more contributions than this are posted within an hour, from everyone together, unless HOURLY_CAP says otherwise. */
const DEFAULT_HOURLY_CAP = 30
const HOUR_MS = 60 * 60 * 1000

/**
 * Makes the relay. One relay keeps its bot while this instance of the program lives, so that the bot's token is not
 * asked for with every request; nothing else is kept.
 *
 * @param deps for tests: `fetch` to reach GitHub and `now` for the clock
 * @returns `handle(request, env)`, which answers one request. `env` holds GITHUB_REPOSITORY ("owner/name"),
 *   GITHUB_CLIENT_ID, GITHUB_APP_PRIVATE_KEY (secret), and optionally GITHUB_INSTALLATION_ID and HOURLY_CAP
 */
export function createRelay(deps = {}) {
  const reach = deps.fetch ?? ((input, init) => fetch(input, init))
  const now = deps.now ?? Date.now
  let bot = null
  let botKey = ''

  function botFor(config) {
    const key = [config.repository, config.clientId, config.installationId, config.privateKey].join('\n')
    if (!bot || botKey !== key) {
      bot = new GitHub(config, reach, now)
      botKey = key
    }
    return bot
  }

  return async function handle(request, env) {
    try {
      const url = new URL(request.url)
      if (url.pathname === '/') {
        if (request.method !== 'GET' && request.method !== 'HEAD') return refuse(405, 'method', { Allow: 'GET, HEAD' })
        return new Response(request.method === 'HEAD' ? null : 'PickyRelay contribution relay. Nothing is stored.\n', {
          status: 200,
          headers: { 'Content-Type': 'text/plain; charset=utf-8', 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff' },
        })
      }
      if (url.pathname === '/v1/contributions' || url.pathname === '/v1/removals') {
        if (request.method !== 'POST') return refuse(405, 'method', { Allow: 'POST' })
        const config = configOf(env)
        if (!config) return refuse(503, 'not-set-up')
        const body = await jsonBody(request)
        if (body instanceof Response) return body
        const github = botFor(config)
        return url.pathname === '/v1/contributions'
          ? await contribute(body, config, github, now)
          : await askRemoval(body, config, github)
      }
      return refuse(404, 'not-found')
    } catch (e) {
      // GitHub is down, limits the bot, or the bot is not set up right: the phone may try again later.
      if (e instanceof Upstream) return refuse(503, 'busy', { 'Retry-After': '600' })
      // Nothing is written about what went wrong: an error may carry words of the request.
      return refuse(500, 'failed')
    }
  }
}

/** The relay as a host runs it. */
export const handle = createRelay()

async function contribute(c, config, github, now) {
  const broken = problem(c)
  if (broken) return answer(400, { error: 'invalid', problem: broken })

  // The newest contributions the relay posted: when as many as the cap came within the hour, this one waits.
  const cap = config.hourlyCap
  const recent = await github.call(
    'GET',
    `/repos/${config.repository}/issues?labels=${LABELS[1]}&state=all&sort=created&direction=desc&per_page=${cap}`,
  )
  if (recent.status !== 200) throw new Upstream(recent.status)
  const list = await recent.json()
  if (!Array.isArray(list)) throw new Upstream(502)
  if (list.length >= cap) {
    const oldest = Date.parse(list[cap - 1]?.created_at)
    if (!Number.isNaN(oldest) && now() - oldest < HOUR_MS) return refuse(429, 'busy', { 'Retry-After': '3600' })
  }

  const made = await github.call('POST', `/repos/${config.repository}/issues`, {
    title: issueTitle(c),
    body: issueBody(c, false),
    labels: LABELS,
  })
  if (made.status !== 201) throw new Upstream(made.status)
  const issue = await made.json()
  if (!Number.isSafeInteger(issue.number) || issue.number < 1) throw new Upstream(502)
  return answer(201, { issue: issue.number, url: `https://github.com/${config.repository}/issues/${issue.number}` })
}

/**
 * The contributor of an issue asks for its removal, and proves to be the contributor with the secret whose mark the
 * issue carries. The words are taken out of the issue at once and it is closed and labelled; deleting it for good is
 * left to a maintainer (GitHub lets only people do that). An issue without that mark is answered like one that does
 * not exist, so that nobody learns anything by guessing. An issue a maintainer already deleted is answered as gone.
 */
async function askRemoval(body, config, github) {
  if (body === null || typeof body !== 'object' || Array.isArray(body)) return answer(400, { error: 'invalid', problem: 'shape' })
  if (!Number.isSafeInteger(body.issue) || body.issue < 1) return answer(400, { error: 'invalid', problem: 'issue' })
  if (!isSecret(body.secret)) return answer(400, { error: 'invalid', problem: 'secret' })
  const path = `/repos/${config.repository}/issues/${body.issue}`
  const found = await github.call('GET', path)
  // Deleted by a maintainer. That is public (the page of a deleted issue says so), so it is told whatever the secret:
  // the phone then knows that nothing is left to ask for.
  if (found.status === 410) return refuse(410, 'gone')
  if (found.status === 404 || found.status === 301) return refuse(404, 'not-found')
  if (found.status !== 200) throw new Upstream(found.status)
  const issue = await found.json()
  const mark = await markOf(body.secret)
  // The issue must be a contribution (its first line says so) whose last line is the mark of this secret.
  // A page that was edited in a browser has the line ends of Windows; both kinds are read.
  const lines = typeof issue.body === 'string' ? issue.body.split(/\r?\n/) : []
  while (lines.length > 0 && lines[lines.length - 1] === '') lines.pop()
  const ours = lines[0] === MARKER || lines[0] === REMOVED_MARKER
  if (issue.pull_request || !ours || lines[lines.length - 1] !== markLine(mark)) return refuse(404, 'not-found')
  // Labelled first: when the second step fails, the next try finds the mark again and finishes the work.
  const labelled = await github.call('POST', path + '/labels', { labels: [REMOVE_LABEL] })
  if (labelled.status !== 200) throw new Upstream(labelled.status)
  // Asked before, and the words were taken out then: the answer is the same.
  if (lines[0] === REMOVED_MARKER) return answer(200, { asked: true })
  const hidden = await github.call('PATCH', path, {
    title: removedTitle(),
    body: removedBody(mark),
    state: 'closed',
    state_reason: 'not_planned',
  })
  if (hidden.status !== 200) throw new Upstream(hidden.status)
  return answer(200, { asked: true })
}

/** What the relay needs to know to work; null while one of them is missing (the relay is not set up yet). */
function configOf(env) {
  const repository = text(env?.GITHUB_REPOSITORY)
  const clientId = text(env?.GITHUB_CLIENT_ID)
  const privateKey = text(env?.GITHUB_APP_PRIVATE_KEY)
  if (!/^[A-Za-z0-9][A-Za-z0-9-]{0,38}\/[A-Za-z0-9._-]{1,100}$/.test(repository) || !clientId || !privateKey) return null
  const installationId = text(env?.GITHUB_INSTALLATION_ID)
  if (installationId && !/^[0-9]{1,20}$/.test(installationId)) return null
  const cap = Number.parseInt(text(env?.HOURLY_CAP) || String(DEFAULT_HOURLY_CAP), 10)
  if (!Number.isSafeInteger(cap) || cap < 1 || cap > 100) return null
  return { repository, clientId, privateKey, installationId, hourlyCap: cap }
}

function text(value) {
  return typeof value === 'string' ? value.trim() : ''
}

/** The JSON of a request, or the answer that refuses it: not JSON by its header, too long, or not readable as JSON. */
async function jsonBody(request) {
  const type = (request.headers.get('Content-Type') || '').split(';')[0].trim().toLowerCase()
  if (type !== 'application/json') return refuse(415, 'not-json')
  const declared = Number(request.headers.get('Content-Length'))
  if (declared > MAX_BYTES) return refuse(413, 'too-long')
  // The length is not taken on trust: reading stops as soon as the body is longer than a contribution can be.
  const chunks = []
  let size = 0
  if (request.body) {
    const reader = request.body.getReader()
    for (;;) {
      const { done, value } = await reader.read()
      if (done) break
      size += value.byteLength
      if (size > MAX_BYTES) {
        await reader.cancel()
        return refuse(413, 'too-long')
      }
      chunks.push(value)
    }
  }
  const bytes = new Uint8Array(size)
  let at = 0
  for (const chunk of chunks) {
    bytes.set(chunk, at)
    at += chunk.byteLength
  }
  try {
    return JSON.parse(new TextDecoder('utf-8', { fatal: true }).decode(bytes))
  } catch {
    return refuse(400, 'not-json')
  }
}

function refuse(status, error, headers = {}) {
  return answer(status, { error }, headers)
}

function answer(status, body, headers = {}) {
  return new Response(JSON.stringify(body) + '\n', {
    status,
    headers: {
      'Content-Type': 'application/json; charset=utf-8',
      'Cache-Control': 'no-store',
      'X-Content-Type-Options': 'nosniff',
      ...headers,
    },
  })
}
