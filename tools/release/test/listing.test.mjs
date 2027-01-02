// The store pages (fastlane/metadata): the words and pictures the stores show beside the app. What a store would
// refuse or cut is found here, not on the day the page is uploaded. The limits are Google Play's; F-Droid's are the
// same or wider. The pictures themselves are taken by tools/store-shots.sh.
import assert from 'node:assert/strict'
import { existsSync, readdirSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import { test } from 'node:test'
import { fileURLToPath } from 'node:url'

const ROOT = fileURLToPath(new URL('../../../', import.meta.url))
const PAGES = join(ROOT, 'fastlane/metadata')
/** `android` is the edition people install themselves, in the folder F-Droid reads. `play` is the one on Google Play. */
const STORES = ['android', 'play']
/** Both stores show this language to everyone whose language has no page. */
const FALLBACK = 'en-US'
const BRAND = JSON.parse(readFileSync(join(ROOT, 'brands/default/brand.json'), 'utf8'))

const languages = (store) => readdirSync(join(PAGES, store)).filter((name) => !name.startsWith('.')).sort()
const text = (store, language, name) => readFileSync(join(PAGES, store, language, name), 'utf8')
/** Counted as a store counts: one for every character, however many bytes it takes. */
const length = (words) => [...words.trim()].length
const pages = () => STORES.flatMap((store) => languages(store).map((language) => ({ store, language, at: `${store}/${language}` })))

/** The size and kind of a PNG, read from its first lines. */
function png(path) {
  const bytes = readFileSync(path)
  assert.equal(bytes.subarray(0, 8).toString('hex'), '89504e470d0a1a0a', `${path} is not a PNG`)
  assert.equal(bytes.subarray(12, 16).toString('latin1'), 'IHDR', path)
  const chunks = []
  for (let at = 8; at + 8 <= bytes.length; at += 12 + bytes.readUInt32BE(at)) chunks.push(bytes.subarray(at + 4, at + 8).toString('latin1'))
  return { width: bytes.readUInt32BE(16), height: bytes.readUInt32BE(20), depth: bytes[24], colour: bytes[25], chunks, size: bytes.length }
}

/** Google Play takes a PNG of 24 bits with no transparency: colour type 2, and no colour marked as see-through. */
function assertOpaque(picture, path) {
  assert.equal(picture.depth, 8, `${path}: 8 bits a colour`)
  assert.equal(picture.colour, 2, `${path}: red, green and blue with no transparency`)
  assert.ok(!picture.chunks.includes('tRNS'), `${path}: no colour may be marked as see-through`)
  assert.ok(picture.size <= 8 * 1024 * 1024, `${path}: at most 8 MB`)
}

test('both stores have a page in the same languages, the fallback language among them', () => {
  const [first, ...others] = STORES.map(languages)
  assert.ok(first.includes(FALLBACK), `a page in ${FALLBACK}`)
  for (const other of others) assert.deepEqual(other, first)
  for (const { store, language, at } of pages()) {
    for (const name of ['title.txt', 'short_description.txt', 'full_description.txt', 'images/featureGraphic.png', 'images/phoneScreenshots']) {
      assert.ok(existsSync(join(PAGES, store, language, name)), `${at}/${name}`)
    }
  }
})

test('the words fit: 30 characters of name, 80 of summary, 4000 of description', () => {
  for (const { store, language, at } of pages()) {
    const title = text(store, language, 'title.txt')
    const summary = text(store, language, 'short_description.txt')
    const description = text(store, language, 'full_description.txt')
    assert.ok(length(title) >= 1 && length(title) <= 30, `${at}: the name has ${length(title)} characters`)
    assert.ok(length(summary) >= 1 && length(summary) <= 80, `${at}: the summary has ${length(summary)} characters`)
    assert.ok(length(description) >= 1 && length(description) <= 4000, `${at}: the description has ${length(description)} characters`)
    // One line each: a store shows them on one line, and a second line would be lost or joined.
    assert.ok(!title.trim().includes('\n'), `${at}: the name is one line`)
    assert.ok(!summary.trim().includes('\n'), `${at}: the summary is one line`)
    // The name begins with the app's own name in that language (brands/default/brand.json).
    const name = BRAND.name[language.split('-')[0]] ?? BRAND.name.default
    assert.ok(title.startsWith(name), `${at}: the name begins with ${name}`)
    const notes = join(PAGES, store, language, 'changelogs')
    for (const file of existsSync(notes) ? readdirSync(notes) : []) {
      assert.match(file, /^[1-9][0-9]*\.txt$/, `${at}/changelogs/${file}: named after the version code`)
      assert.ok(length(readFileSync(join(notes, file), 'utf8')) <= 500, `${at}/changelogs/${file}: at most 500 characters`)
    }
  }
})

test('the name and the summary praise nothing and name no price', () => {
  // Google Play refuses these in a name, and they say nothing about what the app does.
  const boast = /무료|최고|1위|인기|할인|\b(free|best|top|no\.? ?1|new|sale)\b|#1|!/iu
  for (const { store, language, at } of pages()) {
    for (const name of ['title.txt', 'short_description.txt']) {
      assert.ok(!boast.test(text(store, language, name)), `${at}/${name}`)
    }
  }
})

test('every page says from its first words that the app reads texts, and none denies it', () => {
  // Reading texts is what the app is for (2026-12-29), and Google Play asks that the page puts it in front of the reader.
  const texts = /문자|\bSMS\b|\btexts\b/iu
  for (const { store, language, at } of pages()) {
    assert.ok(texts.test(text(store, language, 'short_description.txt')), `${at}/short_description.txt`)
    const description = text(store, language, 'full_description.txt')
    assert.ok(texts.test(description.split('\n')[0]), `${at}: the first line of the description`)
    // The edition on Google Play read app notifications only up to 0.1.1, and the pages said so. That would now
    // describe another app.
    assert.doesNotMatch(description, /앱 알림만 읽|문자[^\n]*읽지 않아요|notifications only|doesn’t read texts/u, at)
  }
  for (const language of languages('play')) {
    assert.ok(texts.test(text('play', language, 'title.txt')), `play/${language}/title.txt`)
    // Why access to texts is asked for stands before how the app is set up.
    const [why, how] = language === 'ko-KR' ? ['문자 읽기를 허락받는 까닭', '이렇게 써요'] : ['Why it asks for text access', 'How it works']
    const lines = text('play', language, 'full_description.txt').split('\n')
    assert.ok(lines.includes(why) && lines.indexOf(why) < lines.indexOf(how), `play/${language}: ${why}`)
  }
})

test('a page that is not in Korean shows nothing of Korea', () => {
  // Decided on 2026-12-30: the English page is for people in the United States. A Korean bank, messenger, amount or
  // number on it reads as an app that is not for them. What the pictures show is held by StoreShotsTest: it takes
  // them on a phone of the United States.
  const korean = /[ㄱ-ㅎ가-힣₩]|Korea|\bKRW\b|\bwon\b|Kakao|Naver|Kookmin|Woori|\bNH\b|\bIBK\b|1588|\b010-/u
  for (const { store, language, at } of pages()) {
    if (language.startsWith('ko')) continue
    for (const name of ['title.txt', 'short_description.txt', 'full_description.txt']) {
      assert.doesNotMatch(text(store, language, name), korean, `${at}/${name}`)
    }
    const notes = join(PAGES, store, language, 'changelogs')
    for (const file of existsSync(notes) ? readdirSync(notes) : []) {
      assert.doesNotMatch(readFileSync(join(notes, file), 'utf8'), korean, `${at}/changelogs/${file}`)
    }
  }
})

test('the pictures are what Google Play asks for: four to eight of 1080 × 1920 and a wide one of 1024 × 500, none see-through', () => {
  const names = new Set()
  for (const { store, language, at } of pages()) {
    const folder = join(PAGES, store, language, 'images/phoneScreenshots')
    const files = readdirSync(folder).filter((name) => !name.startsWith('.')).sort()
    assert.ok(files.length >= 4 && files.length <= 8, `${at}: ${files.length} pictures`)
    // Numbered from 1 with no gap: the stores show them in the order of their names.
    files.forEach((name, index) => assert.match(name, new RegExp(`^${index + 1}-[a-z]+\\.png$`), `${at}/${name}`))
    names.add(files.join(' '))
    for (const name of files) {
      const picture = png(join(folder, name))
      assert.deepEqual([picture.width, picture.height], [1080, 1920], `${at}/${name}`)
      assertOpaque(picture, `${at}/${name}`)
    }
    const wide = png(join(PAGES, store, language, 'images/featureGraphic.png'))
    assert.deepEqual([wide.width, wide.height], [1024, 500], `${at}/featureGraphic.png`)
    assertOpaque(wide, `${at}/featureGraphic.png`)
  }
  assert.equal(names.size, 1, 'every page has the same pictures in the same order')
})
