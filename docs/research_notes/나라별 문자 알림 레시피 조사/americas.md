# 아메리카 대륙 문자·앱 알림 레시피 조사 (미국·캐나다·브라질·멕시코·아르헨티나·콜롬비아·칠레·페루·과테말라)

조사일: 2026-12-19. 이 문서의 모든 예시 문장은 **합성(가짜) 예시**이며 실제 개인 정보는 없다.
확신도 표기: **확인됨**(공식 페이지·규제 기관 문서·Google Play 목록을 직접 받아 봄) / **유력**(실제 알림을 보고 썼다고 밝힌 공개 소스 코드, 또는 여러 곳이 일치) / **미확인**(한 곳의 제3자 자료이거나 근거 없음).
Google Play 패키지 이름은 2026-12-19에 `play.google.com/store/apps/details?id=<id>&hl=en` 페이지를 직접 받아 제목이 맞는지 본 것만 "확인됨"으로 적었다. 웹 검색 한도가 조사 중간에 바닥나서, 뒤쪽 일부 항목(법률·택배 단축번호 등)은 빈칸(Gaps)으로 남겼다.

---

## 1. 미국·캐나다: 은행·카드 알림, 개인 간 송금, 소상공인·배달·긱워커, 택배·집 보안 — 어떤 레시피가 가능한가

### Takeaway
미국 은행 문자 알림은 은행마다 **단축번호(short code)가 여러 개**이고, 공식 페이지에 "거래 알림 번호"가 잘 나오지 않는다(체이스 공식 페이지에도 24273은 없다). 그래서 단축번호만으로 고르지 말고 **보낸 번호 + 문장 모양**을 같이 봐야 한다. 개인 간 송금(Zelle 독립 앱은 2025-04-01 종료)·마켓 판매·배달 주문·택배·집 보안은 **앱 푸시**가 중심이라, 패키지 이름은 확인됐지만 알림 문장 모양은 대부분 아직 실제 폰 표본이 필요하다.

### Cited Findings

**미국 은행·카드 문자(SMS) 단축번호와 문장 모양**
- 체이스 공식 문자 안내 페이지가 밝힌 번호: 사기·계정 보안 28107·36640·72166, 강화 계정 알림 74869, 계정 안내·납부 알림 870473·64840·55985·35603·24546·23175, **일회용 코드(OTP) 652056·301528·242733·60969**, 카드 서비스 63202·85640 등. 이 페이지에는 "거래 알림" 번호가 따로 없고 **24273도 없다** (확인됨) — [Chase self-service text messages](https://www.chase.com/digital/resources/privacy-security/security/self-service-text-messages.html)
- 체이스 24273: 제3자 단축번호 목록은 "체이스 계좌·거래 알림, BAL/HIST 문자 뱅킹" 번호라고 적었다 — [textingworld 24273](https://textingworld.com/short-code/usa/24273.html), [CreditDonkey](https://www.creditdonkey.com/chase-text-balance.html). 오픈소스 가계부 PennyWise도 체이스 발신자를 `24273`으로 받는다. 문장 모양: `Card Name: You made a $9.17 transaction with TACO BELL on Mar 17, 2026 at 1:56 PM ET.`, 환불 `A $X.XX refund was posted…` (유력) — [PennyWise ChaseBankParser](https://github.com/sarim2000/pennywiseai-tracker/blob/HEAD/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank/ChaseBankParser.kt)
- 웰스파고: 단축번호 **93557(WELLS)** 가 문자 알림과 문자 뱅킹 둘 다에 쓰인다. 가입은 93557에서 온 문자에 `YES ENROLL`로 답한다. 휴대폰 번호는 최대 4개 (확인됨) — [Wells Fargo alerts FAQ](https://www.wellsfargo.com/help/online-banking/alerts-faqs/), [text banking](https://www.wellsfargo.com/biz/checking/quickstart/text-banking)
- 뱅크오브아메리카: 73981은 SafePass **일회용 비밀번호용**이라는 제3자 자료뿐 (미확인, 레시피에서는 제외 대상) — [textingworld 73981](https://textingworld.com/short-code/usa/73981.html), [Incogni](https://blog.incogni.com/73981-text-message/). 거래 알림 번호는 자료끼리 다르다(39833, 81336 등이 사기 경고 블로그에 각각 나옴) (미확인) — [MalwareTips](https://malwaretips.com/blogs/bofa-notice-transaction-was-declined-scam/). BofA 공식 알림 페이지는 번호를 적지 않는다 — [BofA alerts](https://info.bankofamerica.com/en/digital-banking/alerts)
- 씨티: 발신 `692484`, 예 `Citi Alert: A $3.01 transaction was made at BP#1234E on card ending in 1234. View details at citi.com/citimobileapp` (유력) — [PennyWise CitiBankParser](https://github.com/sarim2000/pennywiseai-tracker/blob/HEAD/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank/CitiBankParser.kt), [테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/HEAD/parser-core/src/test/kotlin/TestCitiBankParser.kt)
- 디스커버: 발신 `347268`, 예 `Discover Card Alert: A transaction of $25.00 at WWW.XXX.ORG on February 21, 2025. No Action needed. … Text STOP to end` (유력) — [PennyWise DiscoverCardParser](https://github.com/sarim2000/pennywiseai-tracker/blob/HEAD/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank/DiscoverCardParser.kt), [테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/HEAD/parser-core/src/test/kotlin/TestDiscoverCardParser.kt)
- 네이비 페더럴 신용조합(NFCU): 발신 `21398`, 예 `NFCU: Transaction for $3.26 was approved on debit card 1234 at Google One at 08:19 PM EDT on 05/06/25.Txt STOP to opt-out.` — `was declined`(거절)는 거래로 세지 않는다 (유력) — [PennyWise NavyFederalParser](https://github.com/sarim2000/pennywiseai-tracker/blob/HEAD/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank/NavyFederalParser.kt), [테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/HEAD/parser-core/src/test/kotlin/TestNavyFederalParser.kt)
- 헌팅턴: 발신 `446622`, 예 `Huntington Heads Up. We processed a debit card withdrawal: $25.00 at Bob Inc. Acct CK0000 has a $10.12 bal (10/19/25 5:43 AM ET).` — 잔액까지 들어 있다. 헌팅턴 **앱 푸시도 문자와 같은 문장**이라고 적혀 있다 (유력) — [PennyWise HuntingtonBankParser](https://github.com/sarim2000/pennywiseai-tracker/blob/HEAD/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank/HuntingtonBankParser.kt), [LosandWin BankNotificationConfig](https://github.com/C4t-eyex/LosandWin/blob/HEAD/app/src/main/java/com/pennywiseai/tracker/data/notification/BankNotificationConfig.kt)
- 찰스 슈왑: PennyWise가 `24465`를 쓰지만 주석이 "Typical DLT sender ID"(인도식 표현)라 근거가 약하다 (미확인) — [PennyWise CharlesSchwabParser](https://github.com/sarim2000/pennywiseai-tracker/blob/HEAD/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank/CharlesSchwabParser.kt)
- 캐피털원·아멕스 미국 문자 번호와 모양은 찾지 못했다(PennyWise의 AMEX 파서는 인도용 `INR` 문장) — [PennyWise AMEXBankParser](https://github.com/sarim2000/pennywiseai-tracker/blob/HEAD/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank/AMEXBankParser.kt)

**캐나다: Interac e-Transfer와 은행**
- Interac e-Transfer 받는 사람은 이메일 또는 문자로 알림을 받는다. 문자 단축번호는 기존 **100001**에 더해 **100002**도 쓰인다. Autodeposit(자동 입금)을 켜면 "돈을 받았다"는 알림만 오고, 안 켜면 받을지 직접 고른다. "돈은 이메일·문자로 오가지 않는다 — 알림일 뿐" (확인됨) — [Interac e-Transfer FAQ](https://www.interac.ca/en/resources/personal-resources/personal-faq/interac-e-transfer/)
- RBC: e-Transfer는 이메일 또는 문자로 받고, 링크로 입금한다. Autodeposit이면 보낸 사람과 금액이 적힌 알림이 따로 온다 (확인됨) — [RBC how to receive](https://www.rbcroyalbank.com/ways-to-bank/tutorials/send-and-receive-money/how-to-receive-interac-e-transfer.html), [RBC Autodeposit](https://www.rbcroyalbank.com/dms/payments/autodeposit/index.html)
- Interac은 기대하지 않은 "돈 보냈다" 알림을 의심하라고 경고한다(가짜 알림 존재) — [Interac FAQ](https://www.interac.ca/en/resources/personal-resources/personal-faq/interac-e-transfer/)

**개인 간 송금(P2P)**
- Zelle 독립 앱은 **2025-04-01 종료**. Zelle 자체는 2,200곳 넘는 은행·신용조합 앱 안에서 계속된다. 독립 앱 거래는 전체의 약 2%였다 (확인됨, 2025년 정보) — [Kiplinger](https://www.kiplinger.com/personal-finance/banking/zelle-app-shut-down-why-zelle-discontinued-its-app), [Banking Dive](https://www.bankingdive.com/news/early-warning-services-drops-zelle-stand-alone-app/744115/). Play에서 `com.zellepay.zelle`은 404 (확인됨) — [Play](https://play.google.com/store/apps/details?id=com.zellepay.zelle)
- Cash App: 처음 보내는 사람의 돈은 잔액에 넣기 전에 **승인**이 필요할 수 있다 → "받았다" 알림 ≠ 바로 쓸 수 있는 돈 (확인됨) — [Cash App help 1111](https://cash.app/help/1111-receiving-a-payment)
- Venmo는 개발자용 웹훅(내가 만든 앱에 한해)이 있지만, 어떤 사건이 오는지는 확인 못 함 — [Venmo webhooks](https://venmo.com/docs/webhooks)
- Venmo·Cash App·PayPal의 "paid you / sent you" 정확한 알림 문장은 공식·공개 소스 어디에서도 확인하지 못했다(GitHub 코드 검색 0건) (미확인)

**소상공인·마켓 판매**
- Shopify 앱은 새 주문 때 "Cha-Ching" 소리를 낸다. 안드로이드에서는 앱 업데이트 뒤 소리가 기본음으로 바뀌었다는 사용자 보고가 여럿이고, 앱의 Orders 알림 설정에서 소리를 다시 고른다 (유력, 커뮤니티) — [Shopify Community](https://community.shopify.com/t/ca-ching-notification-sound-for-shopify-sales/125497). 브라우저용 유료 주문 소리 앱도 따로 있다 — [Cha-Ching: Order Notifications](https://apps.shopify.com/order-cha-ching)
- 주문 알림 **문장 모양**(Shopify·Etsy·eBay·Amazon Seller·Poshmark·Mercari·Depop·OfferUp·TikTok Shop)은 공개 자료에서 찾지 못했다 (미확인)

**택배**
- USPS 문자 조회: 송장번호를 **28777(2USPS)** 로 보내면 최신 상태가 답장으로 온다 (확인됨) — [USPS Text Tracking](https://www.usps.com/text-tracking/welcome.htm)
- USPS Informed Delivery 앱이 따로 있다: `com.usps.id45833` (확인됨) — [Play](https://play.google.com/store/apps/details?id=com.usps.id45833)

**미국·캐나다 앱 패키지 이름 (모두 2026-12-19 Play 목록 제목으로 확인됨)**

| 분류 | 앱 (Play 제목) | 패키지 |
|---|---|---|
| 은행 | Chase Mobile | [`com.chase.sig.android`](https://play.google.com/store/apps/details?id=com.chase.sig.android) |
| 은행 | Bank of America Mobile Banking | [`com.infonow.bofa`](https://play.google.com/store/apps/details?id=com.infonow.bofa) |
| 은행 | Wells Fargo Mobile | [`com.wf.wellsfargomobile`](https://play.google.com/store/apps/details?id=com.wf.wellsfargomobile) |
| 은행 | Capital One Mobile | [`com.konylabs.capitalone`](https://play.google.com/store/apps/details?id=com.konylabs.capitalone) |
| 은행 | Citi Mobile | [`com.citi.citimobile`](https://play.google.com/store/apps/details?id=com.citi.citimobile) |
| 카드 | Amex | [`com.americanexpress.android.acctsvcs.us`](https://play.google.com/store/apps/details?id=com.americanexpress.android.acctsvcs.us) |
| 카드 | Discover Mobile | [`com.discoverfinancial.mobile`](https://play.google.com/store/apps/details?id=com.discoverfinancial.mobile) |
| 신용조합 | Navy Federal Credit Union | [`com.navyfederal.android`](https://play.google.com/store/apps/details?id=com.navyfederal.android) |
| 은행 | USAA Mobile | [`com.usaa.mobile.android.usaa`](https://play.google.com/store/apps/details?id=com.usaa.mobile.android.usaa) |
| 은행 | Chime | [`com.onedebit.chime`](https://play.google.com/store/apps/details?id=com.onedebit.chime) |
| 은행 | Ally / SoFi / U.S. Bank / PNC / TD Bank (US) | [`com.ally.MobileBanking`](https://play.google.com/store/apps/details?id=com.ally.MobileBanking), [`com.sofi.mobile`](https://play.google.com/store/apps/details?id=com.sofi.mobile), [`com.usbank.mobilebanking`](https://play.google.com/store/apps/details?id=com.usbank.mobilebanking), [`com.pnc.ecommerce.mobile`](https://play.google.com/store/apps/details?id=com.pnc.ecommerce.mobile), [`com.tdbank`](https://play.google.com/store/apps/details?id=com.tdbank) |
| P2P | Venmo / Cash App / PayPal | [`com.venmo`](https://play.google.com/store/apps/details?id=com.venmo), [`com.squareup.cash`](https://play.google.com/store/apps/details?id=com.squareup.cash), [`com.paypal.android.p2pmobile`](https://play.google.com/store/apps/details?id=com.paypal.android.p2pmobile) |
| POS | Square Point of Sale / Square Dashboard | [`com.squareup`](https://play.google.com/store/apps/details?id=com.squareup), [`com.squareup.dashboard`](https://play.google.com/store/apps/details?id=com.squareup.dashboard) |
| POS | Clover Go - Dashboard & POS | [`clover.companion.app`](https://play.google.com/store/apps/details?id=clover.companion.app) |
| 마켓 | Shopify | [`com.shopify.mobile`](https://play.google.com/store/apps/details?id=com.shopify.mobile) |
| 마켓 | Etsy Seller: Manage Your Shop (판매자) / Etsy (구매자) | [`com.etsy.butter.sell_on_etsy`](https://play.google.com/store/apps/details?id=com.etsy.butter.sell_on_etsy), [`com.etsy.android`](https://play.google.com/store/apps/details?id=com.etsy.android) |
| 마켓 | eBay / Amazon Seller / Poshmark / Mercari / Depop / OfferUp / TikTok Shop Seller Center | [`com.ebay.mobile`](https://play.google.com/store/apps/details?id=com.ebay.mobile), [`com.amazon.sellermobile.android`](https://play.google.com/store/apps/details?id=com.amazon.sellermobile.android), [`com.poshmark.app`](https://play.google.com/store/apps/details?id=com.poshmark.app), [`com.mercariapp.mercari`](https://play.google.com/store/apps/details?id=com.mercariapp.mercari), [`com.depop`](https://play.google.com/store/apps/details?id=com.depop), [`com.offerup`](https://play.google.com/store/apps/details?id=com.offerup), [`com.tiktokshop.seller`](https://play.google.com/store/apps/details?id=com.tiktokshop.seller) |
| 마켓 | Facebook (Marketplace는 이 앱 안) | [`com.facebook.katana`](https://play.google.com/store/apps/details?id=com.facebook.katana) |
| 음식점 | DoorDash Order Manager / DoorDash - Business Manager | [`com.dd.ddmerchant`](https://play.google.com/store/apps/details?id=com.dd.ddmerchant), [`com.doordash.android.merchant.portal`](https://play.google.com/store/apps/details?id=com.doordash.android.merchant.portal) |
| 음식점 | Uber Eats Order Manager / Uber Eats Manager | [`com.uber.restaurants`](https://play.google.com/store/apps/details?id=com.uber.restaurants), [`com.uber.restaurantmanager`](https://play.google.com/store/apps/details?id=com.uber.restaurantmanager) |
| 음식점 | Grubhub for Restaurants / Toast Now | [`com.grubhub.android.gfr`](https://play.google.com/store/apps/details?id=com.grubhub.android.gfr), [`com.toasttab.toastoperator`](https://play.google.com/store/apps/details?id=com.toasttab.toastoperator) |
| 긱워커 | Uber Driver / DoorDash Dasher / Lyft Driver / Instacart Shopper / Amazon Flex | [`com.ubercab.driver`](https://play.google.com/store/apps/details?id=com.ubercab.driver), [`com.doordash.driverapp`](https://play.google.com/store/apps/details?id=com.doordash.driverapp), [`com.lyft.android.driver`](https://play.google.com/store/apps/details?id=com.lyft.android.driver), [`com.instacart.shopper`](https://play.google.com/store/apps/details?id=com.instacart.shopper), [`com.amazon.flex.rabbit`](https://play.google.com/store/apps/details?id=com.amazon.flex.rabbit) |
| 택배 | USPS MOBILE / Informed Delivery / UPS / FedEx Mobile / Amazon Shopping | [`com.usps.app`](https://play.google.com/store/apps/details?id=com.usps.app), [`com.usps.id45833`](https://play.google.com/store/apps/details?id=com.usps.id45833), [`com.ups.mobile.android`](https://play.google.com/store/apps/details?id=com.ups.mobile.android), [`com.fedex.ida.android`](https://play.google.com/store/apps/details?id=com.fedex.ida.android), [`com.amazon.mShop.android.shopping`](https://play.google.com/store/apps/details?id=com.amazon.mShop.android.shopping) |
| 집 보안 | Ring / Blink / SimpliSafe / Google Home / Nextdoor | [`com.ringapp`](https://play.google.com/store/apps/details?id=com.ringapp), [`com.immediasemi.android.blink`](https://play.google.com/store/apps/details?id=com.immediasemi.android.blink), [`com.simplisafe.mobile`](https://play.google.com/store/apps/details?id=com.simplisafe.mobile), [`com.google.android.apps.chromecast.app`](https://play.google.com/store/apps/details?id=com.google.android.apps.chromecast.app), [`com.nextdoor`](https://play.google.com/store/apps/details?id=com.nextdoor) |
| 캐나다 은행 | RBC Mobile / TD Canada / Scotiabank / BMO / CIBC / Desjardins / KOHO / Wealthsimple | [`com.rbc.mobile.android`](https://play.google.com/store/apps/details?id=com.rbc.mobile.android), [`com.td`](https://play.google.com/store/apps/details?id=com.td), [`com.scotiabank.banking`](https://play.google.com/store/apps/details?id=com.scotiabank.banking), [`com.bmo.mobile`](https://play.google.com/store/apps/details?id=com.bmo.mobile), [`com.cibc.android.mobi`](https://play.google.com/store/apps/details?id=com.cibc.android.mobi), [`com.desjardins.mobile`](https://play.google.com/store/apps/details?id=com.desjardins.mobile), [`ca.koho`](https://play.google.com/store/apps/details?id=ca.koho), [`com.wealthsimple.trade`](https://play.google.com/store/apps/details?id=com.wealthsimple.trade) |
| 공통 | Google Messages / WhatsApp / WhatsApp Business / Google Wallet | [`com.google.android.apps.messaging`](https://play.google.com/store/apps/details?id=com.google.android.apps.messaging), [`com.whatsapp`](https://play.google.com/store/apps/details?id=com.whatsapp), [`com.whatsapp.w4b`](https://play.google.com/store/apps/details?id=com.whatsapp.w4b), [`com.google.android.apps.walletnfcrel`](https://play.google.com/store/apps/details?id=com.google.android.apps.walletnfcrel) |

- Play 검색에만 나오고 제목 확인은 안 한 것(미확인): Truist `com.truist.mobile`, Whatnot `com.whatnot_mobile`, Huntington `com.huntington.m`(PennyWise 설정에만 있음).
- 없는 것으로 확인(404): `com.etsy.android.seller`, `com.wealthsimple`, `com.usps`, `com.capitalone.mobile`, `com.chime.android`.

**집계 API(Plaid 등) — 개인이 쓸 수 있나**
- Plaid: **Trial** 무료, 실제 데이터 Item 10개까지, 미국·캐나다만, **2026-04-15 이후** 만든 팀만. **Pay as You Go**는 "개인·1인 개발자에게 알맞다", 최소 지출 없음. 실제 단가는 공개 안 됨(Production 신청 화면에서만 보임). 내 계좌를 개인적으로 쓰는 경우에 대한 언급은 없다 (확인됨) — [Plaid pricing](https://plaid.com/pricing/index.html.md), [Plaid billing docs](https://plaid.com/docs/account/billing/)
- Teller(미국): "독립 개발자와 시제품 팀에게 무료", 실제 연결 100개까지. 그 뒤 거래 내역은 연결당 월 $0.30 (확인됨) — [teller.io](https://teller.io/)
- SimpleFIN Bridge(미국): 월 $1.50 또는 연 $15, 기관 25곳·앱 25개까지. 예전에는 은행당 월 50센트였다는 옛 페이지도 있다 — [SimpleFIN Bridge](https://bridge.simplefin.org), [옛 가격 페이지](https://bridge.simplefin.org/simple)
- 오픈소스 가계부 Actual Budget(★약 30.9k, MIT)이 SimpleFIN(미국)과 Pluggy(브라질)를 은행 연동으로 이미 붙였다 — [Actual SimpleFIN 문서](https://github.com/actualbudget/actual/blob/HEAD/packages/docs/docs/advanced/bank-sync/simplefin.md), [Actual Pluggy 문서](https://github.com/actualbudget/actual/blob/HEAD/packages/docs/docs/advanced/bank-sync/pluggyai.md)

### Inferences
- 미국 개인 가계부(은행·카드 거래)만 보면 **SimpleFIN 연 $15** 같은 길이 이미 있어서, 이 앱의 "은행 거래 저장" 레시피 가치는 한국보다 낮다. 이 앱이 더 나은 곳은 (1) **즉시성**(문자·푸시는 바로 옴), (2) **집계 API가 잘 못 잡는 곳** — Venmo·Cash App·PayPal 같은 P2P 받은 돈, 마켓 주문, 배달 주문, 택배, 집 보안 알림, (3) 은행 로그인을 남에게 맡기기 싫은 사람. (집계 API의 지연·P2P 누락 정도는 이번에 자료로 확인하지 못했으니 추정이다.)
- 미국 은행 레시피는 **보낸 번호 목록을 길게 두되, 문장 시작말(`Citi Alert:`, `NFCU:`, `Discover Card Alert:`, `Huntington Heads Up.`, 체이스는 `<카드이름>: You made a`)로 다시 확인**해야 한다. 체이스처럼 OTP 번호가 공식 목록에 따로 있는 곳은 그 번호를 **기본 제외 목록**에 넣는다.
- Zelle은 "Zelle 앱" 레시피가 아니라 **은행 앱별 레시피 안의 Zelle 문장**으로 다뤄야 한다(독립 앱이 없음).
- Interac 레시피는 문자(100001/100002) + 은행 앱 푸시 둘 다. Autodeposit 여부에 따라 "받을지 고르세요" 알림과 "입금됐어요" 알림이 다르므로 `direction=in`은 입금 확정 문장에만 붙여야 한다.
- 받은 돈 알림은 가게 주인이 "결제 확인"에 쓰는 일이 많을 텐데, Cash App의 승인 대기처럼 **알림 = 입금 확정이 아닌** 경우가 있어 레시피 설명에 적어 둬야 한다.

### Gaps
- 체이스·BofA·캐피털원·아멕스의 **거래 알림 전용** 단축번호를 공식 자료로 확인하지 못했다(체이스 공식 페이지에도 24273 없음).
- Venmo·Cash App·PayPal·Zelle(은행 앱 안)·Square·Clover·Shopify·Etsy("Cha-ching" 소리 포함)·eBay·Amazon Seller·Poshmark·Mercari·Depop·DoorDash/Uber Eats/Grubhub/Toast·Uber Driver/Dasher 수입·USPS Informed Delivery·UPS·FedEx·Amazon 배송·Ring/Blink 알림의 **정확한 문장**은 공개 자료에서 찾지 못했다 → 실제 폰 표본이 필요하다.
- UPS·FedEx·Amazon 배송 문자 단축번호, Canada Post 앱 패키지 이름은 검색 한도 때문에 확인하지 못했다.
- 캐나다 은행(RBC·TD·Scotiabank 등)의 앱 푸시·문자 문장 모양은 찾지 못했다.

---

## 2. 브라질: Pix 받음 알림, 카드 단말기, 마켓·배달·택배, Open Finance와의 비교

### Takeaway
브라질은 **Pix 받음 앱 푸시**가 가장 값진 레시피다. 은행 앱 패키지 이름은 모두 확인됐고, 공개 프로젝트(pingo-android)의 규칙 파일에서 누뱅크·인테르·이타우의 Pix 받음 문장 모양을 얻었다(유력). Open Finance Brasil은 금융기관만 직접 쓸 수 있고 개인·소상공인은 중개 회사(Pluggy·Belvo 등)를 거쳐야 해서, 실시간 Pix 확인에는 알림 전달이 훨씬 싸고 빠르다.

### Cited Findings

**Pix·카드 알림 문장 모양 (pingo-android `regras-v2.json`, 유력)**
pingo-android는 기관별로 `ancoras`(꼭 있어야 하는 말) · `exclusoes`(있으면 버림, 예: `negada`) · `extracoes`(`{valor}` 같은 자리표시 틀) · `ruido`(광고 잡음 목록)를 JSON으로 두고, 앱이 규칙을 **HTTP로 내려받아 갱신**한다(`AtualizadorDeRegras`). 광고 잡음에 "Orange Friday", "GTA 6" 같은 실제 광고 문구가 들어 있어 실제 알림에서 쓴 것으로 보인다 — [regras-v2.json](https://github.com/oDaviML/pingo-android/blob/HEAD/core/parser/src/main/resources/regras/regras-v2.json), [저장소](https://github.com/oDaviML/pingo-android) (★0, 라이선스 없음, 2026-10 생성)
- 누뱅크 받음: `Você recebeu uma transferência de R$ {valor} de {nome}` 또는 `Recebemos sua transferência de R$ {valor}` / 카드: `Compra de R$ {valor} APROVADA em {가맹점} para … cartão com final {4자리}`
- 인테르 Pix 받음: `{nome} te enviou um Pix de R$ {valor} creditado na sua conta final …`
- 이타우 Pix 받음: 제목 `Pix recebido`, 본문 `Você recebeu R$ {valor} de {nome}, CPF …` / 보냄: `Pix enviado`, `Você enviou R$ {valor} para {nome}, CPF …` / 카드: `Compra aprovada de R$ {valor} em {가맹점} no dia {일시}` (달러는 `Compra aprovada de USD …`)
- 메르카도 파고(BR): 지출 `Você pagou R$ {valor} para {가맹점}`, `Debitamos R$ {valor} da sua conta`
- 합성 예시(가짜): 제목 `Pix recebido` / 본문 `Você recebeu R$ 1.250,50 de FULANO DE TAL, CPF ***.123.456-**` → `transaction.v1 {institution: itau, direction: in, amount: 1250.50, currency: BRL, counterparty: "FULANO DE TAL"}`
- 다른 공개 앱들도 같은 열쇠말을 쓴다: `pix recebido`, `transferência recebida`, `recebeu um pix`; 거절·취소 말(`negada`, `recusada`, `estorno`, `cancelada`)과 토큰·비밀번호·카드 배송 알림은 버린다 — [CardControl bank-notification-parser](https://github.com/kauankelvin7/CardControl/blob/HEAD/.agents/skills/bank-notification-parser/SKILL.md) (MIT, ★0)
- 금액은 `R$ 1.250,50`(점=천 단위, 쉼표=소수) — [CardControl](https://github.com/kauankelvin7/CardControl/blob/HEAD/.agents/skills/bank-notification-parser/SKILL.md)

**브라질 앱 패키지 이름 (Play 제목으로 확인됨)**

| 분류 | 앱 | 패키지 |
|---|---|---|
| 은행 | Nu (누뱅크, 브라질·멕시코·콜롬비아 같은 패키지) | [`com.nu.production`](https://play.google.com/store/apps/details?id=com.nu.production) |
| 은행 | Banco Itaú / BB / Bradesco / Bradesco Cartões | [`com.itau`](https://play.google.com/store/apps/details?id=com.itau), [`br.com.bb.android`](https://play.google.com/store/apps/details?id=br.com.bb.android), [`com.bradesco`](https://play.google.com/store/apps/details?id=com.bradesco), [`br.com.bradesco.cartoes`](https://play.google.com/store/apps/details?id=br.com.bradesco.cartoes) |
| 은행 | CAIXA / CAIXA Tem / Cartões CAIXA | [`br.com.gabba.Caixa`](https://play.google.com/store/apps/details?id=br.com.gabba.Caixa), [`br.gov.caixa.tem`](https://play.google.com/store/apps/details?id=br.gov.caixa.tem), [`br.gov.caixa.cartoes`](https://play.google.com/store/apps/details?id=br.gov.caixa.cartoes) |
| 은행 | Inter / C6 / PicPay / Mercado Pago / PagBank / Santander Brasil | [`br.com.intermedium`](https://play.google.com/store/apps/details?id=br.com.intermedium), [`com.c6bank.app`](https://play.google.com/store/apps/details?id=com.c6bank.app), [`com.picpay`](https://play.google.com/store/apps/details?id=com.picpay), [`com.mercadopago.wallet`](https://play.google.com/store/apps/details?id=com.mercadopago.wallet), [`br.com.uol.ps.myaccount`](https://play.google.com/store/apps/details?id=br.com.uol.ps.myaccount), [`com.santander.app`](https://play.google.com/store/apps/details?id=com.santander.app) |
| 카드 단말기(maquininha) | Stone / Ton / Cielo / InfinitePay / SumUp Business | [`co.stone.banking.mobile.flagship`](https://play.google.com/store/apps/details?id=co.stone.banking.mobile.flagship), [`br.com.stone.ton`](https://play.google.com/store/apps/details?id=br.com.stone.ton), [`br.com.mobicare.cielo`](https://play.google.com/store/apps/details?id=br.com.mobicare.cielo), [`io.cloudwalk.infinitepaydash`](https://play.google.com/store/apps/details?id=io.cloudwalk.infinitepaydash), [`com.kaching.merchant`](https://play.google.com/store/apps/details?id=com.kaching.merchant) |
| 마켓 | Mercado Libre / Shopee / Shopee Seller Center / Magalu | [`com.mercadolibre`](https://play.google.com/store/apps/details?id=com.mercadolibre), [`com.shopee.br`](https://play.google.com/store/apps/details?id=com.shopee.br), [`com.shopee.shopeeseller`](https://play.google.com/store/apps/details?id=com.shopee.shopeeseller), [`com.luizalabs.mlapp`](https://play.google.com/store/apps/details?id=com.luizalabs.mlapp) |
| 음식 | iFood(손님) / iFood para Parceiros(가게) | [`br.com.brainweb.ifood`](https://play.google.com/store/apps/details?id=br.com.brainweb.ifood), [`br.com.ifood.partner`](https://play.google.com/store/apps/details?id=br.com.ifood.partner) |
| 택배 | Correios / Loggi / myJadlog | [`br.com.correios.preatendimento`](https://play.google.com/store/apps/details?id=br.com.correios.preatendimento), [`com.loggi.client`](https://play.google.com/store/apps/details?id=com.loggi.client), [`com.dpdgroup.chatbot.jadlog.prod`](https://play.google.com/store/apps/details?id=com.dpdgroup.chatbot.jadlog.prod) |

- 다른 프로젝트가 쓰는데 Play에 **없는** 것(404): `com.itaucard.activity`, `br.com.santander.way` — CardControl 허용 목록에 들어 있지만 지금은 없는 패키지다 — [Play](https://play.google.com/store/apps/details?id=com.itaucard.activity), [CardControl](https://github.com/kauankelvin7/CardControl/blob/HEAD/.agents/skills/bank-notification-parser/SKILL.md)

**Open Finance Brasil과 집계 회사**
- 규제된 Open Finance 데이터는 **금융기관만** 직접 받을 수 있고, 개인이나 비금융 회사는 핀테크 중개사를 거친다 — [SBC 논문(ERBD)](https://sol.sbc.org.br/index.php/erbd/article/download/35411/35200)
- Pluggy의 "Meu Pluggy"로 시험할 수 있지만, 각 사용자가 먼저 Meu Pluggy에 가입해 계좌를 이어야 한다 — 같은 출처
- 한 개발자 글: Pluggy 약 월 R$2,500, Belvo 약 월 R$6,000, Tecnospeed 가입 R$1,500 + 월 R$540 (날짜·근거 없는 한 사람의 글, 미확인) — [TabNews](https://www.tabnews.com.br/GuilhermeVieira/estou-desenvolvendo-um-app-de-financas-pessoais-e-nao-consigo-pagar-o-open-finance-pluggy-r2-5k-mes-belvo-r6k-mes-tecnospeed-r1-5k-de-entrada-r540)
- Actual Budget는 Pluggy 계정을 만들어 브라질 은행을 잇는 방법을 문서로 둔다 — [Actual Pluggy 문서](https://github.com/actualbudget/actual/blob/HEAD/packages/docs/docs/advanced/bank-sync/pluggyai.md)
- Belvo는 멕시코·브라질 대상, 영업 문의 중심(B2B로 보임), 가격은 첫 페이지에 없다 — [belvo.com](https://belvo.com/)

**누뱅크 Pix 지연 사례**
- 2026년에 누뱅크에서 "Pix를 받았는데 잔액에 안 들어왔다"는 장애가 여러 번 있었다(4월·7월) — [Canaltech](https://canaltech.com.br/apps/recebeu-pix-no-nubank-e-o-dinheiro-nao-caiu-clientes-relatam-problema-no-app/), [Tecnoblog](https://tecnoblog.net/noticias/clientes-do-nubank-dizem-que-pix-nao-cai-na-conta-nesta-quinta-23/)
- 누뱅크는 사기범이 Pix **예약** 영수증을 실제 송금 영수증처럼 보내기도 한다고 경고한다 — [Nubank blog](https://blog.nubank.com.br/golpe-do-pix-como-evitar/)

### Inferences
- 브라질 1순위 레시피는 "**Pix 받음 → 내 서버**"(가게 주인의 결제 확인·가계부). 손님이 보여주는 영수증 화면이 아니라 **내 폰에 온 은행 앱 알림**을 근거로 삼는다는 점이 사기 방지 가치다.
- Open Finance는 개인이 직접 못 쓰고 중개사 비용이 소상공인에게 크다(금액은 미확인). 그래서 브라질은 미국보다 알림 전달 레시피의 가치가 높다.
- pingo-android의 "자리표시 틀(`R$ {valor} de {nome}`) + 꼭 있어야 할 말 + 버릴 말 + 광고 잡음 목록 + 원격 갱신"은 우리 레시피 파일 설계와 거의 같다. 정규식 대신 **틀 문법**을 두면 기여자가 쓰기 쉽다(채택 여부는 결정 필요).
- 같은 누뱅크라도 문장이 두 가지 이상("Você recebeu…", "Recebemos sua…")이라, 레시피 하나에 **여러 틀**을 넣을 수 있어야 한다.

### Gaps
- BB·브라데스코·카이샤·C6·PicPay·PagBank·산탄데르의 Pix 받음 문장, 단말기(Stone·Ton·Cielo·InfinitePay·SumUp) 판매 알림, 메르카도 리브레·쇼피·마갈루 판매 알림, iFood para Parceiros 새 주문 알림, Correios·Loggi·Jadlog 배송 알림 문장은 찾지 못했다.
- 브라질 은행들의 **문자(SMS)** 발신 번호는 찾지 못했다(브라질은 앱 푸시가 중심인지도 자료로 확인 못 함).
- Pluggy·Belvo 공식 가격, Meu Pluggy를 개인이 내 계좌용으로 계속 공짜로 쓸 수 있는지는 확인 못 했다.
- LGPD(브라질 개인정보법)의 구체 조항은 이번에 자료를 못 받았다(아래 6번 참고).

---

## 3. 멕시코·아르헨티나·콜롬비아·칠레·페루·과테말라: 나라별 알림 출처와 문장 모양

### Takeaway
페루(야페·플린)와 콜롬비아(네키·다비플라타·Bre-B)는 **가게 주인이 받은 돈 알림을 소리로 읽어 주거나 서버로 보내는** 공개 프로젝트가 2026년에만 여럿 생겼을 만큼 수요가 뚜렷하다. 멕시코는 카드 사용 알림 모양은 일부 확인됐지만 SPEI 받음 알림은 아직 실제 표본이 없다. 칠레는 이체 알림이 **이메일**로 오는 경우가 많아 Gmail 알림을 함께 봐야 한다. 과테말라의 pilaz-bundles는 "웹사이트에서 베낀 식별자는 다 틀렸다"는 값진 교훈을 남겼다.

### Cited Findings

**멕시코**
- 패키지(확인됨): BBVA México [`com.bancomer.mbanking`](https://play.google.com/store/apps/details?id=com.bancomer.mbanking), Banorte Movil [`org.microemu.android.model.common.VTUserApplicationBNRTMB`](https://play.google.com/store/apps/details?id=org.microemu.android.model.common.VTUserApplicationBNRTMB)(이름이 특이하니 추측 금지의 좋은 예), Santander México [`mx.bancosantander.supermovil`](https://play.google.com/store/apps/details?id=mx.bancosantander.supermovil), App Banamex [`com.citibanamex.banamexmobile`](https://play.google.com/store/apps/details?id=com.citibanamex.banamexmobile), Banco Azteca [`mx.com.bancoazteca.bazdigitalmovil`](https://play.google.com/store/apps/details?id=mx.com.bancoazteca.bazdigitalmovil), Spin Premia(OXXO) [`com.digitalfemsa_spinplus`](https://play.google.com/store/apps/details?id=com.digitalfemsa_spinplus), Clip(단말기) [`com.payclip.clip`](https://play.google.com/store/apps/details?id=com.payclip.clip), Nu·Mercado Pago는 위와 같은 패키지
- 누 멕시코 카드: 제목 `Compra aprobada por $155.00` / 본문 `Compraste en {가맹점} con tu tarjeta por $155.00`. BBVA: 제목 `Compra en` / 본문 `COMPRA TDC EN {가맹점} $276.00 15 mayo 02:19h` (유력, **2024-05 자료라 오래됨**) — [notifications_to_ynab 예시](https://github.com/davidojedalopez/notifications_to_ynab/blob/HEAD/docs/notification-examples.md) (★0, 라이선스 없음, 마지막 2024-05)
- 멕시코 프로젝트 afp는 파서마다 근거 수준(`REAL_REVIEWED`, `AWAITING_REAL_NOTICE` 등)을 붙인다. BBVA **입금(abono) 알림은 아직 실제 표본 대기**, 누 계좌 이체·메르카도 파고 카드 결제·환불은 실제 검토 완료. Gmail(`com.google.android.gm`)도 수집 출처로 둔다 — [afp captureParsers.ts](https://github.com/minnica/afp/blob/HEAD/src/lib/captureParsers.ts), [captureSourcePolicy.ts](https://github.com/minnica/afp/blob/HEAD/src/lib/captureSourcePolicy.ts)
- **Google Wallet 탭 결제 알림**은 은행을 가리지 않는 공통 출처: 멕시코 `MXN 123.45 con Nu Mastercard Gold ••1234` 모양(afp), 과테말라에서는 첫 줄 가맹점 + `GTQ 12.34 with … ••1234` 모양(pilaz) (유력, 두 프로젝트가 따로 확인) — [afp](https://github.com/minnica/afp/blob/HEAD/src/lib/captureParsers.ts), [pilaz bank_templates.json](https://github.com/MelvynClark/pilaz-bundles/blob/HEAD/bank_templates.json)
- 멕시코 계좌 거래 내역 문서에서는 `SPEI RECIBIDO`가 입금 표시로 쓰이고, 은행 이름이 띄어쓰기 없이 붙기도 한다(`SPEI RECIBIDOSANTANDER`) — 단, 이것은 앱 알림이 아니라 내역·명세서 쪽 자료 — [EduPay bank-parsers-bbva.md](https://github.com/Rodrigo-RP/EduPay/blob/HEAD/.agents/memory/bank-parsers-bbva.md), [Scraping_Bancos_Mx](https://github.com/mau-castro/Scraping_Bancos_Mx/blob/HEAD/Scraping_Bancos_MX/Funciones_Banorte.py)

**아르헨티나**
- 패키지(확인됨): Ualá [`ar.com.bancar.uala`](https://play.google.com/store/apps/details?id=ar.com.bancar.uala), Brubank [`com.brubank`](https://play.google.com/store/apps/details?id=com.brubank), MODO [`com.playdigital.modo`](https://play.google.com/store/apps/details?id=com.playdigital.modo), Cuenta DNI [`ar.com.bancoprovincia.CuentaDNI`](https://play.google.com/store/apps/details?id=ar.com.bancoprovincia.CuentaDNI), Cuenta DNI 가게용(Play 제목 표기 "Cuenta DNI Cobrots") [`ar.com.bancoprovincia.CuentaDNIcomercios`](https://play.google.com/store/apps/details?id=ar.com.bancoprovincia.CuentaDNIcomercios), Galicia [`com.mosync.app_Banco_Galicia`](https://play.google.com/store/apps/details?id=com.mosync.app_Banco_Galicia), Mercado Pago(위와 같음)
- Naranja X `com.tarjetanaranja.ncuenta`는 Play 검색 결과엔 나왔지만 상세 페이지는 404 (미확인) — [Play](https://play.google.com/store/apps/details?id=com.tarjetanaranja.ncuenta)
- 아르헨티나 받은 돈 알림 문장(메르카도 파고 "Recibiste…", Ualá, Brubank, MODO)은 공개 코드에서 찾지 못했다.

**콜롬비아**
- 패키지(확인됨): Nequi Colombia [`com.nequi.MobileApp`](https://play.google.com/store/apps/details?id=com.nequi.MobileApp), **Nequi Negocios** [`com.nequi.negocios`](https://play.google.com/store/apps/details?id=com.nequi.negocios), DaviPlata [`com.davivienda.daviplataapp`](https://play.google.com/store/apps/details?id=com.davivienda.daviplataapp), Mi Bancolombia [`co.com.bancolombia.personas.superapp`](https://play.google.com/store/apps/details?id=co.com.bancolombia.personas.superapp), Davivienda [`com.davivienda.daviviendaapp`](https://play.google.com/store/apps/details?id=com.davivienda.daviviendaapp)
- 방코롬비아 문자: 콜롬비아 통신규제위원회(CRC) 결의 7585/2024가 단축번호 **85540·85630**을 방코롬비아에 배정 (확인됨) — [CRC 결의 7585](https://www.crcom.gov.co/sites/default/files/normatividad/00007585.pdf), [CRC 후속 답변](https://www.crcom.gov.co/sites/default/files/normatividad/2026504945.pdf). PennyWise는 `87400`·`85540`을 쓴다(87400은 공식 확인 못 함, 유력) — [PennyWise BancolombiaParser](https://github.com/sarim2000/pennywiseai-tracker/blob/HEAD/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank/BancolombiaParser.kt)
- 방코롬비아 문장: 법원 문서에 `Bancolombia le informa Transferencia por…` 모양의 실제 알림이 나온다 — [Rama Judicial 문서](https://www.ramajudicial.gov.co/documents/36158023/109279789/2021-00455-00.pdf/39855bfc-b61c-4148-a971-adb7dd0a2f6e). 최근 모양은 `Transferiste / Compraste / Pagaste / Recibiste $…`, 금액은 `$1.000.000,50`(점=천, 쉼표=소수) (유력) — [PennyWise BancolombiaParser](https://github.com/sarim2000/pennywiseai-tracker/blob/HEAD/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank/BancolombiaParser.kt)
- 네키 문자 발신 `85954`, 예 `Nequi: Pagaste $13300.00 en GOOGLE PLAY YOUTUBE D.`; 거절(`No te alcanzo para pagar`)은 버림. **네키는 Bre-B·충전·공과금 같은 대부분의 움직임을 이메일로 보낸다** (유력) — [LosandWin NequiParser](https://github.com/C4t-eyex/LosandWin/blob/HEAD/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank/NequiParser.kt) (AGPL-3.0, PennyWise 변형)
- Ualá 콜롬비아 문자 발신 `890505·890509·890200·890809` — **다른 회사(OTP·보험·병원)와 같이 쓰는 번호**라서 문장에 "Ualá"가 있어야만 읽는다. 금액에 천 단위 구분이 없다(`$150000`) (유력) — [LosandWin UalaParser](https://github.com/C4t-eyex/LosandWin/blob/HEAD/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank/UalaParser.kt)
- 누 콜롬비아는 거래 문자를 안 보내고 앱 푸시만: `Recibiste 1,00 en tu cuenta` / `Te llegó dinero de NOMBRE APELLIDO con tu llave.`(Bre-B "llave"=키) (유력) — [LosandWin NuParser](https://github.com/C4t-eyex/LosandWin/blob/HEAD/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank/NuParser.kt)
- Bre-B 키를 미끼로 한 가짜 방코롬비아 문자 사기가 돈다(“Bre-B로 이체를 받았으니 승인하라”). 방코롬비아는 문자·이메일·WhatsApp으로 승인을 요구하지 않는다고 밝힘 — [Noticias Caracol](https://www.noticiascaracol.com/economia/alertan-a-usuarios-de-bancolombia-sobre-estafa-con-supuestas-llaves-de-bre-b-llega-mensaje-de-texto-so35)
- 가게용 "받은 돈 소리로 알려 주기" 공개 앱: CantaPagos(네키·다비플라타·방코롬비아, 받은 말 `recibiste`, `te envió`, `te llegó`, `te pasaron`… / 보낸 말 `enviaste`, `pagaste`…; 누·메르카도파고·Ualá는 일부러 막음) — [CantaPagos WalletNotificationParser](https://github.com/Macorreag/CantaPagos/blob/HEAD/app/src/main/java/com/example/parser/WalletNotificationParser.kt) (★0, 라이선스 없음). qr-libre(MIT, ★5)는 **패키지 이름과 설치 출처는 위조 가능**(`adb install -i com.android.vending`)하다며 네키·다비플라타의 **서명 인증서 SHA-256**이 맞을 때만 받는다 — [qr-libre ProviderVerifier](https://github.com/ASSSIE-SAS/qr-libre/blob/HEAD/android/app/src/main/java/co/asssie/qrlibre/notifications/ProviderVerifier.kt)
- 가게용 결제 확인 시스템(Vendix)도 방코롬비아 **이메일** 알림(`Transferencia recibida`, `Recibiste una transferencia`, `Recibiste $… por Bre-B`)을 파싱하는데, 공개된 실제 표본이 없어 시험 자료를 "재구성"했다고 밝힌다 — [Vendix bank-notices README](https://github.com/Rzyfront/Vendix/blob/HEAD/apps/backend/src/domains/store/payment-validation/__fixtures__/bank-notices/README.md)

**칠레**
- 패키지(확인됨): BancoEstado [`net.veritran.becl.prod`](https://play.google.com/store/apps/details?id=net.veritran.becl.prod), MACHBANK [`cl.bci.sismo.mach`](https://play.google.com/store/apps/details?id=cl.bci.sismo.mach), Tenpo [`com.krealo.tenpo`](https://play.google.com/store/apps/details?id=com.krealo.tenpo), 칠레은행 Mi Banco [`cl.bancochile.mi_banco`](https://play.google.com/store/apps/details?id=cl.bancochile.mi_banco)
- 칠레 가계부 프로젝트 el-chanchito는 MACH·Tenpo 거래를 **Gmail IMAP으로 이메일에서** 읽는다(`recibiste una transferencia`) — [el-chanchito ARCHITECTURE.md](https://github.com/fguinez/el-chanchito/blob/HEAD/ARCHITECTURE.md), [mach.py](https://github.com/fguinez/el-chanchito/blob/HEAD/apps/scrapers/scrapers/institutions/mach.py). 다른 프로젝트도 Gmail에서 `"Recibiste una transferencia": "Monto $71.648 Cuenta de origen …"` 모양을 읽는다 — [balance gmail-sync parsers.ts](https://github.com/soypanxo/balance/blob/HEAD/supabase/functions/gmail-sync/parsers.ts)

**페루**
- 패키지(확인됨): Yape [`com.bcp.innovacxion.yapeapp`](https://play.google.com/store/apps/details?id=com.bcp.innovacxion.yapeapp), Banca Móvil BCP [`com.bcp.bank.bcp`](https://play.google.com/store/apps/details?id=com.bcp.bank.bcp), Interbank APP(Plin) [`pe.com.interbank.mobilebanking`](https://play.google.com/store/apps/details?id=pe.com.interbank.mobilebanking), BBVA Perú(Plin) [`com.bbva.nxt_peru`](https://play.google.com/store/apps/details?id=com.bbva.nxt_peru). 제3자 앱 "ya Pague Alerta de Yape y Plin" [`com.yapealert`](https://play.google.com/store/apps/details?id=com.yapealert)이 Play에 있다 → 시장 수요의 증거
- 야페 받음 알림: 제목 `Confirmación de Pago`, 본문 `Yape! NOMBRE APELLIDO te envió un pago por S/ 1`, 이어서 `El cód. de seguridad es: 296`. 옛 모양 `Te yapeó S/ 10.00 de NOMBRE`. BBVA의 Plin: `NOMBRE te plineó S/1 .` (유력, 코드 주석에 "Real" 표본이라 적힘) — [cuadre PaymentParser.kt](https://github.com/S-kkipie/cuadre/blob/HEAD/app/src/main/java/pe/aido/cuadre/core/PaymentParser.kt) (★0, 라이선스 없음)
- 인터뱅크 Plin: `Persona Ejemplo te ha plineado\nS/ 1.00` — 실제 화면 한 번을 옮겨 적은 것뿐이라 "임시"라고 밝힘 — [lyape InterbankPlinParser.kt](https://github.com/Reve7339/lyape/blob/HEAD/app/src/main/java/com/lyape/notification/InterbankPlinParser.kt) (MIT, ★0)
- 합성 예시(가짜): 제목 `Confirmación de Pago` / 본문 `Yape! NOMBRE APELLIDO te envió un pago por S/ 25.50. El cód. de seguridad es: 123` → `transaction.v1 {institution: yape, direction: in, amount: 25.50, currency: PEN, counterparty: "NOMBRE APELLIDO"}`
- 야페의 3자리 **보안 코드**는 보낸 사람 캡처와 받은 사람 알림에 같이 나와 진짜인지 맞춰 보는 용도. 개인 간 야페에만 있고 **사업자 계정 결제에는 없다** — [Peru Retail](https://www.peru-retail.com/yape-lanza-codigo-de-seguridad-para-evitar-yapeos-falsos-como-funciona/), [Mercado Negro](https://mercadonegro.pe/actualidad/yape-previene-transacciones-falsas-con-la-implementacion-de-un-codigo-de-seguridad)
- 사기: `(이름) ha solicitado un pago por S/100`은 **돈을 보낸 게 아니라 돈을 달라는 요청**이다 — [El Popular](https://elpopular.pe/actualidad/consultas-y-tramites/2023/10/12/yape-cual-es-nueva-modalidad-estafa-viene-perjudicando-miles-usuarios-billetera-digital-1100568). 손님 화면을 믿지 말고 내 앱의 내역을 보라 — [América TV](https://www.americatv.com.pe/noticias/util-e-interesante/que-hacer-si-hago-yapeo-error-persona-n522907). 가짜 야페 앱으로 가게를 속이는 수법 보도도 있다 — [Peru Retail 가짜 야페](https://www.peru-retail.com/cuidado-con-el-falso-yape-como-funciona-esta-nueva-modalidad-de-estafa-a-comerciantes/)
- Yape Empresa: 월 5 UIT를 넘는 사업자용, 하루 매출의 2.95% 수수료라는 보도(2024-02, 오래됨, 숫자는 매체마다 다름) — [La República](https://larepublica.pe/economia/2024/02/28/yape-lanza-nueva-version-para-empresas-en-que-consiste-y-cuanto-costara-1871184)
- 우리와 거의 같은 개념의 공개 앱 "Aviso Pagos": 야페·플린·인터뱅크·BBVA 알림을 읽어 **소리로 알리고 JSON으로 POST**, 응답이 없으면 200건까지 쌓아 다시 보냄, 2분 안 같은 알림은 한 번만, 보낸 돈(`enviaste`, `yapeaste`)은 무시, "패키지 이름과 문장은 폰마다 다를 수 있으니 소액 실제 결제로 보정하라"고 안내 — [notificador-pagos LEEME.md](https://github.com/jhuniorgalvesll/notificador-pagos/blob/HEAD/LEEME.md) (★0, 라이선스 없음)

**과테말라: MelvynClark/pilaz-bundles (라이선스 없음, ★0, 2026-08 생성, 마지막 푸시 2026-09-05)**
- Pilaz 앱이 실행 중에 내려받는 공개 JSON 3개: `bank_templates.json`(은행별 정규식), `bank_push_guides.json`(은행 앱 안에서 알림 켜는 메뉴 경로), `bank_directory.json`(**어떤 앱·문자 주소를 은행으로 볼지 허용 목록**) — [README](https://github.com/MelvynClark/pilaz-bundles/blob/HEAD/README.md)
- 파일마다 `formatVersion`(모르는 모양이면 **파일 전체를 거부**하고 APK에 든 복사본 사용)과 `bundleVersion`(더 높을 때만 채택, 내려가지 않음)을 둔다. 셋을 따로 받아 하나가 망가져도 나머지는 산다 — [README](https://github.com/MelvynClark/pilaz-bundles/blob/HEAD/README.md)
- **"패키지 이름 6개를 한 번 추측했는데 6개 다 틀렸고, 알아차리는 데 세 단계가 걸렸다."** 틀린 허용 목록은 오류도 없이 "그 은행은 아직 아무것도 안 보냈다"와 똑같이 보인다. 그래서 항목마다 `source`(실제 폰에서 읽었는지, Play 목록만 봤는지)를 적고, 웹사이트에서 식별자를 쓰지 말라고 못 박는다 — [README](https://github.com/MelvynClark/pilaz-bundles/blob/HEAD/README.md), [bank_directory.json](https://github.com/MelvynClark/pilaz-bundles/blob/HEAD/bank_directory.json)
- 문자 주소 표기 정규화: `"5400 1718"`, `"+502 5400 1718"`, `"54001718"`을 같은 항목으로 본다 — [README](https://github.com/MelvynClark/pilaz-bundles/blob/HEAD/README.md)
- 모든 템플릿에 **`reject`(거절·취소·환불·경품 문구) 필수**: "너무 잘 맞는 템플릿은 실패하는 템플릿보다 나쁘다 — 못 읽은 알림은 다시 시도할 수 있지만, 거절된 결제로 만든 가짜 지출은 사용자가 찾아 지워야 한다." 금액 패턴에는 **통화 표시를 반드시** 넣는다(한 은행이 같은 문장에 `Q.`(케찰)와 `US.`(달러)를 쓰므로) — [README](https://github.com/MelvynClark/pilaz-bundles/blob/HEAD/README.md), [bank_templates.json](https://github.com/MelvynClark/pilaz-bundles/blob/HEAD/bank_templates.json)
- `ignore` 규칙에는 이유(`MARKETING`, `SESSION_ALERT`, `ONE_TIME_PASSWORD`, `STATEMENT`, `INSTALLMENT_PLAN`, `PRODUCT_PROMPT`)를 붙이고, **어떤 템플릿도 못 읽은 알림에만** 적용한다. 무시된 알림도 원문을 남겨 나중에 되돌릴 수 있다. 카드 명세서는 돈으로 세지 않고 **납부 기한만** 읽는다 — [bank_templates.json](https://github.com/MelvynClark/pilaz-bundles/blob/HEAD/bank_templates.json)
- 실제 관찰: BAC·G&T는 **카드 결제가 문자로만** 오고 앱 푸시는 광고·로그인 알림뿐. 가맹점 칸이 고정 폭(25칸)으로 잘려 오므로 "공백 2칸 이상"에서 끊는다(G&T 문자 85건 전부 맞음) — [bank_directory.json](https://github.com/MelvynClark/pilaz-bundles/blob/HEAD/bank_directory.json), [bank_templates.json](https://github.com/MelvynClark/pilaz-bundles/blob/HEAD/bank_templates.json)
- 알림 접근 권한은 은행이 알림을 **보내게** 하지 않는다. 대부분의 은행은 알림이 꺼진 채로 시작하므로 은행 앱 안에서 켜는 안내가 필요한데, 그 메뉴 경로도 **폰에서 직접 읽은 것만** 쓰라고 한다 — [bank_push_guides.json](https://github.com/MelvynClark/pilaz-bundles/blob/HEAD/bank_push_guides.json)
- 과테말라 식별자(pilaz 기록 기준): 앱 — Banco Industrial `gt.com.bi.bienlinea`(실제 폰), BAC `net.bac.sbe.android`(실제 폰, 광고만), Banrural `org.ctk.bancamovil`(Play만), BAM `com.bam.personas`·`com.elementalgeeks.bam`(Play만), G&T `com.bancacel.bancacelweb2`(실제 폰), Promerica `com.digitalgeko.promerica`(실제 폰), Google Wallet. 문자 — BAC 영숫자 `BAC`, G&T `5400 1718`(받으면 `50254001718`), Banco Industrial `+2424`(주로 입금 알림) — [bank_directory.json](https://github.com/MelvynClark/pilaz-bundles/blob/HEAD/bank_directory.json)
- 템플릿 예(정규식 요지): Banco Industrial 입금 `cr[eé]dito\s+por\s+Q\.?\s*([\d,]+…)`, G&T ACH 입금 `transf… ach … cr[eé]dito` + `monto:? Q…`, Promerica 카드 `consumo promerica … monto … quetzales` — [bank_templates.json](https://github.com/MelvynClark/pilaz-bundles/blob/HEAD/bank_templates.json)

### Inferences
- 페루·콜롬비아의 "**가게 결제 확인**" 레시피는 이미 여러 사람이 각자 따로 만들고 있다(대부분 별 0개, 라이선스 없음, 2026년 생성). 레시피를 함께 키우는 공개 목록이 들어갈 자리가 분명하다. 이 프로젝트가 이들의 공통 기반이 될 수 있다.
- 가게 결제 확인 레시피에는 **서명 인증서 확인**(qr-libre 방식)이 있어야 한다. 가짜 야페 앱·가짜 은행 문자 사기가 실제로 있으니, 패키지 이름만 보고 "입금"이라 보내면 사기범이 쓸 수 있다. 레시피 파일에 `signingCertSha256` 칸을 두는 안을 검토할 만하다.
- 같은 단축번호를 여러 회사가 쓰는 경우(Ualá 콜롬비아)가 있으므로 레시피 규칙은 "보낸 번호 **그리고** 회사 이름 문구"를 함께 걸 수 있어야 한다.
- 칠레·콜롬비아(네키 Bre-B)처럼 **이메일로만 오는** 알림은 Gmail 앱 알림(`com.google.android.gm`)의 제목·첫 줄만 보인다. "Gmail 알림 중 보낸 사람이 은행인 것" 레시피를 둘 수 있지만, 본문 전체가 안 보일 수 있다는 한계를 적어야 한다(추정).
- pilaz의 `source` 칸, `reject` 필수, `ignore` 이유 코드, 파일별 판 번호, APK 내장 복사본, 문자 주소 정규화는 우리 레시피 규칙(구상 §4)에 그대로 가져올 만하다.
- 멕시코는 카드 사용 알림은 쉽게 되지만, 가게에게 중요한 **SPEI/CoDi/DiMo 받음**은 실제 표본이 없어 1차 레시피에서는 "원문 그대로 보내기(message.v1/raw)"로 시작하는 편이 안전하다.

### Gaps
- 멕시코 SPEI·CoDi·DiMo 받음 알림 문장(BBVA·Banorte·Santander·Banamex·Nu·Mercado Pago), Clip 판매 알림은 찾지 못했다.
- 아르헨티나 메르카도 파고·Ualá·Brubank·MODO·Cuenta DNI의 받은 돈 알림 문장은 찾지 못했다.
- 다비플라타·네키 **앱 푸시** 받음 문장(SMS가 아닌 것), Bre-B 받음 푸시 문장은 확인하지 못했다.
- 칠레 은행 앱 푸시 문장, 페루 BCP·Scotiabank 알림 문장은 찾지 못했다.
- 과테말라 외 중미(엘살바도르 등)는 범위 밖이지만 PennyWise에 BancoAgricola·BancoCuscatlan 파서가 있다는 것만 확인했다.

---

## 4. 나라별 기존 오픈소스 파서 (링크·라이선스·별·마지막 업데이트)

### Takeaway
아메리카 대륙에서 **규모 있는 오픈소스는 PennyWise(AGPL-3.0, ★649) 하나**이고, 미국 은행 문자 파서 몇 개와 방코롬비아 파서를 갖고 있다. 나머지는 대부분 2026년에 생긴 별 0~5개짜리 개인 프로젝트이며 라이선스가 없는 것이 많아 **코드는 가져올 수 없고 "문장 모양 정보"만 참고**할 수 있다.

### Cited Findings
(별·날짜는 2026-12-19 GitHub API 기준)

| 나라 | 저장소 | 라이선스 | ★ | 마지막 푸시 | 하는 일 |
|---|---|---|---|---|---|
| 세계(미국 일부·콜롬비아 포함) | [sarim2000/pennywiseai-tracker](https://github.com/sarim2000/pennywiseai-tracker) | AGPL-3.0 | 649 | 2026-12-18 | 은행 문자를 기기 안에서 해석. 미국: Chase·Citi·Discover·Navy Federal·Huntington·Charles Schwab, 그리고 파일 이름으로 보아 미국 신용조합인 Old Hickory·AdelFi·Altana FCU 등(내용은 안 열어 봄), 콜롬비아: Bancolombia |
| 콜롬비아 | [C4t-eyex/LosandWin](https://github.com/C4t-eyex/LosandWin) | AGPL-3.0 | 0 | 2026-12-17 | PennyWise 변형: Bancolombia·Nequi·Ualá·Nu 콜롬비아 (문자+푸시) |
| 세계(가계부 클라이언트) | [dreautall/waterfly-iii](https://github.com/dreautall/waterfly-iii) | MIT | 748 | 2026-12-14 | Firefly III용 안드로이드 앱. 매니페스트에 Nequi·BBVA México 등 패키지가 보임(알림 읽기 기능 세부는 확인 못 함) |
| 세계(가계부) | [actualbudget/actual](https://github.com/actualbudget/actual) | MIT | 약 30.9k | 2026-12-18 | 집계 API 연동(SimpleFIN·Pluggy) — 알림 해석기는 아님 |
| 브라질 | [oDaviML/pingo-android](https://github.com/oDaviML/pingo-android) | 없음 | 0 | 2026-12-10 | 누뱅크·인테르·이타우·메르카도파고·Caju 규칙 JSON, 원격 갱신 |
| 브라질 | [kauankelvin7/CardControl](https://github.com/kauankelvin7/CardControl) | MIT | 0 | 2026-11-09 | 카드·Pix 알림 해석, 중복 제거(120초 묶음 해시) |
| 브라질 | [Marco-arch/WheresMyMoney](https://github.com/Marco-arch/WheresMyMoney) | 없음 | 0 | 2026-12-11 | Pix 알림 가계부(시험 중) |
| 멕시코 | [minnica/afp](https://github.com/minnica/afp) | 없음 | 0 | 2026-12-03 | BBVA·Nu·Mercado Pago·Google Wallet·Gmail, 파서마다 근거 수준 표기 |
| 멕시코 | [davidojedalopez/notifications_to_ynab](https://github.com/davidojedalopez/notifications_to_ynab) | 없음 | 0 | 2024-05-18 | 알림 → YNAB (오래됨) |
| 콜롬비아 | [ASSSIE-SAS/qr-libre](https://github.com/ASSSIE-SAS/qr-libre) | MIT | 5 | 2026-12-18 | QR 결제 받음 소리 알림, 서명 인증서 확인 |
| 콜롬비아 | [Macorreag/CantaPagos](https://github.com/Macorreag/CantaPagos) | 없음 | 0 | 2026-11-04 | 네키·다비플라타·방코롬비아 받은 돈 소리 알림 |
| 콜롬비아 | [Hyos332/andioid-bank-packages-colombia](https://github.com/Hyos332/andioid-bank-packages-colombia) | 없음 | 0 | 2025-06-21 | 콜롬비아 은행 패키지 목록 |
| 페루 | [jhuniorgalvesll/notificador-pagos](https://github.com/jhuniorgalvesll/notificador-pagos) | 없음 | 0 | 2026-12-11 | 야페·플린·인터뱅크·BBVA → 소리 + JSON POST |
| 페루 | [S-kkipie/cuadre](https://github.com/S-kkipie/cuadre) | 없음 | 0 | 2026-10-04 | 소상공인 계산대: 야페·플린 실제 결제 확인, 사기 방지 |
| 페루 | [Fabrica-LabsX/Toke](https://github.com/Fabrica-LabsX/Toke) | NOASSERTION | 0 | 2026-12-14 | 야페·플린 받음 실시간 동기화 |
| 페루 | [Reve7339/lyape](https://github.com/Reve7339/lyape) | MIT | 0 | 2026-11-04 | 야페·인터뱅크 플린 → 가게 대시보드, 보수적 해석 |
| 페루 | [yurmont/yape-tracker](https://github.com/yurmont/yape-tracker) | 없음 | 0 | 2026-11-19 | 야페 → Google Sheets |
| 페루 | [carlosorbegoso/yape-hub](https://github.com/carlosorbegoso/yape-hub) | 없음 | 1 | 2026-12-04 | 야페 알림 수집 서버(Quarkus) |
| 칠레 | [fguinez/el-chanchito](https://github.com/fguinez/el-chanchito) | NOASSERTION | 0 | 2026-12-17 | 이메일(IMAP)·웹 스크래핑 가계부 (MACH·Tenpo·BanChile 등) |
| 과테말라 | [MelvynClark/pilaz-bundles](https://github.com/MelvynClark/pilaz-bundles) | 없음 | 0 | 2026-09-05 | 은행 템플릿·허용 목록·알림 켜기 안내 JSON |

- 출처: 각 저장소 GitHub API 메타데이터(위 링크). PennyWise 파서 목록 — [parser-core/bank](https://github.com/sarim2000/pennywiseai-tracker/tree/HEAD/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank)
- 아르헨티나·캐나다·미국 P2P(Venmo·Cash App)용 공개 알림 파서는 GitHub 코드 검색으로 찾지 못했다(검색어: `"paid you" venmo`, `"sent you" "com.squareup.cash"`, `"Interac e-Transfer" deposited`, `"Te transfirieron"` 등 0건).

### Inferences
- PennyWise는 AGPL-3.0이라 **코드를 우리 앱에 섞으면 우리도 AGPL**이 된다(라이선스는 구상 단계 결정 사항). 문장 모양·발신 번호 같은 **사실 정보**를 참고해 우리 레시피·시험 자료를 새로 쓰는 편이 안전하다(법률 판단은 아님).
- 라이선스 없는 저장소(대부분)는 코드를 복사하면 안 된다. 다만 이 사람들은 우리 레시피 목록의 **잠재 기여자**다 — 특히 페루 야페 쪽은 같은 일을 7~8명이 따로 하고 있다.

### Gaps
- waterfly-iii가 알림을 어떻게 거래로 바꾸는지(규칙 형식)는 확인하지 못했다.
- 각 저장소의 표본이 진짜 알림에서 왔는지는 저장소 스스로의 주장에 기댄다.

---

## 5. 주의할 점: OTP 제외, 안드로이드 15 민감 알림 가림, 사기 위조, 개인정보법, 번호 변동

### Takeaway
안드로이드 15부터 **OTP 같은 민감 알림은 일반 알림 읽기 앱에 내용이 가려져** 오므로, OTP는 어차피 못 받고 받아서도 안 된다. 더 큰 위험은 **가짜 알림·가짜 앱**(입금 확인 사기)과 **은행이 번호·문장을 바꿔도 아무 오류 없이 조용히 멈추는 것**이다.

### Cited Findings
- 안드로이드 15: `RECEIVE_SENSITIVE_NOTIFICATIONS` 권한(보호 수준 `role|signature`)이 없는 알림 리스너는 2단계 인증 코드 같은 민감 알림을 읽지 못하고 자리표시 글을 받는다 — [Android Authority](https://www.androidauthority.com/android-15-sensitive-notifications-3416414), [Android Authority 2FA](https://androidauthority.com/android-15-two-factor-authentication-codes-3492585). KDE Connect는 이를 "Sensitive notification content hidden"으로 보고했고, 시험용으로 `adb shell cmd appops set --user 0 <PACKAGE> RECEIVE_SENSITIVE_NOTIFICATIONS allow`가 소개됐다 — [KDE MR 492](https://invent.kde.org/network/kdeconnect-android/-/merge_requests/492), [KDE bug 495146](https://bugs.kde.org/show_bug.cgi?id=495146), [KDE bug 497676](https://bugs.kde.org/show_bug.cgi?id=497676). 민감 여부 판단은 Android System Intelligence가 한다는 글도 있다(중국어 블로그, 유력) — [juejin](https://juejin.cn/post/7428157656257478682)
- 공식 OTP 번호 목록 예: 체이스 OTP 652056·301528·242733·60969 — [Chase](https://www.chase.com/digital/resources/privacy-security/security/self-service-text-messages.html). BofA 73981(SafePass OTP, 미확인) — [textingworld](https://textingworld.com/short-code/usa/73981.html)
- 공개 프로젝트들의 OTP·로그인 제외 규칙: pilaz `ONE_TIME_PASSWORD`·`SESSION_ALERT` — [bank_templates.json](https://github.com/MelvynClark/pilaz-bundles/blob/HEAD/bank_templates.json); CardControl `c[oó]digo|token|senha provisória|segurança…` — [CardControl](https://github.com/kauankelvin7/CardControl/blob/HEAD/.agents/skills/bank-notification-parser/SKILL.md); PennyWise Chase `otp|verification code|security code` — [ChaseBankParser](https://github.com/sarim2000/pennywiseai-tracker/blob/HEAD/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank/ChaseBankParser.kt)
- 위조: 패키지 이름·설치 출처는 위조 가능 → 서명 인증서 확인 — [qr-libre ProviderVerifier](https://github.com/ASSSIE-SAS/qr-libre/blob/HEAD/android/app/src/main/java/co/asssie/qrlibre/notifications/ProviderVerifier.kt). 가짜 은행 문자(방코롬비아 Bre-B, Interac) — [Noticias Caracol](https://www.noticiascaracol.com/economia/alertan-a-usuarios-de-bancolombia-sobre-estafa-con-supuestas-llaves-de-bre-b-llega-mensaje-de-texto-so35), [Interac FAQ](https://www.interac.ca/en/resources/personal-resources/personal-faq/interac-e-transfer/)
- 조용한 실패: 틀린 허용 목록은 "아직 안 보냈다"와 구별되지 않는다 — [pilaz README](https://github.com/MelvynClark/pilaz-bundles/blob/HEAD/README.md)
- 번호가 바뀌고 늘어난다: Interac이 100002를 추가 — [Interac FAQ](https://www.interac.ca/en/resources/personal-resources/personal-faq/interac-e-transfer/). 같은 은행 번호가 자료마다 다르다(BofA 39833/81336) — [MalwareTips](https://malwaretips.com/blogs/bofa-notice-transaction-was-declined-scam/). 번호를 여러 회사가 같이 쓴다(Ualá CO) — [LosandWin UalaParser](https://github.com/C4t-eyex/LosandWin/blob/HEAD/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank/UalaParser.kt)
- 숫자 표기가 나라·은행마다 다르다: 브라질 `R$ 1.250,50`, 콜롬비아 방코롬비아 `$1.000.000,50`, Ualá CO `$150000`(구분 없음), 누 CO `1,00`, 미국 `$1,234.56`, 페루 `S/ 1,250.50` 또는 `1250,50`(cuadre가 둘 다 처리) — [CardControl](https://github.com/kauankelvin7/CardControl/blob/HEAD/.agents/skills/bank-notification-parser/SKILL.md), [PennyWise Bancolombia](https://github.com/sarim2000/pennywiseai-tracker/blob/HEAD/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank/BancolombiaParser.kt), [LosandWin Ualá](https://github.com/C4t-eyex/LosandWin/blob/HEAD/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank/UalaParser.kt), [LosandWin Nu](https://github.com/C4t-eyex/LosandWin/blob/HEAD/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank/NuParser.kt), [cuadre](https://github.com/S-kkipie/cuadre/blob/HEAD/app/src/main/java/pe/aido/cuadre/core/PaymentParser.kt)
- 같은 알림이 여러 번 온다(갱신·묶음): Aviso Pagos는 2분 안 같은 알림을 한 번으로, CardControl은 120초 묶음 해시로 중복을 없앤다 — [notificador-pagos](https://github.com/jhuniorgalvesll/notificador-pagos/blob/HEAD/LEEME.md), [CardControl](https://github.com/kauankelvin7/CardControl/blob/HEAD/.agents/skills/bank-notification-parser/SKILL.md)
- 배터리 절약 때문에 알림 리스너가 꺼진다(샤오미·화웨이 "자동 시작" 설정) — [notificador-pagos](https://github.com/jhuniorgalvesll/notificador-pagos/blob/HEAD/LEEME.md); qr-libre는 리스너 재연결 감시(`ListenerRebindWatchdog`)를 둔다 — [qr-libre notifications 폴더](https://github.com/ASSSIE-SAS/qr-libre/tree/HEAD/android/app/src/main/java/co/asssie/qrlibre/notifications)

### Inferences
- OTP 제외는 (1) 안드로이드 15 가림, (2) 공식 OTP 번호 기본 제외, (3) 문구(`code`, `código`, `token`, `senha`, `OTP`) 제외의 **세 겹**으로 두는 것이 맞다. 레시피가 OTP 번호를 "포함"으로 넣으면 목록 검사에서 막아야 한다.
- 가게 결제 확인처럼 **돈이 걸린 레시피**에는 "서명 확인된 앱에서 온 알림만" 옵션이 기본으로 켜져야 한다(추정).
- 금액 해석은 레시피마다 `decimalSeparator`·`thousandsSeparator`를 명시하게 해야 한다(자동 추측은 `1.284`를 1,284로도 1.284로도 읽을 수 있음 — lyape 테스트에도 `S/ 1.284`, `S/ 1,284` 같은 애매한 값이 따로 시험 항목으로 들어 있다 — [lyape NotificationParserTest](https://github.com/Reve7339/lyape/blob/HEAD/app/src/test/java/com/lyape/notification/NotificationParserTest.kt)).

### Gaps
- **개인정보법**: 브라질 LGPD, 미국 CCPA/CPRA, 캐나다 PIPEDA·퀘벡 Law 25, 멕시코 개인정보법(2025년 새 법 여부 포함), 아르헨티나 25.326, 콜롬비아 1581, 칠레 21.719(2026-12 시행으로 알려졌으나 공식 페이지가 안 열려 확인 못 함), 페루 29733 — 이번에 **웹 검색 한도가 바닥나서 출처를 받지 못했다**. 별도 조사가 필요하다. 다만 이 앱은 사용자가 자기 폰의 자기 데이터를 자기 서버로 보내는 구조라, 법 적용은 주로 **받는 서버 운영자(가게·회사)** 쪽 문제일 가능성이 높다(추정, 법률 의견 아님).
- 안드로이드 15 가림이 은행 **거래** 알림(OTP가 아닌 것)까지 잘못 가리는 사례가 있는지는 확인 못 했다.

---

## 6. 나라별 우선순위 레시피 Top 5 (사람 · 통로 · 가치)

### Takeaway
아메리카 전체에서 가장 값진 레시피는 **"받은 돈 알림 → 내 서버"**(브라질 Pix, 페루 야페·플린, 콜롬비아 네키·Bre-B, 캐나다 Interac, 미국 Venmo·Cash App)이다. 집계 API가 비싸거나 개인에게 막힌 중남미에서 특히 가치가 크고, 미국은 개인 가계부보다 **소상공인·긱워커·마켓 판매자** 쪽 레시피가 차별점이다.

### Cited Findings
(각 줄의 근거는 위 1~5절에 링크로 달았다. 여기서는 순위와 묶음만 정리한다. 통로: SMS=문자, PUSH=앱 알림.)

**미국**
1. **P2P 받은 돈** — 사람: 과외 선생·집주인·벼룩시장 판매자 / 통로: PUSH `com.venmo`, `com.squareup.cash`, `com.paypal.android.p2pmobile` + Zelle은 은행 앱 안 / 출력: `transaction.v1 (direction=in)` / 가치: 집계 API로 잡기 어려운 곳, 즉시 확인. 문장은 **미확인 → 표본 수집 먼저**. Cash App 승인 대기 주의 — [Cash App help](https://cash.app/help/1111-receiving-a-payment), [Zelle 종료](https://www.kiplinger.com/personal-finance/banking/zelle-app-shut-down-why-zelle-discontinued-its-app)
2. **카드·은행 거래 알림** — 사람: 가계부 쓰는 개인 / 통로: SMS Chase `24273`(유력), Wells `93557`(확인), Citi `692484`, Discover `347268`, NFCU `21398`, Huntington `446622`(유력) / 가치: 즉시성·로그인 안 맡김. 단 SimpleFIN 연 $15가 대안 — [PennyWise](https://github.com/sarim2000/pennywiseai-tracker), [SimpleFIN](https://bridge.simplefin.org)
3. **마켓 새 주문** — 사람: Etsy·eBay·Shopify·Poshmark 동시 판매자 / 통로: PUSH `com.etsy.butter.sell_on_etsy`, `com.ebay.mobile`, `com.shopify.mobile`, `com.amazon.sellermobile.android`, `com.poshmark.app`, `com.mercariapp.mercari`, `com.depop`, `com.offerup`, `com.tiktokshop.seller` / 출력: `order.v1` 또는 처음엔 `message.v1` / 가치: 여러 판매처 주문을 한 곳(시트·슬랙)에 — 문장 미확인
4. **배달 주문(음식점)** — 사람: 작은 식당 / 통로: PUSH `com.dd.ddmerchant`, `com.uber.restaurants`, `com.grubhub.android.gfr`, `com.toasttab.toastoperator` / 가치: 여러 배달 앱 주문을 주방 화면·프린터로 하나로 — 문장 미확인
5. **택배 도착·집 보안** — 사람: 일반 가정·작은 사무실 / 통로: PUSH `com.usps.id45833`, `com.ups.mobile.android`, `com.fedex.ida.android`, `com.amazon.mShop.android.shopping` / `com.ringapp`, `com.immediasemi.android.blink`, `com.simplisafe.mobile` / 출력: `parcel.v1`, `message.v1` / 가치: 홈 자동화(Home Assistant 등)로 보내기 — 문장 미확인
   (차순위: 긱워커 수입 `com.ubercab.driver`, `com.doordash.driverapp`, `com.instacart.shopper`, `com.amazon.flex.rabbit`, `com.lyft.android.driver` → 수입 장부)

**캐나다**
1. **Interac e-Transfer 받음** — 사람: 소상공인·집주인 / 통로: SMS `100001`·`100002`(확인) + 은행 앱 PUSH / 가치: 캐나다의 기본 송금 수단, Autodeposit 입금 확정 — [Interac FAQ](https://www.interac.ca/en/resources/personal-resources/personal-faq/interac-e-transfer/)
2. **은행·카드 거래 알림** — 통로: PUSH `com.rbc.mobile.android`, `com.td`, `com.scotiabank.banking`, `com.bmo.mobile`, `com.cibc.android.mobi`, `com.desjardins.mobile`, `ca.koho` / 문장 미확인 / Plaid Trial이 캐나다도 지원하므로 가치는 즉시성 위주 — [Plaid pricing](https://plaid.com/pricing/index.html.md)
3. **마켓 새 주문**(미국과 같은 앱들)
4. **POS 판매** — `com.squareup`, `com.squareup.dashboard`, `clover.companion.app`
5. **택배·집 보안**(미국과 같은 앱들, Canada Post는 미확인)

**브라질**
1. **Pix 받음 → 결제 확인** — 사람: MEI·작은 가게·노점 / 통로: PUSH `com.nu.production`, `com.itau`, `br.com.intermedium`, `br.com.bb.android`, `com.bradesco`, `br.gov.caixa.tem`, `com.c6bank.app`, `com.picpay`, `com.mercadopago.wallet`, `br.com.uol.ps.myaccount` / 가치: Open Finance는 개인 직접 접근 불가·중개 비용 큼, 손님 영수증 사기 방지 — [pingo 규칙](https://github.com/oDaviML/pingo-android/blob/HEAD/core/parser/src/main/resources/regras/regras-v2.json), [SBC](https://sol.sbc.org.br/index.php/erbd/article/download/35411/35200)
2. **카드 단말기 판매** — 통로: PUSH `co.stone.banking.mobile.flagship`, `br.com.stone.ton`, `br.com.mobicare.cielo`, `io.cloudwalk.infinitepaydash`, `com.kaching.merchant` / 문장 미확인
3. **마켓 새 주문** — 통로: PUSH `com.mercadolibre`, `com.shopee.shopeeseller`, `com.luizalabs.mlapp` / 문장 미확인
4. **iFood 새 주문** — 통로: PUSH `br.com.ifood.partner` / 문장 미확인
5. **카드 사용 → 가계부** — 통로: PUSH 누뱅크·이타우·인테르(문장 유력) + `br.com.bradesco.cartoes`, `br.gov.caixa.cartoes` / (차순위: 택배 `br.com.correios.preatendimento`, `com.loggi.client`, `com.dpdgroup.chatbot.jadlog.prod` → `parcel.v1`)

**멕시코**
1. **받은 돈(SPEI·이체)** — 사람: 소상공인 / 통로: PUSH `com.bancomer.mbanking`, `org.microemu.android.model.common.VTUserApplicationBNRTMB`, `mx.bancosantander.supermovil`, `com.citibanamex.banamexmobile`, `com.nu.production`, `com.mercadopago.wallet` / 문장 **미확인** → 처음엔 원문 전달 — [afp](https://github.com/minnica/afp/blob/HEAD/src/lib/captureParsers.ts)
2. **카드 사용 → 가계부** — Nu·BBVA 문장 유력(2024 자료) — [notifications_to_ynab](https://github.com/davidojedalopez/notifications_to_ynab/blob/HEAD/docs/notification-examples.md)
3. **Google Wallet 탭 결제**(은행 무관 공통) — `com.google.android.apps.walletnfcrel`, 모양 `MXN … con <카드> ••1234` (유력)
4. **단말기·QR 판매** — `com.payclip.clip`, 메르카도 파고 / 문장 미확인
5. **메르카도 리브레 판매자 주문** — `com.mercadolibre` / 문장 미확인

**콜롬비아**
1. **받은 돈 소리·서버 알림(가게)** — 통로: PUSH `com.nequi.MobileApp`, `com.nequi.negocios`, `com.davivienda.daviplataapp` + 서명 확인 / 가치: 실제 수요(CantaPagos·qr-libre), 사기 방지 — [qr-libre](https://github.com/ASSSIE-SAS/qr-libre)
2. **방코롬비아 문자 거래** — SMS `85540`·`85630`(확인), `87400`(유력) / `Recibiste`·`Transferiste`·`Compraste`·`Pagaste`
3. **누 콜롬비아·Bre-B 받음** — PUSH `com.nu.production` `Te llegó dinero de … con tu llave` (유력)
4. **네키 문자 지출** — SMS `85954` (유력)
5. **Ualá 콜롬비아** — SMS 공유 번호 + "Ualá" 문구 필수 (유력)

**페루**
1. **야페 받음 → 결제 확인** — 사람: 보데가·노점·작은 가게 / 통로: PUSH `com.bcp.innovacxion.yapeapp` / 문장 유력(`… te envió un pago por S/ …`, 보안 코드) / 가치: 가장 뚜렷한 수요(공개 프로젝트 7개 이상 + `com.yapealert`) — [cuadre](https://github.com/S-kkipie/cuadre/blob/HEAD/app/src/main/java/pe/aido/cuadre/core/PaymentParser.kt), [notificador-pagos](https://github.com/jhuniorgalvesll/notificador-pagos/blob/HEAD/LEEME.md)
2. **플린 받음** — PUSH `pe.com.interbank.mobilebanking`, `com.bbva.nxt_peru` (`te plineó`, `te ha plineado`, 유력·임시)
3. **야페 보낸 돈 → 가계부** — 같은 패키지, `¡Yapeaste!`/`yapeaste` 문구(보낸 돈) — [yape-tracker DESIGN](https://github.com/yurmont/yape-tracker/blob/HEAD/docs/DESIGN.md)
4. **BCP 은행 알림** — PUSH `com.bcp.bank.bcp` / 문장 미확인
5. **WhatsApp Business 손님 메시지 → 주문 장부** — PUSH `com.whatsapp.w4b` → `message.v1` (후보. 근거는 약함: notificador-pagos가 결제 알림을 "Multichat"이라는 채팅 관리 도구로 보내도록 만들어져, 결제와 손님 대화를 한곳에서 보려는 흐름이 보인다는 정도) — [notificador-pagos](https://github.com/jhuniorgalvesll/notificador-pagos/blob/HEAD/LEEME.md)

**아르헨티나·칠레·과테말라 (Top 3)**
- 아르헨티나: ① 메르카도 파고 받은 돈(`com.mercadopago.wallet`) ② Cuenta DNI 가게용(`ar.com.bancoprovincia.CuentaDNIcomercios`) ③ Ualá·Brubank·MODO — 모두 문장 미확인
- 칠레: ① Gmail 은행 이메일 알림(`com.google.android.gm`, `Recibiste una transferencia`) ② MACH·Tenpo·BancoEstado 앱 푸시(문장 미확인) ③ 메르카도 파고
- 과테말라: ① Banco Industrial 입금 `crédito por Q…`(SMS `+2424`, PUSH `gt.com.bi.bienlinea`) ② G&T·BAC 카드 결제 문자(`5400 1718`, `BAC`) ③ Google Wallet 탭 결제 — [pilaz](https://github.com/MelvynClark/pilaz-bundles)

### Inferences
- 1차로 만들 레시피는 문장이 "유력" 이상인 것: 브라질 Pix(누뱅크·이타우·인테르), 페루 야페·플린, 콜롬비아 방코롬비아·네키·누, 미국 카드 문자(Citi·Discover·NFCU·Huntington·Chase), 캐나다 Interac(번호만 확인, 문장은 표본 필요), 과테말라(pilaz 기준). 나머지는 **"원문 그대로 보내기"(message.v1/raw) 레시피로 먼저 열고, 사용자가 '레시피로 제안하기'로 표본을 모으는** 순서가 현실적이다.
- "받은 돈" 레시피 공통 칸 제안: `direction=in`, `counterparty`, `amount`, `currency`, 그리고 나라별 **진위 확인 값**(야페 보안 코드 3자리, 이타우 CPF 일부 등)을 `reference` 같은 칸으로 두면 가게 서버가 손님 화면과 맞춰 볼 수 있다.

### Gaps
- 위 Top 5에서 "문장 미확인"으로 적은 항목은 실제 폰 표본 없이는 해석 규칙을 쓸 수 없다(pilaz의 교훈: 지어낸 문장으로 만든 규칙은 자기 시험만 통과하고 실제로는 아무것도 못 맞춘다 — [pilaz README](https://github.com/MelvynClark/pilaz-bundles/blob/HEAD/README.md)).
- 각 나라에서 어떤 레시피를 실제로 원하는 사람이 얼마나 되는지(수요 크기)는 자료로 재지 못했다. 공개 프로젝트 수와 Play의 `com.yapealert` 같은 앱 존재가 간접 증거일 뿐이다.
