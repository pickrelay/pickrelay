# 한국 — 커머스·택배·판매자·가게 사장님 알림 레시피 조사 (2026-12-19 기준)

조사 방법 메모
- 안드로이드 패키지 이름은 **2026-12-19에 `play.google.com/store/apps/details?id=...&hl=ko&gl=KR` 페이지를 직접 받아** 앱 제목·개발사·설명 문구·업데이트 날짜를 확인한 것만 "확인됨"으로 적었다. 설명 문구 인용은 같은 페이지의 "앱 정보" 본문에서 그대로 옮긴 것이다(괄호 안 날짜 = Play에 표시된 마지막 업데이트 날짜).
- 택배사 공식 FAQ(롯데·한진·로젠)는 자동 조회가 막히거나 찾을 수 없었다. 그 부분은 Play 설명·우체국 화면 문구(검색 결과 발췌)·언론·블로그로 채웠고 신뢰도를 따로 적었다.
- 알림 문구 예시는 모두 **합성(가짜) 예시**다. 실제 문구는 기기에서 캡처해 확인해야 한다.
- 오래된 자료는 연도를 붙였다.

---

## 질문 1. 택배조회 — 계약자(발송인) 폰이 건별 상태 알림을 받을 수 있나? 받는 사람은 무엇을 받나?

### Takeaway
택배사의 배송 상태 알림(알림톡·문자)은 기본적으로 **운송장에 적힌 '받는 분' 휴대폰 번호**로 간다. 발송인이 받는 알림은 (가) 택배사 앱으로 **개인이 직접 예약한 건**의 앱 푸시, (나) 우체국 창구 소포의 **'발송인 문자수신' 선택(배달완료)**, (다) 편의점 택배 앱의 접수~배송완료 푸시 정도이고, **롯데택배 계약자가 매일 수십~수백 건을 보낼 때 건별 상태를 폰 알림으로 받는 공식 기능은 찾지 못했다.** 대량 발송인에게는 폰 알림 전달보다 **택배 조회 API**(스윗트래커·우체국 공공 API 같은 서비스)나 판매 플랫폼의 자동 배송추적이 맞다. 반대로 **개인 수령인용 "내 택배 도착 기록"** 레시피는 알림톡·문자·택배앱 푸시가 모두 폰에 오므로 매우 잘 맞는다.

### Cited Findings

**택배사 앱 (발송인·수령인 기능) — Play 설명 기준, 2026-12-19 확인**
- CJ대한통운 오네(`com.cjkoreaexpress`, 2026-12-10): "알림기능 : 택배 상품 처리상태에 따라 실시간 PUSH 알림이 발송됩니다.(일반고객)", 배송조회는 "상품인수에서 배달완료까지의 택배추적", 예약접수 시 "자주 보내시는 수화인(받는 분) 정보를 사전에 등록" — 즉 앱 푸시는 **일반(개인) 고객** 대상 — [Google Play](https://play.google.com/store/apps/details?id=com.cjkoreaexpress)
- 롯데택배(`com.glogis.lemp.malcs`, 2026-12-08): "롯데택배 및 타 택배사에서 배송한 택배에 대해 운송장번호를 입력하여 [받는 택배] 및 [보낸 택배]에 택배 목록 노출", 예약(기사방문·편의점·반품) 기능. 보낸 택배 목록이 있으나 **건별 푸시를 보내는지는 설명에 없음** — [Google Play](https://play.google.com/store/apps/details?id=com.glogis.lemp.malcs)
- 한진택배(`com.hanjintransportation.oneclick`, 2026-11-25): "받은 택배/보내는 택배 운송장 정보", "현재 배송기사님의 위치와 배송 예정 시간을 제공", 배송정보를 카카오톡·문자로 공유 — [Google Play](https://play.google.com/store/apps/details?id=com.hanjintransportation.oneclick)
- 우체국(`kr.go.epost.app.findZip`, 2026-09-23): "[포스트톡] 우체국의 우편물 배달관련 메시지를 고객 스마트폰에 푸시알림으로 전송하는 서비스로 수취인배달장소 변경, 재배달신청, 실시간 배달조회…", 메뉴에 "계약고객모바일"도 있음 — [Google Play](https://play.google.com/store/apps/details?id=kr.go.epost.app.findZip)
- 로젠택배(`com.ilogen.delivery`, 마지막 업데이트 2025-12-01): "위젯 및 알림 서비스를 통해 실시간으로 택배 정보를 제공" — [Google Play](https://play.google.com/store/apps/details?id=com.ilogen.delivery)
- 경동택배: Play에서 소비자용 앱을 찾지 못함. `com.kdexp.ktgcs.ktgcsapp`(경동택배 지상관제 시스템)은 "택배 기사분들이 … 터미널에 차량 하차가 필요할 경우 신청을 하는 앱"으로 **기사용**이다 — [Google Play](https://play.google.com/store/apps/details?id=com.kdexp.ktgcs.ktgcsapp)
- 경동택배는 운송장번호가 카카오톡 알림으로 오고 카카오톡 채널 '경동택배'에서 챗봇 조회가 가능하며, 정기화물은 받는 사람이 도착 영업소에 직접 찾아가야 한다(블로그, 신뢰도 중간) — [윈들리 블로그](https://www.windly.cc/blog/kdexp-shipping-guide); [윈들리 블로그 2](https://www.windly.cc/blog/kdexp-tracking)
- GS25편의점택배(`com.cvsnet.app.mobile.android.postbox`, 2026-04-29): "PUSH알림 : 접수부터 배송 완료까지 택배 이용내역과 다양한 마케팅 정보" — **발송인(접수한 사람) 쪽 푸시** — [Google Play](https://play.google.com/store/apps/details?id=com.cvsnet.app.mobile.android.postbox)
- CU편의점택배(`kr.ac.fspmobile.cu`, 2026-10-29): "실시간 배송조회 서비스와 SMS를 통한 알림까지", 알림 권한은 "마케팅 광고성 및 택배 정보 알림" — [Google Play](https://play.google.com/store/apps/details?id=kr.ac.fspmobile.cu)
- 스마트택배(스윗트래커, `com.sweettracker.smartparcel`, 2026-12-15): "국내 최다 택배사 연동으로 어떤 택배사든 놓치지 않고 배송상태를 알림받아요", "온라인 쇼핑몰의 주문내역과 배송 상태를 자동으로 확인", 알림 권한 용도 "(배송상태 변경, 택배예약)" — [Google Play](https://play.google.com/store/apps/details?id=com.sweettracker.smartparcel)

**우체국 — 발송인 문자 선택 기능 (검색 결과 발췌, 원 페이지는 로그인 필요라 직접 열람 실패, 신뢰도 중간)**
- 창구(다량)소포 접수 화면에 "발송인 문자수신여부: ㆍ간편사전접수 신청완료 : 수신/미수신 ㆍ우편물 배달완료 : 수신/미수신" 항목이 있다 — [인터넷우체국 창구(다량)소포 접수](https://service.epost.go.kr/front.commonpostplus.ParcelRetrieveAcceptPlus.postal?login=service&webacc=&gubun=2)
- 방문접수소포 반품예약 안내: "단 다량발송시(6건이상)에는 발송인에게 문자발송을 하지 않습니다." / "휴대전화 입력시 배송 관련 SMS 안내를 받을 수 있습니다." — [인터넷우체국 반품예약](https://parcel.epost.go.kr/general.RetrieveGeneralGubunReturn.parcel?isGuest=true&isAllDelete=true&startGubun=C01)
- 방문접수 예약: 발송인·수취인 정보 입력 후 예약, 접수가 끝나면 안내가 온다 — [인터넷우체국 방문접수소포 예약](https://parcel.epost.go.kr/general.RetrieveGeneralNewGubun.parcel?isGuest=true&isAllDelete=true&userType=5)
- 우정사업본부는 국가정보자원관리원 화재로 멈췄던 "배달 예고 및 배달 완료 문자 전송 시스템"을 복구한 뒤 신선식품 접수를 재개했다(2025-09-30 보도) — 우체국이 배달예고·배달완료 **문자**를 보낸다는 공식 확인 — [쿠키뉴스](https://www.kukinews.com/article/view/kuk202509300010)
- 우정사업본부 고시: 수취인 전화번호가 적힌 우편물을 비대면 배달하면 "우체국앱 PUSH, SNS, 문자 메시지 전송 등으로 배달 사실을 알릴 수 있다"(검색 요약, 수취인 대상 규정) — [국가법령정보센터 첨부](https://www.law.go.kr/LSW/flDownload.do?flSeq=170378335)
- 우체국 공공 API "우체국 종적 조회"가 공공데이터포털에 있다 — [data.go.kr](https://www.data.go.kr/data/15035122/openapi.do)

**받는 사람이 받는 알림의 모양 (언론·커뮤니티, 신뢰도 낮음~중간)**
- 2023-06 기사(커뮤니티 글 소개): CJ대한통운은 접수·출발·배송중·도착까지 단계마다 알림, 롯데는 배송 예정 시간 안내 뒤 "배달 완료", 한진은 중간 알림 없이 "배송 완료", 우체국은 접수·도착 예정 시간대·도착 후 안내, 로젠은 도착 예정·완료를 카카오톡·네이버·문자 여러 채널로 보낸다는 인상 비교 — [1분뉴스 (2023-06-10)](https://www.1boonnews.com/news/articleView.html?idxno=8054)
- 같은 주제의 기사 제목 "CJ대한통운은 전 과정 중계, 롯데·한진은 도착할 때만 '띠링'" — [소비자가만드는신문](https://www.consumernews.co.kr/news/articleView.html?idxno=680848) (본문은 리디렉트로 열람 실패, 제목만 확인)
- 반품: 롯데택배는 수거 일정을 카카오 알림톡 또는 문자로 안내, CJ는 반품예약 후 기사 배정 시 앱 푸시(블로그, 신뢰도 낮음) — [롯데 반품예약 가이드](https://reservation-guide.com/%EB%A1%AF%EB%8D%B0%ED%83%9D%EB%B0%B0-%EB%B0%98%ED%92%88%EC%98%88%EC%95%BD/); [CJ 반품예약 가이드](https://reservation-guide.com/cj%ED%83%9D%EB%B0%B0-%EB%B0%98%ED%92%88%EC%98%88%EC%95%BD-%EB%B0%A9%EB%B2%95/)
- CJ대한통운 오네 메시지가 문자로 오고, 그 문자에 고객센터 1588-1255가 적혀 있으며 스팸 차단에 걸린다는 이용자 글(신뢰도 낮음) — [삼성 커뮤니티](https://r1.community.samsung.com/t5/%EA%B8%B0%ED%83%80/%EC%8A%A4%ED%8C%B8-%EC%B0%A8%EB%8B%A8%EB%AC%B8%EA%B5%AC%EC%97%90-%EA%B1%B8%EB%A6%B4%EA%B2%8C-%EC%97%86%EB%8A%94%EB%8D%B0-%ED%83%9D%EB%B0%B0-%EB%AC%B8%EC%9E%90-%EC%B0%A8%EB%8B%A8%EB%90%98%EC%8B%9C%EB%8A%94-%EB%B6%84-%EC%9E%88%EB%82%98%EC%9A%94/m-p/24237755/highlight/true)
- 카카오 알림톡의 '배송조회' 버튼은 메시지 본문을 파싱해 택배사·송장번호를 찾아 만든다. 롯데택배는 지원 목록에 있고(송장 12자리 또는 4-4-4), **CJ대한통운 송장번호가 든 메시지는 '배송조회' 버튼 없이 발송** — [NHN Cloud 알림톡 문제 해결 가이드](https://docs.nhncloud.com/en/Notification/KakaoTalk%20Bizmessage/en/troubleshooting-guide/); 한진·롯데 지원, CJ 파싱 불가 공지 — [골프야디지 공지](https://golfyardages.com/notice/211)

**대량 발송인(계약자)용 다른 길**
- 롯데글로벌로지스는 계약 B2B 고객사 대상 '롯데택배 약속배송'(시간대 지정 배송)을 2024-12 출시 — 계약자용 기능은 고객사 시스템 연동 중심 — [바이라인네트워크 (2024-12-09)](https://byline.network/2024/12/09_29981827/)
- 스윗트래커 배송추적 API(문서 v1.5, 2021년): 운송장번호+택배사 코드로 추적 요청, 대량 요청은 한 번에 1000건 권장, 담당자에게 아이디·키 발급 필요 — [스윗트래커 Trace API PDF](https://img.sweettracker.net/smartapi_doc/smartAPI_Trace%20API_v1.5.pdf)

### Inferences
- **질문 1에 대한 직접 답**: "롯데택배 계약자가 보낸 수백 건 각각의 집하·배송중·배송완료 알림을 계약자 폰으로 받는다"는 기능은 공개 자료에서 확인되지 않는다. 상태 알림은 운송장의 받는 분 번호로 간다(우체국은 "휴대전화 입력시"에만 SMS라고 명시). 우체국도 **다량(6건 이상)이면 발송인 문자를 보내지 않는다**는 문구가 있어, 택배사들이 "발송인 알림 = 소량 개인 발송" 용도로 설계했음을 보여준다.
- 그래서 레시피는 둘로 나누는 것이 맞다.
  - `kr.parcel.inbound` "내 택배 도착 기록"(개인·수령인): 카카오톡(`com.kakao.talk`) 알림톡 중 제목이 택배사 채널 이름인 것 + 택배사 문자 + 택배사 앱/스마트택배 앱 푸시 → `parcel.v1`.
  - `kr.parcel.outbound.small` "내가 보낸 택배 추적"(소량 발송인): 우체국 '발송인 문자수신(배달완료)' 문자, GS25·CU 편의점택배 앱 푸시/문자, CJ 오네·롯데 앱의 보낸 택배 푸시 → `parcel.v1`.
  - 대량 계약자: 레시피 대신 "택배 조회 API를 쓰세요" 안내(스윗트래커, 우체국 종적조회 공공 API). 판매자라면 스마트스토어·쿠팡 등은 송장 입력 뒤 플랫폼이 배송상태를 스스로 추적하므로(질문 2 참고) 판매자 앱의 '배송완료/구매확정' 알림을 쓰는 편이 낫다.
- **좋은 꼼수**: 계약자가 자기 폰 번호를 일부 테스트 건의 '받는 분'으로 쓰면 알림이 오지만, 실제 고객 건에는 쓸 수 없다. 또 스마트택배 앱에 운송장을 등록하면 모든 택배사 상태 변경 푸시가 한 앱(`com.sweettracker.smartparcel`)으로 모이므로, 소량 발송인은 "스마트택배 푸시 → 서버" 레시피 하나로 여러 택배사를 처리할 수 있다(등록은 손으로 해야 함).
- `parcel.v1` 상태 값 제안: `accepted`(접수) · `picked_up`(집하) · `in_transit`(간선·배송중) · `out_for_delivery`(배송출발/도착예정) · `delivered`(배송완료) · `pickup_ready`(경동 영업소 도착, 편의점 도착) · `failed`/`returned`. 칸: `carrier`, `trackingNumber`(롯데 12자리, 우체국 등기 13자리), `status`, `eventTime`, `etaWindow`(도착 예정 시간대), `hasPhoto`(사진 링크 유무), `source`(alimtalk/sms/app).
- 같은 배송 이벤트가 알림톡과 대체 문자(알림톡 실패 시 SMS)로 두 번 올 수 있으므로 `carrier+trackingNumber+status` 로 중복 제거가 필요하다(대체 문자 관행은 질문 8 참고).

### Gaps
- 롯데·한진·로젠·CJ의 공식 FAQ/약관에서 "발송인 알림" 존재 여부를 직접 확인하지 못했다(사이트 자동 열람 실패·검색 미노출). 고객센터 확인 필요: CJ 1588-1255(이용자 글), 롯데 1588-2121([ordertracker](https://www.ordertracker.com/ko/carriers/lotte-global-logistics)), 우체국 1588-1300(인터넷우체국 검색 발췌), 경동 1899-5364(블로그).
- 택배사 **문자 발신번호**와 **알림톡 채널 이름**의 정확한 문자열은 확인되지 않았다(고객센터 번호와 다를 수 있음). 기기 캡처로 채워야 한다.
- 배송완료 사진이 알림톡/문자에 붙는지(택배사별)는 공식 자료를 찾지 못했다. CJ 새벽배송 사진 문자 이야기는 위키 수준이라 제외했다.
- 각 택배사 기업고객 시스템(EDI·API) 이름·조건은 확인 못 함.

---

## 질문 2. 구매 알림 — 쇼핑몰 사장님 폰에 '새 주문' 알림이 오나? 구매자 쪽 "내 구매 기록"은?

### Takeaway
**대부분 그렇다.** 주요 판매자 앱의 Play 설명이 신규 주문 푸시를 공식 기능으로 적고 있다: 네이버 스마트스토어센터(신규주문·고객문의), 쿠팡 윙(신규 주문·가격 관리 알람), shop by(입금대기·결제완료 주문), 메이크샵(신규주문/회원/게시글), 에이블리(주문·문의), 카카오스타일/지그재그(직진배송·스토어 운영), 당근 주문접수(새 주문), 토스 비즈니스(주문·배송 처리). 11번가 셀러오피스는 "긴급문의/긴급알림·11톡·데일리리포트"를 명시하지만 '신규 주문 푸시'라는 말은 없다. G마켓은 채팅 상담 앱만 확인됐다. 카페24·아임웹·식스샵·고도몰·무신사·오늘의집(커머스)·톡스토어는 판매자 앱의 주문 푸시를 공식 문구로 확인하지 못했다. 구매자 쪽은 카카오톡 알림톡(주문·결제·배송현황), 네이버 푸시, 쿠팡 앱 푸시가 기록 원천이 된다.

### Cited Findings

**판매자(셀러) 앱 — Play 설명, 2026-12-19 확인**
- 네이버 스마트스토어센터(`com.navercorp.ncp.sell`, NAVER Corp.): "앱 알림 기능 — 자주 확인해야하는 신규주문과 고객문의는 앱 알림으로 빠르게 확인하세요!", "중요한 클레임/ 정산 현황도 앱에서", "네이버 톡톡과 상품/고객문의 모두 앱에서 확인" — [Google Play](https://play.google.com/store/apps/details?id=com.navercorp.ncp.sell)
- 쿠팡 윙 판매자센터(`com.coupang.wing`, Coupang Corp., 2026-12-05): "즉시 처리해야 할 일이 있다면, 윙 앱이 알려줍니다. 가격 관리 알람을 확인하고 신규 주문을 놓치지 마세요!" — [Google Play](https://play.google.com/store/apps/details?id=com.coupang.wing); App Store 설명 "알람을 터치하면 해당 메뉴로 이동", 방해금지 설정 가능 — [App Store](https://apps.apple.com/kr/app/id1569143887)
- 11번가 셀러오피스(`com.elevenst.seller`, 11번가(주), 2026-09-01): "긴급문의/긴급알림과 11톡 알림 실시간 알림 기능", "판매 현황을 하루에 두번 데일리리포트로", 알림 권한 "11톡, 긴급알리미, 데일리리포트 알림 시 사용", 주문·배송·클레임 조회, 문의대응·리뷰관리 — [Google Play](https://play.google.com/store/apps/details?id=com.elevenst.seller)
- G마켓 판매자 채팅센터(`com.gmarket.esmplus`, G마켓, 2026-11-19): 구매자와 실시간 채팅 상담·고객 문의 관리 전용 — [Google Play](https://play.google.com/store/apps/details?id=com.gmarket.esmplus)
- shop by 모바일 어드민(`com.nhncommerce.shopby.admin`, NHN COMMERCE): "입금대기와 결제완료 주문이 들어오면 푸시를 보내요", "상품문의와 1:1문의가 들어오면 푸시를 보내요" — [Google Play](https://play.google.com/store/apps/details?id=com.nhncommerce.shopby.admin)
- 메이크샵 관리자 앱(`com.makeshop.mobile.admin`, 2026-01-20): "신규회원/신규주문/신규게시글에 대한 푸시 알림", 주문관리에서 "입금확인 기능" — [Google Play](https://play.google.com/store/apps/details?id=com.makeshop.mobile.admin)
- 에이블리 내마켓관리(`com.ablycorp.seller`, ABLY): "앱 푸시 알림을 통해 주문과 문의가 인입되는 경우 바로 확인" — [Google Play](https://play.google.com/store/apps/details?id=com.ablycorp.seller)
- 카카오스타일 파트너센터(지그재그, `com.kakaostyle.partnercenter`): "직진배송, 스토어 운영 알림 등 … 푸시 알림", "실시간 주문현황과 배송관리, 고객문의 응대", "발송될 푸시 알림의 종류는 계속해서 업데이트 될 예정" — [Google Play](https://play.google.com/store/apps/details?id=com.kakaostyle.partnercenter)
- 당근 주문접수 - 사장님(`com.karrot.DaangnBusiness`, Danggeun Market, 2026-07-31): "[실시간 주문 접수] 신속한 알림으로 새로운 주문을 놓치지 마세요!" — [Google Play](https://play.google.com/store/apps/details?id=com.karrot.DaangnBusiness)
- 토스 비즈니스(`im.toss.business`, Viva Republica, 2026-12-11): "매출, 지출, 정산", "토스 포스 주문·결제를 실시간으로", "처리할 주문·배송을 확인하고 발송 지연을 빠르게 대응", 알림 권한 "알림 메시지와 ARS 인증 번호 수신" — [Google Play](https://play.google.com/store/apps/details?id=im.toss.business) (Play에서 "토스쇼핑 파트너" 검색 1순위. 토스쇼핑 판매자용인지는 설명에 명시 없음)
- 무신사 파트너(`com.musinsa.partners`, 2026-08-24): "무신사 입점사 전용 APP" — 알림 기능 설명 없음 — [Google Play](https://play.google.com/store/apps/details?id=com.musinsa.partners)
- 오늘의집 사장님센터(`net.bucketplace.partner`): 인테리어 시공·이사 **O2O 파트너 상담관리** 앱(커머스 판매자 앱 아님) — [Google Play](https://play.google.com/store/apps/details?id=net.bucketplace.partner)
- 카페24 PRO(`com.cafe24.cafe24pro`): 전문가가 쇼핑몰을 대신 운영하는 '풀오토' 서비스 앱 — 일반 카페24 관리자 주문 알림 앱이 아님 — [Google Play](https://play.google.com/store/apps/details?id=com.cafe24.cafe24pro)
- Play 검색 "아임웹 관리자", "식스샵 관리자", "고도몰 관리자 앱"에서 공식 관리자 앱은 나오지 않았다(개별 쇼핑몰 앱만 나옴) — 2026-12-19 Play 검색 결과(직접 조회)
- 톡스토어(카카오쇼핑): 판매자센터 '판매자 정보관리'에서 알림 수신을 켜면 주문·문의 알림을 카카오톡으로 받는다는 블로그 설명(비공식, 신뢰도 중간) — [limeade.kr](https://limeade.kr/%EC%B9%B4%EC%B9%B4%EC%98%A4%ED%86%A1-%ED%8C%90%EB%A7%A4%EC%9E%90%EC%84%BC%ED%84%B0-%EB%B0%94%EB%A1%9C%EA%B0%80%EA%B8%B0-https-shopping-sell-kakao-com/); 카카오 공식 문서는 판매자 담당자에게 메시지 발송 불가·캐시 부족·일일 실적 등을 **알림톡**으로 보낸다고 적음 — [카카오비즈니스 가이드](https://kakaobusiness.gitbook.io/main/tool/talkstore/message)

**여러 마켓을 한 번에 보는 제3자 앱**
- 샵키퍼(`com.bungle.shopkeeper`, 2026-12-16): "각 쇼핑몰의 배송전, 주문, 문의, 취소/교환/반품 알림", 각 쇼핑몰 **로그인 아이디·비밀번호를 입력**, "자동 신규주문/고객문의 수집 간격 설정 [5분(VIP), 10분, 30분, 1시간]", "백그라운드에서 앱이 실행되면서 주문을 알려드립니다" — [Google Play](https://play.google.com/store/apps/details?id=com.bungle.shopkeeper)
- 셀러박스(`com.circleplatform.sellerbox`, 2026-10-06): "실시간으로 각 마켓에서 들어오는 주문 알림", 정산 예정금, 배송 현황 — [Google Play](https://play.google.com/store/apps/details?id=com.circleplatform.sellerbox)
- 쿠알(판매자 알리미): 제3자 주문 알림 앱이었으나 2022-05-30 푸시 서비스 종료 공지(오래된 정보) — [App Store](https://apps.apple.com/us/app/id1519161365)

**구매자 쪽(내 구매 기록)**
- 카카오톡(`com.kakao.talk`, 2026-12-14): "주문, 결제, 예약, 배송현황 등 꼭 필요한 정보를 기업 채널에서 알림톡으로 받아볼 수 있어요" — [Google Play](https://play.google.com/store/apps/details?id=com.kakao.talk)
- 스마트스토어 주문·배송 알림은 원래 "네이버 푸시 알림으로만 발송"되던 것을 외부 솔루션이 문자·알림톡·톡톡으로 바꿔 보낼 수 있다(솔루션 업체 설명) — [솔라피 가이드](https://solapi.com/guides/auto-commerce-naver)
- "최근 거의 모든 스마트스토어들은 배송 시작 알림을 시작했어요"(톡톡·알림톡, 송장 입력 시 자동 발송) — [아이보스](https://www.i-boss.co.kr/ab-6141-64987)
- 카페24에서 네이버페이 '주문형' 주문은 배송중 알림만 나가고 "배송완료 알림은 발송되지 않아요" — [카페24 고객센터](https://support.cafe24.com/hc/ko/articles/8468813118233); 식스샵은 네이버페이 주문 배송 시작 시 알림톡·문자·이메일 발송(송장 입력 시에만, 2020-11 업데이트) — [식스샵 업데이트](https://help.sixshop.com/news/updates/2020/201112)
- 네이버페이 앱(`com.naverfin.payapp`): "네이버페이 결제내역과 네이버 쇼핑 주문내역 확인", 알림 권한은 "중요 공지사항 및 이벤트, 프로모션 정보 알림" 용도로 적혀 있음 — [Google Play](https://play.google.com/store/apps/details?id=com.naverfin.payapp)
- 네이버플러스 스토어(`com.navercorp.navershopping`): "앱 다운로드 후 알림설정을 켜보세요", 배송(오늘/내일/일요/희망일) 안내 — [Google Play](https://play.google.com/store/apps/details?id=com.navercorp.navershopping)
- 쿠팡(`com.coupang.mobile`, 2026-12-17) — [Google Play](https://play.google.com/store/apps/details?id=com.coupang.mobile); 배송 메시지는 앱 알림센터에서도 볼 수 있고 배송완료 사진은 마이쿠팡 배송조회에서 확인(App Store/검색 요약, 신뢰도 중간) — [App Store](https://apps.apple.com/kr/app/%EC%BF%A0%ED%8C%A1-coupang-%EB%AA%A8%EB%B0%94%EC%9D%BC-%EC%87%BC%ED%95%91/id454434967)

### Inferences
- **질문 2에 대한 직접 답**: 네. 판매자 앱 푸시를 서버로 보내면 "거의 실시간 주문 피드"가 된다. 특히 스마트스토어·쿠팡 윙·shop by·메이크샵·에이블리·지그재그·당근 주문접수는 공식 설명에 주문 푸시가 있어 1차 레시피 후보다. 단, 알림 본문에 주문번호·금액·상품명이 **다 들어 있는지**는 확인되지 않았다 — 많은 앱이 "새 주문 1건" 같은 요약만 보낼 수 있으므로 `order.v1`의 `orderId/amount`는 선택 칸으로 두고, 최소 `platform + eventType + receivedAt + rawText`만 보장해야 한다.
- 멀티 마켓 판매자는 **셀러박스/샵키퍼 알림 하나만 읽는 레시피**로 여러 마켓 주문 피드를 얻을 수 있다(그 앱이 이미 폴링해 줌). 다만 샵키퍼는 각 마켓 비밀번호를 그 앱에 맡기는 구조라 레시피 설명에 위험을 적어야 한다.
- 구매자 "내 구매 기록 저장"(`kr.shopping.purchases`)은: 카카오톡 알림톡(쇼핑몰 채널 — 제목이 쇼핑몰 이름이라 목록이 끝없이 많음 → '본문에 주문/결제/배송/운송장 단어가 있는 알림톡'처럼 단어 기반 거르기가 현실적), 쿠팡 앱 푸시, 네이버 앱/네이버플러스 스토어 푸시, 카드 결제 문자(다른 조사 범위)를 묶는다. 알림톡은 채널이 무한하므로 "채널 이름 목록" 대신 "본문 단어 규칙"이 레시피의 핵심이 된다.
- 쿠팡·네이버 구매자 알림은 대부분 앱 푸시라 **해당 앱을 설치하고 알림을 켠 폰**에서만 잡힌다.

### Gaps
- 각 판매자 앱 알림의 실제 제목·본문 형식(주문번호·금액 포함 여부) — 기기 캡처 필요.
- 카페24 공식 관리자 앱의 존재/패키지(이번 Play 검색에서 못 찾음), 아임웹·식스샵·고도몰 관리자 알림 방식(앱 푸시인지, 관리자 문자/알림톡인지).
- G마켓·옥션(ESM) 주문 알림 채널, 무신사 파트너·오늘의집(커머스) 판매자 알림 종류, 토스쇼핑 판매자 앱이 '토스 비즈니스'가 맞는지.
- 스마트스토어 판매자 앱 알림 설정 화면(항목별 켜기·끄기) 공식 도움말을 찾지 못했다.

---

## 질문 3. 오픈마켓 운영자가 받을 만한 알림 — 어떤 사건이 어떤 앱/채널로 오나?

### Takeaway
공식 설명으로 확인된 것만 보면: **신규 주문**(스마트스토어·쿠팡 윙·shop by·메이크샵·에이블리·당근·셀러박스), **고객 문의/채팅**(스마트스토어·shop by·에이블리·11번가 긴급문의·11톡·G마켓 채팅·네이버 톡톡 파트너센터), **취소/교환/반품**(샵키퍼가 명시, 스마트스토어·11번가는 '클레임 조회'만 명시), **정산**(스마트스토어·셀러박스·토스 비즈니스는 '확인'만, 정산 완료 푸시는 미확인), **가격/재고류**(쿠팡 윙 '가격 관리 알람', 숙박 '매진' 알림), **리뷰**(야놀자 '후기 알림', 11번가·요기요는 '리뷰관리' 기능), **데일리 리포트**(11번가 하루 2회). **광고비 소진 알림**은 확인하지 못했다.

### Cited Findings
- 사건 × 앱 표(모두 2026-12-19 Play 설명 기준):

| 사건 | 공식 문구로 확인된 앱(패키지) | 근거 |
|---|---|---|
| 신규 주문 | 스마트스토어센터(`com.navercorp.ncp.sell`), 쿠팡 윙(`com.coupang.wing`), shop by(`com.nhncommerce.shopby.admin` — 입금대기·결제완료), 메이크샵(`com.makeshop.mobile.admin`), 에이블리(`com.ablycorp.seller`), 당근 주문접수(`com.karrot.DaangnBusiness`), 셀러박스(`com.circleplatform.sellerbox`), 샵키퍼(`com.bungle.shopkeeper`) | [스마트스토어](https://play.google.com/store/apps/details?id=com.navercorp.ncp.sell) · [윙](https://play.google.com/store/apps/details?id=com.coupang.wing) · [shop by](https://play.google.com/store/apps/details?id=com.nhncommerce.shopby.admin) · [메이크샵](https://play.google.com/store/apps/details?id=com.makeshop.mobile.admin) · [에이블리](https://play.google.com/store/apps/details?id=com.ablycorp.seller) · [당근](https://play.google.com/store/apps/details?id=com.karrot.DaangnBusiness) · [셀러박스](https://play.google.com/store/apps/details?id=com.circleplatform.sellerbox) · [샵키퍼](https://play.google.com/store/apps/details?id=com.bungle.shopkeeper) |
| 고객 문의·채팅 | 스마트스토어(고객문의), shop by(상품문의·1:1문의), 에이블리(문의), 11번가(긴급문의·11톡), G마켓 판매자 채팅센터, 네이버 톡톡 파트너센터(`com.naver.shopping.biztalk` — "고객에게 새로운 메시지가 오면 푸쉬 알림"), 메이크샵(신규게시글) | [11번가](https://play.google.com/store/apps/details?id=com.elevenst.seller) · [G마켓](https://play.google.com/store/apps/details?id=com.gmarket.esmplus) · [톡톡](https://play.google.com/store/apps/details?id=com.naver.shopping.biztalk) |
| 취소·교환·반품 | 샵키퍼("취소/교환/반품 알림"); 스마트스토어·11번가는 클레임 '확인/처리' 기능만 명시 | [샵키퍼](https://play.google.com/store/apps/details?id=com.bungle.shopkeeper) |
| 정산 | 스마트스토어("정산 현황도 앱에서 … 확인"), 셀러박스("정산 예정금"), 토스 비즈니스("매출, 지출, 정산"), 요기요 사장님("최근 3개월의 주문 정산내역") — 모두 '조회'이며 푸시 여부 미확인 | [토스 비즈니스](https://play.google.com/store/apps/details?id=im.toss.business) · [요기요 사장님](https://play.google.com/store/apps/details?id=kr.co.yogiyo.owner) |
| 가격·재고·매진 | 쿠팡 윙("가격 관리 알람"), NOL 파트너센터("매진" 알림), 여기어때파트너센터("객실 매진") | [윙](https://play.google.com/store/apps/details?id=com.coupang.wing) · [NOL](https://play.google.com/store/apps/details?id=com.yanolja.partnercenter.app) · [여기어때](https://play.google.com/store/apps/details?id=kr.goodchoice.partnercenter) |
| 리뷰·후기 | NOL 파트너센터("후기 알림"); 11번가·요기요·스마트플레이스는 리뷰 '관리/확인' 기능 | [NOL](https://play.google.com/store/apps/details?id=com.yanolja.partnercenter.app) |
| 일일 요약 | 11번가 데일리리포트(하루 2회) | [11번가](https://play.google.com/store/apps/details?id=com.elevenst.seller) |
| 배송 운영 | 카카오스타일("직진배송, 스토어 운영 알림"), 토스 비즈니스("발송 지연을 빠르게 대응") | [카카오스타일](https://play.google.com/store/apps/details?id=com.kakaostyle.partnercenter) |
| 판매자 계정·메시지 운영 | 톡스토어: 메시지 발송 불가·월렛 잔액 부족·일일 실적을 담당자 카카오톡 알림톡으로 | [카카오비즈니스 가이드](https://kakaobusiness.gitbook.io/main/tool/talkstore/message) |

### Inferences
- `order.v1`의 `eventType` 목록 제안: `new_order`, `payment_pending`(입금대기 — shop by·메이크샵 '입금확인'과 연결: 입금바로와 같은 '무통장 입금 확인' 흐름), `cancel_request`, `return_request`, `exchange_request`, `inquiry`, `chat_message`, `review`, `settlement`, `price_alert`, `sold_out`, `daily_report`, `ops_notice`.
- 판매자 레시피는 "앱 하나 = 레시피 하나"보다 **"사건 종류 = 표준 타입, 앱 = 출처"**로 묶는 것이 낫다. 예: "쇼핑몰 신규 주문 모으기" 레시피 하나에 스마트스토어·윙·에이블리·지그재그·shop by·메이크샵 출처를 체크박스로.
- 알림 본문에 사건 종류가 단어로 드러나야(예: "신규주문", "취소요청", "문의") 파싱이 된다. 단어가 없으면 `eventType: unknown` + 원문 전달.

### Gaps
- 광고비 소진·예산 알림(네이버 광고, 쿠팡 광고, 배민 광고) — 이번 조사 범위에서 근거를 찾지 못함.
- 품절/재고 부족 경고 푸시(커머스 판매자 앱) — 공식 문구 없음.
- 정산 '완료' 푸시가 실제로 오는지 — 미확인.

---

## 질문 4. 배달앱 사장님 앱(배민·쿠팡이츠·요기요·땡겨요·당근) 주문 알림

### Takeaway
네 배달앱 사장님 앱 모두 **새 주문 알림(소리+푸시/팝업)**이 핵심 기능이며 패키지를 확인했다. 가게 폰 한 대에 여러 배달앱을 깔고 이 앱을 켜 두면 "배달 주문 통합 피드"가 만들어진다. 다만 주문 알림은 앱이 크게 울리며 접수를 재촉하는 형태라 알림 본문에 주소 같은 개인정보가 들어 있을 수 있어 가림(마스킹)이 필요하다.

### Cited Findings
- 배민사장님(`com.woowahan.baeminorder`, WoowaBrothers, 2026-12-08): "새 주문이 들어오면 주문 타입에 따라 다른 알림음이 울리며 푸시가 발송됩니다", "PC 접수채널(배민주문접수 PC/PC 주문접수)과 멀티채널로 사용하시면 주문이 연동", "주문목록에서 '접수' 버튼을 누르고 배달 예상시간을 선택" — [Google Play](https://play.google.com/store/apps/details?id=com.woowahan.baeminorder)
- 쿠팡이츠 사장님(`com.coupang.mobile.eats.merchant`, Coupang Corp., 2026-12-16): "진행 중인 모든 주문을 POS와 동일하게 사장님 앱에서", 알림 권한 "주문 안내 및 정보 제공을 위한 앱 푸쉬" — [Google Play](https://play.google.com/store/apps/details?id=com.coupang.mobile.eats.merchant)
- 요기요 사장님(`kr.co.yogiyo.owner`, Wesang Co.,Ltd., 2026-12-17): "새로운 주문이 들어오면 알림음과 함께 팝업으로 알려드립니다. 주문일시, 배달주소, 주문메뉴 등 상세내용을 바로 확인", "리뷰관리와 사장님 알림관리", "최근 3개월의 주문 정산내역" — [Google Play](https://play.google.com/store/apps/details?id=kr.co.yogiyo.owner)
- 땡겨요 주문접수(`com.shinhan.o2o.store`, Shinhan Bank, 2026-10-23): "앱 하나로 주문접수는 물론, 가게관리를 한 번에" — [Google Play](https://play.google.com/store/apps/details?id=com.shinhan.o2o.store)
- 당근 주문접수 - 사장님(`com.karrot.DaangnBusiness`): "신속한 알림으로 새로운 주문을 놓치지 마세요!" — [Google Play](https://play.google.com/store/apps/details?id=com.karrot.DaangnBusiness)
- 참고(혼동 주의): `com.woowahan.bros` = 배민커넥트(배달 라이더용), `com.sampleapp` = 배달의민족(고객용) — [배민커넥트](https://play.google.com/store/apps/details?id=com.woowahan.bros) · [배달의민족](https://play.google.com/store/apps/details?id=com.sampleapp)
- 캐시노트(`cashnote.com.albatross`, Korea Credit Data, 2026-12-11): "모바일 앱과 카카오톡으로 가게 관리에 필요한 다양한 정보를 즉시 받아볼 수 있습니다", "빠른 정산 서비스 … 오늘 배달 매출을 다음 날 바로 입금", "전국 210만 사장님(2026년 2월 기준)" — [Google Play](https://play.google.com/store/apps/details?id=cashnote.com.albatross)

### Inferences
- 레시피 `kr.food.delivery.orders`("배달 주문 한곳에 모으기"): 출처 = 배민사장님·쿠팡이츠 사장님·요기요 사장님·땡겨요 주문접수·당근 주문접수 앱 알림 → `order.v1{platform, eventType=new_order|cancel, amount?, menuSummary?}`. 쓰임: 하루 주문 수·시간대 통계, 여러 매장 운영자의 원격 모니터링, 미접수 주문 경고(서버가 n분간 '접수' 후속 알림이 없으면 경보).
- 요기요 "팝업"은 앱이 직접 띄우는 화면일 수 있어 **안드로이드 알림으로 안 남을 수도** 있다(앱이 앞에 떠 있을 때 특히). 기기 확인 필요.
- 배달 주소가 알림 본문에 있으면 레시피 기본값으로 주소 칸을 버리거나 가려야 한다(구매자 개인정보).
- 캐시노트 카카오톡 알림(매출 요약)은 알림톡 채널 제목 '캐시노트'로 올 가능성이 높다(채널 이름 미확인) → "일 매출 기록" 레시피 후보.

### Gaps
- 각 앱의 알림 본문에 금액·메뉴가 들어가는지, 지속 알림(foreground service) 형태인지 — 기기 캡처 필요.
- 배민 주문접수 PC/POS 연동 쪽 공식 API(배민은 POS 제휴사용 API가 있다고 알려졌으나 이번에 근거를 찾지 못함).

---

## 질문 5. 오프라인 가게·예약·숙박 (토스플레이스, 캐시노트, 네이버/카카오 예약, 캐치테이블·테이블링, 야놀자·여기어때, 당근 채팅)

### Takeaway
예약·숙박 파트너 앱은 Play 설명에 **예약 접수·취소·매진·후기 푸시**를 명시한 것이 많아 레시피로 만들기 좋다(NOL 파트너센터, 여기어때파트너센터, 캐치파트너센터). 네이버 스마트플레이스·카카오비즈니스 파트너센터는 예약·주문·리뷰·채팅을 앱에서 관리한다. 토스플레이스는 공식 Open API에 **주문 웹훅**이 있어, 개발 여력이 있으면 그쪽이 낫다.

### Cited Findings
- 토스 사장님(포스)(`com.tossplace.app.release`, TossPlace, 2026-12-15): "주문 · 테이블 · 예약 확인", 알림 권한 "주문/결제 상태, 중요 안내 알림 제공" — [Google Play](https://play.google.com/store/apps/details?id=com.tossplace.app.release)
- 토스플레이스 Open API 주문 웹훅: `order.order.created.v1`(주문 생성됨), `order.order.accepted.v1`, `order.order.cancelled.v1`, `order.order.completed.v1` 등 9종, 공통 봉투 `id, type, createdAt, merchantId, app, data` — [토스플레이스 개발자 문서](https://docs.tossplace.com/reference/open-api/order/order-events.html)
- 네이버 스마트플레이스센터(`com.naver.smartplace`, NAVER, 2026-12-17): "실시간 예약/주문 현황을 홈에서", "가게 정보 수정부터 예약, 주문, 리뷰까지" — [Google Play](https://play.google.com/store/apps/details?id=com.naver.smartplace)
- 스마트플레이스 예약 메뉴에 '알림설정' 항목(2021-11 가이드, 오래된 정보) — [위키독스 스마트플레이스 가이드](https://wikidocs.net/154535); 네이버예약이 사장님께 "알림 메일"을 보낸다는 외주 서비스 설명(신뢰도 낮음) — [크몽](https://kmong.com/gig/794324); 네이버 주문 매뉴얼에 주문 알림 받을 휴대폰 번호 설정 안내가 있다는 검색 발췌(PDF 2025-02 작성, 본문 추출 실패) — [네이버 주문 셀프서빙형 매뉴얼](https://booking.pstatic.net/shared/documents/manual/NAVER_%EC%A3%BC%EB%AC%B8_%EC%85%80%ED%94%84%EC%84%9C%EB%B9%99%ED%98%95_%EB%A7%A4%EB%89%B4%EC%96%BC.pdf)
- 카카오비즈니스 파트너센터(`com.kakao.yellowid`, Kakao Corp., 2026-11-09): 카카오톡 채널·카카오맵 매장관리·카카오톡 예약하기·카카오페이 매출, "카카오톡과 맵 등 다양한 곳에서 예약을 받고", 알림 권한 "채팅, 댓글 등 채널에서 발생하는 주요 활동에 대한 알림" — [Google Play](https://play.google.com/store/apps/details?id=com.kakao.yellowid)
- 캐치파트너센터(`co.kr.catchtable.partner`, 2026-12-08): 예약·웨이팅 현황, "예약금 정산 신청과 정산 내역 조회", 알림 권한 "예약 접수, 공지 등 정보 제공을 위한 앱 푸시 발송" — [Google Play](https://play.google.com/store/apps/details?id=co.kr.catchtable.partner)
- 테이블링 사장님보드(`com.tabling.ceoboard`, 2026-12-01): 대기·예약·주문(테이블오더) 관리 — 푸시 문구는 없음 — [Google Play](https://play.google.com/store/apps/details?id=com.tabling.ceoboard)
- NOL 파트너센터(옛 야놀자 파트너센터, `com.yanolja.partnercenter.app`, 2026-11-13): "푸시 알림으로 다양한 소식을 확인할 수 있습니다. (예약, 매진, 취소, 후기 알림)" — [Google Play](https://play.google.com/store/apps/details?id=com.yanolja.partnercenter.app)
- 여기어때파트너센터(`kr.goodchoice.partnercenter`, 2026-08-03): "푸시 알림: 예약 및 취소, 객실 매진 소식을 실시간으로" — [Google Play](https://play.google.com/store/apps/details?id=kr.goodchoice.partnercenter); 여기어때 사장님(`com.goodchoice.abouthereowner`, 2026-12-15): 예약캘린더·예약내역·"알림센터 — 개인화된 푸시" — [Google Play](https://play.google.com/store/apps/details?id=com.goodchoice.abouthereowner)
- 당근(`com.towneers.www`, 2026-12-17): 알림 권한 "채팅알림, 모임 소식, 키워드 알림" — [Google Play](https://play.google.com/store/apps/details?id=com.towneers.www)
- 네이버 톡톡 파트너센터(`com.naver.shopping.biztalk`): 고객 메시지 푸시, "(OS 버전 13.0 이상 단말에서만 사용)" 표기 — [Google Play](https://play.google.com/store/apps/details?id=com.naver.shopping.biztalk)

### Inferences
- 레시피 후보: `kr.lodging.reservations`(NOL·여기어때 파트너: `booking.v1{platform, eventType=new|cancel|sold_out|review, checkIn?, roomType?}`), `kr.restaurant.reservations`(캐치파트너센터·스마트플레이스·카카오비즈니스 파트너센터·테이블링), `kr.pos.tossplace`(토스 사장님 푸시, 단 API 웹훅이 있으면 그쪽 권장), `kr.daangn.chat`(당근 채팅 알림 → 중고거래 문의 기록; 개인 대화라 기본 꺼짐 + 강한 경고).
- 숙박 사장님은 여러 OTA(야놀자·여기어때·네이버)의 예약을 한 폰에서 받으므로 "**숙박 예약 통합 피드**"는 채널 관리자(채널 매니저) 없는 소형 숙소에 실익이 크다(추론).
- 새 결과 타입 `booking.v1`이 필요하다(주문과 칸이 다름: 방문 일시·인원·취소).

### Gaps
- 네이버 예약이 사장님에게 보내는 알림의 채널(스마트플레이스 앱 푸시/문자/알림톡/메일) 공식 확인 실패.
- 카카오 예약하기 알림이 파트너센터 앱 푸시인지 카카오톡 메시지인지 — 미확인.
- 캐시노트가 카카오톡으로 보내는 알림의 채널 이름·형식 — 미확인.

---

## 질문 6. 확인된 안드로이드 패키지 이름 목록 (2026-12-19, Play 상세 페이지 제목·개발사 확인)

### Takeaway
아래 패키지는 모두 `https://play.google.com/store/apps/details?id=<패키지>` 페이지에서 제목·개발사를 직접 확인했다(신뢰도 높음). "Play 검색에만 나옴"은 상세 확인을 하지 않은 것이다.

### Cited Findings
- 판매자·쇼핑몰 관리 (각 링크 = 출처):
  - `com.navercorp.ncp.sell` 네이버 스마트스토어센터 / NAVER Corp. — [Play](https://play.google.com/store/apps/details?id=com.navercorp.ncp.sell)
  - `com.coupang.wing` 쿠팡 윙 판매자센터 / Coupang Corp. — [Play](https://play.google.com/store/apps/details?id=com.coupang.wing)
  - `com.elevenst.seller` 11번가 셀러오피스 / 11번가(주) — [Play](https://play.google.com/store/apps/details?id=com.elevenst.seller)
  - `com.gmarket.esmplus` G마켓 판매자 채팅센터 / G마켓 — [Play](https://play.google.com/store/apps/details?id=com.gmarket.esmplus)
  - `com.kakaostyle.partnercenter` 카카오스타일 파트너센터 / Kakao Style Corp. — [Play](https://play.google.com/store/apps/details?id=com.kakaostyle.partnercenter)
  - `com.nhncommerce.shopby.admin` shop by 모바일 어드민 / NHN COMMERCE Corp. — [Play](https://play.google.com/store/apps/details?id=com.nhncommerce.shopby.admin)
  - `com.makeshop.mobile.admin` 메이크샵 관리자 앱 — [Play](https://play.google.com/store/apps/details?id=com.makeshop.mobile.admin)
  - `com.ablycorp.seller` 에이블리 내마켓관리 / ABLY Corp. — [Play](https://play.google.com/store/apps/details?id=com.ablycorp.seller)
  - `com.musinsa.partners` 무신사 파트너 / MUSINSA — [Play](https://play.google.com/store/apps/details?id=com.musinsa.partners)
  - `im.toss.business` 토스 비즈니스 / Viva Republica — [Play](https://play.google.com/store/apps/details?id=im.toss.business)
  - `com.karrot.DaangnBusiness` 당근 주문접수 - 사장님 / Danggeun Market — [Play](https://play.google.com/store/apps/details?id=com.karrot.DaangnBusiness)
  - `com.naver.shopping.biztalk` 네이버 톡톡 파트너센터 / NAVER — [Play](https://play.google.com/store/apps/details?id=com.naver.shopping.biztalk)
  - `com.kakao.yellowid` 카카오비즈니스 파트너센터 / Kakao Corp. — [Play](https://play.google.com/store/apps/details?id=com.kakao.yellowid)
  - `com.bungle.shopkeeper` 샵키퍼(제3자 통합 주문알림) — [Play](https://play.google.com/store/apps/details?id=com.bungle.shopkeeper)
  - `com.circleplatform.sellerbox` 셀러박스(제3자) — [Play](https://play.google.com/store/apps/details?id=com.circleplatform.sellerbox)
  - 레시피 대상 아님(혼동 주의): `com.cafe24.cafe24pro` 카페24 PRO(대행 서비스), `net.bucketplace.partner` 오늘의집 사장님센터(O2O 상담) — [Play](https://play.google.com/store/apps/details?id=com.cafe24.cafe24pro) · [Play](https://play.google.com/store/apps/details?id=net.bucketplace.partner)
- 배달·가게·예약·숙박:
  - `com.woowahan.baeminorder` 배민사장님 / WoowaBrothers — [Play](https://play.google.com/store/apps/details?id=com.woowahan.baeminorder)
  - `com.coupang.mobile.eats.merchant` 쿠팡이츠 사장님 / Coupang Corp. — [Play](https://play.google.com/store/apps/details?id=com.coupang.mobile.eats.merchant)
  - `kr.co.yogiyo.owner` 요기요 사장님 / Wesang Co.,Ltd. — [Play](https://play.google.com/store/apps/details?id=kr.co.yogiyo.owner)
  - `com.shinhan.o2o.store` 땡겨요 주문접수 / Shinhan Bank — [Play](https://play.google.com/store/apps/details?id=com.shinhan.o2o.store)
  - `com.tossplace.app.release` 토스 사장님(포스) / TossPlace — [Play](https://play.google.com/store/apps/details?id=com.tossplace.app.release)
  - `cashnote.com.albatross` 캐시노트 / Korea Credit Data — [Play](https://play.google.com/store/apps/details?id=cashnote.com.albatross)
  - `com.naver.smartplace` 네이버 스마트플레이스센터 / NAVER — [Play](https://play.google.com/store/apps/details?id=com.naver.smartplace)
  - `co.kr.catchtable.partner` 캐치파트너센터 — [Play](https://play.google.com/store/apps/details?id=co.kr.catchtable.partner)
  - `com.tabling.ceoboard` 테이블링 사장님보드 — [Play](https://play.google.com/store/apps/details?id=com.tabling.ceoboard)
  - `com.yanolja.partnercenter.app` NOL 파트너센터 — [Play](https://play.google.com/store/apps/details?id=com.yanolja.partnercenter.app)
  - `kr.goodchoice.partnercenter` 여기어때파트너센터 — [Play](https://play.google.com/store/apps/details?id=kr.goodchoice.partnercenter)
  - `com.goodchoice.abouthereowner` 여기어때 사장님 — [Play](https://play.google.com/store/apps/details?id=com.goodchoice.abouthereowner)
- 택배:
  - `com.cjkoreaexpress` CJ대한통운 오네 — [Play](https://play.google.com/store/apps/details?id=com.cjkoreaexpress)
  - `com.glogis.lemp.malcs` 롯데택배 — [Play](https://play.google.com/store/apps/details?id=com.glogis.lemp.malcs)
  - `com.hanjintransportation.oneclick` 한진택배 — [Play](https://play.google.com/store/apps/details?id=com.hanjintransportation.oneclick)
  - `kr.go.epost.app.findZip` 우체국 (포스트톡 푸시 포함) — [Play](https://play.google.com/store/apps/details?id=kr.go.epost.app.findZip)
  - `com.ilogen.delivery` 로젠택배 — [Play](https://play.google.com/store/apps/details?id=com.ilogen.delivery)
  - `com.sweettracker.smartparcel` 스마트택배 — [Play](https://play.google.com/store/apps/details?id=com.sweettracker.smartparcel)
  - `com.cvsnet.app.mobile.android.postbox` GS25편의점택배 — [Play](https://play.google.com/store/apps/details?id=com.cvsnet.app.mobile.android.postbox)
  - `kr.ac.fspmobile.cu` CU편의점택배 — [Play](https://play.google.com/store/apps/details?id=kr.ac.fspmobile.cu)
  - 혼동 주의: `kr.go.epost.mobile.app` = 우체국쇼핑, `kr.go.epost.postok` = 모바일우편함(전자문서) — [Play](https://play.google.com/store/apps/details?id=kr.go.epost.mobile.app) · [Play](https://play.google.com/store/apps/details?id=kr.go.epost.postok)
- 구매자·메신저:
  - `com.kakao.talk` 카카오톡 — [Play](https://play.google.com/store/apps/details?id=com.kakao.talk)
  - `com.coupang.mobile` 쿠팡 — [Play](https://play.google.com/store/apps/details?id=com.coupang.mobile)
  - `com.naverfin.payapp` 네이버페이 — [Play](https://play.google.com/store/apps/details?id=com.naverfin.payapp)
  - `com.navercorp.navershopping` 네이버플러스 스토어 — [Play](https://play.google.com/store/apps/details?id=com.navercorp.navershopping)
  - `com.towneers.www` 당근 — [Play](https://play.google.com/store/apps/details?id=com.towneers.www)
  - `com.sampleapp` 배달의민족(고객용) — [Play](https://play.google.com/store/apps/details?id=com.sampleapp)
- Play 검색에만 나옴(상세 미확인, "unverified"): `com.nhn.android.search`(네이버), `com.coupang.mobile.eats`(쿠팡이츠), `com.fineapp.yogiyo`(요기요), `com.elevenst`(11번가), `com.ebay.kr.gmarket`(G마켓), `com.ebay.kr.auction`(옥션), `com.musinsa.store`(무신사), `net.bucketplace`(오늘의집), `com.banhala.android`(에이블리), `com.croquis.zigzag`(지그재그), `kr.goodchoice.abouthere`(여기어때), `com.cultsotry.yanolja.nativeapp`(야놀자/NOL), `com.kakaopay.app`(카카오페이) — 2026-12-19 Play 검색 결과 목록(직접 조회)

### Inferences
- 레시피 파일의 앱 출처에는 패키지와 함께 **확인 날짜·확인 방법**을 기록해 두면, 앱 이름 변경(예: 야놀자 → NOL 파트너센터, CJ대한통운 → "CJ대한통운 오네")에도 패키지가 그대로임을 추적할 수 있다.

### Gaps
- 카페24·아임웹·식스샵·고도몰 관리자 앱, 경동택배 소비자 앱, 카카오 쇼핑 판매자센터 앱은 찾지 못했다.

---

## 질문 7. 공식 API vs 알림 전달 — 언제 무엇이 맞나

### Takeaway
같은 데이터를 주는 공식 API가 있다: 네이버 커머스API(스마트스토어 주문 변경 조회), 쿠팡 Open API(윙에서 키 발급·HMAC 서명), 카페24 API(OAuth 2.0, 웹훅 존재 언급), 토스플레이스 Open API(주문 웹훅), 우체국 종적조회 공공 API, 스윗트래커 등 택배 조회 API. API는 **정확·완전**하지만 앱 등록·키 관리·서버 개발이 필요하고(쿠팡 키는 180일마다 재발급) 대부분 폴링이다. 알림 전달은 **개발 없이·여러 플랫폼을 한 번에·승인 없이** 쓰는 소규모 판매자에게 맞다.

### Cited Findings
- 네이버 커머스API는 GitHub 토론방에 릴리즈 노트를 공개(예: v2.34.0, 2024-07 '상품 주문 상세 내역 조회' 클레임 필드 추가) — [commerce-api-naver GitHub](https://github.com/commerce-api-naver/commerce-api/discussions/1841); 비공식 PHP 패키지가 최근 변경 주문을 `lastChangedStatuses`로 폴링하는 예를 보여 줌 — [packagist](https://packagist.org/packages/sejongtf/laravel-naver-commerce)
- 외부 알림톡 솔루션은 스마트스토어센터 [스토어 설정] > [API 관리]에서 주문 API 대행사로 지정해 연동하고, 주문 상태를 일정 주기로 확인한다 — [솔라피 가이드](https://solapi.com/guides/auto-commerce-naver); [비즈고 블로그](https://blog.bizgo.io/howto/smartstore-alimtalk-bizgo-auto-send/)
- 쿠팡 Open API: 윙 '추가판매정보'에서 키 발급, Access Key·Secret Key·업체코드·윙 ID 필요, 키는 180일마다 만료 — [채널톡 OMS 문서](https://docs.channel.io/oms_refundy/ko/articles/7abd1bab); HMAC-SHA256 서명, `api-gateway.coupang.com` — [apis.io 카탈로그](https://apis.io/apis/coupang/coupang-open-api/)
- 카페24 API는 OAuth 2.0 인증 — [카페24 개발자센터](https://developers.cafe24.com/docs-new/docs/guide/oauth2-authentication); 카페24 웹훅 이벤트로 문자 자동 발송을 하는 제3자 문서 — [와이즈트래커 문서](https://document.wisetracker.co.kr/cafe24/webhook); 카페24·아임웹 주문 연동 외주 사례는 5초 주기 폴링 — [크몽](https://kmong.com/gig/807662)
- 토스플레이스 Open API 주문 웹훅 9종 — [토스플레이스 문서](https://docs.tossplace.com/reference/open-api/order/order-events.html)
- 우체국 종적조회 공공 API — [data.go.kr](https://www.data.go.kr/data/15035122/openapi.do); 스윗트래커 추적 API(2021 문서, 키 발급 필요) — [PDF](https://img.sweettracker.net/smartapi_doc/smartAPI_Trace%20API_v1.5.pdf)

### Inferences
- 알림 전달이 여전히 쓸모 있는 경우: ① 개발자가 없는 1인 셀러(키 발급·서명·폴링 서버를 못 만듦) ② 스마트스토어+쿠팡+에이블리+배민처럼 **여러 플랫폼을 한 피드로**(각 API를 따로 붙이지 않고) ③ API 승인이 없거나 제공되지 않는 곳(배달앱 사장님 앱, 숙박 파트너, 예약 앱) ④ API는 있으나 폴링 지연이 싫을 때(푸시는 즉시) ⑤ 택배: 개인 수령인(택배 API를 쓸 이유가 없음).
- 반대로 API가 나은 경우: 대량 판매자·계약 택배 발송인, 주문 상세(옵션·주소·금액)가 꼭 필요한 정산/ERP 연동, 폰이 꺼지거나 알림이 묶일 때도 빠짐없이 받아야 할 때.
- 레시피 설명에 "더 좋은 길이 있으면 알려 주기"(예: "토스플레이스 사용자라면 Open API 웹훅이 더 정확합니다")를 넣으면 신뢰를 얻는다.

### Gaps
- 네이버 커머스API·쿠팡 Open API의 정확한 엔드포인트·웹훅 제공 여부는 공식 문서(SPA라 자동 열람 실패)에서 직접 확인하지 못했다.
- 카페24 웹훅 이벤트 이름·조건 미확인.

---

## 질문 8. 주의점 — 알림톡, 묶음 알림, 앱을 켜 둬야 하는 경우, 합성 알림 예시

### Takeaway
한국 커머스·택배 알림의 큰 몫은 **카카오톡 알림톡**이라 `com.kakao.talk` 알림 하나에 수많은 기업 채널이 섞여 온다. 채널 이름(알림 제목)으로 거르고 본문 단어로 해석해야 하며, 알림톡 실패 시 **같은 내용이 문자로 다시 올 수 있다**. 안드로이드 13+ 알림 권한, 배터리 최적화, 앱이 앞에 떠 있을 때의 앱 안 팝업, 묶음(요약) 알림도 놓침의 원인이다.

### Cited Findings
- 카카오톡 알림톡은 "주문, 결제, 예약, 배송현황 등"을 기업 채널에서 보낸다 — [Google Play 카카오톡](https://play.google.com/store/apps/details?id=com.kakao.talk)
- NotificationListenerService로 카카오톡 알림만 고르는 예: 패키지 `com.kakao.talk` 조건 + extras에서 제목·본문 추출 — [티스토리 예제](https://majg.tistory.com/95); 서비스 선언에는 `BIND_NOTIFICATION_LISTENER_SERVICE` 권한이 필요 — [Android 문서](https://developer.android.com/reference/android/service/notification/NotificationListenerService)
- 알림톡 실패 시 SMS 대체 발송 옵션이 쇼핑몰 솔루션에 있다("알림톡 발송에 실패했을 때 SMS로 대신 보낼지도 선택") — [고도 월간 신기능](https://www.godo.co.kr/main/class/81/monthly-new-features-5551)
- 알림톡 '배송조회' 버튼은 본문 파싱으로 생성되며 CJ대한통운 송장번호가 든 메시지는 버튼 없이 발송 — [NHN Cloud 가이드](https://docs.nhncloud.com/en/Notification/KakaoTalk%20Bizmessage/en/troubleshooting-guide/)
- 샵키퍼는 "백그라운드에서 앱이 실행되면서 주문을 알려드립니다"(앱이 계속 살아 있어야 함) — [Google Play](https://play.google.com/store/apps/details?id=com.bungle.shopkeeper)
- 네이버 톡톡 파트너센터·네이버페이는 알림 권한에 "(OS 버전 13.0 이상 단말에서만 사용)"이라고 적음 — 안드로이드 13 알림 권한을 거부하면 알림 자체가 안 뜸 — [톡톡 파트너센터](https://play.google.com/store/apps/details?id=com.naver.shopping.biztalk) · [네이버페이](https://play.google.com/store/apps/details?id=com.naverfin.payapp)
- 쿠팡 윙 앱은 알림 방해금지 설정이 가능 — [App Store](https://apps.apple.com/kr/app/id1569143887); 카카오스타일 파트너센터도 "방해 금지 시간 설정" — [Google Play](https://play.google.com/store/apps/details?id=com.kakaostyle.partnercenter)
- 택배 문자가 스팸 차단 문구에 걸려 숨겨진다는 이용자 불만 — [삼성 커뮤니티](https://r1.community.samsung.com/t5/%EA%B8%B0%ED%83%80/%EC%8A%A4%ED%8C%B8-%EC%B0%A8%EB%8B%A8%EB%AC%B8%EA%B5%AC%EC%97%90-%EA%B1%B8%EB%A6%B4%EA%B2%8C-%EC%97%86%EB%8A%94%EB%8D%B0-%ED%83%9D%EB%B0%B0-%EB%AC%B8%EC%9E%90-%EC%B0%A8%EB%8B%A8%EB%90%98%EC%8B%9C%EB%8A%94-%EB%B6%84-%EC%9E%88%EB%82%98%EC%9A%94/m-p/24237755/highlight/true)

### Inferences
- **알림톡 레시피 규칙(제안)**: 출처 = `com.kakao.talk` + 알림 제목(채팅방=채널 이름) 목록(예: "CJ대한통운", "롯데택배", "한진택배", "우체국", "로젠택배", "경동택배" — **정확한 채널 이름은 미확인, 기기 캡처로 확정**) + 본문 단어(운송장/배송/도착/배달완료). 카카오톡 알림 본문은 미리보기 설정에 따라 "새 메시지가 있습니다"처럼 가려질 수 있으므로 레시피 화면에서 "카카오톡 알림 미리보기 켜기"를 안내해야 한다(추론, 기기 확인 필요).
- 한 채팅방(채널)에 알림이 여러 개 쌓이면 안드로이드가 묶음(요약) 알림으로 바꾸거나 `MessagingStyle`로 이전 메시지를 함께 담아 보낼 수 있어, **같은 메시지를 두 번 처리**하지 않도록 `(채널, 본문 해시, 시각)`로 중복을 거른다.
- 앱이 앞에 떠 있을 때 일부 판매자·배달 앱은 시스템 알림 대신 앱 안 팝업만 보일 수 있다 → "이 앱을 열어 둔 동안은 못 잡을 수 있음" 경고(요기요 '팝업' 표현, 기기 확인 필요).
- 개인정보: 주문·배달 알림에 구매자 이름·주소·전화가 들어 있을 수 있어 레시피 기본값은 `customerName/address/phone` 칸을 만들지 않거나 가린다.

**합성 알림 예시(가짜, 형식 이해용 — 실제 문구 아님)**

| 레시피 | 출처 | 제목(합성) | 본문(합성) | 기대 결과(요약) |
|---|---|---|---|---|
| 내 택배 도착 | `com.kakao.talk` | CJ대한통운 | 고객님의 택배가 오늘 14~16시 도착 예정입니다. 운송장 0000-0000-0000 | `parcel.v1{carrier:"cj", trackingNumber:"000000000000", status:"out_for_delivery", etaWindow:"14-16"}` |
| 내 택배 도착 | SMS(발신번호 미확인) | — | [우체국] 소포가 배달완료되었습니다. 등기번호 6000000000000 | `parcel.v1{carrier:"epost", status:"delivered"}` |
| 소량 발송 추적 | `com.cvsnet.app.mobile.android.postbox` | GS25편의점택배 | 접수하신 택배가 배송 완료되었어요 | `parcel.v1{status:"delivered", direction:"outbound"}` |
| 쇼핑몰 신규 주문 | `com.navercorp.ncp.sell` | 스마트스토어센터 | [내가게] 신규주문 1건이 있습니다 | `order.v1{platform:"naver_smartstore", eventType:"new_order"}` |
| 쇼핑몰 신규 주문 | `com.coupang.wing` | 쿠팡 윙 | 새 주문 2건이 들어왔어요 | `order.v1{platform:"coupang", eventType:"new_order", count:2}` |
| 무통장 입금 대기 | `com.nhncommerce.shopby.admin` | shop by | 입금대기 주문이 생성되었습니다 (12,000원) | `order.v1{eventType:"payment_pending", amount:12000}` |
| 배달 주문 | `com.woowahan.baeminorder` | 배민사장님 | 새 주문 · 배달 · 23,500원 | `order.v1{platform:"baemin", eventType:"new_order", amount:23500}` |
| 숙박 예약 | `com.yanolja.partnercenter.app` | NOL 파트너센터 | 예약이 취소되었습니다 (12/24 입실, 디럭스) | `booking.v1{platform:"nol", eventType:"cancel"}` |

### Gaps
- 실제 알림 extras 구조(제목이 채널 이름인지, `android.text`에 전문이 들어오는지, `android.bigText`/`MessagingStyle` 사용 여부)를 한국 앱별로 확인한 공개 자료는 없었다 — 기기 캡처(시험대 화면) 필요.

---

## 질문 9. 우선순위 상위 15개 레시피 (한국 커머스·택배·가게)

### Takeaway
"폰에 확실히 오는가(공식 설명 근거)" × "쓰는 사람 수" × "API로 대신하기 어려운가"로 순위를 매겼다. 1위는 개인용 **내 택배 도착 기록**, 그다음은 **스마트스토어·쿠팡 신규 주문**, **배달앱 주문 통합**이다.

### Cited Findings
- 근거는 질문 1~8의 각 출처(Play 설명·공식 문서). 아래 표의 "근거 앱"은 모두 질문 6에서 Play 상세로 확인한 패키지다 — [Google Play 상세 페이지들](https://play.google.com/store/apps/details?id=com.navercorp.ncp.sell)

### Inferences

| 순위 | 레시피 id(제안) | 누가(페르소나) | 출처(채널) | 결과 타입 | 가치 |
|---|---|---|---|---|---|
| 1 | `kr.parcel.inbound` 내 택배 도착 기록 | 모든 개인 | 카카오톡 알림톡(택배사 채널) + 택배사 문자 + 택배앱/스마트택배 푸시 | `parcel.v1` | 도착·분실 기록, 가족 공유, 집 자동화(도착 시 알림) |
| 2 | `kr.seller.naver.orders` 스마트스토어 주문·문의 | 스마트스토어 셀러 | `com.navercorp.ncp.sell` 푸시 | `order.v1` | 개발 없이 실시간 주문 피드·시트 기록 |
| 3 | `kr.seller.coupang.orders` 쿠팡 윙 주문·가격알람 | 쿠팡 셀러 | `com.coupang.wing` 푸시 | `order.v1` | 키 180일 갱신 없는 주문 피드 + 가격 경쟁 알람 |
| 4 | `kr.food.delivery.orders` 배달 주문 통합 | 식당 사장님 | 배민사장님·쿠팡이츠 사장님·요기요 사장님·땡겨요·당근 주문접수 푸시 | `order.v1` | 여러 배달앱 한눈에, 다매장 원격 감시, 미접수 경보 |
| 5 | `kr.seller.multimarket.orders` 멀티마켓 주문 피드 | 여러 마켓 셀러 | 셀러박스·샵키퍼 푸시(+2·3번 출처) | `order.v1` | 마켓별 API 없이 하나의 피드 |
| 6 | `kr.shopping.purchases` 내 구매 기록 | 개인 구매자 | 알림톡(주문/결제/배송 단어) + 쿠팡·네이버 앱 푸시 | `order.v1`(buyer) | 가계부·반품 기한·보증 관리 |
| 7 | `kr.seller.inquiries` 고객 문의·채팅 모으기 | 셀러·CS 담당 | 네이버 톡톡 파트너센터·G마켓 판매자 채팅센터·11번가 셀러오피스(11톡·긴급문의)·스마트스토어 문의 | `message.v1`+`order.v1{inquiry}` | 응답 시간 관리, 팀 공유(슬랙 등) |
| 8 | `kr.lodging.reservations` 숙박 예약 통합 | 펜션·모텔 사장님 | NOL 파트너센터·여기어때파트너센터·여기어때 사장님 푸시 | `booking.v1` | 예약·취소·매진 한 피드, 이중예약 방지 보조 |
| 9 | `kr.restaurant.reservations` 식당 예약·웨이팅 | 식당·미용 등 | 캐치파트너센터·스마트플레이스·카카오비즈니스 파트너센터·테이블링 | `booking.v1` | 예약 장부 자동화 |
| 10 | `kr.parcel.outbound.small` 소량 발송 추적 | 중고판매자·소상공인 | 우체국 발송인 문자(배달완료)·GS25/CU 택배앱·CJ 오네·롯데 앱 | `parcel.v1` | 보낸 물건 배송완료 증빙 |
| 11 | `kr.seller.payment_pending` 무통장 입금 대기 주문 | 자사몰 운영자 | shop by·메이크샵 푸시(입금대기/입금확인) | `order.v1` | 은행 입금 레시피와 짝지어 **입금 자동 확인**(입금바로 흐름) |
| 12 | `kr.seller.fashion.orders` 패션 플랫폼 주문 | 지그재그·에이블리 셀러 | 카카오스타일 파트너센터·에이블리 내마켓관리 | `order.v1` | 직진배송 마감·주문 피드 |
| 13 | `kr.seller.11st.alerts` 11번가 긴급알림·데일리리포트 | 11번가 셀러 | `com.elevenst.seller` | `order.v1{daily_report, urgent}` | 하루 2회 매출 요약 기록 |
| 14 | `kr.pos.sales` 가게 매출·POS 알림 | 오프라인 가게 | 토스 사장님(포스)·캐시노트(앱·카카오톡) | `order.v1`/`sales.v1` | 일 매출 기록(토스플레이스는 API 웹훅 권장 안내) |
| 15 | `kr.daangn.business` 당근 비즈 주문·채팅 | 동네 가게·중고 판매자 | 당근 주문접수·당근 채팅 알림 | `order.v1`/`message.v1` | 동네 주문·문의 기록(개인 대화라 기본 꺼짐) |

- 새 결과 타입 제안: `parcel.v1`, `order.v1`(판매자·구매자 공용, `role: seller|buyer`), `booking.v1`, (선택) `sales.v1`. 모두 `raw`(제목·본문·출처·시각)를 함께 보낸다.
- 레시피마다 "더 좋은 길" 안내: 1·10번 대량 발송인 → 택배 조회 API(스윗트래커·우체국 공공 API), 2·3번 대형 셀러 → 커머스API/쿠팡 Open API, 14번 → 토스플레이스 Open API 웹훅.

### Gaps
- 순위는 공식 설명 근거와 추론으로 정했다. 실제 이용자 수·알림 형식은 기기 캡처와 사용자 피드백으로 보정해야 한다.
- 택배사 알림톡 채널 이름·문자 발신번호, 판매자 앱 알림 본문 형식이 확정되지 않아 1·2·3·4번의 **해석 규칙(정규식)은 아직 쓸 수 없다**. 첫 단계는 "원문 그대로 보내기(raw)" + 기기 캡처 수집이다.
