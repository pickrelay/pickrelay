# 유럽·오세아니아 — 문자·앱 알림 레시피 조사 (2026-12-19 기준)

조사 범위: 영국, 독일, 프랑스, 스페인, 이탈리아, 네덜란드, 폴란드, 포르투갈, 북유럽(스웨덴·노르웨이·덴마크·핀란드), 스위스, 우크라이나, 호주, 뉴질랜드. (튀르키예는 다른 조사 담당)

신뢰도 표시:
- **confirmed** = 2026-12-19에 `https://play.google.com/store/apps/details?id=<패키지>` 를 직접 열어 HTTP 200과 앱 이름이 맞는 것을 확인함.
- **likely** = Google Play 검색 결과 목록에는 나왔지만 상세 페이지를 따로 열어 확인하지는 않음.
- **unverified** = 찾지 못했거나, 찾은 이름이 다른 앱이었음.

알림 문구 예시는 모두 **지어낸 예시(synthetic)** 이고, 실제 앱 문구와 같다는 확인은 하지 못했다.

---

## Q1. 은행·네오뱅크·간편송금 알림은 어떤 경로(앱 알림 / 문자)로 오고, 레시피에 쓸 식별자는 무엇인가?

### Takeaway
이 지역에서는 입출금·카드 결제 알림이 대부분 **은행 앱 푸시 알림**으로 온다. 문자(SMS)는 영국 Lloyds 그룹 무료 문자 알림, 폴란드 PKO(유료 SMS), 우크라이나 PrivatBank(유료 SMS), 독일 Sparkasse 계좌알리미(Kontowecker: 메일·SMS·푸시 중 선택) 같은 몇 곳에만 남아 있다. 그래서 이 지역 레시피는 **알림 읽기 + 앱 패키지 이름**이 중심이고, 문자는 일부 나라의 보조 경로다.

### Cited Findings

**경로(채널)에 대한 사실**
- 영국 Lloyds: 최신 휴대폰 번호가 등록돼 있으면 문자 알림에 자동 가입되고, 초과인출(overdraft) 알림은 61112로 STOP을 보내 끌 수 있다. Halifax·Bank of Scotland도 같은 방식 — [Lloyds Text alerts](https://www.lloydsbank.com/help-guidance/everyday-banking/profile-and-settings/text-alerts.html)
- Bank of Scotland(Lloyds 그룹)는 64447 번호로 STOPA/STOPU 를 보내 초과인출 알림을 켜고 끔 — [Bank of Scotland Text alerts](https://www.bankofscotland.co.uk/helpcentre/everyday-banking/profile-and-settings/text-alerts.html)
- 영국 TSB: 유효한 영국 휴대폰 번호가 있으면 일부 알림에 자동 등록되며, 최근 거래 6건이 들어간 일간·주간 잔액 문자를 보낸다. 다만 2025-10-11 이후 고액·저액 잔액 문자는 중단한다고 공지함 — [TSB text alerts](https://www.tsb.co.uk/textalerts/)
- 영국 HSBC: 유료 맞춤 문자 알림이 있었다는 기사만 찾았고, **오래된 정보**다 — [banktech.com (old)](https://banktech.com/channels/mobile-banking-a-money-maker-for-uk-banks/d/d-id/1292032.html)
- 영국 Barclays: 앱 설정에서 켜는 앱 푸시 알림을 안내함(문자 알림 내용은 찾지 못함) — [Barclays alerts](https://barclays.co.uk/ways-to-bank/mobile-banking-services/alerts)
- 독일 Sparkasse 'Kontowecker': 급여 입금 알림(Gehaltswecker)과 정한 금액 이상의 입출금 알림(Umsatzwecker)을 **메일·SMS·푸시** 중에서 골라 받는다. Sparkasse 앱의 프로필 > 알림에서 설정 — [Berliner Sparkasse Kontowecker](https://www.berliner-sparkasse.de/de/home/service/kontowecker.html), [sparkasse.de Kontowecker](https://www.sparkasse.de/unsere-loesungen/privatkunden/rund-ums-konto/online-banking/kontowecker.html)
- Sparkasse Kontowecker는 보통 무료라는 공식 설명이 있지만, 지점마다 다를 수 있음 — [sparkasse.de: Kostet der Kontowecker?](https://www.sparkasse.de/geld-leichter-verstehen/k/kostet-der-kontowecker.html)
- Kontowecker 푸시가 실시간이 아니고 몇 시간 늦게 온다는 **사용자 댓글(일화)** 이 있음 — [iphone-ticker.de](https://www.iphone-ticker.de/kontoticker-apps-der-sparkassen-informieren-per-push-ueber-giro-umsaetze-102717/). 공식적인 실시간 입금 알림은 기업 고객의 즉시이체용으로 따로 안내됨 — [sparkasse.de Echtzeit-Benachrichtigung](https://www.sparkasse.de/unsere-loesungen/firmenkunden/electronic-banking/echtzeit-benachrichtigung.html)
- 폴란드 PKO BP: IKO 앱 푸시 알림은 무료. SMS는 계좌 종류에 따라 무료이거나 월 10zł(40건) 또는 건당 0.50zł이며, 일이 생기면 바로 온다 — [PKO BP powiadomienia](https://www.pkobp.pl/klient-indywidualny/aplikacja-iko-ipko/powiadomienia-bank-sms-email-push)
- PKO BP: 이상한 카드 거래가 있으면 IKO 푸시와 함께 '카드 임시 차단' SMS를 보냄 — [PKO BP news](https://www.pkobp.pl/media/aktualnosci/produktowe/nietypowa-transakcja-karta-klienci-pko-banku-polskiego-w-aplikacji-moga-potwierdzic-ze-jest-bezpieczna)
- 우크라이나 PrivatBank: 'All SMS' 문자 알림은 월 39UAH(2023-08 인상). Privat24 앱·Telegram 봇·이메일 알림은 무료 — [PrivatBank 알림 안내](https://privatbank.ua/viddalenyi-bankinh/povidomlennia-pro-rukh-koshtiv)
- 우크라이나 monobank: 무료 앱 푸시 알림만 쓴다는 **뉴스 요약(2차 자료)** — [112.ua](https://112.ua/en/banki-vstanovili-novi-tarifi-na-sms-informuvanna-skilki-dovedetsa-platiti-170771)
- 호주 CommBank: 'Transaction Notifications'는 카드 결제와 **입출금 계좌로 돈이 들어올 때** 앱 알림을 보낸다. 최신 CommBank 앱과 NetCode SMS가 켜진 NetBank가 필요 — [CommBank Transaction notifications](https://www.commbank.com.au/digital-banking/transaction-notifications.html)
- CommBank 기업 고객: 손님이 돈을 보내면 '입금 알림'을 SMS·이메일·앱으로 받을 수 있고, 기업 계좌 알림을 SMS에서 앱으로 옮긴다는 공지가 있음(2017년쯤 공지로 보여 **오래된 정보**) — [CommBank Business alerts](https://www.commbank.com.au/business/alerts.html)
- 스웨덴 Swish(기업용): Swish 알림을 켜면 로그인하지 않아도 받은 돈의 **금액과 보낸 사람 메시지**가 휴대폰에 바로 뜬다 — [Swedbank Swish Företag notiser](https://www.swedbank.se/foretag/betala-och-ta-betalt/swish/swish-foretag/notiser-betalningar-aterbetalningar). 'Swish Företag' 앱은 들어오는 결제를 실시간 알림으로 보여 줌 — [SEB Swish Företag](https://seb.se/foretag/digitala-tjanster/swish-foretag)
- Swish 받기 알림이 늦게 온다는 **사용자 글(일화)** — [Samsung Community](https://eu.community.samsung.com/t5/samsung-lounge/inga-pushnotiser/td-p/7996504)
- Vipps MobilePay: 2022-11 합병. 2026-10-06부터 덴마크·핀란드 MobilePay 앱 아이콘이 Vipps 로고로 바뀌었고, 이름은 1월 전환 때 바뀐다고 보도됨 — [The Paypers](https://thepaypers.com/payments/news/mobilepay-to-be-rebranded-as-vipps-across-the-nordics), [Wikipedia: Vipps](https://en.wikipedia.org/wiki/Vipps)
- 스페인 Bizum: 보내는 사람이 은행 앱에서 승인하는 방식(push payment). 가맹점은 은행 알림이 아니라 결제대행사(PSP) 웹훅으로 결과를 받는다 — [Stripe Bizum guide](https://stripe.com/ie/resources/more/bizum-for-buisinesses-spain), [PPRO Bizum docs](https://developerhub.ppro.com/global-api/docs/bizum). 개인 간 Bizum은 각 은행 앱 안에서 쓰인다(예: bunq) — [bunq help: Bizum](https://help.bunq.com/articles/how-can-i-send-and-receive-money-via-bizum)
- 영국 Monzo: Monzo끼리 송금을 받으면 알림에서 바로 답장·이모지 반응을 보낼 수 있다(공식 문구 원문은 찾지 못함) — [Monzo Community](https://community.monzo.com/t/shouldnt-be-able-to-reply-to-payment-notifications/140577), [Monzo blog: payment reactions](https://monzo.com/blog/2018/04/18/payment-reactions)
- Revolut: 개인 계좌용 공개 API는 없다고 공식 도움말에 명시 — [Revolut Business API help](https://help.revolut.com/en-AU/business/help/more/integrating-with-other-accounting-platforms/using-revolut-business-api/)
- Firefly III용 안드로이드 앱 Waterfly III는 알림(예: Google Pay나 은행 앱)으로 거래를 만드는 기능이 있다 — 곧 '카드 탭 결제 알림'을 거래로 쓰는 방식이 이미 쓰이고 있다 — [Waterfly III GitHub](https://github.com/dreautall/waterfly-iii), [F-Droid](https://f-droid.org/en/packages/com.dreautall.waterflyiii)

**앱 패키지 이름 (은행·송금)** — confirmed 는 모두 `https://play.google.com/store/apps/details?id=<패키지>` 에서 확인

| 나라 | 앱 (Play 표시 이름) | 패키지 | 신뢰도 |
|---|---|---|---|
| 영국 | Monzo Bank | `co.uk.getmondo` | confirmed |
| 영국/EU | Revolut | `com.revolut.revolut` | confirmed |
| 영국 | Starling | `com.starlingbank.android` | confirmed |
| 영국/EU | Wise | `com.transferwise.android` | confirmed |
| 영국 | HSBC UK Mobile Banking | `uk.co.hsbc.hsbcukmobilebanking` | confirmed |
| 영국 | Barclays | `com.barclays.android.barclaysmobilebanking` | confirmed |
| 영국 | Lloyds Mobile Banking | `com.grppl.android.shell.CMBlloydsTSB73` | confirmed |
| 영국 | NatWest | `com.rbs.mobile.android.natwest` | confirmed |
| 영국 | Santander UK | `uk.co.santander.santanderUK` | confirmed |
| 영국 | Halifax | `com.grppl.android.shell.halifax` | likely |
| 영국 | Nationwide | `co.uk.Nationwide.Mobile` | likely |
| 영국 | Chase UK | `com.chase.intl` | likely |
| 영국 | Curve | `com.imaginecurve.curve.prd` | likely |
| 영국/EU | Revolut Business | `com.revolut.business` | likely |
| 공통 | PayPal | `com.paypal.android.p2pmobile` | confirmed |
| 영국 | Clearpay (Afterpay 영국판) | `com.afterpaymobile.uk` | confirmed |
| 독일 | N26 | `de.number26.android` | confirmed |
| 독일 | Sparkasse (Ihre mobile Filiale) | `com.starfinanz.smob.android.sfinanzstatus` | confirmed |
| 독일 | **S-pushTAN (전달 금지)** | `com.starfinanz.mobile.android.pushtan` | confirmed |
| 독일 | ING Deutschland | `de.ingdiba.bankingapp` | confirmed |
| 독일 | Trade Republic | `de.traderepublic.app` | confirmed |
| 독일 | DKB | `com.dkbcodefactory.banking` | likely |
| 독일 | Commerzbank | `de.commerzbanking.mobil` | likely |
| 독일 | **Commerzbank photoTAN (전달 금지)** | `com.commerzbank.photoTAN` | likely |
| 독일 | **comdirect photoTAN (전달 금지)** | `com.comdirect.phototan` | likely |
| 독일 | Postbank | `de.postbank.banking` | likely |
| 독일 | **Postbank BestSign (전달 금지)** | `de.postbank.bestsign` | likely |
| 독일 | VR Banking (Volksbank) | `de.fiduciagad.banking.vr` | likely |
| 독일 | **VR SecureGo (전달 금지)** | `de.fiduciagad.securego.vr` | likely |
| 독일 | Kontist | `com.kontist` | likely |
| 네덜란드 | bunq | `com.bunq.android` | confirmed |
| 네덜란드 | ING Netherlands | `com.ing.mobile` | confirmed |
| 네덜란드 | Rabobank | `nl.rabomobiel` | confirmed |
| 네덜란드 | ABN AMRO | `com.abnamro.nl.mobile.payments` | confirmed |
| 네덜란드 | Tikkie | `com.abnamro.nl.tikkie` | confirmed |
| 프랑스 | Sumeria (옛 Lydia) | `com.lydia` | confirmed |
| 프랑스 | BoursoBank | `com.boursorama.android.clients` | confirmed |
| 프랑스 | Crédit Agricole | `fr.creditagricole.androidapp` | likely |
| 프랑스 | BNP Paribas (Mes Comptes) | `net.bnpparibas.mescomptes` | likely |
| 프랑스 | Qonto (사업자) | `eu.qonto.qonto` | likely |
| 스페인 | BBVA Spain | `com.bbva.bbvacontigo` | confirmed |
| 스페인 | CaixaBankNow | `es.lacaixa.mobile.android.newwapicon` | confirmed |
| 스페인 | Santander (ES) | `es.bancosantander.apps` | confirmed |
| 스페인 | Bizum Pay (별도 지갑 앱. 개인 간 Bizum은 각 은행 앱 안) | `es.bizum.wallet` | confirmed |
| 이탈리아 | Intesa Sanpaolo Mobile | `com.latuabancaperandroid` | confirmed |
| 이탈리아 | Satispay | `com.satispay.customer` | confirmed |
| 이탈리아 | UniCredit | `com.unicredit` | likely |
| 이탈리아 | Fineco | `com.fineco.it` | likely |
| 포르투갈 | MB WAY | `pt.sibs.android.mbway` | confirmed |
| 폴란드 | PKO BP (IKO) | `pl.pkobp.iko` | confirmed |
| 폴란드 | mBank | `pl.mbank` | confirmed |
| 폴란드 | BLIK | 따로 앱 없음(은행 앱 안 기능). Play 검색 결과는 관계없는 앱뿐 | unverified |
| 스웨덴 | Swish | `se.bankgirot.swish` | confirmed |
| 스웨덴 | Swish Företag | `se.getswish.business` | likely |
| 스웨덴 | Swedbank private | `se.swedbank.mobil` | confirmed |
| 노르웨이 | Vipps | `no.dnb.vipps` | confirmed |
| 덴마크 | MobilePay (DK) | `dk.danskebank.mobilepay` | confirmed |
| 핀란드 | MobilePay (FI) | `fi.danskebank.mobilepay` | likely |
| 북유럽 | Vipps MobilePay 가맹점 앱 | `com.vippsmobilepay.getpaid` | likely |
| 핀란드 | OP-mobile | `fi.op.android.opmobiili` | confirmed |
| 스위스 | TWINT (Prepaid & other banks) | `ch.twint.payment` | confirmed |
| 스위스 | UBS TWINT | `com.ubs.Paymit.android` | likely |
| 스위스 | ZKB TWINT | `ch.zkb.twint` | likely |
| 스위스 | PostFinance | `ch.postfinance.android` | confirmed |
| 우크라이나 | monobank | `com.ftband.mono` | confirmed |
| 우크라이나 | Privat24 | `ua.privatbank.ap24` | confirmed |
| EU 공통 | Wero | `eu.epicompany.wero.wallet` | confirmed |
| 공통 | Google Wallet | `com.google.android.apps.walletnfcrel` | likely |
| 호주 | CommBank | `com.commbank.netbank` | confirmed |
| 호주 | ANZ Australia | `com.anz.android.gomoney` | confirmed |
| 호주 | Westpac | `org.westpac.bank` | confirmed |
| 호주 | NAB Mobile Banking | `au.com.nab.mobile` | confirmed |
| 호주 | Up | `au.com.up.money` | confirmed |
| 호주 | Macquarie | `au.com.macquarie.banking` | confirmed |
| 호주 | St.George | `org.stgeorge.bank` | likely |
| 호주 | ING Australia | `au.com.ing.banking` | likely |
| 호주 | Afterpay (AU) | `com.afterpaymobile` | likely |
| 호주 | Zip | `co.zip` | likely |
| 호주 | Bendigo | `com.bendigobank.mobile` — Play 상세 페이지 제목이 'Banco Azteca'로 나와 맞지 않음 | unverified |
| 뉴질랜드 | Kiwibank | `nz.co.kiwibank.mobile` | confirmed |
| 뉴질랜드 | ASB | `nz.co.asb.asbmobile` | confirmed |
| 뉴질랜드 | BNZ | `nz.co.bnz.droidbanking` | confirmed |
| 뉴질랜드 | Westpac One NZ | `nz.co.westpac` | confirmed |
| 뉴질랜드 | ANZ NZ (goMoney NZ) | 못 찾음. `com.global.gomoney` 는 다른 나라의 'gomoney' 은행이라 **ANZ가 아님** | unverified |

### Inferences
- **이 지역 은행 레시피 = 알림 읽기 + 패키지 고르기**가 기본이다. 한국처럼 은행 문자를 쓰는 레시피는 영국 Lloyds 그룹(Lloyds·Halifax·Bank of Scotland)·TSB, 폴란드 PKO(유료 SMS를 쓰는 사람), 우크라이나 PrivatBank(유료 'All SMS'), Sparkasse(문자를 고른 사람) 정도로 좁다.
- **Vipps MobilePay 이름 변경(2027-01 예정)** 처럼 앱 이름·아이콘이 바뀌는 일이 있으므로, 레시피는 '앱 표시 이름'이 아니라 **패키지 이름 목록(여러 개 허용)** 으로 소스를 정하는 편이 안전하다. 패키지 이름도 바뀔 수 있으니 레시피 파일에 "다음 패키지 중 하나" 형태를 쓰는 것을 제안.
- 스위스 TWINT는 **은행별로 앱이 따로**(UBS TWINT, ZKB TWINT, Prepaid TWINT 등) 있어서 "TWINT 받은 돈" 레시피는 여러 패키지를 한꺼번에 고르게 해야 한다.
- 폴란드 BLIK, 스페인 Bizum은 **각 은행 앱 안의 기능**이라 "BLIK 레시피"·"Bizum 레시피"를 따로 만들기보다 "은행 앱 + 본문 키워드(BLIK / Bizum)" 조합으로 만드는 것이 맞다.
- **Google Wallet 카드 탭 결제 알림**은 나라와 은행에 상관없이 하나의 레시피로 '지출 기록'을 만들 수 있는 후보다(Waterfly III가 Google Pay 알림을 예로 듦). 단, Google Wallet 알림 문구·패키지는 이번에 직접 확인하지 못했다.
- 시험용 **지어낸 예시(synthetic, 실제 문구 아님)** — 파서 테스트 fixture 용:
  - 영국 네오뱅크 입금: title `"£12.50 from A. Example"`, text `"Payment received – tap to react"` → transaction.v1 {direction: in, amount: 12.50, currency: GBP, counterparty: "A. Example"}
  - 독일 은행 Umsatzwecker: title `"Kontowecker"`, text `"Eingang 250,00 EUR auf Konto ****1234"` → {direction: in, amount: 250.00, currency: EUR, accountMask: "1234"} (소수점 쉼표 주의)
  - 폴란드 SMS: `"PKO: Wplyw 120,00 PLN na rach. ...5678 od JAN PRZYKLAD. Saldo 1 234,56 PLN"` → {in, 120.00, PLN, balance 1234.56} (천 단위 공백·쉼표 주의)
  - 스웨덴 Swish 기업 알림: text `"Du har fått 150,00 kr från Exempel Person. Meddelande: Order 42"` → {in, 150.00, SEK, counterparty, memo}
  - 우크라이나 앱 알림: text `"+500.00₴ від Приклад П."` → {in, 500.00, UAH}
  - 호주 은행: text `"You've received $85.00 from EXAMPLE PTY LTD via PayID"` → {in, 85.00, AUD}
- 언어별 **방향(입금/출금) 키워드 사전**이 레시피 공통 부품으로 필요하다(예: received/Eingang/Gutschrift/reçu/recibido/ricevuto/ontvangen/wpływ/fått/mottatt/modtaget/vastaanotettu/recebeu/зарахування). 이 단어 목록은 조사로 확인한 것이 아니라 제안이며, 실제 알림으로 시험해야 한다.
- 숫자 형식이 나라마다 다르다(1,234.56 / 1.234,56 / 1 234,56 / 1'234.56 스위스). transaction.v1 파서는 **레시피마다 소수점·천 단위 기호를 적어 두는 칸**이 필요하다.

### Gaps
- Monzo·Revolut·Starling·N26·bunq·Wise·Sumeria·Bizum·Swish(개인)·Vipps·MobilePay·TWINT·Satispay·MB WAY·monobank·CommBank·Up·Kiwibank·ASB 의 **실제 알림 문구 원문**은 공식 자료에서 찾지 못했다. 레시피 문구는 이용자 기여(익명화한 실제 알림)로 채워야 한다.
- 어떤 은행도 **문자 발신 번호·발신자 이름(sender ID)** 을 공식 자료로 확인하지 못했다(Lloyds 61112, Bank of Scotland 64447 은 '끄기용으로 보내는 번호'이지 알림 발신 번호라는 확인은 없음).
- HSBC 영국의 현재 문자 알림 정책, Nationwide 문자 알림 내용, BLIK·Bizum 받기 알림 형태, MB WAY·TWINT·Satispay 받기 알림 유무는 확인하지 못했다.
- Vipps MobilePay 이름 변경 후 패키지 이름이 바뀌는지는 알 수 없다.
- ANZ NZ 앱 패키지, Bendigo 앱 패키지를 확인하지 못했다.

---

## Q2. 판매자·가맹점·중고마켓·배달·숙박 운영자는 어떤 알림을 받고, 식별자는 무엇인가?

### Takeaway
개인 판매자와 작은 가게가 이 지역에서 **알림 전달의 가치가 가장 큰 사람들**이다. 중고마켓(Vinted 등)은 판매 알림을 앱 알림·이메일로 주고, 결제 단말(SumUp·Zettle·Square)·배달 파트너 앱·숙박 호스트 앱도 모두 패키지를 확인했다. 큰 결제대행사(Stripe 등)를 쓰는 가맹점은 이미 웹훅이 있어 전달이 덜 필요하다.

### Cited Findings
- Vinted: 판매가 되면 앱 알림과 이메일(다음 할 일 — 어떤 배송을 쓸지 등)이 온다 — [Parcel2Go: How to sell on Vinted](https://www.parcel2go.com/content-hub/how-to-sell-on-vinted). Vinted 공식 도움말에 알림 종류와 받은편지함(Inbox) 설명 — [Vinted help 433](https://www.vinted.co.uk/help/433-how-notifications-work)
- Vinted 판매 대금은 구매자가 물건을 받을 때까지 '대기 잔액'으로 보인다 — [Adobe Express guide](https://www.adobe.com/uk/express/learn/blog/how-does-vinted-work)
- Vinted '판매됨' **가짜 이메일 사기** 사례가 있고, 진짜 판매 정보는 앱 메시지에 나온다는 이용자 의견 — [Mumsnet](https://www.mumsnet.com/talk/_chat/5114231-vinted)
- Swish Företag 앱은 들어오는 결제를 실시간 알림으로 보여 줌(작은 가게·노점용) — [SEB Swish Företag](https://seb.se/foretag/digitala-tjanster/swish-foretag)
- Bizum으로 결제받는 온라인 가맹점은 결제대행사 웹훅으로 상태를 받는다 — [PPRO Bizum docs](https://developerhub.ppro.com/global-api/docs/bizum)

**앱 패키지 이름 (판매자·가맹점)**

| 분류 | 앱 (Play 표시 이름) | 패키지 | 신뢰도 |
|---|---|---|---|
| 중고마켓 | Vinted | `fr.vinted` | confirmed |
| 중고마켓 | leboncoin (FR) | `fr.leboncoin` | confirmed |
| 중고마켓 | Wallapop (ES) | `com.wallapop` | confirmed |
| 중고마켓 | Subito (IT) | `it.subito` | confirmed |
| 중고마켓 | Allegro (PL) | `pl.allegro` | confirmed |
| 중고마켓 | Allegro 판매자용 앱 후보 | `pl.allegro.sale` | likely |
| 중고마켓 | OLX.PL | `pl.tablica` | confirmed |
| 중고마켓 | Marktplaats (NL) | `nl.marktplaats.android` | confirmed |
| 중고마켓 | Kleinanzeigen (DE) | `com.ebay.kleinanzeigen` | confirmed |
| 중고마켓 | Depop | `com.depop` | confirmed |
| 중고마켓 | Gumtree (UK/AU) | `com.gumtree.android` | likely |
| 중고마켓 | Trade Me (NZ) | `nz.co.trademe.trademe` (상세 페이지 200, 제목 못 읽음) | likely |
| 마켓 | eBay | `com.ebay.mobile` | confirmed |
| 마켓 | Amazon Seller | `com.amazon.sellermobile.android` | confirmed |
| 마켓 | Etsy Seller: Manage Your Shop | `com.etsy.butter.sell_on_etsy` | confirmed |
| 쇼핑몰 | Shopify | `com.shopify.mobile` | confirmed |
| 쇼핑몰 | Shopify POS | `com.shopify.pos` | likely |
| 결제 단말 | SumUp Business | `com.kaching.merchant` | confirmed |
| 결제 단말 | PayPal POS (ex Zettle) | `com.izettle.android` | confirmed |
| 결제 단말 | Square Point of Sale | `com.squareup` | confirmed |
| 결제 단말 | Square Dashboard | `com.squareup.dashboard` | likely |
| 결제 | Stripe Dashboard | `com.stripe.android.dashboard` | confirmed |
| 결제 | PayPal Business | `com.paypal.merchant.client` | confirmed |
| 결제 | Satispay Business (IT) | `com.satispay.spot` | confirmed |
| 결제 | Swish Företag (SE) | `se.getswish.business` | likely |
| 결제 | TWINT 가맹점 포털 (CH) | `ch.twint.acquiring.businessportal` | likely |
| 배달 | Just Eat Takeaway Partner Hub | `com.justeat.app.partnercentre.uk` | confirmed |
| 배달 | Orderpad – JustEat Partner App | `com.justeat.orderpad` | confirmed |
| 배달 | Uber Eats Manager | `com.uber.restaurantmanager` | confirmed |
| 배달 | Uber Eats Order Manager | `com.uber.restaurants` | confirmed |
| 배달 | Glovo Manager Portal | `com.deliveryhero.glovopartner` | confirmed |
| 배달 | foodora partner 후보 | `com.deliveryhero.foodorapartner` | likely |
| 배달 | DoorDash Merchant (AU/NZ) | `com.doordash.android.merchant.portal` | likely |
| 배달 | Deliveroo Restaurant Hub | Play에서 못 찾음 | unverified |
| 배달 | Wolt Merchant | Play에서 못 찾음(`com.wolt.merchantapp` 404) | unverified |
| 숙박 | Pulse for Booking.com Partners | `com.booking.hotelmanager` | confirmed |
| 숙박 | Airbnb (호스트 알림도 같은 앱) | `com.airbnb.android` | confirmed |
| 일거리 | Airtasker (AU) | `au.com.airtasker` | likely |

### Inferences
- **개인 판매자(중고마켓)** 가 가장 좋은 대상이다: 판매 알림을 자기 서버로 받아 엑셀·장부·재고표에 자동으로 적거나, 가족에게 "팔렸으니 포장" 알림을 보낼 수 있다. 중고마켓은 보통 개인용 API를 주지 않는다고 보이지만(이번에 Vinted·Leboncoin·Wallapop 등의 공개 API 유무는 확인하지 않음), 그래서 알림 전달이 거의 유일한 자동화 경로일 가능성이 크다.
- **결제 단말·Stripe·Shopify**는 회사 쪽 웹훅·API가 이미 있을 가능성이 높아(이번에 확인하지 않음) 전달 가치는 "폰에 이미 오는 알림을 다른 시스템 없이 바로 받는다"는 간편함 정도다. 우선순위는 중간.
- **배달 파트너 앱**은 주문 알림이 폰·태블릿으로 오므로 "새 주문 → 가게 스피커/텔레그램/주방 화면" 전달 레시피가 의미 있다. order.v1 으로 {platform, orderId, total, items?} 정도만 뽑고, 손님 이름·주소는 기본으로 지우는 것이 좋다.
- **숙박 호스트(Booking Pulse, Airbnb)**: "새 예약 / 예약 취소 / 손님 메시지" 알림을 청소 담당·공동 호스트에게 넘기는 레시피.
- Vinted 사기 사례처럼 **'판매됨' 가짜 문자·메일**이 있으므로, 레시피는 **패키지 이름(앱 알림)** 을 기준으로 하고 문자/메일 본문 링크는 따라가지 않는 것이 안전하다.
- 판매자 레시피에는 손님 개인정보가 들어오므로 GDPR '개인 활동' 예외가 적용되지 않을 수 있다(Q6 참고).

### Gaps
- Vinted·Leboncoin·Wallapop·Subito·Kleinanzeigen·Marktplaats·Allegro·Etsy·eBay·Amazon Seller·SumUp·Zettle·Square·Stripe·Booking Pulse·Airbnb 의 **실제 알림 제목·본문 형식**은 확인하지 못했다.
- Allegro·eBay·Etsy·Shopify·Stripe 판매자 API/웹훅 제공 여부와 개인 판매자 사용 조건은 이번에 조사하지 않았다.
- Deliveroo Restaurant Hub·Wolt Merchant 가 안드로이드 폰 앱으로 존재하는지(태블릿 전용 배포인지) 확인하지 못했다.

---

## Q3. 택배: 어떤 경로로 알림이 오고, 보관함(락커) 수령 코드는 문자인가 앱인가?

### Takeaway
보관함 택배가 큰 폴란드 InPost와 호주 Australia Post는 **앱을 깔면 앱 알림, 아니면 SMS/이메일**로 수령 코드가 온다. DPD는 배송 당일 1시간 도착 예상 시간을 문자·이메일로 보내고, Evri는 이메일·문자를 쓴다. 택배 문자는 **사칭 사기 문자**가 많아 링크 처리에 주의해야 한다.

### Cited Findings
- InPost(폴란드): 택배가 보관함에 도착하면 앱 알림이 오고, 수령 코드는 6자리 숫자 + QR 코드. 문자로 코드만 받은 사람은 QR.INPOST.PL 에서 휴대폰 번호와 코드로 QR을 만들 수 있음 — [InPost help: pick up with SMS code](https://bliskociebie.inpost.pl/en/help-how-do-i-pick-package-if-i-only-have-text-message-pick-code)
- InPost: 알림 설정에서 SMS를 켤 수 있다 — [InPost help: notifications enabled](https://bliskociebie.inpost.pl/en/help-how-can-i-check-if-i-have-notifications-enabled). InPost가 SMS 발송을 줄인다는 2019년 기사(**오래된 정보**) — [antyweb.pl (2019)](https://antyweb.pl/inpost-rezygnuje-z-wysylki-sms-ow)
- Allegro 앱에서도 InPost 수령 코드를 볼 수 있다는 커뮤니티 글 — [Allegro community](https://spolecznosc.allegro.pl/t5/dyskusje-kupuj%C4%85cych/kody-odbioru-przesy%C5%82ek-inpost-teraz-w-aplikacji-allegro/td-p/208779)
- Australia Post Parcel Locker: 도착하면 SMS 또는 이메일이 오고, 그 사람만 쓸 수 있는 **1회용 접근 코드**가 들어 있다 — [Australia Post: collecting missed deliveries](https://auspost.com.au/receiving/collecting-missed-deliveries)
- Australia Post: 앱 알림을 켠 수신자는 기본으로 SMS 대신 앱으로 알림을 받는다 — [Australia Post tracking notifications PDF](https://auspost.com.au/content/dam/auspost_corp/media/documents/tracking-notifications-for-parcel-post-and-express-post.pdf). 앱으로 보관함을 바로 열 수도 있고, 보관 기간은 48시간(앱 페이지) 또는 영업일 2일(기업 안내)로 자료마다 다름 — [Australia Post app](https://auspost.com.au/about-us/about-our-site/australia-post-app)
- DPD Predict: 배송 당일 1시간 도착 예상 시간을 문자 또는 이메일로 보냄 — [DPD UK Predict](https://www.dpd.co.uk/content/products_services/predict_fmp.jsp). 네덜란드는 전날 예정일 안내 + 당일 아침 1시간 창 — [DPD NL FAQ](https://www.dpd.com/nl/en/support/faq/frequently_asked_questions/dpd-privacy/what-is-predict)
- Evri(영국, 옛 Hermes): 보통 이메일 또는 문자로 연락 — [Evri FAQ](https://www.evri.com/faqs/receiving-a-parcel/how-will-evri-contact-me). 배송 당일 1시간 창이라는 제3자 블로그가 있으나 2시간 창이라는 말도 있어 **자료가 서로 다름** — [ParcelMonitor blog](https://www.parcelmonitor.com/blog/evri-yodel-tracking-explained)
- Evri 사칭 '배송비 결제' 문자 사기가 흔함 — [Which?](https://www.which.co.uk/news/article/evri-hermes-text-delivery-scam-shipping-fee-ahKgx0F8kz9n)
- Royal Mail이 더 이른 배송 시간 알림을 시작했다는 기사 제목만 확인(내용 미확인) — [Parcel and Postal Technology International](https://www.parcelandpostaltechnologyinternational.com/news/delivery/royal-mail-launches-earlier-delivery-time-notifications.html)

**앱 패키지 이름 (택배)**

| 나라 | 앱 | 패키지 | 신뢰도 |
|---|---|---|---|
| 폴란드 | InPost Mobile | `pl.inpost.inmobile` | confirmed |
| 영국 | InPost (UK) | `uk.co.inpost.inmobile` | confirmed |
| 영국 | Royal Mail | `com.royalmail.app.droid` | confirmed |
| 영국 | Evri | `com.hermes.hercules` | confirmed |
| 영국 | Yodel Parcel Tracker & Returns | `uk.co.yodel.app` | confirmed |
| 영국/EU | DPD | `com.dpd.yourdpd` | confirmed |
| 독일 | Post & DHL | `de.dhl.paket` | confirmed |
| 공통 | DHL Express | `com.dhl.exp.dhlmobile` | likely |
| 네덜란드 | PostNL | `nl.tpp.mobile.android` | confirmed |
| 프랑스 | La Poste – Suivi colis & envoi | `fr.laposte.lapostemobile` | confirmed |
| 프랑스 | Chronopost | `com.chronopost.app` | likely |
| 스페인 | Correos | `es.correos.app` | confirmed |
| 이탈리아 | BRT | `com.brt_customer` | likely |
| 북유럽 | PostNord | `se.postnord.private` | confirmed |
| 핀란드 | Posti | `fi.itella.posti.android` | likely |
| 북유럽 | Budbee | `com.budbee.tracking` | likely |
| 우크라이나 | Nova Post | `eu.novapost` | confirmed |
| 우크라이나 | Ukrposhta | `ua.ukrposhta.android.app` | confirmed |
| 호주 | Australia Post | `au.com.auspost.android` | confirmed |
| 뉴질랜드 | NZ Post | `nz.co.nzpost` | confirmed |
| 중고마켓 배송 | Vinted Go Driver (기사용, 이용자용 아님) | `com.vinted.carrier` | confirmed |
| 독일 | Hermes(DE), GLS | Play 검색으로 못 찾음 | unverified |

### Inferences
- 택배 레시피(parcel.v1)는 {carrier, trackingNo?, status(예정/배송중/도착/보관함 도착/수령완료), eta?, lockerId?, pickupCode?} 정도가 알맞다.
- **보관함 수령 코드는 OTP는 아니지만 물건을 꺼낼 수 있는 열쇠**다. 기본값은 "코드 칸은 가리고(마스킹) 보내기", 이용자가 켜면 그대로 보내기를 제안한다(가족 공유 목적이면 켬).
- 이 지역은 **사칭 택배 문자**가 많으므로, 택배 문자 레시피는 (1) 알림 앱 기준을 먼저 쓰고, (2) 문자 레시피는 본문의 링크를 '의심' 표시만 하고 서버에서 자동으로 열지 않게 해야 한다.
- "택배 앱을 깔면 문자가 안 온다"(InPost, Australia Post)는 점 때문에, 같은 택배사라도 **앱 알림 레시피와 문자 레시피를 둘 다** 두고 이용자가 고르게 해야 한다.
- 판매자 입장(내가 보낸 택배가 도착했는지)은 이 앱이 볼 수 있는 알림이 아니다(받는 사람 폰에 옴). 판매자용 배송 상태는 택배사 API 쪽 일이다.

### Gaps
- InPost·DPD·Evri·Royal Mail·PostNL·La Poste·Correos·DHL·NZ Post 의 **문자 발신자 이름/번호**와 문구 형식은 확인하지 못했다.
- PostNL·La Poste/Colissimo·Correos·DHL(DE)·GLS·Hermes(DE)·NZ Post 의 보관함 코드 전달 방식은 조사하지 못했다.
- Evri의 배송 시간 창(1시간 vs 2시간)은 자료가 엇갈려 결론 내리지 못했다.

---

## Q4. 오픈뱅킹(PSD2)·집계 서비스가 있는데도 알림 전달이 쓸모 있는가?

### Takeaway
개인이 **무료로** 자기 은행 데이터를 API로 받는 길은 2026년 말 현재 좁아졌다: GoCardless Bank Account Data(옛 Nordigen)는 신규 가입을 받지 않고, Revolut은 개인 API가 없으며, Wise 개인 토큰은 EU/영국에서 잔액 내역을 못 본다. 남은 무료 길은 Enable Banking(개인 제한 모드), Akahu(뉴질랜드 개인 앱), 그리고 Monzo·Starling·bunq·Up 같은 **은행 자체 개인 API**다. 따라서 **즉시성(푸시 알림은 바로 옴)**, **API가 없는 은행·사람**, **은행이 아닌 출처(중고마켓·배달·택배)** 에서 알림 전달은 여전히 가치가 크다.

### Cited Findings
- Actual Budget 문서: GoCardless BankAccountData는 "not accepting new accounts" — [Actual Budget bank sync](https://actualbudget.org/docs/advanced/bank-sync/)
- GoCardless 신규 가입이 막혔고 기존 이용자는 계속 쓸 수 있다는 글(2026-07, 글쓴이가 경쟁 서비스 관계자임을 밝힘) — [DEV Community](https://dev.to/johnfrandsen/gocardless-bank-account-data-alternatives-what-to-use-when-signups-are-disabled-326d). Invoice Ninja 포럼에서도 신규 고객에게 더 이상 제공하지 않는다는 이용자 보고 — [Invoice Ninja forum](https://forum.invoiceninja.com/t/gocardless-nordigen-service-no-longer-available-alternative-needed/22576)
- Actual Budget이 지원하는 은행 연동: Akahu(뉴질랜드), Enable Banking(유럽), GoCardless(신규 불가), SimpleFIN(북미), Pluggy(브라질) — [Actual Budget bank sync](https://actualbudget.org/docs/advanced/bank-sync/)
- Enable Banking: 운영 환경 API는 연결한 계좌에 한해 "평가 목적 또는 개인의 사적 이용"으로 무료 사용 가능(제한 모드) — [Enable Banking Terms](https://enablebanking.com/terms), [Enable Banking linked accounts](https://enablebanking.com/docs/api/linked-accounts/). Firefly III Data Importer가 Enable Banking을 지원 — [Firefly III docs: Enable Banking](https://docs.firefly-iii.org/tutorials/data-importer/eb/)
- Tink는 기업용 가격(enterprise pricing)으로 개인용 무료 길이 없다는 비교표(위 DEV 글, 이해관계 있는 글쓴이) — [DEV Community](https://dev.to/johnfrandsen/gocardless-bank-account-data-alternatives-what-to-use-when-signups-are-disabled-326d)
- Akahu(뉴질랜드) 'Personal Apps'는 개인이 자기 계좌를 API로 보는 **무료** 서비스, 계좌 정보 지속 접근, 송금 권한은 기본 꺼짐 — [Akahu Personal Apps](https://developers.akahu.nz/docs/personal-apps). Actual Budget도 Akahu 연동 문서가 있음 — [Actual: Akahu](https://actualbudget.org/docs/advanced/bank-sync/akahu)
- Up(호주): 개인 접근 토큰(personal access token)으로만 쓰는 공개 API — [Up developer](https://developer.up.com.au/). 웹훅 이벤트 TRANSACTION_CREATED / SETTLED / DELETED / PING (제3자 정리) — [apis.io AsyncAPI](https://apis.io/asyncapis/up-bank/up-bank-webhooks-asyncapi/). 웹훅 내용에는 거래 ID만 있어 다시 API로 상세를 받아야 한다는 개발 글 — [DEV Community: Up webhook](https://dev.to/bradenrichardson/creating-an-automated-personal-finances-dashboard-with-aws-part-3-webhook-lambda-1835)
- Monzo 개발자 API: 개인·소수 허용 사용자용. 인증 후 약 5분이 지나면 거래 목록은 최근 90일만 — [Monzo API docs](https://docs.monzo.com/). 웹훅은 있으나 같은 거래가 여러 번 오거나 멈춘다는 이용자 보고 — [Monzo Community: webhook issues](https://community.monzo.com/t/webhook-issues/71013)
- Starling: 개발자 콘솔에서 개인 웹훅(feed-item)을 설정 — [fintech-to-ynab wiki: Starling](https://github.com/syncforynab/fintech-to-ynab/wiki/import:-Starling-Bank). Home Assistant 공식 Starling 연동이 있음 — [Home Assistant: Starling Bank](https://www.home-assistant.io/integrations/starlingbank). 토큰 만료 여부는 자료가 엇갈림 — [accounts-os (만료 없음 주장)](https://accounts-os.com/features/starling) vs [HA community (만료 경험)](https://community.home-assistant.io/t/starling-bank-errors/165634)
- bunq: 자기 계좌용이면 앱에서 개인 API 키를 바로 만들 수 있고, notification filter로 콜백(HTTPS)을 받으며 MUTATION, CARD_TRANSACTION_SUCCESSFUL 같은 분류가 있음 — [bunq getting started](https://doc.bunq.com/basics/getting-started), [bunq callbacks](https://doc.bunq.com/basics/callbacks-webhooks)
- Wise: PSD2 때문에 EU·영국에서는 개인 토큰으로 송금 자금 지정이나 잔액 내역 조회를 못 함 — [Wise personal tokens](https://docs.wise.com/api-docs/features/authentication-access/personal-tokens). 새 안내에는 미국·캐나다·호주·뉴질랜드·싱가포르·말레이시아 계좌만 가능하다고 더 넓게 적힘 — [Wise personal API token](https://docs.wise.com/guides/developer/auth-and-security/personal-api-token)
- Revolut: 개인 계좌용 공개 API 없음. Business API는 Grow·Scale·Enterprise 요금제 기업 고객만 — [Revolut help](https://help.revolut.com/en-AU/business/help/more/integrating-with-other-accounting-platforms/using-revolut-business-api/)
- 호주 Basiq: 공인 데이터 수신자(CDR ADR). 가격 정보가 페이지마다 다름(약정 사용자 수 기반 vs 연결당 월 과금·처음 100개 무료) — [Basiq pricing](https://basiq.io/pricing)
- 호주 CDR 제도 개요 — [Treasury: Consumer Data Right](https://treasury.gov.au/consumer-data-right)
- Sparkasse 푸시도 몇 시간 늦을 수 있다는 일화(Q1) — [iphone-ticker.de](https://www.iphone-ticker.de/kontoticker-apps-der-sparkassen-informieren-per-push-ueber-giro-umsaetze-102717/)

### Inferences
- **나라별로 보면** (추론):
  - 영국: Monzo·Starling 이용자는 은행 자체 API/웹훅이 있어 전달이 덜 필요하다. **Revolut**(개인 API 없음)·Lloyds 그룹·Barclays·HSBC·NatWest 이용자는 알림 전달이 가장 쉬운 실시간 경로다.
  - EU(독일·프랑스·스페인·이탈리아 등): GoCardless가 닫혀 개인 무료 길은 Enable Banking 정도. 은행 연동은 '하루 몇 번 가져오기'이지만 알림은 '바로'이므로, **즉시 반응이 필요한 일(입금 확인 → 물건 발송)** 에 알림 전달이 맞다.
  - 네덜란드: bunq는 자체 콜백이 있어 전달이 덜 필요. ING·Rabobank·ABN AMRO·Tikkie는 알림 전달 후보.
  - 호주: Up 이용자는 API·웹훅이 있음. 4대 은행(CommBank·ANZ·Westpac·NAB) 개인은 CDR을 직접 쓰기 어렵고(공인 수신자 경유) Basiq 등은 개발자·기업용이므로 알림 전달 가치가 크다.
  - 뉴질랜드: Akahu 개인 앱이 무료라 **가계부용 데이터는 Akahu가 더 낫다**. 알림 전달은 '즉시 알림'과 은행이 아닌 출처(Trade Me 판매, NZ Post)에 집중.
  - 우크라이나: monobank는 개인 API가 있다고 알려져 있지만 이번에 확인하지 않음(Gaps). PrivatBank 알림은 Telegram 봇으로도 오므로, 이미 Telegram 전달로 가계부에 넣는 도구가 있다(Q5).
- **알림 전달이 오픈뱅킹보다 나은 점**: (1) 즉시성, (2) 계약·인증서·90일 재동의가 없음, (3) 은행이 아닌 출처(중고마켓·배달·택배·숙박)까지 한 앱으로 처리, (4) 개인 API를 안 주는 곳(Revolut 개인, 중고마켓)도 가능.
- **알림 전달이 못하는 점**: 잔액·과거 내역 정확성은 은행 API가 낫다. 그래서 레시피 문서에 "이 은행은 공식 API가 있음(Monzo/Starling/bunq/Up/Akahu)" 안내를 붙여, 이용자가 둘을 함께 쓰게 하는 것이 정직하다.

### Gaps
- GoCardless 신규 가입 중단의 **공식 발표문과 날짜**는 찾지 못했다(Actual Budget 문서와 제3자 글만 확인).
- TrueLayer·Tink·Salt Edge·Yapily 의 개인 이용 가능 여부와 가격은 공식 페이지로 확인하지 못했다.
- monobank 개인 API(웹훅 포함) 존재 여부와 조건을 이번에 확인하지 못했다.
- 호주 CDR에서 개인이 공인 수신자 없이 자기 데이터를 받을 수 있는지 확인하지 못했다.
- Up 웹훅 이벤트 이름은 공식 문서가 아니라 제3자 정리로 확인했다.

---

## Q5. 이미 있는 오픈소스 프로젝트는 무엇이고, 무엇을 참고할 수 있나?

### Takeaway
"문자·알림 → 웹훅" 전달기는 이미 많고(SmsForwarder가 가장 큼), 가계부 쪽에는 Waterfly III(Firefly III 알림 연동), Home Assistant의 Last Notification 센서, Actual·Firefly III 은행 연동이 있다. 그러나 **나라·앱별 알림 문구를 모아 거래로 바꾸는 공용 '레시피 모음'은 찾지 못했다** — 이것이 이 프로젝트가 채울 빈자리다.

### Cited Findings
(별·라이선스·마지막 push 날짜는 2026-12-19 GitHub API 조회 결과)

| 프로젝트 | 하는 일 | 별 | 라이선스 | 마지막 push |
|---|---|---|---|---|
| [pppscn/SmsForwarder](https://github.com/pppscn/SmsForwarder) | 문자·전화·앱 알림을 규칙에 따라 webhook·Telegram·이메일 등으로 전달 | 29,670 | BSD-2-Clause | 2026-12-18 |
| [capcom6/android-sms-gateway](https://github.com/capcom6/android-sms-gateway) | API로 문자 보내기·받기(SMS 게이트웨이) | 6,135 | Apache-2.0 | 2026-12-18 |
| [bogkonstantin/android_income_sms_gateway_webhook](https://github.com/bogkonstantin/android_income_sms_gateway_webhook) | 받은 문자를 URL로 전달 | 724 | MIT | 2026-06-13 |
| [jinweijie/notify-me](https://github.com/jinweijie/notify-me) | 문자 받으면 Bark·이메일·Webhook 알림 | 632 | 없음 | 2025-08-27 |
| [BigShoots/NotificationWebhookApp](https://github.com/BigShoots/NotificationWebhookApp) | 앱 알림을 JSON으로 그대로 전달 | 48 | 없음 | 2025-06-30 |
| [ItsAzni/NotificationForwarder](https://github.com/ItsAzni/NotificationForwarder) | 알림을 webhook API로 전달 | 43 | MIT | 2026-04-26 |
| [we-digital/android-nomad-gateway](https://github.com/we-digital/android-nomad-gateway) | 문자·통화기록·푸시 알림 전달 | 24 | MIT | 2025-06-03 |
| [karuhun-developer/android-notification-forwarder](https://github.com/karuhun-developer/android-notification-forwarder) | 특정 앱 알림을 가로채 전달(Kotlin) | 22 | 없음 | 2026-11-27 |
| [Dragon-Born/message-mirror](https://github.com/Dragon-Born/message-mirror) | 알림+문자를 자기 서버로(Flutter, 셀프호스트) | 20 | MIT | 2025-11-08 |
| [dreautall/waterfly-iii](https://github.com/dreautall/waterfly-iii) | Firefly III 안드로이드 앱. 알림(Google Pay·은행 앱)으로 거래 만들기 | 748 | MIT | 2026-12-14 |
| [firefly-iii/data-importer](https://github.com/firefly-iii/data-importer) | Firefly III 가져오기(Enable Banking 등) | 871 | AGPL-3.0 | 2026-12-18 |
| [actualbudget/actual](https://github.com/actualbudget/actual) | 로컬 우선 가계부(은행 연동 지원) | 30,917 | MIT | 2026-12-18 |
| [home-assistant/android](https://github.com/home-assistant/android) | Home Assistant 앱(Last Notification 센서) | 4,128 | Apache-2.0 | 2026-12-18 |
| [jameskokoska/Cashew](https://github.com/jameskokoska/Cashew) | 가계부 앱(알림 연동 기능 여부는 미확인) | 4,902 | GPL-3.0 | 2026-03-09 |
| [skynet2/firefly-iii-privatbank-importer](https://beta.pkg.go.dev/github.com/skynet2/firefly-iii-privatbank-importer) | PrivatBank 알림을 Telegram 봇에 전달 → 검토 후 Firefly III에 입력 | 0 | MIT | 2025-08-24 |
| [ineffyble/UpToDiscord](https://github.com/ineffyble/UpToDiscord) | Up 웹훅 → Discord | 0 | MIT | 2021-07-28 (오래됨) |
| [xdavidhu/ynabSMS](https://github.com/xdavidhu/ynabSMS) | 은행 문자 파싱 → YNAB | 5 | 없음 | 2021-04-18 (오래됨) |
| [jwouda/bunq-importer](https://github.com/jwouda/bunq-importer) | bunq → Firefly III | 1 | AGPL-3.0 | 2020-03-15 (오래됨) |
| [rubenmazu/Automatic-expense-tracker](https://github.com/rubenmazu/Automatic-expense-tracker) | 루마니아 은행·Revolut 지출 자동 기록 | 0 | 없음 | 2026-03-10 |

- Waterfly III 최근 릴리스: 알림 리스너 시작 오류 수정, 특수한 경우의 알림 파싱 수정, "묻지 않고 알림에서 거래 추가" 옵션 — [newreleases.io](https://newreleases.io/project/github/dreautall/waterfly-iii/release/v1.1.0-beta.4)
- Home Assistant 'Last Notification' 센서: 기본은 모든 알림을 보내므로 허용 목록(allow list)을 쓰라고 권장, 상태가 바뀔 때만 업데이트 — [HA Companion sensors](https://companion.home-assistant.io/docs/core/sensors), [HA community](https://community.home-assistant.io/t/last-notification-sensor-stopped-updating/709150)

### Inferences
- SmsForwarder(BSD-2)는 **규칙 기반 전달기**로 가장 크지만 중국 메신저 중심이고, 레시피(나라·앱별 프리셋 + 표준 데이터 형식)는 없다 → 우리 앱의 차별점은 "레시피 + transaction.v1 같은 표준 형식 + 서버에서 받는 레시피 목록".
- Waterfly III(MIT)의 알림 파싱 코드는 은행 알림 → 거래 변환의 좋은 참고. MIT라 아이디어·코드 참고가 쉽다. AGPL(Firefly data-importer, bunq-importer)은 코드 복사에 주의.
- Home Assistant 이용자에게는 "HA 웹훅으로 보내는 레시피 출력"을 지원하면 바로 쓰인다(HA 센서는 마지막 알림 하나만 보여 줘서 연속 알림을 놓칠 수 있다는 이용자 글이 있음 — 우리 앱이 '모든 알림 큐 전달'로 이 약점을 메울 수 있음).
- 레시피 출력 대상(sink) 후보: 일반 webhook, Home Assistant webhook, Firefly III API, Actual(서버 API), Telegram 봇, ntfy 등.

### Gaps
- Waterfly III가 실제로 지원하는 은행·앱 목록과 파싱 규칙은 코드를 열어 보지 못했다.
- Cashew의 알림·문자 자동 입력 기능 유무를 확인하지 못했다.
- Firefly III Data Importer 공급자 목록 페이지는 403으로 열리지 않았다.

---

## Q6. 주의할 점: GDPR, OTP 제외, Android 15 OTP 가림, pushTAN

### Takeaway
개인이 자기 폰 알림을 자기 서버로 보내는 것은 GDPR의 '순수한 개인·가정 활동' 예외에 들 수 있지만, **판매자·가게처럼 사업 목적이면 예외가 아니다**. Android 15는 OTP가 든 알림을 일반 알림 리스너에게 "sensitive notification content hidden"으로 가린다. 독일식 pushTAN·photoTAN 앱과 인증 앱은 레시피 기본 제외 목록에 넣어야 한다.

### Cited Findings
- GDPR 제2조 2항 (c): 자연인이 순수하게 개인적·가정 활동으로 처리하는 경우 GDPR이 적용되지 않음. 회사·단체는 쓸 수 없는 예외 — [Irish DPC: household exemption](https://dataprotection.ie/en/faqs/general/what-household-exemption), [GDPR Art. 2 text](https://gdpr-text.com/en/read/article-2/)
- 전문·상업 활동과 연결되지 않아야 함(전문 18) / 인터넷에 불특정 다수에게 공개하면 예외가 아님(Lindqvist 판결) — [Irish DPC](https://dataprotection.ie/en/faqs/general/what-household-exemption), [Lindqvist 요약](https://www.thomashelbing.com/en/wissen/dsgvo-hub/rechtsprechung/1.4.43-eugh-lindqvist)
- Android 15: 2단계 인증 코드가 든 알림을 '민감'으로 표시하고, 신뢰되지 않은 NotificationListenerService에는 "sensitive notification content hidden"만 준다 — [Android Authority](https://www.androidauthority.com/android-15-sensitive-notifications-3416414), [Android Authority (OTP)](https://androidauthority.com/android-15-two-factor-authentication-codes-3492585)
- 이 제한을 푸는 권한 RECEIVE_SENSITIVE_NOTIFICATIONS 는 시스템 서명 앱이나 특정 역할(role) 앱만 받을 수 있고, 시험용으로 ADB로 줄 수 있다 — [Android Authority](https://www.androidauthority.com/android-15-sensitive-notifications-3416414). 이 필터가 Android System Intelligence에 의존한다는 주장은 한 곳에서만 봄 — [Juejin](https://juejin.cn/post/7428157656257478682)
- KDE Connect와 Microsoft Phone Link도 Android 15 이후 OTP 알림을 못 받는 문제를 겪음 — [KDE bug 495146](https://bugs.kde.org/show_bug.cgi?id=495146), [KDE Connect MR 492](https://invent.kde.org/network/kdeconnect-android/-/merge_requests/492), [Android Headlines: Phone Link](https://www.androidheadlines.com/2025/04/microsoft-fixes-phone-links.html)
- S-pushTAN(`com.starfinanz.mobile.android.pushtan`)은 Sparkasse의 "보안 승인" 앱 — [Google Play](https://play.google.com/store/apps/details?id=com.starfinanz.mobile.android.pushtan)
- PKO BP는 이상 카드 거래 때 '카드 임시 차단' SMS를 보냄(보안 문자도 일반 문자와 섞여 옴) — [PKO BP news](https://www.pkobp.pl/media/aktualnosci/produktowe/nietypowa-transakcja-karta-klienci-pko-banku-polskiego-w-aplikacji-moga-potwierdzic-ze-jest-bezpieczna)
- 택배 사칭 문자(Evri)가 흔함 — [Which?](https://www.which.co.uk/news/article/evri-hermes-text-delivery-scam-shipping-fee-ahKgx0F8kz9n)

### Inferences
- **기본 제외 목록(앱)**: S-pushTAN, Commerzbank photoTAN, comdirect photoTAN, Postbank BestSign, VR SecureGo, 각종 인증 앱(Authenticator류), 은행 앱의 '승인 요청' 알림. 레시피 파일 공통 'denylist'로 두고 이용자가 풀 수 없게(또는 강한 경고) 하는 것을 제안.
- **기본 제외 키워드(문자·알림)** — 여러 언어로: code, passcode, OTP, TAN, Bestätigungscode, code de vérification, código, codice, kod, engangskode, kertakäyttö, код. (제안 목록 — 실제 문구로 시험 필요)
- Android 15의 OTP 가림은 우리 앱 입장에서는 **안전장치로 반가운 일**이다(알림 경로에서는 OTP가 애초에 안 들어옴). 다만 은행 알림에 숫자 코드가 섞인 경우 정상 거래 알림도 가려질 수 있어, 레시피 시험 때 확인이 필요하다.
- **개인 가계부 용도** = 대체로 GDPR 개인 활동 예외. **판매자·가게·숙박 호스트 용도** = 손님 이름·주소·메시지가 들어오므로 GDPR이 적용될 가능성이 높다 → 레시피에 "손님 개인정보 칸은 기본으로 지우기(최소 수집)" 옵션을 두는 것이 좋다.
- 서버로 보내는 데이터는 레시피가 정한 칸만(예: transaction.v1) 보내고, 원문(raw)은 이용자가 켜야만 보내도록 하는 기본값이 데이터 최소화에 맞다.

### Gaps
- GDPR 개인 활동 예외 안에서 데이터 최소화 원칙(제5조 1항 c)이 적용되는지 공식 해석을 찾지 못했다.
- Android 15·16에서 **문자(SMS) 수신 경로**의 OTP도 가려지는지는 확인하지 못했다.
- Google Play의 문자 권한(READ_SMS/RECEIVE_SMS) 정책은 이번 범위에서 조사하지 않았다(다른 조사와 겹침).
- 영국 UK GDPR·스위스 FADP·호주 Privacy Act·뉴질랜드 Privacy Act 2020 의 개인 예외 범위는 조사하지 않았다.

---

## Q7. 나라별 우선순위 레시피 Top 5 (대상·경로·가치)

### Takeaway
이 지역 Top 레시피는 대체로 **(1) 은행/간편송금 '입금 바로 알림'(알림 경로)**, **(2) 중고마켓 '팔렸어요'**, **(3) 보관함·택배 도착**, **(4) 가게 결제 단말·배달 주문**, **(5) 카드 지출 가계부**의 순서다. 문자 레시피는 영국 Lloyds 그룹, 폴란드, 우크라이나 등에서만 상위에 든다.

### Cited Findings
- 각 순위의 근거는 위 Q1~Q6의 출처를 따른다. 핵심 근거: 은행 알림 경로(Q1: [Lloyds](https://www.lloydsbank.com/help-guidance/everyday-banking/profile-and-settings/text-alerts.html), [PKO BP](https://www.pkobp.pl/klient-indywidualny/aplikacja-iko-ipko/powiadomienia-bank-sms-email-push), [PrivatBank](https://privatbank.ua/viddalenyi-bankinh/povidomlennia-pro-rukh-koshtiv), [CommBank](https://www.commbank.com.au/digital-banking/transaction-notifications.html), [Swedbank Swish](https://www.swedbank.se/foretag/betala-och-ta-betalt/swish/swish-foretag/notiser-betalningar-aterbetalningar)), 개인 API 부재(Q4: [Revolut](https://help.revolut.com/en-AU/business/help/more/integrating-with-other-accounting-platforms/using-revolut-business-api/), [Actual: GoCardless 신규 불가](https://actualbudget.org/docs/advanced/bank-sync/)), 보관함 코드(Q3: [InPost](https://bliskociebie.inpost.pl/en/help-how-do-i-pick-package-if-i-only-have-text-message-pick-code), [Australia Post](https://auspost.com.au/receiving/collecting-missed-deliveries)), 중고마켓 판매 알림(Q2: [Vinted via Parcel2Go](https://www.parcel2go.com/content-hub/how-to-sell-on-vinted)).
- 모든 패키지 이름은 Q1~Q3 표의 신뢰도를 따른다.

### Inferences
(아래 순위는 위 사실을 바탕으로 한 **추론·제안**이다. "경로" = SMS / NOTI(앱 알림))

**영국**
1. 입금 바로 알림 — 개인·소상공인 — NOTI: Revolut / Monzo / Starling / Barclays / HSBC / NatWest / Santander (+Lloyds 그룹은 SMS 선택) — 가치: Revolut은 개인 API가 없어 유일한 실시간 길
2. Vinted·eBay·Depop '팔렸어요' — 중고 판매자 — NOTI `fr.vinted`, `com.ebay.mobile`, `com.depop` — 가치: 판매 장부 자동화, API 없음
3. 택배 도착·시간 창 — 가정 — NOTI/SMS: Royal Mail, Evri, DPD, InPost UK, Yodel — 가치: 가족 공유(사칭 문자 주의)
4. 가게 결제 단말 — 소상공인 — NOTI: SumUp, PayPal POS(Zettle), Square — 가치: 여러 단말 매출을 한곳에
5. Lloyds/Halifax/TSB 잔액·초과인출 문자 — 개인 — SMS — 가치: 문자만 쓰는 사람의 가계부

**독일**
1. 입금·출금 알림 — 개인·프리랜서 — NOTI: Sparkasse(Kontowecker), N26, ING DE, DKB, Trade Republic (+Sparkasse SMS 선택) — 가치: GoCardless가 닫혀 무료 연동이 줄었음. **S-pushTAN 등은 반드시 제외**
2. Kleinanzeigen 판매·메시지 — 개인 판매자 — NOTI `com.ebay.kleinanzeigen`
3. Post & DHL 택배·Packstation 도착 — 가정 — NOTI `de.dhl.paket`
4. PayPal 받은 돈 — 개인 판매자 — NOTI `com.paypal.android.p2pmobile`
5. 배달 주문(Lieferando/Just Eat Partner Hub, Uber Eats Manager) — 식당 — NOTI

**프랑스**
1. Vinted / leboncoin 판매 — 개인 판매자 — NOTI `fr.vinted`, `fr.leboncoin` — 가치: 프랑스는 Vinted 본거지, 가장 많은 이용자 예상
2. 입금 알림 — 개인 — NOTI: BoursoBank, Sumeria(옛 Lydia), Crédit Agricole, BNP, Revolut
3. La Poste/Colissimo·Chronopost 택배 — 가정 — NOTI `fr.laposte.lapostemobile`
4. 가게 결제 단말(SumUp, Zettle) — 소상공인 — NOTI
5. 사업자 계좌(Qonto) 입금 — 프리랜서 — NOTI `eu.qonto.qonto` (likely)

**스페인**
1. Bizum 받은 돈(은행 앱 알림 + "Bizum" 키워드) — 개인·소상공인 — NOTI: BBVA, CaixaBank, Santander — 가치: Bizum은 개인 간 결제가 매우 흔함, 가게도 개인 Bizum으로 받는 경우 확인용
2. Wallapop / Vinted 판매 — 개인 판매자 — NOTI `com.wallapop`, `fr.vinted`
3. Correos 택배 — 가정 — NOTI/SMS `es.correos.app`
4. Glovo / Uber Eats 주문 — 식당 — NOTI `com.deliveryhero.glovopartner`, `com.uber.restaurantmanager`
5. 카드 지출 가계부 — 개인 — NOTI (은행 앱 또는 Google Wallet)

**이탈리아**
1. Satispay Business 받은 돈 — 바·가게 — NOTI `com.satispay.spot` — 가치: 작은 가게 결제 확인
2. 입금 알림 — 개인 — NOTI: Intesa, UniCredit, Fineco
3. Subito / Vinted 판매 — 개인 판매자 — NOTI `it.subito`
4. 택배(BRT, Poste) — 가정 — NOTI/SMS
5. 배달 주문(Glovo, Just Eat, Deliveroo) — 식당 — NOTI

**네덜란드**
1. Tikkie 받은 돈 — 개인·동호회 — NOTI `com.abnamro.nl.tikkie` — 가치: 정산 확인 자동화
2. 입금 알림 — 개인 — NOTI: ING NL, Rabobank, ABN AMRO (bunq는 자체 콜백 있음 안내)
3. Marktplaats / Vinted 판매 — 개인 판매자 — NOTI `nl.marktplaats.android`
4. PostNL 택배 — 가정 — NOTI `nl.tpp.mobile.android`
5. 배달 주문(Thuisbezorgd/Just Eat Partner Hub) — 식당 — NOTI

**폴란드**
1. InPost 보관함 도착 + 수령 코드 — 가정 — NOTI `pl.inpost.inmobile` / SMS(설정 시) — 가치: 폴란드 택배의 핵심, 가족 공유 수요 큼(코드는 기본 마스킹)
2. Allegro / OLX / Vinted 판매·주문 — 판매자 — NOTI `pl.allegro`, `pl.tablica`
3. 입금·BLIK 알림 — 개인 — NOTI: PKO IKO, mBank / SMS: PKO 유료 SMS — 가치: SMS가 '즉시' 온다고 은행이 명시
4. 카드 지출 가계부 — 개인 — NOTI/SMS
5. 가게 결제 단말 — 소상공인 — NOTI

**북유럽 (SE/NO/DK/FI)**
1. Swish / Vipps / MobilePay 받은 돈 — 개인·가게·동호회 — NOTI `se.bankgirot.swish`, `se.getswish.business`, `no.dnb.vipps`, `dk.danskebank.mobilepay`, `fi.danskebank.mobilepay` — 가치: 북유럽 생활 결제의 중심. MobilePay→Vipps 이름 변경에 대비해 여러 패키지 허용
2. 입금 알림 — 개인 — NOTI: Swedbank, OP 등
3. PostNord / Budbee / Posti 택배 — 가정 — NOTI
4. Vinted / Tise 등 판매 — 개인 판매자 — NOTI
5. 배달 주문(Wolt, foodora) — 식당 — NOTI (Wolt 가맹점 앱은 미확인)

**스위스**
1. TWINT 받은 돈 — 개인·가게·장터 — NOTI(은행별 TWINT 앱 여러 개) — 가치: 스위스 대표 모바일 결제
2. 입금 알림 — 개인 — NOTI: PostFinance, UBS 등
3. 택배(Swiss Post) — 가정 — NOTI (패키지 미확인)
4. 가게 결제 단말 — 소상공인 — NOTI
5. 카드 지출 가계부 — 개인 — NOTI

**포르투갈**
1. MB WAY 받은 돈 — 개인·소상공인 — NOTI `pt.sibs.android.mbway` (받기 알림 형태는 미확인)
2. 입금 알림 — 개인 — NOTI(은행 앱, 미조사)
3. Vinted 판매 — 개인 판매자 — NOTI
4. 택배(CTT) — 가정 — 미조사
5. 카드 지출 가계부 — 개인 — NOTI

**우크라이나**
1. monobank 입출금 — 개인·FOP(개인사업자) — NOTI `com.ftband.mono` — 가치: 앱 알림만 씀
2. PrivatBank 입출금 — 개인 — NOTI `ua.privatbank.ap24` / SMS(유료 'All SMS') — 가치: 문자 쓰는 사람도 많음(스마트폰·인터넷 불안 대비)
3. Nova Post 도착·수령 — 가정·판매자 — NOTI `eu.novapost`
4. OLX 판매 — 개인 판매자 — NOTI(우크라이나 OLX 패키지 미확인)
5. Ukrposhta 택배 — 가정 — NOTI `ua.ukrposhta.android.app`

**호주**
1. 입금 알림(PayID 포함) — 개인·소상공인·tradie — NOTI: CommBank, ANZ, Westpac, NAB — 가치: 개인이 CDR을 직접 쓰기 어려움
2. Australia Post 보관함 도착 + 코드 — 가정 — NOTI `au.com.auspost.android` / SMS — 가치: 가족 공유(코드 마스킹 기본)
3. 가게 결제 단말(Square, SumUp, Zettle) — 소상공인 — NOTI
4. Gumtree / Facebook Marketplace / Airtasker 일거리 — 개인 — NOTI
5. 배달 주문(Uber Eats, DoorDash, Menulog) — 식당 — NOTI (참고: Up 이용자는 공식 웹훅 안내)

**뉴질랜드**
1. 입금 알림 — 개인·소상공인 — NOTI: Kiwibank, ASB, BNZ, Westpac NZ — 가치: '즉시'용(가계부 데이터는 Akahu가 무료라 그쪽 안내)
2. Trade Me 판매·낙찰 — 개인 판매자 — NOTI `nz.co.trademe.trademe` (likely)
3. NZ Post 택배 — 가정 — NOTI `nz.co.nzpost`
4. 가게 결제 단말 — 소상공인 — NOTI
5. 배달 주문(Uber Eats, DoorDash) — 식당 — NOTI

**여러 나라 공통으로 먼저 만들 레시피(제안)**
- `bank-incoming.*` (나라별 은행 패키지 묶음 + 언어별 입금 키워드) → transaction.v1
- `marketplace-sold.vinted` (Vinted는 영국·프랑스·스페인·이탈리아·네덜란드·폴란드·북유럽 공통) → order.v1
- `locker-arrived.inpost-pl`, `locker-arrived.auspost` → parcel.v1 (코드 마스킹 기본)
- `pos-sale.sumup / zettle / square` → transaction.v1 (direction: in)
- `wallet-card-spend.google-wallet` → transaction.v1 (direction: out) — Google Wallet 알림 형식은 미확인
- 공통 denylist: pushTAN·photoTAN·SecureGo·BestSign·인증 앱 + OTP 키워드

### Gaps
- 순위는 이용자 수·시장 점유율 자료가 아니라 위 사실과 판단에 기반한 제안이다. 나라별 앱 이용자 수 자료는 조사하지 않았다.
- 포르투갈 은행·CTT, 스위스 Swiss Post, 우크라이나 OLX, Tise(북유럽), Facebook Marketplace 의 패키지·알림 형식은 확인하지 못했다.
- 각 레시피의 실제 알림 제목·본문은 이용자 기여로 모아야 한다(공식 자료로는 거의 확인 불가).
