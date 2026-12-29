# PickyRelay · 피키릴레이

내 폰의 문자·앱 알림을, **내가 고른 것만**, **내가 정한 서버로** 보내는 공개 소스 안드로이드 앱.
Forward only the SMS and app notifications you choose, to the server you choose. Open source, no login, no telemetry.

- 상태: 2026-12-19 시작 — 계획과 화면을 모두 정했고(2026-12-20), 코드는 읽기 · 보내기 · 레시피 · 서버 쪽(해석기 · 구글 시트 받는 쪽) · 모양 기부까지 만들었다(2026-12-23). 기부 받는 길(프로젝트 봇 · 익명 중계)은 열었고 시험 기부로 확인했다(2026-12-24 — 이름 없이 · 내 GitHub 이름으로). 실제 폰에서는 앱 알림(2026-12-25)과 문자(2026-12-28)를 읽어 보내는 데까지 확인했고, 구글 시트 받는 쪽도 실제 시트에서 확인했다(2026-12-28 — 열쇠를 넣은 시트만 아직). **플레이판(앱 알림만)이 구글 플레이에 열려 있다(첫 판 0.1.0 — 2026-12-28, 지금 판 0.1.1 — 2026-12-29. 한국에 먼저).** 직접 설치판(문자 + 앱 알림)은 아직 내놓지 않았다.
- 내놓는 곳: [구글 플레이](https://play.google.com/store/apps/details?id=io.github.pickyrelay.play)(앱 알림만 — 한국에 먼저 열었다) · GitHub · F-Droid(문자 + 앱 알림 — 아직).
- 앱을 만들어 서명하는 법 · 내려받은 앱이 이 코드로 만든 것인지 견주어 보는 법: [docs/내놓기.md](docs/내놓기.md) — 플레이판의 첫 판을 냈고(2026-12-28), 직접 설치판은 아직 한 번도 내놓지 않았다.
- 앱이 진짜인지 확인하려면: 폰에 깔린 앱의 지문(SHA-256)을 [AppVerifier](https://github.com/soupslurpr/AppVerifier) 같은 다른 앱으로 보고 아래와 견준다. 같으면 진짜다.
  - 구글 플레이에서 받은 앱(`io.github.pickyrelay.play`)
    - 안드로이드 16까지: `CF:D9:76:97:EF:5A:02:FD:D2:51:02:F5:16:55:3F:73:63:A0:4D:DA:85:8C:F0:5C:0B:69:71:CB:BE:DE:3B:D7`
    - 안드로이드 17부터: `F3:D6:9F:75:44:48:1D:84:A3:50:35:D8:A1:2E:61:C4:DC:63:EF:9A:80:D8:B9:23:27:00:0B:F2:4D:1C:AA:88`와 `5E:75:77:C6:7C:55:8F:72:BB:E3:42:F1:9A:45:CB:20:E1:B0:4F:CC:9B:AC:11:09:60:AD:57:C9:25:17:40:34` 둘
  - GitHub · F-Droid에서 받는 앱은 아직 내놓지 않았다.
- 라이선스: 코드는 Apache-2.0([LICENSE](LICENSE) · [NOTICE](NOTICE)). 레시피 자료([recipes/](recipes/README.md#라이선스))는 CC0 1.0 — 누구나 조건 없이 쓸 수 있다.
- **처음 오셨다면**: [docs/이어서-개발하기.md](docs/이어서-개발하기.md) — 지금 상태 · 읽는 순서 · 정해진 것 · 작업 순서
- 구상·설계(원본): [docs/구상.md](docs/구상.md)
- 화면: [docs/화면-설계.md](docs/화면-설계.md) · 화면에 쓰는 글: [docs/화면-글.md](docs/화면-글.md)
- 받는 서버를 만든다면: 보내는 모양과 서명 [contracts/](contracts/) · 받은 글을 다시 읽는 해석기(JavaScript · Python) [parsers/](parsers/) · 구글 시트로 받기 [receivers/google-sheets/](receivers/google-sheets/)
- 어느 은행 · 앱을 어디까지 읽나: [현황표](recipes/STATUS.md) · 레시피를 고치거나 더하려면 [recipes/](recipes/README.md)
- 홈페이지: <https://pickyrelay.github.io/pickyrelay/> — 날마다 새로 만드는 현황표 · 서명한 레시피 목록(2026-12-28부터). 만드는 곳은 [site/](site/README.md)
- 소개 홈페이지: <https://pickyrelay.com> — 앱을 처음 듣는 사람이 읽는 쪽. 나라마다 그 나라의 은행과 알림으로 따로 쓴다(미국 · 한국부터). 만드는 곳은 [www/](www/README.md)
- 모양 기부: 폰에서 나가는 글의 약속 [contracts/contribution.md](contracts/contribution.md) · GitHub 계정 없이 올리는 길(익명 중계) [relay/](relay/README.md)
- 보태려면: [CONTRIBUTING.md](CONTRIBUTING.md) — 보태는 길 · 보내기 전에 · 받지 않는 것. 누가 어떻게 정하나: [GOVERNANCE.md](GOVERNANCE.md)
- 보안 문제를 찾았다면: [SECURITY.md](SECURITY.md) — 누구나 보는 이슈 말고 따로 알리는 길
- 나라별 레시피 조사: [docs/reports/나라별 문자 알림 레시피 조사.md](docs/reports/나라별%20문자%20알림%20레시피%20조사.md)
