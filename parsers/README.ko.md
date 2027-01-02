# 해석기 (parsers/)

[English](README.md) · **한국어**

PickyRelay 앱이 보낸 문자 · 앱 알림을 **서버에서 다시 읽는** 작은 라이브러리다.
앱과 같은 레시피를 같은 차례로 읽어서 같은 결과(`transaction.v1` — 금액 · 이름 · 잔액 · 시각)를 낸다.
읽지 못한 글은 숨기지 않고 `unparsed`와 그 까닭을 돌려준다.

| 폴더 | 언어 | 깔기 — 내 서버의 프로젝트 폴더에서, 받아 둔 이 저장소를 가리킨다 |
|---|---|---|
| [`js/`](js/README.ko.md) | JavaScript — Node.js 18 이상 | `npm install <저장소를 받은 폴더>/parsers/js` |
| [`python/`](python/README.ko.md) | Python 3.9 이상 | `pip install <저장소를 받은 폴더>/parsers/python` |

둘 다 이름은 `pickyrelay-parser`다. **아직 npm과 PyPI에 올리지 않았다** — 앱을 내놓는 단계에서 이름을 확인하고 올린다.
그때까지는 위처럼 받아 둔 저장소에서 바로 깐다(그 뒤에는 `npm install pickyrelay-parser` · `pip install pickyrelay-parser` 한 줄이 된다).
저장소를 새로 받았을 때 — JavaScript는 받아 둔 폴더를 그대로 이어 쓰므로 바로 새것을 읽고, Python은 복사해서 깔리므로 같은 줄을 다시 실행한다.

## 언제 쓰나

앱은 은행 거래내역처럼 규칙이 있는 레시피의 글을 폰에서 이미 정리해 `parsed`로 보낸다. 그것을 그대로 써도 된다.
해석기는 이럴 때 쓴다:

- 앱이 **받은 글만** 보냈을 때(이용자가 직접 고른 번호, 레시피를 쓰지 않는 폰).
- 규칙이 고쳐진 뒤에 **모아 둔 옛 글을 새 규칙으로 다시** 읽고 싶을 때.
- 폰의 앱이 오래되어 레시피가 옛것일 때 — 서버는 새 목록으로 읽는다.

## 앱과 같은 결과를 내는 법

읽는 차례는 [`contracts/recipe/reading.ko.md`](../contracts/recipe/reading.ko.md)에 적혀 있고, 앱(Kotlin) · JavaScript · Python 세 엔진이 그대로 따른다.
같다는 것은 시험이 지킨다(그 글의 §10):

- 레시피 옆의 시험 글(`recipes/**/tests.json`)을 세 엔진이 모두 읽어 적힌 결과와 견준다.
- 정규식 · 글 다듬기 · 보낸 곳 견주기 · 숫자 · 시각의 답을 모은 두 파일(`contracts/recipe/regex-vectors.json` · `reading-vectors.json`)을 세 엔진이 모두 읽는다.
  정규식의 답은 RE2/J가 정한다.
- 레시피 목록에 서명하는 명령이 세 엔진의 시험을 먼저 돌린다. 하나라도 틀리면 서명하지 않는다.

해석기는 **따로 받는 꾸러미 없이** 돈다(Python은 시간대 자료 `tzdata` 하나만). 정규식 엔진을 안에 가지고 있어서,
어떤 글이 와도 글 길이에 비례하는 시간만 쓴다.

## 레시피 목록

- 꾸러미 안에 목록 파일(`recipe-list.json`)이 들어 있다. 앱 안에 들어가는 것과 **같은 바이트**다.
  꾸러미의 코드는 Apache-2.0, 이 목록 파일은 CC0 1.0이다([`recipes/README.ko.md`](../recipes/README.ko.md)의 '라이선스') — 그래서 두 꾸러미의 라이선스 칸에 둘을 함께 적고,
  두 글을 모두 싣는다(`LICENSE` · `LICENSE-CC0`). 저장소의 글(`LICENSE` · `recipes/LICENSE`)과 글자 하나까지 같은지 꾸러미의 시험이 본다.
- 새 목록을 쓰려면 관리자 키로 서명된 목록 파일을 받아 공개키와 함께 넘긴다(`fromSignedList` · `from_signed_list`).
  서명이 맞지 않으면 쓰지 않는다. **해석기는 스스로 인터넷에 나가지 않는다** — 받는 일은 서버가 한다.
- 목록을 내려받을 주소와 관리자의 공개 쪽 키는 2026-12-28에 생겼다 — 기본 앱의 `brand.json`에 적혀 있다(`recipes.listUrl` · `recipes.publicKeys`. [`recipes/README.ko.md`](../recipes/README.ko.md)의 '목록 주소와 공개 쪽 키'). 받아 쓰지 않으면 꾸러미 안의 목록을 쓴다.

## 고치는 사람에게

```bash
./gradlew :app:parserRecipeLists                              # recipes/ 를 고쳤으면: 두 꾸러미 안의 목록을 다시 만든다
(cd parsers/js && node --test)                                # JavaScript 시험
(cd parsers/python && python3 -m unittest discover -s tests)  # Python 시험
```

- 시험은 저장소 안에서 돈다 — `recipes/`와 `contracts/`의 파일을 읽는다. 인터넷에 나가지 않고, 따로 받는 것도 없다.
  하나만 다르다: 시간대 자료에 옛 이름(`Asia/Calcutta` 같은)이 없는 컴퓨터(새 우분투)에서는 Python 시험 앞에 `python3 -m pip install tzdata`를 한 번 한다 — Python 꾸러미가 함께 까는 그 자료다.
- 꾸러미 안의 목록이 `recipes/`와 다르면 시험이 걸리고, 첫 줄의 명령을 알려 준다. 다시 만든 두 파일도 함께 커밋한다.
  해석기의 시험은 해석기가 읽는 것(판 번호 · 날 · 레시피)을 견주고, 파일 전체가 글자 하나까지 같은지는 목록을 만드는 쪽의 시험(`./gradlew :build-logic:test`)이 본다 —
  목록에 앱만 읽는 칸(나라의 예시 · 기부가 어디까지 왔나 · 새 버전)이 더해져도 해석기의 시험은 고칠 것이 없다.
- **읽는 법을 바꿀 때는 세 엔진을 함께 바꾼다.** 먼저 `contracts/recipe/reading.md`와 벡터 파일에 적고, 세 엔진의 시험이 모두 통과하게 한다.
  앱의 엔진은 `app/src/main/kotlin/io/github/pickyrelay/recipe/`에 있다.
- 한 엔진에만 있는 차이는 그 글의 §10 '엔진 밖에 달려 있는 것'에 적어 둔다.
