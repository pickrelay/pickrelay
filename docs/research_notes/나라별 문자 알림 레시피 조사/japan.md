# 일본(Japan) — 문자·앱 알림 레시피 조사

조사일: 2026-12-19. 대상: 일본 안의 금융·결제·택배·온라인 판매·가게 알림.
읽는 법:
- **확실(confirmed)**: 공식 페이지나 Google Play 등록 화면에서 직접 확인.
- **가능성 높음(likely)**: 믿을 만한 2차 기사, 검색 요약에서만 확인했거나 날짜가 오래됨.
- **미확인(unverified)**: 근거가 약하거나 추측.

패키지 이름은 모두 2026-12-19에 `https://play.google.com/store/apps/details?id=<패키지>&hl=ja&gl=JP`를 직접 열어 **HTTP 200 응답과 앱 제목을 확인한 것만** "확실"로 적었다.
알림 문구 예시는 모두 **합성 예시**다(실제 개인 데이터 없음). 공식 문서에 나온 짧은 예시 문구만 따옴표로 인용했다.

---

## 1. 은행 입출금(入出金) 알림: 보내는지, 어떤 경로로 보내는지

### Takeaway
일본 은행은 입출금 알림을 **이메일로 오래 보내 왔고, 2021~2026년 사이 앱 푸시를 빠르게 늘리는 중**이다. 일부(PayPay銀行)는 LINE으로도 보낸다. 은행 입출금 알림을 **SMS로 보내는 곳은 찾지 못했다**. 메가뱅크 중 SMBC는 메일·푸시를 모두 주지만, MUFG·みずほ 개인 고객용 입출금 푸시는 확인되지 않았다. 그래서 레시피는 "은행 앱 푸시"와 "Gmail 앱 알림(은행 메일)" 두 갈래로 만들어야 한다.

### Cited Findings
**三井住友銀行(SMBC) — 확실**
- 메일 알림 서비스에 振込(입금)통지, 残高不足·残高通知, 出金通知(현금카드 출금), 完了通知가 있다. 네 가지 모두 앱 푸시로도 받을 수 있고, 푸시와 메일은 따로 설정한다. — [SMBC 電子メール配信サービス](http://www.smbc.co.jp/kojin/mailannai/)
- 振込入金 알림은 "입금이 있었다는 사실만" 받을지 "모든 명세"를 받을지 고를 수 있다. → 레시피 안내에 **"すべての明細"로 설정**하라고 적어야 금액을 읽을 수 있다. — [SMBC 振込入金通知](https://www.smbc.co.jp/kojin/mailannai/furikomi/) (검색 요약으로 확인, likely)
- 앱 패키지 `jp.co.smbc.direct`(三井住友銀行アプリ). Play 설명에 "各種(フレキシブルペイ・デビットカード・クレジットカード)利用通知"와 "通知" 기능이 적혀 있다. — [Google Play](https://play.google.com/store/apps/details?id=jp.co.smbc.direct) (확실)
- 2026-06-24, 07-08에 푸시 기능 점검 공지가 있었다(푸시를 실제로 운영 중이라는 근거). — [三井住友銀行アプリ お知らせ](https://www.smbc.co.jp/kojin/spaplli/directapp/news/) (likely)

**楽天銀行 — 확실(메일) / 푸시 미확인**
- 「取引通知メール」은 입출금·이체·등록정보 변경·추가 인증 로그인 등을 알린다. 보내는 주소는 `pre_reg@ac.rakuten-bank.co.jp`, `service@ac.rakuten-bank.co.jp`. 밤 시간 배송을 끄면 21시~다음날 8시 알림은 8시 이후에 몰아서 온다. — [楽天銀行 取引通知メール](https://www.rakuten-bank.co.jp/security/howto/account_management/notice_mail/) (페이지 직접 열람은 403, 검색 요약으로 확인 → likely)
- 앱 패키지 `jp.co.rakuten_bank.rakutenbank`. Play 설명에는 입출금 명세 조회는 있지만 입출금 푸시 언급은 없다. — [Google Play](https://play.google.com/store/apps/details?id=jp.co.rakuten_bank.rakutenbank) (패키지 확실)

**ドコモSMTBネット銀行(옛 住信SBIネット銀行) — 확실**
- Play 제목이 "ドコモの銀行 ドコモSMTBネット銀行（旧 住信SBI）"로 바뀌어 있다. 패키지 `jp.co.netbk`. 기능 목록에 "リアルタイム通知", 그리고 "残高不足アラート … メールやプッシュ通知でお知らせ"가 있다. — [Google Play](https://play.google.com/store/apps/details?id=jp.co.netbk) (확실)
- 2021년 공지: 앱 "通知設定"에서 "お取引に関するお知らせ"를 켜면 거래 푸시를 받는다. — [netbk 공지 2021-11](https://www.netbk.co.jp/contents/company/info/2021/mg_notice_211126_info_2.html) (2021년 정보, likely)
- 2025-10-01부터 NTT docomo 그룹 소속. — [App Store](https://apps.apple.com/jp/app/id436755036) (검색 요약, likely)

**SBI新生銀行 — 확실**
- 2026-08-09부터 앱·パワーダイレクト 알림을 넓혔다. 振込入金, ことら送金, ATM 입금, 계좌이체 예정, 인출·잔액부족 결과 등을 메일 또는 푸시로 받는다. 카테고리별 수신 설정과 21시~8시 메일 억제 설정이 생겼다. — [SBI新生銀行 通知機能拡充](https://www.sbishinseibank.co.jp/info/news2607_notification_expansion.html) (검색 요약, likely)
- 패키지 `com.shinseibank.powerdirect`. — [Google Play](https://play.google.com/store/apps/details?id=com.shinseibank.powerdirect) (확실)

**PayPay銀行 — 확실**
- 메일 알림 서비스 「my m@il」: ATM 이용·이체·계좌 관련 알림. 24시간 안에 보내며, 늦거나 안 올 수 있고 다시 보내 주지 않는다. — [PayPay銀行 my m@il](https://www.paypay-bank.co.jp/account/mail.html) (확실)
- LINE과 연동하면 입출금 알림을 LINE 대화방으로 받는다. — [PayPay銀行 my m@il](https://www.paypay-bank.co.jp/account/mail.html) (확실)
- 개인 앱 `jp.co.japannetbank.smtapp.balance`, 법인 앱 `jp.co.japannetbank.smtapp.business`. — [Google Play 개인](https://play.google.com/store/apps/details?id=jp.co.japannetbank.smtapp.balance), [Google Play 법인](https://play.google.com/store/apps/details?id=jp.co.japannetbank.smtapp.business) (확실)

**ゆうちょ銀行 — 확실(메일 주소) / 앱 푸시 미확인**
- 공식 발신 주소 목록: ゆうちょダイレクト의 "入金お知らせ" 메일은 `information@jp-bank.japanpost.jp`. 데빗카드 이용 알림은 `yuchodebit@jp-bank.japanpost.jp`. 신용카드 이용 알림은 `statement-y2@pc1.jp-bank-card.jp`. — [ゆうちょ銀行 送信元一覧](https://www.jp-bank.japanpost.jp/crime/security/crm_sc_maillist.html) (확실, 페이지 날짜 없음)
- 같은 목록의 SMS 발신 번호(예: 050-xxxx, 0032-06-xxxx, 0120-xxx)는 **인증번호·등록 안내·카드 이용 확인 연락용**이다. 입출금 알림용 SMS는 없다. — 같은 출처 (확실)
- 출금 알림은 목록에 없다. — 같은 출처
- ゆうちょ通帳アプリ 패키지 `jp.japanpost.jp_bank.bankbookapp`. 입출금 푸시 기능은 찾지 못했다. — [Google Play](https://play.google.com/store/apps/details?id=jp.japanpost.jp_bank.bankbookapp) (패키지 확실)

**三菱UFJ銀行 — 패키지 확실 / 입출금 알림 미확인**
- 패키지 `jp.mufg.bk.applisp.app`. Play 설명 기능은 잔액·입출금 명세 조회, 이체, "為替レート通知" 등이고, 입출금 푸시는 적혀 있지 않다. — [Google Play](https://play.google.com/store/apps/details?id=jp.mufg.bk.applisp.app) (확실)
- 공식 사이트 검색으로도 개인 입출금 알림 서비스를 찾지 못했다. VISAデビット 이용 알림 메일은 있다. — [MUFG デビット お知らせ](https://www.bk.mufg.jp/tsukau/debit/info/20260730.html) (likely)

**みずほ銀行 — 패키지 확실 / 개인 입출금 알림 미확인**
- 「みずほダイレクトアプリ」가 2026-09-03에 「みずほ銀行アプリ」로 이름을 바꿨다. — [みずほ銀行アプリ](https://www.mizuhobank.co.jp/retail/mizuhoapp/bankingapp/index.html) (검색 요약, likely)
- 패키지 `jp.co.mizuhobank.banking`(みずほ銀行アプリ). 주의: `jp.co.mizuhobank.mizuhoapp`는 "みずほWallet"(전자화폐)이라 다른 앱이다. — [Google Play](https://play.google.com/store/apps/details?id=jp.co.mizuhobank.banking), [みずほWallet](https://play.google.com/store/apps/details?id=jp.co.mizuhobank.mizuhoapp) (확실)
- 법인용 「みずほe-ビジネスサイト」 메일 알림: 입금·입출금마다 메일, 월 1,650엔(세금 포함), 수신처 최대 20개. — [みずほ 法人 メール通知](https://www.mizuhobank.co.jp/corporate/ebservice/account/ebusiness/mail/index.html) (확실)

**그 밖의 은행**
- ソニー銀行: 메인·서브 메일 주소별로 메일 종류를 고를 수 있다. 앱 `net.moneykit.SonyBankApp`의 Play 설명에서 푸시는 환율·경제지표·캠페인용으로만 나온다. — [ソニー銀行 メール](https://sonybank.jp/guide/support/email/), [Google Play](https://play.google.com/store/apps/details?id=net.moneykit.SonyBankApp) (패키지 확실, 입출금 알림 미확인)
- auじぶん銀行: 앱 `jp.co.jibunbank.jibunmain`. Play 설명의 푸시는 환율 알림만 보인다. — [Google Play](https://play.google.com/store/apps/details?id=jp.co.jibunbank.jibunmain) (패키지 확실, 입출금 알림 미확인)
- GMOあおぞらネット銀行: 앱 `com.gmo_aozora.android.bank`. 2021년 "입출금 알림(가칭)" Webhook API를 예정 목록에 올렸다. 지금 제공 여부는 확인 못 함. — [Google Play](https://play.google.com/store/apps/details?id=com.gmo_aozora.android.bank), [voix 2021 기사](https://voix.jp/biz/news/31382/) (패키지 확실, Webhook 미확인)
- 신용금고: よこしんバンキングアプリ(横浜信用金庫)가 "入出金プッシュ通知"를 주요 기능으로 든다. さがみ信用金庫도 앱 입출금 알림 안내 PDF가 있다. — [App Store よこしん](https://apps.apple.com/jp/app/id6480289494), [さがみ信金 PDF](https://www.shinkin.co.jp/sagami/account/appli/pdf/deposit_and_withdrawal_notification.pdf) (likely)
- 横浜銀行·千葉銀行 앱 설명에서는 입출금 푸시를 확인하지 못했다. — [App Store はまぎん365](https://apps.apple.com/jp/app/id1667208693) (미확인)

**합성 예시(형식 참고용, 실제 문구 아님)**
- 은행 앱 푸시(SMBC형): 제목 `振込入金のお知らせ` / 본문 `ﾐﾂｲ ﾀﾛｳ 様より 12,345円の振込入金がありました`
- 은행 메일(Gmail 알림으로 보이는 형태): 제목 줄 = 보낸 사람 `楽天銀行`, 본문 줄 = `【楽天銀行】入金のお知らせ … 入金額 12,345円 …`(Gmail은 제목+본문 앞부분만 보여 줌)

### Inferences
- 일본 은행 알림의 바탕은 이메일이다. 그래서 **Gmail 앱(`com.google.android.gm`) 알림을 출처로 하는 레시피**가 은행마다 꼭 필요하다. 단, 안드로이드 Gmail 알림은 보낸 사람·제목·본문 앞부분만 담기 때문에 금액이 본문 뒤쪽에 있으면 못 읽을 수 있다(Android 동작에 근거한 추론, 은행별 실기 확인 필요).
- 앱 푸시는 메일보다 빠르지만, 문구가 짧고 금액이나 상대방이 빠질 수 있다(SMBC는 설정에 따라 "입금 사실만"). 레시피마다 "앱 설정에서 상세 내용 표시를 켜세요" 같은 준비 안내가 필요하다.
- 21시~8시 메일 억제(楽天銀行, SBI新生銀行) 설정을 끄지 않으면 밤 입금이 아침에 몰려 온다. 레시피 안내에 넣어야 한다.
- 입금바로 같은 "입금 확인 자동화" 용도에는 SMBC·ドコモSMTB·SBI新生·PayPay銀行처럼 **실시간 푸시가 확인된 은행부터** 레시피를 만드는 것이 맞다.

### Gaps
- MUFG·みずほ 개인 고객용 입출금 푸시/메일이 있는지 공식 근거를 찾지 못했다.
- 楽天銀行 앱이 입출금 푸시를 보내는지 확인하지 못했다.
- 어떤 은행도 **실제 푸시 문구 원문**을 공개하지 않았다. 패턴은 실기기에서 모아야 한다.
- 지방은행 대부분은 개별 확인을 못 했다(공통 앱 플랫폼을 쓰는 곳이 많아 보이지만 근거 없음).

---

## 2. 신용카드 이용 알림(利用通知)

### Takeaway
주요 카드사는 **결제 승인 시점에 앱 푸시 또는 메일**로 알린다. 三井住友カード는 LINE도 고를 수 있다. 내용은 대부분 이용일·가맹점·금액이며 형식이 정해져 있어 **transaction.v1로 파싱하기 좋다**. 다만 "승인 시점 속보"라서 확정 금액과 다를 수 있고, 공과금·ETC 등은 빠진다.

### Cited Findings
**三井住友カード(Vpass) — 확실**
- 이용 알림을 메일·Vpass 앱 푸시·LINE 중에서 고르고, 여러 개를 같이 고를 수도 있다. 승인 조회 시점에 보내며 이용·청구 확정이 아니다. 휴대폰·공과금 같은 정기 결제, ETC·PiTaPa 등은 알리지 않는다. — [三井住友カード ご利用通知サービス](https://www.smbc-card.com/mem/service/sec/selfcontrol/usage_notice.jsp) (검색 요약, likely)
- 공식 알림 샘플의 항목 이름: `◇利用日`, `◇ご利用先店名`, `◇利用取引`(예: 買物), `◇利用金額`. — [通知サンプル](https://www.smbc-card.com/mem/service/sec/selfcontrol/pop/usage_notice_sample.jsp) (직접 열람 403, 검색 스니펫으로 확인 → likely)
- 패키지 `com.smbc_card.vpass`. Play 설명: "カードを使うたびにアプリに通知が届く、『ご利用通知サービス』". — [Google Play](https://play.google.com/store/apps/details?id=com.smbc_card.vpass) (확실)
- Play 리뷰(2026-12-04): 광고 알림이 이용 알림과 같은 모양으로 와서 헷갈린다는 불만. → 광고 알림을 걸러 낼 규칙이 필요. — 같은 출처 (사용자 리뷰, 참고용)
- Vpass 앱의 보안 검사(iXGuard, USB 디버그 감지)를 우회하는 LSPosed/ReVanced 모듈이 GitHub에 있다. 즉 Vpass는 루팅·디버그 환경을 감지한다. 알림 읽기는 앱 자체를 건드리지 않으므로 영향은 없어 보인다. — [VpassFucker](https://github.com/MaebashiRamens/VpassFucker), [vpass-revanced](https://github.com/roflsunriz/vpass-revanced) (확실: 저장소 존재)

**楽天カード — 확실**
- 앱 실시간 푸시는 2024-08-29 시작(안드로이드 먼저). 당시에는 가맹점명이 표시되지 않았다. 가족카드 사용분은 본인 앱에 오지 않는다. — [楽天カード お客様の声 2024-12](https://www.rakuten-card.co.jp/support/customer/voice/202412_1/), [paymentnavi](https://paymentnavi.com/?p=149643) (likely)
- 메일은 두 종류: 승인 시점 "速報版", 가맹점 데이터 도착 후 "カード利用お知らせメール"(이용일·가맹점·금액·본인/가족 구분). 수신 도메인 `mail.rakuten-card.co.jp`. — [楽天カード 利用お知らせメール 規約](https://www.rakuten-card.co.jp/agreement/information_mail/), [カード利用お知らせサービス](https://www.rakuten-card.co.jp/security/information-mail/) (likely)
- 패키지 `jp.co.rakuten.kc.rakutencardapp.android`. Play 리뷰에 "어디에 얼마 썼는지 써 줬으면" 하는 불만이 있다(푸시 본문이 짧다는 정황). — [Google Play](https://play.google.com/store/apps/details?id=jp.co.rakuten.kc.rakutencardapp.android) (확실)

**JCB(MyJCB) — 확실**
- 메일·앱 푸시로 실시간 알림. "毎回通知" 또는 금액 지정(1,000엔 단위). 수신 도메인 `@qa.jcb.co.jp`. 공과금·ETC·일부 주유소·QUICPay는 매출 정보 도착 때 알린다. — [JCB カードご利用通知](https://www.jcb.co.jp/security/my-anshin/usage-notice/) (likely)
- 패키지 `jp.co.jcb.my`(MyJCB). — [Google Play](https://play.google.com/store/apps/details?id=jp.co.jcb.my) (확실)

**그 밖의 카드**
- イオンカード: 2025-02-13부터 부정 이용 의심 거래 제한을 앱 푸시로 알림(메일로는 안 보냄). 이용 알림은 500엔 이상부터, 기준 금액 변경 가능. — [イオン銀行 2025-02-10](https://www.aeonbank.co.jp/news/2025/0210_01/), [voix 해설](https://voix.jp/credit-cards/aeoncards-list/new-features-of-aeon-wallet-the-aeon-card-application/) (likely)
- 패키지 `jp.co.aeon.credit.android.wallet`는 지금 Play 제목이 "AEON Pay-スマホ決済でWAON POINTがたまる"다. "イオンウォレット" 검색 첫 결과였고, 리뷰에 "메일 알림이 끝나고 이 앱 푸시로 바뀌었다"는 글이 있다. — [Google Play](https://play.google.com/store/apps/details?id=jp.co.aeon.credit.android.wallet) (패키지 확실, 이름 변경은 likely)
- セゾンカード: 「セゾンPortal」 앱 푸시로 사용 순간 알림. — [セゾン 利用通知](https://www.saisoncard.co.jp/guide/usage_notificaton/); 패키지 `jp.co.saisoncard.android.saisonportal` — [Google Play](https://play.google.com/store/apps/details?id=jp.co.saisoncard.android.saisonportal) (확실). 리뷰에 "로그아웃 상태면 이용 알림이 안 온다"는 지적. (사용자 리뷰)
- dカード: 패키지 `com.nttdocomo.dcard`. 리뷰에 "기종 변경 후 이용 알림이 안 온다"는 글이 있어 푸시 이용 알림이 있는 것으로 보인다. — [Google Play](https://play.google.com/store/apps/details?id=com.nttdocomo.dcard) (패키지 확실, 알림 사양은 미확인)
- エポスカード: 패키지 `jp.co.eposcard.epossupportapp`(エポスアプリ). 이용 알림 사양은 확인 못 함. — [Google Play](https://play.google.com/store/apps/details?id=jp.co.eposcard.epossupportapp) (패키지 확실)

**합성 예시**
- Vpass 형식(메일/LINE): `◇利用日：2026/12/19 12:34` `◇ご利用先店名：サンプルストア` `◇利用取引：買物` `◇利用金額：1,980円`
- 카드 앱 푸시(짧은 형): 제목 `カードご利用のお知らせ` / 본문 `1,980円のご利用がありました`

### Inferences
- 카드 알림은 은행보다 **형식이 고정적이어서 파싱 규칙을 공유하기 쉽다**. Vpass 항목 이름(◇利用日 등)은 메일·LINE에서 같은 형식일 가능성이 높다.
- 速報(승인)와 확정이 따로 오므로 받는 서버가 중복을 걸러야 한다. 레시피에 `kind: authorization | settled` 같은 구분을 둘 만하다.
- 광고 푸시가 같은 앱에서 오므로(Vpass 리뷰) 레시피에 "금액 패턴(`[0-9,]+円`)이 있을 때만 보냄" 같은 필터가 기본으로 들어가야 한다.

### Gaps
- 각 카드사 앱 푸시의 실제 제목·본문 문구는 공개되어 있지 않다.
- 楽天カード 푸시에 지금(2026-12)은 가맹점명이 들어가는지 확인 못 함.
- dカード·エポス 이용 알림 사양, 메일 발신 주소는 확인 못 함.

---

## 3. 간편결제(キャッシュレス): PayPay, 楽天ペイ, d払い, au PAY, メルペイ

### Takeaway
**PayPay가 가장 중요하다.** 받기·결제·급여 수령·카드 속보를 앱 푸시로 보내고, 가계부 앱과 API로 연결되지 않는다(MoneyForward ME도 CSV로만 가져옴). 그래서 "PayPay 알림 → 내 서버"는 일본에서 가치가 큰 레시피다. 가게용 PayPay 앱도 결제 완료를 바로 푸시한다. au PAY는 이용 알림을 메일로 보낸다. 楽天ペイ·d払い 알림 사양은 확인하지 못했다.

### Cited Findings
- PayPay 푸시 종류와 공식 예시 문구: 결제·송금(예: "5,000円が届いています"), 급여 수령(예: "給与を受け取りました。"), PayPayカード 이용 속보(예: "支払いが完了しました。"), 로그인 경고, 포인트, 캠페인·쿠폰. 2026-05-28 갱신. — [PayPay プッシュ通知](https://paypay.ne.jp/article/push-notification/) (확실)
- 친구가 보낸 돈은 홈 화면과 푸시로 "受け取り" 요청이 오고, 자동 받기 설정이 있으며, 96시간이 지나면 취소된다. — [PayPay 受け取り](https://paypay.ne.jp/help/c0091/) (likely)
- 앱 5.24.0 이상은 알림 종류별로 켜고 끌 수 있다([アカウント]→[通知設定]). — [PayPay 通知設定](https://paypay.ne.jp/help/c0172/) (likely)
- PayPay 앱 패키지 `jp.ne.paypay.android.app`. Play 설명상 등록 사용자 7,600만 명. — [Google Play](https://play.google.com/store/apps/details?id=jp.ne.paypay.android.app) (확실)
- MoneyForward ME는 PayPay와 API 연결이 안 되어, 2025-07에 **CSV 가져오기(iOS 전용, 한 번에 100건)**만 추가했다. — [Impress Watch 2025-07-25](https://www.watch.impress.co.jp/docs/news/2033920.html) (확실, 2025년 정보)
- **가게용**: PayPay for Business는 거래 완료·실패, 환불 완료·실패를 메일 또는 앱 푸시로, 입금 알림도 앱으로 받는다. 2025-04-14에 알림 설정이 "設定 > 通知設定"으로 합쳐졌다. — [PayPay 加盟店ヘルプ](https://paypay.ne.jp/help-merchant/b0365/), [加盟店お知らせ 2025](https://paypay.ne.jp/notice-merchant/20250310/f-notificationsettings/) (likely)
- 가게용 앱 패키지 `jp.ne.paypay.merchant.android.app`(PayPay店舗用アプリ). 리뷰: "결제하면 바로 알림이 오고 이력도 바로 반영된다". — [Google Play](https://play.google.com/store/apps/details?id=jp.ne.paypay.merchant.android.app) (확실)
- au PAY: 앱에서 "이용 후 알림 메일"을 설정할 수 있다(푸시가 아니라 메일). — [au FAQ](https://www.au.com/support/faq/detail/16/a00000000016/) (likely)
- 패키지(확실, Play 제목 확인): 楽天ペイ `jp.co.rakuten.pay`, 楽天ペイ店舗アプリ `jp.co.rakuten.smartpay.android`, d払い `com.nttdocomo.keitai.payment`, au PAY `jp.auone.wallet`, メルカリ(メルペイ 포함) `com.kouzoh.mercari`, メルペイ店舗用アプリ `com.merpay.merchant`. — [楽天ペイ](https://play.google.com/store/apps/details?id=jp.co.rakuten.pay), [楽天ペイ店舗](https://play.google.com/store/apps/details?id=jp.co.rakuten.smartpay.android), [d払い](https://play.google.com/store/apps/details?id=com.nttdocomo.keitai.payment), [au PAY](https://play.google.com/store/apps/details?id=jp.auone.wallet), [メルカリ](https://play.google.com/store/apps/details?id=com.kouzoh.mercari), [メルペイ店舗用](https://play.google.com/store/apps/details?id=com.merpay.merchant)
- 일본에서 개인 DIY 자동화는 PayPay 이용 메일을 GAS로 시트에 옮기는 식이 많다(예: 楽天ペイ 이용 명세 메일 → 스프레드시트). — [Qiita morisadayoshi](https://qiita.com/morisadayoshi/items/072977cc6ba6b1755cc1) (확실)

**합성 예시**
- PayPay 받기: 제목 `PayPay` / 본문 `サンプル太郎さんから1,000円が届いています`
- PayPay店舗用: 제목 `決済完了` / 본문 `1,500円の支払いを受け付けました`

### Inferences
- PayPay 개인 알림은 **"받은 돈"과 "쓴 돈"이 한 앱에서 섞여 온다**. direction(in/out)을 문구로 판별하는 규칙(届いています/受け取りました=in, 支払いが完了=out)이 필요하다.
- 가게 쪽 PayPay店舗用アプリ 레시피는 입금바로와 같은 "결제 확인 자동화"를 QR 결제로 넓히는 핵심 레시피다.

### Gaps
- PayPay 실제 푸시 제목(앱 이름만인지, 종류명이 들어가는지)은 실기 확인 필요.
- 楽天ペイ·d払い·メルペイ의 결제·받기 알림 사양을 확인하지 못했다.
- PayPay店舗用アプリ 결제 알림의 정확한 문구는 공개 자료가 없다.

---

## 4. 택배(宅配): ヤマト運輸, 佐川急便, 日本郵便 — 누가 어떤 경로로 받는가

### Takeaway
**받는 사람 쪽은 LINE이 사실상 주 경로다.** 세 회사 모두 LINE "通知メッセージ"(전화번호 일치로 친구 추가 없이 배달 예정 알림)를 쓴다. 그 다음이 각 회사 앱 푸시와 회원 메일이다. **보내는 사람 쪽**은 日本郵便의 "配達完了メール通知サービス"(송장번호 등록 후 배달 완료 메일)가 확인된 유일한 일반 경로였다. 일본에서 택배 **SMS는 사칭 사기(スミッシング)의 대표 수단**이므로 SMS 택배 레시피는 만들지 않는 편이 낫다.

### Cited Findings
**ヤマト運輸**
- LINE: 2016년 クロネコメンバーズ 연동으로 "お届け予定メッセージ""ご不在連絡メッセージ" 시작, 당시 같은 내용을 메일로도 보냈다. 2018-10-02부터 LINE 등록 전화번호와 ヤマト 쪽 전화번호를 맞춰 비회원에게도 보낸다. — [Impress Watch 2016](https://www.watch.impress.co.jp/docs/news/1145814.html), [ネットショップ担当者フォーラム 2018](https://netshop.impress.co.jp/node/5840) (2016~2018 정보, likely)
- 앱 푸시 종류: お届け予定通知, ご不在連絡通知, お届け完了通知, 納品完了通知(편의점 등 도착), 保管期間リマインド通知, Myカレンダー通知. 패키지 `jp.co.kuronekoyamato.KuronekoyamatoOfficialApp`. — [Google Play](https://play.google.com/store/apps/details?id=jp.co.kuronekoyamato.KuronekoyamatoOfficialApp) (확실)

**佐川急便**
- 2023-04부터 LINE "お届け予定メッセージ". 주문 시 전화번호와 LINE 전화번호가 같아야 하고, デジタル送り状로 보낸 짐, Smart Club 정보와 송장이 맞는 경우에 한한다. — [BCN 2023-05-12](https://www.bcnretail.com/news/detail/20230512_328412.html) (likely)
- 앱 패키지 `jp.co.sagawa.SagawaOfficialApp`(조회·재배달·"通知一覧"). — [Google Play](https://play.google.com/store/apps/details?id=jp.co.sagawa.SagawaOfficialApp) (확실)

**日本郵便**
- LINE 「郵便局[eお届け通知]」: 보낸 사람이 등록한 받는 사람 전화번호가 LINE 번호와 같으면 친구 추가 없이 배달 예정 알림. 손글씨 송장이나 보낸 사람이 거부한 짐은 제외. ゆうID를 「郵便局[ぽすくま]」과 연동하면 LINE으로도 받는다. — [日本郵便 eお届け通知(LINE)](https://www.post.japanpost.jp/service/receive/e-assist/notice_line.html) (확실)
- 메일·앱 eお届け通知는 받는 사람 본인만, 송장 정보가 ゆうID 정보와 일치할 때. 보낸 사람이 메일 배달을 막을 수 있다. — [日本郵便 eお届け通知(メール・アプリ)](https://www.post.japanpost.jp/service/receive/e-assist/notice_mail.html) (likely)
- **배달 완료 메일 알림 서비스**: 추적 대상 우편·짐의 배달 완료를 지정 메일로 보냄. 발신 `info@delivery.post.japanpost.jp`. 접수일부터 30일(국제 90일) 지나면 등록 불가. — [日本郵便 FAQ 635](https://www.post.japanpost.jp/question/635.html) (likely)
- 앱 패키지 `jp.jppost.pfapp`(郵便局公式アプリ: 조회·재배달·ゆうパック 배달 예정 알림). — [Google Play](https://play.google.com/store/apps/details?id=jp.jppost.pfapp) (확실)

**보내는 사람(사업자) 쪽**
- Shopify 커뮤니티(2020): 일본 ヤマト·佐川 송장번호로는 실시간 추적이 안 되어 "배달 중/완료" 메일을 못 보내느냐는 질문, 연동 앱 사용 권장. — [Shopify Community](https://community.shopify.com/t/topic/28479) (오래된 정보, unverified)
- ヤマトビジネスメンバーズ가 보내는 사람에게 배달 완료 알림을 주는지는 근거를 찾지 못했다. — [ネットショップ担当者フォーラム](https://netshop.impress.co.jp/node/3232) (기능 소개, 알림 언급 없음)

**SMS와 사칭**
- 총무성 자료: 국내 사업자는 03/0120 같은 국내 번호나 0005로 시작하는 통신사 공통번호로 보낸다. 해외 경유 SMS는 영문·숫자 발신명을 붙일 수 있어 실존 회사를 사칭하는 데 쓰인다. — [총무성 자료](https://www.soumu.go.jp/main_content/000971661.pdf) (likely)
- 0005 공통번호는 docomo·KDDI·SoftBank·楽天モバイル 4사가 기업 단위로 심사·발급. — [docomo SMS 送信元表示名](https://www.docomo.ne.jp/service/sms/displayname/) (2023-04 정보, likely)
- 택배사 사칭 SMS 예: "不在のためお荷物を持ち帰りました" 류. — [INTERNET Watch スミッシング](https://internet.watch.impress.co.jp/docs/column/smishing/1545156.html) (likely)

**합성 예시**
- LINE 알림(안드로이드에서 보이는 형태): 제목 `ヤマト運輸` / 본문 `お届け予定のお知らせ 12月20日 14時～16時 お届け予定です`
- 日本郵便 LINE: 제목 `郵便局[eお届け通知]` / 본문 `ゆうパックのお届け予定 …`

### Inferences
- 택배 레시피의 출처는 **LINE 앱(`jp.naver.line.android`) + 알림 제목이 공식 계정 이름**인 형태가 가장 넓게 쓰인다. 레시피는 "패키지=LINE, 제목 ∈ {ヤマト運輸, 佐川急便, 郵便局[eお届け通知], 郵便局[ぽすくま]}"로 정의하면 된다(계정 표시 이름은 실기 확인 필요).
- 보내는 사업자가 "배달 완료"를 받으려면 日本郵便 배달 완료 메일을 Gmail로 받고 Gmail 알림을 전달하는 레시피가 현실적이다. ヤマト·佐川 쪽은 근거가 없다.
- 택배 SMS를 그대로 전달하는 레시피는 사칭 SMS까지 서버로 보내게 된다. 일본판에서는 "택배 SMS" 레시피를 만들지 말고 LINE/앱 레시피를 권하는 것이 안전하다.

### Gaps
- ヤマトビジネスメンバーズ, 佐川 e飛伝 등 사업자용 배달 완료 알림 사양은 확인 못 함.
- LINE 공식 계정의 정확한 표시 이름(안드로이드 알림 제목)은 실기 확인 필요.
- 메일 알림 발신 주소(ヤマト, 佐川)는 확인 못 함.

---

## 5. 온라인 판매자: Amazon, 楽天, Yahoo!, メルカリ, ラクマ, BASE, STORES, Shopify

### Takeaway
판매자 앱 대부분이 **새 주문(또는 팔림) 푸시**를 보낸다. Amazon Seller와 BASE는 Play 설명에서 주문 푸시가 확인되고, Shopify는 직원용 주문 메일 알림이 있다. 楽天RMS·Yahoo!(ストアクリエイター) 앱은 **문의 알림**만 확인되었다. 여러 쇼핑몰에 동시에 파는 판매자가 많은 일본에서 "모든 몰의 새 주문을 한 서버로" 모으는 order.v1 레시피는 쓸모가 크다.

### Cited Findings
- Amazon Seller 앱 `com.amazon.sellermobile.android`: "注文が入りましたら通知を受信します". — [Google Play](https://play.google.com/store/apps/details?id=com.amazon.sellermobile.android) (확실)
- BASE 앱 `jp.binc.basecreator`: "商品が売れたらすぐにプッシュ通知が届くので、リアルタイムで注文情報を確認できます". — [Google Play](https://play.google.com/store/apps/details?id=jp.binc.basecreator) (확실)
- 楽天RMS 앱: 통지 설정을 켜면 "新着の問い合わせ通知"가 표시된다(새 주문 알림 언급 없음). Android 패키지 `jp.co.rakuten.rms.android`. — [App Store 楽天RMS](https://apps.apple.com/jp/app/id1460639179), [Google Play](https://play.google.com/store/apps/details?id=jp.co.rakuten.rms.android) (패키지 확실, 주문 푸시 미확인)
- Yahoo!ショッピング 「ストアクリエイター」 앱 `jp.co.yahoo.android.storecreator`: "問い合わせがあった場合にプッシュ通知が届きます". — [Google Play](https://play.google.com/store/apps/details?id=jp.co.yahoo.android.storecreator) (확실)
- Shopify: 새 주문 때 직원(スタッフ)에게 메일 알림 설정 가능. 앱 `com.shopify.mobile`. — [Shopify ヘルプ スタッフ通知](https://help.shopify.com/ja/manual/orders/notifications/order-notifications), [Google Play](https://play.google.com/store/apps/details?id=com.shopify.mobile) (확실)
- メルカリShops: 상품이 팔리면 판매자와 구매자 모두에게 메일이 자동 발송된다. — [メルカリShops 通知機能](https://jp-news.mercari.com/mercari-shops/info/5994) (likely)
- メルカリ(개인): 알림 설정은 "マイページ > 設定 > お知らせ・機能設定". 앱이 열려 있으면 푸시가 안 뜬다. — [メルカリ ヘルプ](https://help.jp.mercari.com/guide/articles/257/) (likely). 앱 `com.kouzoh.mercari` (확실)
- 楽天ラクマ 앱 `jp.co.fablic.fril`. — [Google Play](https://play.google.com/store/apps/details?id=jp.co.fablic.fril) (확실, 알림 사양 미확인)
- Yahoo!フリマ(PayPayフリマ)는 いいね·가격 상담 등 출품·구매 알림을 메일로도 받을 수 있게 했다. — [Yahoo!フリマ お知らせ](https://paypayfleamarket.yahoo.co.jp/notice/function/post_1191/) (likely)
- STORES: 음식점 모바일오더용 `inc.st.kitchendisplaysystem`(STORES モバイルオーダー), 결제 단말 앱 `com.coiney.android`(STORES 決済). — [Google Play モバイルオーダー](https://play.google.com/store/apps/details?id=inc.st.kitchendisplaysystem), [Google Play 決済](https://play.google.com/store/apps/details?id=com.coiney.android) (패키지 확실, 알림 사양 미확인)

**합성 예시**
- BASE: 제목 `BASE` / 본문 `ご注文がありました！ サンプル商品 ×1`
- Amazon Seller: 제목 `Amazon Seller` / 본문 `新しい注文：注文番号 000-0000000-0000000`
- メルカリ: 제목 `メルカリ` / 본문 `サンプル商品が購入されました。発送をお願いします`

### Inferences
- 판매자 레시피는 금액이 알림에 없을 수 있으므로 order.v1의 금액은 선택 항목으로 두고, 주문번호·상품명·플랫폼만 확실히 뽑는 게 현실적이다.
- 楽天RMS·Yahoo!는 앱 푸시로 새 주문을 못 받을 수 있다. 이 경우 각 몰의 "注文確認メール"(판매자용 수주 메일)을 Gmail 알림으로 받는 레시피가 대안이다(근거 부족, 실기 확인 필요).

### Gaps
- 楽天RMS, ストアクリエイター에 새 주문 푸시가 있는지 확인 못 함.
- メルカリ "購入されました" 등 실제 알림 문구, ラクマ 알림 사양 확인 못 함.
- STORES(네트숍) 관리 앱의 주문 푸시 여부 확인 못 함.

---

## 6. 음식점·가게: 배달 주문, 결제 단말, 예약

### Takeaway
배달앱(Uber Eats, 出前館)은 가게용 앱이 따로 있고, Uber Eats 주문 관리 앱은 새 주문·취소 등을 푸시한다. 매장 결제는 PayPay店舗用アプリ의 결제 푸시가 가장 확실하다. Airレジ는 안드로이드 패키지를 찾지 못했다(iPad/iPhone 중심으로 보임). 예약은 SALON BOARD가 새 예약 메일 알림을 지원한다.

### Cited Findings
- Uber Eats 注文管理ツール `com.uber.restaurants`: 스마트폰에서 새 주문·조리 중·취소·배달 완료 알림을 받는다. Uber Eats マネージャー `com.uber.restaurantmanager`. — [Google Play Orders](https://play.google.com/store/apps/details?id=com.uber.restaurants), [Google Play Manager](https://play.google.com/store/apps/details?id=com.uber.restaurantmanager) (확실)
- 出前館 : マネージャー `com.demaecan.shop.manager`: 메뉴 편집, 타임세일, 리뷰 알림과 답장. — [Google Play](https://play.google.com/store/apps/details?id=com.demaecan.shop.manager), [App Store](https://apps.apple.com/jp/app/id6446248556) (패키지 확실, 주문 푸시 미확인)
- Square POSレジ `com.squareup`: 고객에게 SMS·메일로 예약 리마인더를 보내는 기능(가게가 받는 알림이 아님). — [Google Play](https://play.google.com/store/apps/details?id=com.squareup) (확실)
- Airメイト `jp.airmate`: "プッシュ通知を使用したアラート機能". — [Google Play](https://play.google.com/store/apps/details?id=jp.airmate) (확실)
- Airレジ: App Store에는 있다. 매출은 freee로 자동 연동된다. Google Play에서는 `jp.co.recruit.airregi` 등 추정 ID가 모두 404였다. — [App Store Airレジ](https://apps.apple.com/jp/app/id732884567), [freee 연동](https://support.freee.co.jp/hc/ja/articles/202847600) (Android 미제공은 unverified)
- SALON BOARD(ホットペッパービューティー): 새 예약 알림 메일을 설정할 수 있다. — [freee 解説 SALON BOARD](https://www.freee.co.jp/kb/kb-reservation-management/salon-board/) (likely)
- レストランボード: ホットペッパーグルメ 온라인 예약을 자동으로 가져온다. — [App Store レストランボード](https://apps.apple.com/jp/app/%E3%83%AC%E3%82%B9%E3%83%88%E3%83%A9%E3%83%B3%E3%83%9C%E3%83%BC%E3%83%89/id1076811742) (likely; Android 패키지 미확인)
- Wolt 가게용 추정 앱 `com.wolt.picker`(Play 제목 "Merchant lite"). — [Google Play](https://play.google.com/store/apps/details?id=com.wolt.picker) (패키지 존재 확실, Wolt 가게용인지 likely)

### Inferences
- 음식점 레시피의 가치는 "**여러 배달앱 주문을 한 화면(서버)으로 모으기**"다. Uber Eats·出前館·STORES 모바일오더·menu 알림을 order.v1로 합치면 태블릿 여러 대 문제를 줄일 수 있다.
- 예약(食べログ, ホットペッパー)은 앱 푸시보다 메일 알림이 기본으로 보이므로 Gmail 출처 레시피가 맞다.

### Gaps
- menu(가게용), 食べログ 예약 관리, 出前館 가게 주문 알림의 Android 패키지·문구를 확인하지 못했다.
- Airレジ·Airペイ의 가게 알림 사양을 확인하지 못했다.

---

## 7. 일본에서 SMS는 쓸모가 있는가 (+メッセージ, LINE과 비교)

### Takeaway
일본에서 SMS는 **인증번호(OTP)·본인 확인·카드 이용 확인 연락**에 주로 쓰이고, 입출금·결제·택배 상태 알림 경로로는 거의 쓰이지 않는다. 오히려 택배·은행 사칭 SMS가 많다. 일상 알림의 중심은 **LINE(국내 월 1억 명)**과 각 회사 앱 푸시, 그리고 이메일이다. +メッセージ는 통신 3사 공동 서비스로 은행 공식 계정 사례가 있지만 규모는 작아 보인다.

### Cited Findings
- LINE 국내 월간 이용자 1억 명 돌파(2025-12 말 기준, 2026-01-29 발표). — [LINEヤフー 발표](https://www.lycorp.co.jp/ja/news/release/020058/) (확실)
- ゆうちょ銀行 SMS 발신 번호들은 확인 코드·OTP·등록 안내·카드 이용 확인 연락용이다. — [ゆうちょ 送信元一覧](https://www.jp-bank.japanpost.jp/crime/security/crm_sc_maillist.html) (확실)
- +メッセージ 법인 공식 계정은 통신사 심사 후 인증 마크를 단다. KDDI의 첫 법인 계정은 新生銀行(2019, 계좌 개설 캠페인·본인 인증), 은행 알림이 대표 용례로 소개됨. — [ネットショップ担当者フォーラム 2019](https://netshop.impress.co.jp/node/6489), [BUSINESS NETWORK](https://businessnetwork.jp/Detail/tabid/65/artid/6681/Default.aspx) (2019 정보, likely)
- **+メッセージ는 통신사마다 패키지가 다르다**(모두 Play 제목 "＋メッセージ（プラスメッセージ）"): docomo `com.nttdocomo.android.msg`, au `com.kddi.android.cmail`, SoftBank `jp.softbank.mb.plusmessage`. — [docomo](https://play.google.com/store/apps/details?id=com.nttdocomo.android.msg), [au](https://play.google.com/store/apps/details?id=com.kddi.android.cmail), [SoftBank](https://play.google.com/store/apps/details?id=jp.softbank.mb.plusmessage) (확실)
- 기본 SMS 앱 후보: Google メッセージ `com.google.android.apps.messaging`. — [Google Play](https://play.google.com/store/apps/details?id=com.google.android.apps.messaging) (확실)
- 정상 기업 SMS는 국내 번호나 0005 공통번호로 오고, 영문·숫자 발신명은 사칭 위험이 크다. — [총무성 자료](https://www.soumu.go.jp/main_content/000971661.pdf), [docomo](https://www.docomo.ne.jp/service/sms/displayname/) (likely)
- LINE Notify는 2025-03-31 종료. 대안으로 Messaging API, Discord, Telegram 등이 거론된다. — [INTERNET Watch](https://internet.watch.impress.co.jp/docs/yajiuma/1629950.html) (확실)

### Inferences
- 일본판 레시피는 **SMS보다 "앱 알림" 쪽에 무게**를 둬야 한다. 문자 레시피는 "인증번호 전달" 정도이며, 이것은 보안상 기본으로 끄는 게 맞다.
- 일본 사용자는 SMS를 **+メッセージ 앱**으로 받는 경우가 있다. 이 경우 SMS가 시스템 SMS로 들어와도 표시 앱이 다르므로, 알림 출처 레시피라면 세 패키지를 모두 넣어야 한다(문자 읽기 권한 방식이면 상관없음).
- LINE Notify 종료로 "알림을 LINE으로 보내던" 일본 개인 자동화 수요가 갈 곳을 잃었다. 이 앱이 "내 서버/Discord/Telegram으로 보내기"를 쉽게 해 주면 일본에서 바로 쓸모가 생긴다.

### Gaps
- +メッセージ 이용자 수, 은행·카드사의 +メッセージ 현재 사용 현황(2026)은 찾지 못했다.

---

## 8. 이미 있는 일본어 파서(오픈소스·개발자 글)

### Takeaway
GitHub에서 일본 은행·카드 **알림/메일 파서 오픈소스 프로젝트는 찾지 못했다**. 대신 Qiita에 "GAS로 Gmail 이용 알림 메일을 정규식으로 파싱해 스프레드시트에 옮기는" 글이 여럿 있다. 즉 일본에는 공유 파서 사전이 없고, 이 앱의 레시피 저장소가 그 빈자리를 채울 수 있다.

### Cited Findings
- `gh search repos`로 "楽天カード 利用", "入出金 通知 メール", "PayPay 通知", "楽天銀行 メール", "notification listener 家計簿" 검색 결과 0건. "Vpass"는 보안 우회 모듈만 나왔다. — [VpassFucker](https://github.com/MaebashiRamens/VpassFucker) (확실, 2026-12-19 검색)
- Qiita: 카드 이용 알림 메일을 제목·발신 주소로 찾고 `getPlainBody()` + 정규식으로 이용일·금액을 뽑으며, 처리한 메일에 라벨을 붙여 중복을 막는다. — [Qiita shika-e](https://qiita.com/shika-e/items/2e88df51b748c85fbd15) (확실)
- Qiita: 楽天ペイ 이용 명세 메일 → Google 스프레드시트. — [Qiita morisadayoshi](https://qiita.com/morisadayoshi/items/072977cc6ba6b1755cc1) (확실)
- Qiita: GmailApp.search + 정규식으로 통지 메일을 구조화하는 일반 방법, HTML 메일 대비 폴백. — [Qiita denden56](https://qiita.com/denden56/items/1fc4db1ce8ab0f6aab37) (확실)

### Inferences
- 기존 일본 DIY는 모두 **"메일 → GAS"** 방식이다. 앱 푸시를 바로 읽는 방식은 드물다. 이 앱은 메일보다 빠른 푸시를 쓸 수 있다는 점에서 차별점이 있다.
- 레시피에 "Gmail 검색어(from:/subject:)"도 같이 적어 두면 GAS 사용자도 같은 정의를 재사용할 수 있다.

### Gaps
- 일본어 알림 파싱을 다루는 Zenn 글, MacroDroid/Tasker 레시피 공유 사례는 찾지 못했다.

---

## 9. 공식 API 대안(銀行API·電子決済等代行業)과 그래도 전달이 쓸모 있는 이유

### Takeaway
일본은 2018년 개정 은행법 이후 가계부·회계 서비스가 **電子決済等代行業(전대업) 등록 + 은행별 접속 계약**으로 은행 API를 쓴다. 개인이 자기 계좌 하나를 위해 이 API를 쓸 길은 사실상 없다. 게다가 PayPay처럼 가계부 앱과 API 연결이 안 되는 곳이 있다. 그래서 "내 폰에 오는 알림을 내 서버로"는 일본에서도 분명한 빈자리를 채운다.

### Cited Findings
- 2018년 개정 은행법에 따라 기존 회계·가계부 소프트가 전대업으로 등록하고 금융기관과 접속 계약을 맺는 흐름. — [내각관방 자료](https://www.cas.go.jp/jp/seisaku/digital_gyozaikaikaku/data4/data4_siryou7.pdf), [금융청 팸플릿](https://www.fsa.go.jp/common/about/pamphlet/dendaigyo_start.pdf) (likely)
- MUFG의 전대업자 접속 기준: API 보안 기능, FISC "API接続チェックリスト" 참조, 접속 후 적합성 조사. — [MUFG 接続基準](https://www.bk.mufg.jp/ippan/law/dendaigyousha/kijun.html) (likely)
- GMOあおぞらネット銀行: 2021년 API 28종 공개, 100개사 이상과 접속 계약, Webhook 입출금 알림은 예정 단계였음. — [voix 2021](https://voix.jp/biz/news/31382/), [API 사양서(개인)](https://gmo-aozora.com/business/service/pdf/api-spec-indivisual.pdf) (2021 정보, likely)
- PayPay는 MoneyForward ME와 API 연결이 안 되어 CSV(iOS만, 100건 단위)로만 가져온다. — [Impress Watch 2025-07-25](https://www.watch.impress.co.jp/docs/news/2033920.html) (확실)

### Inferences
- 공식 API는 사업자용·계약 필요·은행마다 다름 → 개인/소상공인에게 문턱이 높다. 알림 전달은 계약 없이 바로, 그리고 **PayPay·카드 속보처럼 API가 없는 곳**까지 덮는다.
- 단점도 분명하다: 알림 문구가 바뀌면 파싱이 깨지고, 알림이 늦거나 빠질 수 있다(PayPay銀行은 "안 올 수도 있음"을 명시). 받는 서버가 나중에 CSV나 API로 맞춰 보는 구조를 권하는 것이 좋다.

### Gaps
- 2026년 현재 GMOあおぞら의 개인용 Webhook 제공 여부, freee/MoneyForward의 은행별 연결 방식(API vs 스크래핑) 현황은 확인하지 못했다.

---

## 10. 일본 레시피 카탈로그(초안)와 우선순위 Top-12, 주된 경로

### Takeaway
일본에서 알림의 주된 경로는 **금융 = 이메일 + 앱 푸시(푸시가 빠르게 늘어나는 중)**, **택배 = LINE**, **판매·가게 = 각 서비스 앱 푸시(+메일)**이다. **SMS는 인증번호와 사칭 문자 위주**라 레시피 가치가 낮다. 첫 레시피는 PayPay(개인·가게), 카드 이용 알림, 실시간 푸시가 확인된 은행, LINE 택배 알림부터 만드는 것이 좋다.

### Cited Findings
(이 절의 근거는 위 1~9절의 출처를 그대로 쓴다. 패키지는 모두 2026-12-19 Google Play에서 확인.)

**레시피 카탈로그 초안** (match = 알림 출처 조건, parse = 표준 타입)

| id(안) | 사람 | 출처 | 패키지 | match 힌트 | parse | 근거 확실도 |
|---|---|---|---|---|---|---|
| jp.paypay.personal | 개인 | 앱 푸시 | `jp.ne.paypay.android.app` | 본문에 `円` + (届いています/受け取りました/支払いが完了) | transaction.v1 | 패키지·종류 확실, 문구 likely |
| jp.paypay.merchant | 가게 | 앱 푸시 | `jp.ne.paypay.merchant.android.app` | 결제 완료/환불/입금 | transaction.v1 | 패키지 확실, 문구 미확인 |
| jp.card.smbc.vpass | 개인 | 앱 푸시/LINE/메일 | `com.smbc_card.vpass` (또는 LINE, Gmail) | `利用金額` / `ご利用先店名` | transaction.v1 | 확실(항목명 likely) |
| jp.card.rakuten | 개인 | 앱 푸시 + Gmail | `jp.co.rakuten.kc.rakutencardapp.android`, `com.google.android.gm` | 발신 `mail.rakuten-card.co.jp` | transaction.v1 | 확실 |
| jp.card.jcb | 개인 | 앱 푸시/메일 | `jp.co.jcb.my` | 발신 `@qa.jcb.co.jp` | transaction.v1 | 확실 |
| jp.card.saison / aeon / dcard / epos | 개인 | 앱 푸시 | `jp.co.saisoncard.android.saisonportal`, `jp.co.aeon.credit.android.wallet`, `com.nttdocomo.dcard`, `jp.co.eposcard.epossupportapp` | `円` 포함 | transaction.v1 | 패키지 확실, 알림 일부 미확인 |
| jp.bank.smbc | 개인·가게 | 앱 푸시 | `jp.co.smbc.direct` | 振込入金/出金 ("すべての明細" 설정 필요) | transaction.v1 | 확실 |
| jp.bank.netbk | 개인·가게 | 앱 푸시 | `jp.co.netbk` | お取引に関するお知らせ | transaction.v1 | 확실(2021 근거) |
| jp.bank.sbishinsei | 개인 | 앱 푸시/메일 | `com.shinseibank.powerdirect` | 振込入金/ことら/ATM入金 | transaction.v1 | likely |
| jp.bank.paypaybank | 개인·가게 | 메일/LINE | `jp.co.japannetbank.smtapp.balance`, `jp.naver.line.android`, Gmail | my m@il / LINE 연동 | transaction.v1 | 확실 |
| jp.bank.rakuten.mail | 개인·판매자 | Gmail | `com.google.android.gm` | 발신 `service@ac.rakuten-bank.co.jp` | transaction.v1 | likely |
| jp.bank.yucho.mail | 개인 | Gmail | `com.google.android.gm` | 발신 `information@jp-bank.japanpost.jp` (入金お知らせ) | transaction.v1 | 확실(주소) |
| jp.parcel.line | 받는 사람 | LINE | `jp.naver.line.android` | 제목 ∈ {ヤマト運輸, 佐川急便, 郵便局[eお届け通知]} | parcel.v1 | 경로 확실, 제목 미확인 |
| jp.parcel.yamato.app | 받는 사람 | 앱 푸시 | `jp.co.kuronekoyamato.KuronekoyamatoOfficialApp` | お届け予定/不在/完了/納品 | parcel.v1 | 확실 |
| jp.parcel.sagawa.app / jppost.app | 받는 사람 | 앱 푸시 | `jp.co.sagawa.SagawaOfficialApp`, `jp.jppost.pfapp` | 배달 예정·완료 | parcel.v1 | 패키지 확실 |
| jp.parcel.jppost.delivered.mail | 보내는 사업자 | Gmail | `com.google.android.gm` | 발신 `info@delivery.post.japanpost.jp` | parcel.v1 | likely |
| jp.seller.amazon / base / shopify | 판매자 | 앱 푸시 | `com.amazon.sellermobile.android`, `jp.binc.basecreator`, `com.shopify.mobile` | 새 주문 | order.v1 | 확실 |
| jp.seller.mercari / rakuma | 개인 판매자 | 앱 푸시 | `com.kouzoh.mercari`, `jp.co.fablic.fril` | 購入されました 류 | order.v1 | 패키지 확실, 문구 미확인 |
| jp.seller.rakuten.rms / yahoo | 판매자 | 앱 푸시(문의) | `jp.co.rakuten.rms.android`, `jp.co.yahoo.android.storecreator` | 문의 알림 | message.v1 | 확실(문의만) |
| jp.food.ubereats | 음식점 | 앱 푸시 | `com.uber.restaurants` | 새 주문/취소 | order.v1 | 확실 |
| jp.food.demaecan / stores | 음식점 | 앱 푸시 | `com.demaecan.shop.manager`, `inc.st.kitchendisplaysystem` | 주문·리뷰 | order.v1 / message.v1 | 패키지 확실, 주문 알림 미확인 |
| jp.sms.raw | 누구나 | SMS | 시스템 SMS (+メッセージ: `com.nttdocomo.android.msg`, `com.kddi.android.cmail`, `jp.softbank.mb.plusmessage`) | 사용자가 고른 번호만 | message.v1 | 확실(패키지) |

**우선순위 Top-12 (사람 · 경로 · 가치)**
1. **PayPay 받기·결제 (개인)** — 앱 푸시 — 등록 7,600만 명, 가계부 API 연결 없음(CSV만) → 자동 가계부의 가장 큰 빈칸.
2. **PayPay 가게 결제 완료 (소상공인)** — PayPay店舗用アプリ 푸시 — QR 결제를 바로 확인. 입금바로의 일본판에 가장 가까운 용도.
3. **은행 입금 확인 (소상공인·EC 판매자)** — SMBC·ドコモSMTB·SBI新生 앱 푸시 — 일본 EC에서 흔한 "銀行振込" 주문의 입금 확인 자동화.
4. **楽天銀行·ゆうちょ·PayPay銀行 입금 메일 (판매자·개인)** — Gmail 알림(PayPay銀行은 LINE도) — 푸시가 없는 은행을 메일로 덮음. 楽天市場 판매자와 ゆうちょ 사용자층이 넓음.
5. **三井住友カード 이용 알림 (개인)** — Vpass 푸시/LINE — 항목이 정해진 형식이라 파싱이 쉽고 부정 이용 감시에 바로 씀.
6. **楽天カード 이용 알림 (개인)** — 앱 푸시(속보) + Gmail(확정) — 사용자층이 큼. 속보·확정 중복 처리 예시로도 좋음.
7. **기타 카드(JCB·セゾン·イオン·dカード·エポス) 이용 알림 (개인)** — 앱 푸시 — 하나의 "카드 공통 규칙(円 금액 + 가맹점)"으로 묶을 수 있음.
8. **택배 도착 예정·완료 (받는 사람)** — LINE 通知メッセージ(ヤマト·佐川·日本郵便) — 일본 택배 알림의 주 경로. parcel.v1로 통합.
9. **ヤマト 앱 푸시 (받는 사람)** — 앱 푸시 — LINE을 안 쓰는 사람용 대안, 알림 종류가 많고 명확함.
10. **새 주문 모으기 (온라인 판매자)** — Amazon Seller·BASE·Shopify·メルカリ 푸시 — 여러 몰 주문을 한 서버로.
11. **배달앱 주문 모으기 (음식점)** — Uber Eats 注文管理ツール·出前館·STORES 모바일오더 — 태블릿 여러 대 문제 해결.
12. **보낸 짐 배달 완료 (보내는 사업자)** — 日本郵便 배달 완료 메일 → Gmail — 고객 응대·정산 자동화.

### Inferences
- **주된 경로 요약**: 일본 금융 알림은 이메일이 기본, 2024~2026년 사이 카드사(楽天カード 2024, イオン 2025)와 은행(SBI新生 2026)이 앱 푸시를 늘리는 중이다. LINE은 택배(받는 사람)와 일부 금융(Vpass, PayPay銀行)에서 쓰인다. SMS는 인증번호·사칭이 대부분이라 레시피 가치가 가장 낮다.
- 일본판 레시피는 "앱 푸시 우선, 없으면 Gmail 알림, 택배는 LINE"의 3단 구조로 만들면 된다.
- 모든 레시피에 "앱 안 알림 설정 켜기, 상세 내용 표시 켜기, 밤 시간 억제 끄기" 같은 **폰 쪽 준비 안내**가 필요하다(SMBC "すべての明細", 楽天銀行·SBI新生 21~8시 억제, PayPay 알림 종류별 설정).
- 광고 푸시가 같은 앱에서 오는 경우(Vpass 리뷰)가 있어, 금융 레시피 기본 필터는 "금액 패턴이 있는 알림만"이 좋다.

### Gaps
- 모든 앱의 **실제 알림 제목·본문 원문**은 공개 자료가 없다. 위 합성 예시는 형식 참고용이며, 레시피 확정 전에 일본 실사용자 폰에서 샘플을 모아야 한다(기여자 모집 대상).
- Airレジ, レストランボード, SALON BOARD, menu 가게 앱의 Android 패키지는 확인하지 못했다.
- 楽天RMS·Yahoo! 새 주문 푸시, 楽天ペイ·d払い 결제 알림, ヤマト·佐川 사업자용 배달 완료 알림은 확인하지 못했다.
