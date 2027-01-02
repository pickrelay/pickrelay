# Contributing

**English** · [한국어](CONTRIBUTING.ko.md)

PickyRelay is an open-source app that anyone can help with. You don't need to write code to help.
This page says what to send and how. Write in English or Korean.

## Ways to help

### Tell us what a message looks like — no code needed

To read the amount and the name in a bank's or a card company's message, the app has to know what that message looks like. Telling us is the biggest help.

- **In the app**: tap “Contribute this format”. The app changes the digits, hides anything that looks like a name, and shows you everything that will go public before it posts. You don't need a GitHub account.
- **On GitHub**: open a [new issue](https://github.com/pickyrelay/pickyrelay/issues/new/choose) with one of three forms.
  - [**Format wanted**](https://github.com/pickyrelay/pickyrelay/issues/new?template=1-format-wanted.yml): ask for a bank, card or app to be read
  - [**Contribute a format**](https://github.com/pickyrelay/pickyrelay/issues/new?template=2-format-contribution.yml): post a masked sample by hand
  - [**A rule broke**](https://github.com/pickyrelay/pickyrelay/issues/new?template=3-rule-broken.yml): a message that used to be read no longer is, or is read wrongly

The [status table](recipes/STATUS.md) shows which banks and apps are read, and how far.

### Fix or add a recipe

A recipe is a file that says which senders and apps to read, and how. It is a description, not code: if you can write a regular expression, you can change one.
The steps are in [recipes/README.md](recipes/README.md#to-fix-or-add-a-recipe). [How decisions are made](GOVERNANCE.md) says how a recipe proposal is accepted.

### Change the code

- Send small fixes straight away as a pull request.
- For a new feature, or a change to a screen or its words, **open an issue first**. The screens and their words are already settled ([the screens](docs/화면-설계.md) and [their words](docs/화면-글.md), in Korean), and some things are not accepted at all (see below). We would rather you didn't spend time on something we can't take.
- If you are building a server that receives the messages, what you need (the payload, the signature, the parsers) is in [contracts/](contracts/README.md) and [parsers/](parsers/README.md).

### Translate these pages

English is the main language of this repository. A translation is a file next to the English one with the code of its language in the name: `README.md` is English and `README.ko.md` is Korean.

- **Open an issue first**, so that someone who reads the language can look at the translation too.
- Keep the same headings, in the same order, and add the new language to the line at the top of every version of the page.
- Don't translate the examples. Use banks and messages of the country the page is for, made up as described below.
- `node --test` in `tools/docs` tells you about a part that is missing and a link that leads nowhere.

## Before you send

- **Never include a real message.** Not in tests, examples, issues or pull requests: no real text or notification, no real server address, no real key. Make up text of the same shape, including names, amounts and account numbers. What you post is public, and copies may remain after it is deleted.
- **Run the checks.** Running the ones for what you changed is enough. GitHub runs all of them again on your pull request ([checks.yml](.github/workflows/checks.yml)).
  - App (JDK 17 and the Android SDK): `./gradlew testDirectDefaultDebugUnitTest testPlayDefaultDebugUnitTest :contracts:test :build-logic:test`
  - JavaScript (Node.js 20 or newer): `node --test` in `parsers/js`, `receivers/google-sheets`, `relay`, `tools/status-table`, `tools/release`, `tools/docs` and `site`
  - Python (3.9 or newer): `python3 -m unittest discover -s tests` in `parsers/python`
  - The homepage (`www/`): as [www/README.md](www/README.md) says (in Korean)
- **Until one of your pull requests has been merged here, the checks don't start by themselves.** The maintainer has to approve the run (a GitHub setting).
- **If you add a library or change its version**, the list of fingerprints of downloaded files has to be made again. §6 of [the development notes](docs/이어서-개발하기.md) says how (in Korean).

## License

By sending a pull request you agree to release what you send under the same terms as this repository. There is nothing to sign.

- Everything inside `recipes/`: [CC0 1.0](recipes/README.md#license). Anyone may use it with no conditions.
- Everything else: [Apache-2.0](LICENSE)

When you bring in code from elsewhere, take it only from projects under a license such as MIT, Apache or BSD, and say where it came from and under which license ([NOTICE](NOTICE) and `third_party/`).
Don't bring in code from a project under the GPL or AGPL, or from one with no license. Use only facts from it, such as a sender's number or the shape of a message.

## What we don't accept

These are things this app has decided not to do. Pull requests that do them are not accepted. If you think one of them should change, open an issue. The maintainer decides ([How decisions are made](GOVERNANCE.md)).

- Using the accessibility permission (AccessibilityService) or the contacts permission
- Anything that sends out of the phone what the user did not choose: sign-in, ads, usage statistics, crash reports. Google Sign-In, Firebase and the Play services libraries stay out too.
- The app deciding for the user what may be sent: a new “always leave out” list, or a rule that can't be turned off. This app sends from your own phone to your own server.
- Nagging screens: a notification that always says “sending”, regular check-ups, a lock check
- A recipe that names where to send
- A line in the build that reads the app signing key or its password

## After you send

The maintainer reads it and answers. There is one maintainer for now, so it may take a few days.
[How decisions are made](GOVERNANCE.md) says what is accepted and how.

## Other things

- **Security problems**: don't open an issue. Report them the way [SECURITY.md](SECURITY.md) says.
- **Questions**: open an [issue](https://github.com/pickyrelay/pickyrelay/issues). If no form fits, use a blank one.
- **Your own app (a fork)**: what you can rely on is in [contracts/](contracts/README.md). If the engine needs a change, send it here as a pull request instead of changing it in your fork. That keeps your fork from drifting away.
