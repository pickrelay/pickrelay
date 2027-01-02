# The recipe list: the file, the maintainer's signature, and how the app gets it (version 0)

**English** · [한국어](list.ko.md)

All the recipes the app uses are in **one list file**. One comes inside the app, and a new one is downloaded once a day.
This page should be all you need to make an app of your own, to keep a copy of the list somewhere else (a mirror), or to check what the app downloads.

- The shape of a single recipe is in [`recipe/`](recipe/), and how it is read is in [`recipe/reading.md`](recipe/reading.md).
- The shape of the list is in [`list/list.schema.json`](list/list.schema.json), and the test values for the signature are in [`list/signature-vectors.json`](list/signature-vectors.json).
- This is version 0. It can change until 1.0 ([README](README.md)).

## 1. It's in three places

| Where | What | Who changes it |
|---|---|---|
| `recipes/` in this repository | **The source.** A folder for each recipe (`recipe.json` and `tests.json`), and `list.json` with their order | Anyone can propose a change (a pull request); the maintainer accepts it |
| Inside the app | A list made from the source when the app was built. With it the app works without internet, and also when downloading is turned off | Whoever builds the app |
| The download address | A list signed with the maintainer's key | The maintainer only |

Of the lists it has, the app uses the one with the highest `version`.

The recipes' test texts (`tests.json`) are run by the tests of this repository. The command that signs the list runs them first and doesn't sign if even one fails (§5).
The test texts aren't in the list. The phone doesn't test a downloaded list again. It only checks the maintainer's signature.

## 2. The list file

```json
{
  "schema": 1,
  "version": 12,
  "published": "2026-12-22",
  "recipes": [ { "schema": 1, "id": "global.messenger.chat", … }, … ]
}
```

- `recipes` holds the recipes **whole**, one after another. The screen shows them in this order.
- `version` goes up by 1 each time a list is published. The app **doesn't take a list whose number isn't higher than the one it has**,
  so nobody can take it back by handing it an old list.
- `schema` and `version` are integers written in digits alone (`12`, but not `"12"` or `12.0`; up to 2147483647). A file where they aren't is not a list.
- `published` is the day the maintainer checked this list. The screen shows it when a recipe wants to read more than before.
- The app ignores fields it doesn't know. Fields can be added.
- **A recipe the app can't read is skipped, and only that one**: an unknown `schema`, an unknown value, a regular expression that can't be read.
  If a recipe in use is in the new list but in a shape the app can't read, it goes on with the one it read before.
  If it isn't in the new list at all, the recipe is gone: phones that used it no longer do,
  and the numbers and apps it brought along are no longer read. What the user picked by hand stays.
- The same `id` can be there once for each `schema` number. The app uses the highest one it knows.
  This way, if the shape of a recipe has to change, older apps don't lose the recipe they use.

### 2-1. How far contributions have come (`contributions`)

This file also says how far each contributed format has come. As long as there is no contribution, the field isn't there.
(The recipe for US banks in this example is made up. There is none yet.)

```json
"contributions": {
  "128": { "state": "added", "recipe": "us.bank.transactions", "app": "com.usbank.mobilebanking" },
  "131": { "state": "making" },
  "140": { "state": "known", "recipe": "us.bank.transactions", "from": "12345" },
  "152": { "state": "removed" }
}
```

- The names are the **numbers of the GitHub issues** the contributions became (the repository is `give.repository` in `brand.json`). A number that isn't there is still waiting for review.
- `state` is `making` (a rule is being made), `added` (it's in a recipe of this list), `known` (a recipe already reads this format, so it counts as a confirmation) or `removed` (removed because the person who posted it asked).
- `recipe` is the `id` of the recipe the format went into. `added` always has one.
- `app` (a package name) or `from` (a sender) says which row of the recipe the contribution became. There's only ever one of the two.
  When a recipe wants to read more, this is how the screen knows to say "From a format you contributed." or "Confirmed by 3 separate contributions."
- The phone looks up **only the numbers it posted itself** ("My contributions"). The list doesn't say who posted what.
- The app skips a line with a `state` it doesn't know, and shows that contribution as waiting for review. States can be added.
- The source is `contributions` in `recipes/list.json`. The maintainer edits it by hand after looking at the issues, and the tool that makes the list copies it in order of number
  ([`../recipes/README.md`](../recipes/README.md)).

### 2-2. New versions (`releases`)

This file also says when a new version of the app is out. As long as there's nothing to announce, the field isn't there.

```json
"releases": {
  "io.github.pickyrelay": {
    "version": "1.1.0",
    "code": 2,
    "notes": { "en": "Retries sooner when your server doesn’t answer." }
  }
}
```

- The name is **the app's package name** (application ID). An app looks **only at the line with its own name**. Another app that shares this list and has no line says nothing.
- `code` is the version code (`versionCode` in Android). The app says there's a new version **only when this number is higher than its own**, on its "About" and settings screens.
  `version` is the version name for people, shown as it is: up to 32 digits, letters, `.`, `+` and `-`.
- `notes` says **in one line** what changed, for each language (up to 200 characters, no line break). It can be left out. The app shows the line in its own language, or else the English one.
- **The address to get it from is not here.** The app only tells people. Tapping "Get it on GitHub" opens **an address written in the app itself** (`about.updatesUrl` in `brand.json`;
  for an app installed from F-Droid, its page there) in the browser. If the list could set the address, a list in the wrong hands could lead people to a fake app.
  The app reads only `version`, `code` and `notes` from this line and looks at nothing else. The tool that makes the list doesn't accept a source with other fields.
- The app never downloads or installs anything by itself, and it shows no notification about this.
- The edition on Google Play doesn't read this field, because Google Play tells people itself. So its name isn't written here.
- A line that can't be read (no version code, or one that isn't a number) is skipped on its own. That app then doesn't know about the new version.
- The source is `releases` in `recipes/list.json`. The maintainer fills it in **once the new version can really be downloaded**, and then publishes the list
  ([`../recipes/README.md`](../recipes/README.md)). Any earlier, and people would hear of a version they can't get.

### 2-3. An example for each country (`examples`)

This file also holds the **example** the app shows before it has read anything. The example follows the country of the phone.
It's here so that adding a country or changing an example doesn't take a new version of the app. As long as there's no example, the field isn't there.

```json
"examples": {
  "US": {
    "sample": "You received $120.00",
    "sender": "12345",
    "alert": {
      "source": "push",
      "app": "com.usbank.mobilebanking",
      "label": "U.S. Bank",
      "title": "You received a Zelle® payment",
      "text": "Jane Doe sent you $120.00. Memo: Order 1042"
    }
  },
  "GB": {
    "alert": {
      "source": "push",
      "app": "com.example.bank",
      "label": "Example Bank",
      "text": "Alex Morgan sent you £25.00",
      "sorted": { "direction": "in", "amount": "£25.00", "counterparty": "Alex Morgan", "institution": "Example Bank" }
    }
  }
}
```

(The one for `GB` is made up, to show `sorted`. The real examples are in `recipes/<country>/example.json`.)

- The name is a **country** (two capital letters of ISO 3166-1, like `country` in a recipe). The app looks **only at the line for the phone's country**: the country of the SIM card, or without one, of the phone's region setting.
  If there's no line for it, the app shows an example of its own that belongs to no country. Those words are part of the app.
- There are three fields, and at least one of them has to be there.
  - `sample`: the few words in the blue band on the first screen. They show what it looks like in that country when an alert says that money came in. One line, up to 40 characters.
  - `sender`: the sample number in the field where you type in a sender. It shows the **shape** of the numbers that alerts come from in that country. Without it the field has no sample.
  - `alert`: one made-up alert. It's shown under "What will be sent," and **"Send a test" sends this very alert**, with `"test": true`, and only to the server the user entered.
- The fields of `alert`:
  - `source`: `sms` (a text) or `push` (an app notification), the same word as `raw.source` in what goes to the server.
  - For a text, `from` (the sender, written as in a recipe). For an app notification, `app` (the package name) and `label` (the app's name for the screen), and `title` (the title of the notification) if it has one.
  - `text`: what the alert says. One line, up to 300 characters.
  - `sorted`: only when that country has a recipe that sorts this alert into an amount and a name. These are the values the screen shows then.
    `direction` (`in` or `out`) and `amount` (exactly as the screen should show it) have to be there. `counterparty` (the other side) and `institution` (the bank's name) can be left out.
    Without this field the screen shows the alert going out as the original text. "Send a test" sends the original text either way.
- **Every example is made up.** No text or notification that anyone really received goes in: no real names, amounts or account numbers.
  Facts about the country, such as the name of an app or the wording of an alert, are only those checked on the company's own pages and on Google Play.
- An example is written once, in the language of its country. It doesn't follow the phone's language. Only the words of the screens do.
  The one for South Korea (`KR`) is the exception: it's used only when the screen is in Korean. On a phone in South Korea whose screen is in another language, the app shows the example for the United States (`US`).
- A line that can't be read (an unknown `source`, a missing field) is skipped for that country alone, which then counts as a country without an example.
- The app reads only these fields. **An example can't decide what is read or where anything goes.** It's only words on a screen, and the one made-up alert that goes out as a test.
- The source is `recipes/<country>/example.json`, with the country in two lower-case letters (`recipes/us/example.json`). Once the name of its folder is in `examples` of `recipes/list.json`,
  the tool that makes the list copies it in order of country ([`../recipes/README.md`](../recipes/README.md)).

## 3. The file that is downloaded: the list, wrapped and signed

```json
{"schema":1,"list":"eyJzY2hlbWEiOjEsInZlcnNpb24iOjMs…","signatures":["MEUCIQD…"]}
```

| Field | Value |
|---|---|
| `schema` | `1`. Any other value is turned away |
| `list` | The bytes of the list file in standard Base64 (RFC 4648 §4, padded with `=`, no line breaks) |
| `signatures` | The signatures: at least one, up to 8 (the app looks at the first 8 only). Each is an ECDSA signature in DER, written in standard Base64 |

Why it's a single file: if the list and its signature were downloaded separately, the list could change in between, and it would take two connections.
The file is never larger than 2 MiB. If it is, the app doesn't take it.

### How it is checked

1. Decode `list` from Base64. That gives the bytes of the list.
2. **The bytes to check** are the line `pickyrelay-recipes/1` (20 characters and one line break, U+000A, 21 bytes in all) followed by the bytes of the list.
   The line is there so that no other kind of file signed with the same key can be passed off as a list.
3. If at least one of the `signatures` passes an **ECDSA P-256 with SHA-256** check with one of the public keys in the app, the list is accepted.
   If not, **the whole file is thrown away and the app keeps the list it has.** It never takes just a part.
4. Only then is the decoded list read (§2).

- A public key is an X.509 SubjectPublicKeyInfo (DER) in standard Base64, on one line. It isn't a secret. It's in `recipes.publicKeys` of `brands/<name>/brand.json`
  and becomes part of the app when the app is built. Keys other than P-256 aren't used.
- An app without a public key doesn't take any downloaded list (it uses only the one inside it).
- **When the key changes**, lists carry signatures by both the old and the new key for a while. Older apps check with the old one and newer apps with the new one.
- Why not Ed25519: Android has it only since version 13, and the app runs on 8 and later.

[`list/signature-vectors.json`](list/signature-vectors.json) has files that have to be accepted and files that must not be
(another key, a list changed after signing, a signature made without the first line, no signature, a list that isn't wrapped, and more). The tests of this repository and of the app look at the same values.
The key in that file was used only to make those values, and its private half is gone.

## 4. Why the maintainer signs it

The list decides **what the app reads**. Even if someone breaks into the account of the place that serves it (GitHub Pages or a mirror), or swaps the file on its way,
they can't make a list the app accepts without the maintainer's private key. It keeps the right to put things into the repository apart from the right to publish the list.

There are things a key can't protect. So there's more:

- A recipe has **no field for where to send.** No list can make the app send to anywhere but the server the user set.
- **A change that reads more isn't turned on by itself.** The user allows each addition on the screen.
- A recipe is a description. It isn't code.

## 5. The private key, and publishing the list (the maintainer)

- The private key is **neither in the repository nor on GitHub.** It's a password-protected key file on the maintainer's computer (outside the repository, in a folder that isn't synced or backed up anywhere by itself),
  with identical copies on two USB sticks kept in different places.
  GitHub never signs anything by itself. Each time the list changes, the maintainer runs one command.
- `tools/new-recipe-key.sh <folder for the key>` makes a key. It asks for a password, writes the locked key file into that folder and shows the public key as one line.
  The unlocked key is never written to any file.
- `tools/sign-recipe-list.sh <key file>` signs the list. It runs the tests of the recipes, makes the list from the source, asks for the password of the key file, signs,
  checks the result with the public key that is in the app, and then writes the file to be downloaded. The steps are in [`../recipes/README.md`](../recipes/README.md).
  The tests are those of all three engines: the app, and the server parsers ([`../parsers/`](../parsers/README.md)) in JavaScript and Python. If the copy of the list inside the parsers differs from the source, it doesn't sign, either.
- The download address is `recipes.listUrl` in `brand.json`. It has the `schema` number of the list in it (`…/v1/list.json`).
  A list in a new shape gets a new address, and the old one stays for older apps.
  The project's list is at `recipes/v1/list.json` on its GitHub Pages site. Once the signed file is committed as `site/static/recipes/v1/list.json`,
  the workflow that publishes the site serves it unchanged ([`../site/README.md`](../site/README.md), in Korean).
- The signed file can be copied anywhere (a mirror). Wherever it comes from, it's checked in the same way.

## 6. When the app downloads it

- Once a day, when there is internet. The first time it's soon after the app was first opened, and after that Android picks a moment about once a day.
  If the user turns off "Update recipes automatically" in the settings, nothing is downloaded. An app without a list address or a public key never tries.
- Nothing is sent along (a single `GET`: no cookie, no phone name, no app version). Whoever serves the file sees the phone's IP address, and the privacy policy in the app says so.
- It's downloaded over `https://` only, and redirects to another address aren't followed.
- "Where this app connects" in the app counts the downloads, in the line for the recipe list.

## 7. To look at again

- The states of contributions (§2-1), new versions (§2-2) and the examples for each country (§2-3) have been added.
- There is one example for each country. If banks or apps within a country ever need examples of their own, a field will be added for that.
- There is one line for new versions for each package name. GitHub and F-Droid have the same package name, but F-Droid gets a version a few days later.
  In between, people who installed from F-Droid tap "Get it on F-Droid" and find no new version. Whether each place needs a line of its own will be looked at when the app goes to F-Droid.
- If there are thousands of contributions, the file grows large. Then we'll need a rule for dropping old lines.
- If the list itself grows large (hundreds of recipes), splitting it by country is an option. That would take a new `schema` number and an address of its own.
