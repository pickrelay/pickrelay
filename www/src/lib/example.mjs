// The one example every page shows: a made-up deposit text and what the app sends for it.
//
// It is the text of the app's own test send (app/…/send/TestSend.kt), so "the app sends this one when you tap
// 'Send a test'" stays true, and `parsed` is what the recipe gives for it. Nothing here is computed while the pages
// are built: test/example.test.mjs reads the text with this repository's parser (parsers/js) and fails when the
// app, the recipe and this file stop agreeing.

export const example = {
  // the language of the text: pages in other languages mark it, so that it is read aloud and drawn as Korean
  lang: 'ko',
  from: '15882100',
  text: '농협 입금73,000원 11/04 23:34 352-****-4054-93 홍길동 잔액123,189원',
  receivedAt: '2026-11-04T23:34:41+09:00',
  // the same moment in seconds since 1970, as the X-PickyRelay-Timestamp header carries it
  timestamp: 1793802881,
  // the address in the app's sample screens (app-texts.mjs)
  address: 'https://example.com/hook',
  // the eventId of the contract's own example (contracts/event/)
  eventId: '01JF8M2Q7T3W9K4C6X5B0N1R2D',
  recipe: { id: 'kr.bank.transactions', version: 1 },
  parsed: {
    type: 'transaction.v1',
    institution: 'nh',
    direction: 'in',
    amount: '73000',
    currency: 'KRW',
    counterparty: '홍길동',
    balance: '123189',
    accountMask: '352-****-4054-93',
    occurredAt: '2026-11-04T23:34:00+09:00',
    rule: 'nh-2',
    ruleVersion: 1,
    confidence: 'high',
    dedupeKey: '97b180c48cd538b62ebd4bc95b21fb52',
    extra: {},
  },
}

// The body of the request the app sends for the example (contracts/event/).
export const body = {
  schema: 1,
  eventId: example.eventId,
  test: false,
  recipe: example.recipe,
  parsed: example.parsed,
}

// The fields the recipe read out of the text; the request on the page shows these in blue.
export const readFromText = ['institution', 'direction', 'amount', 'counterparty', 'balance', 'accountMask', 'occurredAt']

// The language to mark a piece of text with: nothing when it is the language of the page around it.
export const marked = (lang, pageLang) => (lang === pageLang ? undefined : lang)
