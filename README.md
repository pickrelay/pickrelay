# PickyRelay · 피키릴레이

내 폰의 문자·앱 알림을, **내가 고른 것만**, **내가 정한 서버로** 보내는 공개 소스 안드로이드 앱.
Forward only the SMS and app notifications you choose, to the server you choose. Open source, no login, no telemetry.

- 상태: 2026-12-19 시작 — 계획과 화면을 모두 정했고(2026-12-20), 코드는 읽기 · 보내기 · 레시피 · 서버 쪽(해석기 · 구글 시트 받는 쪽) · 모양 기부까지 만들었다(2026-12-23). 기부 받는 길(프로젝트 봇 · 익명 중계)은 열었고 시험 기부로 확인했다(2026-12-24 — 이름 없이 · 내 GitHub 이름으로). 실제 폰에서는 앱 알림(2026-12-25)과 문자(2026-12-28)를 읽어 보내는 데까지 확인했고, 구글 시트 받는 쪽도 실제 시트에서 확인했다(2026-12-28 — 열쇠를 넣은 시트만 아직). **구글 플레이에 열려 있다(첫 판 0.1.0 — 2026-12-28, 지금 판 0.2.0 — 2026-12-30부터 문자도 읽는다. 한국에 먼저).**
- 내놓는 곳: [구글 플레이](https://play.google.com/store/apps/details?id=io.github.pickyrelay.play)(문자 + 앱 알림 — 한국에 먼저 열었다). 내놓는 앱은 이것 하나다.
- **직접 빌드해서 쓰려면**: 아래 [직접 빌드하기](#직접-빌드하기) — GitHub에는 앱 파일(APK)을 내놓지 않았다.
- 앱을 만들어 서명하는 법 · 내려받은 앱이 이 코드로 만든 것인지 견주어 보는 법: [docs/내놓기.md](docs/내놓기.md)
- 앱이 진짜인지 확인하려면: 폰에 깔린 앱의 지문(SHA-256)을 [AppVerifier](https://github.com/soupslurpr/AppVerifier) 같은 다른 앱으로 보고 아래와 견준다. 같으면 진짜다.
  - 구글 플레이에서 받은 앱(`io.github.pickyrelay.play`)
    - 안드로이드 16까지: `CF:D9:76:97:EF:5A:02:FD:D2:51:02:F5:16:55:3F:73:63:A0:4D:DA:85:8C:F0:5C:0B:69:71:CB:BE:DE:3B:D7`
    - 안드로이드 17부터: `F3:D6:9F:75:44:48:1D:84:A3:50:35:D8:A1:2E:61:C4:DC:63:EF:9A:80:D8:B9:23:27:00:0B:F2:4D:1C:AA:88`와 `5E:75:77:C6:7C:55:8F:72:BB:E3:42:F1:9A:45:CB:20:E1:B0:4F:CC:9B:AC:11:09:60:AD:57:C9:25:17:40:34` 둘
  - GitHub · F-Droid에는 앱을 내놓지 않았다.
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

## 직접 빌드하기

JDK 17과 안드로이드 SDK가 있어야 한다(SDK는 안드로이드 스튜디오를 깔면 함께 깔린다).
SDK가 있는 폴더를 환경 변수 `ANDROID_HOME`에 적어 두고 이렇게 한다.

```bash
git clone https://github.com/pickyrelay/pickyrelay.git
cd pickyrelay
./gradlew :app:assembleDirectDefaultDebug
```

만든 앱은 `app/build/outputs/apk/directDefault/debug/app-direct-default-debug.apk`다. 폰으로 옮겨서 누르면 깔린다.
윈도우에서는 `./gradlew` 대신 `gradlew.bat`를 쓴다(맥과 리눅스에서만 해 보았다).

- 알림 읽기가 눌리지 않으면: 폰 설정에서 이 앱의 '앱 정보'를 열고, 오른쪽 위 점 세 개 → '제한된 설정 허용'을 누른다.
- 구글 플레이에서 받은 앱과는 다른 앱으로 깔린다. 둘 다 켜 두면 같은 문자가 두 번 가므로 하나만 켜 둔다.
- 이렇게 만든 것은 시험판이다('피키릴레이 화면 목록'이라는 아이콘이 하나 더 생긴다). 오래 쓸 앱은 내 키로 서명해서 만든다 — [docs/내놓기.md](docs/내놓기.md).

### 고쳐서 내 앱으로 배포하려면

1. `brands/myapp/`처럼 새 폴더를 만들고, 그 안의 `brand.json`에 내 앱의 이름과 패키지 이름을 적는다 —
   [가장 짧은 예](contracts/brand/examples/valid/smallest.json)를 복사해서 시작한다(`id`는 폴더 이름과 같아야 한다). 나머지 칸은 [여기](contracts/README.md#전용-앱이-알아-둘-것-brand)에 적혀 있다.
   아이콘은 `brands/default/icon/` 폴더를 그 안에 복사한 뒤 내 그림으로 바꾼다.
2. 폴더 이름을 넣어서 만든다 — `./gradlew :app:assembleDirectMyappDebug`.
3. 개인정보 처리방침은 내 것으로 쓴다. 앱 안의 글은 [docs/화면-글.md](docs/화면-글.md)의 `policy_`로 시작하는 줄이다.
4. 배포할 파일은 `tools/build-release.sh`로 만든다 — 그 파일의 `brand=default` 줄을 내 폴더 이름으로 바꾸고, 바꾼 것을 커밋한 뒤에 돌린다.
   내 키를 만들어 서명하는 차례는 [docs/내놓기.md](docs/내놓기.md)에 있다. 구글 플레이에 올리려면 문자 권한 심사를 따로 받아야 한다.
