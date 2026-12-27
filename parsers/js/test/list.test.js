"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const crypto = require("node:crypto");
const signed = require("../lib/signed.js");
const { RecipeBook } = require("../index.js");
const repo = require("../support/repo.js");

const bank = repo.json("recipes/kr/bank/recipe.json");
const card = repo.json("recipes/kr/card/recipe.json");
const chat = repo.json("recipes/global/messenger/recipe.json");
const vectors = repo.json("contracts/list/signature-vectors.json");

const listOf = (version, entries) => ({ schema: 1, version, published: "2026-12-22", recipes: entries });
const ids = (book) => book.recipes.map((recipe) => recipe.id);

/** The text of a file, the same on every computer (build-logic RecipeListFile does the same). */
function fileText(file) {
  return repo.text(file).replace(/^\uFEFF/, "").replace(/\r\n?/g, "\n");
}

/** A file as it goes into the list: without the space around it. */
function whole(file) {
  return fileText(file).replace(/^[ \t\n]+|[ \t\n]+$/g, "");
}

/**
 * The recipe list file as the build makes it from recipes/ (contracts/list.md §2): every recipe as it is written, then
 * the examples of the countries (§2-3) in the order of their codes, each as it is written. This parser does not read
 * the examples; they are in the file because it is the one file the apps read.
 */
function builtList() {
  const info = repo.json("recipes/list.json");
  const texts = info.recipes.map((folder) => whole("recipes/" + folder + "/recipe.json"));
  const inside = texts.length === 0 ? "" : "\n" + texts.join(",\n") + "\n";
  const countries = (info.examples || []).slice().sort();
  const examples = countries.map((folder) => '"' + folder.toUpperCase() + '":' + whole("recipes/" + folder + "/example.json"));
  const after = examples.length === 0 ? "" : ',"examples":{\n' + examples.join(",\n") + "\n}";
  return '{"schema":1,"version":' + info.version + ',"published":"' + info.published + '","recipes":[' + inside + "]" + after + "}\n";
}

test("the list that comes with the package is the one of recipes/", () => {
  const packaged = repo.text("parsers/js/recipe-list.json");
  assert.ok(
    packaged === builtList(),
    "parsers/js/recipe-list.json is not what recipes/ gives now. Make it again: ./gradlew :app:parserRecipeLists",
  );
  const book = RecipeBook.bundled();
  const info = repo.json("recipes/list.json");
  assert.equal(book.version, info.version);
  assert.equal(book.published, info.published);
  assert.equal(book.recipes.length, info.recipes.length, "every recipe of the list is one this parser reads");
  assert.equal(RecipeBook.bundled(), book, "read once");
});

test("the package names both its licences: Apache-2.0 for the code, CC0-1.0 for the recipe list inside it", () => {
  assert.equal(repo.json("parsers/js/package.json").license, "(Apache-2.0 AND CC0-1.0)");
  const python = /^license = "([^"]+)"$/m.exec(repo.text("parsers/python/pyproject.toml"));
  assert.equal(python && python[1], "Apache-2.0 AND CC0-1.0", "the Python package says the same");
  // Every rule of the list is CC0-1.0 today (recipes/README.md). A rule taken from another project comes under the
  // licence of that project: then both packages have to name that licence and carry what it asks for (a copyright
  // line, the text of the licence). This is where that is noticed.
  let rules = 0;
  for (const recipe of JSON.parse(repo.text("parsers/js/recipe-list.json")).recipes) {
    for (const rule of recipe.parse) {
      rules++;
      assert.equal(rule.license, "CC0-1.0", recipe.id + " / " + rule.id);
    }
  }
  assert.ok(rules >= 8, "the rules of the bank recipe are in the list");
});

test("the texts of both licences come with the package, letter for letter", () => {
  // CC0 1.0 Universal as Creative Commons publishes it (creativecommons.org/publicdomain/zero/1.0/legalcode.txt,
  // taken 2026-12-23). The text of a licence is never edited: not a word, not a line break.
  const cc0 = repo.bytes("recipes/LICENSE");
  assert.equal(cc0.length, 7048);
  assert.equal(
    crypto.createHash("sha256").update(cc0).digest("hex"),
    "a2010f343487d3f7618affe54f789f5487602331c0a8d03f49e9a7c547cf0499",
    "recipes/LICENSE is not the text Creative Commons publishes",
  );
  assert.ok(repo.bytes("parsers/js/LICENSE-CC0").equals(cc0), "parsers/js/LICENSE-CC0 is recipes/LICENSE");
  assert.ok(repo.bytes("parsers/js/LICENSE").equals(repo.bytes("LICENSE")), "parsers/js/LICENSE is the LICENSE of the repository");
  // npm always puts LICENSE into the package; the other one has to be named.
  assert.ok(repo.json("parsers/js/package.json").files.includes("LICENSE-CC0"));
});

test("downloaded files are taken or refused as the contract says", () => {
  assert.ok(vectors.vectors.length >= 17);
  let taken = 0;
  for (const vector of vectors.vectors) {
    const keys = vector.keys.map((name) => vectors.publicKeys[name]);
    for (const file of [vector.file, Buffer.from(vector.file, "utf8"), new Uint8Array(Buffer.from(vector.file, "utf8"))]) {
      const list = signed.open(file, keys);
      assert.equal(list !== null, vector.accept, vector.name);
      if (list !== null) assert.equal(list.toString("utf8"), vector.list, vector.name);
    }
    if (vector.accept) {
      taken++;
      assert.equal(RecipeBook.fromSignedList(vector.file, keys).version, JSON.parse(vector.list).version, vector.name);
    } else {
      assert.throws(() => RecipeBook.fromSignedList(vector.file, keys), /not taken/, vector.name);
    }
  }
  assert.ok(taken >= 5);
});

test("without the maintainer's keys nothing downloaded is taken", () => {
  const vector = vectors.vectors.find((v) => v.accept);
  const keys = vector.keys.map((name) => vectors.publicKeys[name]);
  assert.notEqual(signed.open(vector.file, keys), null);
  for (const none of [[], undefined, null, "", keys[0], ["not a key"], [""], [5], [keys[0].slice(0, -4)]]) {
    assert.equal(signed.open(vector.file, none), null, JSON.stringify(none));
  }
  // A key line may have blanks around it, as a file has.
  assert.notEqual(signed.open(vector.file, [" " + keys[0] + "\n"]), null);
  for (const notFile of [undefined, null, 5, {}, []]) assert.equal(signed.open(notFile, keys), null);
  assert.equal(signed.open(Buffer.alloc(signed.MAX_BYTES + 1, 0x20), keys), null, "a file bigger than 2 MiB");
});

test("a list is read from text, bytes or what JSON.parse made of it", () => {
  const list = listOf(7, [bank, card, chat]);
  for (const given of [list, JSON.stringify(list), Buffer.from(JSON.stringify(list), "utf8")]) {
    const book = RecipeBook.fromList(given);
    assert.equal(book.version, 7);
    assert.equal(book.published, "2026-12-22");
    assert.deepEqual(book.recipes, [
      { id: "kr.bank.transactions", version: bank.version },
      { id: "kr.card.payments", version: card.version },
      { id: "global.messenger.chat", version: chat.version },
    ]);
  }
  assert.deepEqual(ids(RecipeBook.fromList(listOf(1, [chat, bank]))), ["global.messenger.chat", "kr.bank.transactions"], "the order is the order of the list");
  assert.deepEqual(ids(RecipeBook.fromList(listOf(1, []))), []);
});

test("what is not a recipe list is refused", () => {
  const good = listOf(1, [bank]);
  const bad = {
    "not JSON": "{",
    "a list of recipes without the list around it": [bank],
    "a recipe": bank,
    "another shape": { ...good, schema: 2 },
    "no shape": { ...good, schema: undefined },
    "a shape written as a text": { ...good, schema: "1" },
    "version 0": { ...good, version: 0 },
    "a version written as a text": { ...good, version: "1" },
    "a version that is no whole number": { ...good, version: 1.5 },
    "a version too big for the app": { ...good, version: 2147483648 },
    "no day": { ...good, published: undefined },
    "a day that is no day": { ...good, published: "2026-02-30" },
    "a day written another way": { ...good, published: "22.12.2026" },
    "a day of the year 0": { ...good, published: "0000-01-01" },
    "a day with a sign": { ...good, published: "-2026-12-22" },
    "a day of a year with five digits": { ...good, published: "+12026-12-22" },
    "a day with a time": { ...good, published: "2026-12-22T00:00:00" },
    "a day written as a number": { ...good, published: 20261222 },
    "recipes by path": { ...good, recipes: "kr/bank" },
    nothing: null,
    "a number": 5,
  };
  for (const [why, list] of Object.entries(bad)) assert.throws(() => RecipeBook.fromList(list), TypeError, why);
  // The first day there is, and a day of a leap year.
  for (const published of ["0001-01-01", "2028-02-29", "9999-12-31"]) assert.equal(RecipeBook.fromList({ ...good, published }).published, published);
});

test("a recipe this parser cannot read is left out, and the others go on working", () => {
  const newShape = { ...bank, schema: 2, version: 9 };
  const broken = { ...card, sources: {} };
  const book = RecipeBook.fromList(listOf(2, [newShape, broken, chat, "kr/bank", null, { id: "Not An Id", schema: 1 }, { id: "kr.x.y" }]));
  assert.deepEqual(ids(book), ["global.messenger.chat"]);
});

/** A list may carry one recipe once for every shape, so that older readers keep a copy they can read. */
test("of several shapes the parser takes the highest it reads", () => {
  const forLaterReaders = { ...bank, schema: 2, version: 9 };
  const forThisReader = { ...bank, version: 8 };
  for (const entries of [[forLaterReaders, forThisReader, card], [forThisReader, forLaterReaders, card]]) {
    const book = RecipeBook.fromList(listOf(2, entries));
    assert.deepEqual(book.recipes, [{ id: "kr.bank.transactions", version: 8 }, { id: "kr.card.payments", version: card.version }]);
  }
});
