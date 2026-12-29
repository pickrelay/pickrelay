// South Korea: what a phone there shows in the app, and the example its page tells.
// Everything a page draws that differs from country to country is in these files, never in a component.
//
// The example is the text of the app's own test send (app/…/send/TestSend.kt), so "the app sends this one when you
// tap 'Send a test'" stays true, and `parsed` is what the recipe gives for it. Nothing here is computed while the
// pages are built: test/example.test.mjs reads the text with this repository's parser (parsers/js) and fails when
// the app, the recipe and this file stop agreeing.
import { address } from '../app-texts.mjs'
import { dashed } from '../lib/coverage.mjs'
import { bank, suggestedIn } from '../lib/recipes.mjs'

export const example = {
  // the language of the alert: a page in another language marks it, so that it is read aloud and drawn as Korean
  lang: 'ko',
  source: 'sms',
  from: '15882100',
  text: '농협 입금73,000원 11/04 23:34 352-****-4054-93 홍길동 잔액123,189원',
  receivedAt: '2026-11-04T23:34:41+09:00',
  // the same moment in seconds since 1970, as the X-PickyRelay-Timestamp header carries it
  timestamp: 1793802881,
  // the address in the app's sample screens
  address: address.url,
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

export default {
  code: 'KR',
  // what Android calls the country, in the language of the phone
  name: { en: 'South Korea', ko: '대한민국' },
  // the app can be installed from Google Play here (open since 2026-12-28), free of charge in this currency
  onPlay: true,
  currency: 'KRW',
  // the recipes the app's first screen suggests here, in the app's order
  suggested: suggestedIn('KR'),
  // the recipe the three screens of "how" walk through; a country without one shows custom setup
  recipe: bank,
  // the two banks of the app's sample screen
  chosenBanks: ['nh', 'woori'],
  // The app's sample alert, in three places of the app: the line that leaves on the first screen, and the preview
  // of 'What will be sent'. An alert is shown the way its sender wrote it, so it has a language of its own.
  sample: { lang: 'ko', heroLine: '입금 73,000원', amount: '73,000원', name: '홍길동', bank: '농협은행' },
  example,
  body,
  // the fields the recipe read out of the text; the request on the page shows these in blue
  readFromText: ['institution', 'direction', 'amount', 'counterparty', 'balance', 'accountMask', 'occurredAt'],
  // how the sender of the example is written on a phone here
  sender: dashed(example.from),
  // Words that belong to this country only. No page of another country may show one of them
  // (test/content.test.mjs); letters in Korean are looked for separately.
  marks: ['KRW', '₩', 'NH Bank', 'Nonghyup', 'Kakao', 'Seoul', '1588', '+09:00'],
}
