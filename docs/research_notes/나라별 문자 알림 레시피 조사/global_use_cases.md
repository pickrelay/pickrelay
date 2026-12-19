# 나라와 상관없는(global) 레시피 · 쓰임새 분류 조사

조사일 2026-12-19. 범위: `recipes/global/`에 들어갈 레시피(어느 나라에서나 같은 앱 · 같은 쓰임)와 레시피 분류(카테고리).
나라별 은행 · 택배 · 판매자 레시피는 다른 조사에서 다룬다.
표기: 확인(confirmed) = 1차 출처에서 직접 봄 / 그럴듯함(likely) = 2차 출처나 간접 근거 / 미확인(unverified) = 근거 못 찾음.

---

## 1. 기존 문자·알림 포워더와 자동화 도구로 사람들이 실제로 하는 일 (쓰임새 순위)

### Takeaway
가장 많이 보이는 쓰임은 **① 다른 폰(보조폰·두 번째 유심)의 인증번호를 주력 기기로 옮기기**, **② 놓친 전화 · 앱 알림(특히 메신저)을 다른 곳으로 옮기기**, **③ 폰 상태(배터리 · 살아 있음) 알리기**, **④ 돈 알림을 가계부로 넣기**, **⑤ 알림을 스마트홈 · 자동화의 방아쇠로 쓰기** 순이다.
그런데 1위(인증번호)는 안드로이드가 15 · 16 · 17에 걸쳐 막고 있는 쓰임이라, 우리 앱은 "기본으로 빼기"가 플랫폼 흐름과도 맞다.

### Cited Findings

**pppscn/SmsForwarder (가장 큰 선례)**
- 약 29.7k 별, BSD-2-Clause. 문자 · 걸려 온 전화 · 앱 알림을 읽어 규칙에 따라 DingTalk · WeCom · Feishu · 메일 · Bark · webhook · Telegram · Server酱 · PushPlus · 다른 폰 문자로 보낸다. 원격으로 문자 보내기 · 문자/통화/연락처/배터리 조회도 된다. 스스로를 "备用机(보조폰) 필수 도구"라고 소개한다. v3.x는 Android 4.4~13 지원이라고 적혀 있다(README 기준, 최신 버전과 다를 수 있음) — [GitHub README](https://github.com/pppscn/SmsForwarder)
- 쓰는 법 글들도 "验证码(인증번호)" 낱말로 걸러 인증번호만 보내는 설정을 권한다. 쓰는 사람 사례: 늘 들고 다니지 않는 유심의 인증번호를 메일로 받기 — [검색 요약: gitee 미러 · sspai · v2ex](https://sspai.com/post/71054), [v2ex 토론](https://v2ex.com/t/1026147)
- 사용자 모음 글(#474)에 올라온 사례: "기업 은행 입출금 알림 공유와 잔액 관리", "PC에서 인증번호 자동 받기(socket)" (lzhdelife/SMS, wellsun5/SMServer) — [Issue #474](https://github.com/pppscn/SmsForwarder/issues/474), [wellsun5/SMServer](https://github.com/wellsun5/SMServer)
- **이슈 낱말 세기(빈도 대용, 2026-12-19 GitHub 검색, 전체 이슈 705개).** 제목·본문 어디든 낱말이 있으면 잡히므로 대략치다: 通知(알림) 205 · 未接(못 받은 전화) 103 · 微信(WeChat) 100 · 验证码(인증번호) 91 · 来电(걸려 온 전화) 69 · webhook 63 · Bark 51 · 邮件(메일) 50 · 电量(배터리) 47 · Android 15 31 · 保活(백그라운드 살아 있기) 28 · 钉钉 25 · 企业微信 23 · Telegram 23 · 飞书 20 · 敏感(민감) 14 · 支付宝(Alipay) 5 · 银行(은행) 4 · 收款(입금 받기) 3 · RCS 4 — [GitHub 이슈 검색 API, repo:pppscn/SmsForwarder](https://github.com/pppscn/SmsForwarder/issues)
- 최근 기능 요청: 같은 알림이 여러 번 보내지는 것 걸러 달라(#718), 낱말이 맞으면 **보내지 않는** 거르기(#736), 반응이 가장 많은 글은 "새 보낼 곳(채널) 요청 모음"(#466) — [#718](https://github.com/pppscn/SmsForwarder/issues/718), [#736](https://github.com/pppscn/SmsForwarder/issues/736), [#466](https://github.com/pppscn/SmsForwarder/issues/466)

**bogkonstantin/android_income_sms_gateway_webhook**
- 724 별. "들어온 문자 → 내 URL" 단순 포워더. 보낸 번호(정확히/전체/정규식)와 본문으로 거르기, 재시도, 실패분 보관, 보낸 번호 · 시각 · 유심 칸 + **배터리 · 네트워크 상태** 함께 보내기, Telegram 직접 보내기, HMAC 서명, **살아 있음 신호(heartbeat) → healthchecks.io 같은 감시 도구**, 집 안 네트워크(Home Assistant · Raspberry Pi) 모드. 예시에 OTP 거르기 · 인증번호 뽑기 · 거래 금액 뽑기가 있다. RCS는 못 받으니 Google 메시지에서 RCS를 끄라고 권한다 — [GitHub README](https://github.com/bogkonstantin/android_income_sms_gateway_webhook)
- **Play 스토어에 올릴 수 없다**고 README가 직접 말한다: 구글 SMS 권한 정책이 "사용자가 정한 URL로 보내기"를 허용하지 않기 때문. GitHub · F-Droid로 배포, Play Protect가 경고하는 것은 "예상된 오탐"이라고 설명 — [같은 README](https://github.com/bogkonstantin/android_income_sms_gateway_webhook)
- 반응 많은 이슈: 알림도 처리해 달라(#53), RCS 지원(#46), 보낸 문자도 보내기(#44), 본문으로 거르기(#52), 연락처 이름 붙이기(#61), 듀얼 유심 정보(#13) — [이슈 목록](https://github.com/bogkonstantin/android_income_sms_gateway_webhook/issues)

**capcom6/android-sms-gateway**
- 약 6.1k 별, Apache-2.0. 주목적은 **문자 보내기 게이트웨이**(2단계 인증 문자 보내기, 거래 안내, 예약 알림). 들어온 문자 webhook(`sms:received`), 주기 생존 신호(`system:ping`), MMS 이벤트가 있다 — [GitHub README](https://github.com/capcom6/android-sms-gateway)
- 반응 많은 이슈: 받은 문자를 API로 읽기(#16, 11), webhook이 두 번씩 온다(#301 · #310 · #372), Galaxy S24/Android 16에서 기본 SMS 앱 목록에 안 뜸(#331) — [이슈 목록](https://github.com/capcom6/android-sms-gateway/issues)

**Message487 (F-Droid, `life.andre.message487`)**
- 고른 알림과 새 문자를 n8n 또는 아무 HTTPS webhook으로. Bearer 토큰, 암호화된 로컬 보낼 목록, 재시도(→ 중복 가능하니 서버에서 걸러라), 알림 · 문자 읽기는 기본 꺼짐, MIT — [F-Droid](https://f-droid.org/en/packages/life.andre.message487/)

**georgemihaila/banking-connector (2026, 아주 초기)**
- 은행 · 결제 앱 **알림**을 정규식으로 금액 · 통화 · 가맹점 · 카드 · 날짜로 나눠 Firefly III · YNAB · Lunch Money · Actual Budget · Notion · Google Sheets · webhook으로 보낸다. 모르는 모양은 Claude로 분류하고 규칙 초안을 만든다. 은행 프리셋은 아직 없음. GPL-3.0, 별 0 — [GitHub](https://github.com/georgemihaila/banking-connector)
- 같은 방향의 셀프호스팅 도구들: 은행 문자 → Firefly III(정규식 + AI 대체) [mrahmadt/smartMoney](https://github.com/mrahmadt/smartMoney), 은행 거래 문자 webhook 서버 [athphane/firefly-iii-sms-webhook](https://github.com/athphane/firefly-iii-sms-webhook), Telegram으로 넘긴 PrivatBank 알림 → Firefly [skynet2/firefly-iii-privatbank-importer](https://github.com/skynet2/firefly-iii-privatbank-importer)

**Home Assistant 안드로이드 앱**
- "Last Notification" 센서: 알림 접근 권한으로 마지막 알림의 `package` · `android.title` · `android.text` · `android.subText` · `channel_id` · `category` · `post_time` 등을 HA로 보낸다. **허용 목록(allow list)을 강하게 권장**(안 하면 배터리를 많이 씀). 문서가 든 예: HA 연동이 없는 **음식 배달 앱**, **SMS 2FA 코드** — [HA Companion 문서](https://companion.home-assistant.io/docs/core/sensors/)
- 같은 앱이 폰 상태 센서도 보낸다: `battery_level` · `is_charging` · `charger_type` · `battery_temperature`, Wi-Fi · 모바일 데이터, `last_update` · `last_reboot` — [같은 문서](https://companion.home-assistant.io/docs/core/sensors/)

**IFTTT "Android Device" 서비스**
- 알림 방아쇠가 두 개(모든 새 알림 / 고른 앱의 알림), 실시간 — [IFTTT Android Device](https://ifttt.com/android_device/details)
- 공개 애플릿 예: 고른 앱 알림 → 문자 · 전화 · 스마트 플러그 [D8M3LwZW](https://ifttt.com/applets/D8M3LwZW-send-ifttt-alerts-when-android-app-notifications-are-received), 알림 → SwitchBot 장면 [seH4wyU3](https://ifttt.com/applets/seH4wyU3-run-switchbot-scene-when-an-android-notification-arrives), → Smart Life 장면 [EvLwqGRn](https://ifttt.com/applets/EvLwqGRn-activate-smart-life-scene-when-specific-app-notification-arrives), → Homey Flow [r3rbt7eA](https://ifttt.com/applets/r3rbt7eA-start-a-homey-flow-when-an-android-app-notification-is-received), 알림 기록 → Welltory [BLR8jGuZ](https://ifttt.com/applets/BLR8jGuZ-log-new-android-notifications-to-welltory) · Amplenote [pmuHjfDE](https://ifttt.com/applets/pmuHjfDE-add-android-notifications-as-amplenote-bullet-items), → Streamer.bot(방송 도구) [yh8e95T3](https://ifttt.com/applets/yh8e95T3-run-streamer-bot-action-when-android-notification-is-received), → Telegram · Pushbullet · Slack [J7bZPnvy](https://ifttt.com/applets/J7bZPnvy-forward-android-notifications-to-telegram-pushbullet-or-slack), 새 문자 → Telegram + Google Tasks [Dy3MqBka](https://ifttt.com/applets/Dy3MqBka-send-new-android-sms-messages-to-telegram-notifications-and-google-tasks)

**Tasker 계열**
- AutoResponder 플러그인: WhatsApp · Telegram 등 메신저 메시지를 Tasker로 넘겨 다른 작업을 돌린다(유료 플러그인) — [autoresponder.ai](https://www.autoresponder.ai/amp/tasker-plugin-for-whatsapp-telegram-and-other-messengers)
- r/tasker 2024-12: Telegram ↔ WhatsApp 자동 전달 질문, 받은 메시지를 특정 WhatsApp 그룹으로 넘긴다는 답 — [r/tasker 미러](https://axebps-redlib.hf.space/r/tasker/comments/1h5wdgu/help_request_noob_automation_between_telegram)
- HA + Tasker + AutoNotification으로 클립보드 동기화 같은 양방향 자동화 — [tincanman8/ha-quicktools](https://github.com/tincanman8/ha-quicktools)
- 알림 · 문자 → 내 webhook(JSON)용 작은 앱 Message Mirror — [dev.to](https://dev.to/dragonborn/message-mirror-a-tiny-resilient-android-notification-sms-forwarder-flutter-kotlin-36om)

### Inferences
- 근거를 모아 대략 매긴 **쓰임새 순위**(위가 더 많음):
  1. 인증번호(OTP)를 보조폰 · 두 번째 유심에서 주력 기기 · PC로 — SmsForwarder의 첫 목적, 이슈 91건, PC 동기화 도구 여럿, HA 문서 예시, bogkonstantin 예시. **수요는 가장 크지만 §5대로 막히는 중이고 위험하다.**
  2. 앱 알림(특히 메신저 · 업무 메신저)을 다른 메신저 · 봇 · 메일로 — 이슈 "通知" 205 · "微信" 100, IFTTT → Telegram/Slack, AutoResponder.
  3. 걸려 온 전화 · 못 받은 전화 알리기 — 이슈 "未接" 103 · "来电" 69.
  4. 폰 상태(배터리 · 살아 있음 · 재부팅) — 이슈 "电量" 47, bogkonstantin heartbeat · 배터리 칸, capcom6 `system:ping`, HA 배터리 센서. 보조폰을 서랍에 두고 쓰는 사람에게 필수.
  5. 돈 알림 → 가계부(Firefly III · YNAB · Actual · 시트) — 셀프호스팅 도구가 여럿 생기는 중. 은행은 대부분 나라별이라 global에서는 PayPal · Wise · Revolut · 지갑 앱 정도.
  6. 알림을 스마트홈 · 자동화 방아쇠로(배달 도착 → 불 켜기, 알림 → 장면 실행) — IFTTT 애플릿 다수, HA 예시.
  7. 알림을 기록 · 일지로 남기기(노트 앱 · 건강 앱) — IFTTT 애플릿.
  8. 방송 · 크리에이터 도구 방아쇠 — IFTTT Streamer.bot 애플릿.
- 도구 이슈에서 되풀이되는 **기본 기능 요구**는 레시피보다 앞선다: 중복 걸러내기(#718, capcom6 webhook 두 번), "보내지 않을" 낱말, RCS 받기, 연락처 이름, 유심 칸, 보낸 문자도. 이것들은 레시피 칸(거르기)과 엔진 기능으로 받아야 한다.
- 위 도구들의 보낼 곳이 DingTalk · WeCom · Feishu · Telegram · Bark인 것은 "중국 사용자 · 메신저로 받기"가 큰 몫임을 보여 준다. 우리 앱은 "서버(webhook)로만 보내기"이므로, **받는 쪽 예제(Telegram 봇 · ntfy · HA · n8n · 시트)** 를 레시피 옆에 두는 것이 사실상의 수요를 채우는 길이다.

### Gaps
- Reddit r/selfhosted · r/homeassistant · r/androidapps에서 "무엇을 위해 포워딩하나"를 세어 볼 만한 스레드를 찾지 못했다(검색이 대부분 판매 페이지 · README를 돌려줌). 순위는 위 도구들의 이슈 · 문서 · IFTTT 애플릿에 기댄 대략치다.
- TaskerNet · MacroDroid 템플릿 저장소의 인기 순위(내려받기 수)는 공개된 목록을 찾지 못했다.
- Zapier에는 안드로이드 알림 방아쇠를 찾지 못했다(IFTTT만 확인).
- SmsForwarder 이슈 낱말 세기는 낱말이 본문 어디에 있든 잡으므로 겹침 · 부풀림이 있다(예: "未接"은 "未接通"도 잡을 수 있음).

---

## 2. 전 세계 공통 앱과 안드로이드 패키지 이름

### Takeaway
아래 패키지 이름은 2026-12-19에 `https://play.google.com/store/apps/details?id=<패키지>&hl=en&gl=US` 페이지를 직접 열어 앱 제목을 확인한 것이다(HTTP 200 + 제목 일치 = **확인**). 404이거나 다른 앱이 나온 것은 **미확인**으로 따로 적었다.
**주의:** 미국(gl=US) 스토어 기준이다. 나라에 따라 안 보이는 앱이 있을 수 있다(예: WeChat · KakaoTalk은 보였음).

### Cited Findings
각 줄의 출처는 `https://play.google.com/store/apps/details?id=` + 패키지 이름이다(표의 링크). 모두 2026-12-19 확인.

**메신저**
| 앱 | 패키지 | Play 제목 | 확인 |
|---|---|---|---|
| WhatsApp | [`com.whatsapp`](https://play.google.com/store/apps/details?id=com.whatsapp) | WhatsApp | confirmed |
| WhatsApp Business | [`com.whatsapp.w4b`](https://play.google.com/store/apps/details?id=com.whatsapp.w4b) | WhatsApp Business | confirmed |
| Telegram | [`org.telegram.messenger`](https://play.google.com/store/apps/details?id=org.telegram.messenger) | Telegram | confirmed |
| Signal | [`org.thoughtcrime.securesms`](https://play.google.com/store/apps/details?id=org.thoughtcrime.securesms) | Signal Private Messenger | confirmed |
| Messenger(Facebook) | [`com.facebook.orca`](https://play.google.com/store/apps/details?id=com.facebook.orca) | Messenger | confirmed |
| LINE | [`jp.naver.line.android`](https://play.google.com/store/apps/details?id=jp.naver.line.android) | LINE: Calls & Messages | confirmed |
| KakaoTalk | [`com.kakao.talk`](https://play.google.com/store/apps/details?id=com.kakao.talk) | KakaoTalk : Messenger | confirmed |
| WeChat | [`com.tencent.mm`](https://play.google.com/store/apps/details?id=com.tencent.mm) | WeChat | confirmed |
| Viber | [`com.viber.voip`](https://play.google.com/store/apps/details?id=com.viber.voip) | Rakuten Viber Messenger | confirmed |
| Discord | [`com.discord`](https://play.google.com/store/apps/details?id=com.discord) | Discord | confirmed |
| Instagram | [`com.instagram.android`](https://play.google.com/store/apps/details?id=com.instagram.android) | Instagram | confirmed |
| Google 메시지(문자 · **RCS**) | [`com.google.android.apps.messaging`](https://play.google.com/store/apps/details?id=com.google.android.apps.messaging) | Google Messages | confirmed |
| Samsung 메시지 | `com.samsung.android.messaging` | Play에 없음(404) — 삼성 기본 앱 | unverified (Play 밖) |

**일 · 메일 · 일정**
| 앱 | 패키지 | 확인 |
|---|---|---|
| Slack | [`com.Slack`](https://play.google.com/store/apps/details?id=com.Slack) | confirmed |
| Microsoft Teams | [`com.microsoft.teams`](https://play.google.com/store/apps/details?id=com.microsoft.teams) | confirmed |
| Gmail | [`com.google.android.gm`](https://play.google.com/store/apps/details?id=com.google.android.gm) | confirmed |
| Outlook | [`com.microsoft.office.outlook`](https://play.google.com/store/apps/details?id=com.microsoft.office.outlook) | confirmed |
| Google Calendar | [`com.google.android.calendar`](https://play.google.com/store/apps/details?id=com.google.android.calendar) | confirmed |
| Google Chat | [`com.google.android.apps.dynamite`](https://play.google.com/store/apps/details?id=com.google.android.apps.dynamite) | confirmed |
| Google Meet | [`com.google.android.apps.tachyon`](https://play.google.com/store/apps/details?id=com.google.android.apps.tachyon) | confirmed |
| Zoom Workplace | [`us.zoom.videomeetings`](https://play.google.com/store/apps/details?id=us.zoom.videomeetings) | confirmed |
| Zoho Mail | [`com.zoho.mail`](https://play.google.com/store/apps/details?id=com.zoho.mail) | confirmed |
| Jira Cloud | [`com.atlassian.android.jira.core`](https://play.google.com/store/apps/details?id=com.atlassian.android.jira.core) | confirmed |
| Trello | [`com.trello`](https://play.google.com/store/apps/details?id=com.trello) | confirmed |
| Todoist | [`com.todoist`](https://play.google.com/store/apps/details?id=com.todoist) | confirmed |
| GitHub | [`com.github.android`](https://play.google.com/store/apps/details?id=com.github.android) | confirmed |
| Skype | `com.skype.raider` | 404 — 서비스 종료로 보임 | unverified |

**파는 사람(판매자 · 가게)**
| 앱 | 패키지 | 확인 |
|---|---|---|
| Amazon Seller | [`com.amazon.sellermobile.android`](https://play.google.com/store/apps/details?id=com.amazon.sellermobile.android) | confirmed |
| Shopify | [`com.shopify.mobile`](https://play.google.com/store/apps/details?id=com.shopify.mobile) | confirmed |
| eBay(사고팔기 한 앱) | [`com.ebay.mobile`](https://play.google.com/store/apps/details?id=com.ebay.mobile) | confirmed |
| WooCommerce | [`com.woocommerce.android`](https://play.google.com/store/apps/details?id=com.woocommerce.android) | confirmed |
| Square Point of Sale | [`com.squareup`](https://play.google.com/store/apps/details?id=com.squareup) | confirmed |
| Gumroad | [`com.gumroad.app`](https://play.google.com/store/apps/details?id=com.gumroad.app) | confirmed |
| Etsy(사는 사람 앱) | [`com.etsy.android`](https://play.google.com/store/apps/details?id=com.etsy.android) | confirmed |
| Etsy Seller | `com.etsy.android.soe` 등 3개 시도 모두 404 | unverified |
| Wix | `com.wix.android` = "Spaces: Follow Businesses"(손님용 앱) — 가게 주인 앱 아님 | 주인 앱 unverified |

**돈 받기 · 보내기(나라 공통 핀테크)**
| 앱 | 패키지 | 확인 |
|---|---|---|
| Stripe Dashboard | [`com.stripe.android.dashboard`](https://play.google.com/store/apps/details?id=com.stripe.android.dashboard) | confirmed |
| PayPal | [`com.paypal.android.p2pmobile`](https://play.google.com/store/apps/details?id=com.paypal.android.p2pmobile) | confirmed |
| PayPal Business | [`com.paypal.merchant.client`](https://play.google.com/store/apps/details?id=com.paypal.merchant.client) | confirmed |
| Wise | [`com.transferwise.android`](https://play.google.com/store/apps/details?id=com.transferwise.android) | confirmed |
| Revolut | [`com.revolut.revolut`](https://play.google.com/store/apps/details?id=com.revolut.revolut) | confirmed |
| Payoneer | [`com.payoneer.android`](https://play.google.com/store/apps/details?id=com.payoneer.android) | confirmed |
| Google Wallet | [`com.google.android.apps.walletnfcrel`](https://play.google.com/store/apps/details?id=com.google.android.apps.walletnfcrel) | confirmed |
| Samsung Wallet | [`com.samsung.android.spay`](https://play.google.com/store/apps/details?id=com.samsung.android.spay) | confirmed |
| (미국 전용 참고) Cash App | [`com.squareup.cash`](https://play.google.com/store/apps/details?id=com.squareup.cash) | confirmed |
| (미국 전용 참고) Venmo | [`com.venmo`](https://play.google.com/store/apps/details?id=com.venmo) — 다른 조사자 결과와 겹침, 이 조사에서는 따로 확인 안 함 | likely |

**크리에이터 · 앱 개발자**
| 앱 | 패키지 | 확인 |
|---|---|---|
| YouTube Studio | [`com.google.android.apps.youtube.creator`](https://play.google.com/store/apps/details?id=com.google.android.apps.youtube.creator) | confirmed |
| Twitch | [`tv.twitch.android.app`](https://play.google.com/store/apps/details?id=tv.twitch.android.app) | confirmed |
| Patreon | [`com.patreon.android`](https://play.google.com/store/apps/details?id=com.patreon.android) | confirmed |
| Google Play Console | [`com.google.android.apps.playconsole`](https://play.google.com/store/apps/details?id=com.google.android.apps.playconsole) | confirmed |
| Fiverr | [`com.fiverr.fiverr`](https://play.google.com/store/apps/details?id=com.fiverr.fiverr) | confirmed |
| Upwork | [`com.upwork.android.apps.main`](https://play.google.com/store/apps/details?id=com.upwork.android.apps.main) | confirmed |
| Google AdSense | `com.google.android.apps.ads.publisher` 등 404 | unverified (앱이 없어졌을 수 있음) |
| Google AdMob | `com.google.android.apps.admob` 등 404 | unverified |
| App Store Connect | 안드로이드 앱 없음(애플 전용) | 해당 없음 |

**코인 거래소(중립 — 입금 알림만)**
| 앱 | 패키지 | 확인 |
|---|---|---|
| Binance | [`com.binance.dev`](https://play.google.com/store/apps/details?id=com.binance.dev) | confirmed |
| Coinbase | [`com.coinbase.android`](https://play.google.com/store/apps/details?id=com.coinbase.android) | confirmed |
| Bybit | [`com.bybit.app`](https://play.google.com/store/apps/details?id=com.bybit.app) | confirmed |
| Kraken Pro | [`com.kraken.trade`](https://play.google.com/store/apps/details?id=com.kraken.trade) | confirmed |
| OKX | `com.okx.android` 404 | unverified |

**운전 · 배달 일꾼(gig)**
| 앱 | 패키지 | 확인 |
|---|---|---|
| Uber Driver | [`com.ubercab.driver`](https://play.google.com/store/apps/details?id=com.ubercab.driver) | confirmed |
| Bolt Driver | [`ee.mtakso.driver`](https://play.google.com/store/apps/details?id=ee.mtakso.driver) | confirmed |
| Grab Driver | [`com.grabtaxi.driver2`](https://play.google.com/store/apps/details?id=com.grabtaxi.driver2) | confirmed |
| Lyft Driver | [`com.lyft.android.driver`](https://play.google.com/store/apps/details?id=com.lyft.android.driver) | confirmed |
| DoorDash Dasher | [`com.doordash.driverapp`](https://play.google.com/store/apps/details?id=com.doordash.driverapp) | confirmed |
| Instacart Shopper | [`com.instacart.shopper`](https://play.google.com/store/apps/details?id=com.instacart.shopper) | confirmed |
| Grubhub for Drivers | [`com.grubhub.driver`](https://play.google.com/store/apps/details?id=com.grubhub.driver) | confirmed |

**숙소 주인(host)**
| 앱 | 패키지 | 확인 |
|---|---|---|
| Airbnb(손님 · 호스트 한 앱) | [`com.airbnb.android`](https://play.google.com/store/apps/details?id=com.airbnb.android) | confirmed |
| Pulse for Booking.com Partners | [`com.booking.hotelmanager`](https://play.google.com/store/apps/details?id=com.booking.hotelmanager) | confirmed |
| Booking Partner | [`com.booking.partner`](https://play.google.com/store/apps/details?id=com.booking.partner) | confirmed (Pulse와 관계는 미확인) |
| Booking.com(손님) | [`com.booking`](https://play.google.com/store/apps/details?id=com.booking) | confirmed |
| Vrbo(손님) | [`com.vrbo.android`](https://play.google.com/store/apps/details?id=com.vrbo.android) | confirmed — 호스트 앱은 unverified |
| Expedia · Agoda · Tripadvisor(손님) | [`com.expedia.bookings`](https://play.google.com/store/apps/details?id=com.expedia.bookings) · [`com.agoda.mobile.consumer`](https://play.google.com/store/apps/details?id=com.agoda.mobile.consumer) · [`com.tripadvisor.tripadvisor`](https://play.google.com/store/apps/details?id=com.tripadvisor.tripadvisor) | confirmed |

**사는 사람(주문 · 배송 확인)**
| 앱 | 패키지 | 확인 |
|---|---|---|
| Amazon Shopping | [`com.amazon.mShop.android.shopping`](https://play.google.com/store/apps/details?id=com.amazon.mShop.android.shopping) | confirmed |
| AliExpress | [`com.alibaba.aliexpresshd`](https://play.google.com/store/apps/details?id=com.alibaba.aliexpresshd) | confirmed |
| Temu | [`com.einnovation.temu`](https://play.google.com/store/apps/details?id=com.einnovation.temu) | confirmed |
| SHEIN | [`com.zzkko`](https://play.google.com/store/apps/details?id=com.zzkko) | confirmed |
| AfterShip(택배 모아 보기) | [`com.aftership.AfterShip`](https://play.google.com/store/apps/details?id=com.aftership.AfterShip) | confirmed |
| 17TRACK(택배 모아 보기) | [`yqtrack.app`](https://play.google.com/store/apps/details?id=yqtrack.app) | confirmed |
| UPS | [`com.ups.mobile.android`](https://play.google.com/store/apps/details?id=com.ups.mobile.android) | confirmed |
| FedEx | [`com.fedex.ida.android`](https://play.google.com/store/apps/details?id=com.fedex.ida.android) | confirmed |
| Uber Eats · DoorDash · Deliveroo · Glovo · Wolt | [`com.ubercab.eats`](https://play.google.com/store/apps/details?id=com.ubercab.eats) · [`com.dd.doordash`](https://play.google.com/store/apps/details?id=com.dd.doordash) · [`com.deliveroo.orderapp`](https://play.google.com/store/apps/details?id=com.deliveroo.orderapp) · [`com.glovo`](https://play.google.com/store/apps/details?id=com.glovo) · [`com.wolt.android`](https://play.google.com/store/apps/details?id=com.wolt.android) | confirmed |

**집 · 기기(카메라 · 초인종 · 스마트홈)**
| 앱 | 패키지 | 확인 |
|---|---|---|
| Ring | [`com.ringapp`](https://play.google.com/store/apps/details?id=com.ringapp) | confirmed |
| Google Home | [`com.google.android.apps.chromecast.app`](https://play.google.com/store/apps/details?id=com.google.android.apps.chromecast.app) | confirmed |
| Nest | [`com.nest.android`](https://play.google.com/store/apps/details?id=com.nest.android) | confirmed |
| Xiaomi Home | [`com.xiaomi.smarthome`](https://play.google.com/store/apps/details?id=com.xiaomi.smarthome) | confirmed |
| Tuya | [`com.tuya.smart`](https://play.google.com/store/apps/details?id=com.tuya.smart) | confirmed |
| Smart Life | [`com.tuya.smartlife`](https://play.google.com/store/apps/details?id=com.tuya.smartlife) | confirmed |
| SmartThings | [`com.samsung.android.oneconnect`](https://play.google.com/store/apps/details?id=com.samsung.android.oneconnect) | confirmed |
| EZVIZ | [`com.ezviz`](https://play.google.com/store/apps/details?id=com.ezviz) | confirmed |
| Hik-Connect (End User) | [`com.connect.enduser`](https://play.google.com/store/apps/details?id=com.connect.enduser) (`com.hikvision.hikconnect`는 404) | confirmed |
| Arlo Secure | [`com.arlo.app`](https://play.google.com/store/apps/details?id=com.arlo.app) | confirmed |
| Philips Hue | [`com.philips.lighting.hue2`](https://play.google.com/store/apps/details?id=com.philips.lighting.hue2) | confirmed |
| August Home | [`com.august.luna`](https://play.google.com/store/apps/details?id=com.august.luna) | confirmed |
| Amazon Alexa | [`com.amazon.dee.app`](https://play.google.com/store/apps/details?id=com.amazon.dee.app) | confirmed |
| Tesla | [`com.teslamotors.tesla`](https://play.google.com/store/apps/details?id=com.teslamotors.tesla) | confirmed |
| Wyze · Reolink | `com.wyze` · `com.reolink.reolink` 404 | unverified |

**서버 · 모니터링**
| 앱 | 패키지 | 확인 |
|---|---|---|
| UptimeRobot | [`com.uptimerobot`](https://play.google.com/store/apps/details?id=com.uptimerobot) | confirmed |
| PagerDuty | [`com.pagerduty.android`](https://play.google.com/store/apps/details?id=com.pagerduty.android) | confirmed |
| Opsgenie | [`com.ifountain.opsgenie`](https://play.google.com/store/apps/details?id=com.ifountain.opsgenie) | confirmed |
| Grafana(IRM/OnCall) | [`com.grafana.oncall.prod`](https://play.google.com/store/apps/details?id=com.grafana.oncall.prod) — Play 제목 "Grafana" | confirmed |
| Datadog | [`com.datadog.app`](https://play.google.com/store/apps/details?id=com.datadog.app) | confirmed |
| AWS Console | [`com.amazon.aws.console.mobile`](https://play.google.com/store/apps/details?id=com.amazon.aws.console.mobile) | confirmed |
| Google Cloud | [`com.google.android.apps.cloudconsole`](https://play.google.com/store/apps/details?id=com.google.android.apps.cloudconsole) | confirmed |
| Sentry | `com.sentry.app` · `io.sentry.mobile` 404 | unverified |

**건강 · 가족(민감)**
| 앱 | 패키지 | 확인 |
|---|---|---|
| Dexcom G6 / G7(연속 혈당계) | [`com.dexcom.g6`](https://play.google.com/store/apps/details?id=com.dexcom.g6) · [`com.dexcom.g7`](https://play.google.com/store/apps/details?id=com.dexcom.g7) | confirmed |
| FreeStyle Libre 3(영국판) | [`com.freestylelibre3.app.gb`](https://play.google.com/store/apps/details?id=com.freestylelibre3.app.gb) — 나라마다 패키지가 다름 | confirmed(GB만) |
| Medisafe(약 알림) | [`com.medisafe.android.client`](https://play.google.com/store/apps/details?id=com.medisafe.android.client) | confirmed |
| Life360 | [`com.life360.android.safetymapd`](https://play.google.com/store/apps/details?id=com.life360.android.safetymapd) | confirmed |
| Samsung Health · Google Health(Fitbit) · Garmin Connect · Withings | [`com.sec.android.app.shealth`](https://play.google.com/store/apps/details?id=com.sec.android.app.shealth) · [`com.fitbit.FitbitMobile`](https://play.google.com/store/apps/details?id=com.fitbit.FitbitMobile) · [`com.garmin.android.apps.connectmobile`](https://play.google.com/store/apps/details?id=com.garmin.android.apps.connectmobile) · [`com.withings.wiscale2`](https://play.google.com/store/apps/details?id=com.withings.wiscale2) | confirmed |
| Google Find Hub(기기 찾기) | [`com.google.android.apps.adm`](https://play.google.com/store/apps/details?id=com.google.android.apps.adm) | confirmed |

**폰 자체(전화) · 기본 막을 앱**
| 앱 | 패키지 | 확인 |
|---|---|---|
| Phone by Google(못 받은 전화 알림) | [`com.google.android.dialer`](https://play.google.com/store/apps/details?id=com.google.android.dialer) | confirmed |
| Google Authenticator(**기본 차단 목록**) | [`com.google.android.apps.authenticator2`](https://play.google.com/store/apps/details?id=com.google.android.apps.authenticator2) | confirmed |
| Microsoft Authenticator(**기본 차단 목록**) | [`com.azure.authenticator`](https://play.google.com/store/apps/details?id=com.azure.authenticator) | confirmed |

**참고(경쟁 · 보조 도구)**: Tasker [`net.dinglisch.android.taskerm`](https://play.google.com/store/apps/details?id=net.dinglisch.android.taskerm) · MacroDroid [`com.arlosoft.macrodroid`](https://play.google.com/store/apps/details?id=com.arlosoft.macrodroid) · Automate [`com.llamalab.automate`](https://play.google.com/store/apps/details?id=com.llamalab.automate) · AutoNotification [`com.joaomgcd.autonotification`](https://play.google.com/store/apps/details?id=com.joaomgcd.autonotification) · IFTTT [`com.ifttt.ifttt`](https://play.google.com/store/apps/details?id=com.ifttt.ifttt) · Home Assistant [`io.homeassistant.companion.android`](https://play.google.com/store/apps/details?id=io.homeassistant.companion.android) · ntfy [`io.heckel.ntfy`](https://play.google.com/store/apps/details?id=io.heckel.ntfy) · Pushbullet [`com.pushbullet.android`](https://play.google.com/store/apps/details?id=com.pushbullet.android) · Pushover [`net.superblock.pushover`](https://play.google.com/store/apps/details?id=net.superblock.pushover) — 모두 confirmed.

### Inferences
- 패키지 이름 확인은 스크립트로 Play 페이지 제목을 읽은 것이다. 같은 작업 폴더를 다른 조사자가 함께 쓰다가 첫 시도가 섞인 일이 있어, **따로 만든 폴더에서 다시 돌린 결과만** 위에 적었다. 레시피에 넣기 전에 CI에서 같은 확인(200 + 제목)을 자동으로 돌리면 앱 이름 변경 · 삭제를 잡을 수 있다.
- FreeStyle Libre처럼 **나라마다 패키지가 다른 앱**이 있다. global 레시피라도 `packages`를 배열로 두고 나라별 변형을 더할 수 있어야 한다.
- Airbnb는 손님 · 호스트가 한 앱이라, "호스트 예약 알림만" 고르려면 **앱 + 알림 채널(channel_id) 또는 제목 낱말**까지 고를 수 있어야 한다(HA 센서가 `channel_id`를 주는 것과 같은 정보 — [HA 문서](https://companion.home-assistant.io/docs/core/sensors/)). 구상 문서 §539의 "앱 + 알림 제목까지 고르기"가 global에서도 필요하다.

### Gaps
- 각 앱 알림의 **실제 글 모양**(예: Stripe "You received a payment of …", Shopify "New order #…")은 공개 1차 출처를 찾지 못했다. 정규식 레시피는 기여자의 합성 예시로 씨앗을 뿌려야 한다.
- Etsy Seller · AdSense · AdMob · Wix Owner · Vrbo 호스트 · Wyze · Reolink · Sentry · OKX의 현재 패키지 이름은 확인하지 못했다.
- 앱마다 알림 채널 ID(`channel_id`) 목록은 조사하지 않았다(실기기에서 HA 센서나 우리 앱 '시험대'로 모아야 함).

---

## 3. 원문 그대로(message.v1) vs 나눠서(transaction · order · parcel)

### Takeaway
**나누기(해석)는 "금액 · 주문 · 택배번호처럼 받는 쪽이 칸으로 쓰는 것"에만** 하고, 나머지는 원문(message.v1)으로 보낸다. global 앱 중 나누기 가치가 큰 것은 PayPal · Stripe · Square · Wise · Revolut · 지갑 앱(→ transaction), Shopify · Amazon Seller · eBay · WooCommerce · Gumroad(→ order), 택배 모아 보기 앱 · 쇼핑 앱 배송 알림(→ parcel)이다.

### Cited Findings
- 셀프호스팅 가계부 쪽은 이미 "알림 · 문자 → 금액 · 통화 · 가맹점 · 카드 · 날짜" 칸을 쓴다(banking-connector), 받는 쪽도 Firefly III · YNAB · Actual · Lunch Money · Notion · Sheets — [banking-connector](https://github.com/georgemihaila/banking-connector)
- 은행 문자는 정규식 + 모르는 모양은 AI로 대체하는 방식이 쓰인다 — [smartMoney](https://github.com/mrahmadt/smartMoney)
- HA는 해석 없이 `package` · `title` · `text` · `channel_id` 등 **원문 칸 그대로**를 넘기고, 판단은 받는 쪽 자동화가 한다 — [HA 문서](https://companion.home-assistant.io/docs/core/sensors/)
- IFTTT 알림 방아쇠도 원문(앱 · 제목 · 본문)만 넘긴다 — [IFTTT Android Device](https://ifttt.com/android_device/details)
- 메신저 알림(MessagingStyle)은 `EXTRA_MESSAGES`에 메시지 묶음이 들어 있고, 한 알림에 남는 메시지 수는 최대 25개(`MAXIMUM_RETAINED_MESSAGES`)다 — [NotificationCompat 참조](https://developer.android.com/reference/androidx/core/app/NotificationCompat)

### Inferences
- **원문(message.v1)이 맞는 것**: 메신저 · 업무 메신저 · 메일 · 일정, 집 카메라 · 초인종 · 스마트홈, 서버 감시 알림, 크리에이터 알림(YouTube Studio 댓글 · 구독), 배달 상태(→ HA 자동화), 숙소 예약 알림(처음에는). 받는 쪽이 사람에게 다시 보여 주거나 단순 방아쇠로만 쓰기 때문이다.
- **나누기가 맞는 것**:
  - `transaction.v1`: PayPal · PayPal Business · Stripe Dashboard · Square POS · Wise · Revolut · Payoneer · Google Wallet · Samsung Wallet · 코인 입금 · Patreon/Gumroad 후원 · 판매 대금. 다만 판매자 앱은 "새 결제 3건" 같은 **요약 알림**을 보낼 수 있어 금액이 늘 들어 있다고 볼 수 없다 → `confidence` 칸 필수.
  - `order.v1`: Shopify · Amazon Seller · eBay · WooCommerce · Gumroad · Etsy. 주문번호 · 금액 · 상품명 정도. 고객 이름 · 주소가 알림에 있을 수 있으므로 **칸별 보내기 끄기**(구상 §4 "덜 보내기")가 기본이어야 한다.
  - `parcel.v1`: AfterShip · 17TRACK(여러 택배사를 한 모양으로 알려 줌) · UPS · FedEx · Amazon Shopping · AliExpress · Temu · SHEIN 배송 알림. 택배번호 · 상태 · 택배사.
- **새 결과 모양이 필요한 것**: 폰 상태(배터리 · 충전 · 살아 있음 · 재부팅)는 문자 · 알림이 아니라 **새 출처**이므로, 구상 §4 규칙대로 `schema` 번호를 올리고 `device.v1` 같은 모양을 따로 정해야 한다. 숙소 예약은 처음엔 message.v1으로 두고, 쓰는 사람이 늘면 `booking.v1`을 검토.
- 메신저 알림은 묶음 메시지 · 요약 알림 때문에 **같은 메시지가 여러 번** 나갈 수 있다(새 메시지가 올 때마다 같은 알림이 갱신되며 이전 메시지들을 다시 담음). message.v1에는 "알림 키 + 메시지 시각"으로 중복을 거르는 규칙이 엔진에 있어야 한다(capcom6 · SmsForwarder의 중복 이슈와 같은 문제).

### Gaps
- Stripe · PayPal · Shopify 등 알림 문구가 언어 설정 · 앱 버전 · 지역에 따라 얼마나 바뀌는지 근거를 못 찾았다.
- WhatsApp 등 실제 앱이 MessagingStyle을 어떻게 채우는지(보낸 사람 번호가 들어 있는지, 이름만 있는지)는 실기기 확인이 필요하다.

---

## 4. 레시피 분류(카테고리) — 수요 근거로 확인

### Takeaway
제안된 분류(돈 · 주문판매 · 배송 · 예약 · 일/메신저 · 집/기기 · 서버 · 폰 상태)는 대체로 근거가 있다. 다만 근거의 무게는 **메신저 · 폰 상태(전화 · 배터리) · 돈 · 집/기기** 쪽이 크고, **주문판매 · 예약 · 서버**는 앱은 있으나 "포워딩해서 쓴다"는 직접 근거가 약하다. 그리고 **"막힌 것 · 기본 제외"(인증번호 등)를 분류에 드러내는 것**이 필요하다.

### Cited Findings
- 돈: Firefly III · YNAB · Actual로 알림 · 문자를 넣는 도구 여럿 — [banking-connector](https://github.com/georgemihaila/banking-connector), [smartMoney](https://github.com/mrahmadt/smartMoney), [firefly-iii-sms-webhook](https://github.com/athphane/firefly-iii-sms-webhook). Play 정책에도 "SMS-based money management(가계부)"가 별도 예외 항목으로 있다 — [Play SMS/통화기록 정책](https://support.google.com/googleplay/android-developer/answer/10208820). SmsForwarder 사용자 글 "기업 은행 입출금 알림 · 잔액 관리" — [#474](https://github.com/pppscn/SmsForwarder/issues/474)
- 메신저 · 일: SmsForwarder 이슈 "通知" 205 · "微信" 100 · QQ · DingTalk · WeCom 알림 전달 사례(#585) — [#585](https://github.com/pppscn/SmsForwarder/issues/585); IFTTT 알림 → Telegram/Slack — [J7bZPnvy](https://ifttt.com/applets/J7bZPnvy-forward-android-notifications-to-telegram-pushbullet-or-slack)
- 폰 상태 · 전화: 이슈 "电量" 47 · "来电" 69 · "未接" 103 — [SmsForwarder 이슈](https://github.com/pppscn/SmsForwarder/issues); heartbeat · 배터리 칸 — [bogkonstantin README](https://github.com/bogkonstantin/android_income_sms_gateway_webhook); `system:ping` — [capcom6 README](https://github.com/capcom6/android-sms-gateway); HA 배터리 · 재부팅 센서 — [HA 문서](https://companion.home-assistant.io/docs/core/sensors/)
- 집 · 기기: IFTTT 알림 → SwitchBot · Smart Life · Homey — [seH4wyU3](https://ifttt.com/applets/seH4wyU3-run-switchbot-scene-when-an-android-notification-arrives), [EvLwqGRn](https://ifttt.com/applets/EvLwqGRn-activate-smart-life-scene-when-specific-app-notification-arrives), [r3rbt7eA](https://ifttt.com/applets/r3rbt7eA-start-a-homey-flow-when-an-android-app-notification-is-received); HA 문서의 음식 배달 예 — [HA 문서](https://companion.home-assistant.io/docs/core/sensors/)
- 기록 · 일지: IFTTT 알림 → Welltory · Amplenote — [BLR8jGuZ](https://ifttt.com/applets/BLR8jGuZ-log-new-android-notifications-to-welltory), [pmuHjfDE](https://ifttt.com/applets/pmuHjfDE-add-android-notifications-as-amplenote-bullet-items)
- 크리에이터: IFTTT 알림 → Streamer.bot — [yh8e95T3](https://ifttt.com/applets/yh8e95T3-run-streamer-bot-action-when-android-notification-is-received)
- 인증번호(제외 대상): 이슈 "验证码" 91, 보조폰 용도 — [SmsForwarder](https://github.com/pppscn/SmsForwarder); HA 문서 예시 "SMS 2FA codes" — [HA 문서](https://companion.home-assistant.io/docs/core/sensors/)

### Inferences
- "배송"은 global에서는 택배사보다 **모아 보기 앱(AfterShip · 17TRACK)과 쇼핑 앱(Amazon · AliExpress · Temu · SHEIN)** 이 중심이다. 택배사 자체는 나라별 조사로 넘긴다.
- "주문 · 판매"와 "돈"은 판매자에게는 한 흐름(주문 → 결제 → 정산)이다. 화면에서는 따로 보이되, 레시피 묶음("가게 주인 세트")으로 같이 고를 수 있으면 좋다.
- "건강 · 가족"(혈당계 경보 · 약 알림 · 가족 위치)은 수요가 있을 법하지만 매우 민감하다. 분류에 넣되 **강한 경고 + 기본 숨김**이 맞다(근거는 §5 Gaps).
- "일감(운전 · 배달 기사)"은 수익 기록(돈)과 콜 알림(메시지)이 섞인다. 콜 알림을 서버로 보내 **자동 수락 봇**에 쓰는 것은 각 플랫폼 약관 위반 소지가 있어 레시피로 권하지 않는 편이 안전하다(약관 원문은 확인 안 함 → Gaps).

### Gaps
- 주문판매 · 예약 · 서버 감시 알림을 "폰 알림에서 포워딩해" 쓴다는 직접 사례(포럼 글 · 이슈)는 찾지 못했다. 이 영역은 보통 그 서비스의 webhook/API가 더 낫다 — 폰 알림 레시피의 자리는 "API가 없거나 막힌 개인 · 작은 가게"다(추론).
- Uber · Bolt · Grab 약관에서 알림 자동 처리 금지 조항은 확인하지 않았다.

---

## 5. 위험과 기본 제외(인증번호 · 플랫폼 제한 · 정책 · 남의 개인정보 · 알림 모양 문제)

### Takeaway
1) **인증번호(OTP)는 안드로이드가 단계적으로 막고 있다** — 15: 알림 읽기에서 가림, 16: 잠금화면에서 가림, 17: 문자 읽기를 3시간 늦춤. 우리 앱은 OTP를 기본으로 빼야 하고, "OTP 보내기" 레시피는 만들지 않는 것이 맞다.
2) **가림 판정이 OTP만이 아니다** — 샤오미 HyperOS에서 "충전 1000위안" 같은 금액 알림도 가려진 사례가 있다. 은행 레시피에도 영향.
3) **Play 스토어**: 문자 권한으로 "사용자가 정한 URL로 포워딩"은 허용 예외에 없다. 사이드로드(F-Droid · GitHub)는 Android 13+ '제한된 설정', 15의 확인 절차, 2026년 개발자 인증 요구를 넘어야 한다.

### Cited Findings

**Android 15 — 민감한 알림 가림**
- Android 15는 2FA 코드가 든 알림을 민감한 것으로 보고, `RECEIVE_SENSITIVE_NOTIFICATIONS` 권한(보호 수준 role|signature, 일반 앱은 못 받음)이 없는 알림 리스너에는 내용을 가린다. 판정은 Android System Intelligence가 한다고 보도됨 — [검색 요약: Android Authority](https://www.androidauthority.com/android-15-sensitive-notifications-3416414) (원문 열기는 403, 2차 출처 → likely)
- 실제 영향: KDE Connect가 Android 15에서 문자 OTP 알림 대신 **"Sensitive notification content hidden"** 만 받음(2024-10-21 보고). 개발자는 이 권한을 쓸 수 없다고 답했고, adb로 권한을 강제로 주는 우회와 **"Enhanced notifications" 끄기**(스마트 답장 등도 같이 꺼짐) 우회가 논의됨. 상태 RESOLVED UPSTREAM — [KDE Bug 495146](https://bugs.kde.org/show_bug.cgi?id=495146)
- adb 우회 명령 `adb shell cmd appops set --user 0 <PACKAGE> RECEIVE_SENSITIVE_NOTIFICATIONS allow`가 기사에 소개됨 — [검색 요약](https://androidauthority.com/android-15-two-factor-authentication-codes-3492585) (likely)
- Microsoft Phone Link의 알림 미러링도 영향을 받았다고 보도 — [검색 결과 제목: Yahoo Tech](https://tech.yahoo.com/articles/microsoft-phone-restores-sensitive-notification-191847825.html) (likely, 본문 미확인)
- **SmsForwarder 실제 사례**: HyperOS에서 인증번호 포워딩이 "隐藏敏感信息"로 바뀜(#651, 2025-08-29) — [#651](https://github.com/pppscn/SmsForwarder/issues/651); QQ · DingTalk · WeCom 알림이 늘 "已隐藏敏感通知内容"로(#585, 2025-02-14) — [#585](https://github.com/pppscn/SmsForwarder/issues/585); **Xiaomi 12S · HyperOS 3.0.4.0에서 Alipay · 메일 알림 중 "충전 1000위안" 이상 금액이 든 것이 "已隐藏敏感通知"로 바뀜**(#761, 2026-07-17, 늘 그런 것은 아님) — [#761](https://github.com/pppscn/SmsForwarder/issues/761)

**Android 16 — 잠금화면 OTP 가림**
- Android 16은 OTP가 든 알림 내용을 잠금화면에서 자동으로 가린다(2025-05 구글 확인 보도) — [검색 요약: Android Authority](https://www.androidauthority.com/android-16-sensitive-notifications-lock-screen-3501564) (likely). 알림 리스너 쪽 변화는 이 출처에 없음.

**Android 17 — 문자 OTP 3시간 지연 (공식 문서, confirmed)**
- **모든 앱**(대상 API와 무관): WebOTP 형식 문자는 도메인 확인으로 정해진 받는 앱이 아니면 **3시간 뒤에야** 읽힌다. 그동안 `SMS_RECEIVED_ACTION` 방송이 보류되고 SMS 저장소 조회에서도 빠진다. SMS Retriever 형식은 이전 판부터 같은 3시간 지연 — [Behavior changes: all apps (Android 17)](https://developer.android.com/about/versions/17/behavior-changes-all)
- **API 37 이상을 대상으로 한 앱**: WebOTP · Retriever 형식이 아닌 **일반 OTP 문자**도 3시간 지연. 기본 SMS 앱 · 어시스턴트 앱 · 연결 기기 동반 앱 등은 예외 — [Behavior changes: apps targeting Android 17](https://developer.android.com/about/versions/17/behavior-changes-17)
- 구글은 OTP를 어떻게 판별하는지 밝히지 않는다는 지적 — [ecorpit 블로그](https://ecorpit.com/android-17-sms-otp-auto-read-india-2027/) (2차 출처). 같은 글은 Android 17 출시일을 2026-06-16로 적음(공식 확인 안 함).

**Google Play 정책**
- SMS · 통화기록 권한은 기본 SMS/전화/어시스턴트 앱이거나 예외 목록에 들 때만. 예외: 스미싱 방지, 백업 · 복원, 발신자 확인 · 스팸 차단, **연결 기기 동반 앱**, **기기 간 동기화 · 전송**, **기기 자동화(사용자가 정한 여러 단계 자동화)**, 기업 보관 · CRM(회사 로그인 필요), 차량, 긴급 알림, Cell Broadcast, **SMS 기반 금융 거래**, **SMS 기반 가계부**. "SMS 포워딩"은 이름 있는 예외가 아니다. 금지: SMS 기반 시장 조사, 성향 분석, 데이터 판매, 가계부 · 대출 앱이 금융 외 문자를 빼내는 것 — [Play 정책 10208820](https://support.google.com/googleplay/android-developer/answer/10208820)
- 2027-01-27부터 통화로 계정 인증하는 용도는 `READ_CALL_LOG` 허용 용도에서 빠진다 — [같은 페이지](https://support.google.com/googleplay/android-developer/answer/10208820)
- "사용자가 정한 URL로 문자 포워딩"은 정책상 Play에 올릴 수 없다는 개발자 판단 — [bogkonstantin README](https://github.com/bogkonstantin/android_income_sms_gateway_webhook)
- `NotificationListenerService` 자체를 다루는 Play 정책 · 신고서는 찾지 못했다(접근성 API는 신고서가 있고, 속이거나 신고 안 한 사용은 정지될 수 있다고 함) — [Play 도움말 검색 결과](https://support.google.com/googleplay/android-developer/answer/10964491) (Gaps 참고)

**사이드로드 · 설치 경로**
- Android 13 '제한된 설정': 앱 스토어 설치 API(세션 방식)가 아닌 경로로 깐 앱은 **접근성 · 알림 리스너**를 바로 못 켠다. 설정 > 앱 > ⋮ > "제한된 설정 허용"으로 풀 수 있다 — [Kaspersky](https://kaspersky.com/blog/android-restricted-settings/49991), [cleanbrowsing 안내](https://cleanbrowsing.org/support/mobile/disable-restricted-settings-android)
- Android 15: CDD가 정한 제한 목록에 알림 리스너 · 접근성 · 기기 관리자에 더해 **SMS 런타임 권한, 기본 SMS/전화 역할**까지 들어감. 출처를 믿을 수 없는 앱에는 "Enhanced Confirmation Mode" 확인 창 — [검색 요약: Android Authority 3481098](https://androidauthority.com/android-15-restricted-settings-sideloading-3481098), [3436697](https://www.androidauthority.com/android-15-enhanced-confirmation-mode-3436697) (likely). SmsForwarder에도 "Android 15에서 문자 권한을 켤 수 없음" 이슈 — [#593](https://github.com/pppscn/SmsForwarder/issues/593)
- 2026-09부터 인증된 안드로이드 기기에는 **인증된 개발자가 등록한 앱만** 설치되게 한다는 구글 계획에 F-Droid가 반대 공개서한(2026-02-24). 사이드로드용 "고급 절차"가 그 전에 나오지 않는다고 F-Droid는 주장 — [F-Droid 공개서한](https://f-droid.org/en/2026/02/24/open-letter-opposing-developer-verification.html) (2026-12 현재 시행 상태는 미확인)

**RCS · 알림 모양 · 내용 숨김**
- RCS는 문자(SMS) 경로로 오지 않아 SMS 포워더가 못 받는다: bogkonstantin은 RCS 끄기를 권하고(README), RCS 지원 요청(#46), SmsForwarder "RCS 문자 못 보냄"(#627) — [bogkonstantin README](https://github.com/bogkonstantin/android_income_sms_gateway_webhook), [#627](https://github.com/pppscn/SmsForwarder/issues/627)
- 묶음 알림: Android 7.0+에서 묶음 요약 알림의 글은 화면에 안 보이고 자식 알림의 조각이 보인다. 앱이 묶지 않아도 시스템이 자동으로 묶을 수 있다 — [Create a group of notifications](https://developer.android.com/training/notify-user/group.html)
- MessagingStyle 알림은 메시지 묶음을 `EXTRA_MESSAGES`로 담고, 최대 25개만 남긴다 — [NotificationCompat](https://developer.android.com/reference/androidx/core/app/NotificationCompat)
- 앱 스스로 알림 내용을 숨기는 설정: Signal은 알림에 "이름과 메시지 / 이름만"(Android에서는 "이름도 메시지도 없음"까지) 고를 수 있어, 리스너가 받는 글도 그만큼 줄어든다 — [Signal 지원 문서](https://support.signal.org/hc/en-us/articles/360043273491-Notification-Options), [EFF 2026-04](https://www.eff.org/deeplinks/2026/04/how-push-notifications-can-betray-your-privacy-and-what-do-about-it)
- HA도 알림 센서에 **허용 목록**을 강하게 권하며, 없으면 배터리를 많이 쓴다고 경고 — [HA 문서](https://companion.home-assistant.io/docs/core/sensors/)

### Inferences
- **기본 제외 목록(제안)** — 레시피 엔진에 앱 공통으로:
  1. OTP · 인증번호 문자/알림(낱말 · 숫자 모양 · 플랫폼이 가린 "Sensitive notification content hidden" 자리표시 글 포함). 가려진 글은 **보내지 말고 기록만**(받는 서버를 헷갈리게 하지 않도록).
  2. 인증 앱 알림(Google Authenticator · Microsoft Authenticator 등) — 패키지 차단 목록.
  3. 비밀번호 재설정 링크 · 로그인 확인 링크 메일/문자.
  4. 은행 승인 요청(pushTAN · "이 결제를 승인하시겠습니까?" 류) — 승인 버튼이 달린 알림은 내용만 보내더라도 사기 · 원격 승인 유도에 쓰일 수 있음.
  5. 결제 앱 · 은행 앱의 "보안 경고 · 새 기기 로그인" 알림.
- **OTP 수요(1위)는 레시피로 받지 않는다.** 플랫폼이 15 · 17에서 이미 막고 있고, 우리 앱이 기본 SMS 앱 · 동반 앱이 아닌 한 Android 17+에서는 3시간 늦게 와서 쓸모도 없다(대상 API 37 이상일 때). 대신 "보조폰 인증번호는 Google 메시지 웹 · 기본 SMS 앱의 기기 간 기능을 쓰세요" 같은 안내가 정직하다.
- **은행 레시피에 대한 경고(중요)**: #761처럼 OEM 판정기가 **큰 금액 알림을 '민감'으로 가리는** 일이 있으면, 입금 레시피가 조용히 금액 없는 글을 받게 된다. 엔진이 "가려진 알림" 비율을 기록해 이용자에게 보여 주고, 같은 거래를 **문자 경로로도** 받을 수 있게(구상 §4-8의 중복 처리와 함께) 두는 것이 안전하다. 문자 경로는 Android 17의 OTP 지연 대상이 "OTP가 든 문자"라 입금 문자는 영향이 없어야 하지만, 판정 방식이 공개되지 않아 오판 가능성은 남는다.
- **RCS 구멍은 global 레시피 1순위 후보다.** RCS가 켜진 폰에서는 은행 · 택배 · 판매 '문자'도 RCS로 올 수 있어 SMS 경로가 놓친다. Google 메시지(`com.google.android.apps.messaging`) 알림을 읽는 레시피가 이것을 메운다. 단, 같은 글이 SMS와 알림 둘로 들어오면 중복 처리가 필요하다.
- **남의 개인정보**: 메신저 포워딩은 이용자 본인이 아니라 **대화 상대의 글**을 제3의 서버로 보낸다. 레시피 설명에 "상대의 동의 · 그 나라 법(통신비밀 · 개인정보)을 확인하라"는 문구와, 기본값으로 **본문 대신 '누구에게서 왔는지 + 앱'만** 보내는 선택을 두는 것이 안전하다. WhatsApp 등 약관상 자동화 제한 가능성도 있다(약관 원문 미확인).
- **Play 배포 전략 추론**: 문자 읽기를 넣으면 Play 예외에 딱 맞는 항목이 없다("기기 자동화"나 "SMS 가계부"로 신청할 여지는 있으나 승인 근거 없음). 알림 읽기만 쓰는 판(문자 권한 없음)은 Play에 올릴 여지가 크고, 문자까지 읽는 판은 F-Droid · GitHub로 — 두 판 빌드가 현실적이다. 사이드로드 판은 '제한된 설정 허용' 안내 화면이 필수다.
- 알림 글이 잘리는 문제: `android.text`만 읽으면 긴 글이 잘릴 수 있어 `android.bigText` · `EXTRA_MESSAGES`도 함께 읽어야 한다(HA 센서 속성 목록에 bigText가 없는 것도 같은 한계로 보임 — 추론).

### Gaps
- Android 15 민감 알림 판정이 Pixel(Android System Intelligence)만인지, 삼성 · 샤오미 등 모든 제조사에 같은지 1차 출처로 확인하지 못했다(샤오미는 SmsForwarder 이슈로 영향 확인, 삼성은 미확인).
- 판정이 OTP 외에 **금액 · 금융 내용**까지 가리는지 공식 설명은 없다(#761 한 건만 있음).
- `NotificationListenerService`를 쓰는 앱에 대한 Google Play 정책 · 신고서 요구는 찾지 못했다.
- 구글 개발자 인증(2026-09~) 실제 시행 범위와 날짜, F-Droid 앱에 미치는 영향은 2026-12 기준으로 확인하지 못했다.
- 메신저 포워딩의 나라별 법적 문제(통신비밀보호 등)는 조사 범위 밖.
- Opsgenie 서비스 종료 계획 여부는 확인하지 못했다(레시피에 넣기 전 확인 필요).

---

## 6. 결론 — (a) global 레시피 상위 20 · (b) 분류 체계 제안

### Takeaway
처음 내놓을 global 레시피는 **"원문으로 바로 쓸 수 있고, 수요 근거가 있고, 위험이 낮은 것"** 순으로 고른다. 1~6위는 나라와 상관없이 첫날부터 쓸모 있는 것(문자 · RCS · 메신저 · 전화 · 폰 상태), 7~14위는 돈 · 주문 · 배송 나누기, 15~20위는 집 · 서버 · 예약 · 크리에이터 · 일감.

### Cited Findings
- 순위의 근거는 위 1~5절의 출처들이다: 쓰임새(§1 — [SmsForwarder](https://github.com/pppscn/SmsForwarder), [bogkonstantin](https://github.com/bogkonstantin/android_income_sms_gateway_webhook), [HA](https://companion.home-assistant.io/docs/core/sensors/), [IFTTT](https://ifttt.com/android_device/details)), 패키지(§2 — 각 Play 페이지), 위험(§5 — [Android 17 공식](https://developer.android.com/about/versions/17/behavior-changes-all), [KDE 495146](https://bugs.kde.org/show_bug.cgi?id=495146), [Play 정책](https://support.google.com/googleplay/android-developer/answer/10208820)).

### Inferences

**(a) global 레시피 상위 20 (제안)**

| # | 레시피 id(제안) | 누구에게 | 출처(문자 / 앱 패키지) | 결과 모양 | 근거 |
|---|---|---|---|---|---|
| 1 | `global.sms.selected` | 모든 사람 · 보조폰 | 문자: 고른 보낸 번호 · 낱말 (**OTP 자동 제외**) | raw.v1 | 강함(§1) |
| 2 | `global.rcs.google-messages` | RCS가 켜진 폰 | `com.google.android.apps.messaging` 알림 | message.v1 | 강함(RCS 이슈 §5) |
| 3 | `global.call.missed` | 보조폰 · 가게 전화 | `com.google.android.dialer` 알림(통화기록 권한 없이) — 삼성 다이얼러는 미확인 | message.v1 | 강함(未接 103 · 来电 69) |
| 4 | `global.device.status` | 서랍 속 보조폰 · 가게 폰 | 앱 자체: 배터리 부족 · 충전 끊김 · 살아 있음(주기) · 재부팅 | **device.v1(새 모양)** | 강함(电量 47 · heartbeat) |
| 5 | `global.messenger.chat` | 기록 · 보관 · 다른 곳에서 보기 | WhatsApp · Telegram · Signal · Messenger · LINE · Viber · WeChat · KakaoTalk · Discord · Instagram | message.v1 (본문 끄기 선택) | 강함(通知 205 · 微信 100) |
| 6 | `global.messenger.business-inbox` | 작은 가게(손님 문의 모으기) | `com.whatsapp.w4b` · Instagram · Messenger | message.v1 | 중간(추론) |
| 7 | `global.pay.paypal` | 프리랜서 · 작은 판매자 | `com.paypal.android.p2pmobile` · `com.paypal.merchant.client` | transaction.v1 | 중간(가계부 도구 흐름, 앱 확인) |
| 8 | `global.pay.stripe` | 인디 개발자 · SaaS | `com.stripe.android.dashboard` | transaction.v1 | 중간(추론) |
| 9 | `global.pay.square-pos` | 오프라인 가게 | `com.squareup` | transaction.v1 | 중간(추론) |
| 10 | `global.wallet.transfers` | 해외 송금 · 디지털 노마드 | Wise · Revolut · Payoneer | transaction.v1 | 중간(가계부 흐름) |
| 11 | `global.wallet.tap-to-pay` | 지출 기록(가계부) | Google Wallet · Samsung Wallet | transaction.v1 | 중간(banking-connector 흐름) |
| 12 | `global.shop.new-order` | 온라인 판매자 | Shopify · Amazon Seller · eBay · WooCommerce · Gumroad | order.v1 | 중간(추론, 입금바로와 같은 생각) |
| 13 | `global.parcel.tracker-apps` | 해외 직구 · 택배 많이 받는 사람 | AfterShip · 17TRACK · UPS · FedEx | parcel.v1 | 중간(추론) |
| 14 | `global.parcel.shopping-apps` | 사는 사람 | Amazon Shopping · AliExpress · Temu · SHEIN | parcel.v1 (주문 알림은 order.v1) | 중간(추론) |
| 15 | `global.work.inbox` | 직장인 · 팀 | Slack · Teams · Gmail · Outlook · Google Chat · Google Calendar · Zoom | message.v1 | 중간(IFTTT → Slack 등) |
| 16 | `global.home.camera-doorbell` | 집 · 가게 감시 | Ring · Nest · Google Home · EZVIZ · Hik-Connect · Arlo · Xiaomi Home · Tuya/Smart Life · SmartThings | message.v1 | 중간(IFTTT 스마트홈 애플릿) |
| 17 | `global.ops.alerts` | 개발자 · 운영자 | UptimeRobot · PagerDuty · Opsgenie · Grafana · Datadog · AWS Console · Google Cloud · GitHub | message.v1 | 약함(추론 — 보통 그 서비스 webhook이 나음) |
| 18 | `global.delivery.food-status` | 스마트홈(배달 도착 → 불 켜기) | Uber Eats · DoorDash · Deliveroo · Glovo · Wolt | message.v1 | 중간(HA 문서 예시) |
| 19 | `global.host.bookings` | 숙소 주인 | Airbnb(호스트 알림만 — 채널/제목 거르기) · Pulse for Booking.com | message.v1 → 나중에 booking.v1 | 약함(추론) |
| 20 | `global.creator.earnings` | 크리에이터 · 방송인 | YouTube Studio · Twitch · Patreon · Gumroad · Play Console | message.v1 (Patreon/Gumroad 판매는 transaction.v1) | 약함~중간(IFTTT Streamer.bot) |

순위 밖 후보(요청 오면): `global.gig.earnings`(Uber Driver · Bolt · Grab · Lyft · DoorDash Dasher · Instacart Shopper — 수익 기록만, 콜 자동 수락 용도는 권하지 않음), `global.crypto.deposits`(Binance · Coinbase · Bybit · Kraken — 입금 알림만, 보안 경고 알림 제외), `global.health.caregiver`(Dexcom · Medisafe · Life360 — 민감, 기본 숨김), `global.log.all-notifications`(모든 알림 일지 — 배터리 · 개인정보 경고).

**기본 차단(레시피 아님, 엔진 공통)**: OTP · 인증번호, 인증 앱(`com.google.android.apps.authenticator2` · `com.azure.authenticator`), 비밀번호 재설정 · 로그인 링크, pushTAN · 결제 승인 요청, 보안 경고, 플랫폼이 가린 "Sensitive notification content hidden" 글.

**(b) 분류 체계 제안 (8개 + 제외 1)**

| # | 분류(쉬운 이름) | 영어 키(제안) | 담는 것 | 주 결과 모양 | 수요 근거 |
|---|---|---|---|---|---|
| 1 | 돈 들어옴 · 나감 | `money` | 은행 · 카드(나라별), PayPal · Stripe · Square · Wise · Revolut · 지갑 · 코인 입금 · 일감 수익 | transaction.v1 | 강함 |
| 2 | 주문 · 판매 | `orders` | 판매자 앱 새 주문 · 취소 · 정산, 크리에이터 판매 · 후원 | order.v1 / transaction.v1 | 중간 |
| 3 | 배송 | `parcels` | 택배사(나라별) · 모아 보기 앱 · 쇼핑 앱 배송 · 음식 배달 상태 | parcel.v1 / message.v1 | 중간 |
| 4 | 예약 · 손님 | `bookings` | 숙소 · 식당 · 병원 예약, 손님 문의(WhatsApp Business) | message.v1 → booking.v1 | 약함~중간 |
| 5 | 메신저 · 일 | `messages` | 메신저, 메일, 업무 메신저, 일정 | message.v1 | 강함 |
| 6 | 집 · 기기 | `home` | 카메라 · 초인종 · 센서 · 스마트홈 · 자동차 | message.v1 | 중간 |
| 7 | 서버 · 감시 | `ops` | 서버 장애 · 당직 · 클라우드 비용 경보 · GitHub | message.v1 | 약함 |
| 8 | 폰 상태 · 전화 | `phone` | 못 받은 전화, RCS 구멍 메우기, 배터리 · 충전 · 살아 있음 · 재부팅 | device.v1 / message.v1 | 강함 |
| (선택) 9 | 가족 · 건강 | `care` | 혈당계 경보 · 약 알림 · 가족 위치 (기본 숨김, 강한 경고) | message.v1 | 근거 약함 · 민감 |
| 제외 | 보내지 않는 것 | `blocked` | 인증번호 · 인증 앱 · 비밀번호 재설정 · 결제 승인 · 보안 경고 | — | 플랫폼(§5)과 같은 방향 |

- "일감(운전 · 배달 기사)"은 따로 두지 않고 돈(수익)과 메신저(콜 알림)로 나누는 편이 단순하다.
- 화면에서는 분류 아래 **"나라: 공통 / 한국 / 일본 / 미국 …"** 을 두면, global 레시피(공통)와 나라별 레시피가 한 목록에 섞이지 않는다(구상 §4 "나라마다 추천 목록"과 맞음).

### Gaps
- 순위의 "중간 · 약함" 항목 다수는 "포워딩해서 쓴다"는 직접 사례가 아니라 앱 존재 + 비슷한 흐름(가계부 · 스마트홈)에서 끌어낸 추론이다. 첫 공개 뒤 '레시피 제안하기'와 추천 수로 순위를 고쳐야 한다.
- 각 레시피의 정규식 씨앗(알림 글 예시)은 이 조사에서 모으지 못했다.
