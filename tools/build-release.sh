#!/bin/sh
# 내놓는 판을 빈 상태에서 만든다 (docs/구상.md §8 · docs/내놓기.md).
#
#   tools/build-release.sh [<커밋이나 태그>] [<Gradle 옵션> …]
#
# 직접 설치판의 APK와 플레이판의 묶음(AAB)을 만들어 build/release/<버전>/ 에 둔다. 서명은 하지 않는다 — 직접 설치판은
# tools/sign-release.sh 가 관리자의 키로 서명한다. 누구나 이 명령으로 같은 파일을 만들어서, 내놓은 앱이 이 소스로 만든
# 것인지 견줄 수 있다: 같은 소스로 만든 APK는 글자 하나까지 같고, tools/release/apk.mjs 가 서명만 빼고 견준다.
# 내놓는 판은 코드를 줄여서 만든다(R8 — 이름이 짧게 바뀐다). 짧은 이름을 원래 이름으로 되돌리는 표(mapping)도 판마다 하나씩
# 함께 둔다 — 그 판에서 난 오류 기록을 읽으려면 그 판의 표가 있어야 한다.
#
# 하는 일:
#   1. 적어 준 커밋(없으면 지금 커밋)의 파일만 새 폴더에 꺼낸다. 커밋하지 않은 변경도, 전에 만들던 것도 들어가지 않는다.
#      쓰던 폴더에서 이어서 만들면 고친 파일만 다시 번역해서 화면 코드가 조금 달라진다(2026-12-23에 보았다 —
#      docs/이어서-개발하기.md 의 '내놓는 판').
#   2. 그 폴더에서 두 판을 하나씩 만든다. 만들어 둔 결과를 쓰지도 남기지도 않고(--no-build-cache), 한 번에 한 가지 일만
#      한다(--max-workers=1) — 코틀린 번역이 한꺼번에 돌면 메모리가 작은 컴퓨터에서 끝나지도 걸리지도 않고 멈춘다.
#      직접 설치판을 먼저 만든다: 그 판은 아무것도 만들어져 있지 않은 폴더에서 만들어진다.
#   3. 만든 APK에 적힌 패키지 이름 · 버전이 그 커밋에 적힌 것과 같은지, 서명이 하나도 없는지 본다.
#   4. 파일을 build/release/<버전>/ 으로 옮기고, 어느 커밋으로 만들었는지와 파일마다의 크기 · 지문(SHA-256)을 적어 둔다.
#
# 있어야 하는 것: git · node · 안드로이드 SDK(ANDROID_HOME, 없으면 local.properties 의 sdk.dir). 빈 자리가 3GB는 있어야 한다.
# 새 폴더는 끝나면(걸려도) 지운다.
set -eu

# 공식 앱의 브랜드. 전용 앱(brands/<이름>/)은 이 줄을 자기 이름으로 바꾼다.
brand=default

root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd -P)
cd "$root"

commit=HEAD
case "${1:-}" in
  '' | -*) ;;
  *)
    commit=$1
    shift
    ;;
esac

for tool in git node; do
  if ! command -v "$tool" >/dev/null 2>&1; then
    echo "$tool 이(가) 없습니다. 깐 뒤에 다시 실행해 주세요." >&2
    exit 2
  fi
done
if ! git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  echo "git 저장소가 아닙니다. 내놓는 판은 커밋 하나를 꺼내서 만듭니다 — git으로 받은 폴더에서 실행해 주세요." >&2
  exit 2
fi
if ! sha=$(git rev-parse --verify --quiet "$commit^{commit}"); then
  echo "커밋을 찾지 못했습니다: $commit" >&2
  exit 2
fi

sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
if [ -z "$sdk" ] && [ -f local.properties ]; then
  sdk=$(sed -n 's/^sdk\.dir=//p' local.properties | tail -n 1)
fi
if [ -z "$sdk" ] || [ ! -d "$sdk/build-tools" ]; then
  echo "안드로이드 SDK를 찾지 못했습니다. ANDROID_HOME 을 정하거나 local.properties 에 sdk.dir 을 적어 주세요." >&2
  exit 2
fi
# APK에 적힌 이름과 버전을 읽는 도구. 깔려 있는 것 가운데 가장 새 판의 것을 쓴다.
aapt2=
for version in $(ls "$sdk/build-tools" | sort -t. -k1,1n -k2,2n -k3,3n); do
  if [ -x "$sdk/build-tools/$version/aapt2" ]; then
    aapt2="$sdk/build-tools/$version/aapt2"
  fi
done
if [ -z "$aapt2" ]; then
  echo "안드로이드 SDK에 빌드 도구(build-tools)가 없습니다: $sdk/build-tools" >&2
  exit 2
fi

Brand=$(printf '%s' "$brand" | awk '{ print toupper(substr($0, 1, 1)) substr($0, 2) }')

# 프로젝트 폴더 밖에 만들고, 끝나면(걸려도) 지운다.
work=$(mktemp -d "${TMPDIR:-/tmp}/pickyrelay-release.XXXXXX")
finished=0
cleanup() {
  trap '' INT TERM
  if [ "$finished" != 1 ]; then
    # 멈추게 했거나 걸렸으면, 이 폴더에서 띄운 Gradle이 아직 꺼지는 중일 수 있다. 꺼질 때까지 기다린다(20초까지).
    waited=0
    while pgrep -f "$work" >/dev/null 2>&1 && [ "$waited" -lt 20 ]; do
      sleep 1
      waited=$((waited + 1))
    done
  fi
  # 꺼지는 중인 Gradle이 지운 뒤에 파일을 다시 쓸 수 있어서, 남아 있으면 몇 번 더 지운다.
  tries=0
  while [ -e "$work" ] && [ "$tries" -lt 5 ]; do
    rm -rf "$work" 2>/dev/null || true
    if [ "$finished" != 1 ]; then
      sleep 1
    fi
    tries=$((tries + 1))
  done
  if [ -e "$work" ]; then
    echo "새 폴더를 다 지우지 못했습니다. 지워 주세요: $work" >&2
  fi
}
trap cleanup EXIT
trap 'exit 130' INT TERM

free_kb=$(df -Pk "$work" | awk 'NR == 2 { print $4 }')
if [ "$free_kb" -lt $((3 * 1024 * 1024)) ]; then
  echo "빈 자리가 모자랍니다: $((free_kb / 1024))MB 남았습니다($work 이 있는 디스크). 3GB는 있어야 합니다 — 끝나면 지웁니다." >&2
  exit 1
fi

echo "1/4 커밋 $(git rev-parse --short "$sha")의 파일을 새 폴더에 꺼냅니다…"
if [ -n "$(git status --porcelain --untracked-files=no)" ]; then
  echo "    알림: 커밋하지 않은 변경이 있습니다. 그 변경은 들어가지 않습니다 — 커밋에 든 것만으로 만듭니다."
fi
source="$work/source"
mkdir "$source"
git archive --format=tar "$sha" | tar -xf - -C "$source"
# 꺼내다가 끊기면 모자란 채로 만들게 된다. 그 커밋의 파일 수와 꺼낸 파일 수를 견준다.
want=$(git ls-tree -r --name-only "$sha" | wc -l | tr -d ' ')
have=$(find "$source" \( -type f -o -type l \) | wc -l | tr -d ' ')
if [ "$want" != "$have" ] || [ ! -x "$source/gradlew" ]; then
  echo "파일을 다 꺼내지 못했습니다(커밋에 ${want}개, 꺼낸 것 ${have}개). 빈 자리를 확인하고 다시 실행해 주세요." >&2
  exit 1
fi

# 버전과 패키지 이름은 그 커밋에 적힌 것을 읽는다.
version_name=$(sed -n 's/^ *versionName = "\([^"]*\)" *$/\1/p' "$source/app/build.gradle.kts")
version_code=$(sed -n 's/^ *versionCode = \([0-9][0-9]*\) *$/\1/p' "$source/app/build.gradle.kts")
package=$(node -e 'process.stdout.write(String(JSON.parse(require("node:fs").readFileSync(process.argv[1], "utf8")).applicationId?.direct ?? ""))' "$source/brands/$brand/brand.json") || package=
case "$version_name" in
  '' | *[!0-9A-Za-z.+-]* | *'
'*)
    echo "버전 이름을 읽지 못했습니다(app/build.gradle.kts 의 versionName). 한 줄로, 글자 · 숫자 · 점 · + · - 만 써서 적어 주세요." >&2
    exit 1
    ;;
esac
case "$version_code" in
  '' | *[!0-9]*)
    echo "버전 코드를 읽지 못했습니다(app/build.gradle.kts 의 versionCode)." >&2
    exit 1
    ;;
esac
case "$package" in
  '' | *[!0-9A-Za-z._]*)
    echo "직접 설치판의 패키지 이름을 읽지 못했습니다(brands/$brand/brand.json 의 applicationId.direct)." >&2
    exit 1
    ;;
esac

# 새 폴더에서, 일이 끝나면 꺼지는 Gradle로, 만들어 둔 결과를 쓰지도 남기지도 않고, 한 번에 한 가지 일만 한다.
build() {
  (cd "$source" && ANDROID_HOME="$sdk" ANDROID_SDK_ROOT="$sdk" ./gradlew --no-daemon --no-build-cache --no-configuration-cache --max-workers=1 "$@")
}

echo "2/4 직접 설치판을 만듭니다(버전 $version_name). 몇 분 걸립니다…"
if ! build "$@" ":app:assembleDirect${Brand}Release"; then
  echo >&2
  echo "빌드가 걸렸습니다. 위에 나온 까닭을 고친 뒤 다시 실행해 주세요." >&2
  exit 1
fi
echo "3/4 플레이판의 묶음을 만듭니다. 몇 분 걸립니다…"
if ! build "$@" ":app:bundlePlay${Brand}Release"; then
  echo >&2
  echo "빌드가 걸렸습니다. 위에 나온 까닭을 고친 뒤 다시 실행해 주세요." >&2
  exit 1
fi

apk="$source/app/build/outputs/apk/direct$Brand/release/app-direct-$brand-release-unsigned.apk"
bundle="$source/app/build/outputs/bundle/play${Brand}Release/app-play-$brand-release.aab"
# 줄이기(R8)가 남긴 이름표. 플레이판의 것은 묶음 안에도 들어 있다(구글 플레이가 오류 기록을 읽을 때 쓴다).
apk_map="$source/app/build/outputs/mapping/direct${Brand}Release/mapping.txt"
bundle_map="$source/app/build/outputs/mapping/play${Brand}Release/mapping.txt"
for made in "$apk" "$bundle" "$apk_map" "$bundle_map"; do
  if [ ! -s "$made" ]; then
    echo "빌드는 끝났는데 파일이 없습니다: ${made#"$source/"}" >&2
    echo "안드로이드 빌드 도구가 파일을 두는 자리가 바뀌었을 수 있습니다. 이 스크립트의 파일 이름을 고쳐야 합니다." >&2
    exit 1
  fi
done

echo "4/4 만든 파일을 살펴보고 옮깁니다…"
badging=$("$aapt2" dump badging "$apk" | sed -n '1p')
case "$badging" in
  "package: name='$package' versionCode='$version_code' versionName='$version_name' "*) ;;
  *)
    echo "APK에 적힌 이름이나 버전이 그 커밋에 적힌 것과 다릅니다." >&2
    echo "  적힌 것: $package · 버전 코드 $version_code · 버전 이름 $version_name" >&2
    echo "  APK   : $badging" >&2
    exit 1
    ;;
esac
if ! node "$root/tools/release/apk.mjs" unsigned "$apk"; then
  echo "방금 만든 APK에 서명이 들어 있습니다. 빌드 파일에 서명 설정이 생겼는지 보아 주세요 — 서명은 tools/sign-release.sh 가 합니다." >&2
  exit 1
fi

out="$root/build/release/$version_name"
rm -rf "$out"
mkdir -p "$out"
unsigned_name="pickyrelay-$version_name-unsigned.apk"
bundle_name="pickyrelay-$version_name-play-unsigned.aab"
apk_map_name="pickyrelay-$version_name-mapping.txt"
bundle_map_name="pickyrelay-$version_name-play-mapping.txt"
cp "$apk" "$out/$unsigned_name"
cp "$bundle" "$out/$bundle_name"
cp "$apk_map" "$out/$apk_map_name"
cp "$bundle_map" "$out/$bundle_map_name"
{
  echo "commit $sha"
  echo "package $package"
  echo "versionCode $version_code"
  echo "versionName $version_name"
  (cd "$out" && node "$root/tools/release/apk.mjs" digest "$unsigned_name" "$bundle_name" "$apk_map_name" "$bundle_map_name")
} > "$out/built-from.txt"

finished=1
tag=$(git tag --points-at "$sha" | tr '\n' ' ')
echo
echo "다 됐습니다: build/release/$version_name/"
echo "  커밋 $sha${tag:+ (태그: ${tag% })}"
sed -n 's/^\([0-9a-f]\{64\}\)  \([0-9]*\)  \(.*\)$/  \3\
      크기 \2 바이트 · SHA-256 \1/p' "$out/built-from.txt"
echo "서명은 하지 않았습니다. 직접 설치판은 tools/sign-release.sh <키 파일> 로 서명합니다."
