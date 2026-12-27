<!-- 이 파일은 도구가 만든다. 손으로 고치지 않는다 · Generated, do not edit: node tools/status-table/status-table.mjs --out recipes/STATUS.md -->
# 현황표 · Status

레시피가 어느 곳의 문자 · 앱 알림을 읽고, 어디까지 정리해서 보내는지 보여 준다.
Which texts and app notifications the recipes read, and how far they sort them.

| 표시 · Sign | 뜻 · Meaning |
|---|---|
| ✅ | **규칙 있음** — 금액 · 이름까지 나눠서 보낸다 · **Has a rule**: sorted into fields |
| 🟡 | **예시만 있음** — 기부된 모양이 규칙을 기다리고 있거나, 규칙이 아직 초안이다 · **Samples only**: contributed formats wait for a rule, or the rule is still a draft |
| ❌ | **모양 구함** — 규칙이 없어서 받은 글 그대로 보낸다 · **Format wanted**: no rule yet, sent as received |
| 💬 | **메신저** — 고른 대화방의 알림을 받은 글 그대로 보낸다. 모양을 구하지 않는다 · **Messenger**: the chats you choose, sent as received. No format is wanted |

❌인 곳과 여기에 없는 곳은 **모양을 기부**받으면 규칙을 만들 수 있다 — 앱의 '이 알림 모양 기부하기'나 이 저장소의 이슈 양식으로.
인증번호, 개인 번호에서 온 문자, 사람과 나눈 대화는 받지 않는다.
A place marked ❌, or one that is not listed, gets a rule once its format is contributed — with "Contribute this format" in the app or an issue form of this repository.
One-time codes, texts from personal numbers and conversations with people are not taken.

이 파일은 레시피만 보고 만든다. 올라와서 기다리는 기부는 세지 않았다 — 이슈 목록의 `contribution` 이름표에서 본다.
This file is made from the recipes alone. Contributions that wait are not counted here: see the issues labelled `contribution`.

레시피 3개 · ✅ 9곳 · 🟡 0곳 · ❌ 12곳 · 💬 7곳

## 은행 거래내역 저장 · Bank transactions

`kr.bank.transactions` 1판 · 나라 · Country: KR · 보내는 모양 · Output: `transaction.v1`

| 기관 · Institution | 받는 길 · Channel | 보낸 곳 · Source | 상태 · Status | 규칙 · Rules |
|---|---|---|---|---|
| 농협은행 · NH Bank | 문자 · Text | `15882100` | ✅ | `nh-2` |
| 농협은행 · NH Bank | 앱 알림 · App | NH스마트뱅킹 `nh.smart.banking` | ❌ |  |
| 농협은행 · NH Bank | 앱 알림 · App | NH올원뱅크 `com.nonghyup.nhallonebank` | ❌ |  |
| 지역 농·축협 · NH local co-ops | 문자 · Text | `15882100` | ✅ | `nh-2` |
| 지역 농·축협 · NH local co-ops | 앱 알림 · App | NH콕뱅크 `nh.smart.nhcok` | ✅ | `nh-2` |
| KB국민은행 · KB Kookmin Bank | 문자 · Text | `15889999` | ✅ | `kb-2` · `kb-1` (초안 · draft) |
| KB국민은행 · KB Kookmin Bank | 문자 · Text | `16449999` | ✅ | `kb-2` · `kb-1` (초안 · draft) |
| KB국민은행 · KB Kookmin Bank | 앱 알림 · App | KB스타뱅킹 `com.kbstar.kbbank` | ✅ | `kb-3` |
| 우리은행 · Woori Bank | 문자 · Text | `15885000` | ✅ | `woori-3` |
| 우리은행 · Woori Bank | 앱 알림 · App | 우리WON뱅킹 `com.wooribank.smart.npib` | ✅ | `woori-2` |
| IBK기업은행 · IBK | 문자 · Text | `15662566` | ✅ | `ibk-2` · `ibk-1` (초안 · draft) |
| IBK기업은행 · IBK | 앱 알림 · App | i-ONE Bank `com.ibk.android.ionebank` | ❌ |  |

## 카드 결제 내역 · Card payments

`kr.card.payments` 1판 · 나라 · Country: KR · 보내는 모양 · Output: `raw.v1`

| 받는 길 · Channel | 보낸 곳 · Source | 상태 · Status | 규칙 · Rules |
|---|---|---|---|
| 앱 알림 · App | 신한 SOL페이 `com.shcard.smartpay` | ❌ |  |
| 앱 알림 · App | KB Pay `com.kbcard.cxh.appcard` | ❌ |  |
| 앱 알림 · App | 현대카드 `com.hyundaicard.appcard` | ❌ |  |
| 앱 알림 · App | 디지로카 `com.lcacApp` | ❌ |  |
| 앱 알림 · App | 하나Pay `com.hanaskcard.paycla` | ❌ |  |
| 앱 알림 · App | 우리WON카드 `com.wooricard.smartapp` | ❌ |  |
| 앱 알림 · App | 페이북 `kvp.jjy.MispAndroid320` | ❌ |  |
| 앱 알림 · App | NH pay `nh.smart.nhallonepay` | ❌ |  |
| 앱 알림 · App | IBK 카드 `com.ibk.cdp` | ❌ |  |

## 메신저 알림 · Messenger notifications

`global.messenger.chat` 2판 · 나라 · Country: 모든 나라 · every country · 보내는 모양 · Output: `raw.v1`

| 받는 길 · Channel | 보낸 곳 · Source | 상태 · Status | 규칙 · Rules |
|---|---|---|---|
| 앱 알림 · App | WhatsApp `com.whatsapp` | 💬 |  |
| 앱 알림 · App | WhatsApp Business `com.whatsapp.w4b` | 💬 |  |
| 앱 알림 · App | Messenger `com.facebook.orca` | 💬 |  |
| 앱 알림 · App | Telegram `org.telegram.messenger` | 💬 |  |
| 앱 알림 · App | Signal `org.thoughtcrime.securesms` | 💬 |  |
| 앱 알림 · App | LINE `jp.naver.line.android` | 💬 |  |
| 앱 알림 · App | KakaoTalk `com.kakao.talk` | 💬 |  |
