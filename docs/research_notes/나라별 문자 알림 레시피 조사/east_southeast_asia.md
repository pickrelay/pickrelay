# 동아시아·동남아시아(한국·일본 제외) — 문자·앱 알림 레시피 조사

조사일: 2026-12-19. 대상: 중국 본토, 대만, 홍콩, 베트남, 태국, 인도네시아, 필리핀, 말레이시아, 싱가포르.
읽는 법: "확인(confirmed)" = 1차 출처(공식 페이지·스토어 목록)에서 직접 확인, "가능성 높음(likely)" = 믿을 만한 2차 출처나 검색 요약, "미확인(unverified)" = 예시·짐작 수준.
**앱 패키지명 확인 방법:** 2026-12-19에 `play.google.com/store/apps/details?id=…&hl=en` 주소를 직접 불러 HTTP 200과 앱 이름이 맞는 것만 "확인"으로 적었다(검색은 `gl=` 나라별로). 중국 본토 앱은 구글 플레이에 없어서(404) 샤오미 앱스토어 `app.mi.com/details?id=…`로 확인했다.
**메시지 예시는 모두 합성(가짜)이다.** 실제 개인 정보는 없다.

---

## 1. 지역 전체 흐름 — 문자(SMS)에서 앱 알림·메신저로 옮겨 가는 중

### Takeaway
이 지역 대부분 나라에서 은행·전자지갑이 거래 알림을 **문자에서 앱 푸시·인앱 메시지·메신저(LINE·Zalo)로 옮기고 있다**(비용과 사기 문자 때문). 그래서 레시피의 중심은 "문자 보낸 번호"보다 **"앱 패키지명 + 알림 제목"**이 되어야 하고, 문자 레시피는 중국(은행·택배)·인도네시아(유료 SMS)·태국(유료 SMS) 같은 곳에서 보조로 쓰인다.

### Cited Findings
- 베트남: 은행들이 SMS 알림에서 손해를 본다며 잔액 변동 알림·OTP를 앱(OTT)으로 옮기라고 권하고, SMS 요금을 올렸다(2023–2024 기사). Vietcombank는 OTT Alert가 무료라고 안내 — [VnExpress](https://vnexpress.net/ngan-hang-dua-tang-phi-sms-banking-4430235.html), [Tuổi Trẻ](https://tuoitre.vn/ngan-hang-noi-tang-phi-tin-nhan-bao-bien-dong-so-du-nhieu-ngan-hang-ngoai-mien-phi-2023082912410341.htm)
- 베트남 Techcombank는 2020-03-16부터 F@st Mobile 앱 이용자에게 잔액 변동 SMS를 끊고 앱 알림으로 바꿨다(신용카드 SMS 등은 유지) — [Techcombank 공지](https://techcombank.com/thong-tin/thong-bao/techcombank-chuyen-doi-hinh-thuc-thong-bao-bien-dong-so-du-qua-ung-dung-fst-mobile-thay-the-cho-tin-nhan-sms) (확인, 오래된 정보)
- 필리핀: GCash는 거래 확인 메시지를 앱 안 Inbox로 옮기고 SMS·이메일의 링크를 없앴다(2022) — [GMA News](https://www.gmanetwork.com/news/money/companies/846641/gcash-moves-transaction-messages-to-app-inbox-removes-links-in-sms-emails/story); 송금·입금 같은 대부분 거래의 SMS가 끊겼고 일부(구독 결제 등)만 SMS로 온다 — [TechPilipinas, 2026-01-06 갱신](https://techpilipinas.com/gcash-reference-number/)
- 인도네시아: BCA가 "SMS Notifikasi" 서비스를 12개월 동안 수신 실패한 고객에게 종료하고 myBCA 알림을 권함 — [BCA 공지](https://www.bca.co.id/id/informasi/news-and-features/2025/11/19/07/19/informasi-penutupan-layanan-sms-notifikasi) (확인: 공지 본문은 2026-02-02 시행). 다른 기사 제목은 "2026-01-05부터"라고 적어 **날짜가 엇갈림** — [Medcom](https://www.medcom.id/ekonomi/bisnis/VNxAGlqb-mulai-5-januari-2026-bca-hentikan-sms-notifikasi)
- 태국: K PLUS 앱 알림과 LINE KBank Live로 실시간 입출금 알림을 무료로 받을 수 있고, SMS 알림은 유료 — [KBank LINE BK 안내(연 199바트/계좌)](https://support.linebk.com/en/promotion/pages/sms.aspx); SCB Connect(LINE 공식 계정)는 SCB EASY 앱 없이도 입출금 알림 무료 — [SCB Connect FAQ](https://www.scb.co.th/th/personal-banking/digital-banking/scb-connect/faq)
- 싱가포르 DBS: 거래 알림은 푸시·이메일·SMS 중에서 고를 수 있으나 **기본값은 푸시와 이메일**(SMS 피싱 방지 이유) — [DBS](https://www.dbs.com.sg/personal/deposits/bank-with-ease/dbs-push-notifications) (확인)
- 대만: 중국신탁(CTBC)은 LINE 공식 계정을 "모바일 은행의 전초기지"로 두고 입금·카드 결제 알림을 실시간 푸시 — [數位時代](https://www.bnext.com.tw/article/80671/ctbc202410); 합작금고는 2026년 LINE 계정에 입출금 알림을 추가 — [旺得富](https://wantrich.chinatimes.com/news/20260102900563-420501)
- 링크 없는 문자: 필리핀 BSP는 2022년 금융사에 SMS·이메일 링크 제거를 권고(Memorandum M-2022-015) — [Interaksyon](https://interaksyon.philstar.com/trends-spotlights/2022/07/21/222753/dapat-walang-clickable-link-bsp-urges-banks-financial-institutions-amid-scam-reports/); 태국 KBank도 링크 붙은 SMS 발송 중단 — [The Standard](https://thestandard.co/breaking-kbank-stopped-sending-sms/)

### Inferences
- 문자에서 앱으로 옮겨 간 결과, 이 지역 레시피는 **"push" 출처가 주력**이다. 한국 레시피(문자 중심)를 그대로 복사하면 대부분 비어 있을 것이다.
- 은행 알림이 **메신저 안의 공식 계정 메시지**(태국·대만 LINE, 베트남 Zalo)로 오는 경우가 많다. 이때 패키지명은 메신저 것(`jp.naver.line.android`, `com.zing.zalo`)이므로, 레시피 "고르기 규칙"에 **알림 제목(공식 계정 이름)**을 반드시 함께 넣어야 한다. 아니면 개인 대화까지 모두 모인다.
- 링크 없는 문자가 정상 형식이 되었으므로, 레시피 거르기 단어에 "http"를 넣어 **링크 있는 문자는 버리는** 안전 규칙을 기본값으로 두는 것이 좋다(사기 문자 방지).

### Gaps
- 은행 공식 계정이 LINE·Zalo 안에서 보내는 알림의 실제 제목·본문 형식은 공개 자료에서 찾지 못했다(실제 기기에서 표본 수집 필요).

---

## 2. 중국 본토 — 은행 문자, 위챗·알리페이 수금 알림, 택배 취건마(取件码)

### Takeaway
중국은 **문자 레시피가 여전히 강한 유일한 큰 시장**이다: 은행 동장(动账) 문자(955xx 번호)와 택배 보관함·역참(驿站) 취건마 문자. 소상공인 수금은 **위챗페이 "微信支付收款…元"과 알리페이 "成功收款…元" 알림**을 읽는 방식이 "免签(면서명)"이라는 이름으로 오래전부터 널리 쓰인다. 다만 본토 폰은 구글 플레이가 없고, 화웨이 신형 폰(HarmonyOS NEXT)은 안드로이드 앱을 아예 못 돌린다.

### Cited Findings
**은행 문자 번호(보낸 번호)**
- 공상(ICBC) 95588, 건설(CCB) 95533, 농업(ABC) 95599, 중국은행(BOC) 95566, 초상(CMB) 95555, 교통 95559, 민생 95568, 우정저축 95580 — 이 번호들은 각 은행 공식 고객센터 번호로 목록화되어 있음 — [Extrabux](https://www.extrabux.com/chs/guide/8604438), [Maigoo](https://m.maigoo.com/goomai/9875.html). 문자 발송 번호로도 쓰인다는 것은 검색 요약 수준 → **가능성 높음(likely)**
- 중국 기업 문자는 본문 앞에 **【서명】**이 붙고, 보낸 번호는 106으로 시작하는 "하위 포트 번호"이며 뒷자리는 플랫폼이 서명에 따라 붙이는 확장 번호 — [알리윈 문자 FAQ](https://help.aliyun.com/zh/sms/user-guide/sms-signature-faq) (확인). 서명은 회사명·등록 상표명이어야 하도록 통신사가 관리를 강화 — [알리윈 서명 규격](https://help.aliyun.com/zh/sms/user-guide/signature-specifications-1)

**위챗페이·알리페이 수금 알림(소상공인 핵심)**
- 위챗(`com.tencent.mm`): 알림 제목 "微信支付", 본문 "微信支付收款0.01元(朋友到店)"; 여러 개가 묶이면 "[4条]微信支付: 微信支付收款1.01元(朋友到店)" — [cnblogs, 2019-03-12, 2019-10-03 갱신](https://www.cnblogs.com/ieinstein/p/10515283.html) (**오래된 정보**, 현재 문구 재확인 필요)
- 알리페이(`com.eg.android.AlipayGphone`): 제목 "支付宝通知", 본문 "支付宝成功收款1.00元。" — 같은 출처 (오래된 정보)
- 이 방식은 **금액만** 얻고 결제자 이름·주문번호는 못 얻음. 작성자는 위챗·알리페이 알림이 가끔 빠진다며, 은행 입금 문자가 몇 달 동안 빠짐이 없었다(대신 1분쯤 늦음)고 보고 — 같은 출처
- 위챗 설정 "收款到账语音提醒"(수금 음성 알림), "收款小账本"에서 점원(收款店员) 추가 가능 — [Toutiao](https://www.toutiao.com/zixun/7514996301264701503/), [太平洋电脑网](https://product.pconline.com.cn/itbk/10836.html) (가능성 높음; 2차 출처)
- 화웨이 공식 지원 페이지: 잠금 화면에서 알리페이 음성 수금 알림이 안 오면 백그라운드 정리·알림 권한 문제 — [Huawei 지원](https://consumer.huawei.com/cn/support/content/zh-cn00410681/)

**택배 취건마(取件码) 문자**
- 흔한 형식 "1-1-1111", 그 밖에 "D-123", "1-231", "111222"; 대부분 문자에 【取件】 키워드; 서비스는 菜鸟驿站·蜜罐·丰巢·阿里妈妈·兔喜; 11자리 숫자(전화번호)와 "运单尾号XXXX"(운송장 끝 4자리)는 제외해야 함 — [网易 163, 2025-04-16](https://www.163.com/dy/article/JT9KIQF505502J8M.html) (확인; 정규식 자체는 공개 안 됨)
- 2024-03-01 시행 《快递市场管理办法》: 수령인 동의 없이 택배를 보관함·역참에 넣지 못함(최고 3만 위안 벌금) — [중국 정부](https://www.gov.cn/zhengce/202401/content_6924448.htm), [澎湃](https://m.thepaper.cn/newsDetail_forward_26451456). 시행 뒤에도 문자 취건 안내는 흔함 — [新华网](https://www.news.cn/fortunepro/20240624/cef56ccaee8049748ec8b0d7275ce392/c.html)
- 취건마 자동 인식을 내세운 iOS 앱이 多多·菜鸟·兔喜·顺丰·中通·圆通·申通·韵达·京东 등의 문자 형식을 지원한다고 광고 — [App Store "取件码"](https://apps.apple.com/us/app/%E5%8F%96%E4%BB%B6%E7%A0%81-%E8%87%AA%E5%8A%A8%E8%AF%86%E5%88%AB%E7%9F%AD%E4%BF%A1-%E7%A0%81%E4%B8%8A%E5%8F%96%E5%BF%AB%E9%80%92/id6751340159?l=ru) (수요가 있다는 증거)

**패키지명(본토 앱은 구글 플레이에 없음 — Play에서 404 확인, 샤오미 스토어로 확인)**

| 앱 | 패키지명 | 확인 출처 |
|---|---|---|
| 위챗 | `com.tencent.mm` | [Play(국제판, 200)](https://play.google.com/store/apps/details?id=com.tencent.mm), [Mi](https://app.mi.com/details?id=com.tencent.mm) — 확인 |
| 알리페이 | `com.eg.android.AlipayGphone` | [Play(200)](https://play.google.com/store/apps/details?id=com.eg.android.AlipayGphone), [Mi](https://app.mi.com/details?id=com.eg.android.AlipayGphone) — 확인 |
| 초상은행 | `cmb.pb` | [Play(200)](https://play.google.com/store/apps/details?id=cmb.pb) — 확인 |
| 공상은행 | `com.icbc` | Play 404 / [Mi](https://app.mi.com/details?id=com.icbc) — 확인(Mi) |
| 건설은행 | `com.chinamworld.main` | Play 404 / [Mi](https://app.mi.com/details?id=com.chinamworld.main) — 확인(Mi) |
| 차이냐오(菜鸟) | `com.cainiao.wireless` | Play 404 / [Mi](https://app.mi.com/details?id=com.cainiao.wireless) — 확인(Mi) |
| 펑차오(丰巢) | `com.fcbox.hiveconsumer` | [Mi](https://app.mi.com/details?id=com.fcbox.hiveconsumer) — 확인(Mi) |
| 순펑(顺丰) | `com.sf.activity` | [Mi](https://app.mi.com/details?id=com.sf.activity) — 확인(Mi) |
| 메이퇀 외식 상가판 | `com.sankuai.meituan.meituanwaimaibusiness` | [Mi](https://app.mi.com/details?id=com.sankuai.meituan.meituanwaimaibusiness) — 확인(Mi) |
| 어러머 상가판 → 현재 "淘宝闪购商家版" | `me.ele.napos` | [Mi](https://app.mi.com/details?id=me.ele.napos) — 확인(Mi, 이름 바뀜) |
| 핀둬둬 상가판 | `com.xunmeng.merchant` | [Mi](https://app.mi.com/details?id=com.xunmeng.merchant) — 확인(Mi) |
| 첸뉴(타오바오 판매자) | `com.taobao.qianniu` | [Mi](https://app.mi.com/details?id=com.taobao.qianniu) — 확인(Mi) |
| 더우뎬(틱톡 판매자) | `com.ss.android.merchant` | [Mi](https://app.mi.com/details?id=com.ss.android.merchant) — 확인(Mi) |
| 서우첸바(收钱吧, 수금 도구) | `com.wosai.cashbar` | [Mi](https://app.mi.com/details?id=com.wosai.cashbar) — 확인(Mi) |
| 기업용 알림 앱(전달 대상) | WeCom `com.tencent.wework`, DingTalk `com.alibaba.android.rimet` | [Play](https://play.google.com/store/apps/details?id=com.tencent.wework), [Play](https://play.google.com/store/apps/details?id=com.alibaba.android.rimet) — 확인 |

**기기 환경**
- HarmonyOS NEXT(5.0부터)는 AOSP를 빼서 **안드로이드 APK를 설치할 수 없음**; 2024-10-22 정식 출시, 첫 기기 Mate 70 — [Wikiwand: HarmonyOS NEXT](https://www.wikiwand.com/en/articles/HarmonyOS_NEXT). 중국 점유율 18–19% 주장은 지후(知乎) 글에 인용된 숫자뿐이라 **약한 출처** — [知乎](https://www.zhihu.com/tardis/jm/art/2049055134802523412)

### Inferences
- **합성 예시(가짜)**: `【菜鸟驿站】您的包裹已到XX小区驿站，凭取件码 3-2-1234 取件，运单尾号5678。` → `parcel.v1 {carrier:"cainiao-station", pickupCode:"3-2-1234", trackingTail:"5678"}`. 형식 근거는 위 163 기사(1-1-1111 형식, 运单尾号 제외 규칙).
- **합성 예시(가짜)**: 위챗 알림 제목 `微信支付` / 본문 `微信支付收款25.00元(朋友到店)` → `transaction.v1 {institution:"wechatpay", direction:"in", amount:"25.00", currency:"CNY"}`. `[N条]` 접두어를 정규식에서 허용해야 함.
- 중국 문자 레시피는 **보낸 번호가 아니라 본문 첫머리의 【서명】으로 고르는 편이 안정적**이다(106 번호는 문자 플랫폼마다 달라짐). 레시피 "sms.from"에 더해 "sms.signature" 같은 고르기 칸이 필요해 보인다.
- 본토 배포는 구글 플레이가 아닌 제조사 스토어·APK 직접 배포가 되어야 한다. 화웨이 NEXT 기기는 대상이 아니라고 문서에 적어야 한다.

### Gaps
- 2025–2026년 현재 위챗·알리페이 수금 알림의 정확한 문구(예: "你已成功收款…" 같은 변형, 경영 수금码·商家收款 알림)는 1차 출처를 찾지 못했다. 2019년 문구만 확인.
- 은행별 동장 문자 본문 형식(예: 공상 "您尾号XXXX卡…收入…余额…")은 공식 예시를 찾지 못했다.
- 메이퇀·어러머·핀둬둬·더우뎬 판매자 앱의 새 주문 알림 문구는 확인 못 함.

---

## 3. 베트남 — 은행 앱 OTT 알림 + VietQR, MoMo

### Takeaway
베트남 소상공인은 **VietQR(은행 계좌 QR)로 받은 돈을 은행 앱 알림으로 확인**하는 것이 일상이고, 가짜 이체 화면 사기 때문에 "알림으로 확인"과 결제 스피커(soundbox)가 빠르게 퍼졌다. SMS는 비싸져서 줄었고, 은행 앱 푸시(일부 Zalo)가 주력이다. API 대안(SePay·Casso)이 있지만 유료·제3자 연결이 필요하다.

### Cited Findings
- 결제 음성 스피커: MBBank·Techcombank·MoMo·VNPay·9Pay 등이 제공, 2025년에 급증; 호찌민 식료품점 주인은 하루 수백 건을 확인해야 했고 **가짜 이체 성공 화면 사기**가 있었다고 말함 — [VnExpress International, 2025-04-19](https://e.vnexpress.net/news/tech/tech-news/audio-payment-alerts-help-small-businesses-go-cashless-with-confidence-4875806.html)
- Vietcombank는 50,000 VND 미만 거래의 SMS 알림을 중단하고 2024-01-01부터 SMS 요금 조정; 조회용 단축번호 6167 — [Báo Quốc tế](https://baoquocte.vn/vietcombank-dieu-chinh-phi-dich-vu-thong-bao-bien-dong-so-du-qua-tin-nhan-sms-253954.html), [chogia.vn](https://chogia.vn/dang-ky-sms-banking-vietcombank-17049/) (가능성 높음)
- MB Bank: 앱 안에서 "Nhận biến động số dư qua Mobile App" 선택 → 무료 앱 알림; SMS는 월 12,000đ라는 가이드 글 기준(현재 요금 미확인) — [CellphoneS](https://cellphones.com.vn/sforum/cach-bat-thong-bao-mb-bank), [VNBA](https://vnba.org.vn/vi/nhan-thong-bao-bien-dong-so-du-mien-phi-tren-app-mbbank-752.htm)
- Techcombank는 Zalo를 통한 잔액 변동 알림 서비스도 안내 — [Techcombank 공지(Zalo)](https://techcombank.com/thong-tin/thong-bao/thong-bao-dich-vu-tin-nhan-bien-dong-so-du-tai-khoan-thanh-toan-qua-zalo) (제목 기준, 가능성 높음)
- Vietcombank 알림 형식 표본으로 "Số dư TK VCB [계좌] +/-[금액] VND lúc [dd-mm-yyyy hh:mm:ss]. Số dư … Ref …" 모양이 Hugging Face 시험용 데이터셋에 있음 — [HF TanVang/test-dataset](https://huggingface.co/datasets/TanVang/test-dataset/viewer/default/train) (**미확인**: 가짜 이름·미래 날짜가 섞인 시험 자료)
- 알림 읽기 앱을 만들 때 "사람이 확인한 뒤 기록"을 두라는 베트남 개발자 글(위조·지연 알림 위험) — [Viblo](https://viblo.asia/p/ranh-gioi-notificationlistener-tren-android-doc-thong-bao-thanh-toan-nhung-khong-ghi-so-truoc-khi-ban-xac-nhan-OXLA0WYYJGr)
- **가짜 알림 앱이 실제로 공개되어 있음**: "MB Bank 잔액 변동 알림을 흉내 내는 iOS 앱" 저장소(★14, 2026-12-08 갱신) — [GitHub Aedotris/Fake-BDSD-MBBank](https://github.com/Aedotris/Fake-BDSD-MBBank)
- API 대안: SePay는 30개 넘는 은행과 연결해 이체를 자동 확인하고 웹훅을 보냄 — [SePay 개발 문서](https://developer.sepay.vn/vi/sepay-webhooks/tao-qr-va-form-thanh-toan); Casso는 입출금 시 웹훅, 실패 시 17번 재시도 — [Casso 개발 문서](https://developer.casso.vn/webhook/thiet-lap-webhook-thu-cong)
- 은행 앱 규제: Circular 77/2025/TT-NHNN(50/2024 개정)으로 2026-03-01부터 은행 앱은 루팅·탈옥·부트로더 해제 기기를 감지하면 막아야 함 — [Báo Nghệ An](https://baonghean.vn/en/tu-132026-chan-ung-dung-ngan-hang-tren-dien-thoai-root-jailbreak-va-mo-bootloader-10319799.html), [Gigazine](https://www.gigazine.net/gsc_news/en/20260114-vietnam-rooted-device-bank-app). 접근성(Accessibility) 권한을 쓰는 악성코드(GoldDigger, RedHook)가 베트남 은행 앱을 노림 — [The Register](https://www.theregister.com/2023/10/06/golddigger_android_trojan_vietnam_attacks/), [Cyble](https://cyble.com/blog/redhook-new-android-banking-targeting-in-vietnam/)

**패키지명(모두 Play에서 확인, 2026-12-19)**

| 앱 | 패키지명 |
|---|---|
| VCB Digibank(Vietcombank) | [`com.VCB`](https://play.google.com/store/apps/details?id=com.VCB) |
| VietinBank iPay | [`com.vietinbank.ipay`](https://play.google.com/store/apps/details?id=com.vietinbank.ipay) |
| BIDV SmartBanking | [`com.vnpay.bidv`](https://play.google.com/store/apps/details?id=com.vnpay.bidv) |
| Techcombank Mobile | [`vn.com.techcombank.bb.app`](https://play.google.com/store/apps/details?id=vn.com.techcombank.bb.app) |
| MB Bank | [`com.mbmobile`](https://play.google.com/store/apps/details?id=com.mbmobile) |
| ACB ONE | [`mobile.acb.com.vn`](https://play.google.com/store/apps/details?id=mobile.acb.com.vn) |
| TPBank Mobile | [`com.tpb.mb.gprsandroid`](https://play.google.com/store/apps/details?id=com.tpb.mb.gprsandroid) |
| MoMo | [`com.mservice.momotransfer`](https://play.google.com/store/apps/details?id=com.mservice.momotransfer) |
| Zalopay / ZaloPay Merchant | [`vn.com.vng.zalopay`](https://play.google.com/store/apps/details?id=vn.com.vng.zalopay), [`vn.com.vng.zalopay.mep.merchant`](https://play.google.com/store/apps/details?id=vn.com.vng.zalopay.mep.merchant) |
| VNPAY App / VNPAY Merchant | [`vnpay.smartacccount`](https://play.google.com/store/apps/details?id=vnpay.smartacccount), [`com.vnpay.merchant`](https://play.google.com/store/apps/details?id=com.vnpay.merchant) |
| Viettel Money | [`com.bplus.vtpay`](https://play.google.com/store/apps/details?id=com.bplus.vtpay) |
| Zalo(은행 OA 알림 통로) | [`com.zing.zalo`](https://play.google.com/store/apps/details?id=com.zing.zalo) |
| ShopeeFood 식당 파트너 / Shopee Partner VN | [`com.sea.foody.nowmerchant`](https://play.google.com/store/apps/details?id=com.sea.foody.nowmerchant), [`com.shopeepay.merchant.vn`](https://play.google.com/store/apps/details?id=com.shopeepay.merchant.vn) |
| GHN / GHTK / Viettel Post / SPX VN | [`vn.ghn.app.giaohangnhanh`](https://play.google.com/store/apps/details?id=vn.ghn.app.giaohangnhanh), [`vn.giaohangtietkiem.ghtk_pro`](https://play.google.com/store/apps/details?id=vn.giaohangtietkiem.ghtk_pro), [`com.viettel.ViettelPost`](https://play.google.com/store/apps/details?id=com.viettel.ViettelPost), [`com.shopee.spx.vn.express`](https://play.google.com/store/apps/details?id=com.shopee.spx.vn.express) |

### Inferences
- **합성 예시(가짜, 형식 미확인)**: `Số dư TK VCB 00xxxxx789 +500,000 VND lúc 19-12-2026 10:15:00. Số dư 1,234,567 VND. Ref MBVCB.123456789.ABC.Chuyen tien` → `transaction.v1 {institution:"vcb", direction:"in", amount:"500000", currency:"VND", balance:"1234567", accountMask:"00xxxxx789"}`. VND는 소수점이 없고 "," 가 천 단위 — 금액 해석 규칙을 나라별로 두어야 함.
- VietQR 이체 메모(ND/nội dung)에 주문번호를 넣게 하는 것이 베트남 관례(SePay·Casso도 같은 방식)이므로, `transaction.v1`의 `extra.memo`(이체 내용)를 꼭 뽑아야 주문과 맞출 수 있다.
- 가짜 알림 앱이 공개되어 있으므로, 서버 쪽 문서에 "알림만 믿고 물건을 내주지 말 것 — 패키지명이 진짜 은행 앱인지 확인"을 적어야 한다(우리 앱은 패키지명을 함께 보내므로 다른 앱이 만든 가짜 알림은 걸러낼 수 있다).

### Gaps
- 베트남 은행 SMS의 브랜드명(보낸 이름, 예 "Vietcombank", "MBBANK")과 앱 푸시의 실제 제목·본문 형식은 1차 출처로 확인 못 함.
- MoMo 받은 돈 알림 문구, Zalo OA 은행 알림 형식 미확인.

---

## 4. 인도네시아 — QRIS 가맹점 알림이 핵심

### Takeaway
QRIS 가맹점이 4,486만(2026년 6월, 96.68%가 영세·중소)이고, 중앙은행(BI)이 직접 "**화면 캡처를 믿지 말고 시스템 알림을 기다려라**"고 안내한다. 따라서 "QRIS로 받은 돈" 레시피(GoPay Merchant·DANA·ShopeePay Partner·은행 가맹점 앱)가 가장 가치가 높다. 은행 SMS는 유료이고 줄어드는 중(BCA 종료), 은행 앱 푸시가 주력.

### Cited Findings
- BI(2026-11-11 게시): 화면의 이체 증빙은 "그림일 뿐"이고 AI로도 편집 가능; 가맹점은 QRIS 앱 알림을 켜고 알림이 온 뒤 물건을 내줄 것; 붐비는 가게는 soundbox; 알림이 없으면 계좌 내역(mutasi) 확인. QRIS 가맹점 4,486만(2026-06), 96.68% UMKM — [Bank Indonesia](https://www.bi.go.id/id/publikasi/ruang-media/cerita-bi/Pages/cara-memastikan-pembayaran-qris-benar-benar-masuk.aspx) (확인)
- 가짜 QRIS 스티커를 덧붙이는 사기(반둥 상인들이 계좌를 보고서야 알아챔) — [Katadata](https://katadata.co.id/amp/digital/fintech/68efdcb9e8f66/viral-pedagang-di-bandung-jadi-korban-penipuan-qris-palsu-ini-ciri-cirinya/); GoPay "Spiker"(스피커)로 가짜 증빙 적발 사례 — [CNBC Indonesia, 2025-07-29](https://www.cnbcindonesia.com/tech/20250729151855-37-653243/pakai-gopay-spiker-bukti-transaksi-qris-palsu-dijamin-terdeteksi)
- SMS 뱅킹 단축번호(2023-05 기준): Mandiri 3355→**83355**, BCA 69888→**89888**, BRI 3300(변경 전), BNI 3346(변경 전). 근거는 Permenkominfo 5/2021 제139조, 금융 비콘텐츠 SMS 접속 코드 "8ABCD" 형식 — [Fortune IDN, 2023-05-02](https://www.fortuneidn.com/finance/patuhi-aturan-kominfo-sejumlah-bank-perbarui-nomor-sms-banking-00-ccw2k-b4g4gb) (확인; BRI·BNI 현재 번호는 미확인)
- BRImo SMS 알림은 건당 Rp750, 앱 알림은 무료 — [Mojok](https://mojok.co/terminal/sms-brimo-meresahkan-bikin-nasabah-boncos/amp/) (가능성 높음); Mandiri SMS는 프리미엄 SMS 요금, 입출금 알림 포함 — [Bank Mandiri](https://bankmandiri.co.id/web/guest/mandiri-sms)
- Tokopedia 판매자 도구는 TikTok Shop과 통합된 "Tokopedia & TikTok Shop Seller Center"로 2025-06-11 출시; 기존 Tokopedia Seller Center 기능은 점차 제거 — [Tokopedia 블로그](https://www.tokopedia.com/blog/tokopedia-tiktok-shop-seller-center-resmi-diluncurkan/), [Bisnis.com](https://teknologi.bisnis.com/read/20250612/266/1884602/migrasi-ke-seller-center-manajemen-sarankan-penjual-ke-tokopedia-care-tower). 옛 판매자 앱 `com.tokopedia.sellerapp`은 Play에서 404(2026-12-19, gl=ID) — 직접 확인
- 상용 "Notification Listener" 앱(인도네시아 충전 업체)이 거래 해석용으로 알림을 읽는다고 밝힘 — [AppGoblin](https://appgoblin.info/apps/com.notiflistener.app); 계좌 내역 조회형 서비스 cekmutasi(GoPay·OVO 등) PHP 라이브러리 — [ecosyste.ms](https://awesome.ecosyste.ms/projects/github.com%2Ftrijayadigital%2Fcekmutasi-codeigniter)

**패키지명(Play 확인, 2026-12-19)**

| 분류 | 앱 → 패키지명 |
|---|---|
| QRIS 가맹점 | GoPay Merchant [`com.gojek.gopaymerchant`](https://play.google.com/store/apps/details?id=com.gojek.gopaymerchant) · DANA Kasir [`id.dana.kasir`](https://play.google.com/store/apps/details?id=id.dana.kasir) · Shopee Partner — QRIS & Food [`com.shopeepay.merchant.id`](https://play.google.com/store/apps/details?id=com.shopeepay.merchant.id) · Livin' Merchant [`id.bmri.livinmerchant`](https://play.google.com/store/apps/details?id=id.bmri.livinmerchant) · BRImerchant [`id.co.bri.merchant`](https://play.google.com/store/apps/details?id=id.co.bri.merchant) |
| 전자지갑 | DANA [`id.dana`](https://play.google.com/store/apps/details?id=id.dana) · OVO [`ovo.id`](https://play.google.com/store/apps/details?id=ovo.id) · GoPay [`com.gojek.gopay`](https://play.google.com/store/apps/details?id=com.gojek.gopay) · ShopeePay [`com.shopeepay.id`](https://play.google.com/store/apps/details?id=com.shopeepay.id) |
| 은행 | BCA mobile [`com.bca`](https://play.google.com/store/apps/details?id=com.bca) · myBCA [`com.bca.mybca.omni.android`](https://play.google.com/store/apps/details?id=com.bca.mybca.omni.android) · Livin' by Mandiri [`id.bmri.livin`](https://play.google.com/store/apps/details?id=id.bmri.livin) · BRImo [`id.co.bri.brimo`](https://play.google.com/store/apps/details?id=id.co.bri.brimo) · wondr by BNI [`id.bni.wondr`](https://play.google.com/store/apps/details?id=id.bni.wondr) · SeaBank [`id.co.bankbkemobile.digitalbank`](https://play.google.com/store/apps/details?id=id.co.bankbkemobile.digitalbank) · Bank Jago [`com.jago.digitalBanking`](https://play.google.com/store/apps/details?id=com.jago.digitalBanking) |
| 음식 가맹점 | GoFood Merchant(옛 GoBiz) [`com.gojek.resto`](https://play.google.com/store/apps/details?id=com.gojek.resto) · GrabMerchant [`com.grab.merchant`](https://play.google.com/store/apps/details?id=com.grab.merchant) |
| 판매자 | TikTok Shop Seller Center [`com.tiktokshop.seller`](https://play.google.com/store/apps/details?id=com.tiktokshop.seller) · Shopee Seller Center [`com.shopee.shopeeseller`](https://play.google.com/store/apps/details?id=com.shopee.shopeeseller) · Lazada Seller Center [`com.sc.lazada`](https://play.google.com/store/apps/details?id=com.sc.lazada) |
| 택배 | My JNE [`com.indivara.jneone`](https://play.google.com/store/apps/details?id=com.indivara.jneone) · J&T Express Indonesia [`com.msd.JTClient`](https://play.google.com/store/apps/details?id=com.msd.JTClient) · SiCepat [`com.sicepat.consumer`](https://play.google.com/store/apps/details?id=com.sicepat.consumer) |

### Inferences
- 인도네시아 1순위 레시피는 "QRIS 받은 돈(가맹점)": 여러 가맹점 앱을 하나의 레시피 묶음으로 두고 결과는 `transaction.v1 {direction:"in", currency:"IDR"}`. IDR은 "Rp10.000"처럼 **"."이 천 단위** — 금액 규칙 주의.
- SMS 레시피는 "8xxxx" 형식 단축번호(예: 89888, 83355)로 고르면 됨. 단 BCA처럼 SMS가 사라지는 추세라 2순위.
- 소상공인에게 BI 안내("알림을 기다려라")를 그대로 인용할 수 있어, 앱 소개 문구로 쓰기 좋다.

### Gaps
- GoPay Merchant·DANA·ShopeePay·은행 앱의 "받은 돈" 알림 실제 문구(예: "Pembayaran QRIS Rp… diterima")는 1차 출처를 찾지 못했다.
- BRI·BNI의 현재 SMS 뱅킹 번호(8ABCD로 바뀌었는지) 미확인. 택배사(JNE·J&T·SiCepat) SMS 형식 미확인.

---

## 5. 필리핀 — GCash·Maya 알림, 은행 문자는 "BDO" 같은 이름

### Takeaway
GCash가 거래 SMS를 앱 Inbox·푸시로 옮겼기 때문에 **GCash·Maya 앱 알림 레시피**가 핵심이다. GCash를 흉내 낸 가짜 "입금" 문자(스푸핑)가 많아 **SMS보다 앱 알림(패키지명으로 출처 확인)**이 더 믿을 만하다.

### Cited Findings
- GCash: 거래 확인 메시지를 앱 Inbox로 옮기고 SMS·이메일 링크 제거 — [GMA News](https://www.gmanetwork.com/news/money/companies/846641/gcash-moves-transaction-messages-to-app-inbox-removes-links-in-sms-emails/story), [Manila Bulletin, 2022-09-06](https://mb.com.ph/2022/09/06/gcash-goodbye-text-hello-app-inbox/); 참조번호는 "Ref. No." 또는 "GCash Ref. No.", InstaPay 화면은 "InstaPay Ref No." — [TechPilipinas](https://techpilipinas.com/gcash-reference-number/)
- GCash 공식 도움말에 SMS로 남는 거래와 Inbox·푸시로 가는 거래의 표가 있음(예: Cash In은 SMS) — [GCash Help](https://help.gcash.com/hc/en-us/articles/10040298426137-Shift-of-SMS-messages-to-GCash-App-Inbox) (페이지가 자동 접속을 막아 403 — 검색 요약 기준, 가능성 높음)
- "You have received P237.60 GCash from …"(새 잔액·Ref no. 포함) 모양의 표본이 데이터셋·사기 교육 페이지에 있음 — [HF dataset](https://huggingface.co/datasets/Henit007/karannnn/viewer/default/train), [spot-the-scam](https://balikbayan.pages.dev/tools/spot-the-scam) (**미확인**, 예시용)
- GCash 사칭 스푸핑 문자 경고 — [ABS-CBN, 2024-12-11](https://www.abs-cbn.com/news/business/2024/12/11/gcash-warns-public-vs-spoofing-scams-1316); 가짜 "받았다" 문자로 유인한 사례 — [8List](https://www.8list.ph/?p=176253)
- BDO 공식 SMS 보낸 이름: "BDO"(안내·알림·거래 확인), "BDO Alert"(사기 경고) — [BDO 공식 발신자 목록](https://www.bdo.com.ph/personal/digitalbanking/official-sms-senders) (검색 요약 기준, 페이지 직접 열기는 시간 초과 → 가능성 높음)
- BPI: 앱 설정에서 거래 종류별 푸시·이메일 알림 선택 — [BPI](https://www.bpi.com.ph/personal/bank/digital-banking/online/account-settings); 신용카드 알림은 SMS — [BPI 약관](https://www.bpi.com.ph/personal/cards/credit-cards/bpi-alerts-for-online-transactions-terms-and-conditions)
- BSP Memorandum M-2022-015: SMS·이메일 링크 제거 권고; RCBC·PNB·Metrobank 등이 따름 — [Interaksyon](https://interaksyon.philstar.com/trends-spotlights/2022/07/21/222753/dapat-walang-clickable-link-bsp-urges-banks-financial-institutions-amid-scam-reports/), [Metrobank](https://metrobank.com.ph/fraud-alert)

**패키지명(Play 확인, 2026-12-19)**

| 분류 | 앱 → 패키지명 |
|---|---|
| 전자지갑 | GCash [`com.globe.gcash.android`](https://play.google.com/store/apps/details?id=com.globe.gcash.android) · GCash PocketPay(가맹점 탭 결제) [`com.gcash.business.pocketpay`](https://play.google.com/store/apps/details?id=com.gcash.business.pocketpay) · Maya [`com.paymaya`](https://play.google.com/store/apps/details?id=com.paymaya) · Maya Business [`ph.maya.business.android`](https://play.google.com/store/apps/details?id=ph.maya.business.android) · Shopee Partner App [`com.shopeepay.merchant.ph`](https://play.google.com/store/apps/details?id=com.shopeepay.merchant.ph) |
| 은행 | BDO Online [`ph.com.bdo.retail`](https://play.google.com/store/apps/details?id=ph.com.bdo.retail) · BDO Pay [`ph.com.bdo.pay`](https://play.google.com/store/apps/details?id=ph.com.bdo.pay) · BPI [`com.bpi.ng.app`](https://play.google.com/store/apps/details?id=com.bpi.ng.app) · UnionBank Online [`com.unionbankph.online`](https://play.google.com/store/apps/details?id=com.unionbankph.online) · LANDBANK [`com.landbank.mobilebanking`](https://play.google.com/store/apps/details?id=com.landbank.mobilebanking) · GoTyme [`ph.com.gotyme`](https://play.google.com/store/apps/details?id=ph.com.gotyme) · MariBank PH(SeaBank) [`ph.seabank.seabank`](https://play.google.com/store/apps/details?id=ph.seabank.seabank) |
| 판매자·음식 | Shopee Seller Center `com.shopee.shopeeseller` · Lazada Seller Center `com.sc.lazada` · TikTok Shop Seller Center `com.tiktokshop.seller` · GrabMerchant `com.grab.merchant` · foodpanda partner [`com.deliveryhero.pandaportal`](https://play.google.com/store/apps/details?id=com.deliveryhero.pandaportal) |
| 택배 | LBC Express [`com.lbcexpress.lbcapp`](https://play.google.com/store/apps/details?id=com.lbcexpress.lbcapp) · J&T Express PH [`com.jtexpress.PhClient`](https://play.google.com/store/apps/details?id=com.jtexpress.PhClient) · Ninja Biz [`co.ninjavan.dash_mobile`](https://play.google.com/store/apps/details?id=co.ninjavan.dash_mobile) |

### Inferences
- **합성 예시(가짜, 형식 미확인)**: `You have received PHP 150.00 of GCash from JU** DE**. Your new balance is PHP 1,234.56. Ref. No. 0000000000000.` → `transaction.v1 {institution:"gcash", direction:"in", amount:"150.00", currency:"PHP", counterparty:"JU** DE**", balance:"1234.56"}`. "PHP" 외에 "P"·"₱" 표기도 허용해야 함.
- 필리핀은 가짜 GCash 문자가 흔하므로 GCash 레시피는 **push 출처(`com.globe.gcash.android`)만 기본으로 켜고**, SMS는 끔으로 두는 것이 안전하다.

### Gaps
- GCash·Maya 앱 푸시의 정확한 현재 문구 미확인. LBC·J&T·Ninja Van SMS 보낸 이름·형식 미확인. BDO 입금 알림이 SMS로 오는지 앱 푸시로만 오는지 미확인.

---

## 6. 태국 — 은행 앱·LINE 공식 계정 알림, PromptPay

### Takeaway
태국 소상공인은 PromptPay QR로 받고 **K PLUS·SCB EASY 등 은행 앱 푸시, 또는 LINE 공식 계정(LINE KBank Live, SCB Connect) 무료 알림**으로 확인한다. SMS 알림은 유료다. 많은 가게가 쓰던 **LINE Notify가 2025-03-31에 끝나서** "알림을 다른 곳으로 전달"하는 수요가 생겼다. 은행 앱이 접근성(Accessibility) 권한 앱을 감지하면 막으므로, 우리 앱은 접근성 권한을 쓰면 안 된다.

### Cited Findings
- LINE Notify 종료 2025-03-31, 2025-04-01부터 모든 기능 중지, 후속은 Messaging API(공식 계정, 무료 발송 한도 있음) — [LINE Developers](https://developers.line.biz/en/news/tags/end-of-life), [Impress Watch](https://internet.watch.impress.co.jp/docs/yajiuma/1629950.html) (확인)
- LINE KBank Live: LINE으로 입출금·의심 거래 알림, 금융 거래 알림 무료 — [KBank](https://www.kasikornbank.com/th/personal/services/kbanklive-line/pages/index.aspx) (검색 요약 기준; 페이지 본문이 스크립트라 직접 읽기 실패 → 가능성 높음). SCB Connect: SCB의 LINE 공식 계정, 입출금 알림 무료, SCB EASY 없어도 됨 — [SCB FAQ](https://www.scb.co.th/th/personal-banking/digital-banking/scb-connect/faq)
- KBank SMS 알림 요금: 연 199바트/계좌(LINE BK 지원 페이지) — [LINE BK](https://support.linebk.com/en/promotion/pages/sms.aspx); KBank 자체 SMS 알림 페이지는 월 요금 체계를 적고 있다는 검색 요약이 있어 **출처 간 요금 정보가 엇갈림** — [KBank SMS Alert](https://www.kasikornbank.com/th/personal/Digital-banking/sms/Pages/sms-alert.aspx)
- Bangkok Bank SMS Account Alert: PromptPay 번호로 돈이 들어올 때마다 알림, 계좌번호는 끝 4자리만, 하루 끝 요약 — [Bangkok Bank](https://www.bangkokbank.com/th-TH/Personal/Digital-Banking/SMS-Services/SMS-Account-Alert) (검색 요약 기준, 가능성 높음)
- 태국은행협회(TBA): 악성 앱으로 약 5억 바트 피해, 은행은 악성 접근성 서비스를 감지하면 경고하거나 앱 사용을 막음 — [Nation Thailand](https://www.nationthailand.com/thailand/40024972); Bangkok Bank·Krungsri는 접근성 서비스 감지 안내 페이지 운영 — [Bangkok Bank](https://www.bangkokbank.com/en/personal/grow-club/warning-sms), [Krungsri](https://www.krungsri.com/en/personal/digital-banking/krungsri-app/knowledge/accessibility-service); Wise도 BoT 요구를 이유로 접근성 앱 감지 시 차단 — [Wise](https://wise.com/help/articles/2VY1UipwbdHKjqRdXzq2t6/the-wise-app-does-not-work-due-to-an-accessibility-setting-what-can-i-do)

**패키지명(Play 확인, 2026-12-19)**

| 분류 | 앱 → 패키지명 |
|---|---|
| 은행(개인) | K PLUS [`com.kasikorn.retail.mbanking.wap`](https://play.google.com/store/apps/details?id=com.kasikorn.retail.mbanking.wap) · SCB EASY [`com.scb.phone`](https://play.google.com/store/apps/details?id=com.scb.phone) · Krungthai NEXT [`ktbcs.netbank`](https://play.google.com/store/apps/details?id=ktbcs.netbank) · Bangkok Bank [`com.bbl.mobilebanking`](https://play.google.com/store/apps/details?id=com.bbl.mobilebanking) · krungsri [`com.krungsri.kma`](https://play.google.com/store/apps/details?id=com.krungsri.kma) · เป๋าตัง Paotang [`com.ktb.customer.qr`](https://play.google.com/store/apps/details?id=com.ktb.customer.qr) |
| 가맹점(받는 쪽) | K SHOP [`com.kasikornbank.kpaymerchant`](https://play.google.com/store/apps/details?id=com.kasikornbank.kpaymerchant) · แม่มณี Mae Manee(SCB) [`com.scb.merc`](https://play.google.com/store/apps/details?id=com.scb.merc) · ถุงเงิน(Krungthai) [`com.ktb.merchant.tungngern`](https://play.google.com/store/apps/details?id=com.ktb.merchant.tungngern) · K BIZ [`com.kasikornbank.kbiz`](https://play.google.com/store/apps/details?id=com.kasikornbank.kbiz) · SCB Business Anywhere [`com.scb.corporate`](https://play.google.com/store/apps/details?id=com.scb.corporate) |
| 지갑 | TrueMoney [`th.co.truemoney.wallet`](https://play.google.com/store/apps/details?id=th.co.truemoney.wallet) |
| 메신저(은행 OA 통로) | LINE [`jp.naver.line.android`](https://play.google.com/store/apps/details?id=jp.naver.line.android) |
| 음식·판매자 | Wongnai Merchant App(LINE MAN) [`com.wongnai.rms`](https://play.google.com/store/apps/details?id=com.wongnai.rms) · GrabMerchant · Shopee Seller Center · Lazada Seller Center |
| 택배 | Flash Express [`com.flashexpress.express`](https://play.google.com/store/apps/details?id=com.flashexpress.express) · KEX(옛 Kerry) [`kerry.express.th.mobile.tracking`](https://play.google.com/store/apps/details?id=kerry.express.th.mobile.tracking) · Thailand Post [`th.co.thailandpost.superapp`](https://play.google.com/store/apps/details?id=th.co.thailandpost.superapp) |

### Inferences
- "LINE Notify 대체"는 태국(그리고 대만·일본)에서 바로 알아듣는 홍보 문구다: "은행 알림을 LINE Notify 대신 내 서버·텔레그램·디스코드로".
- LINE 안의 은행 OA 알림 레시피는 `push.app = jp.naver.line.android` + `title = "KBank Live"`/`"SCB Connect"` 같은 제목 조건이 필수(제목 문자열은 미확인).
- 태국 은행 앱의 접근성 감지 때문에 **우리 앱은 NotificationListener만 쓰고 AccessibilityService는 절대 쓰지 않는다**는 원칙을 설계에 박아 둘 것(그렇지 않으면 이용자의 은행 앱이 막힐 수 있음).

### Gaps
- 태국 은행 SMS 보낸 이름(예 "KBank", "SCB")과 앱 푸시 문구 미확인. 태국 "입금 영수증(슬립) 확인 API"(SlipOK 등)는 이번에 조사하지 못했다. Krungthai Connext(LINE) 존재·요금 미확인.

---

## 7. 말레이시아 — DuitNow QR 가맹점 앱, SMS는 "RM0" 머리말

### Takeaway
말레이시아는 BNM 지시로 SMS OTP에서 앱 인증으로 옮겼고, 수금은 **DuitNow QR(Maybank QRPayBiz, Boost Biz, TNG eWallet)** 앱 알림이 중심이다. 상업 SMS 본문 앞에 "RM0"이 붙는 관행이 있어 문자 해석 규칙에서 떼어내야 한다(2차 출처).

### Cited Findings
- BNM(2022-09): 금융사에 SMS OTP에서 다른 인증으로 옮길 것, 고객 한 명당 인증 기기 하나로 제한 — [SoyaCincau](https://soyacincau.com/2022/09/26/bnm-says-no-to-sms-otp-heres-what-else-they-instructed-financial-institutions-to-safeguard-against-scams/), [RinggitPlus](https://ringgitplus.com/en/blog/personal-finance-news/bnm-announces-five-additional-safeguards-against-financial-scams-including-migrating-from-sms-otp.html); Maybank는 2023년 중반까지 Secure2u로 완전 이전 — [Lowyat](https://www.lowyat.net/2022/285679/maybank-fully-migrate-to-secure2u-june-2023/) (오래된 정보)
- 말레이시아 통신사는 SMS 본문 앞에 "RM0.00 ", "RM0.0 ", "RM0 " 머리말이 없으면 직접 붙임 — [Telnyx](https://support.telnyx.com/en/articles/6675110-malaysia-sms-guidelines); MCMC 권고 형식 "RM0 [brand] [message]", INFO·SMS 같은 일반 발신자 금지 — [Vonage](https://api.support.vonage.com/hc/en-us/articles/204017243-Malaysia-SMS-Features-and-Restrictions) (2차 출처, 문구가 서로 조금 다름 → 가능성 높음)
- 2024-09-01부터 MCMC가 SMS 안의 모든 URL을 차단한다는 업체 안내 — [Sent.dm](https://sent.dm/es/resources/sms-compliance/my-sms-guidance) (2차, 가능성 높음)
- DuitNow QR 실시간 알림 데모(Razer) 공개 저장소 ★45 — [GitHub natsu90/duitnowqr-razer](https://github.com/natsu90/duitnowqr-razer)

**패키지명(Play 확인, 2026-12-19)**: MAE by Maybank2u [`com.maybank2u.life`](https://play.google.com/store/apps/details?id=com.maybank2u.life) · Maybank QRPayBiz [`com.maybank.quickmerchant`](https://play.google.com/store/apps/details?id=com.maybank.quickmerchant) · CIMB OCTO MY [`com.cimb.cimbocto`](https://play.google.com/store/apps/details?id=com.cimb.cimbocto) · MyPB by Public Bank [`com.pbb.mypb`](https://play.google.com/store/apps/details?id=com.pbb.mypb) · RHB Mobile Banking [`com.rhbgroup.rhbmobilebanking`](https://play.google.com/store/apps/details?id=com.rhbgroup.rhbmobilebanking) · Touch 'n Go eWallet [`my.com.tngdigital.ewallet`](https://play.google.com/store/apps/details?id=my.com.tngdigital.ewallet) · Boost [`my.com.myboost`](https://play.google.com/store/apps/details?id=my.com.myboost) · Boost Biz [`com.myboost.merchantapp`](https://play.google.com/store/apps/details?id=com.myboost.merchantapp) · Grab [`com.grabtaxi.passenger`](https://play.google.com/store/apps/details?id=com.grabtaxi.passenger) · Pos Malaysia [`my.com.pos.posmobile.posmobileapps`](https://play.google.com/store/apps/details?id=my.com.pos.posmobile.posmobileapps) · J&T Malaysia [`com.jtexpress.MyClient`](https://play.google.com/store/apps/details?id=com.jtexpress.MyClient) · GDEX [`com.gdexpress.customerapp`](https://play.google.com/store/apps/details?id=com.gdexpress.customerapp)

### Inferences
- SMS 해석 규칙의 공통 앞처리로 "본문 앞 `RM0(.00)?` 제거"를 두면 말레이시아 문자 레시피가 단순해진다.
- TNG eWallet 가맹점 전용 앱은 Play에서 찾지 못했다(`my.com.tngdigital.merchant`·`com.tngdigital.merchant` 모두 404). 가맹점은 일반 TNG 앱이나 은행 QR 앱 알림을 쓸 가능성이 높다(짐작).

### Gaps
- MAE·QRPayBiz·TNG 받은 돈 알림 문구, 은행 SMS 보낸 이름 미확인. MCMC 1차 문서 미확인.

---

## 8. 싱가포르 — 은행 푸시가 기본, 문자 보낸 이름은 등록제(SSIR)

### Takeaway
싱가포르는 은행이 **푸시·이메일을 기본 알림**으로 쓰고, 문자 보낸 이름은 정부 등록제(SSIR)라 사칭이 어렵다. 소상공인 PayNow 수금 확인은 은행 앱 푸시 레시피가 중심.

### Cited Findings
- SSIR: 2023-01-31부터 등록 안 된 영문 발신자 문자는 "Likely-SCAM" 표시, 약 6개월 뒤에는 차단; 2023-01 기준 1,200여 기관·2,600여 발신자 등록 — [IMDA 보도자료](https://imda.gov.sg/Content-and-News/Press-Releases-and-Speeches/Press-Releases/2023/Enhanced-measures-against-scam-SMS), [SGNIC 공지](https://www.sgnic.sg/announcements/archive/announcement-details/2023/04/10/sender-ids-not-registered-with-the-ssir-will-be-blocked-after-six-months-transition-period-from-31-january-2023) (확인)
- DBS: "받은 이체(Transfers you receive)" 알림, 문턱 금액 직접 설정, 푸시·이메일 기본 — [DBS](https://www.dbs.com.sg/personal/deposits/bank-with-ease/dbs-push-notifications) (확인; PayNow 받음은 별도 항목으로 나열되지 않음)
- MAS·ABS(2024-07-09): 디지털 토큰 이용자의 로그인 OTP 단계적 폐지; DBS는 2024-07-29부터 — [MAS](https://www.mas.gov.sg/news/media-releases/2024/banks-in-singapore-to-strengthen-resilience-against-phishing-scams), [DBS](https://www.dbs.com.sg/personal/support/general-digibank-security-login-authentication.html)

**패키지명(Play 확인)**: DBS digibank [`com.dbs.sg.dbsmbanking`](https://play.google.com/store/apps/details?id=com.dbs.sg.dbsmbanking) · POSB digibank [`com.dbs.sg.posbmbanking`](https://play.google.com/store/apps/details?id=com.dbs.sg.posbmbanking) · DBS PayLah! [`com.dbs.dbspaylah`](https://play.google.com/store/apps/details?id=com.dbs.dbspaylah) · OCBC Singapore [`com.ocbc.mobile`](https://play.google.com/store/apps/details?id=com.ocbc.mobile) · UOB TMRW [`com.uob.mighty.app`](https://play.google.com/store/apps/details?id=com.uob.mighty.app) · Singpass [`sg.ndi.sp`](https://play.google.com/store/apps/details?id=sg.ndi.sp)(본인 인증 — 읽지 말 것) · Ninja Driver/Biz(Ninja Van) [`co.ninjavan.dash_mobile`](https://play.google.com/store/apps/details?id=co.ninjavan.dash_mobile)

### Inferences
- 싱가포르 SMS는 등록된 영문 발신자만 오므로 "보낸 이름 = 은행 이름" 고르기가 다른 나라보다 믿을 만하다. 하지만 은행 알림 기본값이 푸시라 레시피 1순위는 앱 푸시.
- Singpass 같은 본인 인증 앱 알림은 레시피 목록에서 막아 두는 "금지 패키지" 목록이 필요하다(짐작, 안전 설계).

### Gaps
- DBS·OCBC·UOB 푸시의 실제 문구("You have received SGD … via PayNow" 류) 미확인. SingPost 앱 패키지 미확인.

---

## 9. 홍콩 — FPS(轉數快) 은행 푸시, PayMe, "#" 등록 문자

### Takeaway
홍콩은 2023-12부터 **"#"으로 시작하는 등록 발신자 문자 제도**가 있고, 은행은 2024-01-28부터 "#" 발신자를 쓴다. 따라서 문자 레시피는 "보낸 이름이 #으로 시작" 조건으로 사칭을 크게 줄일 수 있다. 수금은 FPS 은행 푸시와 PayMe for Business 알림이 중심.

### Cited Findings
- SMS Sender Registration Scheme: 2023-12-28 통신 업계부터 시작, 등록 발신자는 "#" 접두어 사용, 등록 안 된 "#" 발신자 문자는 통신망이 차단 — [香港政府 新聞公報](https://www.info.gov.hk/gia/general/202312/20/P2023122000391.htm) (확인)
- HKMA: 28개 은행(AI)이 등록, 2024-01-28부터 "#" 발신자 사용; DBS HK 예: `#DBSHK`, `#DBS-HK`, `#DBS.HK`, `#DBS_HK` — [HKMA 회람](https://www.hkma.gov.hk/media/chi/doc/key-information/guidelines-and-circular/2024/20240122c1.pdf), [DBS HK](https://www.dbs.com/hongkong/en/security_alert.page); OFCA 2024-04 공지 부록에 업종별 등록 목록 — [OFCA/政府](https://www.info.gov.hk/gia/general/202404/25/P2024042500605.htm)
- 은행 FPS 입금 알림 예: OCBC HK 기업 앱의 FPS 입금 즉시 알림 — [OCBC HK PDF](https://www.ocbc.com.hk/iwov-resources/hk/ocbc/business/pdf/FPS_Inward_Credit_Notification_CN.pdf); PayMe for Business 수수료 앱 1.2%·API/POS 1.5%(마케팅 블로그) — [Aspire](https://aspireapp.com/zh-hk/blog/whatsapp-receive-payment-hong-kong) (2차)

**패키지명(Play 확인)**: HSBC HK [`hk.com.hsbc.hsbchkmobilebanking`](https://play.google.com/store/apps/details?id=hk.com.hsbc.hsbchkmobilebanking) · HSBC HK Business Express [`hk.com.hsbc.hsbchkbusinessexpress`](https://play.google.com/store/apps/details?id=hk.com.hsbc.hsbchkbusinessexpress) · PayMe by HSBC [`hk.com.hsbc.paymefromhsbc`](https://play.google.com/store/apps/details?id=hk.com.hsbc.paymefromhsbc) · PayMe for Business [`hk.com.hsbc.paymebiz`](https://play.google.com/store/apps/details?id=hk.com.hsbc.paymebiz) · Hang Seng [`com.hangseng.rbmobile`](https://play.google.com/store/apps/details?id=com.hangseng.rbmobile) · BOCHK [`com.bochk.app.aos`](https://play.google.com/store/apps/details?id=com.bochk.app.aos) · BEA [`com.mtel.androidbea`](https://play.google.com/store/apps/details?id=com.mtel.androidbea) · AlipayHK [`hk.alipay.wallet`](https://play.google.com/store/apps/details?id=hk.alipay.wallet) · Octopus [`com.octopuscards.nfc_reader`](https://play.google.com/store/apps/details?id=com.octopuscards.nfc_reader) · WeChat(WeChat Pay HK) `com.tencent.mm` · SF-EXPRESS [`com.sf.hmto`](https://play.google.com/store/apps/details?id=com.sf.hmto) · HKTVmall [`com.hktv.android.hktvmall`](https://play.google.com/store/apps/details?id=com.hktv.android.hktvmall) · foodpanda partner `com.deliveryhero.pandaportal`

### Inferences
- 홍콩 문자 레시피에는 "보낸 이름이 `#`으로 시작"이라는 고르기 조건을 기본으로 두면 사칭 문자를 거의 막을 수 있다. 다만 회신용 2-way 문자는 이 제도 밖이다(DBS 공지).
- 위챗은 중국 본토와 홍콩에서 같은 패키지를 쓰므로, 위챗 수금 레시피는 통화(CNY/HKD) 표기로 나라를 구분해야 한다.

### Gaps
- FPS 입금 푸시·PayMe 받은 돈 알림 실제 문구 미확인. SF 보관함(智能櫃) 취건 문자 형식 미확인.

---

## 10. 대만 — 은행 LINE 공식 계정, 전자결제 다수, 편의점 픽업 문자

### Takeaway
대만은 은행이 **LINE 공식 계정으로 입금·카드 알림**을 보내는 문화가 강하고(중국신탁 등), 전자결제가 LINE Pay·街口·全支付·icash Pay·iPASS MONEY·台灣Pay로 나뉘어 있다. **편의점 픽업(7-11 交貨便 등) 도착 문자**는 소비자·판매자 모두에게 유용한 택배 레시피다.

### Cited Findings
- 중국신탁: 2014년부터 LINE 계정을 운영, 입금·카드 결제 알림 실시간 푸시 — [數位時代](https://www.bnext.com.tw/article/80671/ctbc202410); 국태세화·옥산·대신·조풍·창화 등도 LINE 개인화 알림 제공, 바인딩은 신분증 번호+휴대폰 OTP — [數位時代](https://www.bnext.com.tw/article/82091/line-biz-solutions202501-2)
- 7-11 交貨便: 도착 당일과 4일째 문자 — [Ordertracker](https://www.ordertracker.com/zh-hk/carriers/7-eleven) (현재 페이지 410, 검색 요약 기준 → 가능성 높음); 綠界(ECPay) 7-11 교화편 매뉴얼은 "도착 시 문자로 구매자에게 픽업 안내" — [ECPay PDF](https://www.ecpay.com.tw/Content/files/ecpay_026.pdf?v=809)
- LINE Notify 종료(2025-03-31) 뒤 대만 이용자 일부가 Telegram·Discord로 옮김 — [TVBS](https://supertaste.tvbs.com.tw/hot/351661)

**패키지명(Play 확인)**: LINE Pay [`com.linepaytw.upay`](https://play.google.com/store/apps/details?id=com.linepaytw.upay) · 街口支付 [`com.jkos.app`](https://play.google.com/store/apps/details?id=com.jkos.app) · 街口店家管理 [`com.jkos.merchant`](https://play.google.com/store/apps/details?id=com.jkos.merchant) · 全支付 [`com.pxpayplus.app`](https://play.google.com/store/apps/details?id=com.pxpayplus.app) · icash Pay [`tw.com.icash.a.icashpay`](https://play.google.com/store/apps/details?id=tw.com.icash.a.icashpay) · 一卡通 iPASS MONEY [`com.ipass.ipassmoney`](https://play.google.com/store/apps/details?id=com.ipass.ipassmoney) · 台灣行動支付 [`tw.com.twmp.twhcewallet`](https://play.google.com/store/apps/details?id=tw.com.twmp.twhcewallet) · 國泰世華 [`com.cathaybk.mymobibank.android`](https://play.google.com/store/apps/details?id=com.cathaybk.mymobibank.android) · 中國信託 [`com.chinatrust.mobilebank`](https://play.google.com/store/apps/details?id=com.chinatrust.mobilebank) · 蝦皮購物 [`com.shopee.tw`](https://play.google.com/store/apps/details?id=com.shopee.tw) · Shopee Seller Center `com.shopee.shopeeseller` · 7-ELEVEN [`ecowork.seven`](https://play.google.com/store/apps/details?id=ecowork.seven) · 網路宅急便(黑貓) [`com.lomrt.blackcat`](https://play.google.com/store/apps/details?id=com.lomrt.blackcat) · Uber Eats Manager [`com.uber.restaurantmanager`](https://play.google.com/store/apps/details?id=com.uber.restaurantmanager) · LINE `jp.naver.line.android`

### Inferences
- 대만 1순위는 "LINE 안 은행 OA 입금 알림"(태국과 같은 구조). 같은 LINE 패키지·제목 조건 레시피 틀을 태국·대만이 함께 쓸 수 있다.
- 금액은 "元"·"NT$"·"TWD" 표기가 섞일 가능성이 높아 통화 칸은 레시피가 `TWD`로 고정하는 편이 낫다(짐작).

### Gaps
- 은행 LINE OA 알림·은행 앱 푸시·LINE Pay 받은 돈 알림 실제 문구 미확인. 7-11·全家 도착 문자의 보낸 번호와 본문 형식 미확인. 대만 은행 SMS 보낸 번호 미확인.

---

## 11. 기존 오픈소스 — 포워더·수금 알림 감시·파서 (GitHub)

### Takeaway
이 지역에서 큰 오픈소스는 사실상 **중국의 pppscn/SmsForwarder(★약 2.97만)와 szvone/vmqApk(V免签, ★970)** 둘이다. 동남아는 나라별 파서가 거의 없고(★0~14 수준), 대신 SePay·Casso 같은 **유료 API 서비스**가 그 자리를 채운다. "공유 레시피 목록"을 가진 프로젝트는 찾지 못했다 — 우리 앱의 차별점이 될 수 있다.

### Cited Findings
- **pppscn/SmsForwarder**: BSD-2-Clause, ★29,670, 마지막 push 2026-12-18, 최신 릴리스 v3.5.0(2026-02-14); 문자·전화·앱 알림을 규칙에 따라 DingTalk·WeCom·Feishu·이메일·Bark·Webhook·Telegram·Server酱·PushPlus·다른 폰 SMS 등으로 전달; README상 v3.x는 Android 4.4~13 — [GitHub](https://github.com/pppscn/SmsForwarder) (GitHub API로 숫자 확인, 2026-12-19). 규칙은 내용·보낸 쪽·이벤트 종류로 거름 — [Algolia 문서 요약](https://docsearch.algolia.com/mcp/docs/repo/pppscn/smsforwarder); Gitee 위키는 비밀번호가 걸려 있어 규칙 문법을 읽지 못함 — [Gitee wiki](https://gitee.com/pp/SmsForwarder/wikis/pages)
- SmsForwarder 웹훅 받는 쪽을 따로 만든 작은 저장소들(Cloudflare Pages, PHP) — [FANXING-0710/SmsForwarderWebhook](https://github.com/FANXING-0710/SmsForwarderWebhook), [hinory/SmsForwarder-Webhook](https://github.com/hinory/SmsForwarder-Webhook) (★0~1)
- **szvone/vmqApk (V免签 감시 앱)**: MIT, ★970, 마지막 push 2024-07-10; 위챗·알리페이 수금 알림을 감시해 서버(Java/PHP)로 콜백; README는 "개인 개발자용, 상용 다중 사용자엔 부적합", "모든 폰에 맞지 않음", "메모리 정리 화이트리스트에 넣을 것" — [GitHub](https://github.com/szvone/vmqApk) (확인)
- edk24/receiptnotice(원작 c-kzxvldkhX/receiptnotice 포크): 알림을 JSON POST, 수정 Apache 2.0 + **상업 사용 금지**, ★1 — [GitHub](https://github.com/edk24/receiptnotice)
- 2026년 새 소형 프로젝트: gyhua96/vmq-suite(MIT, ★3, 위챗·알리페이 수금 감시 + Spring Boot/Next.js), iiileo/nairo-android(MIT, ★1), meatRoll/beeling(★0, 취건마 문자 스캔 앱) — [vmq-suite](https://github.com/gyhua96/vmq-suite), [nairo-android](https://github.com/iiileo/nairo-android), [beeling](https://github.com/meatRoll/beeling)
- 베트남: khoa95hg/ios-bank-noti-api(MIT, ★2, iPhone 단축어로 잔액 알림 → JSON API), 2movn/mbbank-api(★5, 거래 내역 조회 → 텔레그램), SePay 클라이언트(FriendsOfBotble/fob-sepay ★8, datlechin/sepay-php ★6, MIT) — [ios-bank-noti-api](https://github.com/khoa95hg/ios-bank-noti-api), [mbbank-api](https://github.com/2movn/mbbank-api), [fob-sepay](https://github.com/FriendsOfBotble/fob-sepay), [sepay-php](https://github.com/datlechin/sepay-php)
- 인도네시아: Bintangilham10/qris-notification-listener(★0, 2026-11), iqranurfajar/shoppepay-api-gateway(★0) — [qris-notification-listener](https://github.com/Bintangilham10/qris-notification-listener), [shoppepay-api-gateway](https://github.com/iqranurfajar/shoppepay-api-gateway)
- 필리핀: GCash 문자 파서로 쓸 만한 것은 KazeFreeze/gcash-parser-online(★0)뿐 — [GitHub](https://github.com/KazeFreeze/gcash-parser-online)
- 범용: banking_notification_parser(Dart, 인도 UPI 위주) — [pub.dev](https://pub.dev/documentation/banking_notification_parser/1.0.0/)
- 참고: GitHub 검색 API가 다른 조사와 겹쳐 한때 속도 제한에 걸려, 검색어 일부만 돌렸다(아래 Gaps).

### Inferences
- 중국 커뮤니티의 실제 "레시피"는 공유 목록이 아니라 **블로그·카페 글에 흩어진 정규식과 알림 문구**다(위 cnblogs, 163). 우리 레시피 저장소가 이것을 "합성 시험 자료 + 정규식"으로 정리하면 SmsForwarder 이용자도 가져다 쓸 수 있다.
- receiptnotice는 상업 금지 라이선스라 코드를 가져오면 안 된다. SmsForwarder(BSD-2)·vmqApk(MIT)는 참고 가능.

### Gaps
- SmsForwarder 이용자들이 규칙(예: 위챗 수금·취건마)을 공유하는 공식 장소(위키 페이지·이슈 모음)가 있는지 확인하지 못했다.
- 태국·말레이시아·싱가포르·홍콩·대만용 은행 알림 파서는 검색에서 나오지 않았다(검색 속도 제한으로 일부 검색어 미실행).

---

## 12. API 대안과 그래도 "알림 전달"을 쓰는 이유

### Takeaway
나라마다 정식 결제 API(위챗페이·알리페이 상가 API, SePay·Casso/payOS, PSP의 QRIS·DuitNow API, PayMe for Business API)가 있지만, **개인·영세 상인은 자격 요건·수수료·연결 절차 때문에** 자기 폰에 오는 알림으로 확인한다. 중앙은행(BI)도 "알림을 확인하라"고 안내할 정도로 알림이 사실상의 확인 수단이다.

### Cited Findings
- 중국: 개인은 정식 수금 인터페이스를 신청할 수 없어 알림 감시(免签)를 씀 — [V2EX](https://www.v2ex.com/t/539192), [cnblogs](https://www.cnblogs.com/ieinstein/p/10515283.html)
- 베트남: SePay(30+ 은행, 웹훅), Casso/payOS(VietQR·가상계좌·오픈뱅킹 API) — [SePay](https://developer.sepay.vn/en), [Casso](https://developer.casso.vn/v1/thuc-hanh); 은행은 상인에게 거래 내역 API를 잘 열어 주지 않아 제3자 웹훅에 의존한다는 커뮤니티 답 — [Viblo Q&A](https://viblo.asia/q/r1QLxaYxVAw)
- 인도네시아: BI가 알림·soundbox·mutasi 확인을 권장 — [BI](https://www.bi.go.id/id/publikasi/ruang-media/cerita-bi/Pages/cara-memastikan-pembayaran-qris-benar-benar-masuk.aspx)
- 말레이시아: Razer/Fiuu 같은 PG의 DuitNow QR API 문서 — [RazerMS API Spec](https://github.com/RazerMS/Documentation-RazerMS_API_Spec)
- 홍콩: PayMe for Business API/POS 수수료 1.5% — [Aspire](https://aspireapp.com/zh-hk/blog/whatsapp-receive-payment-hong-kong) (2차)
- 베트남·인도네시아·중국의 결제 스피커(soundbox) 보급 자체가 "받은 즉시 알림" 수요를 보여 줌 — [VnExpress](https://e.vnexpress.net/news/tech/tech-news/audio-payment-alerts-help-small-businesses-go-cashless-with-confidence-4875806.html), [CNBC Indonesia](https://www.cnbcindonesia.com/tech/20250729151855-37-653243/pakai-gopay-spiker-bukti-transaksi-qris-palsu-dijamin-terdeteksi), [收钱吧 App Store](https://apps.apple.com/app/id980231513)

### Inferences
- 우리 앱의 위치: "결제 스피커처럼 **받은 돈을 바로** 알리되, 소리 대신 **내 서버(주문 시스템·스프레드시트·텔레그램)**로 보낸다". 무료·오픈소스·제3자에게 은행 로그인을 맡기지 않는다는 점이 SePay·cekmutasi류와 다르다.

### Gaps
- 태국 슬립 검증 API, 필리핀 GCash 상가 API 조건, 대만 LINE Pay 상가 API 조건은 조사하지 못했다.

---

## 13. 주의사항 — OTP 제외, Android 15, 기기·규제

### Takeaway
(1) OTP·인증 알림은 **레시피에서 항상 제외**해야 하고, Android 15는 어차피 일반 알림 리스너에게 OTP 알림 내용을 숨긴다. (2) 은행 앱이 접근성 권한 앱을 막는 나라(태국 등)가 있으니 접근성은 쓰지 않는다. (3) 중국 본토는 구글 서비스가 없고, 화웨이 NEXT 기기는 설치 불가. (4) 가짜 알림·가짜 문자가 흔하므로 "출처(패키지명·등록 발신자)"를 결과에 함께 실어야 한다.

### Cited Findings
- Android 15: Android System Intelligence가 OTP가 든 알림을 표시하고, `RECEIVE_SENSITIVE_NOTIFICATIONS`(signature|role) 권한이 없는 리스너에게는 내용을 숨김 — [Android Authority](https://androidauthority.com/android-15-sensitive-notifications-3416414); KDE Connect가 "Sensitive notification content hidden"을 받음 — [KDE Bug 497676](https://bugs.kde.org/show_bug.cgi?id=497676); 이 판단은 구글 서비스(ASI)에 기대므로 구글 없는 기기에서는 다르게 동작할 수 있음 — [掘金](https://juejin.cn/post/7428157656257478682)
- 태국 은행 앱의 접근성 서비스 감지·차단 — [Nation Thailand](https://www.nationthailand.com/thailand/40024972), [Krungsri](https://www.krungsri.com/en/personal/digital-banking/krungsri-app/knowledge/accessibility-service)
- Android 13부터 APK로 직접 설치한 앱은 접근성 서비스 켜기가 제한됨 — [Esper](https://www.esper.io/blog/android-13-sideloading-restriction-harder-malware-abuse-accessibility-apis)
- 베트남 은행 앱 루팅 기기 차단(2026-03-01, Circular 77/2025) — [Báo Nghệ An](https://baonghean.vn/en/tu-132026-chan-ung-dung-ngan-hang-tren-dien-thoai-root-jailbreak-va-mo-bootloader-10319799.html)
- HarmonyOS NEXT는 APK 비호환 — [Wikiwand](https://www.wikiwand.com/en/articles/HarmonyOS_NEXT); 중국 휴대폰은 백그라운드 정리 때문에 알림 감시 앱이 끊김(화이트리스트 필요) — [vmqApk README](https://github.com/szvone/vmqApk), [Huawei 지원](https://consumer.huawei.com/cn/support/content/zh-cn00410681/)
- 가짜 증빙·가짜 알림: BI(가짜 이체 화면), 가짜 MB Bank 알림 앱, GCash 스푸핑 — [BI](https://www.bi.go.id/id/publikasi/ruang-media/cerita-bi/Pages/cara-memastikan-pembayaran-qris-benar-benar-masuk.aspx), [Fake-BDSD-MBBank](https://github.com/Aedotris/Fake-BDSD-MBBank), [ABS-CBN](https://www.abs-cbn.com/news/business/2024/12/11/gcash-warns-public-vs-spoofing-scams-1316)
- 문자 발신자 등록제: 싱가포르 SSIR, 홍콩 "#", 인도네시아 "8ABCD" 금융 단축번호, 중국 【서명】 실명 — 위 각 나라 절 출처 참고

### Inferences
- 모든 레시피의 기본 `exclude`에 나라별 OTP 단어를 넣자: 중국 "验证码", 대만·홍콩 "驗證碼"·"認證碼", 베트남 "OTP"·"mã xác thực", 인도네시아 "OTP"·"kode verifikasi"·"JANGAN BERIKAN", 태국 "OTP"·"รหัส", 필리핀·말레이시아·싱가포르 "OTP"·"TAC"(말레이시아 TAC 표기는 짐작 — 확인 필요).
- 결과 JSON에 `source.app`(패키지명) 또는 `source.sender`(등록 발신자)를 꼭 실어, 받는 서버가 "진짜 은행 앱에서 온 알림인지" 판단하게 한다.
- 화웨이 NEXT·구글 없는 중국 기기용 안내를 문서에 따로 둔다(설치 불가 / 백그라운드 허용 방법).

### Gaps
- 각 나라 개인정보법(중국 PIPL, 베트남 Decree 13, 인도네시아 UU PDP, 태국 PDPA 등)이 "자기 폰 알림을 자기 서버로 보내기"에 주는 제약은 이번 범위에서 조사하지 못했다.
- 태국 은행 앱이 2026-02-14부터 최소 OS 버전 미만 기기를 지원하지 않는다는 내용이 검색 요약에 나왔으나, 정확한 1차 출처(TBA 공지)를 확인하지 못했다.

---

## 14. 나라별 우선순위 Top 5 레시피 (누가·어디서·얼마나 쓸모)

### Takeaway
나라마다 1순위는 **"소상공인이 받은 돈 확인"**(위챗/알리페이, VietQR 은행 앱, QRIS, GCash, PromptPay, DuitNow, PayNow, FPS, LINE 은행 OA)이고, 그다음이 은행 입출금 가계부, 판매자 주문, 택배 순이다. 중국만은 택배 취건마 문자가 최상위권이다.

### Cited Findings
- 근거는 위 2~13절의 출처(수요: BI 안내·VnExpress 스피커 기사·免签 블로그; 채널: 각 은행 공지; 식별자: Play·Mi 스토어). 이 절의 순위 자체는 조사자의 판단이다.

### Inferences
(채널: SMS = 문자, PUSH = 앱 알림, LINE/Zalo = 메신저 안 공식 계정 알림. 결과 모양: T = `transaction.v1`, P = `parcel.v1`, O = `order.v1`, M = `message.v1`)

**중국 본토**
1. `cn.wechatpay.receive` — 노점·소매 점주 / PUSH `com.tencent.mm` 제목 "微信支付", 본문 "收款…元" / T / 가치 최상(免签 전통, 수요 검증됨)
2. `cn.parcel.pickup-code` — 모든 소비자 / SMS 【菜鸟驿站】【丰巢】【兔喜】 등 + "取件码" / P / 가치 최상(매일 쓰는 기능)
3. `cn.alipay.receive` — 점주 / PUSH `com.eg.android.AlipayGphone` "成功收款" / T / 높음
4. `cn.bank.sms` — 가계부·점주(알림보다 안정적이라는 보고) / SMS 95588·95533·95599·95566·95555 / T / 높음
5. `cn.merchant.orders` — 외식·이커머스 판매자 / PUSH 메이퇀 상가판·淘宝闪购商家版·핀둬둬 상가판·千牛·抖店 / M(문구 확인 뒤 O) / 중간

**베트남**
1. `vn.bank.ott-in` — VietQR로 받는 가게 / PUSH `com.VCB`, `com.mbmobile`, `vn.com.techcombank.bb.app`, `com.vnpay.bidv`, `com.vietinbank.ipay`, `mobile.acb.com.vn` / T(+이체 메모) / 최상
2. `vn.momo.receive` — 개인·가게 / PUSH `com.mservice.momotransfer` / T / 높음
3. `vn.bank.zalo` — Zalo로 알림 받는 고객 / PUSH `com.zing.zalo` + 은행 OA 제목 / T / 중간(형식 미확인)
4. `vn.seller.orders` — Shopee·TikTok Shop·Lazada 판매자, ShopeeFood·GrabMerchant / PUSH / M→O / 중간
5. `vn.parcel.status` — GHN·GHTK·Viettel Post·SPX 앱 알림 / PUSH / P / 중간

**인도네시아**
1. `id.qris.merchant-in` — QRIS 영세 가맹점(4,486만) / PUSH `com.gojek.gopaymerchant`, `id.dana.kasir`, `com.shopeepay.merchant.id`, `id.bmri.livinmerchant`, `id.co.bri.merchant` / T / 최상
2. `id.bank.push-in` — 개인 판매자·가계부 / PUSH `com.bca.mybca.omni.android`, `com.bca`, `id.bmri.livin`, `id.co.bri.brimo`, `id.bni.wondr` / T / 높음
3. `id.ewallet.receive` — 개인 / PUSH `id.dana`, `ovo.id`, `com.gojek.gopay`, `com.shopeepay.id` / T / 높음
4. `id.seller.orders` — TikTok Shop(Tokopedia 통합)·Shopee·Lazada 판매자, GoFood Merchant / PUSH `com.tiktokshop.seller`, `com.shopee.shopeeseller`, `com.sc.lazada`, `com.gojek.resto` / M→O / 중간
5. `id.bank.sms` — SMS 뱅킹 유지 고객 / SMS 89888(BCA)·83355(Mandiri)·3300(BRI)·3346(BNI) / T / 낮음~중간(줄어드는 중)

**필리핀**
1. `ph.gcash.receive` — 사리사리 가게·온라인 판매자 / PUSH `com.globe.gcash.android`(SMS 기본 끔) / T / 최상
2. `ph.maya.receive` — 가맹점 / PUSH `com.paymaya`, `ph.maya.business.android` / T / 높음
3. `ph.bank.push-in` — 개인·소상공인 / PUSH `ph.com.bdo.retail`, `com.bpi.ng.app`, `com.unionbankph.online`, `ph.com.gotyme`, `ph.seabank.seabank` / T / 중간
4. `ph.seller.orders` — Shopee·Lazada·TikTok Shop 판매자, GrabMerchant·foodpanda partner / PUSH / M→O / 중간
5. `ph.parcel.status` — LBC·J&T·Ninja Van / PUSH(+SMS 확인 필요) / P / 중간

**태국**
1. `th.bank.push-in` — PromptPay로 받는 가게 / PUSH `com.kasikorn.retail.mbanking.wap`, `com.scb.phone`, `ktbcs.netbank`, `com.bbl.mobilebanking`, `com.krungsri.kma` + 가맹점 앱 `com.kasikornbank.kpaymerchant`, `com.scb.merc` / T / 최상
2. `th.bank.line-oa` — LINE Notify를 쓰던 가게 / LINE `jp.naver.line.android` + 제목 "KBank Live"·"SCB Connect"(문자열 미확인) / T / 최상(LINE Notify 종료로 수요)
3. `th.truemoney.receive` — 개인 / PUSH `th.co.truemoney.wallet` / T / 중간
4. `th.merchant.orders` — LINE MAN Wongnai·GrabMerchant·Shopee·Lazada / PUSH `com.wongnai.rms` 등 / M→O / 중간
5. `th.bank.sms` — 유료 SMS 이용자(Bangkok Bank PromptPay 입금 문자 등) / SMS / T / 낮음~중간

**말레이시아**
1. `my.duitnow.merchant-in` — QR 가맹점 / PUSH `com.maybank.quickmerchant`, `com.myboost.merchantapp`, `my.com.tngdigital.ewallet` / T / 최상
2. `my.bank.push-in` — 개인·소상공인 / PUSH `com.maybank2u.life`, `com.cimb.cimbocto`, `com.pbb.mypb`, `com.rhbgroup.rhbmobilebanking` / T / 높음
3. `my.seller.orders` — Shopee·Lazada·TikTok Shop / PUSH / M→O / 중간
4. `my.bank.sms` — SMS 알림 이용자 / SMS(본문 앞 "RM0" 제거) / T / 중간
5. `my.parcel.status` — Pos Malaysia·J&T·GDEX·Ninja Van / PUSH / P / 중간

**싱가포르**
1. `sg.bank.push-in` — PayNow로 받는 가게·프리랜서 / PUSH `com.dbs.sg.dbsmbanking`, `com.dbs.sg.posbmbanking`, `com.ocbc.mobile`, `com.uob.mighty.app`, `com.dbs.dbspaylah` / T / 최상
2. `sg.food.orders` — GrabMerchant·foodpanda partner 식당 / PUSH / M→O / 높음
3. `sg.seller.orders` — Shopee·Lazada / PUSH / M→O / 중간
4. `sg.sms.registered` — 등록 발신자 문자 모음(가계부) / SMS(SSIR 발신자) / M / 중간
5. `sg.parcel.status` — Ninja Van 등 / PUSH / P / 낮음~중간

**홍콩**
1. `hk.fps.bank-in` — FPS로 받는 가게 / PUSH `hk.com.hsbc.hsbchkmobilebanking`, `com.hangseng.rbmobile`, `com.bochk.app.aos`, `com.mtel.androidbea`, `hk.com.hsbc.hsbchkbusinessexpress` / T / 최상
2. `hk.payme.receive` — 소상공인·개인 / PUSH `hk.com.hsbc.paymebiz`, `hk.com.hsbc.paymefromhsbc` / T / 높음
3. `hk.wallet.receive` — AlipayHK·WeChat Pay HK·Octopus / PUSH `hk.alipay.wallet`, `com.tencent.mm`, `com.octopuscards.nfc_reader` / T / 중간
4. `hk.bank.sms-hash` — "#" 등록 발신자 은행 문자 / SMS(보낸 이름 `#`로 시작) / T / 중간
5. `hk.parcel.sf` — SF 보관함·도착 알림 / PUSH `com.sf.hmto`(+SMS 확인 필요) / P / 중간

**대만**
1. `tw.bank.line-oa` — 은행 LINE 입금 알림 / LINE `jp.naver.line.android` + 은행 OA 제목 / T / 최상
2. `tw.epay.receive` — 가게 / PUSH `com.jkos.merchant`, `com.jkos.app`, `com.linepaytw.upay`, `com.pxpayplus.app`, `tw.com.icash.a.icashpay`, `com.ipass.ipassmoney`, `tw.com.twmp.twhcewallet` / T / 높음
3. `tw.parcel.cvs-pickup` — 편의점 픽업 소비자·판매자 / SMS(7-11 交貨便·全家) / P / 높음
4. `tw.bank.push-in` — 은행 앱 푸시 / PUSH `com.chinatrust.mobilebank`, `com.cathaybk.mymobibank.android` / T / 중간
5. `tw.seller.orders` — 蝦皮 판매자·Uber Eats Manager·foodpanda partner / PUSH `com.shopee.shopeeseller`, `com.uber.restaurantmanager`, `com.deliveryhero.pandaportal` / M→O / 중간

### Gaps
- 위 순위의 "가치"는 수요 근거(공식 안내·기사)와 조사자 판단을 섞은 것이며, 나라별 이용자 수 통계로 검증하지 않았다(인도네시아 QRIS 가맹점 수만 1차 통계로 확인).
- 대부분의 PUSH 레시피는 **실제 알림 문구가 미확인**이라, 첫 판은 "고르기 규칙(패키지명·제목) + `message.v1` 원문 전달"로 내고, 기여자가 합성 시험 자료를 보탤 때 해석 규칙(`transaction.v1` 등)을 붙이는 순서가 현실적이다.
