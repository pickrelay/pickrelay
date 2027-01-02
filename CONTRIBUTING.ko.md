# 기여 안내

[English](CONTRIBUTING.md) · **한국어**

PickyRelay는 누구나 보탤 수 있는 공개 소스 앱입니다. 코드를 몰라도 보탤 수 있습니다.
무엇을 어떻게 보내면 되는지 적었습니다. 글은 영어나 한국어로 써 주세요.

## 보태는 길

### 문자 · 알림의 모양 알려 주기 — 코드를 몰라도 됩니다

앱이 은행이나 카드사의 글에서 금액과 이름을 읽으려면, 그 글이 어떤 모양으로 오는지 알아야 합니다. 모양을 알려 주는 것이 가장 큰 도움입니다.

- **앱에서**: '이 알림 모양 기부하기'를 누릅니다. 앱이 숫자를 다른 숫자로 바꾸고 이름처럼 보이는 곳을 가린 뒤, 공개될 글 전체를 먼저 보여 줍니다. GitHub 계정이 없어도 올릴 수 있습니다.
- **GitHub에서**: 셋 가운데 맞는 양식으로 이슈를 엽니다.
  - [**모양 구함**](https://github.com/pickyrelay/pickyrelay/issues/new?template=ko-1-format-wanted.yml) — 이 은행 · 카드 · 앱도 읽어 달라고 할 때
  - [**모양 기부**](https://github.com/pickyrelay/pickyrelay/issues/new?template=ko-2-format-contribution.yml) — 가린 예시 글을 직접 올릴 때
  - [**규칙이 깨졌어요**](https://github.com/pickyrelay/pickyrelay/issues/new?template=ko-3-rule-broken.yml) — 전에는 읽히던 글이 읽히지 않거나 틀리게 읽힐 때

어느 은행 · 앱을 어디까지 읽는지는 [현황표](recipes/STATUS.ko.md)에 있습니다.

### 레시피 고치기 · 더하기

레시피는 '어느 번호 · 어느 앱의 글을 어떻게 읽을지'를 적은 파일입니다. 코드가 아니라 설명이라서, 정규식을 쓸 줄 알면 고칠 수 있습니다.
차례는 [recipes/README.ko.md](recipes/README.ko.md#레시피를-고치거나-더하려면)에 있습니다. 레시피 제안이 어떻게 받아들여지는지는 [결정 규칙](GOVERNANCE.ko.md)에 있습니다.

### 코드 고치기

- 고장을 고치는 작은 PR은 바로 보내 주세요.
- 기능을 더하거나 화면 · 글을 바꾸는 일은 **이슈로 먼저** 이야기해 주세요. 화면의 모양과 글은 정해 둔 것이 있고([docs/화면-설계.md](docs/화면-설계.md) · [docs/화면-글.md](docs/화면-글.md)), 아래의 '받지 않는 것'도 있습니다. 받지 못할 일에 시간을 쓰시지 않았으면 합니다.
- 받는 서버를 만드는 분께 필요한 것(보내는 모양 · 서명 · 해석기)은 [contracts/](contracts/README.ko.md)와 [parsers/](parsers/README.ko.md)에 있습니다.

### 이 글들을 다른 말로 옮기기

이 저장소의 주 언어는 영어입니다. 옮긴 글은 영어 글 옆에, 이름에 그 말의 표시를 넣은 파일로 둡니다 — `README.md`는 영어, `README.ko.md`는 한국어입니다.

- **이슈로 먼저** 알려 주세요. 그 말을 읽는 다른 사람도 함께 볼 수 있게 하려는 것입니다.
- 제목과 그 차례를 같게 두고, 모든 말의 글 맨 위에 있는 말 고르는 줄에 새 말을 더합니다.
- 예시는 옮기지 않습니다. 그 글을 읽을 나라의 은행과 글로, 아래에 적은 대로 지어내서 씁니다.
- `tools/docs` 폴더에서 `node --test`를 돌리면 빠진 대목과 끊긴 링크를 알려 줍니다.

## 보내기 전에

- **실제로 받은 글을 넣지 마세요.** 시험 글 · 예시 · 이슈 · PR 어디에도 진짜 문자와 알림의 글, 진짜 서버 주소, 비밀 열쇠를 넣지 않습니다. 모양만 같게 지어낸 글을 씁니다 — 사람 이름 · 금액 · 계좌 번호 모두. 올린 것은 누구나 보고, 지워도 복사본이 남을 수 있습니다.
- **검사를 돌려 주세요.** 고친 곳의 검사만 돌려도 됩니다. PR을 올리면 GitHub가 전부 다시 돌립니다([checks.yml](.github/workflows/checks.yml)).
  - 앱(JDK 17 · 안드로이드 SDK): `./gradlew testDirectDefaultDebugUnitTest testPlayDefaultDebugUnitTest :contracts:test :build-logic:test`
  - JavaScript(Node.js 20 이상): `parsers/js` · `receivers/google-sheets` · `relay` · `tools/status-table` · `tools/release` · `tools/docs` · `site` 폴더에서 `node --test`
  - Python(3.9 이상): `parsers/python` 폴더에서 `python3 -m unittest discover -s tests`
  - 소개 홈페이지(`www/`): [www/README.md](www/README.md)에 적힌 대로
- **이 저장소에 합쳐진 PR이 아직 없는 분의 PR은 검사가 바로 돌지 않습니다.** 관리자가 눌러 주어야 돕니다(GitHub의 설정).
- **라이브러리를 더하거나 판을 바꾸면** 내려받는 파일의 지문 목록도 다시 만들어야 합니다. 방법은 [docs/이어서-개발하기.md](docs/이어서-개발하기.md)의 '꼭 지킬 것 · 함정'에 있습니다.

## 라이선스

PR을 보내면, 보낸 것을 이 저장소와 같은 조건으로 내놓는 데 동의하는 것입니다. 따로 서명할 것은 없습니다.

- `recipes/` 폴더 안의 것: [CC0 1.0](recipes/README.ko.md#라이선스) — 누구나 조건 없이 쓸 수 있습니다.
- 그 밖의 것: [Apache-2.0](LICENSE)

다른 곳의 코드를 가져올 때는 MIT · Apache · BSD 같은 라이선스의 것만 가져오고, 어디서 왔는지와 그 라이선스를 적어 주세요([NOTICE](NOTICE) · `third_party/`).
GPL · AGPL이거나 라이선스가 없는 곳의 코드는 가져오지 않습니다 — 번호나 글의 모양 같은 사실만 참고합니다.

## 받지 않는 것

이 앱이 하지 않기로 정한 것입니다. 이런 PR은 받지 않습니다. 바꾸자는 생각이 있으면 이슈로 이야기해 주세요 — 정하는 것은 관리자입니다([결정 규칙](GOVERNANCE.ko.md)).

- 접근성 권한(AccessibilityService)이나 연락처 권한을 쓰는 것
- 로그인 · 광고 · 사용 통계 · 오류 보고처럼, 이용자가 고르지 않은 것이 폰 밖으로 나가게 하는 것. 구글 로그인 · Firebase · Play 서비스 라이브러리도 넣지 않습니다.
- 무엇을 보낼지 앱이 대신 막는 것 — '늘 빼기'나 끌 수 없는 규칙을 새로 만드는 것. 본인 폰에서 본인 서버로 보내는 앱입니다.
- 조르는 화면 — 늘 떠 있는 "보내는 중" 알림 · 주기적 확인 · 잠금 확인
- 레시피가 보낼 곳을 정하는 것
- 앱 서명 키나 비밀번호를 읽는 줄을 빌드에 넣는 것

## 보낸 뒤

관리자가 읽고 답합니다. 관리자는 지금 한 사람이라 며칠 걸릴 수 있습니다.
무엇이 어떻게 받아들여지는지는 [결정 규칙](GOVERNANCE.ko.md)에 있습니다.

## 그 밖에

- **보안 문제**는 이슈에 쓰지 말고 [SECURITY.ko.md](SECURITY.ko.md)의 길로 알려 주세요.
- **질문**은 [이슈](https://github.com/pickyrelay/pickyrelay/issues)로 해 주세요. 양식에 맞지 않으면 빈 이슈로 쓰면 됩니다.
- **전용 앱**(포크)을 만든다면 기댈 것은 [contracts/](contracts/README.ko.md)에 있습니다. 엔진을 고쳐야 하면 포크에서 고치지 말고 이 저장소에 PR로 보내 주세요 — 그래야 포크가 멀어지지 않습니다.
