"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { flatten, wellFormed } = require("../lib/text.js");
const senders = require("../lib/senders.js");
const reader = require("../lib/reader.js");
const { Zone, parseIso } = require("../lib/time.js");
const repo = require("../support/repo.js");

/** contracts/recipe/reading-vectors.json: pieces of reading.md that the app and both parsers work out the same. */
const vectors = repo.json("contracts/recipe/reading-vectors.json");

test("half a character is read as a question mark (§1)", () => {
  assert.ok(vectors.wellFormed.length > 30);
  for (const { raw, read, flat } of vectors.wellFormed) {
    assert.equal(wellFormed(raw), read, JSON.stringify(raw));
    assert.equal(flatten(wellFormed(raw)), flat, JSON.stringify(raw));
  }
});

test("a text is made one line (§2)", () => {
  assert.ok(vectors.flatten.length > 50);
  for (const { raw, flat } of vectors.flatten) assert.equal(flatten(raw), flat, JSON.stringify(raw));
});

test("two ways of writing one sender are the same sender (§3)", () => {
  assert.ok(vectors.senders.length > 100);
  for (const { a, b, same } of vectors.senders) {
    assert.equal(senders.same(a, b), same, JSON.stringify(a) + " and " + JSON.stringify(b));
    assert.equal(senders.same(b, a), same, JSON.stringify(b) + " and " + JSON.stringify(a));
  }
});

test("a number written the international way is told (§6)", () => {
  for (const { from, international } of vectors.international) assert.equal(senders.isInternational(from), international, JSON.stringify(from));
});

test("a number as texts write it is made a decimal (§6)", () => {
  assert.ok(vectors.numbers.length > 50);
  for (const { text, format, signed, number } of vectors.numbers) {
    assert.equal(reader.number(text, format, signed), number, JSON.stringify(text) + " " + JSON.stringify(format));
  }
});

test("the time a text tells (§6)", () => {
  assert.ok(vectors.moments.length > 70);
  for (const { timeZone, receivedAt, read, occurredAt, utcMinute } of vectors.moments) {
    const moment = reader.moment(new Map(Object.entries(read)), new Zone(timeZone), receivedAt);
    const where = timeZone + " " + JSON.stringify(read) + " received " + receivedAt;
    assert.equal(moment === null ? null : moment.text, occurredAt, where);
    assert.equal(moment === null ? null : moment.utcMinute, utcMinute, where);
    if (moment !== null) assert.equal(parseIso(moment.text), moment.ms, where);
  }
});

test("only names of the time zone database are time zones (§6)", () => {
  assert.ok(vectors.timeZones.length > 60);
  for (const { name, known } of vectors.timeZones) {
    if (known) assert.equal(new Zone(name).name, name);
    else assert.throws(() => new Zone(name), RangeError, JSON.stringify(name));
  }
  for (const notText of [undefined, null, 9, {}, ["Asia/Seoul"]]) assert.throws(() => new Zone(notText), RangeError);
});

test("a time with its offset is read to the second", () => {
  assert.equal(parseIso("2026-12-19T09:14:07+09:00"), 1797639247000);
  assert.equal(parseIso("2026-12-19T00:14:07Z"), 1797639247000);
  assert.equal(parseIso("2026-12-19T00:14:07.999Z"), 1797639247000);
  assert.equal(parseIso("2026-12-18T18:44:07-05:30"), 1797639247000);
  assert.equal(parseIso("1970-01-01T00:00:00Z"), 0);
  for (const bad of ["2026-12-19T09:14:07", "2026-12-19 09:14:07+09:00", "2026-12-19T09:14+09:00", "2026-02-30T00:00:00Z", "2026-13-01T00:00:00Z", "2026-12-19T24:00:00Z", "2026-12-19T09:14:07+0900", "2026-12-19T09:14:07z", "", "now"]) {
    assert.equal(parseIso(bad), null, bad);
  }
});
