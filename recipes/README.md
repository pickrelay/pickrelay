# 레시피 (recipes/)

앱이 쓰는 레시피의 **원본**이 여기 있다. 누구나 고치자고 제안할 수 있고(PR), 관리자가 받아들인다 — 추천을 많이 받은 제안이 받아들여지는 길도 있다([`GOVERNANCE.md`](../GOVERNANCE.md)).

```
recipes/
  list.json              목록에 넣을 레시피 폴더와 차례, 목록의 번호(version)와 확인한 날(published), 기부가 어디까지 왔는지(contributions),
                         예시가 있는 나라(examples)
  kr/bank/recipe.json    레시피 하나
  kr/bank/tests.json     그 레시피의 시험 글 — "이 글이 오면 이렇게 읽는다"
  kr/example.json        그 나라의 예시 — 앱이 아무것도 읽기 전에 화면에 보여 주고, 시험 보내기로 보내는 지어낸 알림
  …
  STATUS.md              현황표 — 어느 곳을 어디까지 읽는지. 도구가 만든다(손으로 고치지 않는다)
  LICENSE                이 폴더의 라이선스 — CC0 1.0의 글 전체(고치지 않는다)
```

- 레시피 파일의 모양: [`contracts/recipe/`](../contracts/recipe/) · 글을 읽는 법: [`contracts/recipe/reading.md`](../contracts/recipe/reading.md)
- 시험 글의 모양: [`contracts/recipe-tests/`](../contracts/recipe-tests/)
- 목록이 폰까지 가는 길과 관리자 키 확인: [`contracts/list.md`](../contracts/list.md)
- 같은 레시피를 서버에서 읽는 해석기(JavaScript · Python): [`parsers/`](../parsers/)
- 지금 어느 은행 · 앱을 어디까지 읽는지: [현황표](STATUS.md)
- 기부로 올라오는 글의 모양과 규칙: [`contracts/contribution.md`](../contracts/contribution.md)

## 라이선스

이 폴더(`recipes/`)에 든 것 — 번호 · 앱 이름 · 글을 읽는 규칙 · 시험 글 · 현황표 — 과 이 폴더로 만든 목록 파일은
**[CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/)** 으로 내놓는다(2026-12-23 관리자 결정). 코드의 라이선스(Apache-2.0)와 다르다.

- **누구나 어떤 목적으로든 쓸 수 있다.** 허락을 받지 않아도 되고 출처를 밝히지 않아도 된다 — 저작권과 그에 딸린 권리를 법이 허락하는 데까지 내려놓는다는 뜻이다.
- 규칙(`parse`의 한 줄)마다 라이선스를 적는 칸(`license`)이 있다. 이 프로젝트에서 새로 쓴 규칙은 `CC0-1.0`이다.
  **다른 공개 프로젝트에서 가져온 규칙만** 그 프로젝트의 라이선스를 그대로 적고, 그 규칙은 그 라이선스를 따른다. 지금은 그런 규칙이 없다.
- **이 폴더를 고치는 PR을 보내면, 보낸 것을 같은 CC0로 내놓는 데 동의하는 것이다.**
- CC0는 상표와 특허에는 닿지 않는다. 은행 · 앱의 이름은 그 주인의 것이고, 'PickyRelay'라는 이름도 따로 지킨다.

> To the extent possible under law, the PickyRelay contributors have waived all copyright and related or neighboring rights
> to the recipe data in this folder and to the recipe list built from it (CC0 1.0 Universal).
> A rule that names another licence in its `license` field is under that licence instead.

글 전체는 [`LICENSE`](LICENSE)에 있다. Creative Commons가 내놓은 글 그대로이고(2026-12-23에 받음), 낱말 하나 · 줄바꿈 하나도 고치지 않는다 — 시험이 지문으로 지킨다.

## 레시피를 고치거나 더하려면

1. `recipes/<나라>/<이름>/recipe.json`을 고치거나 새로 만든다. 새로 만들었으면 `list.json`의 `recipes`에 폴더 이름을 넣는다
   (화면에 그 차례로 나온다).
2. `tests.json`에 시험 글을 넣는다. **실제로 받은 문자나 알림은 넣지 않는다** — 모양만 같게 지어낸 글을 쓴다(사람 이름 · 금액 · 계좌 번호 모두).
   규칙(`parse`의 한 줄)마다, 그 규칙이 읽는 길(문자 · 앱 알림)마다 시험 글이 하나 이상 있어야 한다.
3. 고친 레시피의 `version`을 1 올린다. 정규식을 고친 규칙은 그 규칙의 `version`도 올린다.
4. 서버 쪽 해석기 안에 넣어 둔 목록을 다시 만든다. 레시피는 앱만이 아니라 해석기 둘(JavaScript · Python)도 읽는다.

   ```bash
   ./gradlew :app:parserRecipeLists
   ```

5. 검사를 돌린다 — 세 엔진(앱 · JavaScript · Python)이 모두 시험 글을 적힌 대로 읽어야 한다. 한 줄씩 차례로 돌린다.

   ```bash
   ./gradlew :contracts:test :build-logic:test :app:testDirectDefaultDebugUnitTest --tests 'io.github.pickyrelay.recipe.*'
   ```

   ```bash
   (cd parsers/js && node --test)
   ```

   ```bash
   (cd parsers/python && python3 -m unittest discover -s tests)
   ```

   Node.js(18 이상)와 Python(3.9 이상)이 있어야 한다. 따로 받는 꾸러미는 없다
   (시간대 자료에 옛 이름이 없는 새 우분투에서만 Python 시험 앞에 `python3 -m pip install tzdata`를 한다 — [`parsers/python/README.md`](../parsers/python/README.md)의 '시험').

6. 현황표를 다시 만든다. 읽는 곳이나 규칙이 바뀌면 표도 바뀐다 — 다시 만들지 않으면 둘째 줄의 시험이 걸린다.

   ```bash
   node tools/status-table/status-table.mjs --out recipes/STATUS.md
   ```

   ```bash
   (cd tools/status-table && node --test)
   ```

7. PR을 보낸다. 4에서 바뀐 두 파일(`parsers/js/recipe-list.json` · `parsers/python/src/pickyrelay_parser/recipe-list.json`)과
   6에서 바뀐 `recipes/STATUS.md`도 함께 넣는다.

지킬 것(자세한 것은 [`contracts/README.md`](../contracts/README.md)):

- 레시피에는 **보낼 곳을 적을 수 없다.** 그런 칸이 있으면 틀린 파일이다.
- 설명만 있고 코드는 없다. 정규식은 RE2 문법 가운데 **정해 둔 것만** 쓰고([`reading.md`](../contracts/recipe/reading.md) §5-1 — 흔히 쓰는 것은 다 있다),
  그룹은 번호로 가리킨다. 벗어난 정규식이 있으면 검사가 걸리고, 어느 규칙이 왜 안 되는지와 몇 번째 글자쯤인지 알려 준다.
- 보낸 번호와 앱의 패키지 이름은 **확인한 것만** 넣고, 어디서 알았는지(`basis`)를 적는다. 짐작한 것은 넣지 않는다.
- 새로 쓴 규칙의 `license`는 `CC0-1.0`으로 적는다(위 '라이선스'). 다른 공개 프로젝트의 규칙을 가져올 때만 그 프로젝트의 라이선스를 적는다.
  받는 것은 약속에 적힌 것뿐이고([`contracts/README.md`](../contracts/README.md)), 그 라이선스가 남기라고 하는 것(저작권 표시 · 라이선스 글)을
  목록과 앱 · 꾸러미에 함께 싣는 방법은 처음 가져오는 PR에서 정한다 — CC0가 아닌 규칙이 목록에 들어가면 꾸러미의 시험이 걸려서 알려 준다.
- GPL · AGPL이나 라이선스가 없는 곳의 규칙은 가져오지 않는다(사실만 참고한다).
- 레시피가 **더 많은 번호나 앱을 읽게 되는 변경**은 폰에서 저절로 켜지지 않는다. 이용자가 화면에서 하나씩 허락한다.
- 앱의 이름(`label`)은 그 앱이 구글 플레이에서 쓰는 이름으로 적는다. 언어마다 다르게 부르는 앱만 그 언어의 이름을 `labels`에 더 적는다
  (`"label": "KakaoTalk", "labels": { "ko": "카카오톡" }`) — 화면은 폰의 언어에 맞는 이름을, 없으면 `label`을 보여 준다.
- 한 레시피가 여러 나라의 앱을 읽으면(메신저) 앱마다 `home`에 **그 앱을 만든 회사의 나라**를 적는다(구글 플레이의 개발자 주소에 적힌 나라, ISO 3166-1 두 글자).
  그 나라의 폰에서는 그 앱이 목록의 맨 위에 온다. 순서만 바뀌고, 미리 골라 주지는 않는다.
- 문자를 `filter`의 낱말로 고르는 레시피는, 어느 낱말이 **입금**이고 어느 낱말이 **출금**인지 `kinds`에 적어 둘 수 있다
  (`"kinds": { "in": ["입금"], "out": ["출금"] }`). 앱의 '번호 하나에서 고르기' 화면이 그 번호의 문자를 입금 · 출금 · 인증번호 · 그 밖의 문자로
  나눠 보여 줄 때만 쓴다 — 글을 읽는 일과 서버의 해석기는 이 칸을 보지 않는다. 적지 않은 낱말은 화면에 그 낱말 이름 그대로 한 줄이 된다.

## 나라의 예시를 고치거나 더하려면

앱은 아무것도 읽기 전에도 예시를 보여 준다 — 첫 화면의 띠('입금 73,000원 → 내 서버'), 보낼 곳 화면의 '이렇게 나가요', 번호를 직접 넣는 칸의 보기 번호.
'이렇게 나가요'에 보이는 알림은 **시험 보내기가 그대로 보내는 알림**이기도 하다(시험 표시가 붙어, 이용자가 넣은 서버로만 간다).
이 예시는 **폰의 나라**(유심의 나라, 없으면 폰의 지역 설정)를 따른다. 미국 폰에 한국 은행의 문자가 보이면 남의 나라 앱으로 읽히기 때문이다.
그 나라의 예시가 없으면 앱은 어느 나라 것도 아닌 제 예시를 보여 준다 — 다른 나라의 예시를 대신 보여 주지 않는다.

예시는 레시피처럼 목록에 실려 폰으로 간다. 그래서 나라를 더하거나 고칠 때 **앱을 새로 내놓지 않아도 된다.**
모양과 규칙은 [`contracts/list.md`](../contracts/list.md) §2-3에 있다.

1. `recipes/<나라>/example.json`을 고치거나 새로 만든다. 나라는 ISO 3166-1의 두 글자를 소문자로 쓴다(`kr` · `us`). 그 나라의 레시피가 없어도 된다.
   새로 만들었으면 `list.json`의 `examples`에 폴더 이름을 넣는다.
2. 칸은 셋이고 하나는 있어야 한다 — `sample`(띠의 몇 낱말) · `sender`(보기 번호) · `alert`(지어낸 알림 한 건).
   알림을 금액 · 이름으로 나눠 읽는 레시피가 그 나라에 있을 때만 `alert.sorted`를 적는다 — 적으면 화면이 나눈 모습으로 보여 준다.
3. **모두 지어낸 것으로 쓴다**(사람 이름 · 금액 · 계좌 번호). 실제로 받은 문자나 알림을 넣지 않는다.
   앱의 이름 · 패키지 이름 · 알림의 모양 같은 **그 나라의 사실은 그 회사의 공식 페이지와 구글 플레이에서 확인한 것만** 적는다.
   소개 홈페이지에 그 나라 쪽이 있으면(`www/src/countries/`) 같은 값을 쓴다 — 홈페이지의 시험이 둘을 견준다.
4. 예시의 글은 그 나라의 말로 한 벌만 적는다. 폰의 언어를 따라 바뀌지 않는다.
5. 서버 쪽 해석기 안에 넣어 둔 목록을 다시 만들고 검사를 돌린다(위 '레시피를 고치거나 더하려면'의 4 · 5와 같다).
   해석기는 예시를 읽지 않지만, 넣어 둔 목록은 앱이 읽는 그 파일과 한 글자도 다르면 안 된다.

   ```bash
   ./gradlew :app:parserRecipeLists
   ```

   ```bash
   ./gradlew :contracts:test :build-logic:test :app:testDirectDefaultDebugUnitTest --tests 'io.github.pickyrelay.recipe.*'
   ```

   목록을 만드는 도구는 폰이 읽지 못할 예시를 받지 않는다(모르는 칸 · 두 줄짜리 글 · 문자 예시에 앱 이름 등) — 무엇이 왜 틀렸는지 알려 준다.
   `sorted`를 적은 예시는 그 나라의 레시피가 정말 그렇게 읽는지도 시험이 본다.

지금 있는 예시: 한국(`kr` — 농협 문자, 은행 레시피가 읽은 모습으로) · 미국(`us` — U.S. Bank 앱의 알림, 받은 글 그대로) ·
영국(`gb` — Starling 앱의 알림, 받은 글 그대로. 제목과 보기 번호는 확인하지 못해 넣지 않았다) · 인도(`in` — 띠의 글만).

## 기부로 올라온 모양을 레시피에 넣을 때

앱에서 올린 기부는 이 저장소의 이슈로 온다(이름표 `contribution`). **가린 글**이다 — 가린 낱말은 `○○○`이고, 숫자는 자릿수와 모양만 같은 다른 숫자다.

1. 이슈의 글로 규칙(정규식)을 만들거나 고치고, **모양만 같게 지어낸 글**을 `tests.json`에 넣는다. 이슈의 글을 그대로 옮겨 넣지 않는다 —
   가린 글이라도 실제로 받은 글에서 나온 것이고, 올린 사람이 지워 달라고 하면 이슈는 지워져도 저장소에 넣은 글은 남는다.
2. 실제로 받은 글에서 나온 모양으로 확인했으면 그 규칙의 `readiness`를 `parsed`로 둔다. 문서만 보고 짐작한 규칙은 `draft`다.
3. 위 '레시피를 고치거나 더하려면'의 3~7을 한다.
4. 목록을 내놓을 때(아래) 그 기부가 어디까지 왔는지를 `list.json`에 적는다 — 올린 사람의 폰이 '내 기부'에서 이것을 본다.

## 기부가 어디까지 왔는지 적기 (관리자만)

`list.json`의 `contributions`에 **이슈 번호**마다 한 줄을 적는다. 기부가 하나도 없는 동안에는 이 칸을 두지 않는다.

```json
{
  "schema": 1,
  "version": 2,
  "published": "2027-01-15",
  "recipes": ["kr/bank", "kr/card", "global/messenger"],
  "contributions": {
    "128": { "state": "added", "recipe": "kr.bank.transactions", "app": "com.nonghyup.nhallonebank" },
    "131": { "state": "making" },
    "140": { "state": "known", "recipe": "kr.bank.transactions", "from": "15882100" },
    "152": { "state": "removed" }
  }
}
```

| `state` | 뜻 | 올린 사람의 폰에 보이는 것 |
|---|---|---|
| (줄이 없음) | 아직 보지 않았다 | 검토 전 |
| `making` | 규칙을 만드는 중 | 규칙 만드는 중 |
| `added` | 이 목록의 레시피에 들어갔다. `recipe`(레시피의 `id`)를 꼭 적는다 | 레시피에 들어감. 그 폰이 아직 읽지 않는 앱이면 '내 기부' 맨 위에 켜 보라는 카드가 뜬다 |
| `known` | 레시피가 이미 읽는 모양이다 | 이미 읽는 모양이라 확인한 건수에 더했다는 글 |
| `removed` | 올린 사람이 부탁해서 이슈를 지웠다 | 지워짐 |

- `app`(패키지 이름)이나 `from`(보낸 번호)은 그 기부가 레시피의 **어느 줄**이 됐는지다. 둘 가운데 하나만 적고, 적을 때는 `recipe`도 적는다.
  레시피가 새 번호나 앱을 더 읽으려 할 때(앱의 '레시피 업데이트' 화면) "내가 기부한 모양이에요" · "서로 다른 기부 n건으로 확인했어요"를 이것으로 센다.
- 누가 올렸는지는 적지 않는다(적을 칸도 없다). 폰은 **자기가 올린 번호만** 여기서 찾는다.
- 잘못 적으면 목록을 만드는 도구가 멈추고 어느 줄이 왜 틀렸는지 알려 준다 — 번호가 아닌 이름, 모르는 `state`, 목록에 없는 레시피, `recipe`가 없는 `added`, `app`과 `from`을 함께 적은 줄.
- 고친 것은 **목록을 내놓아야** 폰에 간다(아래 '목록 내놓기'). 이슈를 지워 달라는 부탁을 처리하는 순서는 [`relay/README.md`](../relay/README.md)의 '관리자가 할 일'.

## 현황표

[`STATUS.md`](STATUS.md)는 레시피 파일에서 **도구가 만드는 표**다. 레시피가 읽는 곳마다 한 줄이고, 줄마다 셋 가운데 하나다 —
✅ 규칙이 있어 금액 · 이름까지 나눠서 보낸다 · 🟡 규칙이 초안뿐이다 · 📨 규칙이 없어 받은 글 그대로 보낸다.
어느 줄이 어느 것인지는 글을 읽는 법([`reading.md`](../contracts/recipe/reading.md) §5)과 같은 규칙으로 정한다.

저장소에 둔 표는 **레시피가 말하는 것만** 담는다 — 그래서 레시피가 그대로면 언제 만들어도 같은 파일이고, 시험이 '표가 지금 레시피와 같은지'를 볼 수 있다.
목록의 번호와 날짜도 넣지 않았다 — 목록을 내놓을 때마다 표를 다시 만들 일이 없다.

홈페이지의 현황표 쪽은 이 표에 **기다리는 기부까지 세어** 날마다 새로 만든다([`site/`](../site/README.md)).

**이 컴퓨터에서 기다리는 기부까지 세려면** 열린 이슈를 파일로 받아 도구에 넘긴다. 도구는 인터넷에 나가지 않고 파일만 읽는다.
이슈를 받는 첫 줄은 [GitHub CLI](https://cli.github.com/)(`gh`)에 로그인한 사람이 실행한다. `<조직>/<저장소>`는 이 저장소의 GitHub 이름이다.

```bash
gh issue list --repo <조직>/<저장소> --state open --limit 1000 --json number,title,body,labels > issues.json
```

```bash
node tools/status-table/status-table.mjs --issues issues.json --out status-with-issues.md
```

이렇게 만든 표에는 세 가지가 더 나온다 — 레시피 줄마다 기다리는 기부 건수와 이슈 번호 · 아직 어느 레시피도 읽지 않는 곳의 기부(많은 곳부터) · '모양 구함' 이슈.
세는 것은 앱(또는 중계)이 만든 모양 그대로인 이슈뿐이다. 손으로 쓰거나 고친 것은 "사람이 읽어야 한다"로 따로 센다.
이슈에 적힌 글은 표에 글자 그대로만 나온다(링크나 꾸밈으로 읽히지 않는다). 두 파일(`issues.json` · `status-with-issues.md`)은 저장소에 넣지 않는다.

## 목록이 폰까지 가는 두 길

| 길 | 언제 | 무엇이 필요한가 |
|---|---|---|
| 앱 안에 넣기 | 앱을 만들 때마다 빌드가 이 폴더로 목록 파일을 만들어 넣는다 | 아무것도 — 저절로 된다 |
| 내려받기 | 앱이 하루 한 번 목록 주소에서 받는다(이용자가 끄면 받지 않는다) | **관리자 키로 서명한 파일**을 목록 주소에 올려야 한다 |

앱은 가진 목록 가운데 `version`이 가장 높은 것을 쓴다. 서명이 맞지 않는 파일은 통째로 버린다.

## 목록 내놓기 (관리자만)

목록을 바꾼 PR을 받아들인 뒤에 한다. GitHub가 저절로 하지 않는다 — 비밀 쪽 키가 GitHub에 없기 때문이다.

1. `list.json`의 `version`을 **1 올리고** `published`를 오늘 날짜로 바꿔 커밋한다.
   번호가 폰이 가진 것보다 높지 않으면 폰은 새 목록을 받지 않는다.
2. 키가 든 USB 메모리를 꽂고 실행한다. 키 파일은 USB에 둔 채로 가리킨다(컴퓨터로 복사하지 않는다).

   ```bash
   tools/sign-recipe-list.sh /Volumes/<USB 이름>/pickyrelay-recipes-<날짜>.key.pem
   ```

   이 명령이 하는 일: ① 검사를 돌리고 목록 파일을 만든다 — 앱의 검사에 더해 서버 쪽 해석기 둘의 시험도 돌리고,
   해석기에 넣어 둔 목록이 원본과 같은지도 본다(그래서 이 컴퓨터에 `node`와 `python3`가 있어야 한다)
   ② 키 파일의 비밀번호를 물어 서명한다(비밀번호는 openssl이 직접 묻는다 —
   스크립트도 빌드도 비밀번호와 비밀 쪽 키를 읽거나 적어 두지 않는다) ③ `brand.json`에 넣어 둔 공개 쪽 키로 다시 확인해서,
   **앱이 받아들일 파일일 때만** 파일을 만든다 ④ 그 파일을 홈페이지가 내보내는 자리(`site/static/recipes/v1/list.json`)에 둔다.
   커밋하지 않은 레시피 변경이 있으면 멈춘다 — 서명한 목록은 저장소에 올라간 것과 같아야 한다.
3. USB를 뽑는다. 바뀐 `site/static/recipes/v1/list.json`을 커밋해서 GitHub에 올린다.
   홈페이지를 올리는 작업이 그 파일을 **한 글자도 바꾸지 않고** 목록 주소에 내보내고, 앱이 하루 안에 받아 간다([`site/`](../site/README.md)).
   그 작업도 올리기 전에 서명을 한 번 더 확인한다 — 앱이 받아들이지 않을 파일이면 홈페이지를 바꾸지 않고 멈춘다.

## 새 버전이 나왔다고 알리기 (관리자만)

직접 설치판(GitHub · F-Droid)은 새 버전이 나온 것을 **레시피 목록에서** 안다 — 앱이 따로 어디에 물어보지 않는다.
`list.json`의 `releases`에 **앱의 패키지 이름**마다 한 줄을 적는다. 알릴 버전이 없는 동안에는 이 칸을 두지 않는다.

```json
"releases": {
  "io.github.pickyrelay": {
    "version": "1.1.0",
    "code": 2,
    "notes": { "ko": "보낼 곳이 답하지 않을 때 더 빨리 다시 보내요.", "en": "Retries sooner when your server doesn’t answer." }
  }
}
```

- **새 버전을 실제로 받을 수 있게 된 뒤에 적는다.** 먼저 적으면 아직 받을 수 없는 버전을 알리게 된다.
  GitHub와 F-Droid는 올라오는 때가 다르다 — F-Droid로 깐 폰은 F-Droid에 올라올 때까지 '받기'를 눌러도 새 버전이 없다.
- `code`는 그 버전의 버전 코드(`app/build.gradle.kts`의 `versionCode`)다. 폰의 앱은 이 숫자가 자기 것보다 클 때만 알린다.
  `version`은 화면에 그대로 나오는 버전 이름이다.
- `notes`는 무엇이 바뀌었는지 **한 줄**이다(언어마다, 200글자까지). 없어도 된다.
- **받는 곳의 주소는 적지 않는다**(적을 칸도 없다). '받기'는 앱 안에 적어 둔 주소를 연다.
- 구글 플레이판의 이름은 적지 않는다 — 플레이판은 이 칸을 읽지 않는다(새 버전은 플레이가 알린다).
- 잘못 적으면 목록을 만드는 도구가 멈추고 어느 줄이 왜 틀렸는지 알려 준다. 고친 것은 **목록을 내놓아야** 폰에 간다(위 '목록 내놓기').
  자세한 약속은 [`contracts/list.md`](../contracts/list.md) §2-2.

## 관리자 키

- **비밀 쪽 키**: 비밀번호로 잠긴 파일 하나. USB 메모리 2개에 똑같이 넣어 서로 다른 곳에 둔다.
  저장소에도, GitHub에도, 늘 쓰는 컴퓨터에도 두지 않는다. 비밀번호는 키 파일과 다른 곳에 적어 둔다.
- **공개 쪽 키**: 비밀이 아닌 한 줄. `brands/default/brand.json`의 `recipes.publicKeys`에 넣으면 앱에 들어가고,
  앱은 이 키로 확인되는 목록만 받는다.
- 처음 만들 때(USB를 꽂고):

  ```bash
  tools/new-recipe-key.sh /Volumes/<USB 이름>
  ```

  비밀번호를 정해 두 번 넣으면 잠긴 키 파일이 USB에 생기고, 공개 쪽 키 한 줄이 화면에 나온다.
  그 줄을 `brand.json`에 넣고, 키 파일을 두 번째 USB에도 복사한다.
- **키를 잃어버렸거나(USB 둘 다 · 비밀번호) 남의 손에 들어갔을 때**: 새 키를 만들고, 새 공개 쪽 키를 넣은 앱을 내놓는다.
  옛 앱은 가진 목록으로 그대로 돌고, 새 앱으로 올린 폰부터 새 목록을 받는다.
  남의 손에 들어간 키로는 목록 주소까지 뚫어야 폰에 가짜 목록을 줄 수 있고, 그때도 레시피로는 보낼 곳을 바꿀 수 없으며
  더 읽으려는 변경은 이용자가 허락해야 켜진다([`contracts/list.md`](../contracts/list.md) §4).
- **키를 바꿀 때**: 먼저 `recipes.publicKeys`에 새 키를 더한 앱을 내놓는다(옛 키도 둔다). 그동안 목록은 두 키로 함께 서명한다 —
  `tools/sign-recipe-list.sh <옛 키 파일> <새 키 파일>`. 옛 앱이 거의 없어지면 옛 키를 뺀다.

## 아직 비어 있는 것

`brands/default/brand.json`의 `recipes.listUrl`(목록 주소)과 `recipes.publicKeys`(공개 쪽 키)는 지금 비어 있다.
키는 관리자가 USB 메모리 2개를 준비해 위의 명령으로 만든 뒤에 채운다.
주소는 서명한 목록이 홈페이지에 올라간 뒤에 채운다 — `https://pickrelay.github.io/pickrelay/recipes/v1/list.json`([`site/`](../site/README.md)).
둘 다 채워지기 전의 앱은 **앱 안의 목록만 쓰고, 목록 때문에 인터넷에 나가지 않는다.**
