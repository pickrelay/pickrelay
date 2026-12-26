#!/bin/sh
# 직접 설치판의 APK에 관리자의 키로 서명한다 (docs/내놓기.md · docs/구상.md §8).
#
#   tools/sign-release.sh <키 파일>
#
# tools/build-release.sh 가 지금 커밋으로 만들어 둔 서명 없는 APK(build/release/<버전>/)에 서명해서, 그 옆에
# pickyrelay-<버전>.apk 를 만든다. 어디에도 올리지 않는다.
# 키 파일은 비밀번호가 걸린 채로 USB 메모리에 있는 것을 그대로 가리킨다. 이 컴퓨터로 복사하지 않는다.
# 비밀번호는 안드로이드의 서명 도구(apksigner)가 직접 묻는다 — 이 스크립트도 빌드도 비밀번호나 키를 읽거나 적어 두지 않는다.
#
# 하는 일:
#   1. 만들어 둔 파일이 지금 커밋으로 만든 것이고, 만든 뒤에 바뀌지 않았는지 본다.
#   2. 서명한다. 서명은 두 방식만 넣는다 — v2(안드로이드 7부터 읽는다)와 v3(9부터). 가장 옛 방식(v1)은 앱 안에 파일을
#      더하고, 이 앱이 도는 폰(안드로이드 8부터)에는 필요 없어서 넣지 않는다.
#   3. 서명한 파일이 '서명 없는 파일 + 서명'인지 본다(tools/release/apk.mjs). 서명 도구가 다른 곳을 한 글자라도 바꿨으면
#      파일을 내놓지 않는다 — 그런 파일은 남이 같은 소스로 다시 만들어 견줄 수 없고, F-Droid도 내주지 않는다.
#   4. 폰이 받아들일 서명인지 확인하고, 앱 지문과 파일의 크기 · 지문(SHA-256)을 보여 준다.
#
# 있어야 하는 것: git · node · 자바 · 안드로이드 SDK의 빌드 도구(ANDROID_HOME, 없으면 local.properties 의 sdk.dir).
set -eu

if [ "$#" -ne 1 ]; then
  echo "쓰는 법: tools/sign-release.sh <키 파일>" >&2
  exit 2
fi
key=$1
if [ ! -f "$key" ]; then
  echo "키 파일이 없습니다: $key (USB 메모리를 꽂았는지 확인해 주세요)" >&2
  exit 2
fi
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd -P)
key_dir=$(CDPATH= cd -- "$(dirname -- "$key")" && pwd -P)
key="$key_dir/$(basename -- "$key")"
case "$key_dir/" in
  "$root"/*)
    echo "키 파일이 저장소 폴더 안에 있습니다: $key" >&2
    echo "앱 서명 키는 저장소에도 이 컴퓨터에도 두지 않습니다. USB 메모리에 있는 파일을 가리켜 주세요." >&2
    exit 2
    ;;
esac

# 자바는 화면에 바로 쓸 수 있을 때만, 넣는 비밀번호를 가려 준다. 이 명령의 결과를 파일이나 다른 프로그램으로 돌려 놓으면
# 넣는 글자가 화면에 그대로 보인다(2026-12-25에 보았다). 그럴 때는 묻기 전에 멈춘다.
if [ -t 0 ] && [ ! -t 1 ]; then
  echo "이 명령의 결과를 파일이나 다른 프로그램으로 돌리면(> · |) 비밀번호를 넣을 때 글자가 화면에 보입니다." >&2
  echo "돌리지 말고 그대로 실행해 주세요." >&2
  exit 2
fi

cd "$root"

for tool in git node java; do
  if ! command -v "$tool" >/dev/null 2>&1; then
    echo "$tool 이(가) 없습니다. 깐 뒤에 다시 실행해 주세요. 서명은 하지 않았습니다." >&2
    exit 2
  fi
done

sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
if [ -z "$sdk" ] && [ -f local.properties ]; then
  sdk=$(sed -n 's/^sdk\.dir=//p' local.properties | tail -n 1)
fi
if [ -z "$sdk" ] || [ ! -d "$sdk/build-tools" ]; then
  echo "안드로이드 SDK를 찾지 못했습니다. ANDROID_HOME 을 정하거나 local.properties 에 sdk.dir 을 적어 주세요." >&2
  exit 2
fi
# 서명 도구(apksigner)는 빌드 도구 34의 것을 먼저 찾는다. 35부터는 시키지 않으면 서명하면서 앱 안의 파일 자리를 옮겨서, 같은
# 소스로 다시 만든 파일과 견줄 수 없는 앱이 나온다 — F-Droid가 34를 쓰라고 적어 둔 까닭이다(https://f-droid.org/docs/Reproducible_Builds/).
# 34가 없으면 가장 새 판에 '자리를 그대로 두라'(--alignment-preserved)고 시킨다. 2026-12-25에 35.0.0으로 해 보니 그렇게 시키면
# 34.0.0이 만든 것과 글자 하나까지 같은 파일이 나왔다. 어느 쪽이든 아래 3번에서 다시 확인한다.
tools_version=
for version in $(ls "$sdk/build-tools" | sort -t. -k1,1n -k2,2n -k3,3n); do
  if [ -x "$sdk/build-tools/$version/apksigner" ]; then
    case "$tools_version" in
      34.*) ;;
      *) tools_version=$version ;;
    esac
    case "$version" in
      34.*) tools_version=$version ;;
    esac
  fi
done
if [ -z "$tools_version" ]; then
  echo "안드로이드 SDK에 서명 도구(apksigner)가 없습니다: $sdk/build-tools" >&2
  exit 2
fi
apksigner="$sdk/build-tools/$tools_version/apksigner"

# 버전은 지금 커밋에 적힌 것을 읽는다(커밋하지 않은 변경은 보지 않는다).
head=$(git rev-parse --verify HEAD)
version_name=$(git show "$head:app/build.gradle.kts" | sed -n 's/^ *versionName = "\([^"]*\)" *$/\1/p')
case "$version_name" in
  '' | *[!0-9A-Za-z.+-]* | *'
'*)
    echo "버전 이름을 읽지 못했습니다(app/build.gradle.kts 의 versionName)." >&2
    exit 1
    ;;
esac
out="build/release/$version_name"
record="$out/built-from.txt"
unsigned_name="pickyrelay-$version_name-unsigned.apk"
signed_name="pickyrelay-$version_name.apk"
unsigned="$out/$unsigned_name"
signed="$out/$signed_name"

echo "1/4 만들어 둔 파일을 살펴봅니다…"
if [ ! -f "$record" ] || [ ! -f "$unsigned" ]; then
  echo "버전 $version_name 의 서명 없는 APK가 없습니다. 먼저 tools/build-release.sh 를 실행해 주세요. 서명은 하지 않았습니다." >&2
  exit 1
fi
built=$(sed -n 's/^commit \([0-9a-f]*\)$/\1/p' "$record")
if [ "$built" != "$head" ]; then
  echo "만들어 둔 파일은 지금 커밋의 것이 아닙니다." >&2
  echo "  만든 커밋: ${built:-알 수 없음}" >&2
  echo "  지금 커밋: $head" >&2
  echo "tools/build-release.sh 를 다시 실행한 뒤에 서명해 주세요. 서명은 하지 않았습니다." >&2
  exit 1
fi
line=$(cd "$out" && node "$root/tools/release/apk.mjs" digest "$unsigned_name")
if ! grep -q -x -F -- "$line" "$record"; then
  echo "서명 없는 APK가 만든 뒤에 바뀌었습니다($unsigned). tools/build-release.sh 를 다시 실행해 주세요. 서명은 하지 않았습니다." >&2
  exit 1
fi
if ! node tools/release/apk.mjs unsigned "$unsigned"; then
  echo "만들어 둔 APK에 이미 서명이 들어 있습니다. tools/build-release.sh 를 다시 실행해 주세요." >&2
  exit 1
fi

# 전에 서명한 것은 먼저 지운다: 중간에 멈추면 내놓을 파일이 남아 있지 않아야 한다.
rm -f "$signed" "$signed.idsig"

echo "2/4 서명합니다. 키 파일의 비밀번호를 묻습니다(Keystore password — 입력한 글자는 보이지 않습니다)."
set -- sign --ks "$key" --v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled true --v4-signing-enabled false
if "$apksigner" sign --help 2>&1 | grep -q -- '--alignment-preserved'; then
  set -- "$@" --alignment-preserved true
fi
# 서명 도구는 걸리면 까닭 한 줄 뒤에 자바의 긴 줄들을 붙인다. 그 줄들은 빼고 까닭만 보여 준다.
# (비밀번호를 묻는 글은 이 길로 나오지 않는다 — 터미널에 바로 나온다.)
errors=$(mktemp "${TMPDIR:-/tmp}/pickyrelay-sign.XXXXXX")
trap 'rm -f "$errors"' EXIT
trap 'exit 130' INT TERM
if ! "$apksigner" "$@" --out "$signed" "$unsigned" 2>"$errors"; then
  rm -f "$signed" "$signed.idsig"
  grep -v -e '^[[:space:]]*at ' -e '^[[:space:]]*\.\.\. [0-9]* more$' "$errors" >&2 || true
  echo >&2
  echo "서명하지 못했습니다(비밀번호가 틀렸을 수 있습니다): $key" >&2
  echo "내놓을 파일은 만들지 않았습니다. 다시 실행해 주세요." >&2
  exit 1
fi
cat "$errors" >&2

echo "3/4 서명 말고는 한 글자도 바뀌지 않았는지 봅니다…"
if ! kinds=$(node tools/release/apk.mjs same "$unsigned" "$signed"); then
  rm -f "$signed" "$signed.idsig"
  echo >&2
  echo "서명한 파일이 '서명 없는 파일 + 서명'이 아닙니다(빌드 도구 $tools_version 의 apksigner). 내놓을 파일은 지웠습니다." >&2
  case "$tools_version" in
    34.*) echo "이 판의 서명 도구는 다른 곳을 바꾸지 않는 것을 확인한 판입니다. 위에 나온 까닭(not the same: …)을 붙여 이슈로 알려 주세요." >&2 ;;
    *) echo "안드로이드 SDK에 빌드 도구 34.0.0을 깐 뒤 다시 실행해 주세요 — 그 판의 서명 도구는 다른 곳을 바꾸지 않습니다." >&2 ;;
  esac
  exit 1
fi

echo "4/4 폰이 받아들일 서명인지 확인합니다…"
if ! certs=$("$apksigner" verify --print-certs "$signed"); then
  rm -f "$signed" "$signed.idsig"
  echo >&2
  echo "서명이 확인되지 않습니다. 내놓을 파일은 지웠습니다." >&2
  exit 1
fi
print=$(printf '%s\n' "$certs" | sed -n 's/^Signer #1 certificate SHA-256 digest: \([0-9a-f]\{64\}\)$/\1/p')
if [ "${#print}" -ne 64 ] || printf '%s\n' "$certs" | grep -q '^Signer #2 '; then
  rm -f "$signed" "$signed.idsig"
  echo >&2
  echo "서명한 키가 하나가 아니거나, 서명 도구가 알려 주는 모양이 바뀌었습니다. 내놓을 파일은 지웠습니다:" >&2
  printf '%s\n' "$certs" >&2
  exit 1
fi
# 사람이 견주는 모양으로: 대문자 두 글자씩, 쌍점으로 나눠서.
shown=$(printf '%s' "$print" | tr 'abcdef' 'ABCDEF' | sed 's/../&:/g; s/:$//')
digest=$(cd "$out" && node "$root/tools/release/apk.mjs" digest "$signed_name")

echo
echo "다 됐습니다: $signed"
echo "  크기 $(printf '%s' "$digest" | cut -d' ' -f3) 바이트 · SHA-256 $(printf '%s' "$digest" | cut -d' ' -f1)"
echo "  서명: ${kinds#same: } (빌드 도구 $tools_version) — 서명만 빼면 서명 없는 파일과 글자 하나까지 같습니다."
echo "  앱 지문(서명한 키의 지문):"
echo "  $shown"
echo
echo "앱 지문이 홈페이지에 적어 둔 것과 같은지 꼭 견주어 보세요. 다른 키로 서명한 판은 이미 깔린 앱 위에 깔리지 않습니다."
echo "이제 USB 메모리를 뽑아도 됩니다. 이 스크립트는 파일을 어디에도 올리지 않습니다."
