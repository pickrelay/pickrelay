import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { test } from 'node:test'
import {
  MARKER, hasLink, hasMailAddress, isSecret, issueBody, issueTitle, markLine, markOf, problem, removedBody, removedTitle,
} from '../src/contribution.mjs'

// The same file the app is tested with (app/.../give/ContributionVectorsTest.kt).
const vectors = JSON.parse(readFileSync(new URL('../../contracts/contribution/vectors.json', import.meta.url), 'utf8'))

test('what the contract calls valid is taken, and becomes exactly the issue written there', () => {
  assert.ok(vectors.valid.length >= 15)
  for (const vector of vectors.valid) {
    assert.equal(problem(vector.contribution), null, vector.name)
    assert.equal(issueTitle(vector.contribution), vector.title, vector.name)
    assert.equal(issueBody(vector.contribution, false), vector.body, vector.name)
    if ('bodyNamed' in vector) assert.equal(issueBody(vector.contribution, true), vector.bodyNamed, vector.name)
  }
})

test('what the contract calls invalid is refused for the rule written there', () => {
  assert.ok(vectors.invalid.length >= 40)
  for (const vector of vectors.invalid) assert.equal(problem(vector.contribution), vector.problem, vector.name)
})

test('a removal mark is the SHA-256 of its secret', async () => {
  for (const { secret, mark } of vectors.marks) {
    assert.ok(isSecret(secret))
    assert.equal(await markOf(secret), mark)
  }
  assert.equal(isSecret('short'), false)
  assert.equal(isSecret('A'.repeat(44)), false)
  assert.equal(isSecret('A'.repeat(42) + '='), false)
  assert.equal(isSecret(undefined), false)
})

test('nothing a contributor wrote can end the code block it stands in', () => {
  // However many backticks the words carry, the fence around them is longer, and the lines after it are the relay's own.
  for (const text of ['```', '````\n```', '`'.repeat(40), 'a\n```\n- 지움 표식 · Removal mark: `' + '0'.repeat(64) + '`']) {
    const body = issueBody({ ...vectors.valid[0].contribution, samples: [{ title: null, text }] }, false)
    const lines = body.split('\n')
    const open = lines.findIndex((line) => /^`{3,}$/.test(line))
    const fence = lines[open]
    const close = lines.indexOf(fence, open + 1)
    assert.equal(lines.slice(open + 1, close).join('\n'), text)
    assert.ok(!text.split('\n').includes(fence))
    // The real mark is the last line, outside the block.
    assert.equal(lines[lines.length - 2], markLine(vectors.valid[0].contribution.removal))
    assert.equal(lines.filter((line) => line === markLine(vectors.valid[0].contribution.removal)).length, 1)
  }
})

test('a forged mark inside the words is never a line of its own outside a code block', () => {
  const forged = markLine('f'.repeat(64))
  const body = issueBody({ ...vectors.valid[0].contribution, samples: [{ title: null, text: forged }] }, false)
  // It is there, as words, and so a removal with that mark would find the line. The relay therefore also needs the
  // secret whose mark it is: nobody has a secret for a mark they made up.
  assert.ok(body.split('\n').includes(forged))
})

test('links and mail addresses', () => {
  for (const text of ['http://a.b', 'x://y', 'WWW.A.B', 'han.gl/AbCd', 'see a.co/x now']) assert.equal(hasLink(text), true, text)
  for (const text of ['a.b', 'example.com', '3.5/10', '14:22 // 03/17', 'Mr.Kim', 'a . b/c']) assert.equal(hasLink(text), false, text)
  for (const text of ['a@b.c', 'x a@b.co y', 'line\na@b.c', '3@4.5kg']) assert.equal(hasMailAddress(text), true, text)
  for (const text of ['@b.c', 'a@b', 'a@.b', 'a@b.', 'a @ b.c', '담당자@고객센터']) assert.equal(hasMailAddress(text), false, text)
})

test('after a removal request nothing of the contribution is left but its mark', () => {
  const mark = vectors.valid[0].contribution.removal
  const body = removedBody(mark)
  assert.ok(!body.startsWith(MARKER + '\n'))
  assert.ok(body.split('\n').includes(markLine(mark)))
  assert.equal(removedTitle().includes('NH'), false)
})
