#!/bin/sh
# 스토어에 올릴 화면 사진과 대표 그림을 다시 찍어 제자리에 둔다 (fastlane/README.md).
#
#   tools/store-shots.sh [<Gradle 옵션> …]
#
# 사진은 손으로 찍지 않는다 — 시험(app/src/test/kotlin/io/github/pickyrelay/shots/StoreShotsTest.kt)이 진짜 앱에 하루치
# 예시를 채워서 찍는다. 화면이나 글을 바꾸었으면 이 명령을 다시 실행하고, 달라진 사진을 눈으로 본 뒤에 커밋한다.
#
# 직접 설치판과 플레이판을 하나씩 찍어서 스토어마다의 폴더에 둔다:
#   직접 설치판 → fastlane/metadata/android/<언어>/images/   F-Droid가 읽는 자리
#   플레이판    → fastlane/metadata/play/<언어>/images/      구글 플레이에 올릴 것
#
# - 한꺼번에 돌리지 않는다. 메모리가 작은 컴퓨터에서 멈춘다.
# - 찍은 지 얼마 안 되었어도 다시 찍는다(--rerun). 사진은 Gradle이 챙기는 결과물이 아니어서, 지워져 있어도 Gradle은
#   '할 일 없음'으로 넘어간다.
# - 눈으로 보아 같은 사진은 있던 파일을 그대로 둔다. 바뀐 것이 없는데 파일만 달라지는 일이 없다.
#
# 크기 · 장수가 스토어의 규칙에 맞는지는 tools/release 의 시험이 본다(cd tools/release && node --test).
# 있어야 하는 것: 앱을 빌드할 때와 같다 — JDK 17과 안드로이드 SDK.
set -eu

# 공식 앱의 브랜드. 전용 앱(brands/<이름>/)은 이 줄을 자기 이름으로 바꾼다.
brand=default

root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd -P)
cd "$root"

# 첫 글자만 대문자로: default → Default (Gradle의 일 이름에 들어간다).
capital() {
  printf '%s' "$1" | awk '{ print toupper(substr($0, 1, 1)) substr($0, 2) }'
}

# shoot <판> <fastlane/metadata 아래의 폴더> [<Gradle 옵션> …]
shoot() {
  edition=$1
  place=$2
  shift 2
  echo "== $edition 판의 사진을 찍습니다 → fastlane/metadata/$place =="
  ./gradlew ":app:test$(capital "$edition")$(capital "$brand")DebugUnitTest" --rerun \
    --tests 'io.github.pickyrelay.shots.StoreShotsTest' "-Ppickyrelay.store=$root/fastlane/metadata/$place" "$@"
}

shoot direct android "$@"
shoot play play "$@"

echo "다 찍었습니다. 달라진 사진이 있으면 눈으로 본 뒤에 커밋해 주세요: git status fastlane"
