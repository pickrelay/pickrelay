<!-- Generated, do not edit. To make it again: node tools/status-table/status-table.mjs --write -->
# Status

**English** · [한국어](STATUS.ko.md)

Which texts and app notifications the recipes read, and how far they sort them.

| Sign | Meaning |
|---|---|
| ✅ | **Has a rule**: sorted into fields, such as the amount and the name |
| 🟡 | **Samples only**: contributed formats are waiting for a rule, or the rule is still a draft |
| ❌ | **Format wanted**: no rule yet, sent as the original text |
| 💬 | **Messenger**: the chats you choose, sent as the original text. No format is wanted |

A place marked ❌, or one that isn't listed, gets a rule once its format is contributed: with "Contribute this format" in the app, or with an issue form of this repository.
One-time codes, texts from personal numbers and conversations with people are not taken.

This page is made from the recipes alone. Contributions that are waiting are not counted here: see the issues labeled `contribution`.

3 recipes · ✅ 9 · 🟡 0 · ❌ 12 · 💬 7

## Bank transactions

`kr.bank.transactions` version 1 · Country: KR · Sends: `transaction.v1`

| Institution | Arrives as | Sender or app | Status | Rules |
|---|---|---|---|---|
| NH Bank | Text | `15882100` | ✅ | `nh-2` |
| NH Bank | App notification | `nh.smart.banking` | ❌ |  |
| NH Bank | App notification | `com.nonghyup.nhallonebank` | ❌ |  |
| NH local co-ops | Text | `15882100` | ✅ | `nh-2` |
| NH local co-ops | App notification | `nh.smart.nhcok` | ✅ | `nh-2` |
| KB Kookmin Bank | Text | `15889999` | ✅ | `kb-2` · `kb-1` (draft) |
| KB Kookmin Bank | Text | `16449999` | ✅ | `kb-2` · `kb-1` (draft) |
| KB Kookmin Bank | App notification | `com.kbstar.kbbank` | ✅ | `kb-3` |
| Woori Bank | Text | `15885000` | ✅ | `woori-3` |
| Woori Bank | App notification | `com.wooribank.smart.npib` | ✅ | `woori-2` |
| IBK | Text | `15662566` | ✅ | `ibk-2` · `ibk-1` (draft) |
| IBK | App notification | i-ONE Bank `com.ibk.android.ionebank` | ❌ |  |

## Card payments

`kr.card.payments` version 1 · Country: KR · Sends: `raw.v1`

| Arrives as | Sender or app | Status | Rules |
|---|---|---|---|
| App notification | `com.shcard.smartpay` | ❌ |  |
| App notification | KB Pay `com.kbcard.cxh.appcard` | ❌ |  |
| App notification | `com.hyundaicard.appcard` | ❌ |  |
| App notification | `com.lcacApp` | ❌ |  |
| App notification | `com.hanaskcard.paycla` | ❌ |  |
| App notification | `com.wooricard.smartapp` | ❌ |  |
| App notification | `kvp.jjy.MispAndroid320` | ❌ |  |
| App notification | NH pay `nh.smart.nhallonepay` | ❌ |  |
| App notification | `com.ibk.cdp` | ❌ |  |

## Messenger notifications

`global.messenger.chat` version 2 · Country: every country · Sends: `raw.v1`

| Arrives as | Sender or app | Status | Rules |
|---|---|---|---|
| App notification | WhatsApp `com.whatsapp` | 💬 |  |
| App notification | WhatsApp Business `com.whatsapp.w4b` | 💬 |  |
| App notification | Messenger `com.facebook.orca` | 💬 |  |
| App notification | Telegram `org.telegram.messenger` | 💬 |  |
| App notification | Signal `org.thoughtcrime.securesms` | 💬 |  |
| App notification | LINE `jp.naver.line.android` | 💬 |  |
| App notification | KakaoTalk `com.kakao.talk` | 💬 |  |
