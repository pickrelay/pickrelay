# 한국 금융 문자·앱 알림 레시피 조사 (2026-12-19 기준)

> 범위: 한국의 은행·카드·간편결제·증권·가맹점(사장님) 금융 알림. 문자 보낸 번호, 안드로이드 앱 이름(package), 카카오톡 알림톡, 글 모양(합성 예시), 켜는 법, 공개 소스 파서, 공식 API 대안, 주의점.
> 표기: **confirmed** = 1차 출처(구글 플레이 페이지·공식 안내·입금바로 실제 폰 수집)로 확인 / **likely** = 오래되었거나 간접 출처 / **unverified** = 출처 없음·추정.
> 앱 이름(package)은 2026-12-19에 `https://play.google.com/store/apps/details?id=<id>&hl=ko&gl=KR` 페이지가 200으로 열리고 제목이 맞는 것만 confirmed로 적었다.
> 모든 글 예시는 **합성 예시**다(이름 `홍*동`, 번호 `1*2*` 같은 가짜 값). 실제 개인 정보는 적지 않았다.

---

## 1. 은행 — 알림 채널(문자/앱 푸시/알림톡), 보낸 번호, 앱 이름, 글 모양, 켜는 법

### Takeaway
한국 은행은 거의 모두 **앱 푸시 입출금 알림은 무료**, **문자(SMS) 입출금 통지는 유료(월 800~900원 또는 건당 20원)**다. 그래서 레시피의 기본은 "앱 푸시"이고, 문자는 유료 서비스를 이미 쓰는 사람용이다. 앱 이름은 26개 은행·금고 앱을 플레이에서 확인했지만, **문자 보낸 번호는 공식 문서로 확인되는 곳이 거의 없고** 입금바로 실제 수집(농협·국민·우리·기업)과 2012~2017년 공개 코드가 주 근거다.

### Cited Findings

**요금·채널 (공식/준공식 안내)**
- 하나은행 입출금 문자: 입출금 시 "거래사실이 요약된 문자메시지(SMS)"를 실시간 전송, 이용료 정액 월 800원(건수 무제한) 또는 건당 20원, 폰뱅킹 신청 1599-1111. 같은 시간대 여러 거래는 문자 도착 순서가 바뀔 수 있다고 경고 — [하나은행 안내](https://www.kebhana.com/cont/info/info01/info0109/index.jsp) (confirmed, 검색 요약 기준)
- SC제일은행 입출금 SMS 통지: 입출금/입금만/출금만, 자동이체 포함·제외, 지정금액 이상만 통지 가능. 개인 월 900원(번호당) 또는 건당 20원, 월정액만 계좌당 최대 5개 번호. 신청은 인터넷뱅킹·영업점. 푸시·카카오톡 입출금 알림은 이 페이지에 없음 — [SC제일은행 SmsService](https://www.standardchartered.co.kr/np/kr/cms/pl/wb/SmsService.jsp) (confirmed)
- 신한은행: '중요 금융거래 통지'(권한 변경 같은 보안 거래)는 **SMS면 1577-8000, 카카오톡이면 1599-8000**에서 보냄. 카카오톡이 30초 안에 안 닿으면 자동으로 SMS로 다시 보냄. 일반 입출금 알림은 별도 '입출내역 통지서비스'. 인터넷뱅킹 경로: 개인뱅킹 로그인 > 뱅킹보안관리 > 통지서비스 > 중요거래 통지서비스 > 휴대폰인증 > 통지매체(알림톡/SMS) 선택. 2026-07-02 게시 — [신한금융그룹](https://shinhangroup.com/kr/archive/insight/extend/detail/33041) (confirmed)
- KB국민은행: KB스타뱅킹 무료 푸시 알림 경로 = 우측 상단 메뉴 > 환경설정 > 알림설정 > 알림(Push) 동의 켜기 > "입출금 알림 신청하기" > 통장별로 켜기. SMS는 일반 900원/골드·프리미엄 400원/MVP·로얄 면제. (2021-11-01 글, 오래됨) — [extrememanual](https://extrememanual.net/31963) (likely)
- 우리은행: 우리WON뱅킹 우측 상단 종 아이콘 > "WON 알림" > "입출금 알림 신청하기"(무료 푸시). SMS는 부가서비스 > "SMS 입출금 통지 서비스" 월 900원 또는 건당 20원, 전체/입금만/출금만, 다른 번호 지정 가능 (2025-09-13 글) — [잡가이버](https://jab-guyver.co.kr/5605) (likely)
- 씨티은행 '스마트알림': 입출금·신용/체크카드 거래를 앱 푸시로 무료 제공, 모바일뱅킹 개인고객만, 1인 1기기 — [씨티은행](https://www.citibank.co.kr/kor/card/prd/sig/EfcAlsvAlrm0100.act) (confirmed, 검색 요약 기준)
- 부산은행은 별도 '부산은행 푸시알림' 앱(이용 수수료 무료), 경남은행은 별도 'BNK경남은행 모바일알림' 앱으로 등록 계좌 입출금 알림 무료 — [App Store 부산](https://apps.apple.com/us/app/%EB%B6%80%EC%82%B0%EC%9D%80%ED%96%89-%ED%91%B8%EC%8B%9C%EC%95%8C%EB%A6%BC/id1062841802?l=ko), [App Store 경남](https://apps.apple.com/us/app/bnk%EA%B2%BD%EB%82%A8%EC%9D%80%ED%96%89-%EB%AA%A8%EB%B0%94%EC%9D%BC%EC%95%8C%EB%A6%BC/id1185444446?l=ko) (confirmed)
- 새마을금고: 입출금 알림은 유료 문자, 보안·수신·여신 알림은 무료, 앱 안에서 해지 가능(2026 글) — [tali.kr](https://tali.kr/2202) (likely; 본문은 403으로 직접 못 읽고 검색 요약만 확인)
- 토스뱅크·토스증권은 토스 앱 안에서 쓴다("Download the Toss app to use Toss Bank and Toss Securities") — [App Store 토스](https://apps.apple.com/jp/app/id839333328) (confirmed). 토스 알림 설정 위치: 설정 > 알림 > 서비스별 알림, 알림을 오래 안 보면 발송을 줄이거나 멈출 수 있음 — [토스 공지](https://toss.im/notices/25618) (confirmed)
- 하나은행 새 '하나원큐'가 2026-02-19 출시되었고, 옛 앱은 "(구)하나원큐 – 종료 예정" — [tfmedia](https://www.tfmedia.co.kr/mobile/article.html?no=201654), [App Store 구 앱](https://apps.apple.com/us/app/-/id1362508015) (confirmed)
- 카카오뱅크 고객센터 1599-3333 (보낸 번호인지는 확인 못 함) — [App Store 카카오뱅크](https://apps.apple.com/KR/app/id1258016944) (confirmed, 고객센터 번호로서)

**안드로이드 앱 이름(package) — 2026-12-19 플레이 확인**

| 기관 | 앱(플레이 제목) | package | 확신 |
|---|---|---|---|
| 농협은행 | NH올원뱅크(농협은행 대표 플랫폼) | `com.nonghyup.nhallonebank` | confirmed [play](https://play.google.com/store/apps/details?id=com.nonghyup.nhallonebank) |
| 농협은행 | NH스마트뱅킹 | `nh.smart.banking` | confirmed [play](https://play.google.com/store/apps/details?id=nh.smart.banking) |
| 지역 농·축협(상호금융) | NH콕뱅크(농협) | `nh.smart.nhcok` (입금바로 규칙에 이미 있음) | confirmed [play](https://play.google.com/store/apps/details?id=nh.smart.nhcok) |
| KB국민은행 | KB스타뱅킹 | `com.kbstar.kbbank` | confirmed [play](https://play.google.com/store/apps/details?id=com.kbstar.kbbank) |
| 신한은행 | 신한 슈퍼SOL(옛 SOL뱅크 자리) | `com.shinhan.sbanking` | confirmed [play](https://play.google.com/store/apps/details?id=com.shinhan.sbanking) |
| 하나은행 | 새 하나원큐(2026-02~) | `com.hanabank.oqf` | confirmed [play](https://play.google.com/store/apps/details?id=com.hanabank.oqf) |
| 하나은행 | (구)하나원큐 – 종료 예정 | `com.kebhana.hanapush` | confirmed(종료 예정) [play](https://play.google.com/store/apps/details?id=com.kebhana.hanapush) |
| 우리은행 | 우리WON뱅킹 | `com.wooribank.smart.npib` | confirmed [play](https://play.google.com/store/apps/details?id=com.wooribank.smart.npib) |
| IBK기업은행 | i-ONE Bank 개인 | `com.ibk.android.ionebank` | confirmed [play](https://play.google.com/store/apps/details?id=com.ibk.android.ionebank) |
| SC제일은행 | SC제일은행 모바일뱅킹 | `com.scbank.ma30` | confirmed [play](https://play.google.com/store/apps/details?id=com.scbank.ma30) |
| 한국씨티은행 | 씨티모바일 | `kr.co.citibank.citimobile` | confirmed [play](https://play.google.com/store/apps/details?id=kr.co.citibank.citimobile) |
| 카카오뱅크 | 카카오뱅크 | `com.kakaobank.channel` | confirmed [play](https://play.google.com/store/apps/details?id=com.kakaobank.channel) |
| 토스뱅크 | 토스(앱 안) | `viva.republica.toss` | confirmed [play](https://play.google.com/store/apps/details?id=viva.republica.toss) |
| 케이뱅크 | 케이뱅크 | `com.kbankwith.smartbank` | confirmed [play](https://play.google.com/store/apps/details?id=com.kbankwith.smartbank) |
| 부산은행 | BNK부산은행 모바일뱅킹 / **BNK부산은행 푸시알림** | `kr.co.busanbank.mbp` / `kr.co.bnkbank.push.customer` | confirmed [play1](https://play.google.com/store/apps/details?id=kr.co.busanbank.mbp) [play2](https://play.google.com/store/apps/details?id=kr.co.bnkbank.push.customer) |
| 경남은행 | BNK경남은행 모바일뱅킹 / **BNK경남은행 모바일알림** | `com.knb.psb` / `com.knb.bsp` | confirmed [play1](https://play.google.com/store/apps/details?id=com.knb.psb) [play2](https://play.google.com/store/apps/details?id=com.knb.bsp) |
| iM뱅크(옛 대구) | iM뱅크 | `kr.co.dgb.dgbm` | confirmed [play](https://play.google.com/store/apps/details?id=kr.co.dgb.dgbm) |
| 광주은행 | 광주은행 와뱅크 | `com.kjbank.asb.pbanking` | confirmed [play](https://play.google.com/store/apps/details?id=com.kjbank.asb.pbanking) |
| 전북은행 | 전북은행 쏙뱅크 | `kr.co.jbbank.privatebank` | confirmed [play](https://play.google.com/store/apps/details?id=kr.co.jbbank.privatebank) |
| 제주은행 | 제주은행 JBANK | `com.jejubank.smartnew` | confirmed [play](https://play.google.com/store/apps/details?id=com.jejubank.smartnew) |
| 수협은행 | 수협 파트너뱅크 개인 | `com.suhyup.psmb` | confirmed [play](https://play.google.com/store/apps/details?id=com.suhyup.psmb) |
| KDB산업은행 | 한국산업은행 스마트KDB | `co.kr.kdb.android.smartkdb` | confirmed [play](https://play.google.com/store/apps/details?id=co.kr.kdb.android.smartkdb) |
| 우체국 | 우체국뱅킹 | `com.epost.psf.sdsi` | confirmed [play](https://play.google.com/store/apps/details?id=com.epost.psf.sdsi) |
| 새마을금고 | MG더뱅킹 / MG더뱅킹기업 | `com.smg.spbs` / `kr.co.kfcc.csb` | confirmed [play1](https://play.google.com/store/apps/details?id=com.smg.spbs) [play2](https://play.google.com/store/apps/details?id=kr.co.kfcc.csb) |
| 신협 | 신협 온뱅크 | `kr.co.cu.onbank` | confirmed [play](https://play.google.com/store/apps/details?id=kr.co.cu.onbank) |
| 저축은행 | 사이다뱅크(교보SBI저축은행) | `com.sbi.saidabank` | confirmed [play](https://play.google.com/store/apps/details?id=com.sbi.saidabank) |
| 저축은행 | OK저축은행 | `com.cabsoft.oksavingbank` | confirmed [play](https://play.google.com/store/apps/details?id=com.cabsoft.oksavingbank) |
| 저축은행 | 웰컴디지털뱅크(웰컴저축은행) | `kr.co.welcomebank.omb` | confirmed [play](https://play.google.com/store/apps/details?id=kr.co.welcomebank.omb) |
| 저축은행 | 신한 SOL저축은행 | `com.shinhan.spbs` | confirmed [play](https://play.google.com/store/apps/details?id=com.shinhan.spbs) |
| 저축은행(중앙회) | SB톡톡플러스 | `kr.or.sbbank.plus` | confirmed [play](https://play.google.com/store/apps/details?id=kr.or.sbbank.plus) |
| (기업용) | 하나원큐 기업 / 우리WON기업 | `com.hanabank.ebk.channel.android.cpb` / `com.wooribank.smart.biz` | confirmed(하나) [play](https://play.google.com/store/apps/details?id=com.hanabank.ebk.channel.android.cpb); 우리 기업은 플레이 검색 결과로만 봄(unverified 제목) |

없는 것으로 확인(404): `com.kbstar.liivbank`, `com.ibk.neobanking`, `com.kfcc.mgbank`, `com.cu.sb`, `com.kdb.mobilebank`, `kr.co.samsungcard.mpocket`(→ 2장) — 2026-12-19 직접 확인.

**문자 보낸 번호 — 은행**

| 번호 | 기관 | 근거 | 확신 |
|---|---|---|---|
| 15882100 | 농협 | 입금바로 실제 폰 수집 규칙(`banks.json`); 2012년 공개 코드에도 '농협' — [NaverMoneySync README](https://github.com/beonit/NaverMoneySync) | confirmed |
| 15889999 | KB국민은행 | 입금바로 규칙; 2012년 코드 'KB' — [NaverMoneySync](https://github.com/beonit/NaverMoneySync) | confirmed |
| 16449999 | KB(입금바로는 은행 보조 번호로 씀) | 입금바로 `alsoFrom`; 2015~17 카카오 파서는 '국민카드'로 표기 — [kakao/credit-card-sms-parser](https://github.com/kakao/credit-card-sms-parser) | confirmed(번호), 은행/카드 구분은 likely |
| 15885000 | 우리은행 | 입금바로 규칙; 2012년 코드 'WOORI' — [NaverMoneySync](https://github.com/beonit/NaverMoneySync) | confirmed |
| 15662566 | IBK기업은행 | 입금바로 규칙 | confirmed(프로젝트 내부) |
| 15778000 | 신한은행 | 2012년 코드 '신한'; 2026 공식 안내에서 중요거래통지 SMS 번호 — [NaverMoneySync](https://github.com/beonit/NaverMoneySync), [신한](https://shinhangroup.com/kr/archive/insight/extend/detail/33041) | likely(입출금 통지도 같은 번호일 가능성 높음) |
| 15998000 | 신한은행(카카오톡 알림톡 발신 번호) | [신한](https://shinhangroup.com/kr/archive/insight/extend/detail/33041) | confirmed(중요거래통지), 입출금은 likely |
| 15991111 | 하나은행 | 2012년 코드 'HANA'; 하나 공식 폰뱅킹 번호 — [NaverMoneySync](https://github.com/beonit/NaverMoneySync), [하나](https://www.kebhana.com/cont/info/info01/info0109/index.jsp) | likely |
| 15881599 | SC제일은행 | 2012년 코드 '제일은행' — [NaverMoneySync](https://github.com/beonit/NaverMoneySync) | likely(오래됨) |
| 15887000, 15881000 | 씨티 | 2012년 코드 'CITY' — [NaverMoneySync](https://github.com/beonit/NaverMoneySync) | likely(오래됨, 은행·카드 구분 불명) |
| 15883000, 15886700 | 옛 외환(KEB, 현 하나) | 2012년 코드 'KEB' — [NaverMoneySync](https://github.com/beonit/NaverMoneySync) | 역사 자료(지금은 쓰지 않을 가능성) |

**글 모양(합성 예시)**
- 농협 입금 문자(입금바로 수집 모양, 구상.md §4 예와 같은 형식): `[Web발신] 농협 입금50,000원 12/19 09:12 351-****-1234-56 홍*동 잔액1,234,567원` — 입금바로 프로젝트 규칙 기반 (confirmed 형식, 프로젝트 내부)
- KB국민은행 쪽 **체크카드 출금** 문자(2015~17 모양): 
  `[Web발신]` / `[KB]12/19 12:33` / `123456**789` / `가나다마트` / `체크카드출금` / `4,350` / `잔액1,234,567` — 줄바꿈 형식, '원' 없이 숫자만 — [kakao 파서 시험 자료](https://github.com/kakao/credit-card-sms-parser) (likely, 오래됨)
- 문자 맨 앞의 `[Web발신]` 또는 `(Web발신)` 머리말은 웹/대량 발송 문자에 붙으며, 파서가 먼저 지워야 한다 — [kakao 파서 lexer](https://github.com/kakao/credit-card-sms-parser) (confirmed)

### Inferences
- 은행 레시피는 **"앱 푸시(무료) → 문자(유료) → 카카오톡(일부)"** 순으로 권하는 것이 이용자 비용에 맞다. 다만 앱 푸시 글 모양은 공개 자료가 거의 없어, 처음엔 원문(`message.v1`)으로 보내고 '레시피로 제안하기'로 모양을 모아야 한다.
- 부산·경남은행은 **뱅킹 앱이 아니라 별도 알림 앱**(`kr.co.bnkbank.push.customer`, `com.knb.bsp`)에서 푸시가 올 수 있으므로 레시피의 앱 목록에 둘 다 넣어야 한다.
- 하나은행은 2026년에 앱이 바뀌는 중이라 `com.hanabank.oqf`와 `com.kebhana.hanapush`를 함께 넣고, 옛 앱은 종료 뒤 빼는 '유효 기간' 칸이 레시피에 있으면 좋다.
- 농협은 **농협은행(NH올원뱅크·NH스마트뱅킹)**과 **지역 농·축협 상호금융(NH콕뱅크)**이 다른 앱이다. 같은 '농협' 이름이라도 레시피 선택지에서 나눠 보여야 이용자가 헷갈리지 않는다.
- 신한은행 예처럼 **같은 알림이 카카오톡 → 실패 시 SMS**로 다시 올 수 있으므로, 레시피는 두 출처를 같이 고르고 "같은 거래 두 번" 거르기(시각·금액·계좌 끝자리)를 써야 한다.
- 하나은행이 "문자 도착 순서가 바뀔 수 있다"고 하므로 `occurredAt`은 받은 시각이 아니라 **글 안의 날짜·시각**을 우선 써야 한다.

### Gaps
- 신한·하나·SC·씨티를 뺀 은행(카카오뱅크·토스뱅크·케이뱅크·지방은행·우체국·새마을금고·신협·수협·산업·저축은행)의 **문자 보낸 번호**는 공식 출처를 찾지 못했다. 은행들은 "발신번호 목록"을 공개하지 않고, 금융위는 오히려 발신번호 조작을 경고한다 — [금융위원회 소비자경보](https://fsc.go.kr/no010101/85418?curPage=28). 실제 폰 수집(제안하기)으로 채워야 한다.
- 대부분 은행의 **앱 푸시 글 모양**(제목·본문 칸 배치)은 공개 자료가 없다. 2026-11 공개 저장소조차 "실제 앱 푸시 원문이 없어 공개 SMS 예시 모양으로 만들었다"고 적었다 — [Teongjang-app cards.ts](https://github.com/shinds-team7/Teongjang-app/blob/main/frontend/src/service/paymentNotifications/cards.ts).
- 카카오뱅크·토스뱅크·케이뱅크가 입출금 알림을 푸시만 주는지, 문자·알림톡 선택지가 있는지 공식 안내를 찾지 못했다.
- 신한·하나·IBK·카카오뱅크 앱의 '입출금 알림 켜는 메뉴 경로'는 출처를 못 찾았다(KB·우리·신한 인터넷뱅킹 중요거래통지만 확인).
- 지역 농·축협(상호금융) 문자 보낸 번호가 농협은행(15882100)과 같은지 확인하지 못했다.

---

## 2. 카드사 — 승인 문자 번호, 앱 푸시, 알림톡, 승인/취소 글 모양 (신용 vs 체크)

### Takeaway
카드 승인 알림은 **문자 월 300원(5만 원 이상은 무료인 곳 많음)**, **앱 푸시는 무료(KB Pay 확인)**, **카카오톡 알림톡은 2019년 신한카드부터** 도입됐다. 카드 앱 이름은 삼성카드 본 앱만 빼고 모두 확인했다. 승인 문자 모양은 2015~17년 카카오 공개 파서(BSD-3)의 시험 자료가 가장 좋은 공개 근거이고, 최신 모양은 수집이 필요하다.

### Cited Findings

**채널·요금**
- KB국민카드 카드사용알림: KB Pay 앱 PUSH **무료**, SMS **월 300원**(표에 "SMS(건당 5만원 이상)" 표기), 카카오톡 알림 채널도 목록에 있음. 대상: 신용·체크·KB국민 비씨. 알림 내용: 실시간 결제금액·승인내역·취소내역. 대표번호 1588-1688 — [KB국민카드](https://m.kbcard.com/SVC/DVIEW/MSBMCXHIASVC0026) (confirmed)
- 하나카드: 유료 이용알림 월 300원(월 1회 이상 전송 시), 5만 원 이상 이용은 무료 알림, 고객센터 1800-1111 — [하나카드](https://www.hanacard.co.kr/OPY15000000M.web?schID=pcd) (confirmed, 검색 요약 기준)
- 삼성카드(2021): 5만 원 이상 결제는 무료 SMS, 전체 알림은 월 300원(포인트 차감 기본), **SMS 또는 카카오톡 알림톡 선택**, 당시 앱 푸시 없음. 경로: 삼성카드 앱 메뉴 > 정기결제 > 카드이용 알림 > 바로알림 — [extrememanual](https://extrememanual.net/38027) (likely, 2021-06-21 글이라 지금은 푸시가 생겼을 수 있음)
- 카카오톡 알림톡 카드 결제 알림: 2019-02-11 신한카드가 처음 시작, 현대·삼성카드와 협의 중, 회원은 별도 동의 후 받음, 알림톡엔 기업 로고와 카카오 인증 마크가 붙음 — [카카오 보도자료](https://www.kakaocorp.com/page/detail/8651) (confirmed)
- 신용카드 문자의 '누적금액'은 일시불+할부+현금서비스 합계, 체크카드 문자는 누적이 아니라 실시간 결제금액이 표시됨 — [카드고릴라](https://www.card-gorilla.com/contents/detail/2513) (confirmed)
- 카드사 고객센터 번호(보낸 번호와 같은지는 미확인): 신한카드 1544-7000, 삼성카드 1588-8700 — [재경일보](https://news.jkn.co.kr/post/722721), [경남신문](https://knnews.co.kr/news/articleView.php?idxno=1112184); 롯데카드 1588-8100(롯데카드는 "고객센터(1588-8100) 외 번호로 전화 요구 안 함") — [보안뉴스](https://m.boannews.com/html/detail.html?idx=123331) (likely)
- NH농협카드는 농협카드앱과 NH pay를 'New NH pay'로 통합(2024-12 보도) — [뉴스핌](https://newspim.com/news/view/20241203000578) (confirmed). 다른 공개 저장소 주석은 "2025-03 통합"이라 적어 날짜가 엇갈림 — [Teongjang-app sources.ts](https://github.com/shinds-team7/Teongjang-app/blob/main/frontend/src/service/paymentNotifications/sources.ts)

**카드 앱 이름(package) — 2026-12-19 플레이 확인**

| 카드사 | 앱 | package | 확신 |
|---|---|---|---|
| 신한카드 | 신한 SOL페이 | `com.shcard.smartpay` | confirmed [play](https://play.google.com/store/apps/details?id=com.shcard.smartpay) |
| 삼성카드 | (본 앱) | 미확인 — 제3자 저장소는 `kr.co.samsungcard.mpocket`라 적지만 플레이 404 | unverified |
| 삼성카드 | 모니모(삼성금융통합앱) | `net.ib.android.smcard` | confirmed [play](https://play.google.com/store/apps/details?id=net.ib.android.smcard) |
| 현대카드 | 현대카드 | `com.hyundaicard.appcard` | confirmed [play](https://play.google.com/store/apps/details?id=com.hyundaicard.appcard) |
| KB국민카드 | KB Pay | `com.kbcard.cxh.appcard` | confirmed [play](https://play.google.com/store/apps/details?id=com.kbcard.cxh.appcard) |
| 롯데카드 | 디지로카 | `com.lcacApp` | confirmed [play](https://play.google.com/store/apps/details?id=com.lcacApp) |
| 하나카드 | 하나Pay | `com.hanaskcard.paycla` | confirmed [play](https://play.google.com/store/apps/details?id=com.hanaskcard.paycla) |
| 우리카드 | 우리WON카드 | `com.wooricard.smartapp` | confirmed [play](https://play.google.com/store/apps/details?id=com.wooricard.smartapp) |
| BC카드 | 페이북/ISP | `kvp.jjy.MispAndroid320` | confirmed [play](https://play.google.com/store/apps/details?id=kvp.jjy.MispAndroid320) |
| NH농협카드 | NH pay | `nh.smart.nhallonepay` | confirmed [play](https://play.google.com/store/apps/details?id=nh.smart.nhallonepay) |
| IBK카드 | IBK 카드 | `com.ibk.cdp` | confirmed [play](https://play.google.com/store/apps/details?id=com.ibk.cdp) |

**문자 보낸 번호 — 카드 (모두 오래된 공개 코드 근거)**

| 번호 | 카드사 | 근거(연도) | 확신 |
|---|---|---|---|
| 15776200 | 현대카드 | 카카오 파서 `CARD_MAP`(2015~17), NaverMoneySync(2012) | likely |
| 15776000 | 현대카드 | NaverMoneySync(2012) | likely(오래됨) |
| 18001111 | 하나카드 | 카카오 파서(2015~17) + 하나카드 고객센터 | likely |
| 16449999 | KB국민카드 | 카카오 파서(2015~17) | likely |
| 15881688 | KB국민카드 | NaverMoneySync(2012) + KB국민카드 대표번호 | likely |
| 15881788 | KB국민 체크카드 | 카카오 파서(2015~17) | likely |
| 15884000 | BC카드(농협BC·우리BC 등 BC망 카드) | 카카오 파서 '농협BC', NaverMoneySync 'BC'·'WOORI' | likely |
| 15661000 | 씨티카드 | 카카오 파서 | likely(씨티 소매금융 축소로 현재 사용 불명) |
| 15888700, 15888900 | 삼성카드 | NaverMoneySync(2012) | likely(오래됨) |
| 15888100 | 롯데카드 | NaverMoneySync(2012) + 롯데카드 고객센터 | likely |
| 15991155, 15881155 | 하나SK카드(옛) | NaverMoneySync(2012) | 역사 자료 |
| 15884560 | 현대백화점카드 | NaverMoneySync(2012) | 역사 자료 |
| 신한카드 | 신한카드 문자 번호는 출처 없음(1544-7000은 고객센터) | — | unverified |

출처: [kakao/credit-card-sms-parser](https://github.com/kakao/credit-card-sms-parser) (`lib/credit_card_sms_parser.rb`의 `CARD_MAP`), [beonit/NaverMoneySync README](https://github.com/beonit/NaverMoneySync)

**승인·취소 글 모양 (합성 예시, 2015~17 카카오 파서 시험 자료의 구조를 따름)** — [kakao 파서 test](https://github.com/kakao/credit-card-sms-parser/blob/master/test/test_credit_card_sms_parser.rb)
- 신한카드(한 줄): `[Web발신] 신한카드승인 홍*동(1*2*) 12/19 21:31 (일시불)39,500원 가나다호텔 누적688,800원`
- 현대카드(여러 줄): `[Web발신]` / `[현대카드]-승인` / `홍*동님` / `8,900원(일시불)` / `가나다마트` / `누적:354,220원` — 날짜·시각이 없음(받은 시각을 써야 함)
- KB국민카드 신용(여러 줄): `[Web발신]` / `KB국민카드 1*2*` / `홍*동님` / `12/19 09:30` / `2,200원` / `가나다편의점` / `누적 97,440원`
- KB국민 체크(여러 줄): `[Web발신]` / `KB국민체크(1*2*)` / `홍*동님` / `12/19 12:13` / `20,000원` / `가나다식당 사용`
- 삼성카드: `[Web발신]` / `삼성1카드승인1234` / `12/19 18:45` / `10,000원` / `일시불` / `가나다우동` (법인카드는 `잔액` 줄이 따로 옴)
- 하나카드(한 줄, 슬래시 구분): `[Web발신] 하나(1*2*)홍*동님 12/19 15:26 가나다편의점 일시불/3,500원/누적-4,645원`
- 농협BC(줄마다 마침표): `[Web발신]` / `농협BC(1*2*)홍*동님.` / `12/19 11:51.` / `일시불81,400원.` / `누적금액679,780원.` / `가나다버거 판교점`
- 씨티BC 체크: `[체크.승인]` / `22,000원` / `씨티BC(1*2*)홍*동님` / `12/19 12:34` / `가나다식당`
- **취소**: 승인과 같은 모양에 가맹점 뒤 `취소` (예: `가나다동물병원 취소`)
- **해외 승인**: `475.54(US$)` / `미국 GOOGLE * 승인` — 통화가 원이 아님
- 상호의 `(주)`, `주식회사` 머리말, 전각 공백(`\u3000`), 끝의 ` 사용` 같은 꼬리를 지워야 가맹점 이름이 나온다 — 같은 파서 lexer 규칙 (confirmed)

### Inferences
- `transaction.v1` 매핑: `direction` = 승인 → `out`(결제), 취소 → `refund`/`in` 성격(칸 정의 필요), `amount` = '누적·잔액' 바로 뒤가 아닌 금액 하나, `currency` = `KRW` 기본·`(US$)` 등은 외화, `counterparty` = 가맹점, `accountMask` = `1*2*` 카드 끝자리 가림, `balance` = 체크카드 잔액(있을 때만). 신용카드 '누적'은 잔액이 아니므로 `balance`에 넣으면 안 된다(별도 `cumulative` 칸 고려).
- 카드 레시피는 **신용/체크를 한 레시피 안에서 함께** 다루되, 체크카드는 은행 쪽에서도 "체크카드출금" 문자가 따로 올 수 있어(KB 예) 은행 레시피와 같이 켜면 같은 결제가 두 번 잡힌다 — 중복 거르기 필요.
- 무료 푸시가 있는 카드사(KB Pay 등)는 푸시 레시피를 기본으로 권한다. 삼성카드처럼 2021년엔 푸시가 없던 곳은 문자/알림톡 레시피가 필요하다.

### Gaps
- 2024~2026년 **카드 승인 문자·푸시의 최신 모양**은 공개 출처를 찾지 못했다(위 예시는 2015~17 모양).
- 신한카드·우리카드·NH농협카드·롯데카드·하나카드의 현재 **문자 보낸 번호**는 공식 확인 못 함.
- 삼성카드 본 앱의 안드로이드 package를 확인하지 못했다(플레이 검색에 모니모·삼성카드 쇼핑만 나옴).
- 어느 카드사가 지금 알림톡을 쓰는지(2019년 이후 현대·삼성 도입 여부), 알림톡 채널 이름이 무엇인지 확인 못 함.
- 신한카드 알림 수수료 200원 인하 기사가 검색 요약에 나왔지만 날짜·원문을 확인하지 못해 적지 않았다.

---

## 3. 간편결제·핀테크 — 토스, 카카오페이, 네이버페이, 페이코, 삼성페이(월렛)

### Takeaway
앱 이름은 모두 확인했지만 **"송금 받기·결제" 푸시의 글 모양을 보여 주는 공개 출처는 찾지 못했다.** 이들은 원문 전달(`message.v1`) 레시피로 시작하고, 모양을 모은 뒤 `transaction.v1` 해석을 더하는 것이 맞다.

### Cited Findings
- 앱 이름(2026-12-19 플레이 확인, 모두 confirmed): 토스 `viva.republica.toss` [play](https://play.google.com/store/apps/details?id=viva.republica.toss), 카카오페이 `com.kakaopay.app` [play](https://play.google.com/store/apps/details?id=com.kakaopay.app), 네이버페이 `com.naverfin.payapp` [play](https://play.google.com/store/apps/details?id=com.naverfin.payapp), PAYCO `com.nhnent.payapp` [play](https://play.google.com/store/apps/details?id=com.nhnent.payapp), 삼성 월렛 `com.samsung.android.spay` [play](https://play.google.com/store/apps/details?id=com.samsung.android.spay), 카카오톡 `com.kakao.talk` [play](https://play.google.com/store/apps/details?id=com.kakao.talk)
- 토스 알림은 설정 > 알림 > 서비스별 알림에서 관리, 알림을 오래 안 보면 발송이 줄거나 멈출 수 있음 — [토스 공지](https://toss.im/notices/25618) (confirmed)
- 카카오페이는 1년 이상 안 쓴 이용자에게 잔액 1원이라도 **카카오톡 알림톡**으로 알림(2026-10 보도) — 즉 카카오페이 알림 일부는 카카오페이 앱이 아니라 카카오톡으로 온다 — [경향신문](https://khan.co.kr/article/202610151200041) (confirmed, 검색 요약 기준)
- 금융위: 이용자 통지는 "앱 알림, 알림톡 등 공식 채널"로만 발송 — 같은 검색 결과 [경향신문](https://khan.co.kr/article/202610151200041) (likely)
- 공개 저장소(2026-11)는 토스·카카오뱅크·카카오페이·여러 은행 앱을 "지갑(WALLETS)" 출처로 묶고, `가맹점:`/`결제처:`/`이용처:`/`사용처:`/`상호:` 같은 이름표 줄에서 가맹점을 읽고 `이체|송금|인증|광고|취소|환불|해외|충전` 등이 들어간 알림은 버린다 — [Teongjang-app sources.ts](https://github.com/shinds-team7/Teongjang-app/blob/main/frontend/src/service/paymentNotifications/sources.ts) (라이선스 없음 — 코드 복사 불가, 아이디어만 참고)

### Inferences
- 간편결제 알림은 **송금 받기(입금)·결제(출금)·충전·적립·광고**가 같은 앱에서 섞여 온다. 레시피는 "송금 받기"와 "결제"를 나눠 켜게 하고, 광고·혜택 알림은 기본으로 거르는 단어 목록이 필요하다.
- 토스는 토스뱅크·토스증권·토스페이·송금이 모두 `viva.republica.toss` 한 앱이라 **앱 이름만으로는 은행/증권/결제를 가를 수 없다** — 제목·본문 단어로 나눠야 한다.

### Gaps
- 토스 "송금 받기", 카카오페이 "송금 받기", 네이버페이 결제, 페이코 결제, 삼성 월렛 결제 알림의 **제목·본문 실제 모양**을 보여 주는 공개 출처를 찾지 못했다(토스 공식 글·검색 모두 없음).
- 삼성 월렛(삼성페이) 결제 시 알림이 월렛 앱에서 오는지 카드사 앱에서만 오는지 확인 못 함.

---

## 4. 증권(체결 알림)·보험·대출(납입·자동이체 출금 알림) — 간단히

### Takeaway
증권 체결 알림은 **앱 푸시·카카오톡 알림톡(+실패 시 SMS)·SMS** 가 섞여 쓰이고, 최소한 KB증권은 무료로 안내된다. 앱 이름은 주요 증권사 모두 확인. 보험·대출 납입/자동이체 출금 알림은 이번 조사에서 공개 출처를 거의 못 찾았다.

### Cited Findings
- 한국투자증권: 체결 시 종목명·체결 단가·수량·계좌 정보·주문 번호가 든 **카카오 알림톡**이 가고, 알림톡 실패 대비로 문자를 함께 씀 — [bizgo 블로그](https://blog.bizgo.io/inside/stock-collection-trend-and-notification-strategy/) (likely, 문자 발송 대행사 글)
- KB증권: 체결 알림을 앱 푸시·SMS·이메일 중 선택, 무료, 장 끝까지 미체결이면 카카오톡 알림 — [extrememanual](https://extrememanual.net/38103) (likely)
- 키움증권: 적립식 자동주문 알림을 SMS 또는 카카오톡으로 신청하는 화면이 있음 — [키움증권](https://www.kiwoom.com/h/domestic/auto/VStockAutoTransRegView) (confirmed, 검색 요약 기준)
- 알림톡은 기업 비용 기준 건당 최저 10.74원으로 SMS보다 30% 이상 싸다는 업계 주장 — [bizgo](https://blog.bizgo.io/?p=2627) (likely, 판매자 측 자료)
- 증권 앱 이름(2026-12-19 플레이 확인, 모두 confirmed): 키움 영웅문S# `com.kiwoom.heromts` [play](https://play.google.com/store/apps/details?id=com.kiwoom.heromts), 미래에셋증권 MAPS `com.miraeasset.trade` [play](https://play.google.com/store/apps/details?id=com.miraeasset.trade), 삼성증권 mPOP `com.samsungpop.android.mpop` [play](https://play.google.com/store/apps/details?id=com.samsungpop.android.mpop), 한국투자증권 `com.truefriend.neosmartarenewal` [play](https://play.google.com/store/apps/details?id=com.truefriend.neosmartarenewal), 나무증권-NH투자증권 `com.wooriwm.txsmart` [play](https://play.google.com/store/apps/details?id=com.wooriwm.txsmart), NH투자증권 N2 `com.wooriwm.mugsmart` [play](https://play.google.com/store/apps/details?id=com.wooriwm.mugsmart), 신한 SOL증권 `com.shinhaninvest.nsmts` [play](https://play.google.com/store/apps/details?id=com.shinhaninvest.nsmts), 토스증권 = 토스 앱 `viva.republica.toss` [App Store 설명](https://apps.apple.com/jp/app/id839333328)
- 기타: 어카운트인포(금융결제원 계좌통합관리) `com.kftc.payinfo.android` [play](https://play.google.com/store/apps/details?id=com.kftc.payinfo.android) (confirmed)

### Inferences
- 증권 체결은 `transaction.v1`(입출금)과 모양이 달라(종목·수량·단가·매수/매도) 별도 표준 모양(예: `trade.v1`)이 필요하거나, 처음엔 `message.v1` 원문 전달로 둔다.
- 체결 알림이 **카카오톡 알림톡**으로 오는 증권사는 `com.kakao.talk` + 채널 이름 거르기 레시피가 필요하다(8장 주의점 참고).

### Gaps
- 키움·미래에셋·삼성·NH·토스증권의 체결 알림 글 모양, 무료 여부, 보낸 번호는 공식 출처를 찾지 못했다.
- 보험료 납입·대출 이자 납입·자동이체 출금 알림의 채널과 모양은 출처를 찾지 못했다(은행 SMS 통지의 '자동이체 포함/제외' 선택지만 SC제일은행에서 확인 — 1장).

---

## 5. 가맹점(사장님) 쪽 금융 알림 — 카드 매출, PG 정산, 배달앱 정산, 세금계산서

### Takeaway
사장님 폰으로 오는 매출·정산 알림은 주로 **제3자 앱(캐시노트·카카오페이 사장님플러스·오늘얼마)과 배달앱 사장님 앱**의 푸시, 그리고 **카카오톡 메시지**다. 앱 이름은 모두 확인했지만, 알림 글 모양과 '정산 입금 알림'의 존재는 공개 출처로 거의 확인되지 않았다. 홈택스는 공급받는자에게 세금계산서 발급을 문자/카톡으로 알리는 기본 기능을 확인하지 못했다.

### Cited Findings
- 캐시노트: 카드 매출 전표 누락·정산 금액을 **매일 카카오톡 메시지**로 알려 주고 일간 매출 분석은 무료(2018 기사); 2017년엔 앱 없이 카카오톡만으로 이용 — [ZDNet 2018](https://zdnet.co.kr/view/?no=20180706133934) (likely, 오래됨). 현재 앱 설명: 카드 매출 입금 정보·누락·보류 관리 — [App Store 캐시노트](https://apps.apple.com/KR/app/id1459090715) (confirmed)
- 카카오페이 사장님플러스: "어제 매출, 오늘 입금예정, 미입금액"을 매일 앱으로 — [App Store](https://apps.apple.com/kr/app/%EC%B9%B4%EC%B9%B4%EC%98%A4%ED%8E%98%EC%9D%B4-%EC%82%AC%EC%9E%A5%EB%8B%98%ED%94%8C%EB%9F%AC%EC%8A%A4/id1519181844?l=en-GB) (confirmed)
- 오늘얼마: 여신금융협회 간편연동 후 카드 입금예정 금액 표시(참고용, 실제 입금과 1~2영업일 차이 가능) — [오늘얼마 도움말](https://docs.channel.io/todayhelpcenter/ko/articles/%EC%B9%B4%EB%93%9C-%EC%8A%B9%EC%9D%B8%EC%B9%B4%EB%93%9C-%EC%9E%85%EA%B8%88-%EC%98%88%EC%A0%95-%EC%83%81%EC%84%B8-%EB%82%B4%EC%97%AD%EC%9D%84-%ED%99%95%EC%9D%B8%ED%95%98%EC%84%B8%EC%9A%94-bdaf1a1d) (confirmed)
- 여신금융협회 카드매출 통합조회: 카드사별 승인·매입·입금 내역을 한곳에서(2010 개설, 2013 앱) — [이투데이 2013](https://www.etoday.co.kr/news/view/301623) (likely, 오래됨; 알림 기능은 확인 못 함)
- 쿠팡이츠 사장님 앱: 정산 정보 확인·정산 금액 인출, 푸시는 "주문 안내 및 정보 제공" 용도로 안내 — [App Store 쿠팡이츠 사장님](https://apps.apple.com/us/app/%EC%BF%A0%ED%8C%A1%EC%9D%B4%EC%B8%A0-%EC%82%AC%EC%9E%A5%EB%8B%98/id1459484517?l=ko) (confirmed)
- 홈택스: 세금계산서 발급 경로(계산서·영수증·카드 > 전자(세금)계산서 발급)는 확인되나, 공급받는자 문자/카톡 알림 설정은 홈택스 기본 기능으로 확인 안 됨; 카카오톡 알림은 제3자 서비스(볼타) 기능 — [볼타](https://bolta.io/insight/tax-invoice-alert-flow) (검색 요약 기준)
- 사장님 앱 이름(2026-12-19 플레이 확인, 모두 confirmed): 캐시노트 `cashnote.com.albatross` [play](https://play.google.com/store/apps/details?id=cashnote.com.albatross), 카카오페이 사장님플러스 `com.kakaopay.biz` [play](https://play.google.com/store/apps/details?id=com.kakaopay.biz), 오늘얼마 `com.okpos.merchant` [play](https://play.google.com/store/apps/details?id=com.okpos.merchant), 배민사장님 `com.woowahan.baeminorder` [play](https://play.google.com/store/apps/details?id=com.woowahan.baeminorder), 쿠팡이츠 사장님 `com.coupang.mobile.eats.merchant` [play](https://play.google.com/store/apps/details?id=com.coupang.mobile.eats.merchant), 요기요 사장님 `kr.co.yogiyo.owner` [play](https://play.google.com/store/apps/details?id=kr.co.yogiyo.owner), 땡겨요 주문접수 `com.shinhan.o2o.store` [play](https://play.google.com/store/apps/details?id=com.shinhan.o2o.store), 토스 사장님(포스) `com.tossplace.app.release` [play](https://play.google.com/store/apps/details?id=com.tossplace.app.release), 토스 비즈니스 `im.toss.business` [play](https://play.google.com/store/apps/details?id=im.toss.business), 네이버 스마트스토어센터 `com.navercorp.ncp.sell` [play](https://play.google.com/store/apps/details?id=com.navercorp.ncp.sell), 쿠팡 윙 판매자센터 `com.coupang.wing` [play](https://play.google.com/store/apps/details?id=com.coupang.wing), 국세청 홈택스 `kr.go.nts.android` [play](https://play.google.com/store/apps/details?id=kr.go.nts.android)
- 무통장입금 자동확인 서비스(뱅크다)는 입금자명·금액이 주문과 다르면 자동 처리되지 않아 수동 처리 필요 — [뱅크다 안내](https://docs.channel.io/campaignus/ko/articles/2d1ab9b2-%EB%B1%85%ED%81%AC%EB%8B%A4-%EC%9E%90%EB%8F%99-%EC%9E%85%EA%B8%88%ED%99%95%EC%9D%B8-%EC%84%9C%EB%B9%84%EC%8A%A4-%EC%8B%9C%EC%9E%91%ED%95%98%EA%B8%B0) (confirmed)

### Inferences
- 사장님 레시피의 핵심 수요는 여전히 **"은행 입금 알림 → 주문 자동 확인"**(입금바로가 하는 일)이고, 그다음이 **배달앱·오픈마켓 주문/정산 알림 → 내 장부/시트**다.
- 캐시노트처럼 **카카오톡으로 오는** 매출 리포트는 `com.kakao.talk` + 채널 이름 거르기로 잡아야 한다.
- PG(토스페이먼츠·KG이니시스·NICE) 정산 알림은 사장님 폰보다 **이메일·관리자 웹·웹훅**으로 주는 경우가 많을 것으로 보이며(출처 없음, 추정), 이 앱의 레시피 대상 우선순위는 낮다.

### Gaps
- PG사(토스페이먼츠·KG이니시스·NICE페이먼츠) 정산 알림이 폰 문자/푸시로 오는지 공개 출처를 찾지 못했다.
- 배민사장님·쿠팡이츠·요기요·땡겨요의 **정산 입금 푸시**가 있는지, 글 모양이 어떤지 확인 못 함.
- 여신금융협회 카드매출조회 앱의 현재 package와 알림 기능을 찾지 못했다.
- 스마트스토어센터·쿠팡 윙 주문/정산 알림 모양은 확인 못 함(금융보다는 '주문 알림' 레시피 영역 — 다른 조사와 겹침).

---

## 6. 레시피 씨앗이 될 공개 소스 한국 은행/카드 문자 파서 (GitHub)

### Takeaway
쓸 만한 공개 파서는 **카카오의 `credit-card-sms-parser`(BSD-3, 2017년 보관 처리)** 하나가 사실상 유일하다. 나머지는 오래되었거나(2010~2012) **라이선스가 없어** 코드 복사는 안 되고 형식 참고만 가능하다. 한국 은행 문자 파서는 공개 저장소에서 찾지 못했다.

### Cited Findings
| 저장소 | 라이선스 | ★ | 마지막 push | 내용 | 쓸 수 있는가 |
|---|---|---|---|---|---|
| [kakao/credit-card-sms-parser](https://github.com/kakao/credit-card-sms-parser) | BSD-3-Clause | 75 | 2017-04-10 (archived, "[DEPRECATED]") | Ruby lexer. 카드 결제 문자를 금액·누적·잔액·가맹점·카드·날짜로. `CARD_MAP` 6개 번호, 시험 자료 18건 내외(현대·하나·KB·KB체크·삼성·KEB하나·씨티BC·농협BC·신한·취소·해외) | **형식·번호 참고 + 시험 자료 모양 재작성 가능**(BSD-3는 저작권 표시만 지키면 상업 이용 가능). 단, 시험 자료에 실제 이름 일부가 있어 그대로 옮기면 안 됨 |
| [beonit/NaverMoneySync](https://github.com/beonit/NaverMoneySync) | 없음 | 10 | 2012-07-04 | 안드로이드 카드 문자 → 네이버 가계부. README에 카드·은행 보낸 번호 약 25개 | 번호 목록만 '사실'로 참고(코드 복사 불가) |
| [svenhenrik/Card-Life](https://github.com/svenhenrik/Card-Life) | 없음 | 2 | 2010-07-14 | KB카드 문자 수집 | 너무 오래됨 |
| [shinds-team7/Teongjang-app](https://github.com/shinds-team7/Teongjang-app) | 없음 | 3 | 2026-12-19 | React Native 가계부. 카드사 9곳 알림 파서, 은행·지갑 앱 package 목록, 취소·해외·인증번호 거르기 | 최신 package 목록 교차 확인용. 라이선스 없어 코드 복사 불가. 스스로 "실제 앱 푸시 원문이 없어 공개 SMS 예시로 만들었다"(2026-11-14)고 밝힘 |
| [sunnypop424/account-book](https://github.com/sunnypop424/account-book) | 없음 | 0 | 2026-06-15 | Kotlin 가계부, `PaymentParserTest.kt` | 참고만 |
| [GangEunzzang/MoneyMinder](https://github.com/GangEunzzang/MoneyMinder) | 없음 | 2 | 2026-12-17 | `parse.fixtures.ts` | 참고만 |
| [boostcamp-2020/Project16-A-Account-Book](https://github.com/boostcamp-2020/Project16-A-Account-Book) | 없음 | 40 | 2021-07-03 | 가계부(채팅형 입력에 카드 문자 예) | 참고만 |
| [pppscn/SmsForwarder](https://github.com/pppscn/SmsForwarder) | BSD-2-Clause | 29,670 | 2026-12-19 | 중국 문자·알림 전달기(한국 은행 규칙 없음) | 엔진 설계 참고(다른 조사 영역) |

(★·날짜·라이선스는 2026-12-19 GitHub API로 확인)

- 2014년 국내 논문도 "보낸 번호로 카드사 확인 → 패턴 분석" 구조의 카드 문자 가계부 앱을 다룸 — [koreascience](https://koreascience.kr/article/CFKO201421553668685.pdf) (confirmed)

### Inferences
- 레시피 시험 자료는 카카오 파서의 **구조**(줄바꿈/한 줄, 마침표 꼬리, 슬래시 구분, `(US$)`, `취소`)를 본떠 **새 합성 예시**로 쓰면 저작권·개인정보 모두 안전하다.
- 한국 은행 문자 파서의 공개 기준이 없다는 점 자체가 이 프로젝트 레시피 목록의 자리다(입금바로 농협·국민·우리·기업 규칙이 사실상 첫 공개 자료가 됨).

### Gaps
- GitHub 코드 검색은 한도(분당 10회) 때문에 몇 개 낱말만 찾았다. "체크카드출금", "입금 잔액" 같은 낱말로 더 찾으면 은행 문자 파서가 더 있을 수 있다.
- 공개 가계부 앱(편한가계부·뱅크샐러드 등)의 문자 규칙은 닫힌 코드라 볼 수 없었다.

---

## 7. 공식 API 대안(오픈뱅킹·마이데이터)과 개인·소상공인이 여전히 문자·푸시 전달을 쓰는 까닭

### Takeaway
오픈뱅킹은 **은행과 핀테크 기업(전자금융업자 등)** 만 이용기관이 될 수 있고 보안 점검을 거쳐야 하며(2025-10 이용기관 138곳), 마이데이터는 **허가제(최소 자본금 5억 원 등)** 다. 개인·작은 가게는 직접 쓸 수 없고, 쓰려면 유료 중개 API나 유료 입금확인 서비스를 써야 한다. 반면 은행·카드 **앱 푸시는 무료**, 문자는 월 300~900원이라 폰에서 알림을 전달하는 방식이 가장 싸고 문턱이 낮다.

### Cited Findings
- 오픈뱅킹 이용 대상: 은행(제공 기관), 핀테크 기업(전자금융업자·전자금융보조업자·핀테크 업종). 사행·부도·불법 모델·자격 미달 기업 제외, 재무건전성·보안 요건, 핀테크 서비스 취약점 점검(이용 전)과 이용기관 보안 점검(이용 전·정기) — [금융위원회 2019](https://www.fsc.go.kr/po010103/73746) (confirmed, 오래됨)
- 오픈뱅킹 순등록계좌 258백만좌, 순이용자 39백만 명, **이용기관 138개사('25.10 기준)** — [금융위원회](https://www.fsc.go.kr/no010101/85688?curPage=15) (confirmed)
- 마이데이터(본인신용정보관리업) 허가 요건: 최소 자본금 5억 원, 물적설비, 주요 출자자, 사업계획 타당성 등 — [금융위원회](https://fsc.go.kr/no010101/74324?curPage=77) (confirmed, 2020년 자료). 허가 없이 영업하면 5년 이하 징역 또는 5천만 원 이하 벌금 — [nepla](https://www.nepla.ai/wiki/it-정보-방송통신/개인정보-위치정보-신용정보/늘어나는-마이데이터-사업자위한-마이데이터-사업-관련-규제-및-법령-rv5n72m158zm) (likely)
- 개인이 거래내역을 시트로 받는 대안으로 Apps Script + CODEF API(유료 중개) 사례 — [gpters](https://www.gpters.org/nocode/post/automate-bankbook-depositwithdrawal-inquiry-lZa46bNjxMDoyJu) (likely)
- 비용 비교 근거: 은행 앱 푸시 무료·SMS 월 800~900원(1장), 카드 앱 푸시 무료·SMS 월 300원(2장) — [KB국민카드](https://m.kbcard.com/SVC/DVIEW/MSBMCXHIASVC0026), [하나은행](https://www.kebhana.com/cont/info/info01/info0109/index.jsp), [SC제일](https://www.standardchartered.co.kr/np/kr/cms/pl/wb/SmsService.jsp)

### Inferences
- "내 계좌 입금을 내 서버로"를 원하는 개인·작은 쇼핑몰은 오픈뱅킹·마이데이터 자격이 없다 → **폰 알림 전달이 거의 유일한 무료·즉시 방법**이다. 이것이 한국 금융 레시피 수요의 핵심 근거다.
- 다만 폰 전달은 폰이 꺼지거나 앱이 잠들면 빠진다. 레시피 안내에 "중요한 입금은 은행 앱으로 다시 확인"(하나·SC 안내와 같은 취지)을 넣어야 한다.

### Gaps
- 2026년 현재 오픈뱅킹 조회 수수료 금액, CODEF·쿠콘 등 중개 API의 가격, 뱅크다·페이액션 같은 입금확인 서비스 요금을 확인하지 못했다.

---

## 8. 주의점 — 카카오톡 알림톡 거르기, Android 15 OTP 가림, 인증번호 제외

### Takeaway
알림톡은 **카카오톡 앱(`com.kakao.talk`)의 알림**으로 들어오므로 앱 이름만으로는 은행·카드·택배·광고를 가를 수 없고 **알림 제목(채널 이름 추정)·본문 단어**로 걸러야 한다(실제 기기 확인 필요). Android 15부터는 일회용 인증번호가 든 알림을 **신뢰되지 않은 알림 리스너에게 가려서** 준다. 인증번호·OTP 알림은 레시피에서 기본 제외가 맞다.

### Cited Findings
- 알림톡에는 발신 기업/서비스 로고와 카카오 인증 마크가 붙고, 받는 사람은 별도 동의 후 받음 — [카카오 2019](https://www.kakaocorp.com/page/detail/8651) (confirmed). 은행·증권사는 알림톡으로 피싱 예방 안내도 보냄, 2023-05 일간 발송 최대 1억 건 — [카카오 2024-01-12](https://www.kakaocorp.com/page/detail/10865) (confirmed)
- 신한은행 예: 같은 통지가 카카오톡(1599-8000) 실패 시 30초 뒤 SMS(1577-8000)로 다시 옴 — [신한](https://shinhangroup.com/kr/archive/insight/extend/detail/33041) (confirmed)
- 안드로이드 알림 글은 `extras`의 `android.title`, `android.text`, `android.bigText`, `android.subText`로 읽는 것이 일반적이지만, 카카오톡이 어느 칸에 채팅방·채널 이름을 넣는지는 버전·알림 모양에 따라 다를 수 있어 **기기에서 직접 확인해야** 함 — [안드로이드 문서](https://developer.android.com/reference/android/service/notification/NotificationListenerService), 국내 블로그 [majg.tistory](https://majg.tistory.com/m/95), [codingbyjhyunn](https://codingbyjhyunn.tistory.com/81) (likely)
- Android 15: OTP가 든 알림을 "민감한 알림"으로 보고, 알림 접근 권한이 있어도 신뢰되지 않은 앱에는 가린다. 예외는 `RECEIVE_SENSITIVE_NOTIFICATIONS` 권한(보호 수준 `role|signature` — 시스템 서명·특정 역할 앱만) — [Android Authority](https://www.androidauthority.com/android-15-sensitive-notifications-3416414), [Android Authority 2FA](https://androidauthority.com/android-15-two-factor-authentication-codes-3492585) (likely, 공식 문서 대신 2차 보도)
- KDE Connect는 Android 15에서 OTP 알림 본문이 "Sensitive notification content hidden"으로 바뀌어 못 받는 문제를 보고 — [KDE Bug 495146](https://bugs.kde.org/show_bug.cgi?id=495146), [KDE Bug 497676](https://bugs.kde.org/show_bug.cgi?id=497676) (confirmed)
- 공개 저장소는 카드 알림에서 `승인번호|인증번호|OTP|한도초과|잔액부족|취소|해외|광고|https?://` 같은 단어가 있으면 기록하지 않는 보수적 거르기를 씀 — [Teongjang-app cards.ts](https://github.com/shinds-team7/Teongjang-app/blob/main/frontend/src/service/paymentNotifications/cards.ts) (아이디어 참고)
- 금융위: 발신번호는 조작될 수 있다(스미싱 경보) — [금융위원회](https://fsc.go.kr/no010101/85418?curPage=28) (confirmed)

### Inferences
- 알림톡 레시피 모양 제안: `source: push`, `package: com.kakao.talk`, `titleEquals: ["신한카드", …]`(채널 이름 — 기기 확인 전엔 unverified), `bodyContains: ["승인"]`. 채팅방 이름과 채널 이름이 같은 칸에 올 수 있어, **이용자가 같은 이름의 개인 단톡방을 두면 잘못 잡힐 위험**이 있다 → 본문 모양(정규식)까지 맞아야 보내는 '엄격 모드'를 기본으로.
- 발신번호는 조작될 수 있으므로, 받는 서버는 문자 출처만 믿지 말고 은행 앱/장부와 맞춰 보는 것이 좋다(입금 자동확인의 안전장치).
- **모든 한국 금융 레시피에 공통 제외 목록**: `인증번호`, `인증 번호`, `OTP`, `본인확인`, `승인번호`(카드 승인번호와 구분 필요), `비밀번호`, `[국외발신]`·`[국제발신]`(스미싱 흔한 머리말 — 출처 없음, 추정), URL 포함 글. Android 15의 가림과 별개로, 이 앱이 인증번호를 남의 서버로 보내지 않게 하는 것이 안전 원칙과 맞다.
- 입금 문자에도 'OTP'로 오인될 숫자열이 있을 수 있으나, Android 15 가림은 **알림 리스너**에만 해당하고 문자를 직접 읽는 경로(SMS 수신)는 별개다 — 이 점은 다른 조사(권한·플레이 정책)와 맞춰 확인 필요.

### Gaps
- 카카오톡 알림톡 알림의 실제 `android.title`이 채널 이름인지(그리고 `subText`에 무엇이 들어가는지) 공개 출처로 확인하지 못했다 — 실제 기기 로그가 필요하다.
- Android 15의 OTP 판별이 은행 입금 알림(숫자 많은 글)을 잘못 가리는지, 삼성 One UI에서 어떻게 동작하는지 확인 못 함.
- 알림톡 수신을 꺼 둔 사람에게 은행·카드가 SMS로 대신 보내는지(신한 외) 확인 못 함.

---

## 9. 한국 금융 레시피 우선순위 top-15 (예상 수요 순)

### Takeaway
수요는 **① 사장님의 은행 입금 확인 → ② 개인 가계부용 카드 승인 → ③ 인터넷은행·간편결제 → ④ 사장님 매출·배달·오픈마켓 → ⑤ 증권·상호금융·보안 알림** 순으로 본다. 앱 푸시(무료)를 기본, 문자(유료 서비스 이용자)·알림톡을 보조 출처로 둔다.

### Cited Findings
- 근거 요약: 앱 푸시 무료·문자 유료(1·2장 출처), 개인·소상공인은 오픈뱅킹·마이데이터 이용 불가(7장 출처), 무통장입금 자동확인 서비스 수요 존재 — [뱅크다](https://docs.channel.io/campaignus/ko/articles/2d1ab9b2-%EB%B1%85%ED%81%AC%EB%8B%A4-%EC%9E%90%EB%8F%99-%EC%9E%85%EA%B8%88%ED%99%95%EC%9D%B8-%EC%84%9C%EB%B9%84%EC%8A%A4-%EC%8B%9C%EC%9E%91%ED%95%98%EA%B8%B0), [크몽 입금 알림 자동화 의뢰](https://kmong.com/gig/840082); 카드 문자 가계부 수요 — [kakao 파서](https://github.com/kakao/credit-card-sms-parser), [Teongjang-app](https://github.com/shinds-team7/Teongjang-app)

### Inferences
| # | 레시피 id(제안) | 쓰는 사람 | 채널 | 출처(보낸 번호·앱) | 결과 모양 | 준비 상태 |
|---|---|---|---|---|---|---|
| 1 | `kr.bank.deposit` (은행 입금 → 주문 확인) | 쇼핑몰·공방·학원·작은 가게 | 문자 + 앱 푸시 | 15882100·15889999/16449999·15885000·15662566 + `nh.smart.nhcok`·`com.kbstar.kbbank`·`com.wooribank.smart.npib` | `transaction.v1` (in만) | 입금바로 규칙 있음 → 바로 |
| 2 | `kr.bank.txn.push.major` (시중은행 입출금 푸시) | 개인 가계부·사장님 | 앱 푸시(무료) | `com.shinhan.sbanking`, `com.hanabank.oqf`(+`com.kebhana.hanapush`), `com.ibk.android.ionebank`, `com.nonghyup.nhallonebank`, `nh.smart.banking`, `com.scbank.ma30` | `transaction.v1` | 원문 먼저, 모양 수집 필요 |
| 3 | `kr.bank.txn.internet` (카카오뱅크·토스뱅크·케이뱅크) | 20~40대 개인, 1인 사업자 | 앱 푸시 | `com.kakaobank.channel`, `viva.republica.toss`, `com.kbankwith.smartbank` | `transaction.v1` | 모양 수집 필요(토스는 은행/증권/결제가 한 앱) |
| 4 | `kr.card.approval.push` (카드 승인 푸시) | 개인 가계부, 가족 지출 공유 | 앱 푸시(무료) | `com.shcard.smartpay`, `com.kbcard.cxh.appcard`, `com.hyundaicard.appcard`, `com.lcacApp`, `com.hanaskcard.paycla`, `com.wooricard.smartapp`, `kvp.jjy.MispAndroid320`, `nh.smart.nhallonepay`, `com.ibk.cdp` | `transaction.v1` (out/취소) | 모양 수집 필요 |
| 5 | `kr.card.approval.sms` (카드 승인 문자) | 개인 가계부(문자 쓰는 중장년) | 문자 | 15776200·18001111·16449999·15881688·15881788·15884000·15888100·15888700 (likely) | `transaction.v1` | 2015~17 모양 기반 초안 가능 |
| 6 | `kr.bank.txn.sms.major` (시중은행 입출금 문자 — 신한·하나·SC 포함 확장) | 문자 유료 서비스 쓰는 사장님 | 문자 | 15778000·15991111·15881599 (likely) + 1번 번호 | `transaction.v1` | 번호 확인·모양 수집 필요 |
| 7 | `kr.card.approval.kakao` (카드 결제 알림톡) | 알림톡으로 받는 카드 회원 | 카카오톡 | `com.kakao.talk` + 채널 이름(예: 신한카드) | `transaction.v1` | 채널 이름·칸 기기 확인 필요 |
| 8 | `kr.easypay.receive` (토스·카카오페이 송금 받기) | 개인 간 송금 받는 1인 판매자, 모임 총무 | 앱 푸시 + 카카오톡 | `viva.republica.toss`, `com.kakaopay.app`, `com.kakao.talk` | `transaction.v1` (in) | 모양 출처 없음 → 원문부터 |
| 9 | `kr.easypay.payment` (네이버페이·페이코·삼성월렛 결제) | 개인 가계부 | 앱 푸시 | `com.naverfin.payapp`, `com.nhnent.payapp`, `com.samsung.android.spay` | `transaction.v1` (out) | 모양 출처 없음 |
| 10 | `kr.merchant.cardsales` (카드 매출·입금예정 리포트) | 오프라인 가게 사장님 | 앱 푸시 + 카카오톡 | `cashnote.com.albatross`, `com.kakaopay.biz`, `com.okpos.merchant`, `com.tossplace.app.release`, `com.kakao.talk`(캐시노트 채널) | `message.v1` (요약 리포트) | 원문 전달로 충분 |
| 11 | `kr.delivery.owner` (배달앱 주문·정산 알림) | 음식점 사장님 | 앱 푸시 | `com.woowahan.baeminorder`, `com.coupang.mobile.eats.merchant`, `kr.co.yogiyo.owner`, `com.shinhan.o2o.store` | `message.v1` (주문은 다른 모양 필요) | 원문부터 |
| 12 | `kr.openmarket.seller` (스마트스토어·쿠팡 판매 알림) | 온라인 판매자 | 앱 푸시 | `com.navercorp.ncp.sell`, `com.coupang.wing` | `message.v1` | 원문부터(주문 레시피 조사와 합칠 것) |
| 13 | `kr.mutual.txn` (새마을금고·신협·지역농축협·우체국·수협·저축은행) | 지방 소상공인·고령층 | 앱 푸시 + 문자 | `com.smg.spbs`, `kr.co.cu.onbank`, `nh.smart.nhcok`, `com.epost.psf.sdsi`, `com.suhyup.psmb`, `com.sbi.saidabank`, `com.cabsoft.oksavingbank`, `kr.co.welcomebank.omb`, `kr.or.sbbank.plus` | `transaction.v1` | 번호·모양 수집 필요 |
| 14 | `kr.regional.txn` (부산·경남·iM·광주·전북·제주) | 지역 사장님 | 앱 푸시(부산·경남은 별도 알림 앱) | `kr.co.bnkbank.push.customer`, `kr.co.busanbank.mbp`, `com.knb.bsp`, `com.knb.psb`, `kr.co.dgb.dgbm`, `com.kjbank.asb.pbanking`, `kr.co.jbbank.privatebank`, `com.jejubank.smartnew` | `transaction.v1` | 모양 수집 필요 |
| 15 | `kr.securities.fill` (증권 체결 알림) | 개인 투자자(기록·알림 봇) | 앱 푸시 + 카카오톡 알림톡 | `com.kiwoom.heromts`, `com.miraeasset.trade`, `com.samsungpop.android.mpop`, `com.truefriend.neosmartarenewal`, `com.wooriwm.txsmart`, `com.shinhaninvest.nsmts`, `viva.republica.toss` | `message.v1` (→ 나중에 `trade.v1`) | 원문부터 |

- 덧붙여 검토할 후보(16위 이하): 은행·카드 **보안 통지**(중요거래·해외 승인 → 가족 공유), **자동이체 출금·보험료·대출이자 납입** 알림, 홈택스·세금 고지(카카오톡 전자고지) 알림.
- 공통 규칙: 모든 레시피에 8장의 **인증번호·OTP 제외 목록**과 **같은 거래 두 번 거르기**(문자+푸시+알림톡이 동시에 올 수 있음)를 기본으로 켠다.

### Gaps
- 순위는 공개 수요 자료(설문·다운로드 수)가 아니라 비용 구조·대체 수단 부재·기존 서비스 존재에서 추론한 것이다. 은행 앱별 이용자 수, 카드사별 점유율 같은 수치로 다시 매길 필요가 있다.
- 3·4·7~15번은 **실제 알림 원문 모양이 없다**. 앱의 '시험대 화면'과 '레시피로 제안하기'로 합성 예시를 모으는 것이 첫 작업이다.
