# pickyrelay-parser (Python)

PickyRelay 앱이 보낸 문자 · 앱 알림을 서버에서 읽는다. 앱과 같은 레시피로 읽어 같은 결과를 낸다.
(English: [a short guide](#in-english) at the end.)

## 깔기

아직 PyPI에 올리지 않았다. PickyRelay 저장소를 받아 두고, 그 안의 `parsers/python`을 가리켜 깐다:

```bash
pip install <저장소를 받은 폴더>/parsers/python
```

Python 3.9 이상이면 된다. 함께 깔리는 것은 시간대 자료 `tzdata` 하나다(윈도우처럼 시간대 자료가 없는 곳에서도 같은 결과를 내려는 것).
깔 때 pip이 꾸러미를 만드는 도구(setuptools)와 `tzdata`를 PyPI에서 내려받는다.

- 저장소를 새로 받았으면 **같은 줄을 다시 실행한다** — 깔린 것은 그때의 복사본이라 저절로 바뀌지 않는다(판 번호가 같아도 pip이 다시 깐다).
- pip은 깔면서 받아 둔 폴더에 `build/`와 `src/pickyrelay_parser.egg-info/`를 남길 수 있다. git이 보지 않는 폴더이고 지워도 된다.
  다시 깔기 전에 `build/`를 지워 두면, 저장소에서 없어진 파일이 거기 남아 따라 깔리는 일이 없다.

## 쓰기

```python
from pickyrelay_parser import parse

# 웹훅으로 받은 본문(JSON)을 json.loads 해서 그대로 넘긴다
recipe, parsed = parse(event)

if parsed["type"] == "transaction.v1":
    print(parsed["direction"], parsed["amount"], parsed["counterparty"])   # in 150000 김철수
else:
    print("읽지 못했다:", parsed["reason"])                                  # unparsed
```

`parse`에 넘길 수 있는 것:

| 무엇 | 예 |
|---|---|
| 앱이 보낸 이벤트 전체 | `{"schema": 1, "eventId": "…", "recipe": {…}, "raw": {…}}` |
| 그 안의 `raw`만 | `{"type": "raw.v1", "source": "sms", "from": "15882100", "text": "…", "receivedAt": "…"}` |
| 직접 적은 것 | `{"via": "sms", "from": "1588-2100", "text": "…", "receivedAt": "2026-12-03T09:12:41+09:00"}` |

- `via`(또는 `source`)는 `"sms"` · `"push"`. 문자는 `from`, 앱 알림은 `app`(패키지 이름)과 `title`을 넣는다.
- `receivedAt`은 폰이 받은 때다 — 시간대 차이가 붙은 글자(`2026-12-03T09:12:41+09:00`), 시간대가 있는 `datetime`, 1970년부터의 밀리초 가운데 하나.
  없으면 지금으로 본다. **글에는 해가 없어서 이 값으로 해를 정하므로**, 옛 글을 다시 읽을 때는 꼭 넣는다.
- 이벤트에 `recipe`가 적혀 있으면 그 레시피에 먼저 묻는다.

돌려주는 것은 `Parsed(recipe, parsed)`다:

```python
Parsed(
    recipe={"id": "kr.bank.transactions", "version": 1},   # 이 번호 · 앱을 아는 레시피. 없으면 None
    parsed={
        "type": "transaction.v1",
        "institution": "nh", "direction": "in", "amount": "150000", "currency": "KRW",
        "counterparty": "김철수", "balance": "1204500", "accountMask": "351-****-5678-90",
        "occurredAt": "2026-12-03T09:12:00+09:00",
        "rule": "nh-2", "ruleVersion": 1, "confidence": "high",
        "dedupeKey": "e27bfd3715101fa962dc5dc72a63e7b1", "extra": {},
    },
)
```

칸의 뜻은 저장소의 `contracts/event/`에 있다. 금액과 잔액은 **글자로 적은 십진수**다(`decimal.Decimal(parsed["amount"])`으로 셈한다).

규칙이 읽지 못했으면 `parsed`는 `{"type": "unparsed", "reason": …}`이다.

| `reason` | 뜻 |
|---|---|
| `no-text` | 읽을 글이 없다 — 정리한 내용만 온 이벤트이거나, 안드로이드가 알림 내용을 가렸다 |
| `unknown-source` | 이 번호 · 앱을 아는 레시피가 없다 |
| `filtered` | 레시피가 아는 번호이지만, 그 레시피가 바라는 글이 아니다(광고 · 안내 등) |
| `raw-only` | 레시피가 이 번호 · 앱의 글을 받은 그대로 넘기기만 한다(규칙이 없다) |
| `no-rule` | 규칙이 있지만 이 글에 맞는 것이 없다 — **새 모양일 수 있다.** 저장소에 알려 주면 규칙이 는다 |

## 레시피 목록

```python
from pickyrelay_parser import RecipeBook

book = RecipeBook.bundled()        # 꾸러미 안의 목록 — parse()가 쓰는 것
book.version                       # 1
book.published                     # "2026-12-22"
book.recipes                       # [{"id": "kr.bank.transactions", "version": 1}, …]
book.parse(event)                  # parse(event)와 같다

# 내려받은 새 목록: 관리자 키의 서명이 맞을 때만 쓴다
newer = RecipeBook.from_signed_list(file_bytes, public_keys)

# 레시피 하나가 이 글을 어떻게 읽는지 (시험 글의 말로: none · filtered · original · details)
book.read("kr.bank.transactions", {"via": "sms", "from": "15882100", "text": "…"})
```

- `from_signed_list(file, public_keys)` — `file`은 내려받은 파일 그대로, `public_keys`는 `brands/default/brand.json`의 `recipes.publicKeys`.
  서명이 맞지 않으면 `ValueError`를 내고 아무것도 쓰지 않는다. **이 꾸러미는 스스로 내려받지 않는다.**
  서명 확인(ECDSA P-256)도 다른 꾸러미 없이 안에서 한다.
- `from_list(listed)` — 서명 없는 목록 파일(글자 · 바이트 · `json.loads`한 것). 내가 만든 목록을 시험할 때 쓴다. 목록이 아니면 `ValueError`.
- 읽지 못하는 레시피(모르는 모양, 쓸 수 없는 정규식)는 그 레시피만 빼고 나머지를 쓴다.

## 알아 둘 것

- 글 하나를 읽는 데 1밀리초가 걸리지 않는다(개발용 노트북에서 잰 값). 정규식은 안에 든 엔진이 읽고, 글 길이에 비례하는 시간만 쓴다.
- 타입 힌트가 들어 있다(`py.typed`).

## 시험

```bash
cd parsers/python
python3 -m unittest discover -s tests
```

저장소 안에서만 돈다 — `recipes/`와 `contracts/`의 파일을 읽는다. 깔지 않고 `src/`의 코드를 바로 읽는다.

깔지 않고 돌리므로 꾸러미와 함께 깔리는 `tzdata`가 따라오지 않는다. 시간대 자료에 옛 이름(`Asia/Calcutta` 같은)이 없는 컴퓨터에서는 — 새 우분투가 그렇다 —
시험 하나가 걸리므로 먼저 `python3 -m pip install tzdata`로 그 자료를 깐다. GitHub의 검사도 그렇게 한다.

## 라이선스

코드는 Apache-2.0(`LICENSE`). 꾸러미에 든 레시피 목록(`recipe-list.json`)은 [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/)이다(`LICENSE-CC0`) —
누구나 조건 없이 쓸 수 있다. 목록 안의 규칙이 다른 라이선스를 적고 있으면(`license`) 그 규칙은 그 라이선스를 따른다. 지금은 그런 규칙이 없다.

## In English

`pickyrelay-parser` reads the texts and app notifications that the PickyRelay app passes on to your server, with the
same recipes and the same results as the app. Python 3.9 or later; its only dependency is `tzdata`. Not on PyPI yet:
install it from a checkout of the PickyRelay repository with `pip install <checkout>/parsers/python`.
After you update the checkout, run the same line again: what pip installed is a copy.

```python
from pickyrelay_parser import parse

recipe, parsed = parse(event)   # the webhook body, its "raw", or {"via", "from", "app", "title", "text", "receivedAt"}
if parsed["type"] == "transaction.v1":
    ...  # parsed["direction"], parsed["amount"], parsed["counterparty"], parsed["balance"], parsed["occurredAt"], …
else:
    ...  # parsed["type"] == "unparsed"; parsed["reason"] is one of
         # "no-text", "unknown-source", "filtered", "raw-only", "no-rule"
```

`RecipeBook.bundled()` is the recipe list that came with the package; `RecipeBook.from_signed_list(file, public_keys)`
takes a downloaded list only when the maintainer's signature fits. The package never goes online itself.

The code is under Apache-2.0 (`LICENSE`). The recipe list that comes with the package (`recipe-list.json`) is under
[CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/) (`LICENSE-CC0`): anyone may use it for anything, without asking and without naming the source.
