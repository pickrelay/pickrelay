# 남아시아·중동·아프리카 — 문자·앱 알림 레시피 조사 (2026-12-19 기준)

> 범위: 인도(가장 자세히), 파키스탄, 방글라데시, 스리랑카, 네팔 / UAE, 사우디, 이집트, 튀르키예 / 나이지리아, 케냐, 가나, 우간다, 탄자니아, 남아공, 에티오피아.
>
> **신뢰도 표기 규칙**
> - **confirmed** — 공식 출처에서 직접 확인. 앱 패키지 이름은 2026-12-19에 `play.google.com/store/apps/details?id=<패키지>` 페이지를 직접 열어 앱 제목·개발사가 맞는 것만 confirmed로 적었다(링크를 걸어 둠).
> - **likely** — 공식 문서는 못 찾았지만, 실제 문자를 모아 테스트하는 공개 소스 파서(서로 다른 저장소 1곳 이상)에 들어 있음.
> - **unverified** — 출처가 약하거나 하나뿐이고 근거가 불분명.
>
> 문자 예시는 모두 **가짜(합성) 값**이다. 형식만 공개 파서의 테스트 자료에서 따왔고, 이름·번호·금액은 바꿨다.
>
> 조사 도중 이 세션의 웹 검색 한도(전체 에이전트 공용)가 다 떨어져서, 뒤쪽 조사는 이미 찾은 페이지·GitHub 저장소 직접 읽기·Play 상세 페이지 직접 확인으로만 했다. 그래서 남아공·튀르키예·UAE/사우디 규제처럼 검색이 더 필요한 부분은 Gaps에 남겼다.

---

## 1. 인도 — DLT 발신번호(헤더) 형식과 -S/-T/-P/-G 꼬리표

### Takeaway
인도의 기업 문자 발신자는 `[통신사+권역 2글자]-[등록 헤더]-[종류 꼬리표]` 모양이다(예: `VM-HDFCBK-S`). 2025-05-06부터 통신사가 꼬리표(P/S/T/G)를 자동으로 붙인다. 레시피는 **가운데 헤더(HDFCBK 등)만** 보고 맞춰야 한다. 앞 2글자는 전달 경로라 바뀌고, 은행 입출금 알림도 실제로는 `-S`로 오는 경우가 많기 때문이다.

### Cited Findings
- 2025-05-06부터 DLT 플랫폼이 템플릿 종류에 따라 발신 ID 끝에 꼬리표를 붙인다. 예: `MSG91` → `MSG91-P` / `MSG91-S` / `MSG91-T` / `MSG91-G`. 대응: **-P** 광고·Service Explicit, **-S** Service Implicit, **-T** 거래(은행 OTP), **-G** 정부(TRAI 예외 헤더). 꼬리표는 플랫폼이 자동으로 붙이며 발신 기업은 바꿀 것이 없다 — [MSG91 도움말](https://msg91.com/help/dlt-registration-in-india/suffix-in-sms-sender-id)
- 형식은 "[Network][State]-[Brand]-[Type]"이고, 예시는 `VM-BLUDRT-S`(Vodafone·마하라슈트라·Blue Dart·Service)다. 예전 "Service Explicit" 종류는 없어지고 -P로 간다. 시작일은 2025-05-06(TCCCPR 2025 개정) — [Storyboard18 해설](https://www.storyboard18.com/how-it-works/why-your-sms-now-looks-like-a-code-trais-new-message-format-explained-70270.htm)
- 헤더의 첫 글자는 통신사(TSP), 둘째 글자는 서비스 권역(LSA)이다(검색 요약 기준) — [BSNL 실무규정 문서](https://bsnl.co.in/opencms/export/finresult/CoP_Entities_13112024_FINAL.pdf). 글자별 대응표는 예전 자료라 지금과 다를 수 있음(Videocon 등 사라진 통신사 포함) — [MSG91 접두어 설명(오래된 자료)](https://msg91.com/help/what-is-the-meaning-of-prefixes-like-dz-dm-iz-etc)
- 공개 파서 omoi-sms-parser(MIT)의 설계 메모: "앞 2글자는 전달 경로이니 절대 맞추지 말 것", 헤더는 영숫자 3~9자, 꼬리표는 **발신자가 아니라 통신사가** 붙인다. 쓰는 정규식은 `^[A-Z]{2}-[A-Z0-9]{3,9}(?:-[STPG])?$`이고, 꼬리표 없는 옛 형식(`HDFCBK`, `VMHDFCBK`)도 받는다. `-P`는 출금일 수 없으니 거래로 치지 않고, 그냥 전화번호에서 온 문자는 피싱으로 본다 — [omoi-sms-parser src/sender.ts](https://github.com/abhirajsinha/omoi-sms-parser/blob/master/src/sender.ts)
- 같은 은행이라도 실제 받은 문자의 꼬리표는 섞여 있다. 예: `JD-HDFCBK-S`·`AD-HDFCBK-S`(UPI 출금·입금), `VM-HDFCBK`(꼬리표 없음), `VM-AXISBK-S`·`AX-AXISBK-S`(UPI 출금), `AX-SBIUPI-S`, `CP-SBICRD`(카드) — [txnparse 규칙 파일(실제 이슈 링크 포함)](https://github.com/akshar2324/txnparse/tree/main/src/main/resources/txnparse/rules)

### Inferences
- 인도 레시피의 문자 출처는 "헤더 이름 목록(예: `HDFCBK`, `HDFCBN`) + 꼬리표 P 제외" 규칙으로 쓰는 것이 맞다. `-T`만 고르면 안 된다. MSG91 기준으로 -T는 은행 OTP 쪽이고, 입출금 알림은 -S로 많이 온다.
- 앞 2글자(VM/JD/AD/AX…)는 사람·통신사·지역마다 다르므로 레시피에 넣으면 안 된다.

### Gaps
- TRAI 원문(TCCCPR 2025 개정 고시)의 꼬리표 정의를 직접 읽지 못했다. 공식 접두어 대응표 PDF([TRAI Detail Header Prefixes](https://cms.trai.gov.in/sites/default/files/2024-09/Detail_Header_Prefixes_16062020.pdf))는 응답이 없어 열지 못했다.
- 휴대폰 문자 앱마다 헤더를 보여 주는 방식이 다를 수 있다(꼬리표를 빼고 보여 주는 앱 등). 이건 확인하지 못했다.

---

## 2. 인도 — 은행 발신 헤더, UPI 입출금·카드 사용 문자 형식

### Takeaway
주요 은행 헤더는 공개 파서 여러 곳에서 겹쳐 나와 **likely** 수준으로 쓸 수 있다. UPI 입금 문자에는 12자리 UPI 참조번호(RRN)와 보낸 사람 VPA(또는 이름)가 들어 있어, **가게 입금 확인 레시피**의 핵심 자료가 된다.

### Cited Findings
**은행별 헤더(가운데 부분)** — 출처: [txnparse 규칙](https://github.com/akshar2324/txnparse/tree/main/src/main/resources/txnparse/rules), [omoi 은행 헤더 목록](https://github.com/abhirajsinha/omoi-sms-parser/blob/master/src/sender.ts), [PennyWise 은행 파서 폴더](https://github.com/sarim2000/pennywiseai-tracker/tree/main/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank)

| 기관 | 헤더 | 신뢰도 |
|---|---|---|
| HDFC Bank | `HDFCBK`, `HDFCBN` (txnparse); omoi는 `HDFCCC`·`HDFCDC`도 HDFC 계열로 적음; PayZapp `PAYZAP` | likely |
| ICICI Bank | `ICICIB`, 카드 `ICICIT` | likely |
| SBI | `SBIUPI`, `SBIINB`, `SBIPSG`, `ATMSBI`, `CBSSBI`, `SBIBNK`; SBI Card `SBICRD` | likely |
| Axis Bank | `AXISBK`, `AXISMR` | likely |
| Kotak | `KOTAKB` (예: `VM-KOTAKB`, `VK-KOTAKB-S`), omoi에 `KTKREM` | likely |
| PNB | `PNBSMS`, `PNBINB` (omoi); `PNBBNK`, `PUNBN` (PennyWise) | likely |
| Bank of Baroda | `BOBSMS`, `BOBTXN`, `BOBIBK` (omoi) | likely |
| IDFC FIRST | `IDFCBK`, `IDFCFB` (PennyWise) | likely |
| Yes Bank | `YESBNK`, `YESBK` | likely |
| 기타 | Canara `CANBNK`, Union `UNIONB`/`UBOI`, IndusInd `INDUSB`, Federal `FEDBNK`, AU `AUBANK`, Paytm Payments Bank `PAYTMB`, PhonePe 지갑 `PHONPE`, India Post(Department of Post) `DOPBNK` | likely |

**UPI 입금(가게 입장 "돈 받음") 문자 형식** (값은 합성)
- HDFC: `Credit Alert! Rs.1,250.00 credited to HDFC Bank A/c XX0000 on 05-01-27 from VPA buyer@okbank (UPI 600000000001)` — 형식 출처 [txnparse hdfc.json](https://github.com/akshar2324/txnparse/blob/main/src/main/resources/txnparse/rules/hdfc.json)
- ICICI: `Dear Customer, Acct XX000 is credited with Rs 1,250.00 on 05-Jan-27 from SAMPLE NAME. UPI:600000000002-ICICI Bank.` — [txnparse icici.json](https://github.com/akshar2324/txnparse/blob/main/src/main/resources/txnparse/rules/icici.json)
- Axis(NEFT 입금): `INR 15,000.00 credited to A/c no. XX0000 on 05-01-27 at 10:02:33 IST. Info- NEFT/SAMPLE CORP. Avl Bal- INR 42,000.00 - Axis Bank` — [txnparse axis.json](https://github.com/akshar2324/txnparse/blob/main/src/main/resources/txnparse/rules/axis.json)

**UPI 출금 형식**
- HDFC: `Sent Rs.232.00 / From HDFC Bank A/C *0000 / To SAMPLE STORE / On 05/01/27 / Ref 600000000003` (줄바꿈 포함) — [txnparse hdfc.json](https://github.com/akshar2324/txnparse/blob/main/src/main/resources/txnparse/rules/hdfc.json)
- SBI: `Dear UPI user A/C X0000 debited by 5.00 on date 05Jan27 trf to SAMPLE NAME Refno 600000000004 ...` / `Rs85.0 debited@SBI UPI frm A/cX0000 on 05Jan27 RefNo 600000000005` — [txnparse sbi.json](https://github.com/akshar2324/txnparse/blob/main/src/main/resources/txnparse/rules/sbi.json)
- Axis: `INR 899.00 debited | A/c no. XX0000 | 05-01-27, 18:45:10 | UPI/P2M/600000000006/MERCHANT | Not you? ...` — [txnparse axis.json](https://github.com/akshar2324/txnparse/blob/main/src/main/resources/txnparse/rules/axis.json)
- HDFC 자동이체(e-Mandate): `Debit Alert! Your HDFC Bank A/c xx0000 has been debited Rs 1117 on 06th Oct' 2026 via Debit Mandate for SAMPLE_PVT` — [txnparse hdfc.json](https://github.com/akshar2324/txnparse/blob/main/src/main/resources/txnparse/rules/hdfc.json)

**신용카드 사용 형식**
- ICICI: `INR 2,150.00 spent using ICICI Bank Card XX0000 on 10-JAN-27 on SAMPLEMART. Avl Limit: INR 47,850.00. ...` — [txnparse icici.json](https://github.com/akshar2324/txnparse/blob/main/src/main/resources/txnparse/rules/icici.json)
- SBI Card: `Transaction of Rs.799.00 made on your SBI Credit Card ending 0000 at SAMPLE COM on 20/10/26. ...` — [txnparse sbicard.json](https://github.com/akshar2324/txnparse/blob/main/src/main/resources/txnparse/rules/sbicard.json)
- HDFC 카드: `Spent Rs.X On HDFC Bank Card xx0000 At MERCHANT On 2027-01-05` (txnparse가 "verified: false"로 표시 → **unverified**) — [txnparse hdfc.json](https://github.com/akshar2324/txnparse/blob/main/src/main/resources/txnparse/rules/hdfc.json)

**기존 파서** — saurabhgupta050890/transaction-sms-parser: TypeScript, MIT, 별 62개, 마지막 push 2026-05-27. 계좌 종류·마스킹 번호, 잔액(사용 가능/미결제), 거래(입출금·금액·참조번호·가맹점)를 뽑는다. Axis·ICICI·Kotak·HDFC·IDFC·Federal 등 은행과 Paytm·Amazon Pay 지갑을 지원한다. README 예시에 금액을 잘못 뽑은 것처럼 보이는 부분이 있음 — [GitHub](https://github.com/saurabhgupta050890/transaction-sms-parser)

### Inferences
- `transaction.v1`에 그대로 대응된다: institution(헤더→은행), direction(credited/debited), amount, currency=INR, counterparty(VPA·이름·가맹점), accountMask(XX0000), reference(UPI 12자리 / Ref No), balance(Avl Bal가 있을 때만).
- 같은 거래가 **은행 문자 + UPI 앱 알림**으로 두 번 오는 일이 흔하다. omoi는 "은행 문자만 장부에 올리고, 지갑·결제대행 문자는 보조 정보로만 쓴다"는 순위로 두 번 세는 문제를 막는다([sender.ts](https://github.com/abhirajsinha/omoi-sms-parser/blob/master/src/sender.ts)). 받는 서버에서 UPI 참조번호로 중복을 지우라고 레시피 설명에 적는 것이 좋다.

### Gaps
- 은행이 공식으로 밝힌 헤더 목록은 찾지 못했다(은행 사이트에서 "우리 헤더는 HDFCBK" 같은 공지를 확인하지 못함).
- Kotak·PNB·BoB·IDFC·Yes의 UPI 입금 문자 실제 형식은 이번에 직접 확인하지 못했다(헤더만 확인).

---

## 3. 인도 — UPI 앱·가게용 앱·판매자·배달·택배 앱(알림 출처)

### Takeaway
가게 입금 확인은 문자가 아니라 **가게용 앱 알림**(Paytm for Business, PhonePe Business, Google Pay for Business, BharatPe for Business)으로 받는 경우가 많다. 이 앱들을 읽는 공개 소스 "사운드박스 대체" 앱이 이미 있다. 패키지 이름은 Play에서 직접 확인했다.

### Cited Findings
**결제·가게 앱 (모두 2026-12-19 Play 페이지 확인 → confirmed)**
| 앱 | 패키지 | 쓰임 |
|---|---|---|
| Paytm for Business | [`com.paytm.business`](https://play.google.com/store/apps/details?id=com.paytm.business) | 가게 입금 알림(Paytm 사운드박스 쪽) |
| PhonePe Business | [`com.phonepe.app.business`](https://play.google.com/store/apps/details?id=com.phonepe.app.business) | 가게 입금 알림 |
| Google Pay for Business | [`com.google.android.apps.nbu.paisa.merchant`](https://play.google.com/store/apps/details?id=com.google.android.apps.nbu.paisa.merchant) | 가게 입금 알림 |
| BharatPe for Business | [`com.bharatpe.app`](https://play.google.com/store/apps/details?id=com.bharatpe.app) | 가게 입금 알림 |
| BHIM SBI Pay (Retail & Business) | [`com.sbi.upi`](https://play.google.com/store/apps/details?id=com.sbi.upi) | UPI |
| PhonePe | [`com.phonepe.app`](https://play.google.com/store/apps/details?id=com.phonepe.app) | 개인 UPI |
| Google Pay (India) | [`com.google.android.apps.nbu.paisa.user`](https://play.google.com/store/apps/details?id=com.google.android.apps.nbu.paisa.user) | 개인 UPI |
| Paytm | [`net.one97.paytm`](https://play.google.com/store/apps/details?id=net.one97.paytm) | 개인 UPI |
| BHIM | `in.org.npci.upiapp` — Play 검색 결과에 나옴(제목은 따로 확인 안 함) | likely |
| HDFC Bank App | [`com.hdfcbank.android.now`](https://play.google.com/store/apps/details?id=com.hdfcbank.android.now) | 은행 앱 |
| iMobile (ICICI) | [`com.csam.icici.bank.imobile`](https://play.google.com/store/apps/details?id=com.csam.icici.bank.imobile) | 은행 앱 |
| YONO SBI | [`com.sbi.lotusintouch`](https://play.google.com/store/apps/details?id=com.sbi.lotusintouch) | 은행 앱 |
| Axis Mobile | [`com.axis.mobile`](https://play.google.com/store/apps/details?id=com.axis.mobile) | 은행 앱 |
| Kotak Bank (새 앱) / Kotak Bank (Old) | [`com.kotak.bank.mobile`](https://play.google.com/store/apps/details?id=com.kotak.bank.mobile) / [`com.msf.kbank.mobile`](https://play.google.com/store/apps/details?id=com.msf.kbank.mobile) | 은행 앱 |
| PNB ONE | [`com.Version1`](https://play.google.com/store/apps/details?id=com.Version1) | 은행 앱 |
| bob World | [`com.bankofbaroda.bobworlddmb`](https://play.google.com/store/apps/details?id=com.bankofbaroda.bobworlddmb) | 은행 앱 |
| IDFC FIRST Bank | [`com.idfcfirstbank.optimus`](https://play.google.com/store/apps/details?id=com.idfcfirstbank.optimus) | 은행 앱 |
| IRIS by YES BANK | [`in.irisbyyes.app`](https://play.google.com/store/apps/details?id=in.irisbyyes.app) | 은행 앱 |

**판매자·배달·택배 앱 (confirmed)**
| 앱 | 패키지 |
|---|---|
| Flipkart Seller | [`com.flipkart.seller`](https://play.google.com/store/apps/details?id=com.flipkart.seller) |
| Amazon Seller | [`com.amazon.sellermobile.android`](https://play.google.com/store/apps/details?id=com.amazon.sellermobile.android) |
| Zomato Restaurant Partner | [`com.application.services.partner`](https://play.google.com/store/apps/details?id=com.application.services.partner) |
| Swiggy Partner App | [`in.swiggy.partnerapp`](https://play.google.com/store/apps/details?id=in.swiggy.partnerapp) |
| Delhivery: Courier App | [`com.delhiveryConsigneeApp`](https://play.google.com/store/apps/details?id=com.delhiveryConsigneeApp) |
| Shiprocket | [`com.shiprocket.shiprocket`](https://play.google.com/store/apps/details?id=com.shiprocket.shiprocket) |
| DAK SEWA (India Post, 개발: Centre for Excellence in Postal Technology) | [`info.indiapost.daksewa`](https://play.google.com/store/apps/details?id=info.indiapost.daksewa) |

- 공개 소스 UPI 사운드박스 앱 UPIPaymentAlert(MIT, 별 9개, 2026-12-17)는 문자와 알림을 **둘 다** 읽는다. PhonePe·Google Pay·Paytm·BHIM·Amazon Pay·Cred·FamPay와 은행 앱 25개 이상을 지원하고, 60초 창으로 중복을 지운다 — [README](https://github.com/official-Arvind/UPIPaymentAlert). 코드의 감시 목록에 `com.paytm.business`·`com.phonepe.app.business`·`com.google.android.apps.nbu.paisa.merchant`·`com.bharatpe.app`·`com.snapwork.hdfc`·`net.one97.paytm.merchant` 등이 들어 있다 — [NotificationListener.java](https://github.com/official-Arvind/UPIPaymentAlert/blob/main/app/src/main/java/io/github/official_arvind/upipaymentalert/NotificationListener.java)
- 위 목록 중 `com.snapwork.hdfc`(예전 HDFC 앱)와 `net.one97.paytm.merchant`는 2026-12-19 Play 상세 페이지에서 **Not Found**였다(내려갔거나 이름이 바뀐 것으로 보임) — Play 직접 확인 결과.
- UPIPaymentAlert는 받은 사람 이름을 뽑을 때 `received from NAME`, `NAME has paid|sent|transferred|credited` 같은 정규식을 쓴다 — [SmsParser.java](https://github.com/official-Arvind/UPIPaymentAlert/blob/main/app/src/main/java/io/github/official_arvind/upipaymentalert/smsparser/SmsParser.java)
- Blue Dart는 DLT 헤더 `BLUDRT`로 보낸다(예: `VM-BLUDRT-S`), Zomato는 `ZOMATO`(예: `KA-ZOMATO-S`) — [Storyboard18](https://www.storyboard18.com/how-it-works/why-your-sms-now-looks-like-a-code-trais-new-message-format-explained-70270.htm)

### Inferences
- 가게 사장님 레시피는 "가게용 앱 4종 알림 + 은행 UPI 입금 문자"를 묶은 꾸러미가 좋다. 앱 알림이 더 빠르고, 은행 문자는 정산 기준이 된다.
- 은행 앱이 바뀌면 패키지 이름도 바뀐다(HDFC: snapwork→hdfcbank.android.now, Kotak: msf.kbank→kotak.bank.mobile). 레시피의 패키지 목록은 **서버에서 갱신 가능한 데이터**여야 한다(구상의 "정적 파일로 받는 기능 목록"과 맞음).

### Gaps
- 가게용 앱 알림의 정확한 제목·본문 문구(예: Paytm for Business의 "Received ₹X from …")는 공식 자료나 실제 캡처로 확인하지 못했다. UPIPaymentAlert 정규식으로 짐작만 했다.
- Meesho 공급자(셀러) 앱: `com.meesho.supplier`, `com.meesho.supplierapp` 모두 Play에 없었다. 웹 패널만 있는지는 확인하지 못했다.
- Blue Dart 공식 앱: Play 검색에는 제3자 앱만 나왔다. India Post 송장 조회 공식 앱(Postinfo)의 현재 패키지도 확인하지 못했다(DAK SEWA만 확인).
- Delhivery·Ekart·Xpressbees의 DLT 헤더 이름은 출처를 찾지 못했다.

---

## 4. 모바일머니 — 발신자·형식·앱 (케냐, 탄자니아, 우간다, 가나, 나이지리아, 방글라데시, 파키스탄, 네팔, 에티오피아)

### Takeaway
아프리카와 남아시아에서는 **"가게가 모바일머니 입금 문자를 확인"**하는 것이 가장 값진 쓰임이다. 이미 같은 목적의 공개 소스 앱이 나라마다 여러 개 있다(방글라데시 bKash 검증, 에티오피아 가짜 입금 캡처 막기, 파키스탄 WooCommerce 자동 확인). 발신자는 주로 고정 이름이나 짧은 번호다(`MPESA`, `bKash`/`16247`, `8558`/`3737`, `127`, `MobileMoney`, `T-CASH`).

### Cited Findings
**케냐 — M-PESA (Safaricom)**
- 발신자 `MPESA` (likely, 여러 파서에서 공통) — [peteretelej/sms-transaction-parser 케냐 fixture](https://github.com/peteretelej/sms-transaction-parser/tree/main/src/jvmTest/resources/fixtures/kenya), [PennyWise MPESAParser 테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/test/kotlin/TestMPESAParser.kt)
- 형식(합성 값, 문장 모양은 위 fixture 그대로):
  - 받음: `QX00000000 Confirmed. You have received Ksh2,000.00 from SAMPLE NAME 0700000000 on 5/1/27 at 4:45 PM. New M-PESA balance is Ksh12,000.00.` — 은행에서 받을 때는 `from SAMPLE BANK KENYA LIMITED 123123`, 끝에 Pochi la Biashara 광고 문구가 붙는 예도 있음(PennyWise 테스트)
  - 보냄: `... Confirmed. Ksh1,500.00 sent to SAMPLE NAME 0700000000 on ... New M-PESA balance is Ksh8,500.00. Transaction cost, Ksh57.00.`
  - Paybill: `... Confirmed. Ksh2,400.00 sent to KPLC 777777 for account 12345678 on ... Transaction cost, Ksh33.00.`
  - Buy Goods(Till): `... Confirmed. Ksh500.00 paid to SAMPLE SUPERMARKET on ... Transaction cost, Ksh0.00.`
  - 출금: `... Withdraw Ksh5,000.00 from 123456 AGENT NAME New M-PESA balance is ...`
  - 맨 앞 10자리 영숫자가 거래 코드(reference).
- 가게 쪽: Safaricom **M-PESA Jumbe**는 가게 주인이 직원 최대 50명에게 입금 알림을 받게 한다(SMS·USSD, `*234#`). 직원 알림에는 거래번호·금액·가게 이름·결제 번호·시각만 있고, 손님 이름·번호는 JumbeID로 바뀌며 잔액은 없다. 손님용 Jumbe 영수증도 잔액을 뺀다 — [Tech-ish 2026-10-19](https://tech-ish.com/2026/10/19/mpesa-jumbe-pochi-staff-payment-alerts/)
- 앱(confirmed): My OneApp(M-PESA 앱, 제목이 바뀜) [`com.safaricom.mpesa.lifestyle`](https://play.google.com/store/apps/details?id=com.safaricom.mpesa.lifestyle), M-PESA for Business [`com.safaricom.mpesa.orgapp`](https://play.google.com/store/apps/details?id=com.safaricom.mpesa.orgapp), Equity Mobile [`ke.co.equitygroup.equitymobile`](https://play.google.com/store/apps/details?id=ke.co.equitygroup.equitymobile), KCB Mobile [`com.kcb.mobilebanking.android.mbp`](https://play.google.com/store/apps/details?id=com.kcb.mobilebanking.android.mbp)
- peteretelej 파서는 케냐 템플릿 27개(M-Pesa 받기·보내기·Paybill·Buy Goods·충전·출금, KCB, I&M, PesaLink, StanChart 등)를 갖고 있다. 템플릿이 **JSON 데이터**라 코드 없이 추가할 수 있다. 금액은 정수 최소 단위로 다룬다 — [README](https://github.com/peteretelej/sms-transaction-parser)

**탄자니아**
- 지원 발신자 목록 예: 은행 NMB·CRDB·NBC·Equity·Stanbic·ABSA·EXIM·DTB, 모바일머니 M-Pesa(Vodacom)·**Mixx by Yas(예전 Tigo Pesa)**·Airtel Money·HaloPesa·T-Pesa·AzamPesa·SelcomPesa·EzyPesa — [ezekiellemana/SMS-Finance-App README](https://github.com/ezekiellemana/SMS-Finance-App)
- 발신자 문자열(likely): `M-PESA`/`MPESA`/`VODACOM`, `MIXX BY YAS`/`TIGOPESA`, `CRDB`, `NMB`, `SELCOM` — [PennyWise 파서 폴더](https://github.com/sarim2000/pennywiseai-tracker/tree/main/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank)
- 형식(합성): Mixx `Transfer Successful. New balance is TSh 15,000. You have received TSh 15,000 from SAMPLE BANK; SAMPLE NAME with TxnId: 00000000000000. ... 14/06/26 19:08.` / M-Pesa TZ `0000XXXX Confirmed. You have received TZS 175,000.00 from SAMPLE NAME - NMB (201XXXXXXXX) on 2027-01-05 11:50. Updated balance is TZS ...` — [PennyWise MixxByYas 테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/test/kotlin/com/pennywiseai/parser/core/bank/MixxByYasParserTest.kt), [Tanzania 테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/test/kotlin/com/pennywiseai/parser/core/bank/TanzaniaParserTest.kt)
- 앱(confirmed): M-Pesa Tanzania [`com.vodafone.mpesa.tanzania`](https://play.google.com/store/apps/details?id=com.vodafone.mpesa.tanzania), M-PESA Business Tanzania [`com.vodacom.mpesa.tz.business`](https://play.google.com/store/apps/details?id=com.vodacom.mpesa.tz.business), Mixx Tanzania [`tz.tigo.mfsapp`](https://play.google.com/store/apps/details?id=tz.tigo.mfsapp), My Airtel(Airtel Africa) [`com.airtel.africa.selfcare`](https://play.google.com/store/apps/details?id=com.airtel.africa.selfcare), Airtel Money Merchant [`com.axieva.airtelmps`](https://play.google.com/store/apps/details?id=com.axieva.airtelmps)

**가나 — MTN MoMo, Telecel Cash, AirtelTigo**
- 발신자(likely): MTN `MobileMoney`, Telecel `T-CASH` — [MomoBridge 테스트·샘플](https://github.com/QuayeDNA/MomoBridge/blob/main/app/src/test/java/com/momobridge/domain/parser/SmsParserIntegrationTest.kt), momoparse 글에서도 `MobileMoney`·`TelecelCash`를 예로 듦 — [dev.to](https://dev.to/theboylexis/-how-i-parse-15-momo-sms-formats-with-95-accuracy-47hg)
- 가게 입금 형식(합성): `Payment received for GHS 18.00 from SAMPLE NAME. Current Balance GHS 150.00. Transaction ID: 00000000. Reference: SAMPLE.` — [MomoBridge FieldExtractorTest](https://github.com/QuayeDNA/MomoBridge/blob/main/app/src/test/java/com/momobridge/domain/parser/FieldExtractorTest.kt). MomoBridge는 "가나용 기기 안 MoMo 입금 확인 앱"이다(별 0, 라이선스 없음, 2026-09-19).
- momoparse(파이썬, MIT, `pip install momoparse`)는 MTN·Telecel·AirtelTigo 형식 15개 이상을 다룬다. MTN은 "Payment made for…", Telecel은 긴 숫자 거래번호로 시작, AirtelTigo는 "TXN" 거래번호로 시작한다 — [dev.to](https://dev.to/theboylexis/-how-i-parse-15-momo-sms-formats-with-95-accuracy-47hg), [GitHub](https://github.com/theboylexis/momo-parse-api)
- 앱(confirmed): MoMo(MTN Group Fintech) [`mtnft.momo.consumer`](https://play.google.com/store/apps/details?id=mtnft.momo.consumer), MoMo Business [`mtnft.momo.groupbiz`](https://play.google.com/store/apps/details?id=mtnft.momo.groupbiz), myMTN Ghana [`com.mtngh.mymtn`](https://play.google.com/store/apps/details?id=com.mtngh.mymtn), Telecel Play [`com.myvodafone.app`](https://play.google.com/store/apps/details?id=com.myvodafone.app), Telecel Merchant Pro [`com.telecel.merchantpro.flood`](https://play.google.com/store/apps/details?id=com.telecel.merchantpro.flood)

**우간다 — MTN MoMo, Airtel Money**
- 앱(confirmed): MoMo [`mtnft.momo.consumer`](https://play.google.com/store/apps/details?id=mtnft.momo.consumer), MoMo Merchant(개발사 MTN) [`com.mtn.merchantapp`](https://play.google.com/store/apps/details?id=com.mtn.merchantapp), MoMo Agent [`com.mtn.agentapp`](https://play.google.com/store/apps/details?id=com.mtn.agentapp), My Airtel [`com.airtel.africa.selfcare`](https://play.google.com/store/apps/details?id=com.airtel.africa.selfcare), Airtel Money Merchant [`com.axieva.airtelmps`](https://play.google.com/store/apps/details?id=com.axieva.airtelmps)

**나이지리아 — MoMo PSB, OPay, Moniepoint, PalmPay**
- 앱(confirmed): MoMo PSB NG [`com.mtngroupfintech.consumerapp`](https://play.google.com/store/apps/details?id=com.mtngroupfintech.consumerapp), OPay [`team.opay.pay`](https://play.google.com/store/apps/details?id=team.opay.pay), OPay Business [`team.opay.pay.merchant.service`](https://play.google.com/store/apps/details?id=team.opay.pay.merchant.service), Moniepoint Business Banking [`com.moniepoint.business`](https://play.google.com/store/apps/details?id=com.moniepoint.business), Moniepoint Personal Banking [`com.moniepoint.personal`](https://play.google.com/store/apps/details?id=com.moniepoint.personal), PalmPay [`com.transsnet.palmpay`](https://play.google.com/store/apps/details?id=com.transsnet.palmpay), PalmPay Business [`com.transsnet.palmpartner`](https://play.google.com/store/apps/details?id=com.transsnet.palmpartner)
- 발신자(likely): OPay `OPAY`, Moniepoint `MONIEPOINT`/`MONNIFY` — [PennyWise 파서](https://github.com/sarim2000/pennywiseai-tracker/tree/main/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank)
- 형식(합성): OPay `Dear OPay user, N500.00 has been credited for Transfer via E-Channel on 05-Jan-2027 16:28.` — [PennyWise OPay 테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/test/kotlin/TestOpayBankParser.kt) / Moniepoint `CREDIT ALERT / Acc: 000****000 (Personal) / Amt: NGN1,000.00 / Bal: NGN5,000.00 / Date: 05/01/27 / Time: 03:09 PM / Desc: Transfer from SAMPLE NAME` — [PennyWise Moniepoint 테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/test/kotlin/TestMoniepointParser.kt)

**방글라데시 — bKash, Nagad, Rocket**
- 발신자(likely, 두 곳 이상에서 일치): bKash `bKash`·`16247`, Nagad `NAGAD`(`Nagad`)·`16167`, Rocket(DBBL) `16216` — [bd-trx-parser README](https://github.com/nadimtuhin/bd-trx-parser), [Mr-SxR README](https://github.com/Mr-SxR/bKash-Nagad-Payment-Auto-Verification)
- 형식(합성, 모양은 [bd-trx-parser fixture](https://github.com/nadimtuhin/bd-trx-parser/blob/main/tests/fixtures/sms.py)와 [PennyWise bKash 테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/test/kotlin/TestBkashParser.kt)):
  - bKash 받음: `You have received Tk 1,250.00 from 01700000000. Ref sample. Fee Tk 0.00. Balance Tk 15,000.00. TrxID AB00CD00EF at 05/01/2027 18:30`
  - bKash 가게 결제: `Payment Tk 300.00 to SAMPLE-RM00000 successful. Fee Tk 0.00. Balance Tk 1,234.56. TrxID ...`
  - Nagad 받음(여러 줄): `Money Received. / Amount: Tk 1,500.00 / Sender: 01700****00 / Ref: N/A / TxnID: 00ABCD00 / Balance: Tk 2,345.67 / 05/01/2027 14:05`
  - 해외 송금은 본 송금 문자 + 정부 장려금(2.5%) 문자가 따로 오고 둘 다 잔액이 없다 — [bd-trx-parser README](https://github.com/nadimtuhin/bd-trx-parser)
- 앱(confirmed): bKash [`com.bKash.customerapp`](https://play.google.com/store/apps/details?id=com.bKash.customerapp), bKash Merchant [`com.bKash.merchantapp`](https://play.google.com/store/apps/details?id=com.bKash.merchantapp), bKash Agent [`com.bkash.businessapp`](https://play.google.com/store/apps/details?id=com.bkash.businessapp), Nagad [`com.konasl.nagad`](https://play.google.com/store/apps/details?id=com.konasl.nagad), Rocket [`com.dbbl.mbs.apps.main`](https://play.google.com/store/apps/details?id=com.dbbl.mbs.apps.main)
- 같은 목적의 공개 소스: zenjahid/bKash-Sync(MIT, 별 55, 2026-05-28) — bKash "You have received Tk" 문자를 잡아 **자기 Cloudflare 서버**로 동기화한다 — [GitHub](https://github.com/zenjahid/bKash-Sync). Mr-SxR(라이선스 없음, 별 14) — bKash·Nagad·Rocket·uPay 문자를 읽어 API로 서버에 보내 자동 결제 확인 — [GitHub](https://github.com/Mr-SxR/bKash-Nagad-Payment-Auto-Verification). 결제 게이트웨이 짝 앱도 있다: profess0rpay-app(AGPL-3.0, 별 6), piprapay-sms-companion-app(라이선스 없음) — GitHub 검색 결과(2026-12-19).

**파키스탄 — JazzCash, Easypaisa, Raast**
- 발신 짧은 번호(likely, 서로 다른 두 저장소에서 일치): JazzCash `8558`, Easypaisa `3737` — [payrelay JazzCashParser.php](https://github.com/alsaeeddev/payrelay-woo-autoverify/blob/main/plugin/manual-payment-autoverify/includes/Parser/JazzCashParser.php), [fraudguard-mcp README](https://github.com/MehaalKhan3964/fraudguard-mcp)
- payrelay(GPL-2.0)는 WordPress 플러그인으로, JazzCash·Easypaisa·은행 입금 문자의 거래 ID를 주문과 맞춰 수동 결제를 자동 확인한다 — [GitHub](https://github.com/alsaeeddev/payrelay-woo-autoverify)
- 은행 Raast(즉시이체) 입금 형식 예(Faysal, 합성): `SAMPLE NAME A/c # *0000 received PKR 500.00 via RAAST from SAMPLE IBAN *0000 on 05-Jan-27 at 04:22 PM Ref#:000000000000` — [PennyWise Faysal 테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/test/kotlin/com/pennywiseai/parser/core/bank/FaysalBankParserTest.kt). Faysal 발신자: `FBL`·`FAYSAL`·`8756` (likely)
- 앱(confirmed): JazzCash [`com.techlogix.mobilinkcustomer`](https://play.google.com/store/apps/details?id=com.techlogix.mobilinkcustomer), JazzCash Business [`com.ibm.jazzcashmerchant`](https://play.google.com/store/apps/details?id=com.ibm.jazzcashmerchant), easypaisa [`pk.com.telenor.phoenix`](https://play.google.com/store/apps/details?id=pk.com.telenor.phoenix)

**네팔 — eSewa, Khalti, Fonepay**
- 앱(confirmed): eSewa [`com.f1soft.esewa`](https://play.google.com/store/apps/details?id=com.f1soft.esewa), eSewa Business [`com.esewa.merchant`](https://play.google.com/store/apps/details?id=com.esewa.merchant), Khalti [`com.khalti`](https://play.google.com/store/apps/details?id=com.khalti), FoneBiz by Fonepay [`com.f1soft.fonepay.merchant`](https://play.google.com/store/apps/details?id=com.f1soft.fonepay.merchant), Fonepay App [`com.fonepay`](https://play.google.com/store/apps/details?id=com.fonepay), IME Pay [`com.swifttechnology.imepay`](https://play.google.com/store/apps/details?id=com.swifttechnology.imepay)
- Paisa Aayo(GPL-3.0, 2026-12-09): eSewa·Khalti·Fonepay QR·IME Pay·ConnectIPS·은행 문자 입금을 네팔어/영어로 읽어 주는 공개 소스 "사운드박스". NotificationListenerService를 쓰고, 개인 번호에서 온 문자(사기)·OTP·돈 요청·실패 거래·광고를 거르고, 송금인이 쓴 메모는 읽지 않는다 — [README](https://github.com/mk-manishkandel/Paisa-Aayo)
- 네팔 은행 문자 발신자(likely): `NMB_ALERT`, `NABIL_ALERT`, `SBL_ALERT`(Siddhartha), `NBL_ALERT`(Nepal Bank), `NSBI_ALERT`, `MBL_ALERT`(Machhapuchchhre), `LBBL_SMART`, `PRIME_ALERT`, `CTZN_ALERT`, `SC_ALERT`, `LAXMI`, `EVEREST` — [PennyWise 파서](https://github.com/sarim2000/pennywiseai-tracker/tree/main/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank)

**에티오피아 — telebirr, CBE Birr, M-PESA Ethiopia**
- 발신자(likely): telebirr `127`, CBE `CBE`, Bank of Abyssinia `BOA`, Awash `AWASH`, Dashen `DASHENBANK`, Zemen, Siket, ZamZam(`AB-ZAMZAM-S`) — [PennyWise 파서](https://github.com/sarim2000/pennywiseai-tracker/tree/main/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank)
- 형식(합성): telebirr `Dear SAMPLE You have received ETB 1,000.00 from SAMPLE NAME(2519****0000) on 05/01/2027 16:51:21. Your transaction number is XXXXXXXXXX. Your current E-Money Account balance is ETB 9,719.23. Thank you for using telebirr Ethio telecom` / CBE `Dear SAMPLE your Account 1*********0000 has been Credited with ETB 3,000.00 from SAMPLE, on 05/01/2027 at 12:37:24 with Ref No ********* Your Current Balance is ETB 3,104.87. Thank you for Banking with CBE!` — [PennyWise Telebirr 테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/test/kotlin/TestTelebirrParser.kt), [CBE 테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/test/kotlin/TestCBEBankParser.kt)
- 에티오피아에는 "가짜 입금 캡처/영수증을 막는 가게용 검증" 공개 소스가 몰려 있다: paste-to-verify(MIT, 별 3), ethio-pay-verify(별 2), payment-proof-ledger("가짜 Telebirr/CBE 입금 증거를 잡기 위해 판매와 실제 입금 문자를 맞춤"), suq-smart(가게 POS) — GitHub 검색 결과(2026-12-19). 파서 라이브러리: eyobbegashaw/ethio-bank-sms-parser(TypeScript, README는 MIT라고 적었지만 GitHub는 라이선스 파일을 감지하지 못함, 별 5, 2026-11-20) — CBE·telebirr·Awash·Dashen·BoA·M-PESA Ethiopia·CBEBirr 지원 — [GitHub](https://github.com/eyobbegashaw/ethio-bank-sms-parser)
- 앱(confirmed): telebirr [`cn.tydic.ethiopay`](https://play.google.com/store/apps/details?id=cn.tydic.ethiopay), telebirr partner [`cn.tydic.ethiopartner`](https://play.google.com/store/apps/details?id=cn.tydic.ethiopartner), CBEBirr Plus [`prod.cbe.birr`](https://play.google.com/store/apps/details?id=prod.cbe.birr), Commercial Bank of Ethiopia [`com.combanketh.mobilebanking`](https://play.google.com/store/apps/details?id=com.combanketh.mobilebanking), M-PESA Safaricom Ethiopia [`et.safaricom.mpesa.lifestyle`](https://play.google.com/store/apps/details?id=et.safaricom.mpesa.lifestyle), M-PESA Business Ethiopia [`et.safaricom.mpesa.business`](https://play.google.com/store/apps/details?id=et.safaricom.mpesa.business)

### Inferences
- 모바일머니 문자는 거의 다 "거래번호 + 금액 + 상대(이름·번호) + 잔액" 구조라 `transaction.v1` 하나로 묶을 수 있다. 다만 같은 회사도 종류마다 문장이 완전히 다르다(M-Pesa 5종 이상, bKash 8종 이상). 그래서 "모든 문장을 앱이 해석"하기보다, 기본은 **원문 그대로 보내기(message.v1)**로 하고 해석은 받는 서버나 선택 레시피에 맡기는 구상이 현실적이다.
- 가게 입금 확인에서 제일 큰 위험은 **가짜 문자(개인 번호에서 보낸 "돈 보냈어요" 문자)**와 **가짜 캡처**다. 레시피는 발신자를 공식 이름·짧은 번호로만 정해야 한다. Paisa Aayo·omoi도 개인 번호 문자를 막는다.
- Jumbe처럼 통신사가 "직원에게는 손님 번호를 가린다"는 방향으로 가므로, 우리 레시피에도 "상대방 번호 가리기" 선택지가 있으면 좋다.

### Gaps
- M-Pesa **가게 Till 번호가 손님 결제를 받을 때** 오는 문자의 정확한 문장은 공식 자료로 확인하지 못했다(Safaricom PDF가 403으로 막힘). 위 형식은 개인 쪽 문자다.
- 우간다 MTN·Airtel, 나이지리아 MoMo PSB, Uganda/Tanzania Airtel Money의 문자 발신자 이름은 출처를 찾지 못했다.
- eSewa·Khalti·Fonepay 앱 알림의 실제 문구는 확인하지 못했다(Paisa Aayo 테스트 파일을 보면 확인 가능할 것으로 보임).
- 파키스탄 JazzCash·Easypaisa 입금 문자의 실제 문장 전체는 확인하지 못했다(정규식에서 "received/credited Rs|PKR" 모양만 확인).

---

## 5. 은행 — 나이지리아, 남아공, 이집트, UAE·사우디, 튀르키예, 스리랑카

### Takeaway
나이지리아·이집트·사우디·UAE·스리랑카는 공개 파서(주로 PennyWise)에 실제 형식과 발신자가 들어 있어 레시피를 바로 만들 수 있다. **남아공과 튀르키예는 공개 소스 자료가 거의 없어** 처음에는 앱 알림 출처 + 원문 보내기로 시작하는 것이 맞다.

### Cited Findings
**나이지리아 은행**
- 발신자(likely): GTBank `GTBank`/`GTB`, Zenith `ZENITHBANK`, Access `ACCESSBANK`, Jaiz `JAIZ`, Keystone `KEYSTONE`, VFD `VFD`, Standard Chartered NG `SCBANK` — [PennyWise 파서](https://github.com/sarim2000/pennywiseai-tracker/tree/main/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank)
- 형식(합성, 여러 줄):
  - GTBank: `Acct:******0000 / Amt:NGN15,000.00 DR / Desc:OUTWARD TRANSFER TO SAMPLE / Bal:NGN20,000.00 / Date:2027-01-05 9:36AM` (CR이면 입금) — [PennyWise GTBank 테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/test/kotlin/TestGTBankParser.kt)
  - Access: `Credit / Amt:NGN260,000.00 / Acc:000******000 / Desc:... / Date:05/01/2027 / Avail Bal:NGN...` — [PennyWise Access 테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/test/kotlin/TestAccessBankParser.kt)
  - Zenith: `Acct:000****000 / DT:05/01/2027 03:23:17 PM / (설명) / DR Amt:650.00 / Bal:289.69` — [PennyWise Zenith 테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/test/kotlin/TestZenithBankParser.kt)
- 앱(confirmed): GTWorld [`com.gtbank.gtworldv1`](https://play.google.com/store/apps/details?id=com.gtbank.gtworldv1), Access More [`com.accessbank.nextgen`](https://play.google.com/store/apps/details?id=com.accessbank.nextgen), Zenith Bank Mobile App [`com.zenithBank.eazymoney`](https://play.google.com/store/apps/details?id=com.zenithBank.eazymoney), FirstMobile [`com.firstbank.firstmobile`](https://play.google.com/store/apps/details?id=com.firstbank.firstmobile), Kuda [`com.kudabank.app`](https://play.google.com/store/apps/details?id=com.kudabank.app), Kuda Business [`com.kuda.business`](https://play.google.com/store/apps/details?id=com.kuda.business). UBA는 Play에 UBA 공식 앱이 여러 개 있다: [`com.uba.vericash`](https://play.google.com/store/apps/details?id=com.uba.vericash), [`com.ubanquity.redd.uba`](https://play.google.com/store/apps/details?id=com.ubanquity.redd.uba), [`com.appzillon.ubaretail`](https://play.google.com/store/apps/details?id=com.appzillon.ubaretail) — 어느 것이 현재 주력인지는 미확인.

**남아공 은행**
- 앱(confirmed): FNB Banking App [`za.co.fnb.connect.itt`](https://play.google.com/store/apps/details?id=za.co.fnb.connect.itt), Capitec Bank [`capitec.acuity.mobile.prod`](https://play.google.com/store/apps/details?id=capitec.acuity.mobile.prod), Standard Bank / Stanbic Bank [`com.sbg.mobile.phone`](https://play.google.com/store/apps/details?id=com.sbg.mobile.phone), Absa Banking App [`com.barclays.absa.banking`](https://play.google.com/store/apps/details?id=com.barclays.absa.banking), Nedbank Money [`za.co.nedbank`](https://play.google.com/store/apps/details?id=za.co.nedbank)
- GitHub 검색 "south africa bank sms"에서 거래 문자 파서는 하나도 없었다(사기 교육 앱 1개만) — GitHub 검색 결과(2026-12-19). PennyWise에도 FNB·Capitec·Absa·Nedbank 파서가 없다 — [PennyWise 파서 폴더](https://github.com/sarim2000/pennywiseai-tracker/tree/main/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank)

**이집트**
- 발신자(likely): NBE(Al Ahly) `ALAHLY` 포함, CIB `CIB`, Banque Misr `BANQUEMISR`, Mashreq Neo `MASHREQNEO`, Arab Bank — [PennyWise 파서](https://github.com/sarim2000/pennywiseai-tracker/tree/main/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank)
- NBE 형식은 아랍어다. 카드 사용 `تم خصم 200 EGP من بطاقة الخصم المباشر رقم0000 عند SAMPLE يوم05/01/27 ... المتاح800.00EGP`, **InstaPay 즉시이체 입금** `تم إضافة تحويل لحظي لحسابكم رقم 0000 بمبلغ 400.00 جم من (이름) رقم مرجعي (번호)` ("귀하 계좌에 즉시이체가 들어왔습니다") — [PennyWise NBE 파서](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank/NationalBankOfEgyptParser.kt), [NBE 테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/test/kotlin/com/pennywiseai/parser/core/bank/NationalBankOfEgyptParserTest.kt). Mashreq Egypt 파서도 "InstaPay Transfer" 종류를 따로 다룬다 — [MashreqEgyptParser](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank/MashreqEgyptParser.kt)
- 앱(confirmed): InstaPay Egypt [`com.egyptianbanks.instapay`](https://play.google.com/store/apps/details?id=com.egyptianbanks.instapay), CIB Mobile Banking [`com.cibeg.ddc1.digitalbanking.live`](https://play.google.com/store/apps/details?id=com.cibeg.ddc1.digitalbanking.live), NBE Mobile [`com.ofss.obdx.and.nbe.com.eg`](https://play.google.com/store/apps/details?id=com.ofss.obdx.and.nbe.com.eg), NBE-PhoneCash(지갑) [`com.emeint.android.mwallet`](https://play.google.com/store/apps/details?id=com.emeint.android.mwallet), BM Online(Banque Misr) [`com.BanqueMisr.MobileBanking`](https://play.google.com/store/apps/details?id=com.BanqueMisr.MobileBanking), myfawry [`com.fawry.myfawry`](https://play.google.com/store/apps/details?id=com.fawry.myfawry)

**UAE**
- 발신자(likely): Emirates NBD `EMIRATESNBD`/`ENBD`, ADCB `ADCB`, FAB `FAB`/`ADFAB`, Emirates Islamic `EI SMS`, Mashreq `SHREQ`(대소문자 섞임) — [PennyWise 파서](https://github.com/sarim2000/pennywiseai-tracker/tree/main/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank)
- ENBD 형식(합성): `Purchase of AED 27.74 with Credit Card ending 0000 at SAMPLE, Dubai. Avl Cr. Limit is AED 30,978.13` / `AED 2,500.00 credited to A/C xxxx0000 on 05-Jan-27. Available Balance: AED 25,750.00` — [PennyWise ENBD 테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/test/kotlin/com/pennywiseai/parser/core/bank/EmiratesNBDParserTest.kt)
- 앱(confirmed): ENBD X [`com.emiratesnbd.android`](https://play.google.com/store/apps/details?id=com.emiratesnbd.android)

**사우디**
- 발신자(likely): Al Rajhi `ALRAJHI`/`AlRajhiBank`/아랍어 `الراجحي`, SNB `SNB`/`ALAHLI`, SAB `SAB`/`SABB`, BSF `BSF`(`AD-BSF-S`, `VK-BSF-T`처럼 인도식 꼬리표가 붙은 예도 있음), Alinma `ALINMA`, STC Bank `STCBANK`/`STC`/`STCPAY`, D360 `D360Bank`, Barq `BARQAPP`, Mobily Pay `MOBILYPAY` — [PennyWise 파서](https://github.com/sarim2000/pennywiseai-tracker/tree/main/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank)
- 형식(합성): Al Rajhi `PoS Purchase / By:0000;mada / Amount: 12.34 SAR / At: SAMPLE STORE / 05/01/2027 10:20` — [PennyWise AlRajhi 테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/test/kotlin/TestAlRajhiBankParser.kt); STC Bank `**0000 Purchase / Via:0000 / Amount: 12.34 SAR / From: SAMPLE MERCHANT / At: 05/01/27 00:00` — [STC Bank 테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/test/kotlin/com/pennywiseai/parser/core/bank/STCBankParserTest.kt); SNB 아랍어 `شراء نقاط بيع SamsungPay / بـSAR 12.34 / من SAMPLE / مدى *0000 / في ...` — [SNB 테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/test/kotlin/com/pennywiseai/parser/core/bank/SNBAlAhliBankParserTest.kt). 사우디용 `SaudiTransactionMessageGuards`(사우디 전용 거르기 규칙)도 따로 있다.
- 앱(confirmed): alrajhi bank [`com.alrajhiretailapp`](https://play.google.com/store/apps/details?id=com.alrajhiretailapp), Alrajhi bank business [`sa.alrajhibank.smeapp`](https://play.google.com/store/apps/details?id=sa.alrajhibank.smeapp), STC Bank [`sa.com.stcbank`](https://play.google.com/store/apps/details?id=sa.com.stcbank), STCBank Merchant [`sa.com.stcbank.merchant`](https://play.google.com/store/apps/details?id=sa.com.stcbank.merchant) (Play 제목이 "STC Bank"이고, 예전 stc pay 이름은 바레인 앱 `com.vivacash.sadad`에만 남아 있다 — Play 확인)
- 아랍어 은행 문자를 받아 Firefly III로 넣는 smartMoney(라이선스 없음, 별 14, 2026-04-25)는 영어·아랍어 UI를 지원하고, SMS 웹훅 `/api/sms/filter`로 받는다 — [README](https://github.com/mrahmadt/smartMoney)

**튀르키예**
- 앱(confirmed): Garanti BBVA Mobile [`com.garanti.cepsubesi`](https://play.google.com/store/apps/details?id=com.garanti.cepsubesi), İşCep [`com.pozitron.iscep`](https://play.google.com/store/apps/details?id=com.pozitron.iscep), Maximum İşyerim(가게용) [`com.isbank.isyerim`](https://play.google.com/store/apps/details?id=com.isbank.isyerim), Yapı Kredi Mobile [`com.ykb.android`](https://play.google.com/store/apps/details?id=com.ykb.android), Papara [`com.mobillium.papara`](https://play.google.com/store/apps/details?id=com.mobillium.papara), Papara Ticari(가게용) [`com.papara.merchant`](https://play.google.com/store/apps/details?id=com.papara.merchant)
- 공개 파서에서 튀르키예 은행은 Enpara(`Enpara`) 하나뿐이다. 형식(튀르키예어): `Vadesiz TL hesabınıza bağlı 0000 ile biten Encard'ınızla ...` — [PennyWise Enpara 테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/test/kotlin/com/pennywiseai/parser/core/bank/EnparaBankParserTest.kt)

**스리랑카**
- 발신자(likely): Sampath `SAMPATHTXN`(`AD-SAMPATHTXN`)·카드 `SAMPCCTXN`, HNB `HNB`/`HNBX`, NDB `NDBALERT`, Nations Trust `NATIONSSMS`, NSB `NSB`, BOC, Commercial Bank — [PennyWise 파서](https://github.com/sarim2000/pennywiseai-tracker/tree/main/parser-core/src/main/kotlin/com/pennywiseai/parser/core/bank)
- HNB 형식(합성): `HNB SMS ALERT: PURCHASE, Debit account:0000***0000,Location:SAMPLE STORE, LK,Amount(Approx.):3000.00 LKR,Av.Bal:85472.75 LKR,Date:05.01.27,Time:15:43, Hot Line:...` — [PennyWise HNB 테스트](https://github.com/sarim2000/pennywiseai-tracker/blob/main/parser-core/src/test/kotlin/com/pennywiseai/parser/core/bank/HNBBankParserTest.kt)
- 앱(confirmed): Sampath Vishwa Retail [`lk.sampath.sampathvishwa`](https://play.google.com/store/apps/details?id=lk.sampath.sampathvishwa), ComBank Digital [`combank.com.combankdigital`](https://play.google.com/store/apps/details?id=combank.com.combankdigital)

**방글라데시 은행(참고)** — EBL `EBL`/`16230`, DBBL `16216`/`DBBL`, City Bank `CityBank`/`16234`, AIBL `AIBL`/`16268`, Midland, PathaoPay — [bd-trx-parser README](https://github.com/nadimtuhin/bd-trx-parser). 이 README는 신용카드 문자의 "Bal"이 **남은 한도**라서 잔액으로 읽으면 안 된다고 경고한다.

### Inferences
- 걸프·이집트는 **아랍어 문자**가 많다(숫자·통화가 앞뒤로 섞임: `بـSAR 12.34`, `12.34 SAR`). 레시피 해석 규칙은 언어별로 따로 있어야 하고, 기본값은 원문 보내기가 안전하다.
- 사우디 BSF 예처럼 인도식 `AD-…-S` 모양이 다른 나라에서도 보인다. "인도식 헤더 = 인도"로 단정하면 안 된다.
- `transaction.v1`에 "balance가 계좌 잔액인지 카드 남은 한도인지" 구분하는 칸(예: `balanceKind: available|creditLimit`)이 있으면 방글라데시·UAE·인도 카드 문자에서 오해를 줄인다.

### Gaps
- 남아공(FNB·Capitec·Standard·Absa·Nedbank) 문자 발신자와 형식: 공개 자료를 못 찾았다. 검색 한도 때문에 더 찾지 못함.
- 튀르키예 은행(Garanti·İş·Yapı Kredi) 문자 발신 이름·형식: 못 찾았다.
- UAE(TDRA)·사우디(CST)의 기업 문자 발신자 규칙(광고 문자 꼬리표 등): 검색 한도 때문에 확인하지 못했다.
- 나이지리아 은행 문자 알림 수수료 같은 "문자 대신 앱 알림만 쓰는 경향"은 확인하지 못했다.

---

## 6. 택배·판매자(셀러) — 지역별

### Takeaway
판매자용 앱(Flipkart·Amazon·Daraz·noon·Trendyol·Hepsiburada·Salla·Bosta·Pathao·Steadfast)은 Play에서 패키지를 확인했다. 주문·택배 알림 문구는 공개 자료가 거의 없어, 처음에는 **order.v1/parcel.v1 해석 없이 원문 보내기 + 앱 고르기** 레시피로 시작하는 것이 현실적이다.

### Cited Findings
| 나라 | 앱 | 패키지 (모두 Play 확인, confirmed) |
|---|---|---|
| 인도 | Flipkart Seller / Amazon Seller / Zomato Restaurant Partner / Swiggy Partner / Delhivery / Shiprocket | 3장 표 참고 |
| 파키스탄·방글라데시 | Daraz Seller Center | [`com.daraz.sellercenter`](https://play.google.com/store/apps/details?id=com.daraz.sellercenter) |
| 방글라데시 | Pathao Merchant (택배 가맹점) | [`com.pathao.merchant`](https://play.google.com/store/apps/details?id=com.pathao.merchant) |
| 방글라데시 | Pathao Pay Merchant | [`com.pathaopay.merchantapp`](https://play.google.com/store/apps/details?id=com.pathaopay.merchantapp) |
| 방글라데시 | SteadFast Merchant (개발사 표시 "Zavisoft" — 공식 여부 미확인) | [`com.steadfast.steadfastmerchant`](https://play.google.com/store/apps/details?id=com.steadfast.steadfastmerchant) |
| UAE·사우디 | noon Partners | [`com.noon.partnersapp`](https://play.google.com/store/apps/details?id=com.noon.partnersapp) |
| UAE 등 | Aramex Mobile | [`net.aramex`](https://play.google.com/store/apps/details?id=net.aramex) |
| 사우디 | Salla(가게 운영자 앱) | [`com.emoney.sallacp`](https://play.google.com/store/apps/details?id=com.emoney.sallacp) |
| 이집트 | Bosta Merchants | [`co.bosta.bosta_app`](https://play.google.com/store/apps/details?id=co.bosta.bosta_app) |
| 튀르키예 | Trendyol Seller Center | [`com.trendyol.sellercenter`](https://play.google.com/store/apps/details?id=com.trendyol.sellercenter) |
| 튀르키예 | Trendyol Go Restoran Paneli | [`com.trendyol.mealsellerapp`](https://play.google.com/store/apps/details?id=com.trendyol.mealsellerapp) |
| 튀르키예 | Hepsiburada İş Ortağım (판매자) | [`com.hepsiburada.merchant`](https://play.google.com/store/apps/details?id=com.hepsiburada.merchant) |
| 튀르키예 | Yurtiçi Kargo | [`com.yurticikargo.android`](https://play.google.com/store/apps/details?id=com.yurticikargo.android) |
| 케냐·나이지리아 등 | JUMIA(구매자 앱) | [`com.jumia.android`](https://play.google.com/store/apps/details?id=com.jumia.android) |
| 남아공 | Takealot(구매자 앱) | [`fi.android.takealot`](https://play.google.com/store/apps/details?id=fi.android.takealot) |

- Blue Dart 문자 헤더 `BLUDRT`(예 `VM-BLUDRT-S`) — [Storyboard18](https://www.storyboard18.com/how-it-works/why-your-sms-now-looks-like-a-code-trais-new-message-format-explained-70270.htm)

### Inferences
- 판매자 레시피의 가치는 "새 주문/취소/반품 알림을 내 서버(엑셀·메신저)로 모으기"다. 앱 알림 제목이 나라·언어마다 다르므로, 처음에는 앱 단위 "전체" 보내기 + 서버 쪽 분류가 맞다.

### Gaps
- Jumia 판매자 앱(`com.jumia.sellercenter`, `com.jumia.vendor` 모두 Play에 없음), Takealot 공식 판매자 앱(Play 검색에 제3자 "TSeller"만 나옴)은 찾지 못했다.
- 각 판매자 앱의 알림 문구(새 주문 등)는 확인하지 못했다.
- 아프리카·중동 택배사(Aramex 등)의 문자 발신자 이름은 출처를 찾지 못했다.

---

## 7. 나라별 기존 공개 소스 파서·전달 앱 (링크·라이선스·별·마지막 업데이트)

### Takeaway
나라별 파서는 대부분 **작고(별 0~60개) 최근(2026년)** 것이다. 여러 나라를 한꺼번에 다루는 가장 큰 자료는 **PennyWise(AGPL-3.0, 별 649)**다. 다만 AGPL이라 코드를 가져오면 우리 앱도 AGPL이 되어야 한다. 발신자 이름 같은 "사실 정보"만 참고하는 것이 안전하다. 템플릿을 JSON 데이터로 두는 설계(peteretelej, txnparse, harshsingh-io)는 우리 "레시피를 서버에서 받는" 구상과 잘 맞는다.

### Cited Findings
(별·라이선스·마지막 push는 2026-12-19 GitHub API 기준)

| 저장소 | 나라 | 언어 | 라이선스 | 별 | 마지막 push | 메모 |
|---|---|---|---|---|---|---|
| [sarim2000/pennywiseai-tracker](https://github.com/sarim2000/pennywiseai-tracker) | 인도 중심 + 케냐·탄자니아·나이지리아·에티오피아·방글라데시·파키스탄·네팔·스리랑카·이집트·UAE·사우디·튀르키예(Enpara) 등 | Kotlin | AGPL-3.0 | 649 | 2026-12-18 | 은행 파서 약 190개 |
| [saurabhgupta050890/transaction-sms-parser](https://github.com/saurabhgupta050890/transaction-sms-parser) | 인도 | TypeScript | MIT | 62 | 2026-05-27 | 정규식 기반 |
| [abhirajsinha/omoi-sms-parser](https://github.com/abhirajsinha/omoi-sms-parser) | 인도 | TypeScript | MIT | 1 | 2026-07-16 | DLT 발신자 신뢰 단계 |
| [akshar2324/txnparse](https://github.com/akshar2324/txnparse) | 인도 | Kotlin | MIT | 1 | 2026-11-06 | 은행 규칙 JSON, 실제 이슈 출처 표시 |
| [harshsingh-io/indian-bank-sms-parser](https://github.com/harshsingh-io/indian-bank-sms-parser) | 인도 | TS | MIT | 1 | 2026-10-24 | 은행 동작을 JSON으로 |
| [official-Arvind/UPIPaymentAlert](https://github.com/official-Arvind/UPIPaymentAlert) | 인도 | Java | MIT | 9 | 2026-12-17 | UPI 사운드박스(문자+알림) |
| [peteretelej/sms-transaction-parser](https://github.com/peteretelej/sms-transaction-parser) | 케냐 | Kotlin | Apache-2.0 | 11 | 2026-10-07 | 템플릿 JSON 27개 |
| [genevieveemmy/mpesa-sms-parser](https://github.com/genevieveemmy/mpesa-sms-parser) | 케냐 | Python | 없음 | 2 | 2026-09-29 | |
| [dilithegit/Mahari](https://github.com/dilithegit/Mahari) | 케냐 | Android | MIT | 1 | 2026-08-02 | M-Pesa 가계부 |
| [ezekiellemana/SMS-Finance-App](https://github.com/ezekiellemana/SMS-Finance-App) | 탄자니아 | Android | 없음 | 1 | 2026-03-15 | 발신자 목록 풍부 |
| [theboylexis/momo-parse-api](https://github.com/theboylexis/momo-parse-api) (`momoparse`) | 가나 | Python | MIT | 1 | 2026-08-29 | MTN·Telecel·AirtelTigo |
| [QuayeDNA/MomoBridge](https://github.com/QuayeDNA/MomoBridge) | 가나 | Android | 없음 | 0 | 2026-09-19 | 가게 입금 확인 |
| [nadimtuhin/bd-trx-parser](https://github.com/nadimtuhin/bd-trx-parser) | 방글라데시 | Python | MIT | 2 | 2026-11-24 | 은행 + bKash·Nagad |
| [zenjahid/bKash-Sync](https://github.com/zenjahid/bKash-Sync) | 방글라데시 | Android | MIT | 55 | 2026-05-28 | 자기 서버로 동기화 |
| [Mr-SxR/bKash-Nagad-Payment-Auto-Verification](https://github.com/Mr-SxR/bKash-Nagad-Payment-Auto-Verification) | 방글라데시 | Android | 없음 | 14 | 2026-05-18 | 서버로 전달 |
| [alsaeeddev/payrelay-woo-autoverify](https://github.com/alsaeeddev/payrelay-woo-autoverify) | 파키스탄 | PHP/Android | GPL-2.0 | 0 | 2026-11-21 | WooCommerce 자동 확인 |
| [mk-manishkandel/Paisa-Aayo](https://github.com/mk-manishkandel/Paisa-Aayo) | 네팔 | Kotlin | GPL-3.0 | 1 | 2026-12-09 | 알림 사운드박스 |
| [eyobbegashaw/ethio-bank-sms-parser](https://github.com/eyobbegashaw/ethio-bank-sms-parser) | 에티오피아 | TS | README는 MIT, 파일 감지 안 됨 | 5 | 2026-11-20 | |
| [birukbr7/paste-to-verify](https://github.com/birukbr7/paste-to-verify) | 에티오피아 | | MIT | 3 | 2026-09-12 | 입금 검증 |
| [daveragos/tsi_birr](https://github.com/daveragos/tsi_birr) | 에티오피아 | | MIT | 12 | 2026-08-11 | 지출 경고 |
| [mrahmadt/smartMoney](https://github.com/mrahmadt/smartMoney) | 아랍어권 | PHP | 없음 | 14 | 2026-04-25 | Firefly III 연동 |

**참고: 일반 문자 전달 앱** — [pppscn/SmsForwarder](https://github.com/pppscn/SmsForwarder)(BSD-2-Clause, 별 29,670, 2026-12-18: 문자·통화·앱 알림을 규칙대로 웹훅·텔레그램 등으로 전달), [bogkonstantin/android_income_sms_gateway_webhook](https://github.com/bogkonstantin/android_income_sms_gateway_webhook)(MIT, 별 724, 2026-06-13), [teslor/sms-telebot](https://github.com/teslor/sms-telebot)(AGPL-3.0, 별 87) — GitHub API(2026-12-19).

### Inferences
- 라이선스로 보면 바로 참고·복사하기 쉬운 것은 MIT/Apache(saurabhgupta, omoi, txnparse, peteretelej, bd-trx-parser, momoparse, bKash-Sync)다. GPL/AGPL(PennyWise, Paisa Aayo, payrelay)은 코드가 아니라 발신자·형식 같은 사실만 참고하는 것이 좋다. 우리 저장소 라이선스를 정할 때 함께 정해야 한다.
- "자기 폰 문자를 자기 서버로 보내 결제 확인"하는 앱이 방글라데시·파키스탄·가나·에티오피아에 각각 따로 있다는 것은, 같은 일을 나라 구분 없이 하는 **레시피형 공통 앱**의 수요를 보여 준다.

### Gaps
- 별 수가 적은 저장소가 대부분이라 실제로 얼마나 쓰이는지는 알 수 없다.
- 우간다·남아공·튀르키예·UAE 전용 파서는 찾지 못했다.

---

## 8. 주의할 점 — OTP 빼기, Android 15 가림, 개인정보 법, 문자 권한

### Takeaway
(1) Android 15부터 **OTP처럼 보이는 알림은 내용이 가려지고**, 공식 설명상 OTP가 든 문자 수신 방송도 특별 권한이 필요하다. 일반 앱은 그 권한을 받을 수 없다. 짧은 거래번호가 든 입금 알림까지 가려질 수 있다. (2) Play 스토어에서 문자 권한은 **"SMS 기반 돈 관리"** 예외로만 받을 수 있고 신고서가 필요하다. (3) 인도 DPDP 규칙은 2025-11-14 고시, 18개월에 걸쳐 단계 적용이다.

### Cited Findings
**OTP와 Android 15**
- `RECEIVE_SENSITIVE_NOTIFICATIONS` 권한 설명: 이 권한이 없는 NotificationListenerService는 알림 속 일부 민감 정보를 볼 수 없다. 또 "SMS 권한이 있는 앱이 OTP가 든 문자를 조회·수신 방송으로 받는 것"도 이 권한으로 허용된다. 보호 수준은 `signature|preinstalled|knownSigner|role` — [Android 공식 레퍼런스](https://developer.android.com/reference/android/Manifest.permission#RECEIVE_SENSITIVE_NOTIFICATIONS)
- Android 15로 올린 뒤 KDE Connect에서 OTP 문자 알림이 "Sensitive notification content hidden"으로 바뀌어 보였다는 버그 보고 — [KDE Bug 495146](https://bugs.kde.org/show_bug.cgi?id=495146). 이 기능은 Android 14 QPR3 베타에서 처음 발견됐다 — [Android Authority](https://www.androidauthority.com/android-15-sensitive-notifications-3416414)
- Paisa Aayo: Android 15+에서는 코드처럼 보이는 알림(**짧은 거래 ID 포함**)이 숨겨져, 앱이 조용히 놓치는 대신 "eSewa를 확인하세요" 알림을 띄운다. 또 Android 13+에서 직접 설치(사이드로드)한 앱은 알림 접근 권한을 주기 전에 "제한된 설정 허용"을 한 번 눌러야 한다 — [Paisa Aayo README](https://github.com/mk-manishkandel/Paisa-Aayo)
- 인도에서 `-T` 꼬리표는 은행 OTP를 포함하는 거래용 종류다 — [MSG91](https://msg91.com/help/dlt-registration-in-india/suffix-in-sms-sender-id). bd-trx-parser는 OTP·2FA·보안 경고·광고를 거래로 보지 않고 버린다 — [README](https://github.com/nadimtuhin/bd-trx-parser)

**Play 스토어 문자 권한**
- 문자·통화 기록 권한 예외 중 **"SMS-based money management"**(READ_SMS, RECEIVE_SMS, RECEIVE_MMS, RECEIVE_WAP_PUSH)가 있다. 예시는 가계부 앱이고, 금융이 아닌 개인 문자 기록은 공유하면 안 된다. 그 밖에 "사용자 백업·복원", "기기 간 문자·통화 동기화" 예외가 있다. "문자 전달"은 따로 된 예외가 없다. 예외에 해당하면 Play Console에서 권한 신고서를 내야 하고, 안 내면 내려질 수 있다 — [Google Play 정책 도움말](https://support.google.com/googleplay/android-developer/answer/10208820)

**개인정보 법**
- 인도: DPDP 규칙이 2025-11-14에 고시됐고, 18개월 단계 적용이다. 데이터 수탁자(Data Fiduciary)는 따로 된 쉬운 동의 안내를 내야 한다 — [PIB 설명 자료(2025-11-17)](https://static.pib.gov.in/WriteReadData/specificdocs/documents/2025/nov/doc20251117695301.pdf). 2차 자료 기준 동의 관리자 의무는 2026-11, 주요 의무 대부분은 2027-05에 시작한다(날짜는 자료마다 하루 차이) — [YourStory](https://yourstory.com/2025/11/digital-personal-data-protection-dpdp-rules-2025-rollout-over-18-months)
- 나이지리아: NDPC는 Nigeria Data Protection Act 2023으로 세워졌다. 사이트에 "NDP ACT GAID 2025 MARCH 20TH" 문서가 걸려 있고, 정보주체 권리(S.34~S.38)와 처리자 책임(S.29)을 안내한다 — [NDPC](https://ndpc.gov.ng/)

### Inferences
- **OTP는 레시피 기본값에서 빼야 한다.** 다만 Android 15 이상에서는 OS가 먼저 가리므로 "우리가 OTP를 안 보낸다"는 것과 별개로, **입금 알림이 OTP로 잘못 판단돼 빈 내용으로 올 수 있다**는 점을 앱이 감지·표시해야 한다(예: 본문이 "Sensitive notification content hidden"이면 서버에 `redacted: true`로 보내기).
- 같은 이유로 이 지역 가게 입금 확인은 **문자 출처를 함께 고르는 것**(앱 알림 + 은행·지갑 문자)이 더 안전하다.
- 입금 문자에는 **손님(제3자) 이름·전화번호**가 들어 있다. 개인 가계부(본인 데이터)와 달리, 가게가 손님 정보를 서버로 보내는 것은 각국 개인정보 법의 "사업자 처리"가 될 수 있다. 레시피에 "상대방 번호 가리기" 선택지와 안내 문구를 두는 것이 좋다.
- 문자 권한 앱은 이 지역에서 흔하다(PennyWise 별 649, 나라마다 2026년에 나온 결제 확인·가계부 앱 다수). 다만 Play에 올리려면 "SMS 기반 돈 관리" 범위로 설명해야 하고, "모든 문자 전달" 기능은 Play 심사에서 문제가 될 수 있다.

### Gaps
- 케냐 Data Protection Act 2019 원문·ODPC 등록 기준: ODPC 사이트가 브라우저 확인 페이지로 막혀 확인하지 못했다.
- 나이지리아 NDPA·GAID의 시행일과 "개인·가정용 처리 예외" 여부를 원문으로 확인하지 못했다.
- 인도 DPDP 법의 "개인·가정 목적 예외" 조항 문구를 원문으로 확인하지 못했다.
- Android 15 OTP 판단 기능이 구글 서비스가 없는 폰이나 제조사(삼성·샤오미 등)에서도 똑같이 동작하는지는 공식 자료로 확인하지 못했다(중국어 2차 글에서만 구글 서비스 의존이라고 언급).

---

## 9. 나라별 우선순위 레시피 Top 5 (사용자·채널·값)

### Takeaway
이 지역에서 가장 값진 레시피는 나라와 상관없이 **"가게 입금 확인(모바일머니·UPI·즉시이체)"**이고, 그다음이 은행 입출금 기록, 가게용 앱 알림, 판매자 주문 알림 순이다. 아래 표의 발신자·패키지·출처는 4~6장에 있다.

### Cited Findings
(표의 각 식별자 출처·신뢰도는 2~6장의 인용을 따른다. 여기서는 새 사실을 더하지 않고 우선순위만 정리했다.)

**인도**
| # | 사용자 | 채널 | 표준 타입 | 값 |
|---|---|---|---|---|
| 1 | 가게 사장님(UPI 입금 확인) | 알림: `com.paytm.business`, `com.phonepe.app.business`, `com.google.android.apps.nbu.paisa.merchant`, `com.bharatpe.app` + 문자: 은행 헤더(HDFCBK·ICICIB·SBIUPI·AXISBK…)의 "credited" | transaction.v1 (direction=in, reference=UPI 12자리) | 사운드박스 대체, 입금 장부 자동화 |
| 2 | 개인(은행 입출금 기록) | 문자: 주요 은행 헤더, `-P` 제외 | transaction.v1 | 가계부·Firefly III |
| 3 | 개인(카드 사용 알림) | 문자: `ICICIT`, `SBICRD`, `HDFCBK` 카드 문장 | transaction.v1 (balance=카드 한도) | 카드 지출 기록 |
| 4 | 온라인 판매자 | 알림: `com.flipkart.seller`, `com.amazon.sellermobile.android` | order.v1 또는 message.v1 | 새 주문 모으기 |
| 5 | 식당 | 알림: `com.application.services.partner`, `in.swiggy.partnerapp` | order.v1 또는 message.v1 | 배달 주문을 주방 화면·메신저로 |

**파키스탄**
| # | 사용자 | 채널 | 타입 | 값 |
|---|---|---|---|---|
| 1 | 온라인 가게(수동 결제 확인) | 문자 `8558`(JazzCash), `3737`(Easypaisa) | transaction.v1 | 주문 자동 확인(WooCommerce 등) |
| 2 | 가게(앱 알림) | `com.ibm.jazzcashmerchant`, `pk.com.telenor.phoenix` | transaction.v1 | 입금 즉시 알림 |
| 3 | 개인·가게(Raast 은행 입금) | 은행 문자(예: `FBL`) "received PKR … via RAAST" | transaction.v1 | 은행 즉시이체 확인 |
| 4 | Daraz 판매자 | `com.daraz.sellercenter` | message.v1 | 주문 알림 |
| 5 | 개인 | 은행 문자 전체 | transaction.v1 | 가계부 |

**방글라데시**
| # | 사용자 | 채널 | 타입 | 값 |
|---|---|---|---|---|
| 1 | 가게·온라인 판매자(입금 확인) | 문자 `bKash`/`16247` "You have received Tk", `NAGAD`/`16167` "Money Received", `16216`(Rocket) | transaction.v1 (reference=TrxID) | 자동 결제 확인(가장 수요가 큼) |
| 2 | 가게(앱 알림) | `com.bKash.merchantapp`, `com.konasl.nagad` | transaction.v1 | 앱 알림 확인 |
| 3 | 개인(은행) | EBL·DBBL·City·AIBL 문자 | transaction.v1 | 가계부 |
| 4 | 판매자(택배) | `com.pathao.merchant`, `com.steadfast.steadfastmerchant` | parcel.v1/message.v1 | 배송 상태 |
| 5 | 판매자 | `com.daraz.sellercenter` | message.v1 | 주문 알림 |

**케냐**
| # | 사용자 | 채널 | 타입 | 값 |
|---|---|---|---|---|
| 1 | 가게(Till·Pochi 입금 확인) | 문자 `MPESA` "You have received …"/가게 입금 문자 | transaction.v1 (reference=거래 코드 10자) | 가짜 문자·캡처 막기 |
| 2 | 개인(M-Pesa 지출 기록) | 문자 `MPESA` sent/paid/paybill/withdraw | transaction.v1 (fee=Transaction cost) | 가계부 |
| 3 | 가게(앱 알림) | `com.safaricom.mpesa.orgapp` | message.v1 | 사업용 계정 알림 |
| 4 | 개인(은행) | KCB·Equity·I&M 문자, PesaLink | transaction.v1 | 가계부 |
| 5 | 직원 알림 받는 사람 | M-PESA Jumbe 문자 | transaction.v1 (counterparty 가림) | 직원 폰에서 입금 확인 |

**나이지리아**
| # | 사용자 | 채널 | 타입 | 값 |
|---|---|---|---|---|
| 1 | 가게(이체 입금 확인) | 알림 `com.moniepoint.business`, `team.opay.pay.merchant.service`, `com.transsnet.palmpartner` + 문자 `OPAY`, `MONIEPOINT` | transaction.v1 | 가짜 이체 영수증 막기 |
| 2 | 개인(은행 입출금) | 문자 `GTBank`, `ZENITHBANK`, `ACCESSBANK` (여러 줄 CR/DR) | transaction.v1 | 가계부 |
| 3 | 가게(MoMo PSB) | `com.mtngroupfintech.consumerapp` | message.v1 | |
| 4 | 개인(앱 알림) | `com.gtbank.gtworldv1`, `com.kudabank.app` | message.v1 | |
| 5 | 판매자 | `com.jumia.android`(구매자 앱만 확인됨) | message.v1 | 주문 알림(판매자 앱 미확인) |

**가나**: ① 가게 MoMo 입금(문자 `MobileMoney` "Payment received for GHS…") ② Telecel Cash 입금(`T-CASH`) ③ 앱 알림(`mtnft.momo.groupbiz`, `com.telecel.merchantpro.flood`) ④ 개인 MoMo 지출 기록 ⑤ 은행 문자(미조사).

**에티오피아**: ① 가게 입금 확인(문자 `127` telebirr, `CBE`) — 가짜 입금 증거 막기 ② 은행 문자(BOA·Awash·Dashen) ③ telebirr partner 알림(`cn.tydic.ethiopartner`) ④ M-PESA Ethiopia 사업자(`et.safaricom.mpesa.business`) ⑤ 개인 가계부.

**탄자니아**: ① M-Pesa/Mixx 입금 확인(문자 `M-PESA`, `MIXX BY YAS`) ② 은행 문자(CRDB·NMB) ③ M-PESA Business TZ 알림 ④ Airtel Money Merchant 알림 ⑤ SelcomPesa.

**우간다**: ① MTN MoMo 가게 입금(앱 `com.mtn.merchantapp`; 문자 발신자 미확인) ② Airtel Money Merchant(`com.axieva.airtelmps`) ③ 개인 MoMo 기록.

**네팔**: ① 가게 QR 입금(알림 `com.f1soft.esewa`, `com.esewa.merchant`, `com.khalti`, `com.f1soft.fonepay.merchant`) ② 은행 입금 문자(`NMB_ALERT`, `NABIL_ALERT` 등 `*_ALERT`) ③ IME Pay ④ 개인 가계부.

**스리랑카**: ① 은행 카드·계좌 문자(`SAMPATHTXN`, `HNB`, `NDBALERT`, `NATIONSSMS`) ② 은행 앱 알림(`lk.sampath.sampathvishwa`, `combank.com.combankdigital`) ③ 개인 가계부.

**UAE**: ① 개인 카드 사용·계좌 입출금(문자 `EMIRATESNBD`, `ADCB`, `FAB`) ② noon 판매자 알림(`com.noon.partnersapp`) ③ Aramex 배송(`net.aramex`) ④ ENBD X 알림 ⑤ 원문 보내기.

**사우디**: ① 개인 mada 카드 사용(문자 `ALRAJHI`/`SNB`/`SAB`/`STCBANK`, 아랍어·영어) ② 가게 입금(`sa.com.stcbank.merchant`, `sa.alrajhibank.smeapp`) ③ Salla 가게 주문(`com.emoney.sallacp`) ④ noon 판매자 ⑤ Barq·Mobily Pay 지갑.

**이집트**: ① InstaPay 즉시이체 입금 확인(NBE 아랍어 "تحويل لحظي" 문자, InstaPay 앱 `com.egyptianbanks.instapay`) ② 카드 사용(NBE·CIB 문자) ③ 지갑(NBE PhoneCash, myfawry) ④ Bosta 가맹점 배송(`co.bosta.bosta_app`) ⑤ 원문 보내기.

**튀르키예**: ① Trendyol·Hepsiburada 판매자 주문 알림(`com.trendyol.sellercenter`, `com.hepsiburada.merchant`) ② 가게 입금(Papara Ticari `com.papara.merchant`, Maximum İşyerim `com.isbank.isyerim`) ③ Trendyol Go 식당 주문(`com.trendyol.mealsellerapp`) ④ Yurtiçi Kargo 배송(`com.yurticikargo.android`) ⑤ 은행 앱 알림(Garanti BBVA·İşCep) — 문자 형식 자료가 적어 원문 보내기부터.

**남아공**: ① 은행 앱 알림(FNB `za.co.fnb.connect.itt`, Capitec `capitec.acuity.mobile.prod`, Standard `com.sbg.mobile.phone`) 원문 보내기 ② Absa·Nedbank 앱 알림 ③ Takealot(구매자 앱만) — 문자 형식·발신자는 미조사.

### Inferences
- 공통 설계 제안: (a) 레시피의 문자 출처는 "**발신자 이름 목록 + 제외 규칙(-P, 개인 전화번호, OTP 키워드)**", (b) 해석 규칙은 언어별(영어/아랍어/튀르키예어/네팔어) 선택 사항, (c) 기본값은 원문 보내기(message.v1), (d) 중복 지우기 열쇠는 reference(UPI RRN, M-Pesa 코드, TrxID).
- 나라별 레시피 파일을 따로 두되, "가게 입금 확인" 같은 **쓰임새 이름은 전 세계 공통**으로 두면 사용자가 찾기 쉽다.

### Gaps
- 우선순위는 이용자 조사 없이, 공개 소스 프로젝트가 몰린 쓰임새(결제 확인·가계부)와 앱이 있는지 여부로 정했다. 실제 수요 순서는 검증되지 않았다.
- 가나·남아공·튀르키예·UAE의 은행 문자 자료가 부족해 그 나라들의 Top 5는 앱 알림 위주로만 채웠다.
