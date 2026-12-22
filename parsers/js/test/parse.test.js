"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { parse, RecipeBook } = require("../index.js");
const repo = require("../support/repo.js");

const BANK = "kr.bank.transactions";
const text = "농협 입금150,000원 12/03 09:12 351-****-5678-90 김철수 잔액1,204,500원";
const receivedAt = "2026-12-03T09:12:41+09:00";
const event = (name) => repo.json("contracts/event/examples/valid/" + name + ".json");
const unparsed = (reason) => ({ type: "unparsed", reason });

test("a text of a bank becomes a transaction", () => {
  const { recipe, parsed } = parse({ via: "sms", from: "15882100", text, receivedAt });
  assert.deepEqual(recipe, { id: BANK, version: RecipeBook.bundled().recipes.find((r) => r.id === BANK).version });
  assert.deepEqual(parsed, {
    type: "transaction.v1",
    institution: "nh",
    direction: "in",
    amount: "150000",
    currency: "KRW",
    counterparty: "김철수",
    balance: "1204500",
    accountMask: "351-****-5678-90",
    occurredAt: "2026-12-03T09:12:00+09:00",
    rule: "nh-2",
    ruleVersion: parsed.ruleVersion,
    confidence: "high",
    dedupeKey: parsed.dedupeKey,
    extra: {},
  });
  assert.match(parsed.dedupeKey, /^[0-9a-f]{32}$/);
  assert.equal(JSON.stringify(Object.keys(parsed)), JSON.stringify(["type", "institution", "direction", "amount", "currency", "counterparty", "balance", "accountMask", "occurredAt", "rule", "ruleVersion", "confidence", "dedupeKey", "extra"]));
});

test("an event as the app sends it is read from its original text", () => {
  const sent = event("transaction-with-original-text");
  const { recipe, parsed } = parse(sent);
  assert.equal(recipe.id, BANK);
  for (const key of ["type", "institution", "direction", "amount", "currency", "counterparty", "balance", "accountMask", "occurredAt", "rule", "confidence", "extra"]) {
    assert.deepEqual(parsed[key], sent.parsed[key], key);
  }
  // The raw part alone, and the same fields under the names the tests of recipes use, read the same.
  assert.deepEqual(parse(sent.raw).parsed, parsed);
  assert.deepEqual(parse({ via: "sms", from: sent.raw.from, text: sent.raw.text, receivedAt: sent.raw.receivedAt }).parsed, parsed);
  assert.deepEqual(parse(event("test-send")).parsed, parsed, "a test send is read like any other; what to do with it is the server's call");
});

test("the same transaction has the same key however it arrived", () => {
  const first = parse({ via: "sms", from: "15882100", text, receivedAt }).parsed;
  const again = parse({ via: "sms", from: "+82 1588-2100", text: "[Web발신]\n" + text.replace(/ /g, "  "), receivedAt: "2026-12-03T09:13:59+09:00" }).parsed;
  assert.equal(again.dedupeKey, first.dedupeKey);
  assert.equal(again.extra.foreignSender, true, "the bank's number written the international way is marked");
  const other = parse({ via: "sms", from: "15882100", text: text.replace("150,000", "150,001"), receivedAt }).parsed;
  assert.notEqual(other.dedupeKey, first.dedupeKey);
});

test("what no rule reads comes back unparsed, with the reason", () => {
  const sms = (fields) => parse({ via: "sms", from: "15882100", receivedAt, ...fields });
  assert.deepEqual(sms({ text: text.replace("입금", "출금") }).parsed, unparsed("no-rule"));
  assert.equal(sms({ text: text.replace("입금", "출금") }).recipe.id, BANK);
  assert.deepEqual(sms({ text: "[Web발신] 농협 고객님 이벤트 안내" }).parsed, unparsed("filtered"));
  assert.deepEqual(sms({ text: text + " 취소" }).parsed, unparsed("no-rule"), "a word the rule must not take");
  assert.deepEqual(sms({ text: "" }).parsed, unparsed("filtered"));
  assert.deepEqual(sms({ text: "입금 " + "가".repeat(1001) }).parsed, unparsed("no-rule"), "a text longer than 1000 characters");
  assert.deepEqual(sms({ text: text.replace("김철수", "김\u0085철수") }).parsed, unparsed("no-rule"), "a text with U+0085");
  assert.deepEqual(sms({ from: "0212345678", text }), { recipe: null, parsed: unparsed("unknown-source") });
  assert.deepEqual(sms({ from: null, text }), { recipe: null, parsed: unparsed("unknown-source") });
  assert.deepEqual(sms({ from: undefined, text }), { recipe: null, parsed: unparsed("unknown-source") });
  const chat = parse({ via: "push", app: "com.kakao.talk", title: "엄마", text: "밥 먹었니", receivedAt: 1797639247000 });
  assert.deepEqual(chat, { recipe: { id: "global.messenger.chat", version: chat.recipe.version }, parsed: unparsed("raw-only") });
  assert.deepEqual(parse({ via: "push", app: "nh.smart.banking", title: "입금", text, receivedAt }).parsed, unparsed("raw-only"), "an app whose notifications are passed on as they are");
  assert.deepEqual(parse({ via: "push", app: "com.example.unknown", title: null, text, receivedAt }), { recipe: null, parsed: unparsed("unknown-source") });
});

test("events without a text to read", () => {
  assert.deepEqual(parse(event("transaction-details-only")), { recipe: { id: BANK, version: RecipeBook.bundled().recipes[0].version }, parsed: unparsed("no-text") });
  assert.deepEqual(parse(event("hidden-by-android")).parsed, unparsed("no-text"));
  assert.equal(parse(event("hidden-by-android")).recipe.id, "global.messenger.chat");
  assert.deepEqual(parse({ schema: 1, eventId: "01JF8M2Q7T3W9K4C6X5B0N1R2D", test: false, recipe: null }), { recipe: null, parsed: unparsed("no-text") });
  assert.deepEqual(parse({ via: "sms", from: "15882100", text: null, receivedAt }).parsed, unparsed("no-text"));
  assert.deepEqual(parse({ via: "sms", from: "15882100", receivedAt }).parsed, unparsed("no-text"));
  assert.deepEqual(parse(event("chat-message")).parsed, unparsed("raw-only"));
  assert.deepEqual(parse(event("card-original-text-only")).parsed, unparsed("raw-only"));
  for (const name of ["chosen-by-hand", "text-without-sender", "system-notification"]) {
    assert.deepEqual(parse(event(name)), { recipe: null, parsed: unparsed("unknown-source") }, name);
  }
});

test("the recipe an event names is asked first, and a recipe this parser does not have changes nothing", () => {
  const sent = { via: "sms", from: "15882100", text, receivedAt };
  assert.equal(parse({ ...sent, recipe: { id: BANK, version: 99 } }).parsed.rule, "nh-2");
  assert.equal(parse({ ...sent, recipe: BANK }).parsed.rule, "nh-2");
  assert.equal(parse({ ...sent, recipe: { id: "kr.card.payments", version: 1 } }).recipe.id, BANK, "the event named another recipe, but only this one reads the text");
  assert.equal(parse({ ...sent, recipe: { id: "xx.later.recipe", version: 1 } }).recipe.id, BANK);
  assert.equal(parse({ ...sent, recipe: null }).recipe.id, BANK);
  assert.deepEqual(parse({ schema: 1, eventId: "x", recipe: { id: "xx.later.recipe", version: 1 } }), { recipe: null, parsed: unparsed("no-text") });
});

test("the channel is taken from via, from source, or from what is there", () => {
  assert.equal(parse({ source: "sms", from: "15882100", text, receivedAt }).parsed.rule, "nh-2");
  assert.equal(parse({ from: "15882100", text, receivedAt }).parsed.rule, "nh-2");
  assert.equal(parse({ app: "com.kakao.talk", title: "엄마", text: "밥 먹었니", receivedAt }).parsed.reason, "raw-only");
  assert.equal(parse({ via: "push", source: "sms", from: "15882100", text, receivedAt }).parsed.reason, "unknown-source", "via wins over source");
});

test("when it was received may be a time with its offset, a Date or milliseconds", () => {
  const ms = Date.parse(receivedAt);
  const expected = "2026-12-03T09:12:00+09:00";
  for (const given of [receivedAt, ms, new Date(ms), "2026-12-03T00:12:41Z", "2026-12-03T00:12:41.5Z", ms + 0.5]) {
    assert.equal(parse({ via: "sms", from: "15882100", text, receivedAt: given }).parsed.occurredAt, expected, String(given));
  }
  // Without a year in the text, the year comes from the receipt.
  assert.equal(parse({ via: "sms", from: "15882100", text, receivedAt: "2031-12-04T00:00:00+09:00" }).parsed.occurredAt, "2031-12-03T09:12:00+09:00");
  assert.equal(parse({ via: "sms", from: "15882100", text, receivedAt: "2032-01-02T00:00:00+09:00" }).parsed.occurredAt, "2031-12-03T09:12:00+09:00");
  // Without a receipt, now: the text is of this year or of the one next to it.
  assert.match(parse({ via: "sms", from: "15882100", text }).parsed.occurredAt, /^[0-9]{4}-12-03T09:12:00\+09:00$/);
  // A receipt far from any calendar: the text cannot be given a year, so no rule reads it.
  assert.deepEqual(parse({ via: "sms", from: "15882100", text, receivedAt: 1e300 }).parsed, unparsed("no-rule"));
  assert.deepEqual(parse({ via: "sms", from: "15882100", text, receivedAt: -1e300 }).parsed, unparsed("no-rule"));
});

test("what cannot be an event is said aloud", () => {
  const sent = { via: "sms", from: "15882100", text, receivedAt };
  for (const notEvent of [undefined, null, "text", 5, [], [sent]]) assert.throws(() => parse(notEvent), TypeError);
  assert.throws(() => parse({ ...sent, via: "fax" }), TypeError);
  assert.throws(() => parse({ ...sent, via: "SMS" }), TypeError);
  assert.throws(() => parse({ ...sent, text: 5 }), TypeError);
  assert.throws(() => parse({ ...sent, from: 15882100 }), TypeError);
  assert.throws(() => parse({ schema: 1, eventId: "x", raw: "text" }), TypeError);
  for (const bad of ["2026-12-03 09:12:41", "2026-12-03T09:12:41", "yesterday", "", {}, [], true, NaN, Infinity, new Date(NaN)]) {
    assert.throws(() => parse({ ...sent, receivedAt: bad }), TypeError, String(bad));
  }
});

test("a book reads with its own list, and tells what one recipe makes of a text", () => {
  const book = RecipeBook.fromList({ schema: 1, version: 3, published: "2026-12-22", recipes: [repo.json("recipes/global/messenger/recipe.json")] });
  assert.deepEqual(book.parse({ via: "sms", from: "15882100", text, receivedAt }), { recipe: null, parsed: unparsed("unknown-source") });
  assert.deepEqual(book.read("global.messenger.chat", { via: "push", app: "com.kakao.talk", title: "엄마", text: "밥", receivedAt }), { read: "original" });
  assert.deepEqual(book.read("global.messenger.chat", { via: "push", app: "com.example.other", title: "엄마", text: "밥", receivedAt }), { read: "none" });
  assert.throws(() => book.read(BANK, { via: "sms", from: "15882100", text, receivedAt }), RangeError);
  assert.throws(() => book.read("global.messenger.chat", event("transaction-details-only")), TypeError, "an event without its original text");
});

test("nothing given to parse() is changed", () => {
  const sent = event("transaction-with-original-text");
  const before = JSON.stringify(sent);
  const first = parse(sent);
  first.parsed.amount = "changed";
  first.parsed.extra.added = true;
  assert.equal(JSON.stringify(sent), before);
  assert.equal(parse(sent).parsed.amount, "73000", "a result does not share its parts with the next one");
  assert.deepEqual(parse(sent).parsed.extra, {});
});
