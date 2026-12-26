import assert from 'node:assert/strict'
import { test } from 'node:test'
import { createRelay } from '../src/relay.mjs'
import { MARKER, REMOVED_MARKER, issueBody, issueTitle, markLine } from '../src/contribution.mjs'
import { CLIENT_ID, FakeGitHub, INSTALLATION, MARK, MARK_SECRET, REPOSITORY, contribution, env, json, jwtProblem, newKey, post } from '../support/fake-github.mjs'

const key = newKey()
const START = Date.parse('2026-12-23T03:00:00Z')

/** A relay with its own GitHub and a clock the test moves. */
function setUp(envMore = {}) {
  const time = { now: START }
  const clock = () => time.now
  const github = new FakeGitHub(key, clock)
  const handle = createRelay({ fetch: github.fetch, now: clock })
  return { time, github, call: (request) => handle(request, env(key, envMore)) }
}

async function body(response) {
  return JSON.parse(await response.text())
}

test('a contribution becomes an issue of the bot, and the phone gets its number', async () => {
  const { github, call } = setUp()
  const sent = contribution()
  const response = await call(post('/v1/contributions', sent))
  assert.equal(response.status, 201)
  assert.deepEqual(await body(response), { issue: 128, url: `https://github.com/${REPOSITORY}/issues/128` })
  assert.equal(response.headers.get('Cache-Control'), 'no-store')

  const made = github.issues.get(128)
  assert.equal(made.title, issueTitle(sent))
  assert.equal(made.body, issueBody(sent, false))
  assert.ok(made.body.startsWith(MARKER + '\n'))
  assert.ok(made.body.includes('이름 없이 · without a name'))
  assert.deepEqual(made.labels.map((l) => l.name), ['contribution', 'anonymous'])
})

test('the bot proves itself as GitHub asks, and asks for no more than the issues of the one repository', async () => {
  const { github, call, time } = setUp()
  await call(post('/v1/contributions', contribution()))
  const [lookup, token, ...rest] = github.requests
  assert.equal(lookup.path, `/repos/${REPOSITORY}/installation`)
  assert.equal(jwtProblem(lookup.headers.authorization.slice(7), key.publicKey, time.now), null)
  assert.equal(token.path, `/app/installations/${INSTALLATION}/access_tokens`)
  assert.deepEqual(token.body, { repositories: ['example-repo'], permissions: { issues: 'write' } })
  for (const request of github.requests) {
    assert.equal(request.host, 'api.github.com')
    assert.equal(request.headers['x-github-api-version'], '2026-03-10')
    assert.equal(request.headers.accept, 'application/vnd.github+json')
    // An answer that points elsewhere is not followed.
    assert.equal(request.redirect, 'manual')
  }
  assert.deepEqual(rest.map((r) => r.method + ' ' + r.path.split('?')[0]), [
    `GET /repos/${REPOSITORY}/issues`,
    `POST /repos/${REPOSITORY}/issues`,
  ])
})

test('nothing about the phone is passed on to GitHub', async () => {
  const { github, call } = setUp()
  await call(post('/v1/contributions', contribution()))
  await call(post('/v1/removals', { issue: 128, secret: MARK_SECRET }))
  assert.ok(github.requests.length >= 6)
  for (const request of github.requests) {
    assert.deepEqual(
      Object.keys(request.headers).filter((name) => name !== 'content-type').sort(),
      ['accept', 'authorization', 'user-agent', 'x-github-api-version'],
    )
    assert.equal(request.headers['user-agent'], 'pickyrelay-relay')
    const whole = JSON.stringify(request)
    assert.ok(!whole.includes('203.0.113.7'))
    assert.ok(!whole.includes('who=someone'))
  }
})

test('the token of the bot is asked for once and used again until it runs out', async () => {
  const { github, call, time } = setUp()
  await call(post('/v1/contributions', contribution()))
  await call(post('/v1/contributions', contribution()))
  assert.equal(github.tokenCount, 1)
  // Five minutes before it runs out it is not used any more.
  time.now += 56 * 60 * 1000
  assert.equal((await call(post('/v1/contributions', contribution()))).status, 201)
  assert.equal(github.tokenCount, 2)
  // The installation is looked up only once.
  assert.equal(github.requests.filter((r) => r.path.endsWith('/installation')).length, 1)
})

test('an installation given in the settings is not looked up', async () => {
  const { github, call } = setUp({ GITHUB_INSTALLATION_ID: String(INSTALLATION) })
  assert.equal((await call(post('/v1/contributions', contribution()))).status, 201)
  assert.equal(github.requests.filter((r) => r.path.endsWith('/installation')).length, 0)
})

test('a token GitHub no longer takes is replaced once', async () => {
  const { github, call } = setUp()
  await call(post('/v1/contributions', contribution()))
  github.tokens.clear()
  assert.equal((await call(post('/v1/contributions', contribution()))).status, 201)
  assert.equal(github.tokenCount, 2)
})

test('a key in the other form (PKCS#8) and one whose line breaks were written as \\n work too', async () => {
  for (const pem of [key.pkcs8, key.pkcs1.replace(/\n/g, '\\n')]) {
    const { call } = setUp({ GITHUB_APP_PRIVATE_KEY: pem })
    assert.equal((await call(post('/v1/contributions', contribution()))).status, 201)
  }
})

test('what the contract does not allow is refused before GitHub is asked anything', async () => {
  const cases = [
    [contribution({ appVersion: '0.1.0' }), 'unknown-field'],
    [contribution({ samples: [{ text: '보기 https://example.com' }] }), 'link'],
    [contribution({ samples: [{ text: '문의 help@example.com' }] }), 'mail'],
    [contribution({ removal: 'x' }), 'removal'],
    [[], 'shape'],
  ]
  for (const [sent, problem] of cases) {
    const { github, call } = setUp()
    const response = await call(post('/v1/contributions', sent))
    assert.equal(response.status, 400)
    assert.deepEqual(await body(response), { error: 'invalid', problem })
    assert.equal(github.requests.length, 0)
  }
})

test('a body that is too long is refused, whatever its header says', async () => {
  const long = JSON.stringify(contribution({ samples: [{ text: 'x'.repeat(17 * 1024) }] }))
  const { github, call } = setUp()
  // With an honest length.
  assert.equal((await call(post('/v1/contributions', long))).status, 413)
  // Without a length: a body that comes in pieces.
  const pieces = new ReadableStream({
    start(controller) {
      for (let at = 0; at < long.length; at += 4096) controller.enqueue(new TextEncoder().encode(long.slice(at, at + 4096)))
      controller.close()
    },
  })
  const streamed = new Request('https://relay.example/v1/contributions', {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: pieces, duplex: 'half',
  })
  assert.equal(streamed.headers.get('Content-Length'), null)
  const response = await call(streamed)
  assert.equal(response.status, 413)
  assert.deepEqual(await body(response), { error: 'too-long' })
  assert.equal(github.requests.length, 0)
})

test('the longest contribution the contract allows fits', async () => {
  const { call } = setUp()
  // Ten samples of the longest title and text are more than the body may be: the body limit is the tighter one.
  const big = contribution({ samples: [{ title: 'T'.repeat(200), text: 'x'.repeat(2000) }, { text: 'y'.repeat(2000) }] })
  assert.equal((await call(post('/v1/contributions', big))).status, 201)
})

test('what is not JSON is refused', async () => {
  const { github, call } = setUp()
  assert.equal((await call(post('/v1/contributions', '{"type":'))).status, 400)
  assert.equal((await call(post('/v1/contributions', new TextDecoder('latin1').decode(Uint8Array.of(0x7b, 0x22, 0xff, 0x22, 0x7d))))).status, 400)
  const form = await call(post('/v1/contributions', 'type=contribution.v1', { 'Content-Type': 'application/x-www-form-urlencoded' }))
  assert.equal(form.status, 415)
  const plain = await call(post('/v1/contributions', contribution(), { 'Content-Type': 'text/plain' }))
  assert.equal(plain.status, 415)
  assert.equal(github.requests.length, 0)
})

test('only the two paths take a POST, and the front page says what this is', async () => {
  const { github, call } = setUp()
  const front = await call(new Request('https://relay.example/'))
  assert.equal(front.status, 200)
  assert.equal(await front.text(), 'PickyRelay contribution relay. Nothing is stored.\n')
  assert.equal((await call(new Request('https://relay.example/', { method: 'POST', body: 'x' }))).status, 405)
  const get = await call(new Request('https://relay.example/v1/contributions'))
  assert.equal(get.status, 405)
  assert.equal(get.headers.get('Allow'), 'POST')
  assert.equal((await call(post('/v1/contribution', contribution()))).status, 404)
  assert.equal((await call(post('/v1/contributions/', contribution()))).status, 404)
  assert.equal((await call(post('/v2/contributions', contribution()))).status, 404)
  assert.equal(github.requests.length, 0)
})

test('a relay that is not set up says so and asks GitHub nothing', async () => {
  const time = { now: START }
  const github = new FakeGitHub(key, () => time.now)
  const handle = createRelay({ fetch: github.fetch, now: () => time.now })
  const whole = env(key)
  for (const missing of ['GITHUB_REPOSITORY', 'GITHUB_CLIENT_ID', 'GITHUB_APP_PRIVATE_KEY']) {
    const response = await handle(post('/v1/contributions', contribution()), { ...whole, [missing]: '' })
    assert.equal(response.status, 503)
    assert.deepEqual(await body(response), { error: 'not-set-up' })
  }
  for (const wrong of [{ GITHUB_REPOSITORY: 'no-slash' }, { GITHUB_REPOSITORY: 'a/b/c' }, { HOURLY_CAP: '0' }, { HOURLY_CAP: '101' }, { GITHUB_INSTALLATION_ID: 'x' }]) {
    assert.equal((await handle(post('/v1/contributions', contribution()), { ...whole, ...wrong })).status, 503)
  }
  assert.equal((await handle(post('/v1/contributions', contribution()), undefined)).status, 503)
  assert.equal(github.requests.length, 0)
})

test('no more than the cap is posted within an hour, from everyone together', async () => {
  const { github, call, time } = setUp({ HOURLY_CAP: '3' })
  for (let i = 0; i < 3; i++) {
    assert.equal((await call(post('/v1/contributions', contribution()))).status, 201)
    time.now += 60 * 1000
  }
  const fourth = await call(post('/v1/contributions', contribution()))
  assert.equal(fourth.status, 429)
  assert.deepEqual(await body(fourth), { error: 'busy' })
  assert.equal(fourth.headers.get('Retry-After'), '3600')
  assert.equal(github.issues.size, 3)
  // An hour after the first of the three, one more fits.
  time.now = START + 60 * 60 * 1000
  assert.equal((await call(post('/v1/contributions', contribution()))).status, 201)
  assert.equal((await call(post('/v1/contributions', contribution()))).status, 429)
  // What others posted under their own name does not count.
  assert.ok(github.calls.filter((r) => r.method === 'GET').every((r) => r.path.includes('labels=anonymous') && r.path.includes('per_page=3')))
})

test('when GitHub does not do its part the phone is told to try later, and nothing is half done', async () => {
  for (const [method, pathEnd, status] of [
    ['GET', '/installation', 404],
    ['POST', '/access_tokens', 403],
    ['GET', '/issues', 500],
    ['POST', '/issues', 422],
    ['POST', '/issues', 301],
  ]) {
    const { github, call } = setUp()
    github.override = (m, path) => (m === method && path.split('?')[0].endsWith(pathEnd) ? json(status, { message: 'no' }) : undefined)
    const response = await call(post('/v1/contributions', contribution()))
    assert.equal(response.status, 503, `${method} …${pathEnd} answered ${status}`)
    assert.deepEqual(await body(response), { error: 'busy' })
    assert.equal(github.issues.size, 0)
  }
})

test('an answer of GitHub that makes no sense is a failure, not an issue', async () => {
  const { github, call } = setUp()
  github.override = (m, path) => (m === 'POST' && path.endsWith('/issues') ? json(201, { number: 'x' }) : undefined)
  assert.equal((await call(post('/v1/contributions', contribution()))).status, 503)
  github.override = (m, path) => (m === 'GET' && path.includes('/issues?') ? json(200, { not: 'a list' }) : undefined)
  assert.equal((await call(post('/v1/contributions', contribution()))).status, 503)
  github.override = () => new Response('<html>', { status: 200 })
  assert.equal((await call(post('/v1/contributions', contribution()))).status, 500)
})

test('the contributor can ask for removal: the words go at once, and a maintainer is told', async () => {
  const { github, call } = setUp()
  await call(post('/v1/contributions', contribution()))
  const response = await call(post('/v1/removals', { issue: 128, secret: MARK_SECRET }))
  assert.equal(response.status, 200)
  assert.deepEqual(await body(response), { asked: true })
  const issue = github.issues.get(128)
  assert.equal(issue.state, 'closed')
  assert.equal(issue.state_reason, 'not_planned')
  assert.equal(issue.title, '지워 달라고 한 기부 · Removal requested')
  assert.ok(issue.body.startsWith(REMOVED_MARKER + '\n'))
  assert.ok(!issue.body.includes('58,214'))
  assert.ok(!issue.body.includes('NH올원뱅크'))
  assert.ok(issue.labels.some((l) => l.name === 'remove-requested'))
  // The mark stays, so that asking again gets the same answer.
  assert.ok(issue.body.split('\n').includes(markLine(MARK)))
  const patches = () => github.calls.filter((r) => r.method === 'PATCH').length
  assert.equal(patches(), 1)
  assert.equal((await call(post('/v1/removals', { issue: 128, secret: MARK_SECRET }))).status, 200)
  assert.equal(patches(), 1)
})

test('a removal that stopped half way is finished by asking again', async () => {
  const { github, call } = setUp()
  await call(post('/v1/contributions', contribution()))
  github.override = (m) => (m === 'PATCH' ? json(502, { message: 'no' }) : undefined)
  assert.equal((await call(post('/v1/removals', { issue: 128, secret: MARK_SECRET }))).status, 503)
  assert.equal(github.issues.get(128).state, 'open')
  github.override = null
  assert.equal((await call(post('/v1/removals', { issue: 128, secret: MARK_SECRET }))).status, 200)
  assert.equal(github.issues.get(128).state, 'closed')
})

test('an issue a maintainer already deleted is answered as gone, whatever the secret', async () => {
  const { github, call } = setUp()
  await call(post('/v1/contributions', contribution()))
  github.issues.delete(128)
  github.deleted.add(128)
  const mine = await call(post('/v1/removals', { issue: 128, secret: MARK_SECRET }))
  const other = await call(post('/v1/removals', { issue: 128, secret: 'AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA' }))
  assert.equal(mine.status, 410)
  assert.deepEqual(await mine.json(), { error: 'gone' })
  assert.equal(other.status, 410)
  assert.ok(github.calls.every((r) => r.method !== 'PATCH' && !r.path.endsWith('/labels')))
})

test('without the right secret an issue is answered like one that does not exist, and stays as it is', async () => {
  const { github, call } = setUp()
  await call(post('/v1/contributions', contribution()))
  const before = JSON.stringify(github.issues.get(128))
  const other = 'AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA'
  const wrong = await call(post('/v1/removals', { issue: 128, secret: other }))
  const missing = await call(post('/v1/removals', { issue: 999, secret: MARK_SECRET }))
  assert.equal(wrong.status, 404)
  assert.equal(missing.status, 404)
  assert.equal(await wrong.text(), await missing.text())
  assert.equal(JSON.stringify(github.issues.get(128)), before)
  assert.ok(github.calls.every((r) => r.method !== 'PATCH' && !r.path.endsWith('/labels')))

  const at = new Date(START).toISOString()
  const put = (number, body, more = {}) => github.issues.set(number, { number, title: 't', body, state: 'open', labels: [], created_at: at, ...more })
  const ask = async (number) => (await call(post('/v1/removals', { issue: number, secret: MARK_SECRET }))).status
  // The mark must be the last line of a contribution, not words somewhere in an issue someone else wrote.
  put(300, `${MARKER}\nsee ${markLine(MARK)} here\n`)
  assert.equal(await ask(300), 404)
  put(301, `${MARKER}\n${markLine(MARK)}\nmore words\n`)
  assert.equal(await ask(301), 404)
  put(302, `an issue of another kind\n${markLine(MARK)}\n`)
  assert.equal(await ask(302), 404)
  // A mark written into the words of a contribution is not its last line.
  put(303, issueBody(contribution({ removal: 'f'.repeat(64), samples: [{ text: markLine(MARK) }] }), false))
  assert.equal(await ask(303), 404)
  // A pull request is never touched.
  put(304, `${MARKER}\n${markLine(MARK)}\n`, { pull_request: {} })
  assert.equal(await ask(304), 404)
  assert.ok(github.calls.every((r) => r.method !== 'PATCH' && !r.path.endsWith('/labels')))
})

test('an issue that was edited in a browser (other line ends, no line break at its end) can still be removed', async () => {
  const { github, call } = setUp()
  const body = issueBody(contribution(), false).replace(/\n/g, '\r\n').replace(/(\r\n)+$/, '')
  github.issues.set(400, { number: 400, title: 't', body, state: 'open', labels: [], created_at: new Date(START).toISOString() })
  assert.equal((await call(post('/v1/removals', { issue: 400, secret: MARK_SECRET }))).status, 200)
  assert.equal(github.issues.get(400).state, 'closed')
})

test('a removal request that is not one is refused', async () => {
  const { github, call } = setUp()
  for (const [sent, problem] of [
    [{ issue: 0, secret: MARK_SECRET }, 'issue'],
    [{ issue: '128', secret: MARK_SECRET }, 'issue'],
    [{ issue: 1.5, secret: MARK_SECRET }, 'issue'],
    [{ issue: 128, secret: 'short' }, 'secret'],
    [{ issue: 128, secret: MARK_SECRET + '=' }, 'secret'],
    [{ issue: 128 }, 'secret'],
    [[128], 'shape'],
  ]) {
    const response = await call(post('/v1/removals', sent))
    assert.equal(response.status, 400)
    assert.deepEqual(await body(response), { error: 'invalid', problem })
  }
  assert.equal(github.requests.length, 0)
})

test('a contribution posted under a GitHub name carries the same mark, so its removal works the same way', async () => {
  const { github, call } = setUp()
  // What the app posts itself with the contributor's own token.
  const sent = contribution()
  github.issues.set(500, { number: 500, title: issueTitle(sent), body: issueBody(sent, true), state: 'open', labels: [], created_at: new Date(START).toISOString() })
  assert.equal((await call(post('/v1/removals', { issue: 500, secret: MARK_SECRET }))).status, 200)
  assert.equal(github.issues.get(500).state, 'closed')
})

test('the relay writes nothing down: no console line, whatever happens', async () => {
  const written = []
  const names = ['log', 'info', 'warn', 'error', 'debug', 'trace']
  const kept = names.map((name) => console[name])
  names.forEach((name) => { console[name] = (...args) => written.push([name, ...args]) })
  try {
    const { github, call } = setUp()
    await call(post('/v1/contributions', contribution()))
    await call(post('/v1/contributions', contribution({ samples: [{ text: 'https://example.com' }] })))
    await call(post('/v1/contributions', '{"type":'))
    await call(post('/v1/removals', { issue: 128, secret: MARK_SECRET }))
    await call(post('/v1/removals', { issue: 5, secret: MARK_SECRET }))
    github.override = () => { throw new Error('the network is gone, with words of the request: 입금 58,214원') }
    assert.equal((await call(post('/v1/contributions', contribution()))).status, 500)
    github.override = () => json(500, { message: 'no' })
    assert.equal((await call(post('/v1/contributions', contribution()))).status, 503)
  } finally {
    names.forEach((name, index) => { console[name] = kept[index] })
  }
  assert.deepEqual(written, [])
})

test('an answer never carries what went wrong inside', async () => {
  const { github, call } = setUp()
  github.override = () => { throw new Error('secret words') }
  const response = await call(post('/v1/contributions', contribution()))
  assert.deepEqual(await body(response), { error: 'failed' })
  assert.equal(CLIENT_ID.length > 0, true)
})
