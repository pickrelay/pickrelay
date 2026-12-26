// A GitHub that lives in the test: it answers the few calls the relay makes, checks that the bot proves itself the
// way GitHub asks, and remembers every request so a test can look at what was really sent.
// Nothing here touches the network, and the bot's key is made anew for every run.
import { createVerify, generateKeyPairSync } from 'node:crypto'

export const REPOSITORY = 'example-org/example-repo'
export const CLIENT_ID = 'Iv23liEXAMPLEclientid'
export const INSTALLATION = 4242

export function newKey() {
  const { privateKey, publicKey } = generateKeyPairSync('rsa', { modulusLength: 2048 })
  return {
    // The form GitHub hands a key out in.
    pkcs1: privateKey.export({ type: 'pkcs1', format: 'pem' }),
    pkcs8: privateKey.export({ type: 'pkcs8', format: 'pem' }),
    pkcs8Der: privateKey.export({ type: 'pkcs8', format: 'der' }),
    publicKey,
  }
}

export function env(key, more = {}) {
  return { GITHUB_REPOSITORY: REPOSITORY, GITHUB_CLIENT_ID: CLIENT_ID, GITHUB_APP_PRIVATE_KEY: key.pkcs1, ...more }
}

/** Whether [jwt] is what GitHub takes from the app with [publicKey] at [nowMs]; else why not. */
export function jwtProblem(jwt, publicKey, nowMs) {
  const parts = String(jwt).split('.')
  if (parts.length !== 3) return 'not three parts'
  const header = JSON.parse(Buffer.from(parts[0], 'base64url').toString('utf8'))
  const claims = JSON.parse(Buffer.from(parts[1], 'base64url').toString('utf8'))
  if (header.alg !== 'RS256') return 'alg ' + header.alg
  const verifier = createVerify('RSA-SHA256')
  verifier.update(parts[0] + '.' + parts[1])
  if (!verifier.verify(publicKey, Buffer.from(parts[2], 'base64url'))) return 'the signature does not fit'
  const seconds = Math.floor(nowMs / 1000)
  if (claims.iss !== CLIENT_ID) return 'iss ' + claims.iss
  if (!Number.isInteger(claims.iat) || claims.iat > seconds) return 'iat is not in the past'
  if (!Number.isInteger(claims.exp) || claims.exp <= seconds) return 'exp is not in the future'
  if (claims.exp - seconds > 600) return 'exp is more than ten minutes ahead'
  return null
}

export class FakeGitHub {
  /** @param clock the same clock the relay gets */
  constructor(key, clock) {
    this.key = key
    this.clock = clock
    /** Every request, in order: { method, path, headers, body }. */
    this.requests = []
    this.issues = new Map()
    this.nextNumber = 128
    this.tokens = new Map()
    this.tokenCount = 0
    /** A test may answer a call itself: (method, path) => Response | undefined. */
    this.override = null
    /** The numbers of issues a maintainer deleted. */
    this.deleted = new Set()
  }

  /** The fetch the relay is given. */
  fetch = async (input, init = {}) => {
    const url = new URL(String(input))
    const method = init.method || 'GET'
    const headers = Object.fromEntries(Object.entries(init.headers || {}).map(([name, value]) => [name.toLowerCase(), value]))
    const body = init.body === undefined ? undefined : JSON.parse(init.body)
    const path = url.pathname + url.search
    this.requests.push({ method, host: url.host, path, headers, body, redirect: init.redirect })
    if (url.origin !== 'https://api.github.com') return json(500, { message: 'not GitHub' })
    if (!headers['user-agent']) return json(403, { message: 'a User-Agent is required' })
    const forced = this.override?.(method, path)
    if (forced) return forced
    const auth = headers.authorization || ''
    if (!auth.startsWith('Bearer ')) return json(401, { message: 'no token' })
    const token = auth.slice('Bearer '.length)

    if (method === 'GET' && url.pathname === `/repos/${REPOSITORY}/installation`) {
      const why = jwtProblem(token, this.key.publicKey, this.clock())
      return why ? json(401, { message: why }) : json(200, { id: INSTALLATION })
    }
    if (method === 'POST' && url.pathname === `/app/installations/${INSTALLATION}/access_tokens`) {
      const why = jwtProblem(token, this.key.publicKey, this.clock())
      if (why) return json(401, { message: why })
      const value = 'ghs_test' + ++this.tokenCount
      const until = this.clock() + 60 * 60 * 1000
      this.tokens.set(value, until)
      return json(201, { token: value, expires_at: new Date(until).toISOString() })
    }
    const until = this.tokens.get(token)
    if (until === undefined || until <= this.clock()) return json(401, { message: 'Bad credentials' })

    const issues = `/repos/${REPOSITORY}/issues`
    if (method === 'GET' && url.pathname === issues) {
      const label = url.searchParams.get('labels')
      const perPage = Number(url.searchParams.get('per_page') || 30)
      const list = [...this.issues.values()]
        .filter((issue) => issue.labels.some((l) => l.name === label))
        .sort((a, b) => Date.parse(b.created_at) - Date.parse(a.created_at))
        .slice(0, perPage)
      return json(200, list)
    }
    if (method === 'POST' && url.pathname === issues) {
      const number = this.nextNumber++
      const issue = {
        number,
        html_url: `https://github.com/${REPOSITORY}/issues/${number}`,
        title: body.title,
        body: body.body,
        state: 'open',
        labels: (body.labels || []).map((name) => ({ name })),
        created_at: new Date(this.clock()).toISOString(),
      }
      this.issues.set(number, issue)
      return json(201, issue)
    }
    const one = /^\/repos\/[^/]+\/[^/]+\/issues\/([0-9]+)(\/labels)?$/.exec(url.pathname)
    if (one && url.pathname.startsWith(issues + '/')) {
      // GitHub answers 410 for an issue a maintainer deleted, to whoever may read the repository.
      if (this.deleted.has(Number(one[1]))) return json(410, { message: 'This issue was deleted' })
      const issue = this.issues.get(Number(one[1]))
      if (!issue) return json(404, { message: 'Not Found' })
      if (one[2] && method === 'POST') {
        for (const name of body.labels) if (!issue.labels.some((l) => l.name === name)) issue.labels.push({ name })
        return json(200, issue.labels)
      }
      if (!one[2] && method === 'GET') return json(200, issue)
      if (!one[2] && method === 'PATCH') {
        for (const field of ['title', 'body', 'state', 'state_reason']) if (field in body) issue[field] = body[field]
        return json(200, issue)
      }
    }
    return json(404, { message: 'Not Found' })
  }

  /** The requests that were made with the bot's installation token (not the ones that fetch a token). */
  get calls() {
    return this.requests.filter((r) => !r.path.endsWith('/installation') && !r.path.endsWith('/access_tokens'))
  }
}

export function json(status, body) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

export const MARK_SECRET = 'AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8'
export const MARK = 'ea866a757e4c38babfa8127cbe9a409d3e1f93a00ff1488ff735fcf917afffd0'

/** A contribution as the app sends it. Every word and number in it is made up. */
export function contribution(more = {}) {
  return {
    type: 'contribution.v1',
    via: 'push',
    app: 'com.nonghyup.nhallonebank',
    label: 'NH올원뱅크',
    country: 'KR',
    language: 'ko',
    samples: [{ title: '입금', text: '입금 58,214원 ○○○ 잔액 901,337원' }],
    removal: MARK,
    ...more,
  }
}

/** A request as a phone would make it, with the headers a host puts on it that tell about the phone. */
export function post(path, body, headers = {}) {
  return new Request('https://relay.example' + path, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'User-Agent': 'PickyRelay',
      'CF-Connecting-IP': '203.0.113.7',
      'X-Forwarded-For': '203.0.113.7',
      'X-Real-IP': '203.0.113.7',
      Cookie: 'who=someone',
      ...headers,
    },
    body: typeof body === 'string' ? body : JSON.stringify(body),
  })
}
