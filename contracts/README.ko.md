# 약속 (contracts) — 0판

[English](README.md) · **한국어**

앱 밖의 사람들이 기대는 것을 한곳에 적어 둔 폴더다. 받는 서버를 만드는 사람, 레시피를 고치는 사람,
전용 앱(포크)을 만드는 사람은 **여기 적힌 모양만 믿으면 된다.**

| 폴더 · 파일 | 무엇의 약속인가 | 누가 기대나 |
|---|---|---|
| [`event/`](event/) | 앱이 서버로 보내는 JSON 한 건 | 받는 서버 |
| [`signing.ko.md`](signing.ko.md) · [`signing/`](signing/) | 보낼 때 붙는 헤더와 서명 계산법 | 받는 서버 |
| [`recipe/`](recipe/) | 레시피 파일 | 레시피를 만드는 사람, 해석기 |
| [`recipe/reading.ko.md`](recipe/reading.ko.md) | 레시피로 글을 읽는 차례 — 글 다듬기 · 번호 견주기 · 쓸 수 있는 정규식 · 칸 · 같은 거래 열쇠 | 해석기를 만드는 사람 |
| [`recipe/regex-vectors.json`](recipe/regex-vectors.json) · [`recipe/reading-vectors.json`](recipe/reading-vectors.json) | 읽는 차례의 조각마다 "이것이면 이 답" — 앱과 서버 쪽 해석기가 모두 이 파일로 시험한다 | 해석기를 만드는 사람 |
| [`recipe-tests/`](recipe-tests/) | 레시피 옆의 시험 글 파일(`tests.json`) — "이 글이면 이 결과" | 레시피를 만드는 사람, 해석기 |
| [`list.ko.md`](list.ko.md) · [`list/`](list/) | 레시피 목록 파일 · 관리자 키 확인(서명) · 앱이 받는 법 | 전용 앱을 만드는 사람, 목록을 똑같이 두려는 사람 |
| [`brand/`](brand/) | `brands/<이름>/brand.json` | 전용 앱을 만드는 사람 |
| [`contribution.ko.md`](contribution.ko.md) · [`contribution/`](contribution/) | 모양 기부로 폰에서 나가는 글 · 익명 중계 · 이슈의 모양 · 지워 달라고 하기 | 중계를 돌리는 사람, 전용 앱을 만드는 사람 |
| [`settings.ko.md`](settings.ko.md) · [`settings/`](settings/) | 폰을 바꿀 때 옮기는 설정 파일('설정 내보내기'가 만들고 '설정 가져오기'가 읽는다) | 파일을 열어 보거나 고치려는 사람, 전용 앱을 만드는 사람 |

폴더마다 `이름.schema.json`(JSON Schema 2020-12), `examples/valid/`(맞는 예시), `examples/invalid/`(틀린 예시)가 있다.
예시에 나오는 사람 이름 · 금액 · 계좌 번호 · 열쇠는 모두 지어낸 것이다. 실제로 받은 문자는 넣지 않는다.
보낸 번호와 앱의 패키지 이름만은 문서에서 확인한 진짜 값이다(`docs/구상.md` §12-6).
`examples/invalid-reasons.json`에는 틀린 예시마다 **어느 칸의 어떤 규칙에** 걸려야 하는지 적혀 있고, 시험이 그것까지 본다.

## 지키는 규칙

1. **판 번호를 붙인다.** 파일 안의 `"schema": 1`이 그 번호다(기부와 설정 파일은 `"type"`의 끝 — `contribution.v1` · `settings.v1`).
2. **더하기만 한다.** 같은 번호 안에서는 칸을 빼거나 뜻을 바꾸지 않는다. 그런 일은 새 번호로 낸다.
3. **지금은 0판이다.** 공식 앱과 전용 앱 하나가 이 약속만으로 돌아가는 것을 본 뒤 1.0으로 굳힌다.
   그때까지는 바뀔 수 있고, 바꿀 때는 바뀐 점을 적어 알린다.
4. **검사가 지킨다.** `./gradlew :contracts:test`가 맞는 예시는 통과하고 틀린 예시는 적어 둔 까닭으로 걸리는지,
   저장소의 `brands/*/brand.json`과 `recipes/`의 레시피 · 시험 글이 약속에 맞는지, 레시피의 정규식이 RE2로 읽히는지,
   규칙마다 읽는 시험 글이 있는지, 서명 시험 값(보낼 때의 서명 · 목록의 서명)이 계산과 같은지,
   `recipe/regex-vectors.json`에 적은 답이 RE2(RE2/J)가 내는 답과 같은지, 기부의 시험 값(`contribution/vectors.json`)이 스키마와 문서에 맞는지 본다.
   설정 파일은 앱의 시험이 이어서 본다 — 맞는 예시는 앱이 모두 읽고, 틀린 예시는 앱도 모두 받지 않고, 앱이 쓴 파일이 맞는 예시(`settings/examples/valid/everything.json`)와 글자 하나까지 같은지.
   시험 글을 레시피대로 실제로 읽어 보는 일은 엔진마다의 시험이 한다 — 앱(`./gradlew :app:testDirectDefaultDebugUnitTest --tests 'io.github.pickyrelay.recipe.*'`)과
   서버 쪽 해석기([`../parsers/`](../parsers/README.ko.md)의 `node --test` · `python3 -m unittest`). 셋 다 같은 시험 글과 같은 벡터 파일을 읽는다([recipe/reading.ko.md](recipe/reading.ko.md) §10).
   목록에 서명하는 명령도 이 시험들을 먼저 돌린다([list.ko.md](list.ko.md) §5).
   정규식(`pattern`)은 JSON Schema가 정한 대로 ECMAScript 방식으로 읽는다 — `$`는 글의 맨 끝에서만 맞는다.

## 받는 서버가 알아 둘 것 (`event/`)

- **모르는 칸은 무시한다.** 같은 번호 안에서도 칸이 더해질 수 있다.
- **모르는 `parsed.type`이 오면 `raw`만 쓴다.** 새 모양(`order.v1` 등)이 생겨도 쓰던 서버는 고칠 것이 없다.
  그래서 이 판에 없는 모양은 늘 `raw`와 함께 온다.
- `parsed`(정리한 내용)와 `raw`(받은 글 그대로) 가운데 **하나는 꼭 온다.** `raw` 없이 `parsed`만 오는 것은
  이용자가 '받은 글은 보내지 않기'를 골랐을 때이고, 이 판이 정한 모양(`transaction.v1` · `message.v1`)일 때뿐이다.
- 직접 고른 것(`recipe`가 `null`)에는 `parsed`가 없다. 정리는 레시피의 규칙이 하는 일이다.
- 앱은 받은 것을 막지 않는다. 보낸 사람이 없는 문자(`from`이 `null`)나 안드로이드 자체의 알림(`app`이 `"android"`)도 그대로 온다.
- 금액과 잔액은 숫자가 아니라 **글자로 적은 십진수**다(`"73000"`, `"12.50"`).
- 칸은 '글에 적힌 것'만 담는다. 글에 없으면 `null`이고, 짐작해서 채우지 않는다.
- `eventId`는 같은 알림을 다시 보낼 때도 같다 — **두 번 받은 것은 이 값으로 가린다**([signing.ko.md](signing.ko.md) §2).
  `dedupeKey`는 문자와 앱 알림으로 두 번 온 같은 거래에 같은 값이 붙는다.
- 폰 이름 · 앱 버전 같은 것은 보내지 않는다.

| 모양 | 무엇 | 지금 쓰는 곳 |
|---|---|---|
| `transaction.v1` | 들어온 돈 · 나간 돈 · 결제 | 은행 거래내역(입금) |
| `message.v1` | 메신저의 대화 한 줄 | 아직 없다 — 대화방과 보낸 사람이 알림의 어느 칸에 오는지 실제 폰에서 본 뒤에 켠다 |
| `raw.v1` | 받은 글 그대로 | 모든 레시피, 직접 고른 것 |

## 레시피가 지킬 것 (`recipe/`)

- **보낼 곳을 적을 수 없다.** 약속에 없는 칸이 있으면 틀린 파일이다 — 레시피 목록이 뚫려도 남의 서버로 가지 않게 하려는 것이다.
- **파일 하나에 레시피 하나가 다 들어 있다.** 저장소(`recipes/`)에서도 레시피 하나가 파일 하나다(2026-12-22, `docs/구상.md` §4-8).
  앱이 받는 목록에는 이 파일이 통째로 차례대로 들어간다([list.ko.md](list.ko.md) §2).
- **설명만 있고 코드는 없다.** 정규식은 RE2 문법 가운데 [`recipe/reading.ko.md`](recipe/reading.ko.md) §5-1에 적은 것만 쓰고, 그룹은 이름이 아니라 번호로 가리킨다.
  스키마는 흔한 실수만 걸러 준다. 진짜 검사는 엔진이 정규식을 읽어 보는 것이다 — 벗어난 규칙이 있는 레시피는 엔진이 통째로 건너뛴다.
- 번호와 앱 이름마다 **어디서 알았는지**(`basis`)를 적는다. 짐작한 것은 넣지 않는다.
- 규칙마다 **잡으면 안 되는 글**(`reject`)과 **출처 · 라이선스**를 적는다. 라이선스는 목록에 있는 것만 받는다
  (Apache-2.0 · MIT · BSD · ISC · 0BSD · CC0-1.0 · Unlicense). GPL · AGPL이나 라이선스가 없는 규칙은 받지 않는다.
  이 프로젝트에서 새로 쓴 규칙은 `CC0-1.0`이다 — 레시피 자료는 CC0로 내놓는다(2026-12-23, [`recipes/README.ko.md`](../recipes/README.ko.md)의 '라이선스').
  다른 이름은 다른 공개 프로젝트에서 가져온 규칙에만 적는다.
- 규칙은 엔진이 스스로 채우는 칸(`type` · `rule` · `ruleVersion` · `confidence` · `dedupeKey` · `extra` · `institution`)을 정할 수 없다.
  기관 이름은 레시피의 줄(`institutions` · `sources`)에서 온다.
- **글을 읽는 차례는 [`recipe/reading.ko.md`](recipe/reading.ko.md)에 있다.** 앱과 서버의 해석기가 같은 글에서 같은 결과를 내야 한다.
  레시피마다 옆에 시험 글(`tests.json`, 모양은 [`recipe-tests/`](recipe-tests/))을 두고, 지어낸 글만 넣는다.
- `filter`는 그 레시피에 필요한 글을 고르는 칸이지 앱의 제한이 아니다. 이용자는 화면에서 더 켤 수 있다.
- `kinds`는 `filter`의 낱말 가운데 어느 것이 **입금**(`in`)이고 어느 것이 **출금**(`out`)인지 적는 칸이다. 없어도 된다.
  앱의 '번호 하나에서 고르기' 화면만 쓴다 — 그 번호의 문자를 입금 · 출금 · 인증번호 · 그 밖의 문자로 나눠 보여 줄 때 이 낱말로 가른다.
  **글을 읽는 일은 이 칸을 보지 않는다**([`recipe/reading.ko.md`](recipe/reading.ko.md) §4). 적지 않은 낱말은 그 낱말 이름 그대로 한 줄이 된다.
- 예시는 모양을 보여 주는 본보기다. 진짜 레시피는 [`../recipes/`](../recipes/README.ko.md)에 있다(고치는 법은 그 폴더의 README).

## 전용 앱이 알아 둘 것 (`brand/`)

- 전용 앱은 `brands/<이름>/` 폴더만 고친다. `id`는 폴더 이름과 같아야 한다.
  앱의 글 · 색 · 그림 자원을 덮어쓸 때는 main의 파일은 그대로 두고 `app/src/<이름>/res`(그 브랜드의 빌드 변형 폴더)에
  같은 이름으로 둔다 — `brands/<이름>/res`는 빌드가 읽지 않는다. 빌드가 만드는 자원(앱 이름 · 아이콘 · 화면 글)은 이 폴더로 덮어쓸 수 없다.
- 패키지 이름은 만들 판의 것만 적는다(`direct` · `play` 가운데 하나 이상). 적지 않은 판은 만들어지지 않는다.
  둘 다 적으면 서로 달라야 하고, 공식 앱과도 달라야 한다.
- 처리방침 글은 전용 앱이 자기 것을 따로 써야 한다(공식 앱의 글에는 'PickyRelay 프로젝트가 만들어요'라고 적혀 있다).
- 처리방침을 웹에도 둔 앱은 그 주소를 `about.privacyUrl`에 적는다 — 화면 51의 '홈페이지에서 보기' 단추가 그 주소를 연다(없으면 단추가 보이지 않는다).
  주소 하나를 적거나, **말마다의 주소**를 적는다 — 앱 이름(`name`)처럼 `default`와 말 이름(`ko` · `pt-BR`)으로. 앱은 화면에 보이는 말에 맞는 주소를 연다(`pt-BR` → `pt` → `default`).
  플레이판의 처리방침 쪽이 따로 있으면 `about.privacyUrlPlay`에 같은 꼴로 적는다(2026-12-26에 더했다). 없거나 `null`이면 플레이판도 `privacyUrl`을 연다.
  적혀 있는데 쓸 수 없는 값이면 플레이판에는 단추가 보이지 않는다 — 다른 판의 처리방침으로 보내지 않는다.
  예시는 [`brand/examples/valid/`](brand/examples/valid/)의 `policy-page-per-language.json` · `policy-page-of-the-play-edition.json`.
- 서버가 없는 사람에게 보여 줄 안내(구글 시트로 받는 법)가 웹에 있는 앱은 그 주소를 `about.guideUrl`에 적는다(2026-12-28에 더했다) —
  보낼 곳을 묻는 화면(3)의 '서버가 없나요?'를 펼치면 나오는 '만드는 법 보기' 단추가 그 주소를 연다. 적는 꼴은 `privacyUrl`과 같다(주소 하나, 또는 말마다의 주소).
  없거나 `null`이거나 쓸 수 없는 값이면 그 단추와 그 위의 안내 글이 보이지 않는다 — 눌러도 아무 일이 없는 단추를 두지 않는다.
  예시는 `guide-page-per-language.json`.
- 지금 있는 칸은 이름 · 패키지 이름 · 아이콘 · 정보 화면의 주소(와 안내의 주소) · 레시피 목록을 받는 곳(`recipes.listUrl`)과 그 목록을 확인할 공개키(`recipes.publicKeys`) ·
  모양 기부를 받는 곳(`give`)이다.
- `give`에는 기부가 이슈로 올라갈 저장소(`repository`) · 익명 중계의 주소(`relayUrl`) · 내 GitHub 이름으로 올릴 때 쓰는 GitHub App의 Client ID(`githubClientId`)를 적는다([contribution.ko.md](contribution.ko.md)).
  저장소와 중계는 함께 적거나 함께 비운다. 비운 앱에는 기부하는 줄이 아예 나오지 않는다. Client ID만 비우면 '이름 없이 올리기'만 나온다.
  전용 앱은 자기 저장소와 자기 중계를 쓴다 — 공식 앱의 것을 적으면 공식 저장소에 그 앱의 기부가 올라간다.
  목록 주소나 공개키를 적지 않은 앱은 목록을 내려받지 않고 앱 안의 목록만 쓴다([list.ko.md](list.ko.md) §3 · §6). 레시피에 보낼 곳을 적을 수 없듯, 이 칸에도 보낼 곳은 없다.
  색 · 기본 레시피 · 고정할 설정 · 숨길 화면 · **전용 앱 자신의 처리방침 글**은 전용 앱을 실제로 만들어 보는 단계에서 **더한다**
  (더하기만 하므로 지금 파일은 그대로 쓸 수 있다). 그때까지 앱 안의 처리방침 글은 공식 앱의 것 하나뿐이다.

## 아직 정하지 않은 것

- `message.v1`을 만드는 법 — 대화방과 보낸 사람이 알림의 어느 칸에 오는지 실제 폰에서 본 뒤에 정한다. 그때까지 엔진은 `output`이 `raw.v1` · `transaction.v1`인 레시피만 읽는다.
- `senderMatch`의 `prefixTag`(본문 앞의 【서명】으로 보낸 곳을 아는 것)를 읽는 법 — 그런 줄이 있는 레시피는 지금 엔진이 건너뛴다([recipe/reading.ko.md](recipe/reading.ko.md) §3).
- 레시피의 기본값(받는 길 · 정리한 내용과 받은 글 가운데 무엇을 보낼지)을 레시피 파일에 적을지. 지금은 앱의 화면이 정한다.
- 새 버전을 받는 곳마다 따로 적을지(GitHub와 F-Droid는 올라오는 때가 다르다 — [list.ko.md](list.ko.md) §7). 새 버전 줄 자체는 목록 파일에 더했다([list.ko.md](list.ko.md) §2-2).
- 설정 파일에 암호를 거는 길([settings.ko.md](settings.ko.md) §5).
- 문자를 기부하는 화면과, 문자의 보낸 번호를 나라마다 어디까지 받을지([contribution.ko.md](contribution.ko.md) §2-1 · §8).
- `confidence`의 값(`high` · `low`)은 이번에 뜻을 붙인 것이다 — 규칙을 실제 글로 확인했으면 `high`, 초안이면 `low`.
- `brands/default/brand.json`의 처리방침 주소(`about.privacyUrl` · `about.privacyUrlPlay`)는 넣었다(2026-12-27) — 소개 홈페이지에 만들어 연 쪽 넷이다(말마다 · 판마다 하나씩).
  앱을 내놓은 뒤에는 이 주소들을 바꾸지 않는다([이어서-개발하기.md](../docs/이어서-개발하기.md) §1의 '처리방침 쪽 — 소개 홈페이지에 둔다').
  물어볼 메일(`about.email`)은 넣었다(2026-12-26 — `docs/구상.md` §11의 15). 저장소 주소 셋(`sourceUrl` · `issuesUrl` · `updatesUrl`)은 넣었다(2026-12-23).
  안내의 주소(`about.guideUrl`)는 둘을 넣었다(2026-12-28 — `https://pickyrelay.com/guide/google-sheets/` · 한국어는 `https://pickyrelay.com/ko/guide/google-sheets/`).
  그 주소는 지금 GitHub의 안내 글([receivers/google-sheets](../receivers/google-sheets/))로 넘어가게 한다 — 이 값이 든 앱을 내놓은 뒤에는 두 주소를 바꾸지 않는다(넘어갈 곳은 바꿔도 된다).
  같은 파일의 `recipes.listUrl`과 `recipes.publicKeys`도 채웠다(2026-12-28) — 관리자 키를 만들고, 서명한 목록을 처음 내놓은 날이다([list.ko.md](list.ko.md) §5).
  `give`의 세 칸은 채웠다(2026-12-24 — 저장소 이름과 중계의 주소는 2026-12-28에 새 이름의 것으로 바꿨다) — 저장소 · 익명 중계의 주소 · 프로젝트 봇의 Client ID. 그래서 공식 앱에는 기부하는 줄이 나온다.
  앱을 내놓은 뒤에는 중계의 주소와 Client ID를 바꾸지 않는다 — 이미 깔린 앱은 옛 값으로 보낸다.
