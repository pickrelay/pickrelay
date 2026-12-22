# 레시피 (recipes/)

앱이 쓰는 레시피의 **원본**이 여기 있다. 누구나 고치자고 제안할 수 있고(PR), 관리자가 받아들인다.

```
recipes/
  list.json              목록에 넣을 레시피 폴더와 차례, 목록의 번호(version)와 확인한 날(published)
  kr/bank/recipe.json    레시피 하나
  kr/bank/tests.json     그 레시피의 시험 글 — "이 글이 오면 이렇게 읽는다"
  …
```

- 레시피 파일의 모양: [`contracts/recipe/`](../contracts/recipe/) · 글을 읽는 법: [`contracts/recipe/reading.md`](../contracts/recipe/reading.md)
- 시험 글의 모양: [`contracts/recipe-tests/`](../contracts/recipe-tests/)
- 목록이 폰까지 가는 길과 관리자 키 확인: [`contracts/list.md`](../contracts/list.md)
- 같은 레시피를 서버에서 읽는 해석기(JavaScript · Python): [`parsers/`](../parsers/)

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

6. PR을 보낸다. 4에서 바뀐 두 파일(`parsers/js/recipe-list.json` · `parsers/python/src/pickrelay_parser/recipe-list.json`)도 함께 넣는다.

지킬 것(자세한 것은 [`contracts/README.md`](../contracts/README.md)):

- 레시피에는 **보낼 곳을 적을 수 없다.** 그런 칸이 있으면 틀린 파일이다.
- 설명만 있고 코드는 없다. 정규식은 RE2 문법 가운데 **정해 둔 것만** 쓰고([`reading.md`](../contracts/recipe/reading.md) §5-1 — 흔히 쓰는 것은 다 있다),
  그룹은 번호로 가리킨다. 벗어난 정규식이 있으면 검사가 걸리고, 어느 규칙이 왜 안 되는지와 몇 번째 글자쯤인지 알려 준다.
- 보낸 번호와 앱의 패키지 이름은 **확인한 것만** 넣고, 어디서 알았는지(`basis`)를 적는다. 짐작한 것은 넣지 않는다.
- GPL · AGPL이나 라이선스가 없는 곳의 규칙은 가져오지 않는다(사실만 참고한다).
- 레시피가 **더 많은 번호나 앱을 읽게 되는 변경**은 폰에서 저절로 켜지지 않는다. 이용자가 화면에서 하나씩 허락한다.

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
