/**
 * PickyRelay parser: reads the texts and app notifications the PickyRelay app passes on, with the same recipes and
 * the same results as the app.
 */

/** A text or an app notification to read: the `raw` part of an event, or the same fields written by hand. */
export interface Message {
  /** "sms" for a text, "push" for an app notification. Without it, `source` is read, as events name it. */
  via?: "sms" | "push" | null;
  source?: "sms" | "push" | null;
  /** The sender of a text, as the phone wrote it. */
  from?: string | null;
  /** The package name of the app that showed the notification. */
  app?: string | null;
  /** The title of the notification; texts have none. */
  title?: string | null;
  /** The words of the text, or the body of the notification. */
  text?: string | null;
  /** When the phone got it: a time with its offset, a Date, or milliseconds since 1970. Without one, now. */
  receivedAt?: string | number | Date | null;
  /** true when Android hid what the notification says: there is nothing to read then. */
  redacted?: boolean;
  /** The recipe to ask first, when it is known. */
  recipe?: string | { id: string; version?: number } | null;
}

/** An event as the app sends it (contracts/event in the PickyRelay repository). */
export interface SentEvent {
  schema?: number;
  eventId?: string;
  test?: boolean;
  recipe?: { id: string; version?: number } | null;
  parsed?: object;
  /** Missing when the phone was told not to send the original text. */
  raw?: Message | null;
}

/** Money that came in or went out, or a payment: the details a rule took out of a text. */
export interface Transaction {
  type: "transaction.v1";
  /** Short name of the bank or card company, as the recipe names it: "nh". */
  institution: string;
  direction: "in" | "out" | "payment";
  /** A decimal written as text: "73000", "12.50". */
  amount: string;
  /** ISO 4217 code. */
  currency: string;
  /** The other side exactly as the text shows it; null when the text has none. */
  counterparty: string | null;
  /** The balance after this transaction; null when the text has none or hides it. */
  balance: string | null;
  /** The account or card number as the text shows it, usually partly hidden. */
  accountMask: string | null;
  /** When it happened according to the text, with its offset; null when the text has no time. */
  occurredAt: string | null;
  /** The recipe rule that made this result. */
  rule: string;
  ruleVersion: number;
  /** high: the rule was checked against real texts. low: a draft that was not. */
  confidence: "high" | "low";
  /** The same for a text and an app notification about the same transaction; null when the text has no time. */
  dedupeKey: string | null;
  /** Fields only some banks have. Names may be added at any time. */
  extra: Record<string, string | boolean>;
}

/**
 * No rule read the text.
 *
 * - no-text: the event carries no original text (details only, or Android hid the notification)
 * - unknown-source: no recipe knows this sender or app
 * - filtered: a recipe knows the sender, but its filter does not want this text
 * - raw-only: the recipe passes texts of this sender or app on as they are; it has no rule for them
 * - no-rule: the recipe has rules for this sender or app, and none of them fits this text
 */
export interface Unparsed {
  type: "unparsed";
  reason: "no-text" | "unknown-source" | "filtered" | "raw-only" | "no-rule";
}

export interface Parsed {
  /** The recipe that knows the sender or the app; null when none does. */
  recipe: { id: string; version: number } | null;
  parsed: Transaction | Unparsed;
}

/** What one recipe makes of a text, in the words of the test texts next to every recipe. */
export type Reading = { read: "none" | "filtered" | "original" } | { read: "details"; parsed: Transaction };

/**
 * Reads a text or a notification with the recipes that came with this package.
 *
 * @throws {TypeError} when `input` cannot be an event or a message
 */
export function parse(input: SentEvent | Message): Parsed;

/** The recipes of one recipe list, ready to read texts with. */
export class RecipeBook {
  private constructor();
  /** The number of the list; a list is only ever replaced by one with a higher number. */
  readonly version: number;
  /** The day the maintainer checked the list: "2026-12-22". */
  readonly published: string;
  /** The recipes in use, in the order of the list. */
  readonly recipes: Array<{ id: string; version: number }>;

  /** The list that came with this package: the recipes as they were when the package was made. */
  static bundled(): RecipeBook;

  /**
   * The recipes of a list file: the file as text or bytes, or what JSON.parse made of it. A recipe this parser
   * cannot read is left out; the others are used.
   *
   * @throws {TypeError} when it is not a recipe list
   */
  static fromList(list: string | Uint8Array | object): RecipeBook;

  /**
   * The recipes of a downloaded list, taken only when one of its signatures is by one of `publicKeys`: the
   * maintainer's public keys, as brand.json holds them (`recipes.publicKeys`). This package never downloads
   * anything itself.
   *
   * @throws {Error} when no signature fits, or the file is not such a list
   */
  static fromSignedList(file: string | Uint8Array, publicKeys: string[]): RecipeBook;

  /** Reads a text or a notification the way the app would. */
  parse(input: SentEvent | Message): Parsed;

  /**
   * What one recipe makes of a text.
   *
   * @throws {RangeError} when the list has no such recipe
   * @throws {TypeError} when `input` is an event without its original text: there is nothing to read
   */
  read(recipeId: string, input: SentEvent | Message): Reading;
}
