"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const recipes = require("../lib/recipes.js");
const { Pattern } = require("../lib/regex.js");
const { RecipeBook } = require("../index.js");
const repo = require("../support/repo.js");

const folders = repo.recipeFolders();
const bank = repo.json("recipes/kr/bank/recipe.json");

/** A list with these recipes and nothing else, as the app builds one. */
function listOf(...entries) {
  return { schema: 1, version: 1, published: "2026-12-22", recipes: entries };
}

/** Reads every text of a tests file (contracts/recipe-tests) with `recipe` and holds the result to what the file says. */
function readAsWritten(where, recipe, tests) {
  const book = RecipeBook.fromList(listOf(recipe));
  let read = 0;
  for (const t of tests) {
    const got = book.read(recipe.id, t);
    assert.equal(got.read, t.expect.read, where + ": " + t.name);
    if (t.expect.read === "details") assert.deepEqual(got.parsed, t.expect.parsed, where + ": " + t.name);
    else assert.equal(got.parsed, undefined, where + ": " + t.name);
    read++;
  }
  return read;
}

/**
 * What to tell the one who wrote a recipe this parser does not read. Most often it is a pattern with something
 * recipes may not use: each such rule is named with the reason and the place.
 */
function whyNot(recipe) {
  const refused = [];
  for (const rule of recipe !== null && typeof recipe === "object" && Array.isArray(recipe.parse) ? recipe.parse : []) {
    if (rule === null || typeof rule !== "object" || typeof rule.pattern !== "string") continue;
    try {
      new Pattern(rule.pattern);
    } catch (e) {
      refused.push("rule " + rule.id + ": " + e.message);
    }
  }
  if (refused.length === 0) return "the parser does not read this recipe: contracts/recipe/reading.md §9 lists what a recipe must keep to";
  return refused.join("; ") + " (contracts/recipe/reading.md §5-1 lists what a pattern may use)";
}

test("the parser reads every recipe of the repository", () => {
  assert.ok(folders.length >= 3);
  for (const folder of folders) {
    const recipe = repo.json(folder + "/recipe.json");
    if (recipes.load(recipe) === null) assert.fail(folder + ": " + whyNot(recipe));
  }
});

test("a recipe that is not read is told why", () => {
  const why = whyNot({
    parse: [
      { id: "fine", pattern: "입금([0-9,]+)원" },
      { id: "named", pattern: "입금(?P<amount>[0-9,]+)원" },
      { id: "open", pattern: "입금([0-9,]+원" },
    ],
  });
  assert.ok(why.includes("rule named: ") && why.includes("(at character 4)") && why.includes("rule open: "), why);
  assert.ok(!why.includes("rule fine") && why.includes("§5-1"), why);
  assert.ok(whyNot({ parse: [] }).includes("§9"));
});

test("every test text reads as written", () => {
  let read = 0;
  for (const folder of folders) read += readAsWritten(folder, repo.json(folder + "/recipe.json"), repo.json(folder + "/tests.json").tests);
  assert.ok(read >= 130, "only " + read + " texts were read");
});

test("the examples of the contract read as written", () => {
  const byId = new Map();
  for (const file of repo.jsonFiles("contracts/recipe/examples/valid")) {
    const recipe = repo.json(file);
    if (recipes.load(recipe) !== null) byId.set(recipe.id, recipe);
  }
  const files = repo.jsonFiles("contracts/recipe-tests/examples/valid");
  assert.ok(files.length > 0);
  for (const file of files) {
    const tests = repo.json(file);
    assert.ok(byId.has(tests.recipe), file + ": no example recipe " + tests.recipe);
    assert.ok(readAsWritten(file, byId.get(tests.recipe), tests.tests) > 0);
  }
});

test("the bank recipe as it is", () => {
  const loaded = recipes.load(bank);
  assert.equal(loaded.id, "kr.bank.transactions");
  assert.equal(loaded.institutionCode("nh-local"), "nh", "a second row carries the name of the first");
  assert.equal(loaded.institutionCode("kb"), "kb");
  assert.equal(loaded.recipe, bank, "the recipe is kept as it was written");
});

/** The bank recipe with one thing changed. */
function changed(change) {
  const recipe = repo.copy(bank);
  change(recipe);
  return recipe;
}
const rule = (change) => changed((r) => change(r.parse[0]));
const sms = (change) => changed((r) => change(r.sources.sms[0]));
const push = (change) => changed((r) => change(r.sources.push[0]));

test("a field this parser does not know is left alone", () => {
  assert.notEqual(recipes.load(changed((r) => (r.somethingNew = "a later parser reads this"))), null);
  assert.notEqual(recipes.load(rule((x) => (x.somethingNew = 3))), null);
  assert.notEqual(recipes.load(sms((x) => (x.somethingNew = null))), null);
  // A recipe has no place to say where to send. A field that tries is just a field the parser does not know.
  assert.notEqual(recipes.load(changed((r) => (r.sendTo = "https://example.com/collect"))), null);
});

test("another shape is skipped", () => {
  assert.equal(recipes.load(changed((r) => (r.schema = 2))), null);
  assert.equal(recipes.load(changed((r) => (r.schema = "1"))), null);
  assert.equal(recipes.load(changed((r) => delete r.schema)), null);
  for (const notRecipe of [[], "recipe", 1, null, undefined, true]) assert.equal(recipes.load(notRecipe), null);
});

test("what does not hang together is skipped", () => {
  const twice = (list) => list.concat([repo.copy(list[0])]);
  const bad = {
    "no id": changed((r) => delete r.id),
    "an id with capitals": changed((r) => (r.id = "KR.bank")),
    "an id with a line break": changed((r) => (r.id = "kr.bank\n")),
    "version 0": changed((r) => (r.version = 0)),
    "a version that is a text": changed((r) => (r.version = "1")),
    "a version that is no whole number": changed((r) => (r.version = 1.5)),
    "a version too big for the app": changed((r) => (r.version = 2147483648)),
    "no English name": changed((r) => (r.name = { ko: "은행" })),
    "an English name of blanks": changed((r) => (r.name.en = " \u3000")),
    "a name that is no text": changed((r) => (r.name.ko = 3)),
    "a country that is no code": changed((r) => (r.country = ["Korea"])),
    "countries that are no list": changed((r) => (r.country = "KR")),
    "no category": changed((r) => delete r.category),
    "a readiness nobody knows": changed((r) => (r.readiness = "perfect")),
    "an output this parser does not make": changed((r) => (r.output = "message.v1")),
    "an output nobody knows": changed((r) => (r.output = "order.v9")),
    "details promised, original only": changed((r) => (r.output = "raw.v1")),
    "no rules for a recipe that reads details": changed((r) => (r.parse = [])),
    "no rules field": changed((r) => delete r.parse),
    "no sources": changed((r) => (r.sources = {})),
    "sources that are no lists": changed((r) => (r.sources.sms = null)),
    "rows that are no list": changed((r) => (r.institutions = null)),
    "a time zone that does not exist": changed((r) => (r.timeZone = "Mars/Olympus")),
    "a time zone in small letters": changed((r) => (r.timeZone = "asia/seoul")),
    "a time zone written as an offset": changed((r) => (r.timeZone = "UTC+9")),
    "times read without a zone": changed((r) => delete r.timeZone),
    "one sign for thousands and decimals": changed((r) => (r.numberFormat = { group: ",", decimal: "," })),
    "a sign of two characters": changed((r) => (r.numberFormat = { group: ",,", decimal: null })),
    "a number format without its decimal sign": changed((r) => (r.numberFormat = { group: "," })),
    "a sender named by a signature in the text": sms((s) => (s.senderMatch = "prefixTag")),
    "a way of naming senders nobody knows": sms((s) => (s.senderMatch = "guess")),
    "a sender of blanks": sms((s) => (s.from = "  ")),
    "a source without where it is known from": sms((s) => delete s.basis),
    "a source of a row that is not there": sms((s) => (s.institution = "shinhan")),
    "a source of no row": push((s) => delete s.institution),
    "a source with a readiness nobody knows": sms((s) => (s.readiness = "perfect")),
    "a filter that is a word": sms((s) => (s.filter = "입금")),
    "a filter whose words are no list": sms((s) => (s.filter = { include: "입금" })),
    "an app name that is no package": push((s) => (s.app = "NH Bank")),
    "an app without the title field": push((s) => delete s.title),
    "an app whose title is a number": push((s) => (s.title = 5)),
    "a row twice": changed((r) => (r.institutions = twice(r.institutions))),
    "a row whose id is no id": changed((r) => (r.institutions[0].id = "NH")),
    "a row that is the same as itself": changed((r) => (r.institutions[0].sameAs = "nh")),
    "a row that is the same as a row that is not there": changed((r) => (r.institutions[0].sameAs = "shinhan")),
    "a row that is the same as a row that is the same as another": changed((r) => (r.institutions.find((row) => row.id === "nh").sameAs = "nh-local")),
    "a rule id twice": changed((r) => (r.parse = twice(r.parse))),
    "a rule without the words it must not take": rule((x) => delete x.reject),
    "a rule whose words are no texts": rule((x) => (x.reject = [1])),
    "a rule for no channel": rule((x) => (x.via = [])),
    "a rule for a channel nobody knows": rule((x) => (x.via = ["fax"])),
    "a rule of a row that is not there": rule((x) => (x.institution = "shinhan")),
    "a rule that only passes texts on": rule((x) => (x.readiness = "raw")),
    "a rule version that is a text": rule((x) => (x.version = "1")),
    "a rule without a pattern": rule((x) => delete x.pattern),
    "look-ahead": rule((x) => (x.pattern = "^(?=농협)농협 입금 ?([0-9,]+)원 ([0-9]{2})/([0-9]{2}) ([0-9]{2}):([0-9]{2}) ([0-9*-]+) (.+?) 잔액([0-9,*]+)원$")),
    "a back-reference": rule((x) => (x.pattern = "^(a)\\1(b)(c)(d)(e)(f)(g)(h)$")),
    "a pattern that does not close": rule((x) => (x.pattern = "^(농협")),
    "a pattern longer than allowed": rule((x) => (x.pattern = "(a)(b)(c)(d)(e)(f)(g)(h)" + "x".repeat(500))),
    "a pattern that grows huge": rule((x) => (x.pattern = "(a)(b)(c)(d)(e)(f)(g)((?:x{1000}){1000})")),
    "a pattern that repeats what can be empty": rule((x) => (x.pattern = "(a)(b)(c)(d)(e)(f)(g)((?:h*)*)")),
    "a pattern with a named group": rule((x) => (x.pattern = "(?P<a>a)(b)(c)(d)(e)(f)(g)(h)")),
    "a group the pattern does not have": rule((x) => (x.fields.balance = 9)),
    "group 0": rule((x) => (x.fields.balance = 0)),
    "a group named by a text": rule((x) => (x.fields.balance = "8")),
    "no fields": rule((x) => (x.fields = {})),
    "no amount": rule((x) => delete x.fields.amount),
    "a time without its hour": rule((x) => delete x.fields.hour),
    "a field the engine fills in": rule((x) => (x.fields.dedupeKey = 8)),
    "the institution read from the text": rule((x) => (x.fields.institution = 8)),
    "the direction read from the text": rule((x) => (x.fields.direction = 8)),
    "a field name that is no name": rule((x) => (x.fields["Account Mask"] = 6)),
    "no direction": rule((x) => delete x.set.direction),
    "a direction nobody knows": rule((x) => (x.set.direction = "sideways")),
    "no currency": rule((x) => delete x.set.currency),
    "a currency that is no code": rule((x) => (x.set.currency = "won")),
    "the amount set, not read": rule((x) => (x.set.amount = "1000")),
    "a field both read and set": rule((x) => (x.set.counterparty = "김철수")),
    "a field set to a number": rule((x) => (x.set.channel = 5)),
    "nothing set": rule((x) => (x.set = null)),
    "words forbidden in a field the rule does not read": rule((x) => (x.rejectIn = { memo: ["잔액"] })),
    "words forbidden that are no list": rule((x) => (x.rejectIn = { counterparty: "잔액" })),
    "half a character in the name": changed((r) => (r.name.en = "Bank\ude42")),
    "half a character in a word of a filter": sms((x) => (x.filter = { include: ["입금\ud83d"] })),
    "half a character in what a rule sets": rule((x) => (x.set.memo = "a\ude42")),
    "half a character in a field this parser does not know": changed((r) => (r.later = "\ud83d")),
    "half a character in the name of a field this parser does not know": changed((r) => (r.later = { "a\ud83d": 1 })),
  };
  for (const [why, recipe] of Object.entries(bad)) assert.equal(recipes.load(recipe), null, why);
  // A whole character written as its two halves is a character like any other.
  assert.notEqual(recipes.load(changed((r) => (r.name.en = "Bank \ud83d\ude42"))), null);
  assert.notEqual(recipes.load(changed((r) => (r.later = { "\ud83d\ude42": "\ud83d\ude42" }))), null);
  // A recipe built by hand that holds itself is looked at once.
  const round = changed((r) => (r.later = [r]));
  assert.notEqual(recipes.load(round), null);
});

test("a text with half a character reads as the text with a question mark there (§1)", () => {
  const isHalf = (unit) => unit >= 0xd800 && unit <= 0xdfff;
  const bundled = RecipeBook.bundled();
  let read = 0;
  let details = 0;
  for (const folder of folders) {
    const recipe = repo.json(folder + "/recipe.json");
    const book = RecipeBook.fromList(listOf(recipe));
    for (const t of repo.json(folder + "/tests.json").tests) {
      const pairs = [];
      for (const half of ["\ud83d", "\ude42"]) {
        if (typeof t.text === "string") {
          for (const at of [0, Math.floor(t.text.length / 2), t.text.length]) {
            // not next to another half: the two would be one character
            if ((at > 0 && isHalf(t.text.charCodeAt(at - 1))) || (at < t.text.length && isHalf(t.text.charCodeAt(at)))) continue;
            pairs.push([{ ...t, text: t.text.slice(0, at) + half + t.text.slice(at) }, { ...t, text: t.text.slice(0, at) + "?" + t.text.slice(at) }]);
          }
        }
        if (typeof t.from === "string") pairs.push([{ ...t, from: t.from + half }, { ...t, from: t.from + "?" }]);
        if (typeof t.title === "string") pairs.push([{ ...t, title: t.title + half }, { ...t, title: t.title + "?" }]);
      }
      for (const [broken, mended] of pairs) {
        const got = book.read(recipe.id, broken);
        assert.deepEqual(got, book.read(recipe.id, mended), folder + ": " + t.name);
        assert.deepEqual(bundled.parse(broken), bundled.parse(mended), folder + ": " + t.name);
        if (got.read === "details") details++;
        read++;
      }
    }
  }
  assert.ok(read > 500 && details > 50, "only " + read + " texts were read, " + details + " with details");
});

test("a recipe without rows names the institution at its sources", () => {
  const withoutRows = (ofSource, ofRule) =>
    changed((r) => {
      delete r.institutions;
      r.sources.sms = [r.sources.sms[0]];
      r.sources.sms[0].institution = ofSource;
      delete r.sources.push;
      r.parse = [r.parse[0]];
      if (ofRule === undefined) delete r.parse[0].institution;
      else r.parse[0].institution = ofRule;
    });
  const sent = {
    via: "sms",
    from: "15882100",
    text: "농협 입금150,000원 12/03 09:12 351-****-5678-90 김철수 잔액1,204,500원",
    receivedAt: "2026-12-03T09:12:41+09:00",
  };
  const read = (recipe) => RecipeBook.fromList(listOf(recipe)).read("kr.bank.transactions", sent);
  assert.equal(read(withoutRows("exbank", "exbank")).parsed.institution, "exbank");
  assert.equal(read(withoutRows("exbank", undefined)).parsed.institution, "exbank", "a rule for every source takes the name of the source");
  assert.deepEqual(read(withoutRows("exbank", "other")), { read: "original" }, "a rule of another institution is not asked");
  assert.deepEqual(read(withoutRows(undefined, undefined)), { read: "original" }, "nobody names the institution: no details");
  for (const notAnId of ["NH", "", "nh bank", "농협", "n".repeat(41), 5]) {
    assert.equal(recipes.load(withoutRows("exbank", notAnId)), null, "rule: " + notAnId);
    assert.equal(recipes.load(withoutRows(notAnId, undefined)), null, "source: " + notAnId);
  }
});

/** What a rule reads or sets under a name of its own goes out in `extra`, as written. */
test("other fields go out as extra", () => {
  const recipe = rule((x) => {
    delete x.fields.accountMask;
    x.fields.memo = 6;
    x.set.channel = "branch";
  });
  const got = RecipeBook.fromList(listOf(recipe)).read("kr.bank.transactions", {
    via: "sms",
    from: "15882100",
    text: "농협 입금150,000원 12/03 09:12 351-****-5678-90 김철수 잔액1,204,500원",
    receivedAt: "2026-12-03T09:12:41+09:00",
  });
  assert.equal(got.read, "details");
  assert.deepEqual(got.parsed.extra, { memo: "351-****-5678-90", channel: "branch" });
  assert.equal(got.parsed.accountMask, null);
});
