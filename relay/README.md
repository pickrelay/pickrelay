# 익명 기부 중계

*In English: the small program that posts a contribution for people without a GitHub account. What it takes and what it answers is in [contracts/contribution.md](../contracts/contribution.md). This page is about running it and is in Korean.*

앱에서 **'이름 없이 올리기'**를 누르면, 폰에서 이미 가린 글이 이 프로그램으로 온다.
이 프로그램은 그 글을 검사하고, **프로젝트 봇의 이름으로** GitHub에 이슈를 대신 만든다.
GitHub 계정이 없는 사람도 알림의 모양을 기부할 수 있게 하려는 것이다.

- 무엇을 받고 무엇을 답하는지는 [`../contracts/contribution.ko.md`](../contracts/contribution.ko.md)에 모두 적혀 있다. 이 폴더는 그 약속을 그대로 따른다.
- **아무것도 저장하지 않고, 아무것도 적어 두지 않는다.** 데이터베이스도 파일도 기록도 없다([하지 않는 것](#하지-않는-것)).
- 다른 꾸러미를 하나도 쓰지 않는다. 시험을 돌릴 때도 `npm install`이 필요 없다.
- 공식 앱의 것은 관리자가 Cloudflare의 무료 요금제에 둔다(2026-12-23 정함).
  전용 앱(포크)을 만드는 사람은 자기 것을 따로 두거나, 두지 않아도 된다 — `brand.json`의 `give`를 비워 두면 앱에 기부하는 줄이 나오지 않는다.

> **2026-12-24에 올렸고, 2026-12-28에 다시 올렸다.** 주소는 `https://give.pickyrelay.com`이고, 이슈는 봇 `pickyrelay[bot]`(GitHub App 'PickyRelay')의 이름으로
> [pickyrelay/pickyrelay](https://github.com/pickyrelay/pickyrelay/issues)에 생긴다. 올린 차례는 [아래](#올리는-차례)에 있다.
>
> **다시 올리면서 바뀐 것(2026-12-28)** — 앱 이름을 바꾼 뒤의 코드로 올렸고(이슈의 첫 줄이 `<!-- pickyrelay:contribution.v1 -->`다), GitHub의 조직 · 저장소를 새 이름으로 옮긴 데 맞춰 저장소 이름과 봇의 이름을 바꿨고,
> 주소를 이 프로젝트의 도메인으로 바꿨다 — 처음 주소 `https://pickrelay-give.pickrelay.workers.dev`는 닫았다(내놓은 앱이 없을 때라 바꿀 수 있었다).
> 프로그램 이름(`pickrelay-give`)과 Cloudflare 계정의 이름은 처음 그대로다 — 주소에도 앱에도 나오지 않는다. 봇의 Client ID도 그대로다.
> 올린 날마다 시험 기부로 확인했다 — 본 것과 아직 보지 못한 것은 [맨 아래](#올린-뒤에-확인할-것)에 적었다.
> 이 폴더의 시험은 GitHub를 흉내 낸 대역 위에서 돈다 — 무엇을 받고 무엇을 거절하는지, GitHub에 무엇을 보내는지는 그 시험이 지킨다.
> 시험은 진짜 중계나 진짜 GitHub로 나가지 않는다.

## 하는 일

| 요청 | 하는 일 |
|---|---|
| `POST /v1/contributions` | 가린 글을 받아 규칙대로 검사하고, 봇의 이름으로 이슈를 만든다. 이슈 번호를 답한다 |
| `POST /v1/removals` | 올린 사람이 "지워 주세요"라고 할 때. 이슈 번호와 **지움 값**을 받아, 맞으면 이슈의 글을 비우고 닫고 이름표를 붙인다 |
| `GET /` | `PickyRelay contribution relay. Nothing is stored.` 한 줄. 올라가 있는지 볼 때 쓴다 |

- 받는 글은 16 KiB까지다. 약속에 없는 칸이 하나라도 있거나, 링크 · 메일 주소가 들어 있으면 받지 않는다.
- 한 시간에 받는 수는 **모두 합쳐 30건**이다(`HOURLY_CAP`). 폰마다 세지 않는다 — 세려면 폰의 인터넷 주소를 적어 둬야 하기 때문이다.
  대신 봇이 올린 이슈의 최근 목록을 GitHub에 물어서 센다.
- 이슈를 **아주 지우는 것은 관리자**가 한다. GitHub에서는 사람만 이슈를 지울 수 있고, 봇에게는 그 권한이 없다.

## 하지 않는 것

- **저장하지 않는다.** 요청에 실려 온 것은 답을 보내면 사라진다. 봇의 토큰만 프로그램이 떠 있는 동안 메모리에 둔다.
- **적어 두지 않는다.** 코드에 기록을 남기는 줄이 없고, 올릴 때 Cloudflare의 접속 기록 저장도 끈다([`wrangler.toml`](wrangler.toml)).
  Cloudflare는 새로 만든 프로그램의 기록 저장을 **켠 채로** 시작한다. 그 기록에는 요청의 주소와 헤더가 들어가고,
  헤더에는 폰의 인터넷 주소가 남을 수 있다. 그래서 설정 파일에 끄는 줄을 적어 두었고, 시험이 그 줄을 지킨다.
- **폰에 대한 것을 GitHub에 넘기지 않는다.** 폰의 인터넷 주소도 요청의 헤더도 읽지 않는다. GitHub가 보는 것은 중계와 가린 글뿐이다.
- 프로그램을 둔 회사(Cloudflare)는 통신을 처리하면서 폰의 인터넷 주소(IP)를 본다. 중계가 막을 수 없는 일이라 앱의 개인정보 처리방침에 적는다.

## 시험

```bash
node --test
```

Node.js 20 이상이면 된다. 인터넷에 나가지 않는다 — GitHub는 [`support/fake-github.mjs`](support/fake-github.mjs)가 흉내 낸다.
시험에 쓰는 봇의 키는 시험할 때마다 새로 만든다. 진짜 키는 이 저장소 어디에도 없다.

## 값

| 이름 | 어디에 | 무엇 |
|---|---|---|
| `GITHUB_REPOSITORY` | `wrangler.toml` | 기부가 이슈로 쌓일 저장소: `주인/이름` |
| `GITHUB_CLIENT_ID` | `wrangler.toml` | 봇(GitHub App)의 Client ID. 앱 안에도 들어가는 값이라 숨길 수 없고, 숨길 필요도 없다 |
| `GITHUB_APP_PRIVATE_KEY` | **Cloudflare의 비밀 값** | 봇의 비밀 쪽 키(PEM). 저장소에 적지 않는다 |
| `HOURLY_CAP` | `wrangler.toml` | 한 시간에 받는 기부 수. 1~100, 처음 값 30 |
| `GITHUB_INSTALLATION_ID` | (없어도 된다) | 봇이 저장소에 깔린 번호. 없으면 프로그램이 GitHub에 물어서 안다 |

값이 하나라도 비어 있으면 중계는 `503` `{"error":"not-set-up"}`으로 답하고 아무 일도 하지 않는다.
`wrangler.toml`에 적힌 값은 이 프로젝트의 것이다(2026-12-24에 채웠다). 자기 중계를 따로 두는 사람은 아래 차례의 5에서 자기 것으로 바꾼다.

## 올리는 차례

관리자가 한 번 한다. 계정을 만들고 허락하는 일이 들어 있어서, 관리자가 직접 하거나 관리자가 하나하나 하라고 한 것만 관리자가 로그인해 둔 화면에서 한다 — 비밀번호와 확인 번호(본인 확인)는 늘 관리자만 넣는다.
봇의 키 파일은 내용을 열어 보지 않는다 — 5의 명령으로 Cloudflare에 그대로 넘기고 지운다.
GitHub와 Cloudflare 화면의 이름은 2026-12-23에 두 곳의 공식 문서에서 확인했고, **2026-12-24에 이 프로젝트의 것을 이 차례대로 만들었다** — 문서와 달랐던 것은 그 자리에 적었다.
화면이 바뀌었으면 같은 뜻의 단추를 찾는다.

### 1. 저장소에 이름표 만들기

기부가 쌓일 GitHub 저장소가 있어야 한다. 그 저장소의 **Issues → Labels → New label**에서 다섯 개를 만든다.

| 이름표 | 누가 붙이나 |
|---|---|
| `contribution` | 중계 · 이슈 양식 · 저장소의 일꾼([`label-contributions.yml`](../.github/workflows/label-contributions.yml)) |
| `anonymous` | 중계(이름 없이 올린 것). **한 시간에 받는 수를 이 이름표로 센다** |
| `remove-requested` | 중계(올린 사람이 지워 달라고 한 것) |
| `format-wanted` | 이슈 양식 '모양 구함' |
| `rule-broken` | 이슈 양식 '규칙이 깨졌어요' |

먼저 만들어 두는 까닭: GitHub는 저장소에 없는 이름표를 이슈 양식에서 붙여 주지 않는다.
이름을 다르게 지으면 안 된다 — 중계와 도구가 이 이름으로 찾는다.
GitHub가 새 저장소에 넣어 두는 기본 이름표(`bug` · `question` 등 10개)는 그대로 두어도 된다 — 중계와 도구는 위의 다섯 개만 본다.
설명과 색은 마음대로 붙여도 된다(이름만 본다). 이 프로젝트의 저장소에는 2026-12-23에 다섯 개를 만들었다(그때의 이름은 `pickrelay/pickrelay`다 — 2026-12-28에 `pickyrelay/pickyrelay`로 옮길 때 이름표도 함께 왔다).

### 2. 조직에서 '이슈 지우기' 허용하기

조직의 저장소에서는 조직 주인이 이슈 지우기를 허용해 두어야 지울 수 있다
([GitHub 문서: 이슈 지우기](https://docs.github.com/en/issues/tracking-your-work-with-issues/administering-issues/deleting-an-issue)).
지워 달라는 기부와 장난 글을 지우려면 필요하다.

조직의 **Settings** → 'Access'의 **Member privileges** → 'Issue deletion'의 **Allow repository administrators to delete issues for this organization** → **Save**.
켜 두면 조직 주인과 그 저장소의 관리 권한(admin)을 받은 사람이 지울 수 있다. 화면의 설명에는 "꺼져 있으면 조직 주인만 지울 수 있다"고 적혀 있어서 위 문서와 조금 다르다 —
어느 쪽이 맞든 지울 수 있게 켜 둔다. 이 프로젝트에서는 2026-12-23에 그때의 조직(`pickrelay`)에서 켰고, 저장소를 옮긴 조직(`pickyrelay`)에서도 2026-12-28에 켰다 — 조직마다 따로 켠다.

### 3. 봇(GitHub App) 만들기

오른쪽 위 내 사진 → **Your organizations** → 조직 옆의 **Settings** → 왼쪽 **Developer settings** → **GitHub Apps** → **New GitHub App**.

| 칸 | 넣는 것 |
|---|---|
| GitHub App name | 봇의 이름. 34자까지이고 GitHub 전체에서 하나뿐이어야 한다. 이름 없이 올린 이슈의 글쓴이로 보인다 |
| Homepage URL | 저장소의 주소 |
| Callback URL | 비워 둔다. 코드를 입력하는 방식만 쓰면 이 칸은 쓰이지 않는다 |
| Expire user authorization tokens | 켠 채로 둔다 |
| Request user authorization (OAuth) during installation | 끈 채로 둔다 |
| Enable Device Flow | **켠다.** 앱의 '내 GitHub 이름으로 올리기'가 이것을 쓴다 |
| Webhook → Active | **끈다.** 받을 것이 없다 |
| Permissions → Repository permissions → Issues | **Read & write.** 그 밖의 권한은 주지 않는다 |
| Where can this GitHub App be installed? | **Only on this account** |

**Create GitHub App**을 누른다. 그다음 같은 화면에서 셋을 한다.

1. **Client ID**를 적어 둔다(App ID와 다른 값이다).
2. 비밀 쪽 키를 만든다 — **Key pairs → New key**. `.pem` 파일 하나가 내려받아진다. 이 파일이 봇의 열쇠다.
3. 왼쪽 **Install App** → 조직 옆의 **Install** → **Only select repositories** → 기부가 쌓일 저장소 하나만 고르고 → **Install**.

봇이 할 수 있는 일은 **그 저장소 하나의 이슈 읽고 쓰기**뿐이다. 코드를 고치거나 이슈를 아주 지울 수는 없다.
'내 GitHub 이름으로 올리기'를 두지 않으려면 Enable Device Flow를 끄고, 6에서 `githubClientId`를 `null`로 둔다.

만들어 보니(2026-12-24):

- 봇을 만드는 동안 GitHub가 본인 확인(비밀번호나 패스키)을 다시 물을 수 있다.
- 권한을 하나라도 고르면 GitHub가 **Metadata: Read-only**(저장소의 기본 정보 읽기)를 저절로 붙인다. 뺄 수 없다.
- **New key**를 누르면 `<봇 이름>.<날짜>.private-key.pem`이 내려받아진다. 브라우저 설정에 따라 저장할 곳을 묻는 창이 뜬다.
- 까는 화면에는 봇이 받을 권한이 적혀 나온다 — 이슈 읽고 쓰기와 기본 정보 읽기, 둘뿐인지 본다. 저장소는 **All repositories**가 아니라 **Only select repositories**로 하나만 고른다.
- 이 프로젝트의 봇은 처음 이름이 `PickRelay`였고(이슈의 글쓴이 `pickrelay[bot]`), 2026-12-28에 `PickyRelay`로 바꿨다(`pickyrelay[bot]`). 이름을 바꿔도 App ID와 Client ID는 그대로다.

저장소를 다른 조직으로 옮길 때(2026-12-28에 해 보니):

- 봇을 **Only select repositories**로 깔아 두었으면, 저장소가 조직을 떠날 때 봇이 깔려 있던 자리도 사라진다 — 옮긴 뒤에 보니 옛 조직에도 새 조직에도 깔린 봇이 없었다.
- 봇(GitHub App)의 주인도 옮길 수 있다 — 옛 조직의 봇 설정 → **Advanced** → **Transfer ownership**에 새 조직의 이름을 넣고(GitHub가 본인 확인을 다시 묻는다), 새 조직 쪽에서 **Complete transfer**를 누른다.
  App ID · Client ID · 키가 그대로라서 중계의 비밀 값도 앱 안의 값도 바꾸지 않는다.
- 그다음 새 조직에서 3의 3(**Install App**)을 다시 하고, 2('이슈 지우기' 허용)도 새 조직에서 다시 켠다.

### 4. Cloudflare 계정 만들기

[Cloudflare](https://dash.cloudflare.com/sign-up)에서 계정을 만든다. 무료 요금제면 된다.
주소는 둘 가운데 하나로 정한다([`wrangler.toml`](wrangler.toml)).

- **Cloudflare가 주는 주소** — `<프로그램 이름>.<계정의 하위 도메인>.workers.dev`. 도메인을 따로 살 필요가 없다. `wrangler.toml`에서 `[[routes]]`의 세 줄을 지우고 `workers_dev = true`로 바꾼다.
  이 프로젝트도 처음에는 이 주소를 썼다(2026-12-24부터 12-28까지).
- **자기 도메인의 주소** — Cloudflare에 둔 도메인이 있으면 `[[routes]]`의 `pattern`에 쓸 주소를 적는다. 올릴 때 Cloudflare가 그 주소의 DNS 기록과 인증서를 만든다.
  이 프로젝트는 2026-12-28부터 이렇게 쓴다(`give.pickyrelay.com`) — `workers.dev` 주소와 올릴 때마다 생기는 미리 보기 주소는 닫았다.

이 폴더의 시험(`test/config.test.mjs`)은 이 프로젝트의 주소를 지킨다 — 자기 중계를 두는 사람은 자기 주소에 맞게 고친다.

Cloudflare를 이미 쓰고 있으면 새로 가입하지 않아도 된다 — 대시보드 왼쪽 위의 계정 이름을 눌러 **Create Account**로, 같은 로그인 아래에 계정을 하나 더 만든다(무료).
프로젝트의 것이 다른 일의 것과 섞이지 않고, 주소에도 이 계정의 이름만 들어간다. 이 프로젝트는 그렇게 `PickRelay`라는 계정을 따로 두었다(2026-12-24).
계정의 하위 도메인은 계정을 만들자 저절로 정해져 있었다(`pickrelay`). Workers & Pages에서 바꿀 수 있지만, Cloudflare가 주는 주소를 쓴다면 **앱을 내놓은 뒤에는 바꾸지 않는다** — 주소가 앱 안에 들어간다.
자기 도메인의 주소를 쓴다면 그 도메인의 갱신을 놓치지 않고, 그 주소의 DNS 기록을 지우지 않는다.

### 5. 올리기

컴퓨터에 Node.js가 있어야 한다. 이 폴더(`relay/`)에서 한다.

1. [`wrangler.toml`](wrangler.toml)의 `[vars]`에서 두 값을 채운다 — `GITHUB_REPOSITORY`(`주인/이름`)와 `GITHUB_CLIENT_ID`(3에서 적어 둔 것).
2. Cloudflare에 로그인한다. 처음이면 `wrangler`라는 Cloudflare의 도구를 내려받아도 되는지 묻는다.

   ```bash
   npx wrangler login
   ```

3. 올린다. 끝나면 주소가 한 줄 나온다.

   ```bash
   npx wrangler deploy
   ```

4. 봇의 키를 Cloudflare의 비밀 값으로 넣는다. `봇-키.pem` 자리에 3에서 내려받은 파일의 위치를 적는다.

   ```bash
   cat 봇-키.pem | npx wrangler secret put GITHUB_APP_PRIVATE_KEY
   ```

5. **내려받은 `.pem` 파일을 지운다.** 따로 간직할 까닭이 없다 — 잃어버려도 GitHub에서 새 키를 만들고 옛 키를 지우면 된다.
   키는 Cloudflare 안에만 있고, 저장소에도 늘 쓰는 컴퓨터에도 남기지 않는다.
6. 브라우저로 주소를 열어 `PickyRelay contribution relay. Nothing is stored.` 한 줄이 보이는지 본다.
7. Cloudflare 대시보드의 **Workers & Pages** → `pickrelay-give` → **Settings** → Observability에서 Logs와 Traces가 꺼져 있는지 본다.
   첫 화면(Overview)에도 'Workers Logs · Disabled'로 보인다.

**컴퓨터의 `wrangler`가 이미 다른 Cloudflare 계정에 로그인해 있을 때** — 그대로 올리면 그 계정에 올라갈 수 있다.
2의 `login` 대신 이 프로젝트의 계정용 허락을 따로 받고, 명령마다 계정을 번호로 못박는다. 이 프로젝트의 것은 이렇게 올렸다
(2026-12-24 · 12-28, wrangler 4.176.2 — `auth` 명령은 이 판에서 '시험 중'으로 표시되어 있다. 달라졌으면 `npx wrangler auth --help`를 본다).

```bash
npx wrangler auth create pickyrelay --scopes account:read user:read workers:write workers_scripts:write
```

자기 도메인의 주소를 붙일 때는 `--scopes`에 `workers_routes:write zone:read`를 더한다(2026-12-28에 다시 올릴 때 그렇게 받았다 — 허락 화면에는 권한이 일곱으로 나온다).

브라우저에 뜨는 허락 화면에서 'Grant access to all accounts'를 끄고 **이 프로젝트의 계정만** 고른 다음 **Review permissions** → **Authorize**를 누른다
(그 단추 옆에 도구의 개인정보 처리방침을 읽고 동의한다는 줄이 있다). 도구는 2분만 기다린다 — 늦으면 처음부터 다시 한다.
아래의 `<계정 번호>`는 대시보드의 주소(`dash.cloudflare.com/<계정 번호>/…`)에 보이는 서른두 글자다.

```bash
CLOUDFLARE_ACCOUNT_ID=<계정 번호> npx wrangler deploy --profile pickyrelay
```

```bash
cat 봇-키.pem | CLOUDFLARE_ACCOUNT_ID=<계정 번호> npx wrangler secret put GITHUB_APP_PRIVATE_KEY --profile pickyrelay
```

```bash
npx wrangler auth delete pickyrelay
```

마지막 명령은 이 컴퓨터에 둔 허락을 지우고 Cloudflare 쪽에서도 거둔다. 다시 올릴 일이 생기면 허락부터 다시 받는다.
이 폴더에서 돌리는 `wrangler`는 쓰임새 통계를 보내지 않는다([`wrangler.toml`](wrangler.toml)의 `send_metrics = false`).

### 6. 앱에 알리기

[`../brands/default/brand.json`](../brands/default/brand.json)의 `give`를 채우고 앱을 다시 만든다.

```json
"give": {
  "repository": "주인/이름",
  "relayUrl": "https://<중계의 주소>",
  "githubClientId": "3에서 적어 둔 Client ID"
}
```

세 값이 모두 `null`인 동안에는 앱에 '이 알림 모양 기부하기' 줄이 나오지 않는다.
`githubClientId`만 `null`이면 '이름 없이 올리기'만 나온다.

이 프로젝트의 `brand.json`은 2026-12-24에 채웠고, 2026-12-28에 저장소 이름과 중계의 주소를 새것으로 바꿨다(앱을 내놓기 전이었다).
시험이 `wrangler.toml`의 주소 · 저장소 · Client ID를 이 세 칸과 견준다. **앱을 내놓은 뒤에는 중계의 주소와 Client ID를 바꾸지 않는다** — 이미 깔린 앱은 옛 값으로 보낸다.

### 7. 맞는지 보기

- 폰에서 알림 하나를 이름 없이 올려 보고, 이슈가 생기는지와 이름표 둘(`contribution` · `anonymous`)이 붙는지 본다.
- '내 기부'에서 '지워 달라고 하기'를 눌러, 이슈의 글이 비워지고 닫히고 `remove-requested`가 붙는지 본다. 그 이슈는 지운다.
- 내 GitHub 이름으로도 하나 올려 보고, 조금 뒤 `contribution` 이름표가 붙는지 본다(저장소의 일꾼이 붙인다).
- 앱의 개인정보 처리방침에 적힌 것과 실제가 같은지 본다 — 기부 받는 곳의 주소, 그리고 Cloudflare가 폰의 인터넷 주소를 본다는 것.

## 올린 뒤 관리자가 하는 일

- **지워 달라는 기부** — 이름표 `remove-requested`가 붙은 이슈를 열어 **Delete issue**로 지운다.
  중계가 글은 이미 비웠지만, 지우기 전까지는 고치기 전의 글이 이슈의 '고친 기록'에 남아 있다. 그래서 미루지 않는다.
  지운 뒤 [`../recipes/list.json`](../recipes/list.json)의 `contributions`에 그 번호를 `removed`로 적으면, 다음 목록부터 그 폰의 '내 기부'에 '지워짐'으로 보인다
  ([`../recipes/README.ko.md`](../recipes/README.ko.md)).
- **장난 글** — 닫거나 지운다. 몰려오면 `HOURLY_CAP`을 낮춰 다시 올린다. 아주 멈추려면 Cloudflare 대시보드에서 프로그램을 끈다.
- **키가 새어 나갔다고 생각될 때** — GitHub의 봇 설정에서 **New key**로 새 키를 만들고, 옛 키를 **Delete**로 지운 뒤, 5의 4를 다시 한다.
- **기부의 진행** — 기부로 규칙을 만들기 시작하면 `making`, 레시피에 넣으면 `added`로 `recipes/list.json`에 적는다. 폰은 그 목록으로만 진행을 안다.

## 무료 요금제의 한도

2026-12-23에 [Cloudflare의 문서](https://developers.cloudflare.com/workers/platform/limits/)에서 확인한 값이다.

| 한도 | 값 | 이 프로그램 |
|---|---|---|
| 하루에 받는 요청 | 100,000번 | 한 시간에 30건만 이슈로 올리므로 한참 남는다. 넘으면 Cloudflare가 대신 거절한다 |
| 요청 하나에 쓰는 계산 시간 | 10ms | 봇의 토큰을 새로 받을 때 서명을 한 번 한다. 올려서 보니 Cloudflare 화면에 1ms로 보였고 끊긴 요청은 없었다(2026-12-24) |
| 요청 하나가 밖에 묻는 횟수 | 50번 | 기부 하나에 GitHub에 2~4번, 지워 달라고 할 때 많아야 5번 묻는다 |
| 비밀 값 하나의 크기 | 5KB | 봇의 키는 2KB쯤이다 |

## 다른 곳으로 옮기기

[`src/relay.mjs`](src/relay.mjs)의 `handle(request, env)`는 Cloudflare만의 것을 쓰지 않는다.
어디에나 있는 `Request` · `Response` · `fetch` · `crypto.subtle`만 쓴다. Cloudflare에 맞춘 것은 여덟 줄짜리 [`src/worker.mjs`](src/worker.mjs)와 `wrangler.toml`뿐이다.
다른 회사로 옮길 때는 그 둘에 해당하는 것만 새로 쓰고, **그곳의 접속 기록 저장도 꺼야 한다.**

## 올린 뒤에 확인할 것

시험으로는 알 수 없어서, 실제로 올린 뒤에 한 번씩 보아야 하는 것들이다. 오른쪽은 이 프로젝트의 것을 올린 날(2026-12-24)에 본 것이다 —
컴퓨터에서 약속의 모양대로 만든 시험 기부를 앱과 같은 요청으로 보내서 보았다(이름 없이 하나 · 내 GitHub 이름으로 하나). 두 이슈는 본 뒤에 지웠다.

| 볼 것 | 2026-12-24에 본 것 |
|---|---|
| 이슈가 실제로 만들어지고 이름표가 붙는지 | 된다 — `201`과 이슈 번호가 왔고, 글쓴이는 `pickrelay[bot]`, 이름표는 `contribution` · `anonymous`, 글은 약속의 모양 그대로였다 |
| 한 시간에 받는 수가 맞게 세어지는지 | 세는 요청(이름표 `anonymous`가 붙은 최근 이슈 묻기)은 통과했다. 30건이 찼을 때의 `429`는 보지 않았다 — 시험 이슈를 서른 개 만들어야 한다 |
| 무료 요금제의 계산 시간(10ms) 안에 드는지. 넘으면 Cloudflare가 그 요청을 끊고, 폰에는 '기부 받는 곳이 답하지 않아요'가 보인다 | 든다 — Cloudflare 화면에 1ms로 보였고 끊긴 요청은 없었다 |
| 접속 기록이 정말 꺼져 있는지(대시보드에서) | 꺼져 있다 — Settings → Observability의 Logs · Traces가 꺼져 있고 내보내는 곳이 없다 |
| 여러 줄짜리 키가 5의 4대로 넣었을 때 그대로 들어가는지. 프로그램은 줄바꿈이 `\n` 두 글자로 바뀌어 들어와도 읽는다 | 들어간다 — 중계가 그 키로 GitHub에 봇으로 들어갔다 |
| 올린 사람이 지워 달라고 하면 글이 비워지는지 | 된다 — 틀린 지움 값에는 `404`이고 아무것도 바뀌지 않는다. 맞는 값에는 `200`이고 제목과 글이 비워지고, 닫히고, `remove-requested`가 붙는다. 한 번 더 물어도 같은 답이다 |
| 관리자가 지운 이슈를 GitHub가 `410`으로 답하는지. 중계는 그 답을 폰에 '이미 지워졌다'로 전한다 | 답한다 — 중계는 `410` `gone`으로 전했다. 지운 이슈의 주소에는 지워졌다는 말만 남는다 |
| 규칙에 어긋난 글을 받지 않는지 | 받지 않는다 — 링크 · 메일 주소 · 약속에 없는 칸은 `400`, JSON이 아니라고 적혀 오면 `415`, JSON으로 읽히지 않으면 `400` |
| '내 GitHub 이름으로 올리기'로 실제 이슈가 만들어지는지. 봇이 그 저장소에 깔려 있고 이슈 쓰기 권한이 있어야 된다 | 된다 — 코드를 받아 GitHub에서 허락하니 토큰이 왔고(8시간짜리), 그 토큰으로 연 이슈는 허락한 사람의 이름으로 생겼다(`201`). 이름표 없이 생긴다. 앱이 적어 보내는 API 판(`2026-03-10`)도 GitHub가 받았다. **허락한 계정이 이 저장소의 관리자였다 — 저장소와 상관없는 사람의 계정으로는 아직 보지 않았다** |
| 이름으로 올린 이슈에 `contribution` 이름표가 붙는지 | 붙는다 — 저장소의 일꾼이 돌아서 이슈가 생긴 지 10초쯤 뒤에 붙였다 |
| 이름으로 올린 기부도 지워 달라고 할 수 있는지 | 된다 — 중계에 지움 값을 보내니 봇이 그 이슈의 제목과 글을 비우고, 닫고, `remove-requested`를 붙였다(`200`) |
| 봇이 만든 이슈에도 저장소의 일꾼이 도는지 | 돈다 — 이름표가 이미 있어서 건너뛴다(skipped) |
| 기다리는 기부가 현황표에 세어지는지 | 세어진다 — 홈페이지 작업과 같은 명령으로 열린 이슈를 받아 만들어 보니 '기다리는 기부' 표에 그 줄이 나왔다(이 컴퓨터에서) |
| 폰의 앱이 보낸 글을 받는지 | **아직 보지 않았다.** '올리는 차례'의 7대로 폰에서 본다 |

**2026-12-28에 다시 올린 뒤에 본 것** — 새 코드 · 새 저장소 · 새 봇 이름 · 새 주소로 올린 날이다. 이름 없이 올리는 시험 기부 하나로 보았고, 그 이슈는 본 뒤에 지웠다.

- 새 주소(`https://give.pickyrelay.com/`)가 `PickyRelay contribution relay. Nothing is stored.` 한 줄로 답한다. 처음 주소(`…workers.dev`)는 닫혔다(`404`).
- 시험 기부가 이슈가 되었다 — `201`, 글쓴이 `pickyrelay[bot]`, 이름표 `contribution` · `anonymous`, 첫 줄 `<!-- pickyrelay:contribution.v1 -->`. 봇이 만든 이슈에 저장소의 일꾼은 건너뛰었다(skipped).
- 지워 달라고 하기 — 틀린 지움 값에는 `404`이고 아무것도 바뀌지 않는다. 맞는 값에는 `200`이고 제목과 글이 비워지고, 닫히고, `remove-requested`가 붙는다. 한 번 더 물어도 `200`이다. 관리자가 지운 뒤에는 `410`으로 답한다.
- 없는 주소에는 `404`, JSON이 아니라고 적혀 온 요청에는 `415`로 답한다.
- 접속 기록 — Cloudflare에서 읽은 프로그램의 설정에 기록을 내보내는 곳이 없다(`logpush` 꺼짐 · `observability` 설정 없음 · 기록을 받아 가는 프로그램 없음). 대시보드의 화면으로는 다시 보지 않았다.
- 주소 — 붙은 주소는 `give.pickyrelay.com` 하나이고, `workers.dev` 주소와 미리 보기 주소는 꺼져 있다. 봇의 키(비밀 값)는 처음 넣은 것 그대로 있다.
- `pickyrelay.com`의 메일용 DNS 기록은 올리기 전과 같다. 올리는 데 쓴 Cloudflare 허락은 바로 지웠다.
- **보지 않은 것**: '내 GitHub 이름으로 올리기'를 옮긴 뒤에 끝까지(기기 코드를 받는 데까지만 보았다 — 허락 화면에 봇의 새 이름이 나오는지는 보지 않았다) · 한 시간에 서른 건이 찼을 때의 `429` · 폰의 앱이 새 주소로 보낸 글.

**'내 GitHub 이름으로 올리기'에서 그 사람이 GitHub에서 보는 것**(2026-12-24에 본 화면 — 처리방침과 화면의 글을 다듬을 때 맞춰 본다)

- `github.com/login/device`에서 계정을 고르고 코드를 넣으면 허락 화면이 나온다: "PickRelay by pickrelay wants access to your GitHub account".
  허락하면 할 수 있게 되는 일로 셋이 적혀 있다 — Verify your GitHub identity · Know which resources you can access · Act on your behalf.
  GitHub App이면 늘 나오는 글이다. 실제로 할 수 있는 일은 봇이 받은 권한(이 저장소의 이슈 읽고 쓰기)과 그 사람이 할 수 있는 일이 겹치는 데까지다.
- 그 화면에는 코드를 요청한 기기의 대략의 위치와 인터넷 주소, 요청한 때가 적혀 나온다. 봇이 새것인 동안에는 "not owned or operated by GitHub" ·
  "Created less than a day ago" · "Fewer than 10 GitHub users"도 함께 보인다.
- 허락은 그 사람의 GitHub 계정에 '허락한 앱'(Settings → Applications → Authorized GitHub Apps)으로 남는다. 거기서 거둘 수 있다(GitHub가 본인 확인을 다시 묻는다).
  확인을 마친 뒤(2026-12-25)에 그렇게 거두었다 — PickRelay 줄의 Revoke를 누르면 "PickRelay will no longer be able to access the GitHub API. You cannot undo this action."이라고 묻고,
  거두면 목록에서 사라진다. 거두는 것은 그 사람이 준 허락뿐이다 — 조직에 깔린 봇과 중계는 그대로다(거둔 바로 뒤에 중계가 봇으로 GitHub에 닿는 것을 보았다).
- GitHub는 8시간짜리 토큰과 함께 여섯 달쯤 가는 '새로 받는 토큰'(refresh token)도 답에 실어 보낸다. 앱은 그것을 읽지 않고, 답을 통째로 버린다.
