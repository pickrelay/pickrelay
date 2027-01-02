# Parsers

**English** · [한국어](README.ko.md)

Small libraries that **read again, on your server**, the texts and app notifications the PickyRelay app sent.
They read the same recipes in the same order as the app and give the same result (`transaction.v1`, with the amount, the name, the balance and the time).
A text they can't read isn't hidden: you get `unparsed` and the reason.

| Folder | Language | To install it, in your server's project folder, pointing to your copy of this repository |
|---|---|---|
| [`js/`](js/README.md) | JavaScript, Node.js 18 or later | `npm install <your copy of the repository>/parsers/js` |
| [`python/`](python/README.md) | Python 3.9 or later | `pip install <your copy of the repository>/parsers/python` |

Both are called `pickyrelay-parser`. **They aren't on npm or PyPI yet.** Until they are, install them from a copy of this repository, as above
(afterwards it will be just `npm install pickyrelay-parser` and `pip install pickyrelay-parser`).
When you update your copy, JavaScript reads the new one right away, because it's linked to that folder. Python installs a copy, so run the same line again.

## When you need one

For recipes with rules, such as bank transactions, the app has already sorted the text on the phone and sends the result as `parsed`. You can just use that.
A parser is for cases like these:

- The app sent **only the original text** (a sender the user picked by hand, or a phone that doesn't use the recipe).
- A rule was fixed, and you want to read **older texts you kept again with the new rule**.
- The phone has an old app and old recipes. Your server can read with a new list.

## How they get the same result as the app

The steps for reading are in [`contracts/recipe/reading.md`](../contracts/recipe/reading.md), and three engines follow them: the app (Kotlin), JavaScript and Python.
Tests make sure that they agree (§10 there):

- All three engines read the test texts next to the recipes (`recipes/**/tests.json`) and compare the results with what is written down.
- All three read the two files with the answers for regular expressions, tidying, senders, numbers and times (`contracts/recipe/regex-vectors.json`, `reading-vectors.json`).
  For regular expressions, RE2/J has the last word.
- The command that signs the recipe list runs the tests of all three first. If even one fails, it doesn't sign.

The parsers need **no other packages** (Python needs only `tzdata`, the time zone data). They have a regular expression engine of their own,
so whatever text arrives, they take only time in proportion to its length.

## The recipe list

- Each package has a list file in it (`recipe-list.json`). It's **byte for byte** the one inside the app.
  The code of the packages is under Apache-2.0 and this list file under CC0 1.0 ([`recipes/README.md`](../recipes/README.md#license)). That's why both are named in the license field of each package,
  and why both texts come with it (`LICENSE`, `LICENSE-CC0`). The tests of the packages check that they're the same as those in the repository (`LICENSE`, `recipes/LICENSE`), character for character.
- To use a newer list, download the list file signed with the maintainer's key and hand it over together with the public key (`fromSignedList`, `from_signed_list`).
  If the signature doesn't fit, it isn't used. **A parser never goes online itself.** Downloading is up to your server.
- The address to download from and the maintainer's public key are in `brands/default/brand.json` (`recipes.listUrl`, `recipes.publicKeys`; see [`recipes/README.md`](../recipes/README.md#the-list-address-and-the-public-key)). Without a newer list, the one in the package is used.

## If you change them

```bash
./gradlew :app:parserRecipeLists                              # after changing recipes/: make the lists inside both packages again
(cd parsers/js && node --test)                                # the JavaScript tests
(cd parsers/python && python3 -m unittest discover -s tests)  # the Python tests
```

- The tests run inside the repository and read the files of `recipes/` and `contracts/`. They don't go online and need nothing else.
  There is one exception: on a computer whose time zone data lacks the older names (such as `Asia/Calcutta`; a recent Ubuntu is one), run `python3 -m pip install tzdata` once before the Python tests. It's the same data the Python package installs.
- If the list inside a package differs from `recipes/`, a test fails and shows the command in the first line. Commit the two files it makes, too.
  The tests of the parsers compare what a parser reads (the number of the list, its date, the recipes). Whether the whole file is the same, character for character, is checked by the tests of the tool that makes the list (`./gradlew :build-logic:test`).
  So when the list gets a field that only the app reads (examples for countries, how far contributions have come, new versions), the parsers' tests need no change.
- **If you change how texts are read, change all three engines.** First write it into `contracts/recipe/reading.md` and the vector files, then get the tests of all three engines to pass.
  The app's engine is in `app/src/main/kotlin/io/github/pickyrelay/recipe/`.
- If only one engine differs in something, it's written down in §10 of that page, under "What an engine can't settle."
