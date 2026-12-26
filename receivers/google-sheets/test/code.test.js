"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { deploy, sign } = require("../support/apps-script.js");
const repo = require("../support/repo.js");

/**
 * Code.gs run on a stand-in for Apps Script (support/apps-script.js). These tests hold the code to the contracts:
 * which sends are taken, what is answered, and what is written. They cannot show how Google Sheets itself shows a
 * cell; that is checked once on a real sheet (README.md).
 */

const KEY = "K7QF2M4X9RTD7Q2F";
const MAIN = "PickyRelay";
const TESTS = "PickyRelay test";
const COLUMNS = [
  "added", "occurredAt", "receivedAt", "type", "institution", "direction", "amount", "currency", "counterparty", "balance", "accountMask",
  "source", "from", "title", "text", "redacted", "recipe", "rule", "confidence", "extra", "dedupeKey", "eventId",
];

const example = (name) => repo.json("contracts/event/examples/valid/" + name + ".json");
const body = (event) => JSON.stringify(event);

/** The rows of a tab below its titles, as a person sees them, each as {column: value}. */
function rows(script, name) {
  const sheet = script.sheet(name);
  if (sheet === null) return [];
  return sheet.held().slice(1).map((cells) => {
    assert.equal(cells.length, COLUMNS.length);
    return Object.fromEntries(COLUMNS.map((column, i) => [column, cells[i]]));
  });
}

const at = (iso) => new Date(iso).getTime();

test("a send signed with the key of the sheet is taken, and written once", () => {
  const script = deploy({ key: KEY });
  const event = example("transaction-with-original-text");
  assert.deepEqual(script.post(body(event), KEY), { ok: true });
  const written = rows(script, MAIN);
  assert.equal(written.length, 1);
  const row = written[0];
  const tx = event.parsed;
  assert.equal(row.added.getTime(), script.state.now);
  assert.equal(row.occurredAt.getTime(), at(tx.occurredAt));
  assert.equal(row.receivedAt.getTime(), at(event.raw.receivedAt));
  assert.equal(row.type, "transaction.v1");
  assert.equal(row.institution, tx.institution);
  assert.equal(row.direction, tx.direction);
  assert.equal(row.amount, Number(tx.amount));
  assert.equal(row.currency, tx.currency);
  assert.equal(row.counterparty, tx.counterparty);
  assert.equal(row.balance, Number(tx.balance));
  assert.equal(row.accountMask, tx.accountMask);
  assert.equal(row.source, "sms");
  assert.equal(row.from, event.raw.from);
  assert.equal(row.title, "");
  assert.equal(row.text, event.raw.text);
  assert.equal(row.redacted, "");
  assert.equal(row.recipe, event.recipe.id + " v" + event.recipe.version);
  assert.equal(row.rule, tx.rule + " v" + tx.ruleVersion);
  assert.equal(row.confidence, tx.confidence);
  assert.equal(row.dedupeKey, tx.dedupeKey);
  assert.equal(row.eventId, event.eventId);
  assert.equal(script.sheet(TESTS), null, "no tab for tests until a test is sent");
});

test("the test values of the contract fit (contracts/signing/vectors.json)", () => {
  const { vectors } = repo.json("contracts/signing/vectors.json");
  assert.ok(vectors.length >= 7);
  for (const v of vectors) {
    const script = deploy({ key: v.key, now: Number(v.timestamp) * 1000 });
    const answer = script.post(v.body, null, {});
    assert.equal(answer.error, "no-signature", v.name);
    const taken = script.raw({ parameter: { pickyrelay_ts: v.timestamp, pickyrelay_sig: v.signature }, postData: { contents: v.body } });
    assert.deepEqual(taken, { ok: true }, v.name);
    // and the stand-in's own signing is the contract's
    assert.equal(sign(v.key, v.timestamp, v.body), v.signature, v.name);
  }
});

test("what is not from the phone is not written", () => {
  const event = example("transaction-with-original-text");
  const sent = body(event);
  const now = 1797639247000;
  const cases = {
    "no signature": [(s) => s.post(sent, null), "no-signature"],
    "another key": [(s) => s.post(sent, "W3HN8BVC5JZPM4XK"), "wrong-signature"],
    "the text changed on the way": [(s) => s.post(sent, KEY, { body: sent.replace("73000", "93000") }), "wrong-signature"],
    "a signature of another time": [(s) => s.post(sent, KEY, { signature: sign(KEY, "1797639000", sent) }), "wrong-signature"],
    "a time that is no number": [(s) => s.post(sent, KEY, { timestamp: "now" }), "wrong-signature"],
    "a time with a sign": [(s) => s.post(sent, KEY, { timestamp: "-1797639247" }), "wrong-signature"],
    "a signature cut short": [(s) => s.post(sent, KEY, { signature: sign(KEY, String(now / 1000), sent).slice(0, 40) }), "wrong-signature"],
    "a signature in capitals": [(s) => s.post(sent, KEY, { signature: sign(KEY, String(now / 1000), sent).toUpperCase() }), "wrong-signature"],
    "sent five minutes and a second ago": [(s) => s.post(sent, KEY, { timestamp: String(now / 1000 - 301) }), "old"],
    "sent five minutes and a second from now": [(s) => s.post(sent, KEY, { timestamp: String(now / 1000 + 301) }), "old"],
  };
  for (const [name, [send, why]] of Object.entries(cases)) {
    const script = deploy({ key: KEY, now });
    const answer = send(script);
    assert.equal(answer.ok, false, name);
    assert.equal(answer.error, why, name);
    assert.equal(typeof answer.message, "string", name);
    assert.equal(script.sheet(MAIN), null, name + ": nothing is written, not even the tab");
    assert.equal(script.state.locks, 0, name);
  }
  // Exactly five minutes is still fresh, both ways.
  for (const off of [300, -300]) {
    const script = deploy({ key: KEY, now });
    assert.deepEqual(script.post(sent, KEY, { timestamp: String(now / 1000 + off) }), { ok: true });
  }
});

test("one of several signatures is enough, and the key may be written with spaces", () => {
  const sent = body(example("chosen-by-hand"));
  const script = deploy({ key: " K7QF 2M4X\t9RTD 7Q2F \r\n" });
  const timestamp = String(Math.floor(script.state.now / 1000));
  const ours = sign(KEY, timestamp, sent);
  assert.deepEqual(script.post(sent, KEY, { signature: "v2=abc, " + ours }), { ok: true });
  assert.equal(rows(script, MAIN).length, 1);
});

test("without a key every send is taken", () => {
  for (const key of [undefined, "", "  \t"]) {
    const script = deploy(key === undefined ? {} : { key });
    assert.deepEqual(script.post(body(example("chosen-by-hand")), null), { ok: true });
    assert.deepEqual(script.post(body(example("chat-message")), "any key at all"), { ok: true });
    assert.equal(rows(script, MAIN).length, 2);
  }
});

test("the same event sent again is answered ok and written once", () => {
  const script = deploy({ key: KEY });
  const first = body(example("transaction-with-original-text"));
  const second = body(example("card-original-text-only"));
  assert.deepEqual(script.post(first, KEY), { ok: true });
  assert.deepEqual(script.post(second, KEY), { ok: true });
  script.state.now += 60_000;
  assert.deepEqual(script.post(first, KEY), { ok: true, duplicate: true });
  assert.deepEqual(script.post(second, KEY), { ok: true, duplicate: true });
  assert.equal(rows(script, MAIN).length, 2);
  assert.equal(script.state.locks, 4);
  assert.equal(script.state.releases, 4, "the lock is given back every time");
});

test("a test send goes to a tab of its own", () => {
  const script = deploy({ key: KEY });
  const event = example("test-send");
  assert.equal(event.test, true);
  assert.deepEqual(script.post(body(event), KEY), { ok: true });
  assert.deepEqual(script.post(body(event), KEY), { ok: true, duplicate: true });
  assert.equal(script.sheet(MAIN), null);
  const written = rows(script, TESTS);
  assert.equal(written.length, 1);
  assert.equal(written[0].eventId, event.eventId);
  assert.equal(written[0].amount, Number(event.parsed.amount));
});

test("every example of the contract is taken and nothing of it is lost", () => {
  const files = repo.jsonFiles("contracts/event/examples/valid");
  assert.ok(files.length >= 11);
  const script = deploy({ key: KEY });
  for (const file of files) {
    const event = repo.json(file);
    assert.deepEqual(script.post(body(event), KEY), { ok: true }, file);
    const written = rows(script, event.test ? TESTS : MAIN);
    const row = written[written.length - 1];
    assert.equal(row.eventId, event.eventId, file);
    assert.equal(row.recipe, event.recipe === null ? "" : event.recipe.id + " v" + event.recipe.version, file);
    if (event.raw !== undefined) {
      assert.equal(row.source, event.raw.source, file);
      assert.equal(row.from, (event.raw.source === "push" ? event.raw.app : event.raw.from) ?? "", file);
      assert.equal(row.title, event.raw.title ?? "", file);
      assert.equal(row.text, event.raw.text ?? "", file);
      assert.equal(row.redacted, event.raw.redacted ? true : "", file);
      assert.equal(row.receivedAt.getTime(), at(event.raw.receivedAt), file);
    }
    if (event.parsed === undefined) {
      assert.equal(row.type, "raw.v1", file);
      for (const column of ["occurredAt", "institution", "direction", "amount", "currency", "counterparty", "balance", "accountMask", "rule", "confidence", "extra", "dedupeKey"]) {
        assert.equal(row[column], "", file + ": " + column);
      }
    } else {
      assert.equal(row.type, event.parsed.type, file);
      if (event.parsed.type === "transaction.v1") {
        assert.equal(row.amount, Number(event.parsed.amount), file);
        assert.equal(row.balance, event.parsed.balance === null ? "" : Number(event.parsed.balance), file);
        assert.equal(row.counterparty, event.parsed.counterparty ?? "", file);
        assert.equal(row.dedupeKey, event.parsed.dedupeKey ?? "", file);
        assert.equal(row.extra, Object.keys(event.parsed.extra).length === 0 ? "" : JSON.stringify(event.parsed.extra), file);
        if (event.parsed.occurredAt === null) assert.equal(row.occurredAt, "", file);
        else assert.equal(row.occurredAt.getTime(), at(event.parsed.occurredAt), file);
      } else {
        // A shape with no columns of its own: all of it is in one cell.
        assert.deepEqual(JSON.parse(row.extra), event.parsed, file);
      }
    }
  }
  assert.equal(rows(script, MAIN).length + rows(script, TESTS).length, files.length);
});

test("details that came without the original text", () => {
  const script = deploy({});
  const event = example("transaction-details-only");
  assert.equal(event.raw, undefined);
  assert.deepEqual(script.post(body(event), null), { ok: true });
  const [row] = rows(script, MAIN);
  assert.equal(row.amount, Number(event.parsed.amount));
  for (const column of ["receivedAt", "source", "from", "title", "text", "redacted"]) assert.equal(row[column], "", column);

  // A chat message without its original text carries the app, the title and the words itself.
  const message = {
    schema: 1, eventId: "01JF8M300000000000000CHAT1", test: false, recipe: { id: "global.messenger.chat", version: 2 },
    parsed: { type: "message.v1", app: "com.example.chat", room: "가족", sender: "엄마", title: "엄마", text: "저녁 먹었니", receivedAt: "2026-12-19T19:02:11+09:00", extra: {} },
  };
  assert.deepEqual(script.post(body(message), null), { ok: true });
  const chat = rows(script, MAIN)[1];
  assert.equal(chat.type, "message.v1");
  assert.equal(chat.source, "push");
  assert.equal(chat.from, "com.example.chat");
  assert.equal(chat.title, "엄마");
  assert.equal(chat.text, "저녁 먹었니");
  assert.equal(chat.receivedAt.getTime(), at("2026-12-19T19:02:11+09:00"));
  assert.deepEqual(JSON.parse(chat.extra), message.parsed);
});

test("the sheet is never left to guess what a text is", () => {
  const script = deploy({});
  const tricky = ["=IMPORTXML(\"https://example.com\",\"//a\")", "+8215882100", "-1", "0212345678", "1/2", "TRUE", "'quoted", "1e5", "12:30", " 띄어 쓴 글 "];
  tricky.forEach((text, i) => {
    const event = example("transaction-with-original-text");
    event.eventId = "01JF8M3000000000000000000" + "0123456789"[i];
    event.raw.text = text;
    event.raw.from = text;
    event.parsed.counterparty = text;
    event.parsed.accountMask = text;
    assert.deepEqual(script.post(body(event), null), { ok: true }, text);
  });
  const sheet = script.sheet(MAIN);
  // Every text is handed over with the apostrophe that marks it as a text; numbers, dates and true are not texts.
  for (const cells of sheet.rows.slice(1)) {
    for (const cell of cells) {
      if (typeof cell === "string" && cell !== "") assert.equal(cell[0], "'", JSON.stringify(cell));
      else assert.ok(cell === "" || cell === true || typeof cell === "number" || Object.prototype.toString.call(cell) === "[object Date]", String(cell));
    }
  }
  rows(script, MAIN).forEach((row, i) => {
    for (const column of ["text", "from", "counterparty", "accountMask"]) assert.equal(row[column], tricky[i], column);
  });
});

test("an amount the sheet can add up, and one too long for it", () => {
  const script = deploy({});
  const amounts = [["73000", 73000], ["12.50", 12.5], ["0", 0], ["000", 0], ["999999999999999", 999999999999999], ["0.000001", 0.000001], ["1234567890123456", "1234567890123456"], ["12345678901234.567", "12345678901234.567"]];
  amounts.forEach(([amount, held], i) => {
    const event = example("transaction-with-original-text");
    event.eventId = "01JF8M3000000000000000000" + "0123456789"[i];
    event.parsed.amount = amount;
    event.parsed.balance = "-" + amount;
    assert.deepEqual(script.post(body(event), null), { ok: true });
    const row = rows(script, MAIN)[i];
    assert.equal(row.amount, held, amount);
    assert.equal(row.balance, typeof held === "number" ? -held : "-" + amount, amount);
  });
});

test("the titles are written once, in the language of the spreadsheet", () => {
  const korean = deploy({ locale: "ko_KR" });
  const english = deploy({ locale: "en_US" });
  for (const script of [korean, english]) {
    script.post(body(example("transaction-with-original-text")), null);
    script.post(body(example("card-original-text-only")), null);
    const sheet = script.sheet(MAIN);
    assert.equal(sheet.rows.length, 3);
    assert.equal(sheet.frozen, 1);
    assert.equal(sheet.rows[0].length, COLUMNS.length);
    assert.equal(new Set(sheet.rows[0]).size, COLUMNS.length, "no two columns share a title");
    // The three dates of every row are shown the same way.
    for (const row of [2, 3]) for (const column of [1, 2, 3]) assert.equal(sheet.formats.get(row + ":" + column), "yyyy-mm-dd hh:mm:ss");
    assert.equal(sheet.formats.has("2:4"), false);
  }
  assert.deepEqual(korean.sheet(MAIN).rows[0].slice(0, 8), ["적은 시각", "거래 시각", "받은 시각", "종류", "기관", "구분", "금액", "통화"]);
  assert.deepEqual(english.sheet(MAIN).rows[0].slice(0, 8), ["Added", "Occurred", "Received", "Type", "Institution", "Direction", "Amount", "Currency"]);
  assert.match(korean.post("x", null).message, /PickyRelay 앱이 보내는 모양이 아니에요/);
  assert.match(english.post("x", null).message, /not what the PickyRelay app sends/);
});

test("what is not an event of the app is refused", () => {
  const good = example("chosen-by-hand");
  const cases = {
    "not JSON": ["<html>", "not-json"],
    "a list": ["[]", "not-an-event"],
    "a text": ["\"hello\"", "not-an-event"],
    "null": ["null", "not-an-event"],
    "no schema": [body({ ...good, schema: undefined }), "not-an-event"],
    "a schema written as a text": [body({ ...good, schema: "1" }), "not-an-event"],
    "a newer schema": [body({ ...good, schema: 2 }), "newer-schema"],
    "no event id": [body({ ...good, eventId: undefined }), "not-an-event"],
    "an event id that is no ULID": [repo.text("contracts/event/examples/invalid/event-id-not-ulid.json"), "not-an-event"],
    "an event id with a line break": [repo.text("contracts/event/examples/invalid/event-id-with-line-break.json"), "not-an-event"],
    "no test flag": [repo.text("contracts/event/examples/invalid/test-flag-missing.json"), "not-an-event"],
    "nothing to write": [repo.text("contracts/event/examples/invalid/nothing-to-send.json"), "not-an-event"],
    "the example of a newer schema": [repo.text("contracts/event/examples/invalid/schema-2.json"), "newer-schema"],
  };
  for (const [name, [sent, why]] of Object.entries(cases)) {
    const script = deploy({ key: KEY });
    const answer = script.post(sent, KEY);
    assert.equal(answer.ok, false, name);
    assert.equal(answer.error, why, name);
    assert.equal(script.sheet(MAIN), null, name);
  }
  const script = deploy({});
  for (const e of [undefined, {}, { parameter: {} }, { parameter: {}, postData: {} }, { parameter: {}, postData: { contents: "" } }]) {
    assert.equal(script.raw(e).error, "no-body");
  }
});

test("opening the address in a browser writes nothing and is never an ok", () => {
  const script = deploy({ key: KEY });
  const answer = script.get();
  assert.equal(answer.ok, false);
  assert.equal(answer.error, "post-only");
  assert.equal(script.sheet(MAIN), null);
});

test("a sheet that is busy asks the app to send again", () => {
  const script = deploy({ key: KEY });
  script.state.busy = true;
  const sent = body(example("chosen-by-hand"));
  const answer = script.post(sent, KEY);
  assert.equal(answer.ok, false);
  assert.equal(answer.error, "busy");
  assert.equal(script.sheet(MAIN), null);
  script.state.busy = false;
  assert.deepEqual(script.post(sent, KEY), { ok: true });
});

test("a problem in the script is an answer the app can read, and the lock is given back", () => {
  const script = deploy({});
  script.state.noBook = true;
  const answer = script.post(body(example("chosen-by-hand")), null);
  assert.equal(answer.ok, false);
  assert.equal(answer.error, "script-error");
  assert.match(answer.detail, /no spreadsheet/);
  assert.equal(script.state.locks, 1);
  assert.equal(script.state.releases, 1);
});

test("a very long text is cut to what a cell holds, and characters a cell cannot hold are made spaces", () => {
  const script = deploy({});
  const event = example("chosen-by-hand");
  event.raw.text = "가".repeat(60000);
  event.raw.title = "a\u0000b\u0007c\td\ne";
  assert.deepEqual(script.post(body(event), null), { ok: true });
  const [row] = rows(script, MAIN);
  assert.equal(row.text.length, 49000);
  assert.equal(row.text.at(-1), "…");
  assert.equal(row.title, "a b c\td\ne");
});
