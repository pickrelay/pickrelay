# Reading a text with a recipe, version 0

**English** · [한국어](reading.ko.md)

A recipe file ([`recipe.schema.json`](recipe.schema.json)) is only a description. Reading a text by it is the job of an engine.
This page writes down the steps, so that the engine in the app (Kotlin) and the parsers for servers (JavaScript, Python) get **the same result from the same text**.
"For this text, this result" is settled by the test texts next to each recipe ([`../recipe-tests/`](../recipe-tests/)). Where this page and a test text disagree, the test text is right.
The answers for single pieces (regular expressions, tidying a text, comparing senders, numbers, times) are in [`regex-vectors.json`](regex-vectors.json) and
[`reading-vectors.json`](reading-vectors.json) in this folder, and all three engines are tested with both files (§10).

## 1. What goes in

| Name | Meaning |
|---|---|
| `via` | `sms` (a text) or `push` (an app notification) |
| `from` | The number or name a text came from, just as the phone wrote it |
| `app` | The package name of the app that showed the notification |
| `title` | The title of the notification. Texts have none |
| `text` | The words of the text, or of the notification |
| `receivedAt` | When the phone got it |

**Half characters.** Phones store text in UTF-16, where a character like an emoji is a pair of two halves. In a text that was cut off, sometimes only one half is left.
UTF-8 can't write that half, so when the app sends it to a server, it goes out as a question mark (`?`, [`../signing.md`](../signing.md) §1).
That's why reading, too, **first turns every half character in `from`, `title` and `text` into `?`** and then goes through the steps below. This comes even before tidying (§2).
What the phone reads and what a server reads later from the text it received have to be the same. A complete pair stays one character, untouched.

## 2. Tidying the text (making it one line)

The regular expressions of the rules and the words of the filters look at the **tidied text**, because every bank puts its line breaks and blanks elsewhere.

1. Characters without width are removed: U+200B, U+200C, U+200D and U+FEFF.
2. Every run of blanks becomes one blank (U+0020). Only these count as blanks:
   U+0009 to U+000D, U+001C to U+001F, U+0020, U+00A0, U+1680, U+2000 to U+200A, U+2028, U+2029, U+202F, U+205F, U+3000.
3. The blanks at the very beginning and the very end are removed.

A tag that a carrier puts in front of every text isn't removed. A rule that has to allow for one says so in its regular expression (`^(?:\[tag\] ?)?…`).

U+0020 is the only blank left in a tidied text. Wherever this page says that blanks are trimmed, it means this character.

## 3. Whose text is it?

- A text: a row of `sources.sms` with the same `from`. Whether two are the same is decided like this:
  - **Numbers** (without a single letter): only the digits count. Blanks, hyphens, periods, parentheses and other signs don't. A `+` or `00` at the very beginning means the number is written with its country code.
    If both are written that way, or neither is, **all digits have to match**. A number that only begins or ends the same is another number.
    If only one of them has a country code, then what is left without the code, or that with a `0` in front, has to be the same as the other:
    `+1 415-555-0132` and `001 415 555 0132` are the same as `(415) 555-0132`, and `+44 7700 900123` is the same as `07700 900123`. If fewer than 7 digits are left, they don't count as the same.
    How long a country code is (ITU-T E.164): one digit if it begins with `1` or `7`, two digits for those on this list, and three for the rest:
    `20 27 30 31 32 33 34 36 39 40 41 43 44 45 46 47 48 49 51 52 53 54 55 56 57 58 60 61 62 63 64 65 66 81 82 84 86 90 91 92 93 94 95 98`.
  - **Names** (with a letter in them): blanks at the ends are trimmed, and upper and lower case are the same. For the headers used in India (two letters, a hyphen, a name of 3 to 9 characters, sometimes followed by a hyphen and one of
    `S` `T` `P` `G`), only the name in the middle counts: `VM-EXBANK-S`, `AD-EXBANK` and `EXBANK` are the same sender.
  - What is a letter and what is a digit follows Unicode. A **letter** is a character of category L, and a **digit** is a decimal digit (Nd), which counts by its value in any script
    (`１２３４５` and `١٢٣٤٥` are the same as `12345`). Blanks at the ends are the blanks of §2, and upper and lower case are compared as Unicode lower case.
    The letters and digits of the Indian headers are only the English letters and `0` to `9`.
  - `exact` and `dltHeader` in `senderMatch` don't change how senders are compared for now (the rules above recognize the headers by themselves).
    How to read a row with `prefixTag` (knowing the sender by a signature in front of the text) isn't settled yet. An engine skips a recipe with such a row as a whole.
- An app notification: a row of `sources.push` with the same `app`. If that row has a `title`, the title of the notification has to be the same, too.
- If no row fits, the text isn't one for this recipe (`"read": "none"` in the test texts).
- For a notification whose words Android hides (the app can read neither its title nor its text), the row is found by `app` alone. A row with a `title` never fits.
  If a row fits, the app neither filters it by words (§4) nor sorts it (§5). It sends it without any words, marked as hidden (`raw.redacted`).

The same number can be in two rows, when two banks share one. Whichever row is used, the result has to be the same.

## 4. Is it a text the recipe wants? (`filter`)

If the source has a `filter`, the engine looks for its words in the tidied text. For an app notification it looks at the title and the text, joined by a line break and then tidied.

- With `include`, at least one of its words has to be in the text.
- With `exclude`, none of its words may be in the text.

A text the recipe doesn't want isn't sent by this recipe (`"read": "filtered"`). If the user also picked that sender or app by hand, it goes out as they chose there.
`filter` picks the texts a recipe needs. It isn't a limit of the app.

`kinds` in a recipe (which words mean money in and which mean money out) is **not used for reading.** The app uses it only on the screen where you choose among the texts of a single sender,
to show them by kind. The parsers for servers skip this field.

## 5. Sorting it (`parse`)

A text the recipe wants always goes out. If a rule can read it, the details (`parsed`) are added. If none can, only the original text goes out (`"read": "original"`).

The rules aren't tried
- when the recipe's `output` is `raw.v1`, or the source's `readiness` (or, without one, the recipe's) is `raw`;
- when the tidied text is empty, longer than 1000 characters (in UTF-16 units), or has U+0085 in it.

Rules are tried in the order they have in `parse`, and only those that fit both of these:
- `via` has the way this text came (`sms` or `push`).
- It has no `institution`, or the same one as the source. If the row in `institutions` has a `sameAs`, that name is the one compared.
  In a recipe without rows (`institutions`), the `institution` of the source and of the rule are compared as written. Even then they need the same form as the name of a row (`[a-z][a-z0-9-]{0,39}`).

The steps for one rule:

1. `pattern` has to match **the whole tidied text** (nothing may be left over at either end). The title of a notification isn't looked at.
   §5-1 says what a regular expression may use. An engine skips a recipe as a whole if even one of its rules goes beyond that.
2. The groups are taken out by the numbers in `fields`. A group that didn't take part in the match (which is different from one that is empty) leaves its field missing.
3. If a field named in `rejectIn` has one of its forbidden words in it, the rule doesn't fit. On to the next one.
4. The fields are brought into shape as §6 says. If one of them can't be, the rule doesn't fit. On to the next one.
5. The words of `reject` are looked for **in the text without the part that was read as `counterparty`**. If one is there, this text isn't sorted at all:
   **no other rule is tried**, and only the original text goes out. (Letters that happen to be part of a name don't count, like the "fee" in "Coffee House.")
6. The first rule that gets this far gives the result.

### 5-1. Regular expressions a rule can use

Of the [RE2](https://github.com/google/re2/wiki/Syntax) syntax, **only what is written here.** The app reads them with RE2/J. The parsers for servers (JavaScript, Python)
have a small engine of their own with the same meaning, so that they need no other package. We opened up only as much as tests can hold all three engines to.
Every engine takes time in proportion to the length of the text. None of them ever gets stuck going back and trying again.

| What | How it's written |
|---|---|
| A character itself | `Paid`, `a`, a blank |
| Any one character | `.` (except a line break, U+000A) |
| The very beginning, the very end | `^`, `$` |
| Groups | `(…)` is a group with a number (counted from 1 by opening parenthesis), `(?:…)` is one without. Up to 50 deep |
| Alternatives | `a\|b`. One side may be empty: `(a\|)` |
| Repetition | `*`, `+`, `?`, `{n}`, `{n,}`, `{n,m}`. With a `?` right after it, the fewest come first: `.+?` |
| Character sets | `[abc]`, `[a-z]`, `[^0-9]`, `[À-ÿ]` |
| A sign itself | `\` and one ASCII sign: `\.` `\(` `\[` `\*` `\\` |
| Classes | `\d` = `[0-9]`, `\w` = `[0-9A-Za-z_]`, `\s` = tab, line break, form feed, CR and blank (U+0020). The capitals `\D` `\W` `\S` are all other characters |

Rules to keep:

- At most 500 characters (in UTF-16 units). Texts are read by Unicode character: an emoji is one.
- The numbers of a repetition are 0 to 1000, without a `0` in front. In `{n,m}`, m can't be smaller than n.
  **A repetition that can never happen (`{0}`, `{0,0}`) isn't used.**
- No repetition directly after a repetition (`a**`, `a{2}{3}`, `a+*`). `^` and `$` aren't repeated.
- **What can repeat more than once must not be able to match nothing**: no `(a*)*`, `(a|)+` or `(?:b?){2}`.
  With at most one time, as in `?`, `{0,1}` and `{1}`, it's fine: `(a*)?`.
- In a character set, `-` goes at the very beginning or end, or is written `\-`. `[` and `]` are written `\[` and `\]`. An empty set `[]` isn't used.
  Classes like `\d` can be in a set (`[\d,]`), but not as the end of a range (`[a-\d]`).
- Outside a set, `{`, `}` and `]` as characters are written `\{`, `\}` and `\]`.
- **Size.** Written out with its repetitions, an expression can't be larger than 2000. A character or sign, a set (`[…]`) and anything written with `\` count 1 each
  (and so do the `?` and `:` of `(?:`). Parentheses count what is inside plus 1. `{n}` multiplies what is right before it by n, `{n,m}` by m, and `{n,}` by n+1.

What can't be used: looking ahead or behind (`(?=…)`, `(?<!…)`), comparing with something read earlier (`\1`), named groups (`(?P<name>…)`), flags (`(?i)`),
`\b`, `\A`, `\z`, character categories such as `\pL` and `[[:alpha:]]`, and other ways to write a character, such as `\n`, `\t` and `\x41`
(write the character itself; a tidied text has no line breaks and no tabs).

This was checked with RE2/J 1.9. The RE2 of Go and of C++ is said to have a limit of its own for repetitions inside repetitions, which we haven't checked.
If you write a parser on top of one of those, check it with [`regex-vectors.json`](regex-vectors.json).

## 6. The fields of `transaction.v1`

These are the names a rule can use, and how each is brought into shape. A field holds only **what the text says**. If the text doesn't say it, it's `null`. Nothing is guessed.

| Field | From | How it's brought into shape |
|---|---|---|
| `amount` | `fields` (required) | A number (below). It has to be more than 0 |
| `balance` | `fields` | `null` without a group. If there's a `*` in it, `null`, and `extra.balanceMasked` is `true`. Otherwise a number (a `-` at the very beginning stays) |
| `counterparty` | `fields` | The words as they are, with blanks at the ends trimmed. If the rule has this field and nothing was read, the rule doesn't fit |
| `accountMask` | `fields` | The words as they are, with blanks at the ends trimmed. If it's empty, the rule doesn't fit |
| `year`, `month`, `day`, `hour`, `minute`, `second` | `fields` | They make up `occurredAt` (below) |
| `direction` | `set` (required) | `in`, `out` or `payment` |
| `currency` | `set` (required) | Three letters of ISO 4217 |
| Any other name | `fields`, `set` | It goes into `extra` under that name: from `fields` the words as they were read, from `set` the value as written |

- **Names of fields**: English letters and digits, beginning with a small letter (`[a-z][A-Za-z0-9]*`). The names the engine fills in (`type`, `rule`, `ruleVersion`, `confidence`,
  `dedupeKey`, `extra`, `institution`) can't be used. Fields read from the text (`amount`, `balance`, `counterparty`, `accountMask` and the parts of the time) can't be in `set`,
  fields that are always the same (`direction`, `currency`) can't be in `fields`, and no name can be in both.

- **Numbers**: every `numberFormat.group` (the thousands separator) of the recipe is removed, and `numberFormat.decimal` (the decimal separator) becomes `.`.
  If what is left isn't `[0-9]+(\.[0-9]+)?`, or is longer than 30 characters, it can't be brought into shape. Zeros in front of the whole part are removed (`007` becomes `7`, `000` becomes `0`).
  The part after the period stays as written (`12.50`). The result is a decimal written as text.
- **`institution`**: the rule's, or else the source's. If its row has a `sameAs`, that name. Without any, the rule doesn't fit.
- **`occurredAt`**: made only if the rule has all of `month`, `day`, `hour` and `minute` (a rule with only some of them is wrong). With none of them it's `null`.
  - If a part isn't a number, or is outside month 1 to 12, day 1 to 31, hour 0 to 23, minute 0 to 59 or second 0 to 59, or if there's no such date (February 30), the rule doesn't fit.
  - Each part is one to four digits, `0` to `9` only.
  - If there is a `year`, that is the year (2000 is added if it's below 100).
  - Without a `year`, it's the one **closest to the time of arrival** among the year of arrival (seen in the recipe's `timeZone`), the one before and the one after.
    If two are equally close, it's the earlier one. If even the closest is more than 183 days away (a February 29 that the years nearby don't have), the rule doesn't fit.
    The time of arrival counts **only to the second** (the rest is cut off). `raw.receivedAt`, which goes to the server, has only seconds, and this way a server that reads the text again gets the same year.
  - **Only the years 2000 to 2099 are read.** Outside of them the rule doesn't fit, because there engines differ in time zone rules and in how they write a year.
  - A time that is days away from the arrival isn't thrown out. A text that came late is still a real transaction.
  - The time zone is the recipe's `timeZone`. A time that this zone skips or has twice (daylight saving time) is written with the offset from right before the change.
    `timeZone` is either `UTC` or a name from the time zone database that begins with `Africa/`, `America/`, `Antarctica/`, `Asia/`, `Atlantic/`,
    `Australia/`, `Europe/`, `Indian/` or `Pacific/` (`America/New_York`). Capital and small letters have to be exactly right, and it has to be a name the engine knows.
    Names such as `EST`, `GMT-5`, `Etc/GMT+5` and `US/Pacific` aren't used, because not every engine knows the same ones. An engine skips such a recipe as a whole.
  - It looks like `2026-11-04T14:14:00-05:00`. If no second was read, it's `00`. A zone without an offset from UTC is written `Z`, not `+00:00` (`2026-11-04T19:14:00Z`).
- **`rule`, `ruleVersion`**: the `id` and `version` of the rule that read it.
- **`confidence`**: `high` if the rule's `readiness` is `parsed`, and `low` otherwise (if it's `draft`, or not there).
- **`extra`**: what was put there above, and `foreignSender: true` if the sender of a text was written with a country code (beginning with `+` or `00`).
  That means the text may have been sent from another country in the name of a bank. With nothing to hold, it's an empty object.

## 7. The key of the same transaction (`dedupeKey`)

This key is the same for one transaction that arrived twice, as a text and as an app notification. If `occurredAt` is `null`, so is the key.

Join the eight lines below with one line break (U+000A) each (and none at the very end), write them in UTF-8, take the SHA-256, and write it in lower-case hex. The key is its **first 32 characters**.

```
transaction.v1
<institution>
<accountMask with only its digits and * left; an empty line if it's null>
<direction>
<amount>
<currency>
<occurredAt in UTC, to the minute: yyyyMMddHHmm>
<balance; an empty line if it's null>
```

For example, $120.00 that came in at 2:14 PM New York time on November 4, 2026, into an account shown as `****4321`, with a balance of $1,325.40 (all of it made up), gives

```
transaction.v1
example
****4321
in
120.00
USD
202611041914
1325.40
```

and the key `ef8f7f6854ceca7c9b24a300b403f9e7`.

- The balance is part of it, so if the same person sends the same amount twice within a minute, those stay two transactions.
- Without a balance, or with a hidden one, the key is weak. **The app goes only by keys with a balance** ("Each transaction only once"), and we suggest that servers do the same.
- If a bank hides different parts of the account number in its texts and in its app notifications, the keys differ. Then both arrive, which is better than losing one.

## 8. How the app keeps "Each transaction only once"

When it's on (it is at first), the app counts for a day, for each key with a balance, how many came as texts and how many as app notifications.
If fewer have come the way the new one came than the other way, the new one is the second half of a pair, and it isn't sent. Otherwise it is.
When the same key comes again the same way, it's another message, so it isn't held back.

- What isn't sent isn't thrown away. The history says that it was left out because it was the same transaction.
- If the user turns this off in the recipe's settings, both are sent. They still have the key, so a server can tell.
- The phone keeps only the counts and a form of the key that can't be recognized, and deletes them after a day.

## 9. What else engines look at when they read a recipe file

On top of what [`recipe.schema.json`](recipe.schema.json) checks, an engine **skips a recipe as a whole** if it breaks one of these (nothing of that recipe is used).
They're things that JSON Schema can't say, or that engines could read in different ways.

- **Integers are written in digits alone**: `schema`, `version`, the `version` of a rule and the group numbers in `fields` are written like `1`. `"1"`, `1.0` and `1e0` aren't integers,
  and none can be larger than 2147483647.
- There's no **half character** (§1) anywhere in the file, neither in names nor in values.
- The regular expressions stay within §5-1, and no number in `fields` is higher than the number of groups in its expression.
- `timeZone` is a name of the kind §6 allows.
- In a recipe without rows (`institutions`), `institution` has the form of a row's name (§5).
- Nothing else in it contradicts itself: an `institution` or `sameAs` that points to a row that isn't there, a field read from the text that is in `set`,
  a rule with only some of `month`, `day`, `hour` and `minute`, and so on. The tests of all three engines go through the same list of cases.

Recipe files and list files are written in **strict JSON** (no text without quotes, no extra commas, no `NaN`). Some JSON readers forgive more than others,
and then one engine could read a file that another can't. The tests of this repository read them with a strict one.

## 10. How the three engines are kept the same

Three engines have to get the same result from the same text: the app (Kotlin, [`app/`](../../app/)), JavaScript ([`parsers/js/`](../../parsers/js/README.md)) and Python ([`parsers/python/`](../../parsers/python/README.md)).

| With what | Who reads it |
|---|---|
| The test texts next to the recipes (`recipes/**/tests.json`): one text, one result | All three engines |
| [`regex-vectors.json`](regex-vectors.json): expressions that are accepted, with their number of groups and their size; expressions that aren't; and for each text, where the groups matched | All three engines, and RE2/J itself (`:contracts:test`) |
| [`reading-vectors.json`](reading-vectors.json): half characters, tidying, comparing senders, numbers, times, names of time zones | All three engines |
| Recipes that have to be skipped (§9) | The tests of the three engines have the same cases in their code |

- For regular expressions RE2 has the last word. Add only cases to the vector file that RE2/J confirms (`:contracts:test` catches the others).
- Before the recipe list is signed, the tests of all three engines are run ([`../../recipes/README.md`](../../recipes/README.md)).

**What an engine can't settle.** The following depends on the phone or computer it runs on, so once in a great while results can differ.

- What is a letter, what is a digit and how lower case is made (§3) follow the **version of Unicode** the language comes with.
  An older version doesn't know characters that were added in a newer one.
- The names and rules of time zones (§6) follow the **version of the time zone data** on that phone or computer. If a country changes its daylight saving time, only those with newer data read by the new rule.
- JavaScript can't tell the numbers `1.0` and `1` apart (the first point of §9), and doesn't notice a time zone name whose second part differs only in capital letters (`Asia/kolkata`).
  Only the JavaScript parser accepts such a recipe. The tests of the other two engines catch it before the list is signed, so none gets into a signed list.
