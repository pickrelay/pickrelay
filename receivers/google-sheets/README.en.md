# Receive in a Google Sheet

[한국어](README.md)

You don't need a server. Paste the code in this folder ([`Code.gs`](Code.gs)) into a Google Sheet once and you get an address.
Put that address under "Send to" in the PickyRelay app, and each text or app notification you chose is written to the sheet as one row.

> **Checked on a real Google Sheet (2026-12-28) — with Google's screens in Korean.** A new sheet was set up by the steps below, and both
> examples sent from a computer and what the app on a real phone sent were written to it. What was seen and what is left is in
> [the Korean guide](README.md#실제-시트에서-확인한-것). **A deployment with a key (`KEY`) has not been tried yet.**
>
> **The English names below were not checked on a real sheet.** The menu names (Deploy > New deployment, "Select type", Manage deployments)
> are the ones in Google's own help ([web apps](https://developers.google.com/apps-script/guides/web),
> [deployments](https://developers.google.com/apps-script/concepts/deployments)). "Execute as" and "Who has access" are what Google's tutorials call
> the two settings; the names of their choices are not written out there, so they are marked "shown as" here. If your screen says something else,
> go by what the choice means — and please [tell us](https://github.com/pickyrelay/pickyrelay/issues) so that this page can be fixed.

## Steps

1. Make a new [Google Sheet](https://sheets.new).
2. In the menu, click **Extensions > Apps Script**. The screen for the code opens in a new tab.
3. Delete everything that is there, and paste in all of [`Code.gs`](Code.gs), from the first line to the last.
4. At the top, in `var KEY = "";`, put your **secret key** between the quotes: the same characters as the key you made on the app's "Send to" screen
   (the spaces between the groups of four may stay). Save.
5. At the top right, click **Deploy > New deployment**. Next to "Select type", click the **gear** and choose **Web app**.
   - **Execute as**: yourself (shown as "Me", with your email address)
   - **Who has access**: the widest choice, the one that needs no Google sign-in (shown as "Anyone"). The first value is the narrowest one,
     only you — with that, Google turns away what the app sends ([When it doesn't work](#when-it-doesnt-work)).
     The middle choice, anyone with a Google account, does not work either: the app sends without signing in to Google.
6. Click **Deploy**. The first time, Google asks you to authorize it: whether this code may see and change this sheet. It is the code you pasted, so allow it.
   The line `@OnlyCurrentDoc` at the top of the code makes Google ask for **this one sheet** only (without that line it asks for all your sheets).
   If Google warns that it has not verified the app, open the advanced part of that screen and go on — it appears because this is code you put in yourself, which Google did not review.
7. Copy the **web app URL** (`https://script.google.com/macros/s/…/exec`) and paste it into "Your server address" on the app's "Send to" screen. In the key field, enter the same key as in step 4.
8. In the app, tap **Send a test**. When the sheet gets a tab called `PickyRelay test` with one row in it, you are done.

Why the widest access: the app sends without signing in to Google. So the address is open to anyone who knows it, and
**the key is what tells your phone from anyone else.** With no key (`var KEY = "";`) nothing is checked — then anyone who knows the address can add rows.

After you change `Code.gs`, click **Deploy > Manage deployments**, then **Edit** (the pencil), choose a new version, and click **Deploy**. Only then is the changed code used. The address stays the same.

## What goes into the sheet

What really came is written to the `PickyRelay` tab, and what the app's "Send a test" sent to the `PickyRelay test` tab. Each tab is made when it is first needed.
The titles in the first row are in Korean when the sheet's language is Korean, and in English otherwise.

| Column | Title | What |
|---|---|---|
| A | Added | When the sheet wrote this row |
| B | Occurred | When the transaction happened, as the message says (`occurredAt`). Empty when the message gives no time |
| C | Received | When the phone got the text or notification. Empty when you chose not to send the original |
| D | Type | `transaction.v1` (amount and name taken out), `raw.v1` (the message as it came), and so on |
| E | Institution | The short name of the bank or card company, when a recipe reads it. Empty when the message goes as it came |
| F | Direction | `in` money in · `out` money out · `payment` a payment |
| G | Amount | A number |
| H | Currency | `USD` |
| I | Counterparty | As written in the message |
| J | Balance | A number. Empty when the message has none or hides it |
| K | Account | As written in the message (usually partly hidden) |
| L | Source | `sms` a text · `push` an app notification |
| M | From | For a text, the number it came from; for an app notification, the app's package name |
| N | Title | The title of the app notification |
| O | Text | The message |
| P | Hidden | `TRUE` when Android hid what the notification says (then Text is empty) |
| Q | Recipe | The recipe that picked this message, and its version: `global.messenger.chat v2` |
| R | Rule | The rule that read the message, and its version. Empty when the message goes as it came |
| S | Confidence | `high` a rule checked with real messages · `low` one not checked yet |
| T | Extra | Fields only some banks have (JSON) |
| U | Dedupe key | The same value for one transaction that came twice, as a text and as an app notification (`dedupeKey`) |
| V | eventId | The name of this text or notification. It stays the same when the app sends it again |

- **Amount and Balance are numbers**, so you can add them up at once. All money in: `=SUMIFS(PickyRelay!G:G, PickyRelay!F:F, "in")`.
  A number with more than 16 digits is written as text, so that no digit is lost.
  The sheet may show a very large number in a short form — the 15-digit number `999999999999999` showed as `1E+15` (the value in the cell is unchanged).
- **Times are dates.** They show in the sheet's time zone (File > Settings).
- **Everything else is the characters as they came.** A sheet reads what is put in a cell as if a person had typed it: `=1+1` becomes a formula, `02134` a number without its first zero,
  `1/2` a date. To stop that, the code puts an apostrophe (`'`) in front — the sheet reads it as "these characters as they are", and it does not show in the cell.
- Do not change the order of these columns (the code writes them in order). Make your own tables and totals on another tab.

## What it checks

The rules are in [`contracts/signing.md`](../../contracts/signing.md) §3 (in Korean).

- **The key** — code in a Google Sheet cannot read the headers of a request. So when it sends to a Google Sheet, the app also puts the time and the signature behind the address (`pickyrelay_ts` · `pickyrelay_sig`), and the code checks those.
- **Five minutes** — a send whose time is more than five minutes from now is not taken. That stops someone from sending an old one again.
- **Written once** — the app sends the same thing again when it gets no answer. An `eventId` that is already written is not written again; the answer only says it was taken.
- **The answer** — `{"ok":true}` when it was taken, `{"ok":false,"error":"…","message":"…"}` when it was not. The app counts it as taken only when the whole answer is JSON and `ok` is `true`.

## When it doesn't work

| What the app shows | Why | What to do |
|---|---|---|
| The Google Sheet is locked | Google did not run this code and sent an answer of its own. With access set to only you, or to anyone with a Google account, Google answers 401 with a page of its own | See that "Who has access" of the deployment is the widest choice (the first value is the narrowest). The change took 10 to 20 seconds to spread — sent again at once, it may still show as locked, so try again a little later. A work or school account may be closed off by its administrator — try a sheet in a personal account |
| Your server refused it | The key is different, the key is on one side only, or the phone's clock is more than five minutes off | Compare `KEY` at the top of `Code.gs` with the key in the app. If you changed the code, **deploy it again as a new version** |
| The end of the address isn’t right | The address does not end in `/exec` | Copy the web app URL from the deployment screen again |

Google limits how much you can use in a day ([quotas](https://developers.google.com/apps-script/guides/services/quotas)). Past the limit, the app keeps what it could not send on its list and sends it again later.

## For people who change the code

How the tests run, and what was checked on a real sheet, is in [the Korean guide](README.md#시험-돌리기-고치는-사람에게).
