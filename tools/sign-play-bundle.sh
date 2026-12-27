#!/bin/sh
# 플레이판의 묶음(AAB)에 관리자의 키로 서명한다 (docs/내놓기.md · docs/구상.md §8의 5).
#
#   tools/sign-play-bundle.sh <키 파일>
#
# tools/build-release.sh 가 지금 커밋으로 만들어 둔 서명 없는 묶음(build/release/<버전>/)에 서명해서, 그 옆에
# pickyrelay-<버전>-play.aab 를 만든다. 어디에도 올리지 않는다 — 구글 플레이에는 이 파일을 Play Console에서 올린다.
#
# 구글 플레이는 서명하지 않은 묶음을 받지 않는다. 여기서 넣는 서명은 '이 묶음을 올린 사람이 누구인지'를 구글에 보이는
# 것이다(구글은 이 키를 '업로드 키'라고 부른다). 처음 올린 묶음에 서명한 키가 그 앱의 업로드 키가 되고, 그 뒤로는 같은
# 키로 서명한 묶음만 받는다. 폰에 깔리는 앱의 서명은 구글이 묶음에서 APK를 만들면서 따로 한다(Play 앱 서명).
#
# 키 파일과 비밀번호는 tools/sign-release.sh 와 똑같이 다룬다: 비밀번호가 걸린 채로 USB 메모리에 있는 파일을 그대로
# 가리키고, 이 컴퓨터로 복사하지 않는다. 비밀번호는 자바의 서명 도구(jarsigner)가 직접 묻는다 — 이 스크립트도 빌드도
# 비밀번호나 키를 읽거나 적어 두지 않는다.
#
# 하는 일:
#   1. 만들어 둔 묶음이 지금 커밋으로 만든 것이고, 만든 뒤에 바뀌지 않았는지 본다.
#   2. 서명한다. 묶음은 APK와 달리 가장 옛 방식(JAR 방식)으로만 서명한다 — 서명 도구가 묶음을 새로 쓰면서 파일 셋
#      (파일마다의 지문을 적은 목록 · 그 목록에 서명한 것 · 서명)을 더한다.
#   3. 서명한 묶음에 든 파일이 서명 없는 묶음의 것과 이름도 내용도 하나하나 같은지, 더해진 것이 그 셋뿐인지 본다
#      (tools/release/apk.mjs bundle). 다르면 파일을 내놓지 않는다 — 구글에 가는 것은 빌드가 만든 그것이어야 한다.
#   4. 서명이 맞는지 확인하고, 서명한 키의 지문과 파일의 크기 · 지문(SHA-256)을 보여 준다.
#
# 있어야 하는 것: git · node · 자바(JDK) 17 이상 — jarsigner 와 keytool 이 들어 있다. 안드로이드 SDK는 쓰지 않는다.
set -eu

# 키 파일 안에서 키를 부르는 이름. tools/new-app-key.sh 가 만드는 키의 이름이다.
alias=app

if [ "$#" -ne 1 ]; then
  echo "쓰는 법: tools/sign-play-bundle.sh <키 파일>" >&2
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
    echo "서명 키는 저장소에도 이 컴퓨터에도 두지 않습니다. USB 메모리에 있는 파일을 가리켜 주세요." >&2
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

for tool in git node jarsigner keytool; do
  if ! command -v "$tool" >/dev/null 2>&1; then
    echo "$tool 이(가) 없습니다. 깐 뒤에 다시 실행해 주세요(jarsigner · keytool 은 자바(JDK)에 들어 있습니다). 서명은 하지 않았습니다." >&2
    exit 2
  fi
done
jarsigner=$(command -v jarsigner)
# 키 파일은 자바 12부터 듣는 설정으로 잠겨 있다(tools/new-app-key.sh). 그보다 옛 자바는 맞는 비밀번호로도 열지 못한다.
java_major=$("$jarsigner" -J-version 2>&1 | sed -n 's/.* version "\([0-9][0-9]*\).*/\1/p' | sed -n '1p')
if [ -z "$java_major" ] || [ "$java_major" -lt 17 ]; then
  echo "자바 17 이상의 jarsigner 가 있어야 합니다(지금 것: ${java_major:-알 수 없음}). 이 저장소의 빌드도 자바 17을 씁니다." >&2
  exit 2
fi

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
unsigned_name="pickyrelay-$version_name-play-unsigned.aab"
signed_name="pickyrelay-$version_name-play.aab"
unsigned="$out/$unsigned_name"
signed="$out/$signed_name"

echo "1/4 만들어 둔 묶음을 살펴봅니다…"
if [ ! -f "$record" ] || [ ! -f "$unsigned" ]; then
  echo "버전 $version_name 의 서명 없는 묶음이 없습니다. 먼저 tools/build-release.sh 를 실행해 주세요. 서명은 하지 않았습니다." >&2
  exit 1
fi
built=$(sed -n 's/^commit \([0-9a-f]*\)$/\1/p' "$record")
if [ "$built" != "$head" ]; then
  echo "만들어 둔 묶음은 지금 커밋의 것이 아닙니다." >&2
  echo "  만든 커밋: ${built:-알 수 없음}" >&2
  echo "  지금 커밋: $head" >&2
  echo "tools/build-release.sh 를 다시 실행한 뒤에 서명해 주세요. 서명은 하지 않았습니다." >&2
  exit 1
fi
line=$(cd "$out" && node "$root/tools/release/apk.mjs" digest "$unsigned_name")
if ! grep -q -x -F -- "$line" "$record"; then
  echo "서명 없는 묶음이 만든 뒤에 바뀌었습니다($unsigned). tools/build-release.sh 를 다시 실행해 주세요. 서명은 하지 않았습니다." >&2
  exit 1
fi
if ! node tools/release/apk.mjs unsigned "$unsigned"; then
  echo "만들어 둔 묶음에 이미 서명이 들어 있습니다. tools/build-release.sh 를 다시 실행해 주세요." >&2
  exit 1
fi

# 전에 서명한 것은 먼저 지운다: 중간에 멈추면 올릴 파일이 남아 있지 않아야 한다. 서명 도구는 올릴 파일의 자리에 바로 쓰므로,
# 다 확인하기 전에 끝나면(멈추게 했거나 걸렸으면) 쓰다 만 파일도 지운다.
rm -f "$signed"
finished=0
trap '[ "$finished" = 1 ] || rm -f "$signed"' EXIT
trap 'exit 130' INT TERM

echo "2/4 서명합니다. 키 파일의 비밀번호를 묻습니다(Enter Passphrase for keystore — 입력한 글자는 보이지 않습니다)."
echo "    서명 도구는 끝에 'jar signed.'와 영어로 된 알림(Warning)을 보여 줍니다 — 이 키를 다른 기관이 보증하지 않는다는 것(self-signed)이고,"
echo "    자바의 판에 따라 서명한 시각을 찍어 준 곳이 없다는 알림(timestamp)이 함께 나오기도 합니다. 앱에 서명하는 키는 본디 그렇습니다."
echo
# 서명 도구는 비밀번호를 묻는 글도, 걸린 까닭도 터미널에 바로 쓴다. 이 줄의 결과는 어디로도 돌리지 않는다.
set -- -J-Duser.language=en -keystore "$key" -storetype PKCS12 -sigalg SHA256withRSA -digestalg SHA-256
if ! "$jarsigner" "$@" -signedjar "$signed" "$unsigned" "$alias"; then
  rm -f "$signed"
  echo >&2
  echo "서명하지 못했습니다(비밀번호가 틀렸을 수 있습니다): $key" >&2
  echo "올릴 파일은 만들지 않았습니다. 다시 실행해 주세요." >&2
  exit 1
fi
if [ ! -s "$signed" ]; then
  rm -f "$signed"
  echo >&2
  echo "서명 도구는 잘 끝났다고 하는데 서명한 묶음이 없습니다. 올릴 파일은 만들지 않았습니다." >&2
  exit 1
fi

echo
echo "3/4 서명한 묶음에 든 파일이 서명 없는 묶음의 것과 같은지 봅니다…"
if ! kinds=$(node tools/release/apk.mjs bundle "$unsigned" "$signed"); then
  rm -f "$signed"
  echo >&2
  echo "서명한 묶음이 '서명 없는 묶음의 파일들 + 서명'이 아닙니다. 올릴 파일은 지웠습니다." >&2
  echo "위에 나온 까닭(not the same: …)과 자바의 판($java_major)을 붙여 이슈로 알려 주세요." >&2
  exit 1
fi

echo "4/4 서명이 맞는지 확인합니다…"
if ! checked=$("$jarsigner" -J-Duser.language=en -verify "$signed" 2>&1) || ! printf '%s\n' "$checked" | grep -q -x 'jar verified\.'; then
  rm -f "$signed"
  echo >&2
  echo "서명이 확인되지 않습니다. 올릴 파일은 지웠습니다:" >&2
  printf '%s\n' "$checked" >&2
  exit 1
fi
if ! certs=$(keytool -J-Duser.language=en -printcert -jarfile "$signed" 2>&1); then
  certs=
fi
print=$(printf '%s\n' "$certs" | sed -n 's/^[[:space:]]*SHA256: \([0-9A-F:]*\)$/\1/p')
print1=$(printf '%s\n' "$certs" | sed -n 's/^[[:space:]]*SHA1: \([0-9A-F:]*\)$/\1/p')
if [ "${#print}" -ne 95 ] || [ "${#print1}" -ne 59 ] || printf '%s\n' "$certs" | grep -q '^Signer #2'; then
  rm -f "$signed"
  echo >&2
  echo "서명한 키가 하나가 아니거나, 자바의 도구가 알려 주는 모양이 바뀌었습니다. 올릴 파일은 지웠습니다:" >&2
  printf '%s\n' "$certs" >&2
  exit 1
fi
digest=$(cd "$out" && node "$root/tools/release/apk.mjs" digest "$signed_name")
count=$(printf '%s\n' "$kinds" | sed -n 's/^same: \([0-9][0-9]*\) files, and .*$/\1/p')
finished=1

echo
echo "다 됐습니다: $signed"
echo "  크기 $(printf '%s' "$digest" | cut -d' ' -f3) 바이트 · SHA-256 $(printf '%s' "$digest" | cut -d' ' -f1)"
echo "  든 파일 ${count:-(${kinds#same: })}개는 서명 없는 묶음의 것과 이름도 내용도 같고, 더해진 것은 서명 파일 셋뿐입니다(자바 $java_major 의 jarsigner)."
echo "  서명한 키의 지문 — Play Console의 '앱 서명' 화면에 '업로드 키 인증서'로 보이는 글자:"
echo "  SHA-256  $print"
echo "  SHA-1    $print1"
echo
echo "이 파일을 Play Console에 올립니다. 처음 올린 묶음에 서명한 키가 그 앱의 업로드 키가 되고, 그 뒤로는 같은 키로 서명한 묶음만 받습니다."
echo "이제 USB 메모리를 뽑아도 됩니다. 이 스크립트는 파일을 어디에도 올리지 않습니다."
