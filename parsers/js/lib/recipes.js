"use strict";

/**
 * A recipe as its file describes it (contracts/recipe, schema 1), made ready to read texts with. It is a
 * description, never code. A field this parser does not know is skipped; a value it does not know makes the whole
 * recipe unreadable, and such a recipe is left out: nothing of it is used.
 */

const { Pattern } = require("./regex.js");
const { Zone } = require("./time.js");
const { isAllBlank, wellFormed } = require("./text.js");

/** The recipe shape this parser reads. A recipe with another number is skipped. */
const SCHEMA = 1;
const TRANSACTION = "transaction.v1";
const RAW = "raw.v1";

/** Fields a rule can never set: the engine fills them in, and the institution comes from the rows of the recipe. */
const RESERVED = new Set(["type", "rule", "ruleVersion", "confidence", "dedupeKey", "extra", "institution"]);
const TIME = ["year", "month", "day", "hour", "minute", "second"];
const TIME_NEEDED = ["month", "day", "hour", "minute"];

/** Fields that are read from the text, so `set` cannot hold them. */
const FROM_TEXT = new Set(["amount", "balance", "counterparty", "accountMask", ...TIME]);

/** Fields that are the same for every text of a rule, so `fields` cannot hold them. */
const FIXED = new Set(["direction", "currency"]);
const DIRECTIONS = new Set(["in", "out", "payment"]);
const READINESS = new Set(["raw", "draft", "parsed"]);
const CHANNELS = new Set(["sms", "push"]);
const SENDER_MATCH = new Set(["exact", "dltHeader", "prefixTag"]);
const CURRENCY = /^[A-Z]{3}$/;
const ID = /^[a-z]{2,10}(\.[a-z0-9]+){1,4}$/;
const ROW = /^[a-z][a-z0-9-]{0,39}$/;
const FIELD = /^[a-z][A-Za-z0-9]*$/;
const PACKAGE = /^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+$/;
const COUNTRY = /^[A-Z]{2}$/;

class Unreadable extends Error {}

function need(condition) {
  if (!condition) throw new Unreadable();
}

const isObject = (v) => typeof v === "object" && v !== null && !Array.isArray(v);
const isText = (v) => typeof v === "string";
const isWhole = (v) => typeof v === "number" && Number.isInteger(v);

/** A version number: a whole number from 1, no bigger than the app can hold. */
const MAX_VERSION = 2147483647;
const isVersion = (v) => isWhole(v) && v >= 1 && v <= MAX_VERSION;
const isTexts = (v) => Array.isArray(v) && v.every(isText);
const has = (object, key) => Object.prototype.hasOwnProperty.call(object, key);
const fieldName = (name) => FIELD.test(name) && !RESERVED.has(name);

/** A text for every language: {"en": "…", "ko": "…"}. */
function isLocalized(v) {
  return isObject(v) && Object.values(v).every(isText);
}

function checkFilter(filter) {
  if (filter === undefined || filter === null) return;
  need(isObject(filter));
  for (const key of ["include", "exclude"]) need(filter[key] === undefined || filter[key] === null || isTexts(filter[key]));
}

/** Readiness written at a source or a rule: missing, or one of the known words. */
function optionalReadiness(v) {
  need(v === undefined || v === null || READINESS.has(v));
}

/**
 * A recipe this parser can read, ready to read with.
 */
class LoadedRecipe {
  constructor(recipe, rules, zone) {
    /** The recipe as its file holds it. */
    this.recipe = recipe;
    /** Its rules with their patterns made ready: {rule, pattern, institution}. */
    this.rules = rules;
    /** The time zone its texts tell time in; null when it names none. */
    this.zone = zone;
  }

  get id() {
    return this.recipe.id;
  }

  get version() {
    return this.recipe.version;
  }

  /** The id events carry for the row `row`: the row it is the same as, or itself. */
  institutionCode(row) {
    if (row === undefined || row === null) return null;
    const found = (this.recipe.institutions || []).find((it) => it.id === row);
    return (found && found.sameAs) || row;
  }
}

/**
 * Whether no name and no text anywhere in the recipe holds half of a UTF-16 pair without its other half
 * (contracts/recipe/reading.md §1). Such a recipe is not read.
 */
function wellFormedTexts(recipe) {
  const left = [recipe];
  // What JSON.parse makes never holds itself; a recipe built by hand could, and is looked at once all the same.
  const seen = new Set();
  while (left.length > 0) {
    const value = left.pop();
    if (typeof value === "string") {
      if (wellFormed(value) !== value) return false;
    } else if (typeof value === "object" && value !== null && !seen.has(value)) {
      seen.add(value);
      if (Array.isArray(value)) {
        for (const item of value) left.push(item);
      } else {
        for (const name of Object.keys(value)) {
          if (wellFormed(name) !== name) return false;
          left.push(value[name]);
        }
      }
    }
  }
  return true;
}

function check(r) {
  need(isObject(r) && r.schema === SCHEMA);
  need(wellFormedTexts(r));
  need(isText(r.id) && ID.test(r.id) && isVersion(r.version));
  need(isLocalized(r.name) && isText(r.name.en) && !isAllBlank(r.name.en));
  for (const key of ["description", "descriptionApps"]) need(r[key] === undefined || r[key] === null || isLocalized(r[key]));
  need(isTexts(r.country) && r.country.every((c) => COUNTRY.test(c)));
  need(isText(r.category) && READINESS.has(r.readiness) && isText(r.output));
  need(isObject(r.sources) && Array.isArray(r.parse));
  const sms = r.sources.sms === undefined ? [] : r.sources.sms;
  const push = r.sources.push === undefined ? [] : r.sources.push;
  need(Array.isArray(sms) && Array.isArray(push) && (sms.length > 0 || push.length > 0));
  // Only raw and transactions are read so far; how a message.v1 is made is not written down yet.
  if (r.output === RAW) need(r.readiness === "raw" && r.parse.length === 0);
  else if (r.output === TRANSACTION) need(r.readiness !== "raw" && r.parse.length > 0);
  else need(false);
  if (r.numberFormat !== undefined && r.numberFormat !== null) {
    const format = r.numberFormat;
    need(isObject(format) && has(format, "group") && has(format, "decimal"));
    need((format.group === null || isText(format.group)) && (format.decimal === null || isText(format.decimal)));
    const group = format.group || "";
    const decimal = format.decimal || "";
    need(group.length <= 1 && decimal.length <= 1 && (group === "" || group !== decimal));
  }

  const institutions = r.institutions === undefined ? [] : r.institutions;
  need(Array.isArray(institutions));
  const rows = new Map();
  for (const row of institutions) {
    need(isObject(row) && isText(row.id) && ROW.test(row.id) && !rows.has(row.id));
    need(isLocalized(row.name) && isText(row.name.en) && !isAllBlank(row.name.en));
    need(row.howToTurnOn === undefined || row.howToTurnOn === null || isLocalized(row.howToTurnOn));
    need(row.sameAs === undefined || row.sameAs === null || isText(row.sameAs));
    rows.set(row.id, row);
  }
  for (const row of institutions) {
    if (row.sameAs === undefined || row.sameAs === null) continue;
    const other = rows.get(row.sameAs);
    need(row.sameAs !== row.id && other !== undefined && (other.sameAs === undefined || other.sameAs === null));
  }
  const rowOk = (row) => {
    const none = row === undefined || row === null;
    if (!none && !isText(row)) return false;
    return rows.size === 0 ? none || ROW.test(row) : !none && rows.has(row);
  };
  for (const s of sms) {
    need(isObject(s) && isText(s.from) && isText(s.label) && isText(s.basis) && SENDER_MATCH.has(s.senderMatch));
    // How a signature in front of the text names its sender (prefixTag) is not written down yet.
    need(!isAllBlank(s.from) && !isAllBlank(s.label) && s.senderMatch !== "prefixTag" && rowOk(s.institution));
    optionalReadiness(s.readiness);
    checkFilter(s.filter);
  }
  for (const s of push) {
    need(isObject(s) && isText(s.app) && isText(s.label) && isText(s.basis));
    for (const key of ["title", "signingCertSha256", "until", "replacedBy"]) need(has(s, key) && (s[key] === null || isText(s[key])));
    need(PACKAGE.test(s.app) && !isAllBlank(s.label) && rowOk(s.institution));
    optionalReadiness(s.readiness);
    checkFilter(s.filter);
  }

  let zone = null;
  if (r.timeZone !== undefined && r.timeZone !== null) {
    try {
      zone = new Zone(r.timeZone);
    } catch (e) {
      need(false);
    }
  }
  const loaded = new LoadedRecipe(r, [], zone);
  const ids = new Set();
  for (const rule of r.parse) {
    need(isObject(rule) && isText(rule.id) && !ids.has(rule.id) && isVersion(rule.version));
    ids.add(rule.id);
    need(Array.isArray(rule.via) && rule.via.length > 0 && rule.via.every((via) => CHANNELS.has(via)));
    need(rule.readiness === undefined || rule.readiness === null || rule.readiness === "draft" || rule.readiness === "parsed");
    need(rule.institution === undefined || rule.institution === null || isText(rule.institution));
    need(rule.institution == null || (rows.size === 0 ? ROW.test(rule.institution) : rows.has(rule.institution)));
    need(isText(rule.pattern) && isObject(rule.fields) && isTexts(rule.reject));
    const set = rule.set === undefined ? {} : rule.set;
    const rejectIn = rule.rejectIn === undefined ? {} : rule.rejectIn;
    need(isObject(set) && Object.values(set).every(isText));
    need(isObject(rejectIn) && Object.values(rejectIn).every(isTexts));
    let pattern;
    try {
      pattern = new Pattern(rule.pattern);
    } catch (e) {
      need(false);
    }
    const fields = Object.keys(rule.fields);
    need(fields.length > 0);
    for (const name of fields) {
      const group = rule.fields[name];
      need(fieldName(name) && !FIXED.has(name) && isWhole(group) && group >= 1 && group <= pattern.groupCount);
    }
    for (const name of Object.keys(set)) need(fieldName(name) && !FROM_TEXT.has(name) && !has(rule.fields, name));
    for (const name of Object.keys(rejectIn)) need(has(rule.fields, name));
    need(has(rule.fields, "amount"));
    need(has(set, "direction") && DIRECTIONS.has(set.direction) && has(set, "currency") && CURRENCY.test(set.currency));
    if (fields.some((name) => TIME.includes(name))) {
      // A rule reads the whole time or none of it, and the recipe says in which zone the texts tell time.
      need(TIME_NEEDED.every((name) => has(rule.fields, name)) && zone !== null);
    }
    loaded.rules.push({ rule, pattern, institution: loaded.institutionCode(rule.institution) });
  }
  return loaded;
}

/**
 * The recipe, or null when this parser cannot read it: another schema, a value it does not know, a pattern outside
 * what recipes may use, or something that does not hang together.
 *
 * @param {unknown} json a recipe as JSON.parse gives it
 * @returns {LoadedRecipe | null}
 */
function load(json) {
  try {
    return check(json);
  } catch (e) {
    if (e instanceof Unreadable) return null;
    throw e;
  }
}

module.exports = { load, LoadedRecipe, SCHEMA, ID, isVersion };
