// GitHub as the project's bot (a GitHub App): the relay signs a short-lived token with the app's private key,
// trades it for an installation token that can only touch issues of the one repository, and uses that.
// Nothing here is written anywhere: the installation token is kept in memory until it runs out.

const API = 'https://api.github.com'

/** The version of GitHub's REST API this was written against (docs.github.com, read 2026-12-23). */
const API_VERSION = '2026-03-10'

/** GitHub refuses requests without a User-Agent. It names the relay, never the phone that asked. */
const USER_AGENT = 'pickyrelay-relay'

/** A token is asked for again this long before it runs out. */
const EARLY_MS = 5 * 60 * 1000

/** GitHub answered in a way the relay cannot use (it is down, limits the bot, or the bot is not set up right). */
export class Upstream extends Error {
  constructor(status) {
    super('GitHub answered ' + status)
    this.status = status
  }
}

/**
 * @param config.clientId the GitHub App's client ID (not secret)
 * @param config.privateKey the app's private key as GitHub hands it out (PEM, PKCS#1 or PKCS#8)
 * @param config.repository "owner/name"
 * @param config.installationId the installation of the app on the repository; looked up when not given
 * @param fetchImpl how to reach GitHub (tests give their own)
 * @param now the clock, in milliseconds
 */
export class GitHub {
  constructor(config, fetchImpl, now) {
    this.config = config
    this.fetch = fetchImpl
    this.now = now
    this.token = null
    this.installationId = config.installationId || null
  }

  /** GET, POST or PATCH on the repository as the bot. A token GitHub no longer takes is replaced once. */
  async call(method, path, body) {
    let response = await this.send(method, path, body, await this.installationToken())
    if (response.status === 401) {
      this.token = null
      response = await this.send(method, path, body, await this.installationToken())
    }
    return response
  }

  async send(method, path, body, token) {
    const headers = {
      'User-Agent': USER_AGENT,
      Accept: 'application/vnd.github+json',
      'X-GitHub-Api-Version': API_VERSION,
      Authorization: 'Bearer ' + token,
    }
    // An answer that points elsewhere is never followed: it is handed back as it is, and counts as a failure.
    const init = { method, headers, redirect: 'manual' }
    if (body !== undefined) {
      headers['Content-Type'] = 'application/json; charset=utf-8'
      init.body = JSON.stringify(body)
    }
    return this.fetch(API + path, init)
  }

  async installationToken() {
    const now = this.now()
    if (this.token && this.token.until - EARLY_MS > now) return this.token.value
    const jwt = await appToken(this.config.clientId, this.config.privateKey, now)
    if (!this.installationId) {
      const found = await this.send('GET', `/repos/${this.config.repository}/installation`, undefined, jwt)
      if (found.status !== 200) throw new Upstream(found.status)
      const id = (await found.json()).id
      if (!Number.isSafeInteger(id) || id < 1) throw new Upstream(502)
      this.installationId = String(id)
    }
    // Asked for no more than the relay needs: the issues of the one repository.
    const name = this.config.repository.split('/')[1]
    const made = await this.send(
      'POST',
      `/app/installations/${this.installationId}/access_tokens`,
      { repositories: [name], permissions: { issues: 'write' } },
      jwt,
    )
    if (made.status !== 201) throw new Upstream(made.status)
    const answer = await made.json()
    const until = Date.parse(answer.expires_at)
    if (typeof answer.token !== 'string' || answer.token === '' || Number.isNaN(until)) throw new Upstream(502)
    this.token = { value: answer.token, until }
    return answer.token
  }
}

/** The token a GitHub App shows to prove it is the app: a JWT signed with its private key (RS256), good for nine minutes. */
export async function appToken(clientId, privateKeyPem, nowMs) {
  const seconds = Math.floor(nowMs / 1000)
  const header = base64Url(new TextEncoder().encode(JSON.stringify({ alg: 'RS256', typ: 'JWT' })))
  // Issued a minute ago, as GitHub asks: the two clocks need not agree to the second.
  const claims = base64Url(new TextEncoder().encode(JSON.stringify({ iat: seconds - 60, exp: seconds + 9 * 60, iss: clientId })))
  const key = await crypto.subtle.importKey(
    'pkcs8',
    pkcs8(privateKeyPem),
    { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' },
    false,
    ['sign'],
  )
  const signature = await crypto.subtle.sign('RSASSA-PKCS1-v1_5', key, new TextEncoder().encode(header + '.' + claims))
  return header + '.' + claims + '.' + base64Url(new Uint8Array(signature))
}

/**
 * The key as PKCS#8 bytes. GitHub hands out "BEGIN RSA PRIVATE KEY" (PKCS#1), which the Web Crypto API does not read:
 * such a key is put inside the PKCS#8 wrapper as it is. A "BEGIN PRIVATE KEY" file is PKCS#8 already.
 */
export function pkcs8(pem) {
  const text = String(pem).replace(/\\n/g, '\n')
  const match = /-----BEGIN (RSA )?PRIVATE KEY-----([A-Za-z0-9+/=\s]+)-----END (RSA )?PRIVATE KEY-----/.exec(text)
  if (!match || match[1] !== match[3]) throw new Error('the private key is not a PEM file')
  const der = Uint8Array.from(atob(match[2].replace(/\s+/g, '')), (c) => c.charCodeAt(0))
  if (!match[1]) return der
  // PrivateKeyInfo ::= SEQUENCE { version 0, algorithm rsaEncryption, privateKey OCTET STRING (the PKCS#1 key) }
  const algorithm = [0x30, 0x0d, 0x06, 0x09, 0x2a, 0x86, 0x48, 0x86, 0xf7, 0x0d, 0x01, 0x01, 0x01, 0x05, 0x00]
  const key = [0x04, ...derLength(der.length), ...der]
  const inner = [0x02, 0x01, 0x00, ...algorithm, ...key]
  return Uint8Array.from([0x30, ...derLength(inner.length), ...inner])
}

function derLength(length) {
  if (length < 0x80) return [length]
  const bytes = []
  for (let rest = length; rest > 0; rest = Math.floor(rest / 256)) bytes.unshift(rest % 256)
  return [0x80 | bytes.length, ...bytes]
}

function base64Url(bytes) {
  let binary = ''
  for (const b of bytes) binary += String.fromCharCode(b)
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}
