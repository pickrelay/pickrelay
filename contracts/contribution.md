# Contributing a format: what leaves the phone, the relay, the issue (version 0)

**English** · [한국어](contribution.ko.md)

When someone contributes the **format** of a text or notification from the app, the masked words become a **public issue** on GitHub.
This page says what leaves the phone then, what the receiving end (the relay) turns away, and what the issue looks like.
It should be all you need to run a relay yourself, to make an app of your own, or to check what the app sends.

- The shape of what is sent is in [`contribution/contribution.schema.json`](contribution/contribution.schema.json), and the test values are in [`contribution/vectors.json`](contribution/vectors.json).
- The app (`app/…/give/`) and the relay ([`../relay/`](../relay/README.md), in Korean) both follow this page, and both are tested with the same values.
- This is version 0. It can change until 1.0 ([README](README.md)).
- This path is **only for contributing a format**. The texts and notifications a user chose go to that user's own server and never come this way.

## 1. What leaves the phone

```json
{
  "type": "contribution.v1",
  "via": "push",
  "app": "com.usbank.mobilebanking",
  "label": "U.S. Bank",
  "country": "US",
  "language": "en-US",
  "samples": [ { "title": "You received a Zelle® payment", "text": "○○○ sent you $583.17. Memo: ○○○ 4821" } ],
  "removal": "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08"
}
```

| Field | Value |
|---|---|
| `type` | `contribution.v1` |
| `via` | `push` (an app notification) or `sms` (a text) |
| `app`, `label` | For an app notification only: the app's package name, and its name as the phone shows it |
| `from` | For a text only: the sender, and only if it can't be a person's number (§2-1) |
| `country`, `language` | The country the format is used in (`US`) and the language of the words (`en-US`, `ko`) |
| `samples` | The masked words, 1 to 10 of them (the app sends 1). `title` is the title of the notification (`null` if it has none), `text` is what it says |
| `removal` | The removal mark (§6) |

**That is all of it.** There's no phone name, no app version, no time of arrival and nothing that points to the user. If there is even one field that isn't in this contract, it is turned away.
The words were masked on the phone: every number was replaced by another one with as many digits and the same shape, and the words the user hid are `○○○`.
Before posting, the user sees exactly what will go out. There's no way around that preview.

**For a text (`via: sms`), the words are only ever ones the user pasted** (since 0.3.0; the app up to 0.2.0 sends app notifications only this way).
What the app reads with the text permission goes to the user's own server and is never used here, and the screen for pasting doesn't fill it in either.
The same goes for the sender: unless a recipe already names it, and so has made it public, only what the user typed is posted.
Google Play allows what an app gets through that permission to be used only for the core feature it was approved for. Forks keep to this, too.

## 2. The rules

The app checks them before it sends, the relay after it receives, in this order. The name of the first rule that fails is in the answer (§4).

| Order | Name | It fails when |
|---|---|---|
| 1 | `shape` | It isn't a JSON object |
| 2 | `unknown-field` | There is a field that isn't in the table above |
| 3 | `type` | It isn't `contribution.v1` |
| 4 | `via` | It's neither `push` nor `sms` |
| 5 | `country` | It isn't two capital letters |
| 6 | `language` | It isn't a language tag such as `ko` or `en-US` |
| 7 | `app` | (Notification) It isn't a package name, or is longer than 150 characters. (Text) The field is there |
| 8 | `label` | (Notification) It's empty, longer than 60 characters, has a line break or a backtick (`` ` ``), or has a space at either end. (Text) The field is there |
| 9 | `from` | (Text) It doesn't fit §2-1. (Notification) The field is there |
| 10 | `samples` | It isn't a list of 1 to 10, or a sample has a field other than `title` and `text` |
| 11 | `title` | It's empty, longer than 200 characters, or has a line break; or a text has one |
| 12 | `text` | It's missing, empty, longer than 2000 characters, or has a control character other than a line break (U+000A) |
| 13 | `removal` | It isn't 64 hex digits in lower case |
| 14 | `link` | There is a link in the app's name, a title or a text |
| 15 | `mail` | There is an email address in any of them |

- For a text the order is 9, 7, 8: the sender comes first.
- **Lengths are counted in characters** (Unicode code points). An emoji is one.
- Titles, texts and the app's name can't have control characters (U+0000 to U+001F, U+007F, U+0085), line or paragraph separators (U+2028, U+2029), or half of a UTF-16 pair.
  A line break in a text is always a single U+000A.
- **A link** is anything with `://` or `www.` in it (upper or lower case), or letters or digits followed by a period, two or more letters and a `/` (`bit.ly/AbCd`).
  A short link can lead to one person's parcel or bill, so links are turned away as a whole.
- **An email address** is a word (split at blanks and line breaks) that has something before an `@`, and after it a period with at least one character on either side.
- The app **always masks links and email addresses, and the user can't undo it**. If one of them reaches the relay, the words weren't masked by the app.
- One request can't be larger than **16 KiB (16384 bytes)**. If it is, the relay stops reading and turns it away.

### 2-1. Who a text came from

The issue is public, so **nothing that could be a person's number is accepted.** Only these three are.

| Accepted | Shape |
|---|---|
| A sender name with letters in it | 2 to 15 characters, beginning and ending with a letter or digit. Between them there can also be a blank and `.` `_` `&` `-`. It needs at least one letter |
| A short number | 3 to 6 digits |
| A number a country gives only to businesses | South Korea (`KR`): 8 digits beginning with `15`, `16` or `18` |

Shops that send from an ordinary phone number, and 8-digit numbers of other countries, can't be told from a person's number, so for now they aren't accepted.
Rules for more countries will be **added** to the table. Since we only add, apps that are already out need no change.

## 3. The issue it turns into

The title is `모양 기부 · Format: <app name> (<package name>) · <country>`, and for a text `모양 기부 · Format: <sender> · <country>`.

The body, with U+000A for every line break and one more after the last line:

````markdown
<!-- pickyrelay:contribution.v1 -->
- 종류 · Kind: 앱 알림 · app notification
- 앱 · App: `com.usbank.mobilebanking`
- 앱 이름 · App name: `U.S. Bank`
- 나라 · Country: `US`
- 언어 · Language: `en-US`

### 예시 1 · Sample 1

제목 · Title

```
You received a Zelle® payment
```

내용 · Text

```
○○○ sent you $583.17. Memo: ○○○ 4821
```

---

- 숫자는 다른 숫자로 바꾼 것이고, ○○○는 가린 낱말입니다. · Digits were replaced, and ○○○ stands for hidden words.
- 올린 길 · Posted: 이름 없이 · without a name
- 지움 표식 · Removal mark: `9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08`
````

- Each label is in Korean and in English. **The labels are part of the format**: they're the same for every country and language, and they don't change.
- **The first line is always** `<!-- pickyrelay:contribution.v1 -->`, and **the last one is always** the removal mark. The tools and the relay know a contribution by these two lines.
- For a text, two lines take the place of lines two to four: `- 종류 · Kind: 문자 · text message` and ``- 보낸 번호 · Sender: `12345` ``. There's no title.
- A sample whose title is `null` has no "Title" part.
- The contributed words are **only ever inside a code block**. Its fence (the backticks) is one longer than the longest run of backticks in the words, and at least three.
  So whatever the words say, they're never read as a link, a mention (@) or HTML.
- When it was posted with someone's own GitHub name, only the "Posted" line differs: `내 GitHub 이름으로 · with a GitHub name`.

## 4. The relay: "Post without my name"

So that people without a GitHub account can contribute, a small program takes the masked words and opens the issue for them **in the name of the project's bot**.
The maintainer runs the one for the official app on Cloudflare's free serverless plan. All of its code is in [`../relay/`](../relay/README.md).

| Request | Body | Answer |
|---|---|---|
| `POST <address>/v1/contributions` | The JSON of §1 | `201` `{"issue": 128, "url": "https://github.com/<repository>/issues/128"}` |
| `POST <address>/v1/removals` | `{"issue": 128, "secret": "…"}` (§6) | `200` `{"asked": true}` |

`<address>` is `give.relayUrl` in `brand.json` ([brand/](brand/)). The request needs `Content-Type: application/json`.

| Answer | Meaning |
|---|---|
| `400` `{"error":"invalid","problem":"link"}` | It broke a rule of §2. `problem` is the name of the rule |
| `400` `{"error":"not-json"}`, `415` `{"error":"not-json"}` | It can't be read as JSON; `Content-Type` isn't JSON |
| `404` `{"error":"not-found"}` | There's no such address. (When asking for removal) There's no issue with that number, or the mark doesn't fit |
| `410` `{"error":"gone"}` | (When asking for removal) The maintainer has already deleted that issue |
| `413` `{"error":"too-long"}` | It's larger than 16 KiB |
| `429` `{"error":"busy"}` | More came within the hour than the relay takes. `Retry-After` comes with it |
| `503` `{"error":"busy"}` | GitHub isn't answering, or has blocked the bot for a while |
| `503` `{"error":"not-set-up"}` | The relay has no repository or no key for the bot yet |
| `500` `{"error":"failed"}` | Anything else. The answer doesn't say what went wrong |

The app uses nothing but the `issue` number of a `201`. It makes the address of the issue itself, from `give.repository` in `brand.json`, and never opens the address in the answer.

### What the relay doesn't do

- **It stores nothing.** There's no database and no file. What came with a request is gone once the answer is sent.
- **It writes nothing down.** No line of the program logs anything, and access logs are turned off when it's deployed ([`../relay/wrangler.toml`](../relay/wrangler.toml)).
- **It tells GitHub nothing about the phone.** It reads neither the phone's internet address nor the headers of the request.
- The company that runs the program (Cloudflare) does see the phone's internet (IP) address while it handles the connection. The relay can't prevent that, so the privacy policy in the app says it.

### Keeping out junk

The relay stores nothing, so it doesn't count how often a phone posts. (It would have to keep internet addresses to do that.) It has three other things:

- The limit on size (16 KiB) and the checks of §2.
- **A limit for each hour**: 30 for everyone together (`HOURLY_CAP` in the relay). It asks GitHub for the latest issues it opened and counts them.
- The maintainer deletes junk that gets through.

The bot (a GitHub App) has one permission in that repository: **writing issues**. It can't change code, and it can't delete an issue for good.
The issues it opens get the labels `contribution` and `anonymous`.

## 5. "Post with my GitHub name"

This goes around the relay: the app talks to GitHub directly. The app offers it only when `brand.json` has a `give.githubClientId`.

1. The app sends that Client ID to `POST https://github.com/login/device/code` and gets a **code** (such as `WDJB-MJHT`).
2. The user copies the code, opens `https://github.com/login/device` in a browser and allows it with their own account.
   The app opens only the address it has written down itself, never one that came in an answer.
3. The app asks `POST https://github.com/login/oauth/access_token` at the interval GitHub gave it, and gets a **token** once the user has allowed it.
4. With that token the app sends the title and the body of §3 to `POST https://api.github.com/repos/<repository>/issues`.

- The token is only in the phone's memory, and it's **thrown away as soon as the post is done (or has failed)**. It isn't stored anywhere.
  On GitHub's side it stops working by itself after 8 hours.
- No secret is used. The Client ID isn't one (it's in the app).
- Issues posted this way have no labels, because only people who can write to the repository can set them.
  A workflow of the repository ([`../.github/workflows/label-contributions.yml`](../.github/workflows/label-contributions.yml)) looks at the first line of the body and adds the `contribution` label.
- On this path GitHub sees the phone's internet address and the account.

## 6. Asking for its removal

The issue is public. So that the person who posted it can say "please remove it" later, there is **a value only they know**.

- For every contribution the app makes a new **removal secret**: 32 random bytes written in URL-safe Base64, 43 characters without `=`. It stays on the phone.
- What leaves the phone is its **removal mark**: the SHA-256 of the removal secret (UTF-8) in lower-case hex, 64 characters. It's written in the last line of the issue.
  Nobody can work out the secret from the mark. And since it's different for every contribution, nobody can tell which ones came from the same phone.
- "Ask to remove it" in "My contributions" sends the number of the issue and the removal secret to `POST <address>/v1/removals`.
- The relay checks that the issue is a contribution (its first line), and that the mark in the last line is the SHA-256 of the secret. If so, it
  (1) adds the label `remove-requested`, (2) replaces the title and the body with a note that removal was asked for, and (3) closes the issue.
  If not, it answers `404`, just as for an issue that doesn't exist, so there's nothing to learn by guessing.
- If the maintainer has already deleted the issue, the answer is `410` whatever the secret is. Anyone can see on GitHub that it's gone. The app then shows the contribution as "Removed."
- **The maintainer deletes the issue for good.** On GitHub only a person can delete an issue, and the bot doesn't have the permission.
  Until then, the words from before are still in the issue's edit history. Copies that someone made earlier can remain, too, which is why the screen says so before posting.
- After that, `removed` in the recipe list's contribution states (§7) tells the phone.

## 7. How far it has come

How far a contribution has come (waiting for review, rule in progress, added to a recipe) travels **in the recipe list file** ([list.md](list.md) §2-1).
The phone looks up the numbers of its own issues in that list. So it never has to ask anyone about its progress, and the list alone doesn't show who contributed.

## 8. To look at again

- The app now has a screen for contributing texts (2027-01-02). The table of countries in §2-1 still lists only South Korea. It grows as we learn the business numbers of other countries.
- The limit for each hour (30) will change with experience.
- A contribution someone wrote by hand with the issue form on the web has no removal mark. Whoever posted it can edit or close it on GitHub.
- If there are thousands of contributions, the list file grows large. Then we'll need a rule for dropping old ones.
