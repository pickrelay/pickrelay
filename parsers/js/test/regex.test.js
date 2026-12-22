"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { Pattern, PatternError, cost, MAX_PATTERN, MAX_COST } = require("../lib/regex.js");
const repo = require("../support/repo.js");

/** contracts/recipe/regex-vectors.json: what every engine takes, refuses and reads. RE2/J is held to the same file. */
const vectors = repo.json("contracts/recipe/regex-vectors.json");

/** Where each group starts and ends, counted in characters as the vectors count them. */
function spans(text, groups) {
  if (groups === null) return null;
  const characters = (units) => Array.from(text.slice(0, units)).length;
  return groups.map((group) => {
    if (group === null) return null;
    assert.equal(group.text, text.slice(group.start, group.end));
    return [characters(group.start), characters(group.end)];
  });
}

test("patterns every engine takes", () => {
  assert.ok(vectors.valid.length > 100);
  for (const { pattern, groups, cost: expected } of vectors.valid) {
    let made;
    assert.doesNotThrow(() => (made = new Pattern(pattern)), pattern);
    assert.equal(made.groupCount, groups, pattern);
    assert.equal(cost(pattern), expected, pattern);
    assert.ok(cost(pattern) <= MAX_COST && pattern.length <= MAX_PATTERN, pattern);
  }
});

test("patterns every engine refuses", () => {
  assert.ok(vectors.invalid.length > 100);
  for (const { pattern, cost: expected } of vectors.invalid) {
    assert.throws(() => new Pattern(pattern), PatternError, pattern);
    assert.equal(cost(pattern), expected, pattern);
  }
  for (const notText of [undefined, null, 5, {}, ["a"]]) assert.throws(() => new Pattern(notText), PatternError);
});

for (const part of ["matches", "matchesOfRules", "matchesAtRandom"]) {
  test("how a text fits a pattern: " + part, () => {
    let texts = 0;
    let fitting = 0;
    for (const { pattern, texts: cases } of vectors[part]) {
      const made = new Pattern(pattern);
      for (const { text, groups } of cases) {
        assert.deepEqual(spans(text, made.match(text)), groups, JSON.stringify(pattern) + " on " + JSON.stringify(text));
        texts++;
        if (groups !== null) fitting++;
      }
    }
    assert.ok(texts > 100 && fitting > 50, part + ": " + texts + " texts, " + fitting + " fitting");
  });
}

test("the rules of the repository fit well under the size limit", () => {
  let rules = 0;
  for (const folder of repo.recipeFolders()) {
    for (const rule of repo.json(folder + "/recipe.json").parse) {
      rules++;
      assert.ok(cost(rule.pattern) <= MAX_COST / 2, rule.id);
      assert.doesNotThrow(() => new Pattern(rule.pattern), rule.id);
    }
  }
  assert.ok(rules > 0);
});

/** No pattern makes this engine go back and try again: the time grows with the length of the text only. */
test("patterns that take other engines ages finish at once", () => {
  const text = "a".repeat(999) + "!";
  for (const pattern of ["(.*a){20}", "(a+)+b", "(a|aa)+c", "(.{1,40}?){20}z", "(?:a{1,40}){40}b"]) {
    const made = new Pattern(pattern);
    const started = process.hrtime.bigint();
    assert.equal(made.match(text), null);
    const ms = Number(process.hrtime.bigint() - started) / 1e6;
    assert.ok(ms < 5000, pattern + " took " + Math.round(ms) + " ms");
  }
});

test("a long text is read in step with its length", () => {
  const made = new Pattern("^(?:[가-힣]+ ?)+([0-9,]+)원$");
  const text = "가나다 ".repeat(249) + "1,000원";
  const groups = made.match(text);
  assert.equal(groups[1].text, "1,000");
  assert.equal(made.match(text + "!"), null);
});
