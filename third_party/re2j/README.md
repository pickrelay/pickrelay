# RE2/J

*In English: RE2/J, the regular expression library of the app, by Google, under a BSD-style license (`LICENSE`). This page is in Korean.*

앱의 은행 규칙이 쓰는 정규식 라이브러리다(`app/src/main/kotlin/io/github/pickyrelay/bank/`의 `BankRules.kt` · `RuleBook.kt` · `RuleRegex.kt`).
안드로이드에 든 정규식과 달리 글 길이에 비례하는 시간 안에 끝나서(선형 시간), 받은 글이 길거나 이상해도 읽기가 멈추지 않는다.
약속(`contracts/`)의 시험도 레시피의 정규식이 RE2 문법인지 이것으로 읽어 본다.

- 만든 곳: Google (`https://github.com/google/re2j`) — Go로 쓴 RE2(Russ Cox)를 자바로 옮긴 것
- 판: 1.9 (`com.google.re2j:re2j:1.9`, 판 번호는 `gradle/libs.versions.toml`)
- 라이선스: Go와 같은 BSD 방식 라이선스 — 이 폴더의 `LICENSE`

## 왜 라이선스 글을 여기에 두나

이 라이선스는 바이너리로 나눠 줄 때 저작권 고지와 라이선스 글을 함께 주라고 한다(두 번째 조항).
그런데 Maven Central에 있는 `re2j-1.9.jar`에는 라이선스 파일이 들어 있지 않다.
그래서 re2j 저장소의 `LICENSE`를 이 폴더에 한 글자도 바꾸지 않고 옮겨 두었고, 빌드가 이 파일을 앱의
`assets/licenses/re2j.txt`로 넣는다(`build-logic/src/main/java/io/github/pickyrelay/buildlogic/CopyLicenseTextsTask.java`).
저장소 맨 위의 `NOTICE`에도 적었다.

## 알아 둘 것

- re2j 판을 올리면 새 판의 `LICENSE`가 이 파일과 같은지 보고, 다르면 이 파일을 바꾼다.
