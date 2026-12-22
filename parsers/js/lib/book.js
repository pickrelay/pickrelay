"use strict";

/**
 * The recipes a server reads with: those of one recipe list (contracts/list.md §2) that this parser can read, in
 * the order of the list.
 */

const fs = require("node:fs");
const path = require("node:path");
const recipes = require("./recipes.js");
const reader = require("./reader.js");
const signed = require("./signed.js");
const { parseIso } = require("./time.js");

/** The list shape this parser reads. */
const LIST_SCHEMA = 1;
const DAY = /^[0-9]{4}-[0-9]{2}-[0-9]{2}$/;

const isObject = (v) => typeof v === "object" && v !== null && !Array.isArray(v);

function isDay(text) {
  if (typeof text !== "string" || !DAY.test(text)) return false;
  const [year, month, day] = text.split("-").map(Number);
  // A day of the years 0001 to 9999: the days every engine takes.
  if (year < 1) return false;
  const date = new Date(0);
  date.setUTCFullYear(year, month - 1, day);
  return date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 && date.getUTCDate() === day;
}

/** The text of a list given as bytes or as a text. */
function textOf(list) {
  if (typeof list === "string") return list;
  if (list instanceof Uint8Array) return Buffer.from(list.buffer, list.byteOffset, list.byteLength).toString("utf8");
  return null;
}

let bundled = null;

class RecipeBook {
  /**
   * @param {number} version the number of the list; a list is only ever replaced by one with a higher number
   * @param {string} published the day the maintainer checked the list (2026-12-22)
   * @param {recipes.LoadedRecipe[]} loaded
   */
  constructor(version, published, loaded) {
    this.version = version;
    this.published = published;
    this.loaded = loaded;
    this.byId = new Map(loaded.map((recipe) => [recipe.id, recipe]));
  }

  /** The list that came with this package: the recipes as they were when the package was made. */
  static bundled() {
    if (bundled === null) {
      bundled = RecipeBook.fromList(fs.readFileSync(path.join(__dirname, "..", "recipe-list.json")));
    }
    return bundled;
  }

  /**
   * The recipes of a list file. A recipe this parser cannot read is left out; the others are used.
   *
   * @param {string | Uint8Array | object} list the file as text or bytes, or what JSON.parse made of it
   * @throws {TypeError} when it is not a recipe list
   */
  static fromList(list) {
    let root = list;
    const text = textOf(list);
    if (text !== null) {
      try {
        root = JSON.parse(text);
      } catch (e) {
        throw new TypeError("not a recipe list: it is not JSON");
      }
    }
    if (!isObject(root) || root.schema !== LIST_SCHEMA) throw new TypeError("not a recipe list of schema " + LIST_SCHEMA);
    if (!recipes.isVersion(root.version) || !isDay(root.published) || !Array.isArray(root.recipes)) {
      throw new TypeError("not a recipe list: version, published and recipes are needed");
    }
    // Of several copies of one id (one for each recipe shape) the one with the highest shape number that can be read.
    const order = [];
    const copies = new Map();
    for (const entry of root.recipes) {
      if (!isObject(entry) || typeof entry.id !== "string" || !recipes.ID.test(entry.id) || !Number.isInteger(entry.schema)) continue;
      if (!copies.has(entry.id)) {
        copies.set(entry.id, []);
        order.push(entry.id);
      }
      copies.get(entry.id).push(entry);
    }
    const loaded = [];
    for (const id of order) {
      const sorted = copies.get(id).slice().sort((a, b) => b.schema - a.schema);
      for (const copy of sorted) {
        const recipe = recipes.load(copy);
        if (recipe !== null) {
          loaded.push(recipe);
          break;
        }
      }
    }
    return new RecipeBook(root.version, root.published, loaded);
  }

  /**
   * The recipes of a downloaded list (contracts/list.md §3), taken only when one of its signatures is by one of
   * `publicKeys`. Nothing of a file that is not taken is used.
   *
   * @param {Uint8Array | string} file the downloaded file as it came
   * @param {string[]} publicKeys the maintainer's public keys, as brand.json holds them (`recipes.publicKeys`)
   * @throws {Error} when no signature fits, or the file is not such a list
   */
  static fromSignedList(file, publicKeys) {
    const list = signed.open(file, publicKeys);
    if (list === null) throw new Error("not taken: this file is not a recipe list signed with one of the keys");
    return RecipeBook.fromList(list);
  }

  /** The recipes in use: [{id, version}], in the order of the list. */
  get recipes() {
    return this.loaded.map((recipe) => ({ id: recipe.id, version: recipe.version }));
  }

  /**
   * What one recipe makes of a text, in the words of the test texts (contracts/recipe-tests):
   * none, filtered, original or details.
   *
   * @returns {{read: "none" | "filtered" | "original"} | {read: "details", parsed: object}}
   * @throws {RangeError} when the list has no such recipe
   */
  read(recipeId, input) {
    const recipe = this.byId.get(recipeId);
    if (recipe === undefined) throw new RangeError("no such recipe in this list: " + recipeId);
    const { message } = incomingOf(input);
    if (message === null) throw new TypeError("this event carries no original text: there is nothing to read");
    return reader.read(recipe, message);
  }

  /**
   * Reads a text or a notification the way the app would: finds the recipe by the sender or the app, and takes the
   * details out with its rules.
   *
   * @param {object} input an event as the app sends it ({schema, eventId, recipe, raw, …}), its `raw` alone, or
   *   {via, from, app, title, text, receivedAt}
   * @returns {{recipe: {id: string, version: number} | null, parsed: object}} `parsed.type` is "transaction.v1"
   *   when a rule read the text, and "unparsed" (with a `reason`) when none did
   */
  parse(input) {
    const { message, hint, readable } = incomingOf(input);
    const hinted = hint === null ? undefined : this.byId.get(hint);
    const name = (recipe) => ({ id: recipe.id, version: recipe.version });
    if (!readable) {
      return { recipe: hinted === undefined ? null : name(hinted), parsed: { type: "unparsed", reason: "no-text" } };
    }
    const candidates = hinted === undefined ? this.loaded : [hinted, ...this.loaded.filter((recipe) => recipe !== hinted)];
    let best = null;
    for (const recipe of candidates) {
      const got = reader.read(recipe, message);
      if (got.read === "details") return { recipe: name(recipe), parsed: got.parsed };
      const rank = got.read === "original" ? 2 : got.read === "filtered" ? 1 : 0;
      if (rank > 0 && (best === null || rank > best.rank)) {
        const reason = got.read === "filtered" ? "filtered" : reader.hasRules(recipe, message) ? "no-rule" : "raw-only";
        best = { rank, recipe, reason };
      }
    }
    if (best === null) return { recipe: null, parsed: { type: "unparsed", reason: "unknown-source" } };
    return { recipe: name(best.recipe), parsed: { type: "unparsed", reason: best.reason } };
  }
}

/** What is to be read, taken out of an event or of plain fields. */
function incomingOf(input) {
  if (!isObject(input)) throw new TypeError("parse() takes an event, or {via, from, app, title, text, receivedAt}");
  const event = Object.prototype.hasOwnProperty.call(input, "raw") || Object.prototype.hasOwnProperty.call(input, "eventId");
  const raw = event ? input.raw : input;
  let hint = null;
  if (isObject(input.recipe) && typeof input.recipe.id === "string") hint = input.recipe.id;
  else if (typeof input.recipe === "string") hint = input.recipe;
  if (raw === undefined || raw === null) {
    // An event that carries the details only: the phone was told not to send the original text.
    return { message: null, hint, readable: false };
  }
  if (!isObject(raw)) throw new TypeError("the raw part of an event is an object");
  let via = raw.via === undefined || raw.via === null ? raw.source : raw.via;
  if (via === undefined || via === null) via = typeof raw.app === "string" && typeof raw.from !== "string" ? "push" : "sms";
  if (via !== "sms" && via !== "push") throw new TypeError('via is "sms" or "push"');
  for (const key of ["from", "app", "title", "text"]) {
    if (raw[key] !== undefined && raw[key] !== null && typeof raw[key] !== "string") throw new TypeError(key + " is a text");
  }
  const message = {
    via,
    from: raw.from === undefined ? null : raw.from,
    app: raw.app === undefined ? null : raw.app,
    title: raw.title === undefined ? null : raw.title,
    text: raw.text === undefined ? null : raw.text,
    receivedAt: momentOf(raw.receivedAt),
  };
  // Android hid what the notification says: there is nothing to read.
  const readable = raw.redacted !== true && typeof message.text === "string";
  return { message, hint, readable };
}

/** When it was received, in milliseconds since 1970. Without one, now. */
function momentOf(receivedAt) {
  if (receivedAt === undefined || receivedAt === null) return Date.now();
  if (typeof receivedAt === "number" && Number.isFinite(receivedAt)) return receivedAt;
  if (receivedAt instanceof Date && !Number.isNaN(receivedAt.getTime())) return receivedAt.getTime();
  if (typeof receivedAt === "string") {
    const ms = parseIso(receivedAt);
    if (ms !== null) return ms;
  }
  throw new TypeError("receivedAt is a time with its offset (2026-12-19T09:14:07+09:00), a Date, or milliseconds since 1970");
}

module.exports = { RecipeBook };
