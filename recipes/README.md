# 레시피 (recipes/)

앱이 쓰는 레시피의 **원본**이 여기 있다. 누구나 고치자고 제안할 수 있고(PR), 관리자가 받아들인다.

```
recipes/
  list.json              목록에 넣을 레시피 폴더와 차례, 목록의 번호(version)와 확인한 날(published), 기부가 어디까지 왔는지(contributions)
  kr/bank/recipe.json    레시피 하나
  kr/bank/tests.json     그 레시피의 시험 글 — "이 글이 오면 이렇게 읽는다"
  …
  STATUS.md              현황표 — 어느 곳을 어디까지 읽는지. 도구가 만든다(손으로 고치지 않는다)
```

- 레시피 파일의 모양: [`contracts/recipe/`](../contracts/recipe/) · 글을 읽는 법: [`contracts/recipe/reading.md`](../contracts/recipe/reading.md)
- 시험 글의 모양: [`contracts/recipe-tests/`](../contracts/recipe-tests/)
- 목록이 폰까지 가는 길과 관리자 키 확인: [`contracts/list.md`](../contracts/list.md)
- 같은 레시피를 서버에서 읽는 해석기(JavaScript · Python): [`parsers/`](../parsers/)
- 지금 어느 은행 · 앱을 어디까지 읽는지: [현황표](STATUS.md)
- 기부로 올라오는 글의 모양과 규칙: [`contracts/contribution.md`](../contracts/contribution.md)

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
   ./gradlew :contracts:test :build-logic:test :app:testDirectDefaultDebugUnitTest --tests 'io.github.pickrelay.recipe.*'
   ```

   ```bash
   (cd parsers/js && node --test)
   ```

   ```bash
   (cd parsers/python && python3 -m unittest discover -s tests)
   ```

   Node.js(18 이상)와 Python(3.9 이상)이 있어야 한다. 따로 받는 꾸러미는 없다.

6. 현황표를 다시 만든다. 읽는 곳이나 규칙이 바뀌면 표도 바뀐다 — 다시 만들지 않으면 둘째 줄의 시험이 걸린다.

   ```bash
   node tools/status-table/status-table.mjs --out recipes/STATUS.md
   ```

   ```bash
   (cd tools/status-table && node --test)
   ```

7. PR을 보낸다. 4에서 바뀐 두 파일(`parsers/js/recipe-list.json` · `parsers/python/src/pickrelay_parser/recipe-list.json`)과
   6에서 바뀐 `recipes/STATUS.md`도 함께 넣는다.

지킬 것(자세한 것은 [`contracts/README.md`](../contracts/README.md)):

- 레시피에는 **보낼 곳을 적을 수 없다.** 그런 칸이 있으면 틀린 파일이다.
- 설명만 있고 코드는 없다. 정규식은 RE2 문법 가운데 **정해 둔 것만** 쓰고([`reading.md`](../contracts/recipe/reading.md) §5-1 — 흔히 쓰는 것은 다 있다),
  그룹은 번호로 가리킨다. 벗어난 정규식이 있으면 검사가 걸리고, 어느 규칙이 왜 안 되는지와 몇 번째 글자쯤인지 알려 준다.
- 보낸 번호와 앱의 패키지 이름은 **확인한 것만** 넣고, 어디서 알았는지(`basis`)를 적는다. 짐작한 것은 넣지 않는다.
- GPL · AGPL이나 라이선스가 없는 곳의 규칙은 가져오지 않는다(사실만 참고한다).
- 레시피가 **더 많은 번호나 앱을 읽게 되는 변경**은 폰에서 저절로 켜지지 않는다. 이용자가 화면에서 하나씩 허락한다.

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

**기다리는 기부까지 세려면** 열린 이슈를 파일로 받아 도구에 넘긴다. 도구는 인터넷에 나가지 않고 파일만 읽는다.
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

이 표를 날마다 저절로 만들어 누리집(Pages)에 올리는 일은 저장소가 GitHub에 올라간 뒤에 한다.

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
   tools/sign-recipe-list.sh /Volumes/<USB 이름>/pickrelay-recipes-<날짜>.key.pem
   ```

   이 명령이 하는 일: ① 검사를 돌리고 목록 파일을 만든다 — 앱의 검사에 더해 서버 쪽 해석기 둘의 시험도 돌리고,
   해석기에 넣어 둔 목록이 원본과 같은지도 본다(그래서 이 컴퓨터에 `node`와 `python3`가 있어야 한다)
   ② 키 파일의 비밀번호를 물어 서명한다(비밀번호는 openssl이 직접 묻는다 —
   스크립트도 빌드도 비밀번호와 비밀 쪽 키를 읽거나 적어 두지 않는다) ③ `brand.json`에 넣어 둔 공개 쪽 키로 다시 확인해서,
   **앱이 받아들일 파일일 때만** `app/build/recipe-list/signed/v1/list.json`을 만든다.
   커밋하지 않은 레시피 변경이 있으면 멈춘다 — 서명한 목록은 저장소에 올라간 것과 같아야 한다.
3. 만들어진 파일을 목록 주소(`brands/default/brand.json`의 `recipes.listUrl`)에 그대로 올리고, USB를 뽑는다.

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
주소는 프로젝트의 GitHub 조직과 그 Pages를 만든 뒤에, 키는 관리자가 USB 메모리 2개를 준비해 위의 명령으로 만든 뒤에 채운다.
둘 다 채워지기 전의 앱은 **앱 안의 목록만 쓰고, 목록 때문에 인터넷에 나가지 않는다.**
