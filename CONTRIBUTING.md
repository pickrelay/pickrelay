# 기여 안내 · Contributing

PickyRelay는 누구나 보탤 수 있는 공개 소스 앱입니다. 코드를 몰라도 보탤 수 있습니다.
무엇을 어떻게 보내면 되는지 적었습니다. 글은 한국어나 영어로 써 주세요.

## 보태는 길

### 문자 · 알림의 모양 알려 주기 — 코드를 몰라도 됩니다

앱이 은행이나 카드사의 글에서 금액과 이름을 읽으려면, 그 글이 어떤 모양으로 오는지 알아야 합니다. 모양을 알려 주는 것이 가장 큰 도움입니다.

- **앱에서**: '이 알림 모양 기부하기'를 누릅니다. 앱이 숫자를 다른 숫자로 바꾸고 이름처럼 보이는 곳을 가린 뒤, 공개될 글 전체를 먼저 보여 줍니다. GitHub 계정이 없어도 올릴 수 있습니다.
- **GitHub에서**: [새 이슈](https://github.com/pickyrelay/pickyrelay/issues/new/choose)에서 셋 가운데 하나를 고릅니다.
  - **모양 구함** — 이 은행 · 카드 · 앱도 읽어 달라고 할 때
  - **모양 기부** — 가린 예시 글을 직접 올릴 때
  - **규칙이 깨졌어요** — 전에는 읽히던 글이 읽히지 않거나 틀리게 읽힐 때

어느 은행 · 앱을 어디까지 읽는지는 [현황표](recipes/STATUS.md)에 있습니다.

### 레시피 고치기 · 더하기

레시피는 '어느 번호 · 어느 앱의 글을 어떻게 읽을지'를 적은 파일입니다. 코드가 아니라 설명이라서, 정규식을 쓸 줄 알면 고칠 수 있습니다.
차례는 [recipes/README.md](recipes/README.md#레시피를-고치거나-더하려면)에 있습니다. 레시피 제안이 어떻게 받아들여지는지는 [결정 규칙](GOVERNANCE.md)에 있습니다.

### 코드 고치기

- 고장을 고치는 작은 PR은 바로 보내 주세요.
- 기능을 더하거나 화면 · 글을 바꾸는 일은 **이슈로 먼저** 이야기해 주세요. 화면의 모양과 글은 정해 둔 것이 있고([docs/화면-설계.md](docs/화면-설계.md) · [docs/화면-글.md](docs/화면-글.md)), 아래의 '받지 않는 것'도 있습니다. 받지 못할 일에 시간을 쓰시지 않았으면 합니다.
- 받는 서버를 만드는 분께 필요한 것(보내는 모양 · 서명 · 해석기)은 [contracts/](contracts/README.md)와 [parsers/](parsers/)에 있습니다.

## 보내기 전에

- **실제로 받은 글을 넣지 마세요.** 시험 글 · 예시 · 이슈 · PR 어디에도 진짜 문자와 알림의 글, 진짜 서버 주소, 비밀 열쇠를 넣지 않습니다. 모양만 같게 지어낸 글을 씁니다 — 사람 이름 · 금액 · 계좌 번호 모두. 올린 것은 누구나 보고, 지워도 복사본이 남을 수 있습니다.
- **검사를 돌려 주세요.** 고친 곳의 검사만 돌려도 됩니다. PR을 올리면 GitHub가 전부 다시 돌립니다([checks.yml](.github/workflows/checks.yml)).
  - 앱(JDK 17 · 안드로이드 SDK): `./gradlew testDirectDefaultDebugUnitTest testPlayDefaultDebugUnitTest :contracts:test :build-logic:test`
  - JavaScript(Node.js 20 이상): `parsers/js` · `receivers/google-sheets` · `relay` · `tools/status-table` · `tools/release` · `site` 폴더에서 `node --test`
  - Python(3.9 이상): `parsers/python` 폴더에서 `python3 -m unittest discover -s tests`
  - 소개 홈페이지(`www/`): [www/README.md](www/README.md)에 적힌 대로
- **이 저장소에 합쳐진 PR이 아직 없는 분의 PR은 검사가 바로 돌지 않습니다.** 관리자가 눌러 주어야 돕니다(GitHub의 설정).
- **라이브러리를 더하거나 판을 바꾸면** 내려받는 파일의 지문 목록도 다시 만들어야 합니다. 방법은 [docs/이어서-개발하기.md](docs/이어서-개발하기.md)의 '꼭 지킬 것 · 함정'에 있습니다.

## 라이선스

PR을 보내면, 보낸 것을 이 저장소와 같은 조건으로 내놓는 데 동의하는 것입니다. 따로 서명할 것은 없습니다.

- `recipes/` 폴더 안의 것: [CC0 1.0](recipes/README.md#라이선스) — 누구나 조건 없이 쓸 수 있습니다.
- 그 밖의 것: [Apache-2.0](LICENSE)

다른 곳의 코드를 가져올 때는 MIT · Apache · BSD 같은 라이선스의 것만 가져오고, 어디서 왔는지와 그 라이선스를 적어 주세요([NOTICE](NOTICE) · `third_party/`).
GPL · AGPL이거나 라이선스가 없는 곳의 코드는 가져오지 않습니다 — 번호나 글의 모양 같은 사실만 참고합니다.

## 받지 않는 것

이 앱이 하지 않기로 정한 것입니다. 이런 PR은 받지 않습니다. 바꾸자는 생각이 있으면 이슈로 이야기해 주세요 — 정하는 것은 관리자입니다([결정 규칙](GOVERNANCE.md)).

- 접근성 권한(AccessibilityService)이나 연락처 권한을 쓰는 것
- 로그인 · 광고 · 사용 통계 · 오류 보고처럼, 이용자가 고르지 않은 것이 폰 밖으로 나가게 하는 것. 구글 로그인 · Firebase · Play 서비스 라이브러리도 넣지 않습니다.
- 무엇을 보낼지 앱이 대신 막는 것 — '늘 빼기'나 끌 수 없는 규칙을 새로 만드는 것. 본인 폰에서 본인 서버로 보내는 앱입니다.
- 조르는 화면 — 늘 떠 있는 "보내는 중" 알림 · 주기적 확인 · 잠금 확인
- 레시피가 보낼 곳을 정하는 것
- 구글 플레이판에 문자 권한이나 문자를 읽는 코드를 넣는 것
- 앱 서명 키나 비밀번호를 읽는 줄을 빌드에 넣는 것

## 보낸 뒤

관리자가 읽고 답합니다. 관리자는 지금 한 사람이라 며칠 걸릴 수 있습니다.
무엇이 어떻게 받아들여지는지는 [결정 규칙](GOVERNANCE.md)에 있습니다.

## 그 밖에

- **보안 문제**는 이슈에 쓰지 말고 [SECURITY.md](SECURITY.md)의 길로 알려 주세요.
- **질문**은 [이슈](https://github.com/pickyrelay/pickyrelay/issues)로 해 주세요. 양식에 맞지 않으면 빈 이슈로 쓰면 됩니다.
- **전용 앱(포크)**을 만든다면 기댈 것은 [contracts/](contracts/README.md)에 있습니다. 엔진을 고쳐야 하면 포크에서 고치지 말고 이 저장소에 PR로 보내 주세요 — 그래야 포크가 멀어지지 않습니다.

---

PickyRelay is an open-source app that anyone can help with. You don't need to write code to help.
This page says what to send and how. Write in Korean or English.

## Ways to help

### Tell us what a message looks like — no code needed

To read the amount and the name in a bank's or a card company's message, the app has to know what that message looks like. Telling us is the biggest help.

- **In the app**: tap “Contribute this format”. The app changes the digits, hides anything that looks like a name, and shows you everything that will go public before it posts. You don't need a GitHub account.
- **On GitHub**: open a [new issue](https://github.com/pickyrelay/pickyrelay/issues/new/choose) and pick one of three.
  - **Format wanted** — ask for a bank, card or app to be read
  - **Contribute a format** — post a masked sample by hand
  - **A rule broke** — a message that used to be read no longer is, or is read wrongly

The [status table](recipes/STATUS.md) shows which banks and apps are read, and how far.

### Fix or add a recipe

A recipe is a file that says which senders and apps to read, and how. It is a description, not code: if you can write a regular expression, you can change one.
The steps are in [recipes/README.md](recipes/README.md#레시피를-고치거나-더하려면) (in Korean). [How decisions are made](GOVERNANCE.md) says how a recipe proposal is accepted.

### Change the code

- Send small fixes straight away as a pull request.
- For a new feature, or a change to a screen or its words, **open an issue first**. The screens and their words are already settled ([docs/화면-설계.md](docs/화면-설계.md) and [docs/화면-글.md](docs/화면-글.md), in Korean), and some things are not accepted at all (see below). We would rather you didn't spend time on something we can't take.
- If you are building a server that receives the messages, what you need (the payload, the signature, the parsers) is in [contracts/](contracts/README.md) and [parsers/](parsers/).

## Before you send

- **Never include a real message.** Not in tests, examples, issues or pull requests: no real text or notification, no real server address, no real key. Make up text of the same shape, including names, amounts and account numbers. What you post is public, and copies may remain after it is deleted.
- **Run the checks.** Running the ones for what you changed is enough. GitHub runs all of them again on your pull request ([checks.yml](.github/workflows/checks.yml)).
  - App (JDK 17 and the Android SDK): `./gradlew testDirectDefaultDebugUnitTest testPlayDefaultDebugUnitTest :contracts:test :build-logic:test`
  - JavaScript (Node.js 20 or newer): `node --test` in `parsers/js`, `receivers/google-sheets`, `relay`, `tools/status-table`, `tools/release` and `site`
  - Python (3.9 or newer): `python3 -m unittest discover -s tests` in `parsers/python`
  - The homepage (`www/`): as [www/README.md](www/README.md) says (in Korean)
- **Until one of your pull requests has been merged here, the checks don't start by themselves.** The maintainer has to approve the run (a GitHub setting).
- **If you add a library or change its version**, the list of fingerprints of downloaded files has to be made again. The section '꼭 지킬 것 · 함정' of [docs/이어서-개발하기.md](docs/이어서-개발하기.md) says how (in Korean).

## Licence

By sending a pull request you agree to release what you send under the same terms as this repository. There is nothing to sign.

- Everything inside `recipes/`: [CC0 1.0](recipes/README.md#라이선스). Anyone may use it with no conditions.
- Everything else: [Apache-2.0](LICENSE)

When you bring in code from elsewhere, take it only from projects under a licence such as MIT, Apache or BSD, and say where it came from and under which licence ([NOTICE](NOTICE) and `third_party/`).
Don't bring in code from a project under the GPL or AGPL, or from one with no licence. Use only facts from it, such as a sender's number or the shape of a message.

## What we don't accept

These are things this app has decided not to do. Pull requests that do them are not accepted. If you think one of them should change, open an issue. The maintainer decides ([How decisions are made](GOVERNANCE.md)).

- Using the accessibility permission (AccessibilityService) or the contacts permission
- Anything that sends out of the phone what the user did not choose: sign-in, ads, usage statistics, crash reports. Google Sign-In, Firebase and the Play services libraries stay out too.
- The app deciding for the user what may be sent: a new “always leave out” list, or a rule that can't be turned off. This app sends from your own phone to your own server.
- Nagging screens: a notification that always says “sending”, regular check-ups, a lock check
- A recipe that names where to send
- The texts permission, or code that reads texts, in the edition on Google Play
- A line in the build that reads the app signing key or its password

## After you send

The maintainer reads it and answers. There is one maintainer for now, so it may take a few days.
[How decisions are made](GOVERNANCE.md) says what is accepted and how.

## Other things

- **Security problems**: don't open an issue. Report them the way [SECURITY.md](SECURITY.md) says.
- **Questions**: open an [issue](https://github.com/pickyrelay/pickyrelay/issues). If no form fits, use a blank one.
- **Your own app (a fork)**: what you can rely on is in [contracts/](contracts/README.md). If the engine needs a change, send it here as a pull request instead of changing it in your fork. That keeps your fork from drifting away.
