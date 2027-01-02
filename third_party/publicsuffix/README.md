# Public Suffix List (공개 접미사 목록)

*In English: the Public Suffix List, which the library OkHttp puts into the app, under the Mozilla Public License 2.0. This page is in Korean.*

주소의 어디까지가 한 사이트인지(예: `shop.example.co.kr`에서 `co.kr`은 누구나 쓰는 끝자리) 가리는 목록이다.
서버로 보낼 때 쓰는 OkHttp가 쿠키의 도메인 같은 것을 가릴 때 쓴다.

이 폴더에는 목록 파일이 없다. OkHttp의 `okhttp-android` 5.4.0이 목록을 `assets/PublicSuffixDatabase.list`로 싣고 와서,
앱에 그대로 들어간다.

- 만든 곳: Public Suffix List 프로젝트 (`https://publicsuffix.org/`)
- 원본: `https://publicsuffix.org/list/`
- 라이선스: Mozilla Public License 2.0 — 전문은 `https://mozilla.org/MPL/2.0/`

## 앱이 알리는 것

MPL 2.0은 받는 사람에게 이 라이선스로 나온 것이라는 것과 원본이 있는 곳을 알리라고 한다.
그래서 빌드가 아래 고지를 앱의 `assets/licenses/publicsuffix.txt`로 넣는다
(`build-logic/src/main/java/io/github/pickyrelay/buildlogic/CopyLicenseTextsTask.java`). 저장소 맨 위의 `NOTICE`에도 적었다.

> OkHttp, the library this app sends with, puts the Public Suffix List into the app as PublicSuffixDatabase.list.
> The list is subject to the terms of the Mozilla Public License, v. 2.0. A copy of the licence is at
> https://mozilla.org/MPL/2.0/. The source of the list is at https://publicsuffix.org/list/.

## 알아 둘 것

- OkHttp 판을 바꾸면 이 목록이 여전히 앱에 들어가는지, 파일 이름과 라이선스가 같은지 보고, 이 글과 `NOTICE`를 고친다.
