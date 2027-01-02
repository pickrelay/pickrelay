# pickyrelay-parser (JavaScript)

**English** · [한국어](README.ko.md)

Reads, on your server, the texts and app notifications that the PickyRelay app sent. It uses the same recipes as the app and gets the same results.

## Install

It isn't on npm yet. Get a copy of the PickyRelay repository and, **in your server's project folder**, install `parsers/js` from it:

```bash
npm install <your copy of the repository>/parsers/js
```

It needs Node.js 18 or later and no other package. Installed this way it's a link to your copy, so if you delete or move that folder, you have to install it again.

## Use

```js
const { parse } = require("pickyrelay-parser");

// Hand over the webhook body (JSON) as it is
const { recipe, parsed } = parse(event);

if (parsed.type === "transaction.v1") {
  console.log(parsed.direction, parsed.amount, parsed.counterparty);   // in 120.00 Jane Doe
} else {
  console.log("couldn't read it:", parsed.reason);                      // unparsed
}
```

What you can hand to `parse`:

| What | Example |
|---|---|
| The whole event the app sent | `{ schema: 1, eventId: "…", recipe: {…}, raw: {…} }` |
| Only its `raw` | `{ type: "raw.v1", source: "sms", from: "12345", text: "…", receivedAt: "…" }` |
| Something you wrote yourself | `{ via: "sms", from: "12345", text: "…", receivedAt: "2026-11-04T14:14:07-05:00" }` |

- `via` (or `source`) is `"sms"` or `"push"`. A text has `from`; an app notification has `app` (the package name) and `title`.
- `receivedAt` is when the phone got it: text with an offset (`2026-11-04T14:14:07-05:00`), a `Date`, or milliseconds since 1970.
  Without it, it's taken to be now. **Messages don't name the year, and this is what settles it**, so always give it when you read older texts again.
- If the event names a `recipe`, that recipe is asked first.

What you get back (the recipe for US banks here is made up; there is none yet):

```js
{
  recipe: { id: "us.bank.transactions", version: 1 },   // the recipe that knows this sender or app, or null
  parsed: {
    type: "transaction.v1",
    institution: "example", direction: "in", amount: "120.00", currency: "USD",
    counterparty: "Jane Doe", balance: "1325.40", accountMask: "****4321",
    occurredAt: "2026-11-04T14:14:00-05:00",
    rule: "example-1", ruleVersion: 1, confidence: "high",
    dedupeKey: "ef8f7f6854ceca7c9b24a300b403f9e7", extra: {}
  }
}
```

What the fields mean is in `contracts/event/` of the repository. Amounts and balances are **decimals written as text**.

If no rule could read it, `parsed` is `{ type: "unparsed", reason }`.

| `reason` | Meaning |
|---|---|
| `no-text` | There's nothing to read: the event has only the details, or Android hid the words of the notification |
| `unknown-source` | No recipe knows this sender or app |
| `filtered` | A recipe knows the sender, but this isn't a text it wants (an ad, a notice) |
| `raw-only` | The recipe only passes this sender's or app's words on as they are (it has no rules) |
| `no-rule` | There are rules, but none fits this text. **It may be a new format.** Tell the repository about it, and there will be a rule |

## The recipe list

```js
const { RecipeBook } = require("pickyrelay-parser");

const book = RecipeBook.bundled();        // the list in the package, the one parse() uses
book.version;                             // 1
book.published;                           // "2026-12-28"
book.recipes;                             // [{ id: "global.messenger.chat", version: 2 }, …]
book.parse(event);                        // the same as parse(event)

// A new list you downloaded: used only if the maintainer's signature fits
const newer = RecipeBook.fromSignedList(fileBytes, publicKeys);

// How a single recipe reads a text (in the words of the test texts: none, filtered, original, details)
book.read("global.messenger.chat", { via: "push", app: "com.whatsapp", title: "…", text: "…" });
```

- `fromSignedList(file, publicKeys)`: `file` is the downloaded file as it is, and `publicKeys` are `recipes.publicKeys` from `brands/default/brand.json`.
  If the signature doesn't fit, it throws an `Error` and uses nothing. **The package never downloads anything itself.**
- `fromList(list)`: a list file without a signature (text, bytes, or the result of `JSON.parse`), for trying a list you made. If it isn't a list, it throws a `TypeError`.
- A recipe it can't read (an unknown shape, a regular expression that can't be used) is left out, and the others are used.

## Good to know

- Reading one text takes less than a millisecond. Regular expressions are read by an engine inside the package, in time proportional to the length of the text.
- Time zones come from the data in Node.js (`Intl`).
- TypeScript types (`index.d.ts`) are included.
- It differs from the other two engines in two things: it can't tell the numbers `1.0` and `1` apart, and it doesn't notice a time zone name whose second part differs only in capital letters (`Asia/kolkata`).
  Such recipes don't get into a signed list (`contracts/recipe/reading.md` §10 in the repository).

## Tests

```bash
cd parsers/js
node --test
```

They run only inside the repository, because they read the files of `recipes/` and `contracts/`.

## License

The code is under Apache-2.0 (`LICENSE`). The recipe list in the package (`recipe-list.json`) is under [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/) (`LICENSE-CC0`):
anyone can use it without conditions. If a rule in the list names another license (`license`), that one applies to the rule. There is no such rule now.
