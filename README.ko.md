# PickyRelay · 피키릴레이

[English](README.md) · **한국어**

내 폰의 문자와 앱 알림 가운데 내가 고른 것만, 내가 정한 서버로 보내는 공개 소스 안드로이드 앱입니다. 가입도 로그인도 없고, 만든 사람의 서버를 거치지 않습니다.

| 무엇을 보낼지 고르고 | 보낼 곳을 넣으면 | 고른 것만 나갑니다 |
|---|---|---|
| <img src="fastlane/metadata/play/ko-KR/images/phoneScreenshots/5-choose.png" width="240" alt="은행 거래내역 저장. 문자와 앱 알림을 둘 다 읽고, 농협은행과 우리은행에 표시했습니다."> | <img src="fastlane/metadata/play/ko-KR/images/phoneScreenshots/6-server.png" width="240" alt="어디로 보낼까요? 내 서버 주소를 넣으면 무엇이 나가는지 아래에 보입니다."> | <img src="fastlane/metadata/play/ko-KR/images/phoneScreenshots/2-home.png" width="240" alt="홈 화면. 오늘 온 48건 가운데 6건만 나갔어요."> |

- **고른 것만 폰을 떠납니다.** 번호 · 앱 · 대화방을 골라서 보내거나 전체를 보냅니다. 고르지 않은 것은 폰에 그대로 있습니다.
- **내 폰에서 내 서버로 바로 갑니다.** 중간에 거치는 곳이 없고, 레시피가 보낼 곳을 바꿀 수 없습니다.
- **광고 · 사용 통계 · 오류 보고가 없습니다.** 앱이 어디에 연결했는지는 앱 안의 '이 앱이 연결하는 곳'에서 볼 수 있습니다.
- **허락은 쓰는 것만 받습니다.** 문자 읽기와 앱 알림 읽기 가운데 쓰는 것만 켭니다. 접근성 권한은 쓰지 않습니다.
- **알아서 보냅니다.** 앱을 닫아 두어도 고른 것이 나가고, 보내지 못한 것은 다시 보냅니다.

## 앱 받기

- **한국에서는**: [구글 플레이](https://play.google.com/store/apps/details?id=io.github.pickyrelay.play)에서 받습니다.
- **다른 나라에서는**: 구글 플레이에 아직 열지 않았습니다. [직접 빌드하기](#직접-빌드하기)를 봅니다. GitHub에는 앱 파일(APK)을 내놓지 않았습니다.

안드로이드 8.0부터 됩니다.

## 내 서버가 받는 것

문자나 알림 한 건이 `POST` 한 번으로 갑니다. 본문은 JSON입니다. 은행 문자를 레시피가 읽으면 이렇게 갑니다(지어낸 거래입니다).

```json
{
  "schema": 1,
  "eventId": "01JF8M2Q7T3W9K4C6X5B0N1R2D",
  "test": false,
  "recipe": { "id": "kr.bank.transactions", "version": 1 },
  "parsed": {
    "type": "transaction.v1",
    "institution": "nh",
    "direction": "in",
    "amount": "73000",
    "currency": "KRW",
    "counterparty": "홍길동",
    "balance": "123189",
    "accountMask": "352-****-4054-93",
    "occurredAt": "2026-11-04T23:34:00+09:00",
    "rule": "nh-2",
    "ruleVersion": 1,
    "confidence": "high",
    "dedupeKey": "97b180c48cd538b62ebd4bc95b21fb52",
    "extra": {}
  },
  "raw": {
    "type": "raw.v1",
    "source": "sms",
    "from": "15882100",
    "app": null,
    "title": null,
    "text": "농협 입금73,000원 11/04 23:34 352-****-4054-93 홍길동 잔액123,189원",
    "receivedAt": "2026-11-04T23:34:41+09:00",
    "redacted": false
  }
}
```

- 200번대로 답하면 받은 것입니다. 그 밖의 답은 보내지 못한 것으로 치고, 잠시 뒤에 다시 보냅니다.
- 답이 중간에 사라지면 같은 것이 두 번 올 수 있습니다. 이미 받은 `eventId`면 건너뜁니다.
- 앱에서 비밀 열쇠를 정하면 요청마다 서명(HMAC-SHA256)이 붙어서, 내 폰이 보낸 것인지 서버가 확인할 수 있습니다. [확인하는 법](contracts/signing.ko.md)에 Node.js와 Python 코드가 있습니다.
- 레시피가 읽지 못하는 글이나 직접 고른 것에는 `parsed`가 없고, 받은 글(`raw`)만 갑니다. [보내는 모양 모두 보기](contracts/README.ko.md).
- 내 서버에서 레시피로 직접 읽을 수도 있습니다 — [해석기](parsers/README.ko.md)(JavaScript · Python).
- 서버가 없으면 [구글 시트로 받습니다](receivers/google-sheets/README.md).

## 레시피

레시피를 고르면 필요한 설정이 저절로 채워집니다 — 어느 번호와 앱을 읽을지, 받은 글을 어떻게 나눌지. 새 레시피는 앱을 업데이트하지 않아도 들어옵니다.

| 레시피 | 나라 | 보내는 것 |
|---|---|---|
| 은행 거래내역 저장(농협은행 · 지역 농·축협 · KB국민은행 · 우리은행 · IBK기업은행) | 한국 | 입금인지 출금인지 · 금액 · 이름 · 잔액 · 시각으로 나눈 것과 받은 글. 앱 알림은 받은 글만 보내는 은행도 있습니다 |
| 카드 결제 내역 | 한국 | 받은 글 그대로 |
| 메신저 알림(카카오톡 · WhatsApp · LINE 등) | 모든 나라 | 받은 글 그대로 |

여기에 없는 은행 · 번호 · 앱은 '직접 고르기'로 골라서 받은 글 그대로 보냅니다. 어느 곳을 어디까지 읽는지는 [현황표](recipes/STATUS.ko.md)에 있습니다. 쓰는 은행의 레시피가 없으면 앱에서 '이 알림 모양 기부하기'를 눌러 주세요.

## 직접 빌드하기

JDK 17과 안드로이드 SDK가 있어야 합니다(SDK는 안드로이드 스튜디오를 깔면 함께 깔립니다).
SDK가 있는 폴더를 환경 변수 `ANDROID_HOME`에 적어 두고 이렇게 합니다.

```bash
git clone https://github.com/pickyrelay/pickyrelay.git
cd pickyrelay
./gradlew :app:assembleDirectDefaultDebug
```

만든 앱은 `app/build/outputs/apk/directDefault/debug/app-direct-default-debug.apk`입니다. 폰으로 옮겨서 누르면 깔립니다.
윈도우에서는 `./gradlew` 대신 `gradlew.bat`를 씁니다(아직 맥과 리눅스에서만 해 보았습니다).

- 알림 읽기가 눌리지 않으면: 폰 설정에서 이 앱의 '앱 정보'를 열고, 오른쪽 위 점 세 개 → '제한된 설정 허용'을 누릅니다.
- 구글 플레이에서 받은 앱과는 다른 앱으로 깔립니다. 둘 다 켜 두면 같은 문자가 두 번 가므로 하나만 켜 둡니다.
- 이렇게 만든 것은 시험판입니다('피키릴레이 화면 목록'이라는 아이콘이 하나 더 생깁니다). 오래 쓸 앱은 내 키로 서명해서 만듭니다 — [docs/내놓기.md](docs/내놓기.md).

### 고쳐서 내 앱으로 배포하려면

1. `brands/myapp/`처럼 새 폴더를 만들고, 그 안의 `brand.json`에 내 앱의 이름과 패키지 이름을 적습니다.
   [가장 짧은 예](contracts/brand/examples/valid/smallest.json)를 복사해서 시작합니다(`id`는 폴더 이름과 같아야 합니다). 나머지 칸은 [여기](contracts/README.ko.md#전용-앱이-알아-둘-것-brand)에 적혀 있습니다.
   아이콘은 `brands/default/icon/` 폴더를 그 안에 복사한 뒤 내 그림으로 바꿉니다.
2. 폴더 이름을 넣어서 만듭니다 — `./gradlew :app:assembleDirectMyappDebug`.
3. 개인정보 처리방침은 내 것으로 씁니다. 앱 안의 글은 [docs/화면-글.md](docs/화면-글.md)의 `policy_`로 시작하는 줄입니다.
4. 배포할 파일은 `tools/build-release.sh`로 만듭니다. 그 파일의 `brand=default` 줄을 내 폴더 이름으로 바꾸고, 바꾼 것을 커밋한 뒤에 돌립니다.
   내 키를 만들어 서명하는 차례는 [docs/내놓기.md](docs/내놓기.md)에 있습니다. 구글 플레이에 올리려면 문자 권한 심사를 따로 받아야 합니다.

## 진짜 앱인지 확인하기

폰에 깔린 앱의 지문(SHA-256)을 [AppVerifier](https://github.com/soupslurpr/AppVerifier) 같은 다른 앱으로 보고 아래와 견줍니다. 같으면 진짜입니다.

구글 플레이에서 받은 앱(`io.github.pickyrelay.play`):

- 안드로이드 16까지: `CF:D9:76:97:EF:5A:02:FD:D2:51:02:F5:16:55:3F:73:63:A0:4D:DA:85:8C:F0:5C:0B:69:71:CB:BE:DE:3B:D7`
- 안드로이드 17부터: `F3:D6:9F:75:44:48:1D:84:A3:50:35:D8:A1:2E:61:C4:DC:63:EF:9A:80:D8:B9:23:27:00:0B:F2:4D:1C:AA:88`와 `5E:75:77:C6:7C:55:8F:72:BB:E3:42:F1:9A:45:CB:20:E1:B0:4F:CC:9B:AC:11:09:60:AD:57:C9:25:17:40:34` 둘

GitHub과 F-Droid에는 앱을 내놓지 않았습니다.

## 보태기

- [CONTRIBUTING.ko.md](CONTRIBUTING.ko.md): 보태는 길 · 보내기 전에 할 것 · 받지 않는 것.
- [GOVERNANCE.ko.md](GOVERNANCE.ko.md): 누가 어떻게 정하나.
- [SECURITY.ko.md](SECURITY.ko.md): 보안 문제를 찾았다면 누구나 보는 이슈 말고 따로 알리는 길.
- 질문은 [이슈](https://github.com/pickyrelay/pickyrelay/issues)로 해 주세요.

## 이 저장소에 있는 것

| 폴더 | 무엇 |
|---|---|
| [`app/`](app) | 안드로이드 앱(Kotlin · Jetpack Compose) |
| [`contracts/`](contracts/README.ko.md) | 밖에서 믿고 쓸 수 있는 약속 — 보내는 모양 · 서명 · 레시피 파일 등 |
| [`recipes/`](recipes/README.ko.md) | 레시피와 그 시험 글 |
| [`parsers/`](parsers/README.ko.md) | 내 서버에서 레시피로 읽는 해석기(JavaScript · Python) |
| [`receivers/google-sheets/`](receivers/google-sheets/README.md) | 구글 시트로 받기 |
| [`brands/`](brands) | 이 코드로 만드는 앱마다의 이름 · 아이콘 · 주소 |
| [`relay/`](relay/README.md) | GitHub 계정이 없는 사람의 기부를 대신 올리는 중계 |
| [`site/`](site/README.md) | [pickyrelay.github.io/pickyrelay](https://pickyrelay.github.io/pickyrelay/ko/)를 만드는 곳 — 날마다 새로 만드는 현황표와 서명한 레시피 목록 |
| [`www/`](www/README.md) | [pickyrelay.com](https://pickyrelay.com/ko/)을 만드는 곳 — 앱을 처음 듣는 사람이 읽는 쪽 |
| [`docs/`](docs) | 설계 · 작업 기록 · 새 판을 내놓는 법. 코드를 맡았다면 [docs/이어서-개발하기.md](docs/이어서-개발하기.md)부터 봅니다 |

## 라이선스

코드는 [Apache-2.0](LICENSE)입니다([NOTICE](NOTICE)도 봐 주세요). 레시피 자료는 [CC0 1.0](recipes/README.ko.md#라이선스)이라 누구나 조건 없이 쓸 수 있습니다.

은행 · 카드사 · 메신저 회사와 관계없이 만든 앱입니다. 그 이름들은 각 회사의 것입니다.
