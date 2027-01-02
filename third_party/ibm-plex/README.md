# IBM Plex Sans KR

*In English: the typeface of the app, by IBM, under the SIL Open Font License 1.1 (`LICENSE.txt`). This page is in Korean.*

앱 화면의 글꼴이다. 화면 시안이 이 글꼴 하나(굵기 400 · 500 · 600 · 700)로 그려져 있어서, 폰마다 글꼴이 달라 보이지 않게 앱에 넣었다.

- 만든 곳: IBM (`https://github.com/IBM/plex`)
- 라이선스: SIL Open Font License 1.1 — 이 폴더의 `LICENSE.txt`
- 앱에 넣은 파일: `app/src/main/res/font/ibm_plex_sans_kr_{regular,medium,semibold,bold}.ttf`

## 어디서 어떻게 받았나

npm 꾸러미 `@ibm/plex` 6.4.1을 Maven Central이 그대로 싣고 있는 것(`org.webjars.npm:ibm__plex:6.4.1`)에서
`IBM-Plex-Sans-KR/fonts/complete/woff/unhinted/IBMPlexSansKR-{Regular,Medium,SemiBold,Bold}.woff` 네 파일을 꺼냈다.
그 꾸러미에는 TTF가 없어서, WOFF 압축만 풀어 TTF로 만들었다 — 글꼴 안의 표(table)는 한 바이트도 바꾸지 않았고,
표마다 들어 있는 검사값과 파일 전체 검사값이 맞는 것을 확인했다.

| 파일 | 크기(바이트) | SHA-256 |
|---|---|---|
| `ibm_plex_sans_kr_regular.ttf` | 2,441,120 | `7896744d4c06e4ce5ff9e252f7ae287e90a5a3d1cae6e7078b089df31a29384a` |
| `ibm_plex_sans_kr_medium.ttf` | 2,425,288 | `f3d98a96ce6d1a97e980e88372d51816c9eba04e73076ebf0cd0e84ac74008fb` |
| `ibm_plex_sans_kr_semibold.ttf` | 2,417,464 | `db13ceb059f43a7399d847cab3897fd661f8279c8e0223df3bb8d9742b71a526` |
| `ibm_plex_sans_kr_bold.ttf` | 2,413,228 | `63ee5b5df8edb7f0317e76d6cfd87e1130f8f020fedb881af263a6ee2c787ef2` |

IBM이 직접 내놓는 TTF 파일로 바꾸고 싶으면 같은 이름으로 네 파일만 바꾸면 된다.

## 알아 둘 것

- 한글과 라틴 글자가 함께 들어 있다. 이 글꼴에 없는 글자(예: `₹` · `✓`)는 폰의 기본 글꼴로 보인다.
- 한글을 쓰지 않는 언어에서 더 가벼운 글꼴(IBM Plex Sans)을 따로 쓸지는 나중에 정한다.
- 소개 홈페이지(`www/`)도 이 글꼴을 쓴다 — 위의 네 파일에서 쪽에 나오는 글자만 잘라 웹용 파일로 만든 것이다. 잘라 낸 것은 고친 글꼴이라서,
  라이선스에 따라 이름을 'Relay Sans' · 'Relay Sans KR'로 바꾸고 라이선스 글을 쪽과 함께 내보낸다([`www/README.md`](../../www/README.md)의 '글꼴').
