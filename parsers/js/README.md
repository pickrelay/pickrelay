# pickyrelay-parser (JavaScript)

PickyRelay 앱이 보낸 문자 · 앱 알림을 서버에서 읽는다. 앱과 같은 레시피로 읽어 같은 결과를 낸다.
(English: [a short guide](#in-english) at the end.)

## 깔기

아직 npm에 올리지 않았다. PickyRelay 저장소를 받아 두고, **내 서버의 프로젝트 폴더에서** 그 안의 `parsers/js`를 가리켜 깐다:

```bash
npm install <저장소를 받은 폴더>/parsers/js
```

Node.js 18 이상이면 된다. 함께 받는 꾸러미는 없다. 이렇게 깔면 받아 둔 폴더를 그대로 이어 쓰므로(링크), 그 폴더를 지우거나 옮기면 다시 깔아야 한다.

## 쓰기

```js
const { parse } = require("pickyrelay-parser");

// 웹훅으로 받은 본문(JSON)을 그대로 넘긴다
const { recipe, parsed } = parse(event);

if (parsed.type === "transaction.v1") {
  console.log(parsed.direction, parsed.amount, parsed.counterparty);   // in 150000 김철수
} else {
  console.log("읽지 못했다:", parsed.reason);                            // unparsed
}
```

`parse`에 넘길 수 있는 것:

| 무엇 | 예 |
|---|---|
| 앱이 보낸 이벤트 전체 | `{ schema: 1, eventId: "…", recipe: {…}, raw: {…} }` |
| 그 안의 `raw`만 | `{ type: "raw.v1", source: "sms", from: "15882100", text: "…", receivedAt: "…" }` |
| 직접 적은 것 | `{ via: "sms", from: "1588-2100", text: "…", receivedAt: "2026-12-03T09:12:41+09:00" }` |

- `via`(또는 `source`)는 `"sms"` · `"push"`. 문자는 `from`, 앱 알림은 `app`(패키지 이름)과 `title`을 넣는다.
- `receivedAt`은 폰이 받은 때다 — 시간대 차이가 붙은 글자(`2026-12-03T09:12:41+09:00`), `Date`, 1970년부터의 밀리초 가운데 하나.
  없으면 지금으로 본다. **글에는 해가 없어서 이 값으로 해를 정하므로**, 옛 글을 다시 읽을 때는 꼭 넣는다.
- 이벤트에 `recipe`가 적혀 있으면 그 레시피에 먼저 묻는다.

돌려주는 것:

```js
{
  recipe: { id: "kr.bank.transactions", version: 1 },   // 이 번호 · 앱을 아는 레시피. 없으면 null
  parsed: {
    type: "transaction.v1",
    institution: "nh", direction: "in", amount: "150000", currency: "KRW",
    counterparty: "김철수", balance: "1204500", accountMask: "351-****-5678-90",
    occurredAt: "2026-12-03T09:12:00+09:00",
    rule: "nh-2", ruleVersion: 1, confidence: "high",
    dedupeKey: "e27bfd3715101fa962dc5dc72a63e7b1", extra: {}
  }
}
```

칸의 뜻은 저장소의 `contracts/event/`에 있다. 금액과 잔액은 **글자로 적은 십진수**다.

규칙이 읽지 못했으면 `parsed`는 `{ type: "unparsed", reason }`이다.

| `reason` | 뜻 |
|---|---|
| `no-text` | 읽을 글이 없다 — 정리한 내용만 온 이벤트이거나, 안드로이드가 알림 내용을 가렸다 |
| `unknown-source` | 이 번호 · 앱을 아는 레시피가 없다 |
| `filtered` | 레시피가 아는 번호이지만, 그 레시피가 바라는 글이 아니다(광고 · 안내 등) |
| `raw-only` | 레시피가 이 번호 · 앱의 글을 받은 그대로 넘기기만 한다(규칙이 없다) |
| `no-rule` | 규칙이 있지만 이 글에 맞는 것이 없다 — **새 모양일 수 있다.** 저장소에 알려 주면 규칙이 는다 |

## 레시피 목록

```js
const { RecipeBook } = require("pickyrelay-parser");

const book = RecipeBook.bundled();        // 꾸러미 안의 목록 — parse()가 쓰는 것
book.version;                             // 1
book.published;                           // "2026-12-22"
book.recipes;                             // [{ id: "kr.bank.transactions", version: 1 }, …]
book.parse(event);                        // parse(event)와 같다

// 내려받은 새 목록: 관리자 키의 서명이 맞을 때만 쓴다
const newer = RecipeBook.fromSignedList(fileBytes, publicKeys);

// 레시피 하나가 이 글을 어떻게 읽는지 (시험 글의 말로: none · filtered · original · details)
book.read("kr.bank.transactions", { via: "sms", from: "15882100", text: "…" });
```

- `fromSignedList(file, publicKeys)` — `file`은 내려받은 파일 그대로, `publicKeys`는 `brands/default/brand.json`의 `recipes.publicKeys`.
  서명이 맞지 않으면 `Error`를 던지고 아무것도 쓰지 않는다. **이 꾸러미는 스스로 내려받지 않는다.**
- `fromList(list)` — 서명 없는 목록 파일(글자 · 바이트 · `JSON.parse`한 것). 내가 만든 목록을 시험할 때 쓴다. 목록이 아니면 `TypeError`.
- 읽지 못하는 레시피(모르는 모양, 쓸 수 없는 정규식)는 그 레시피만 빼고 나머지를 쓴다.

## 알아 둘 것

- 글 하나를 읽는 데 1밀리초가 걸리지 않는다. 정규식은 안에 든 엔진이 읽고, 글 길이에 비례하는 시간만 쓴다.
- 시간대는 Node.js가 가진 자료(`Intl`)를 쓴다.
- TypeScript 타입(`index.d.ts`)이 들어 있다.
- 다른 두 엔진과 다른 점이 둘 있다: 숫자 `1.0`과 `1`을 가리지 못하고, 시간대 이름의 둘째 마디가 대소문자만 다른 것(`Asia/kolkata`)을 가려내지 못한다.
  그런 레시피는 서명된 목록에 들어가지 않는다(저장소의 `contracts/recipe/reading.md` §10).

## 시험

```bash
cd parsers/js
node --test
```

저장소 안에서만 돈다 — `recipes/`와 `contracts/`의 파일을 읽는다.

## 라이선스

코드는 Apache-2.0(`LICENSE`). 꾸러미에 든 레시피 목록(`recipe-list.json`)은 [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/)이다(`LICENSE-CC0`) —
누구나 조건 없이 쓸 수 있다. 목록 안의 규칙이 다른 라이선스를 적고 있으면(`license`) 그 규칙은 그 라이선스를 따른다. 지금은 그런 규칙이 없다.

## In English

`pickyrelay-parser` reads the texts and app notifications that the PickyRelay app passes on to your server, with the
same recipes and the same results as the app. No dependencies; Node.js 18 or later. Not on npm yet: in your own
project, install it from a checkout of the PickyRelay repository with `npm install <checkout>/parsers/js`.

```js
const { parse } = require("pickyrelay-parser");

const { recipe, parsed } = parse(event);        // the webhook body, its `raw`, or {via, from, app, title, text, receivedAt}
if (parsed.type === "transaction.v1") {
  // parsed.direction, parsed.amount, parsed.counterparty, parsed.balance, parsed.occurredAt, …
} else {
  // parsed.type === "unparsed"; parsed.reason is one of
  // "no-text" | "unknown-source" | "filtered" | "raw-only" | "no-rule"
}
```

`RecipeBook.bundled()` is the recipe list that came with the package; `RecipeBook.fromSignedList(file, publicKeys)`
takes a downloaded list only when the maintainer's signature fits. The package never goes online itself.

The code is under Apache-2.0 (`LICENSE`). The recipe list that comes with the package (`recipe-list.json`) is under
[CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/) (`LICENSE-CC0`): anyone may use it for anything, without asking and without naming the source.
