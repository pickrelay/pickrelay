# Recipes

**English** · [한국어](README.ko.md)

This folder holds the **source** of the recipes the app uses. Anyone can propose a change (a pull request), and the maintainer accepts it. A proposal that many people support can be accepted that way, too ([`GOVERNANCE.md`](../GOVERNANCE.md)).

```
recipes/
  list.json              which recipe folders are in the list and in what order, the number of the list (version), the day it was checked (published),
                         how far contributions have come (contributions), and the countries with an example (examples)
  kr/bank/recipe.json    one recipe
  kr/bank/tests.json     the test texts of that recipe: "when this text comes, it is read like this"
  us/example.json        the example of a country: a made-up alert the app shows before it has read anything, and sends as a test
  …
  STATUS.md              the status table: what is read, and how far. A tool makes it (don't edit it by hand)
  STATUS.ko.md           the same table in Korean
  LICENSE                the license of this folder: the full text of CC0 1.0 (never edited)
```

- The shape of a recipe file: [`contracts/recipe/`](../contracts/recipe/). How a text is read: [`contracts/recipe/reading.md`](../contracts/recipe/reading.md)
- The shape of the test texts: [`contracts/recipe-tests/`](../contracts/recipe-tests/)
- How the list gets to phones, and the maintainer's signature: [`contracts/list.md`](../contracts/list.md)
- Parsers that read the same recipes on a server (JavaScript, Python): [`parsers/`](../parsers/README.md)
- Which banks and apps are read now, and how far: [the status table](STATUS.md)
- The shape and the rules of contributions: [`contracts/contribution.md`](../contracts/contribution.md)

## License

What is in this folder (`recipes/`), which means the numbers, the names of apps, the rules for reading texts, the test texts and the status table, and the list file made from it,
is released under **[CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/)**. The license of the code (Apache-2.0) is a different one.

- **Anyone can use it for anything.** You don't have to ask, and you don't have to name the source. It means that copyright and the rights that go with it are given up as far as the law allows.
- Every rule (one entry of `parse`) has a field for its license (`license`). Rules written for this project are `CC0-1.0`.
  **Only a rule taken from another open-source project** names that project's license, and that license applies to it. There is no such rule now.
- **By sending a pull request that changes this folder, you agree to release what you send under the same CC0.**
- CC0 doesn't cover trademarks or patents. The names of banks and apps belong to their owners, and the name PickyRelay is kept apart from it, too.

> To the extent possible under law, the PickyRelay contributors have waived all copyright and related or neighboring rights
> to the recipe data in this folder and to the recipe list built from it (CC0 1.0 Universal).
> A rule that names another license in its `license` field is under that license instead.

The full text is in [`LICENSE`](LICENSE). It's exactly what Creative Commons published. Not a word or a line break in it is ever changed, and a test checks that by its fingerprint.

## To fix or add a recipe

1. Edit `recipes/<country>/<name>/recipe.json`, or make a new one. For a new one, add the name of its folder to `recipes` in `list.json`
   (the screen shows them in that order).
2. Put test texts into `tests.json`. **Never use a text or notification you really received.** Make up one with the same shape, including names, amounts and account numbers.
   Every rule (one entry of `parse`) needs at least one test text for each way it reads (texts, app notifications).
3. Raise the `version` of the recipe you changed by 1. If you changed the regular expression of a rule, raise the `version` of that rule, too.
4. Make the copies of the list inside the server parsers again. Recipes are read not only by the app but also by the two parsers (JavaScript, Python).

   ```bash
   ./gradlew :app:parserRecipeLists
   ```

5. Run the checks. All three engines (the app, JavaScript, Python) have to read the test texts exactly as written down. Run the lines one after another.

   ```bash
   ./gradlew :contracts:test :build-logic:test :app:testDirectDefaultDebugUnitTest --tests 'io.github.pickyrelay.recipe.*'
   ```

   ```bash
   (cd parsers/js && node --test)
   ```

   ```bash
   (cd parsers/python && python3 -m unittest discover -s tests)
   ```

   You need Node.js (18 or later) and Python (3.9 or later), and no other packages.
   (Only on a recent Ubuntu, whose time zone data lacks the older names, run `python3 -m pip install tzdata` before the Python tests. See "Tests" in [`parsers/python/README.md`](../parsers/python/README.md#tests).)

6. Make the status table again. It changes when what is read or a rule changes, and if you don't, the tests in the second line fail.

   ```bash
   node tools/status-table/status-table.mjs --write
   ```

   ```bash
   (cd tools/status-table && node --test)
   ```

7. Send a pull request. Include the two files that changed in step 4 (`parsers/js/recipe-list.json`, `parsers/python/src/pickyrelay_parser/recipe-list.json`)
   and the status tables that changed in step 6 (`recipes/STATUS.md`, `recipes/STATUS.ko.md`).

Rules to keep (more in [`contracts/README.md`](../contracts/README.md)):

- A recipe **can't name where to send.** If there is such a field, the file is wrong.
- It's a description and has no code. Regular expressions use **only the part we settled on** of the RE2 syntax ([`reading.md`](../contracts/recipe/reading.md) §5-1, which has everything in common use),
  and groups are named by number. If an expression goes beyond that, the checks fail and say which rule it is, why, and at about which character.
- Put in **only numbers and package names you have checked**, and say how you know them (`basis`). Guesses don't go in.
- For a rule you wrote, `license` is `CC0-1.0` (see "License" above). Name another license only when you bring in a rule from another open-source project.
  Only the licenses in the contract are accepted ([`contracts/README.md`](../contracts/README.md)). How to ship what such a license asks for (a copyright notice, the text of the license)
  along with the list, the app and the packages will be settled in the first pull request that brings one in. If a rule that isn't CC0 gets into the list, a test of the packages fails and says so.
- Don't bring in rules from projects under the GPL or AGPL, or without a license (use only facts from them).
- **A change that makes a recipe read more numbers or apps** isn't turned on by itself on phones. The user allows each one on the screen.
- The name of an app (`label`) is the one it has on Google Play. Only if it goes by another name in some language, add that one to `labels`
  (`"label": "WeChat", "labels": { "zh": "微信" }`). The screen shows the name for the phone's language, or else `label`.
- If a recipe reads apps of several countries (messengers), put **the country of the company that made the app** in `home` for each (the country in the developer's address on Google Play, two letters of ISO 3166-1).
  On phones in that country, the app is at the top of the list. Only the order changes. Nothing is picked in advance.
- If a recipe picks texts by words in `filter`, `kinds` can say which of them mean **money in** and which mean **money out**
  (`"kinds": { "in": ["deposit"], "out": ["withdrawal"] }`). It's used only on the app's screen for choosing among the texts of a single sender, to show them as money in, money out, one-time codes and other texts.
  Reading a text and the parsers for servers don't look at it. A word that isn't listed gets a line of its own on the screen, under the word itself.

## To fix or add the example of a country

The app shows an example even before it has read anything: in the band on the first screen ("You received $120.00 → your server"), under "What will be sent," and as the sample number in the field for a sender.
The alert under "What will be sent" is also **exactly what "Send a test" sends** (marked as a test, and only to the server the user entered).
The example follows **the country of the phone** (of its SIM card, or without one, of its region setting). If a phone in the United States showed a text from a bank in another country, people would take it for an app for somewhere else.
Without an example for the country, the app shows one of its own that belongs to no country. It doesn't fall back on another country's.

Examples reach phones with the list, just like recipes. So adding or changing a country **doesn't take a new version of the app.**
The shape and the rules are in [`contracts/list.md`](../contracts/list.md) §2-3.

1. Edit `recipes/<country>/example.json`, or make a new one. The country is two lower-case letters of ISO 3166-1 (`us`, `gb`). It doesn't need to have a recipe.
   For a new one, add the name of its folder to `examples` in `list.json`.
2. There are three fields, and at least one has to be there: `sample` (a few words for the band), `sender` (a sample number) and `alert` (one made-up alert).
   Write `alert.sorted` only if that country has a recipe that sorts the alert into an amount and a name. With it, the screen shows the alert sorted.
3. **Make everything up** (names, amounts, account numbers). Never use a text or notification you really received.
   **Facts about the country**, such as the name of an app, its package name or the wording of an alert, **are only those you checked on the company's own pages and on Google Play.**
   If the homepage has a page for that country (`www/src/countries/`), use the same values. Its tests compare the two.
4. An example is written once, in the language of its country. It doesn't follow the phone's language.
5. Make the copies of the list inside the server parsers again and run the checks (the same as steps 4 and 5 of "To fix or add a recipe" above).
   The parsers don't read examples, but the copy inside them has to match the file the app reads, character for character.

   ```bash
   ./gradlew :app:parserRecipeLists
   ```

   ```bash
   ./gradlew :contracts:test :build-logic:test :app:testDirectDefaultDebugUnitTest --tests 'io.github.pickyrelay.recipe.*'
   ```

   The tool that makes the list doesn't accept an example that phones couldn't read (an unknown field, a text with two lines, the name of an app in the example of a text, and so on). It says what is wrong and why.
   For an example with `sorted`, the tests also check that a recipe of that country really reads it that way.

The examples there are now: the United States (`us`, a notification from the U.S. Bank app, as the original text), the United Kingdom (`gb`, a notification from the Starling app, as the original text;
we couldn't confirm a title or a sample number, so it has none), India (`in`, only the words for the band) and South Korea (`kr`, a text from a bank, as its recipe reads it).

## Putting a contributed format into a recipe

Contributions posted from the app come to this repository as issues (with the label `contribution`). They are **masked**: hidden words are `○○○`, and numbers were replaced by others of the same length and shape.

1. Make or fix a rule (a regular expression) from the text in the issue, and put a **made-up text of the same shape** into `tests.json`. Don't copy the text of the issue.
   Even masked, it came from something a person really received. If that person asks for its removal, the issue goes away, but what was put into the repository would stay.
2. If the rule was checked against a format that came from a real message, its `readiness` is `parsed`. A rule guessed from documents alone is a `draft`.
3. Go through steps 3 to 7 of "To fix or add a recipe" above.
4. When you publish the list (below), write in `list.json` how far that contribution has come. The phone of the person who posted it shows this in "My contributions."

## Saying how far a contribution has come (maintainer only)

In `contributions` of `list.json` there is one line for each **issue number**. As long as there is no contribution, leave the field out.
(The recipe for US banks in this example is made up. There is none yet.)

```json
{
  "schema": 1,
  "version": 2,
  "published": "2027-01-15",
  "recipes": ["us/bank", "global/messenger"],
  "contributions": {
    "128": { "state": "added", "recipe": "us.bank.transactions", "app": "com.usbank.mobilebanking" },
    "131": { "state": "making" },
    "140": { "state": "known", "recipe": "us.bank.transactions", "from": "12345" },
    "152": { "state": "removed" }
  }
}
```

| `state` | Meaning | What the phone of the person who posted it shows |
|---|---|---|
| (no line) | Nobody has looked at it yet | "Waiting for review" |
| `making` | A rule is being made | "Rule in progress" |
| `added` | It's in a recipe of this list. `recipe` (the `id` of the recipe) is required | "Added to a recipe." If the phone doesn't read that app yet, a card at the top of "My contributions" suggests turning it on |
| `known` | A recipe already reads this format | A note that it was counted as a confirmation |
| `removed` | The issue was deleted because the person who posted it asked | "Removed" |

- `app` (a package name) or `from` (a sender) says **which row** of the recipe the contribution became. Write only one of the two, and always together with `recipe`.
  When a recipe wants to read more numbers or apps, this is how the app knows to say "From a format you contributed." or "Confirmed by 3 separate contributions."
- Don't write who posted it (there's no field for that). A phone looks up **only the numbers it posted itself**.
- If something is wrong, the tool that makes the list stops and says which line it is and why: a name that isn't a number, an unknown `state`, a recipe that isn't in the list, an `added` without a `recipe`, or a line with both `app` and `from`.
- A change reaches phones only **once the list is published** ("Publishing the list" below). What to do when someone asks for an issue to be removed is in [`relay/README.md`](../relay/README.md) (in Korean).

## The status table

[`STATUS.md`](STATUS.md) is a table **made by a tool** from the recipe files. Every source a recipe reads has a line, and each is one of four:
✅ there's a rule, so the amount and the name are sent as fields; 🟡 a contributed format is waiting for its rule, or the rule is only a draft; ❌ there's no rule, so the original text is sent; 💬 a messenger (the original text is sent, and no format is wanted).
Which line is which follows the same rules as reading a text ([`reading.md`](../contracts/recipe/reading.md) §5).

The table in the repository holds **only what the recipes say.** So as long as the recipes don't change, it's the same file whenever it's made, and a test can check that it fits the recipes of today.
The number and the date of the list aren't in it, so that publishing the list doesn't mean making the table again.

The status page on the project's site also **counts the contributions that are waiting**, and is made again every day ([`site/`](../site/README.md), in Korean).

**To count them on your own computer**, save the open issues to a file and hand it to the tool. The tool doesn't connect to the internet. It only reads files.
The first line, which gets the issues, needs the [GitHub CLI](https://cli.github.com/) (`gh`), signed in. `<owner>/<repository>` is this repository's name on GitHub.

```bash
gh issue list --repo <owner>/<repository> --state open --limit 1000 --json number,title,body,labels > issues.json
```

```bash
node tools/status-table/status-table.mjs --issues issues.json --out status-with-issues.md
```

That table has three more things: for each line, how many contributions are waiting and their issue numbers; the contributions for places no recipe reads yet (those with the most first); and the "Format wanted" issues.
It counts only issues that are exactly as the app (or the relay) makes them. Those written or edited by hand are counted apart, as ones a person has to read.
What people wrote in issues appears in the table as plain characters only (never as links or formatting). Don't add the two files (`issues.json`, `status-with-issues.md`) to the repository.

## Two ways the list gets to phones

| Way | When | What it takes |
|---|---|---|
| Inside the app | Every time the app is built, the build makes a list file from this folder and puts it in | Nothing. It happens by itself |
| Downloaded | Once a day, the app gets it from the list address (unless the user turns that off) | **A file signed with the maintainer's key** at that address |

Of the lists it has, the app uses the one with the highest `version`. A file whose signature doesn't fit is thrown away as a whole.

## Publishing the list (maintainer only)

Do this after accepting a pull request that changes the list. GitHub doesn't do it by itself, because the private key isn't on GitHub.

1. In `list.json`, **raise `version` by 1**, set `published` to today's date, and commit it.
   If the number isn't higher than the one a phone has, that phone doesn't take the new list.
   After changing `list.json`, make the copies inside the parser packages again and commit them, too (`./gradlew :app:parserRecipeLists`). If they differ, the command below stops without signing.
2. Run this, pointing to the key file. The key file stays outside the repository (don't copy it into the repository folder).

   ```bash
   tools/sign-recipe-list.sh <folder of the key>/pickyrelay-recipes-<date>.key.pem
   ```

   What the command does: (1) it runs the checks and makes the list file. Besides the app's checks it runs the tests of both server parsers,
   and looks whether the list inside them is the same as the source (so this computer needs `node` and `python3`).
   (2) It asks for the password of the key file and signs (openssl itself asks for it;
   neither the script nor the build ever reads or writes down the password or the private key). (3) It checks the result with the public key in `brand.json`,
   and writes the file **only if the app would accept it**. (4) It puts that file where the site serves it from (`site/static/recipes/v1/list.json`).
   If there are changes to recipes that aren't committed, it stops. A signed list has to be the same as what is in the repository.
3. Commit the changed `site/static/recipes/v1/list.json` and push it to GitHub.
   The workflow that publishes the site serves that file at the list address **without changing a character**, and apps get it within a day ([`site/`](../site/README.md)).
   That workflow checks the signature once more before publishing. If the app wouldn't accept the file, it stops and leaves the site as it was.

## Announcing a new version (maintainer only)

An app that people install from a file (from GitHub or F-Droid) learns about new versions **from the recipe list**. The app doesn't ask anywhere else.
In `releases` of `list.json` there is one line for each **package name**. As long as there's nothing to announce, leave the field out.

```json
"releases": {
  "io.github.pickyrelay": {
    "version": "1.1.0",
    "code": 2,
    "notes": { "en": "Retries sooner when your server doesn’t answer." }
  }
}
```

- **Write it once the new version can really be downloaded.** Any earlier, and people hear of a version they can't get.
  GitHub and F-Droid don't get it at the same time. On a phone that installed the app from F-Droid, there is no new version until F-Droid has it.
- `code` is the version code of that version (`versionCode` in `app/build.gradle.kts`). An app says something only when this number is higher than its own.
  `version` is the version name, shown on the screen as it is.
- `notes` says **in one line** what changed (for each language, up to 200 characters). It can be left out.
- **Don't write where to get it** (there's no field for that). The button opens an address written in the app itself.
- Don't write the name of the edition on Google Play. It doesn't read this field, because Google Play tells people about new versions.
- If something is wrong, the tool that makes the list stops and says which line it is and why. A change reaches phones only **once the list is published** ("Publishing the list" above).
  The details are in [`contracts/list.md`](../contracts/list.md) §2-2.

## The maintainer's key

- **The private key**: a single file, locked with a password. It's used on the maintainer's computer, outside the repository and in a folder that isn't synced or backed up anywhere by itself,
  with identical copies on two USB sticks kept in different places. It's neither in the repository nor on GitHub.
  The password is written down somewhere other than the key file, and not in a file on the computer that has the key.
- **The public key**: one line that isn't a secret. Once it's in `recipes.publicKeys` of `brands/default/brand.json`, it's built into the app,
  and the app accepts only lists that fit this key.
- To make one:

  ```bash
  tools/new-recipe-key.sh <folder for the key>
  ```

  Choose a password and enter it twice. A locked key file appears in that folder, and the public key is shown as one line.
  Put that line into `brand.json`, and copy the key file to two USB sticks.
- **If the key is lost (the file and all copies, or the password) or someone else gets it**: make a new key and release an app with the new public key.
  Older apps keep working with the list they have, and phones get new lists once they have the new app.
  Someone with the key would also have to break into the list address to give phones a fake list. Even then, a recipe can't change where anything is sent,
  and a change that reads more needs the user's permission ([`contracts/list.md`](../contracts/list.md) §4).
- **To change the key**: first release an app with the new key added to `recipes.publicKeys` (leave the old one there, too). In the meantime, sign lists with both keys:
  `tools/sign-recipe-list.sh <old key file> <new key file>`. When hardly anyone has an older app, take the old key out.

## The list address and the public key

They're `recipes.listUrl` and `recipes.publicKeys` in `brands/default/brand.json`. An app gets lists only if it has both.
The address is `https://pickyrelay.github.io/pickyrelay/recipes/v1/list.json` ([`site/`](../site/README.md)). **It's built into the apps that are out, so it doesn't change.**
An app built without the two **uses only the list inside it and never goes online for one.**
