"use strict";

/**
 * Reads a text with a recipe, exactly as contracts/recipe/reading.md says. The app (Kotlin) and the Python parser
 * follow the same document, and the test texts next to every recipe hold all of them to the same results.
 */

const crypto = require("node:crypto");
const { flatten, wellFormed, trimSpaces, MAX_LENGTH } = require("./text.js");
const senders = require("./senders.js");
const { momentAt } = require("./time.js");

const TRANSACTION = "transaction.v1";

/** The fields with a place of their own in transaction.v1; what else a rule reads or sets goes into `extra`. */
const STANDARD = new Set([
  "amount",
  "balance",
  "counterparty",
  "accountMask",
  "direction",
  "currency",
  "year",
  "month",
  "day",
  "hour",
  "minute",
  "second",
]);
const DECIMAL = /^[0-9]+(\.[0-9]+)?$/;
const MAX_NUMBER = 30;
const KEY_LENGTH = 32;

/** A text without a year is never read as further from its receipt than this (a 29 February of another year). */
const MAX_YEAR_GAP_MS = 183 * 24 * 60 * 60 * 1000;

const NO_FIT = Symbol("no fit");
const REJECTED = Symbol("rejected");

/**
 * A number as texts write it, made a decimal written as text: the thousands sign taken out, the decimal sign made
 * a dot, zeros in front of the whole part dropped. Null when what is left is not a number.
 */
function number(text, format, signed) {
  let t = trimSpaces(text);
  let negative = false;
  if (signed && t.startsWith("-")) {
    negative = true;
    t = t.slice(1);
  }
  if (format && format.group) t = t.split(format.group).join("");
  if (format && format.decimal) t = t.split(format.decimal).join(".");
  if (t.length > MAX_NUMBER || !DECIMAL.test(t)) return null;
  const dot = t.indexOf(".");
  const whole = (dot < 0 ? t : t.slice(0, dot)).replace(/^0+/, "") || "0";
  const result = dot < 0 ? whole : whole + t.slice(dot);
  return negative && !isZero(result) ? "-" + result : result;
}

function isZero(decimal) {
  return /^[0.]*$/.test(decimal);
}

/** The whole number a group holds: one to four digits. Null for anything else. */
function digits(value) {
  return typeof value === "string" && /^[0-9]{1,4}$/.test(value) ? Number(value) : null;
}

/**
 * When the text says it happened, in the zone of the recipe. A text without a year gets the year, among the one it
 * was received in and the ones before and after, that brings the moment closest to the receipt. Null when the
 * numbers are no date, or no such year is within half a year.
 *
 * @param {Map<string, string>} got what the groups of the rule took
 * @param {number} receivedAt milliseconds since 1970
 */
function moment(got, zone, receivedAt) {
  const month = digits(got.get("month"));
  const day = digits(got.get("day"));
  const hour = digits(got.get("hour"));
  const minute = digits(got.get("minute"));
  if (month === null || day === null || hour === null || minute === null) return null;
  let second = 0;
  if (got.has("second")) {
    second = digits(got.get("second"));
    if (second === null) return null;
  }
  if (month < 1 || month > 12 || day < 1 || day > 31 || hour > 23 || minute > 59 || second > 59) return null;
  const at = (year) => momentAt(zone, year, month, day, hour, minute, second);
  if (got.has("year")) {
    const year = digits(got.get("year"));
    if (year === null) return null;
    return at(year < 100 ? year + 2000 : year);
  }
  // The receipt is counted to the second, as events carry it.
  const received = Math.floor(receivedAt / 1000) * 1000;
  const now = zone.yearAt(received);
  if (now === null) return null;
  let best = null;
  for (const year of [now - 1, now, now + 1]) {
    const candidate = at(year);
    if (candidate !== null && (best === null || Math.abs(candidate.ms - received) < Math.abs(best.ms - received))) best = candidate;
  }
  if (best === null || Math.abs(best.ms - received) > MAX_YEAR_GAP_MS) return null;
  return best;
}

/**
 * The sources of the recipe that the text or notification comes from. A text fits a source with the same sender;
 * a notification one with the same app and, when the source names a title, the same title.
 */
function sourcesOf(recipe, m) {
  if (m.via === "sms") {
    if (typeof m.from !== "string") return [];
    return (recipe.sources.sms || []).filter((s) => senders.same(m.from, s.from));
  }
  return (recipe.sources.push || []).filter((s) => s.app === m.app && (s.title === null || s.title === m.title));
}

/** Whether the filter of the source wants it: its words are looked for in the title and the text made one line. */
function wants(source, m) {
  const filter = source.filter;
  if (!filter) return true;
  const head = m.via === "push" && typeof m.title === "string" && m.title !== "" ? m.title + "\n" : "";
  const hay = flatten(head + (m.text || ""));
  if (filter.include && !filter.include.some((word) => hay.includes(word))) return false;
  if (filter.exclude && filter.exclude.some((word) => hay.includes(word))) return false;
  return true;
}

function tryRule(loaded, loadedRule, m, flat, sourceCode) {
  const rule = loadedRule.rule;
  // A text with U+0085 fits no rule: engines disagree on whether "." takes that character.
  if (flat.includes("\u0085")) return NO_FIT;
  const groups = loadedRule.pattern.match(flat);
  if (groups === null) return NO_FIT;
  const got = new Map();
  let counterpartyAt = null;
  for (const [name, group] of Object.entries(rule.fields)) {
    const taken = groups[group];
    if (taken === null) continue;
    got.set(name, taken.text);
    if (name === "counterparty") counterpartyAt = taken;
  }
  for (const [name, words] of Object.entries(rule.rejectIn || {})) {
    const value = got.get(name);
    if (value !== undefined && words.some((word) => value.includes(word))) return NO_FIT;
  }

  const format = loaded.recipe.numberFormat || null;
  if (!got.has("amount")) return NO_FIT;
  const amount = number(got.get("amount"), format, false);
  if (amount === null || isZero(amount)) return NO_FIT;
  let balance = null;
  let balanceMasked = false;
  if (got.has("balance")) {
    const text = got.get("balance");
    // A balance the bank hides behind stars is no number: it stays empty, and the event says why.
    if (text.includes("*")) {
      balanceMasked = true;
    } else {
      balance = number(text, format, true);
      if (balance === null) return NO_FIT;
    }
  }
  let counterparty = null;
  if (Object.prototype.hasOwnProperty.call(rule.fields, "counterparty")) {
    counterparty = trimSpaces(got.get("counterparty") || "");
    if (counterparty === "") return NO_FIT;
  }
  let accountMask = null;
  if (Object.prototype.hasOwnProperty.call(rule.fields, "accountMask")) {
    accountMask = trimSpaces(got.get("accountMask") || "");
    if (accountMask === "") return NO_FIT;
  }
  let occurred = null;
  if (Object.prototype.hasOwnProperty.call(rule.fields, "month")) {
    if (loaded.zone === null) return NO_FIT;
    occurred = moment(got, loaded.zone, m.receivedAt);
    if (occurred === null) return NO_FIT;
  }
  const institution = loadedRule.institution !== null ? loadedRule.institution : sourceCode;
  if (institution === null || institution === undefined) return NO_FIT;
  const set = rule.set || {};
  const direction = set.direction;
  const currency = set.currency;
  if (typeof direction !== "string" || typeof currency !== "string") return NO_FIT;

  // The rule fits. Now the words it must not take, anywhere but in the part read as the counterparty.
  const rest = counterpartyAt === null ? flat : flat.slice(0, counterpartyAt.start) + flat.slice(counterpartyAt.end);
  if (rule.reject.some((word) => rest.includes(word))) return REJECTED;

  let dedupeKey = null;
  if (occurred !== null) {
    const account = (accountMask || "").replace(/[^0-9*]/g, "");
    const lines = [TRANSACTION, institution, account, direction, amount, currency, occurred.utcMinute, balance || ""];
    dedupeKey = crypto.createHash("sha256").update(lines.join("\n"), "utf8").digest("hex").slice(0, KEY_LENGTH);
  }
  const extra = {};
  if (balanceMasked) extra.balanceMasked = true;
  for (const [name, value] of got) if (!STANDARD.has(name)) extra[name] = value;
  for (const [name, value] of Object.entries(set)) if (!STANDARD.has(name)) extra[name] = value;
  if (m.via === "sms" && typeof m.from === "string" && senders.isInternational(m.from)) extra.foreignSender = true;
  const parsed = {
    type: TRANSACTION,
    institution,
    direction,
    amount,
    currency,
    counterparty,
    balance,
    accountMask,
    occurredAt: occurred === null ? null : occurred.text,
    rule: rule.id,
    ruleVersion: rule.version,
    confidence: rule.readiness === "parsed" ? "high" : "low",
    dedupeKey,
    extra,
  };
  return { parsed };
}

/** The details a rule of the recipe reads from the text as a text of one of `sources`; null when none does. */
function details(loaded, m, sources) {
  const recipe = loaded.recipe;
  if (recipe.output !== TRANSACTION) return null;
  const flat = flatten(m.text || "");
  if (flat === "" || flat.length > MAX_LENGTH) return null;
  for (const source of sources) {
    if ((source.readiness || recipe.readiness) === "raw") continue;
    const code = loaded.institutionCode(source.institution);
    for (const loadedRule of loaded.rules) {
      const rule = loadedRule.rule;
      if (!rule.via.includes(m.via)) continue;
      if (rule.institution != null && loadedRule.institution !== code) continue;
      const tried = tryRule(loaded, loadedRule, m, flat, code);
      if (tried === NO_FIT) continue;
      // A word the rule must not take: no details, and no later rule is asked.
      if (tried === REJECTED) return null;
      return tried.parsed;
    }
  }
  return null;
}

/**
 * What a recipe makes of a text or a notification (the `read` of contracts/recipe-tests).
 *
 * @param loaded a recipe from recipes.js
 * @param {{via: "sms" | "push", from?: string | null, app?: string | null, title?: string | null,
 *   text?: string | null, receivedAt: number}} m
 * @returns {{read: "none" | "filtered" | "original"} | {read: "details", parsed: object}}
 *   none: no source of the recipe fits. filtered: a source fits, but its filter does not want this text.
 *   original: the recipe passes the text on as it is. details: a rule read it; `parsed` is the transaction.v1.
 */
function read(loaded, incoming) {
  const m = wellFormedMessage(incoming);
  const fitting = sourcesOf(loaded.recipe, m);
  if (fitting.length === 0) return { read: "none" };
  const wanted = fitting.filter((source) => wants(source, m));
  if (wanted.length === 0) return { read: "filtered" };
  const parsed = details(loaded, m, wanted);
  return parsed === null ? { read: "original" } : { read: "details", parsed };
}

/** Whether some source that fits is one whose texts get rules at all (it is not passed on as it is). */
function hasRules(loaded, incoming) {
  if (loaded.recipe.output !== TRANSACTION) return false;
  const m = wellFormedMessage(incoming);
  return sourcesOf(loaded.recipe, m).some((source) => (source.readiness || loaded.recipe.readiness) !== "raw");
}

/**
 * The message as it is read: a half of a UTF-16 pair without its other half, in the sender, the title or the text,
 * is read as `?` (contracts/recipe/reading.md §1).
 */
function wellFormedMessage(m) {
  const fix = (text) => (typeof text === "string" ? wellFormed(text) : text);
  return { ...m, from: fix(m.from), title: fix(m.title), text: fix(m.text) };
}

module.exports = { read, hasRules, number, moment, TRANSACTION };
