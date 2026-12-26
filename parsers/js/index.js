"use strict";

/**
 * PickyRelay parser: reads the texts and app notifications the PickyRelay app passes on, with the same recipes and
 * the same results as the app (contracts/recipe/reading.md).
 *
 *   const { parse } = require("pickyrelay-parser");
 *   const { recipe, parsed } = parse(event);
 *   if (parsed.type === "transaction.v1") …   // amount, counterparty, balance, occurredAt, …
 *   else …                                    // "unparsed", with parsed.reason
 */

const { RecipeBook } = require("./lib/book.js");

/**
 * Reads a text or a notification with the recipes that came with this package.
 *
 * @param {object} input an event as the app sends it, its `raw` alone, or {via, from, app, title, text, receivedAt}
 * @returns {{recipe: {id: string, version: number} | null, parsed: object}}
 */
function parse(input) {
  return RecipeBook.bundled().parse(input);
}

module.exports = { parse, RecipeBook };
