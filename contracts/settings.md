# The settings file: what you take to a new phone (version 0)

**English** · [한국어](settings.ko.md)

This page describes the JSON file that **Export settings** in the app makes, and how **Import settings** reads it.
It should be all you need to look into such a file, to edit one by hand, or to make an app of your own.

- The shape is in [`settings/settings.schema.json`](settings/settings.schema.json), and there are examples in [`settings/examples/`](settings/examples/).
- This is version 0. It can change until 1.0 ([README](README.md)).
- **This file never goes anywhere by itself.** "Save as a file" opens the phone's own screen for choosing a place, and the app writes only there.
  Reading works the same way: the app reads the one file the user picked on the phone's file screen. It doesn't connect to the internet for any of this.
- **It isn't encrypted.** If the secret key is in it, the key is written there as it is (§4).

## 1. The shape

```json
{
  "type": "settings.v1",
  "made": "2026-12-30T14:12:00Z",
  "app": { "id": "io.github.pickyrelay.play", "version": "0.2.0", "edition": "play" },
  "options": { "keep": true, "keepDays": 7, "listAuto": true },
  "choices": {
    "texts": { "mode": "picked", "picked": ["12345"], "skipped": [] },
    "apps": { "mode": "picked", "picked": ["com.usbank.mobilebanking"], "skipped": [] }
  },
  "recipes": [
    {
      "id": "global.messenger.chat", "rows": null, "way": "apps",
      "senders": [],
      "apps": ["com.whatsapp"],
      "declined": { "senders": [], "apps": ["org.telegram.messenger"] },
      "details": true, "original": true, "once": true
    }
  ],
  "onlyTitles": { "com.whatsapp": ["Family"] },
  "onlyKinds": { "12345": ["in"] },
  "destination": { "url": "https://hooks.example.com/pickyrelay", "signed": true, "headers": ["Authorization"] },
  "secrets": { "key": "K7QF 2M4X 9RTD 7Q2F", "headers": { "Authorization": "Bearer made-up-token-1" } },
  "contributions": [ … ],
  "saved": { "notifications": [ … ], "history": [ … ] }
}
```

**Only `type` and `made` are always there.** The rest is what the user ticked on the screen (§2).
A part that isn't in the file **changes nothing** on the phone that reads it (§3).

| Field | Value |
|---|---|
| `type` | `settings.v1` |
| `made` | When the file was made, in UTC, to the second (`2026-12-30T14:12:00Z`) |
| `app` | The app that made it: its package name, version and edition (`direct` for the one you install from a file, `play` for the one from Google Play). It's there for people to read. The app that reads the file doesn't use it |
| `options` | Small settings that have no line of their own on the screen. They're always in the file: `keep` (save app notifications), `keepDays` (for how many days; `null` means until they're deleted), `listAuto` (update recipes automatically) |
| `choices` | What was picked by hand. `texts` is for texts (by sender) and `apps` for app notifications (by package name). `mode` is `off`, `picked` (only what is in `picked`) or `all` (everything but what is in `skipped`) |
| `recipes` | The recipes in use, in the order of the user's list |
| `onlyTitles` | For an app, the titles chosen under "Send only these notifications." With an empty list, nothing from that app goes out until titles are chosen (that's how a messenger recipe waits for you to choose chats) |
| `onlyKinds` | For a sender, the kinds chosen under "Send only these texts": `in` (money in), `out` (money out), `code` (one-time codes), `other` (other texts) and `word:` with a word after it (a word the recipe looks for in that sender's texts that means neither money in nor money out). Only texts of these kinds go out. A sender without a single kind isn't written: a sender that sends nothing is a sender that wasn't chosen |
| `destination` | Where to send. `url` is the address as it was entered, `signed` says whether requests are signed with a key, and `headers` has the **names** of the headers that are sent along |
| `secrets` | What is secret about it: `key` (the secret key, `null` if requests aren't signed) and `headers` (the value for each header name) |
| `contributions` | The formats the user contributed, newest first. Each comes with the secret (`secret`) that is needed to ask for its removal ([contribution.md](contribution.md) §6). A contributed text has its sender in `from`, and the same value in `app`, so that an earlier version that doesn't know `from` can still read the file (added 2027-01-02) |
| `saved` | What isn't a setting: `notifications` (saved app notifications) and `history`, both oldest first |

One recipe (`recipes[]`):

| Field | Value |
|---|---|
| `id` | The name tag of the recipe |
| `rows` | The rows (banks) that were chosen. `null` means all |
| `way` | `both` (texts and app notifications), `texts` or `apps` |
| `senders`, `apps` | The senders and apps this recipe may read |
| `declined` | The senders and apps the user said no to. The app doesn't ask about them again |
| `details`, `original` | Whether the sorted details are sent, and whether the original text is. They can't both be `false` |
| `once` | Whether a transaction that arrives twice, as a text and as an app notification, is sent only once |

A line of the history (`saved.history[]`) **never has the words of a text or notification.** It has who (`from`), when (`at`), which way (`via`: `text` or `app`),
and how it went (`result`: `sent` or `not_sent`, with `reason` saying why not). All times are milliseconds since 1970-01-01 (UTC).

## 2. The lines on the screen and the fields in the file

| Line on "Export settings" | Field in the file | At first |
|---|---|---|
| Chosen senders and apps | `choices` | In |
| Recipes | `recipes` | In |
| Send to | `destination` | In |
| Secret key | `secrets` | In |
| My contributions | `contributions` | In |
| Saved notifications and history | `saved` | **Left out**, unless the user ticks it |

- What the phone doesn't have gets no line (someone who uses no key sees no "Secret key" line).
- **The secret key belongs to the address.** Leaving out "Send to" leaves out the key, and ticking the key brings the address along. The values of headers go with "Secret key," too.
- `onlyTitles` has no line of its own. **It goes with whatever chose the app**: for an app read by a recipe it goes with `recipes`, for any other with `choices`.
  Otherwise "no chat chosen yet" could reach another phone without its recipe, and if the app was picked by hand there, nothing would go out for no visible reason.
- `onlyKinds` has no line of its own, either, and **goes with whatever chose the sender**: with `recipes` for a sender read by a recipe, with `choices` for one picked by hand.
  A sender that isn't written there sends what it was chosen for: every text if it was picked by hand, and the texts the recipe looks for if only a recipe reads it.
- `options` are always in the file. **Never in it**: whether sending is paused, the theme, the language, the permissions the phone gave, and what is still waiting to be sent.
- The app from Google Play has read texts since 0.2.0 (version code 3), so both editions write the same kind of file.
  In a file made by an older one (up to 0.1.1), `choices.texts` is always `off`, recipes have no `senders`, there is no `onlyKinds`, and the history has no texts.

## 3. How the app reads the file

It looks at these in order. If even one of them fails, **the whole file is turned away**. The app never corrects a wrong value and goes on.

1. **Its kind.** If `type` isn't `settings.v1`, it's not a settings file. For a higher number, such as `settings.v2`, the app says that the file was made by a newer version.
2. **Its shape and values.** On top of what the schema checks:
   - `destination.url` has to begin with `http://` or `https://` and be an address the phone can really connect to, without blanks or line breaks.
     A file with an `http://` address outside the home network is accepted, but the app doesn't send there. It says to change it to an `https://` address.
   - The names and values of headers have to be ones that HTTP can send (the same rule as in [signing.md](signing.md) §1).
   - `secrets` can only be there with `destination`, `secrets.key` only when `signed` is `true`, and `secrets.headers` only for names in `destination.headers`.
   - The `secret` of a contribution has to have the shape of [contribution.md](contribution.md) §6.
   - A file larger than 256 MB isn't read to the end.
3. **Fields it doesn't know are skipped.** Fields can be added within the same number.

The app first shows what it read, **with the address to send to in the largest letters.** Nothing on the phone changes until the user taps "Yes, I know this address."
The name in large letters is the place the phone would really connect to (for `https://familiar-name@somewhere-else/` it's `somewhere-else`).

After that tap:

- **What is in the file replaces what is on the phone. What isn't in it stays as it is.**
- `contributions` and `saved` don't replace anything. They're **added**, and the same thing only once: importing a file twice doesn't double them.
- **Recipes count only as far as the phone's own recipe list has them.** A recipe that isn't in the list is left out, and a number or app the recipe doesn't name isn't read, even if the file has it.
  So a file that someone changed can't use a recipe as a cover for reading another number's texts. (What was picked by hand, `choices`, is used as written. The screen shows how many there are.)
- **From `onlyKinds`, only the senders that are chosen on this phone stay.** If a sender is chosen neither by hand nor by a recipe after the import, its kinds are dropped.
  Otherwise, choosing that sender later would bring back kinds nobody had just picked. If the file has `choices`, the kinds already on the phone stay only for senders that the remaining recipes read, and the file's are put on top.
- **Both editions import in the same way.** Only the older app from Google Play, which didn't read texts (up to 0.1.1), left the senders out: it turned `choices.texts` off, skipped `onlyKinds`, and used recipes for app notifications only.
  For a recipe that had read only texts, it asked which apps to read (nothing started by itself). It also skipped the texts in the history, and the screen said how many senders were left out.
- **A file without the key** (`signed` is `true` but `secrets.key` is missing, or a header has no value): the address is taken over, but **nothing is sent until the key is entered again.**
  After "Yes, I know this address" the app goes straight to the key field on the "Send to" screen. It never sends unsigned in the meantime.
- An address from a file counts as a new server: what was waiting goes there, and the count of failures starts over.
- Whether sending is paused stays as it is on this phone.

## 4. What to be careful about

- **Anyone who has a file with `secrets` in it can send as if they were your phone.** The screen says so, too. If you moved the file by messenger or email, delete it there afterwards.
- If you use an address with a user name and password in it (`https://name:password@…`), they're **part of the address, so they're in `destination.url`.** Leaving out "Secret key" doesn't remove them.
- Whoever has the `secret` of a contribution can ask for that contribution to be removed.
- `saved.notifications` has **words other people wrote** in it. That's why it's left out at first.
- If you use a settings file from a stranger, your texts and notifications go to that person's server. That's why "Import settings" shows the address in large letters and asks once more.

## 5. Still open

- A way to put a password on the file. There is none now: the user chooses what goes in, and the screen says what that is.
