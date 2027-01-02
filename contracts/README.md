# Contracts, version 0

**English** · [한국어](README.ko.md)

This folder holds what people outside the app can rely on. If you're building a server that receives alerts, changing a recipe,
or making an app of your own from this code (a fork), **what is written here is all you need to count on.**

| Folder or file | What it covers | Who relies on it |
|---|---|---|
| [`event/`](event/) | The JSON the app sends to a server, one alert at a time | Servers that receive |
| [`signing.md`](signing.md), [`signing/`](signing/) | The headers that come with it, and how the signature is made | Servers that receive |
| [`recipe/`](recipe/) | A recipe file | Recipe authors, parsers |
| [`recipe/reading.md`](recipe/reading.md) | How a text is read with a recipe, step by step: tidying the text, comparing senders, which regular expressions can be used, the fields, and the key that marks the same transaction | Parser authors |
| [`recipe/regex-vectors.json`](recipe/regex-vectors.json), [`recipe/reading-vectors.json`](recipe/reading-vectors.json) | "For this, the answer is this," for each piece of those steps. The app and the server parsers are all tested with these files | Parser authors |
| [`recipe-tests/`](recipe-tests/) | The test texts that sit next to a recipe (`tests.json`): "for this text, this result" | Recipe authors, parsers |
| [`list.md`](list.md), [`list/`](list/) | The recipe list file, the maintainer's signature on it, and how the app gets it | People who make their own app or keep a copy of the list |
| [`brand/`](brand/) | `brands/<name>/brand.json` | People who make their own app |
| [`contribution.md`](contribution.md), [`contribution/`](contribution/) | What leaves the phone when someone contributes a format, the relay, the issue it turns into, and asking for its removal | People who run a relay or make their own app |
| [`settings.md`](settings.md), [`settings/`](settings/) | The settings file for moving to a new phone ("Export settings" writes it, "Import settings" reads it) | People who open or edit that file, or make their own app |

Each folder has a `NAME.schema.json` (JSON Schema 2020-12), `examples/valid/` (correct examples) and `examples/invalid/` (wrong ones).
The names, amounts, account numbers and keys in the examples are all made up. No message that anyone really received is in there.
Only the senders' numbers and the apps' package names are real, and those were checked against published documents.
`examples/invalid-reasons.json` says, for every wrong example, **which rule of which field** it has to fail on. The tests check that, too.

## The rules we keep

1. **Everything has a version number.** It's the `"schema": 1` in the file (for contributions and settings, the end of `"type"`: `contribution.v1`, `settings.v1`).
2. **We only add.** Within one number, no field is taken away and none changes its meaning. That takes a new number.
3. **This is version 0.** It becomes 1.0 once the official app and one other app have run on nothing but these contracts.
   Until then it can change, and when it does we'll write down what changed.
4. **Tests hold us to it.** `./gradlew :contracts:test` checks that the correct examples pass and the wrong ones fail for the reason written down,
   that `brands/*/brand.json` and the recipes and test texts in `recipes/` fit the contracts, that the recipes' regular expressions can be read by RE2,
   that every rule has a test text it reads, that the test values for signatures (on requests and on the list) match the calculation,
   that the answers in `recipe/regex-vectors.json` are the ones RE2 (RE2/J) gives, and that the test values for contributions (`contribution/vectors.json`) fit the schema and the page.
   The app's tests go on with the settings file: the app reads every correct example, takes none of the wrong ones,
   and writes a file that matches the correct example (`settings/examples/valid/everything.json`) character for character.
   Reading the test texts with the recipes is left to the tests of each engine: the app (`./gradlew :app:testDirectDefaultDebugUnitTest --tests 'io.github.pickyrelay.recipe.*'`)
   and the server parsers (`node --test` and `python3 -m unittest` in [`../parsers/`](../parsers/README.md)). All three read the same test texts and the same vector files ([recipe/reading.md](recipe/reading.md) §10).
   The command that signs the list runs these tests first ([list.md](list.md) §5).
   Every `pattern` in a schema is read the way JSON Schema says, as ECMAScript does: `$` matches only at the very end of the text.

## For a server that receives (`event/`)

- **Ignore fields you don't know.** Fields can be added within the same number.
- **If you get a `parsed.type` you don't know, use `raw` alone.** Then a new shape (`order.v1`, say) needs no change on your server.
  That's why a shape that isn't in this version always comes together with `raw`.
- At least **one of `parsed` (the sorted details) and `raw` (the original text) always comes.** `parsed` comes without `raw` only when the user chose not to send the original text,
  and only for the shapes this version defines (`transaction.v1`, `message.v1`).
- What the user picked by hand (`recipe` is `null`) has no `parsed`. Sorting is what the rules of a recipe do.
- The app doesn't hold anything back. A text without a sender (`from` is `null`) and a notification from Android itself (`app` is `"android"`) come as they are.
- Amounts and balances aren't numbers. They're **decimals written as text** (`"120.00"`, `"73000"`).
- A field holds only what the message says. What it doesn't say is `null`. Nothing is guessed.
- `eventId` stays the same when the same alert is sent again. **Use it to tell what you've already received** ([signing.md](signing.md) §2).
  `dedupeKey` is the same for one transaction that arrived twice, as a text and as an app notification.
- Things like the phone's name or the app's version aren't sent.

| Shape | What it is | Used now by |
|---|---|---|
| `transaction.v1` | Money that came in, money that went out, or a payment | Bank transactions |
| `message.v1` | One line of a conversation in a messenger | Nothing yet. It waits until we've seen on real phones which part of a notification holds the chat and the sender |
| `raw.v1` | The original text | Every recipe, and what the user picked by hand |

## For a recipe (`recipe/`)

- **It can't name where to send.** A field that isn't in the contract makes the file wrong. That way, even a recipe list in the wrong hands can't send anything to someone else's server.
- **One file holds one whole recipe.** That is so in this repository (`recipes/`), too.
  The list the app downloads holds these files as they are, one after another ([list.md](list.md) §2).
- **It's a description and has no code.** Its regular expressions use only the part of RE2 written down in [`recipe/reading.md`](recipe/reading.md) §5-1, and its groups are named by number.
  The schema catches only the common mistakes. The real check is the engine reading the expression: a recipe with a rule outside that part is skipped as a whole.
- For every number and every app it says **how we know it** (`basis`). Guesses don't go in.
- Every rule says **what it must not catch** (`reject`), and its **source and license**. Only the licenses on the list are accepted
  (Apache-2.0, MIT, BSD, ISC, 0BSD, CC0-1.0, Unlicense). Rules under the GPL or AGPL, or without a license, aren't.
  A rule written for this project is `CC0-1.0`, because the recipes are released under CC0 ([`recipes/README.md`](../recipes/README.md#license)).
  Another license is named only for a rule taken from another open-source project.
- A rule can't set the fields the engine fills in itself (`type`, `rule`, `ruleVersion`, `confidence`, `dedupeKey`, `extra`, `institution`).
  The name of the institution comes from the rows of the recipe (`institutions`, `sources`).
- **The steps for reading a text are in [`recipe/reading.md`](recipe/reading.md).** The app and the server parsers have to get the same result from the same text.
  Every recipe has its test texts next to it (`tests.json`, in the shape of [`recipe-tests/`](recipe-tests/)), and they're all made up.
- `filter` picks the texts a recipe needs. It isn't a limit of the app: the user can turn on more on the screen.
- `kinds` says which words of `filter` mean **money in** (`in`) and which mean **money out** (`out`). It can be left out.
  Only one screen of the app uses it, the one where you choose among the texts of a single sender: these words sort that sender's texts into money in, money out, one-time codes and other texts.
  **Reading a text never looks at it** ([`recipe/reading.md`](recipe/reading.md) §4). A word that isn't listed gets a line of its own, under the word itself.
- The examples only show the shape. The real recipes are in [`../recipes/`](../recipes/README.md), and that page says how to change them.

## For your own app (`brand/`)

- Your own app changes only the folder `brands/<name>/`. Its `id` has to match the name of the folder.
  To replace the app's words, colors or pictures, leave the files of main as they are and put yours in `app/src/<name>/res` (the source folder of your brand's build variant)
  under the same names. The build doesn't read `brands/<name>/res`. What the build makes itself (the app's name, its icon, the words on the screens) can't be replaced in that folder.
- Write a package name only for the editions you want to build (`direct`, `play`, or both). An edition without one isn't built.
  If you write both, they have to differ from each other, and both from those of the official app.
- You have to write a privacy policy of your own (the official app's says it is made by the PickyRelay project).
- If the policy is also on the web, put its address in `about.privacyUrl`. The "View on our website" button on the app's privacy policy screen opens it. Without one the button isn't shown.
  Write one address, or **one for each language**, with `default` and language names (`ko`, `pt-BR`) as in the app's `name`. The app opens the one for the language on the screen (`pt-BR`, then `pt`, then `default`).
  If the Google Play edition has a policy page of its own, put it in `about.privacyUrlPlay` in the same way. Without it, or with `null`, that edition opens `privacyUrl`, too.
  If a value is there but can't be used, the Google Play edition shows no button. It never leads to the policy of the other edition.
  For examples see `policy-page-per-language.json` and `policy-page-of-the-play-edition.json` in [`brand/examples/valid/`](brand/examples/valid/).
- If you have a guide on the web for people without a server (how to receive in a Google Sheet), put its address in `about.guideUrl`.
  The "Show me how" button opens it, under "No server?" on the screen that asks where to send. It's written like `privacyUrl`: one address, or one for each language.
  Without it, or with `null` or a value that can't be used, neither the button nor the words above it are shown. There is never a button that does nothing.
  For an example see `guide-page-per-language.json`.
- The fields there are now: the name, the package names, the icon, the addresses on the About screen (and the guide), where the recipe list comes from (`recipes.listUrl`) and the public keys that check it (`recipes.publicKeys`),
  and where contributed formats go (`give`).
- `give` holds the repository where contributions become issues (`repository`), the address of the relay (`relayUrl`), and the Client ID of the GitHub App that is used for posting with one's own GitHub name (`githubClientId`). See [contribution.md](contribution.md).
  Fill in the repository and the relay together, or leave both empty. An app without them doesn't offer contributing at all. Without the Client ID alone, only "Post without my name" is offered.
  Use a repository and a relay of your own. With the official app's values, contributions from your app would land in the official repository.
  An app without a list address or a public key downloads no list and uses the one inside it ([list.md](list.md) §3 and §6). Here, too, there is no field for where to send.
  Colors, recipes that are on from the start, settings that are fixed, screens to hide and **the words of your own privacy policy** will be **added** once we make another app for real.
  Since we only add, files written now will keep working. Until then the privacy policy inside the app is the official app's.

## Still open

- How to make `message.v1`. That waits until we've seen on real phones which part of a notification holds the chat and the sender. Until then the engines read only recipes whose `output` is `raw.v1` or `transaction.v1`.
- How to read `prefixTag` in `senderMatch` (knowing the sender by a signature in front of the text). For now the engines skip a recipe that has such a row ([recipe/reading.md](recipe/reading.md) §3).
- Whether a recipe file should carry its own defaults (texts or app notifications, the details or the original text). For now the app's screens decide.
- Whether to announce a new version separately for each place the app comes from (GitHub and F-Droid don't get it at the same time, [list.md](list.md) §7). The line that announces one is already in the list file ([list.md](list.md) §2-2).
- A way to put a password on the settings file ([settings.md](settings.md) §5).
- A screen for contributing texts, and which senders' numbers to accept in each country ([contribution.md](contribution.md) §2-1 and §8).
- The values of `confidence` (`high`, `low`): `high` if the rule was checked against a real message, `low` if it's a draft.
- The addresses in `brands/default/brand.json` are settled. They're built into the app, so they don't change once a version with them is out:
  the repository (`sourceUrl`, `issuesUrl`, `updatesUrl`), the address for questions (`about.email`), the four pages of the privacy policy (`about.privacyUrl`, `about.privacyUrlPlay`, one per language and edition),
  the two addresses of the guide (`about.guideUrl`), the recipe list and its public key (`recipes.listUrl`, `recipes.publicKeys`), and the relay with the Client ID of the project's bot (`give`).
  The guide's addresses lead on to the guide in this repository ([receivers/google-sheets](../receivers/google-sheets/README.en.md)). Where they lead can change; the addresses can't.
