<!-- 이 파일은 도구가 만든다. 손으로 고치지 않는다. 다시 만들 때: node tools/status-table/status-table.mjs --write -->
# 현황표

[English](STATUS.md) · **한국어**

레시피가 어느 곳의 문자 · 앱 알림을 읽고, 어디까지 정리해서 보내는지 보여 줍니다.

| 표시 | 뜻 |
|---|---|
| ✅ | **규칙 있음** — 금액 · 이름까지 나눠서 보냅니다 |
| 🟡 | **예시만 있음** — 기부된 모양이 규칙을 기다리고 있거나, 규칙이 아직 초안입니다 |
| ❌ | **모양 구함** — 규칙이 없어서 받은 글 그대로 보냅니다 |
| 💬 | **메신저** — 고른 대화방의 알림을 받은 글 그대로 보냅니다. 모양을 구하지 않습니다 |

❌인 곳과 여기에 없는 곳은 **모양을 기부**받으면 규칙을 만들 수 있습니다 — 앱의 '이 알림 모양 기부하기'나 이 저장소의 이슈 양식으로.
인증번호, 개인 번호에서 온 문자, 사람과 나눈 대화는 받지 않습니다.

레시피만 보고 만든 표입니다. 올라와서 기다리는 기부는 세지 않았습니다 — 이슈 목록의 `contribution` 이름표에서 봅니다.

레시피 3개 · ✅ 9곳 · 🟡 0곳 · ❌ 12곳 · 💬 7곳

## 은행 거래내역 저장

`kr.bank.transactions` 1판 · 나라: KR · 보내는 모양: `transaction.v1`

| 기관 | 받는 길 | 보낸 곳 | 상태 | 규칙 |
|---|---|---|---|---|
| 농협은행 | 문자 | `15882100` | ✅ | `nh-2` |
| 농협은행 | 앱 알림 | NH스마트뱅킹 `nh.smart.banking` | ❌ |  |
| 농협은행 | 앱 알림 | NH올원뱅크 `com.nonghyup.nhallonebank` | ❌ |  |
| 지역 농·축협 | 문자 | `15882100` | ✅ | `nh-2` |
| 지역 농·축협 | 앱 알림 | NH콕뱅크 `nh.smart.nhcok` | ✅ | `nh-2` |
| KB국민은행 | 문자 | `15889999` | ✅ | `kb-2` · `kb-1` (초안) |
| KB국민은행 | 문자 | `16449999` | ✅ | `kb-2` · `kb-1` (초안) |
| KB국민은행 | 앱 알림 | KB스타뱅킹 `com.kbstar.kbbank` | ✅ | `kb-3` |
| 우리은행 | 문자 | `15885000` | ✅ | `woori-3` |
| 우리은행 | 앱 알림 | 우리WON뱅킹 `com.wooribank.smart.npib` | ✅ | `woori-2` |
| IBK기업은행 | 문자 | `15662566` | ✅ | `ibk-2` · `ibk-1` (초안) |
| IBK기업은행 | 앱 알림 | i-ONE Bank `com.ibk.android.ionebank` | ❌ |  |

## 카드 결제 내역

`kr.card.payments` 1판 · 나라: KR · 보내는 모양: `raw.v1`

| 받는 길 | 보낸 곳 | 상태 | 규칙 |
|---|---|---|---|
| 앱 알림 | 신한 SOL페이 `com.shcard.smartpay` | ❌ |  |
| 앱 알림 | KB Pay `com.kbcard.cxh.appcard` | ❌ |  |
| 앱 알림 | 현대카드 `com.hyundaicard.appcard` | ❌ |  |
| 앱 알림 | 디지로카 `com.lcacApp` | ❌ |  |
| 앱 알림 | 하나Pay `com.hanaskcard.paycla` | ❌ |  |
| 앱 알림 | 우리WON카드 `com.wooricard.smartapp` | ❌ |  |
| 앱 알림 | 페이북 `kvp.jjy.MispAndroid320` | ❌ |  |
| 앱 알림 | NH pay `nh.smart.nhallonepay` | ❌ |  |
| 앱 알림 | IBK 카드 `com.ibk.cdp` | ❌ |  |

## 메신저 알림

`global.messenger.chat` 2판 · 나라: 모든 나라 · 보내는 모양: `raw.v1`

| 받는 길 | 보낸 곳 | 상태 | 규칙 |
|---|---|---|---|
| 앱 알림 | WhatsApp `com.whatsapp` | 💬 |  |
| 앱 알림 | WhatsApp Business `com.whatsapp.w4b` | 💬 |  |
| 앱 알림 | Messenger `com.facebook.orca` | 💬 |  |
| 앱 알림 | Telegram `org.telegram.messenger` | 💬 |  |
| 앱 알림 | Signal `org.thoughtcrime.securesms` | 💬 |  |
| 앱 알림 | LINE `jp.naver.line.android` | 💬 |  |
| 앱 알림 | KakaoTalk `com.kakao.talk` | 💬 |  |
