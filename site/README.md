# 홈페이지 (site/)

프로젝트의 홈페이지를 만드는 곳이다. 홈페이지는 GitHub가 저장소의 파일로 무료로 열어 주는 작은 웹사이트(GitHub Pages)이고,
주소는 <https://pickyrelay.github.io/pickyrelay/>다.

**켜 두었다(2026-12-24).** 저장소 설정에서 한 번 켜는 일이고(아래 '켜기'), 그 뒤로는 '올리는 작업'이 알아서 만들어 올린다.
올린 뒤 처음 돈 작업이 통과해서 주소가 열린다.

## 무엇을 내보내나

| 주소 | 무엇 | 어디에서 오나 |
|---|---|---|
| `/` | 프로젝트 이름과 소개 두 줄 | 저장소 첫 글([`README.md`](../README.md))의 맨 위 두 줄 그대로 |
| `/status/` | 현황표 — 어느 은행 · 앱을 어디까지 읽나, 기다리는 기부가 몇 건인가 | [현황표 도구](../tools/status-table/status-table.mjs)가 레시피와 열린 이슈로 만든 글을 웹 쪽으로 옮긴다 |
| `/recipes/v1/list.json` | 서명한 레시피 목록 — 앱이 하루 한 번 받아 간다 | 관리자가 서명한 파일(`static/recipes/v1/list.json`)을 **한 글자도 바꾸지 않고** 내보낸다. 아직 없다 — 관리자 키를 만든 뒤에 생긴다 |

**개인정보 처리방침 쪽은 여기에 두지 않는다**(2026-12-26, 관리자) — 소개 홈페이지(`pickyrelay.com`)에 둔다([`www/README.md`](../www/README.md)의 '처리방침 쪽').
처음에는 이 홈페이지의 `/privacy/`에 두려고 했다. 처리방침의 주소는 내놓은 앱과 구글 플레이에 들어가서 바꾸기 어려운데, 이 홈페이지의 주소는 조직 · 저장소를 옮기면 바뀐다.

## 주소의 약속

- **`/recipes/v1/list.json`은 바꾸지 않는다.** 이 주소는 내놓은 앱 안에 들어간다(`brands/default/brand.json`의 `recipes.listUrl`).
  목록의 모양(`schema`)이 바뀌면 새 주소(`/recipes/v2/…`)를 더하고, 옛 주소는 옛 앱을 위해 남긴다([contracts/list.md](../contracts/list.md) §5).
- **홈페이지에 다른 도메인을 붙이지 않는다**(GitHub 설정의 Custom domain). 붙이면 GitHub가 지금 주소로 온 요청에 '새 주소로 가라'고 답하는데,
  앱은 그런 답을 따라가지 않는다(contracts/list.md §6) — 이미 깔린 앱이 목록을 받지 못하게 된다.
- **저장소 이름과 조직 이름을 바꾸지 않는다.** 홈페이지 주소가 그 둘로 만들어진다.
  GitHub는 저장소의 옛 주소는 새 주소로 이어 주지만 홈페이지의 옛 주소는 이어 주지 않는다.

## 만드는 법

```bash
node site/build.mjs --out build/site
```

`build/site/`에 홈페이지가 만들어진다(이 폴더는 저장소에 올라가지 않는다). 인터넷에 나가지 않고 저장소의 파일만 읽는다.
폴더가 비어 있지 않으면 멈춘다 — 먼저 지우고 다시 만든다.

기다리는 기부까지 세려면 열린 이슈를 파일로 받아 넘긴다. GitHub에서 도는 작업이 이렇게 한다.

```bash
gh issue list --repo pickyrelay/pickyrelay --state open --limit 1000 --json number,title,body,labels > issues.json
```

```bash
node site/build.mjs --out build/site --issues issues.json
```

이 컴퓨터에서 열어 보려면 아래 명령을 돌리고 브라우저에서 `http://localhost:4173/`을 연다(이 컴퓨터 안에서만 열린다).

```bash
python3 -m http.server 4173 --bind 127.0.0.1 --directory build/site
```

시험은 `site/` 폴더에서 돌린다.

```bash
node --test
```

## 도구가 지키는 것

- **쪽에는 스크립트가 없고, 다른 곳에서 받아 오는 것도 없다** — 글꼴도, 그림도, 방문을 세는 것도. 쪽을 열어도 GitHub 말고는 아무도 모른다.
  브라우저에도 그렇게 막으라고 쪽 머리에 적어 두었다(Content-Security-Policy).
- **남이 쓴 글은 글자로만 나온다.** 현황표에는 이슈 제목과 기부에 적힌 앱 이름이 들어간다 — 누구나 쓸 수 있는 글이다.
  도구는 읽은 글을 그대로 내보내지 않고 꺾쇠 같은 글자를 모두 바꿔 적는다. 현황표 도구가 쓰지 않는 모양의 줄을 만나면 짐작하지 않고 멈춘다.
- **앱이 받아들일 목록만 내보낸다.** `static/recipes/v1/list.json`의 서명을 `brand.json`의 공개 쪽 키로 확인한다 — 앱이 하는 확인과 같다
  ([contracts/list.md](../contracts/list.md) §3). 맞지 않으면 홈페이지를 만들지 않고 멈춘다. 그러면 홈페이지는 앞의 것 그대로 남는다.
- **정해 두지 않은 파일은 내보내지 않는다.** `static/`에 다른 파일이 있으면 멈춘다(`build.mjs`의 `SERVED`).

## 올리는 작업

[`.github/workflows/site.yml`](../.github/workflows/site.yml)이 홈페이지를 만들어 올린다.
main에 새 코드가 들어올 때, 날마다 한 번(한국 시간 새벽 3시 23분 — 열린 이슈를 다시 세어 현황표를 새로 만든다), 그리고 손으로 돌릴 때 돈다.

- 일이 둘이다. **build**는 읽기만 하면서 홈페이지를 만들고, **deploy**는 만든 것을 올린다.
  홈페이지에 쓸 권한은 deploy에만 있고, deploy는 저장소의 코드를 한 줄도 돌리지 않는다.
- 남이 보낸 PR에서는 돌지 않는다(도구의 시험은 검사가 PR마다 돌린다). 포크에서도 돌지 않는다.
- 날마다 도는 것은 저장소에 60일 동안 아무 일이 없으면 GitHub가 멈춘다. 그때는 Actions 화면에서 다시 켠다.
- 열린 이슈는 1000개까지 받는다. 그보다 많아지면 작업 파일의 수를 올린다.

## 켜기 (한 번 — 2026-12-24에 했다)

1. GitHub의 저장소 → **Settings** → 왼쪽의 **Pages** → 'Build and deployment'의 **Source**를 **GitHub Actions**로 고른다.
2. 그다음에 이 작업 파일이 든 커밋을 올린다. 이미 올렸으면 **Actions** → 왼쪽의 **Site** → **Run workflow**로 한 번 돌린다.
3. 'Site'가 초록으로 끝나면 주소를 열어 본다.

순서를 지키는 까닭: 켜기 전에 작업이 돌면 올리는 단계(deploy)가 걸려 빨간 표시가 남는다. 해롭지는 않다.
이 저장소는 1번을 먼저 하고 나서 이 폴더가 든 커밋을 올렸다. 다른 도메인은 붙이지 않았다(위 '주소의 약속').
포크에서 자기 홈페이지를 열 때도 차례는 같다 — 작업 파일에 적힌 저장소 이름만 자기 것으로 바꾼다.

## 레시피 목록을 내놓을 때

목록에 서명하는 명령([`tools/sign-recipe-list.sh`](../tools/sign-recipe-list.sh))이 서명한 파일을 `static/recipes/v1/list.json`에 둔다.
그 파일을 커밋해서 올리면 위의 작업이 홈페이지에 내보낸다. 차례는 [recipes/README.md](../recipes/README.md)의 '목록 내놓기'.

## 아직 하지 못한 것 (2026-12-24)

- ~~날마다 도는 작업은 아직 한 번도 돌지 않았다~~ → 2026-12-25에 처음 돌았고 통과했다(정한 때보다 4시간 40분쯤 늦은 아침 8시 5분). 폰에서는 아직 열어 보지 않았다.
- 서명한 목록은 아직 없다(관리자 키가 없다). 내보내는 길은 약속의 시험 값([contracts/list/signature-vectors.json](../contracts/list/signature-vectors.json))으로만 확인했다.
- ~~개인정보 처리방침 쪽~~ → 여기에 두지 않기로 했다(위).
