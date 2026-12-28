#!/bin/sh
# 앱에 서명할 키를 새로 만든다 (docs/내놓기.md). 처음 한 번만 쓴다 — 한 번 내놓은 앱의 서명 키는 바꿀 수 없다.
#
#   tools/new-app-key.sh <키를 둘 폴더> [<키에 적을 이름>]
#
# 폴더는 저장소 밖이어야 한다 — 저절로 다른 곳에 올라가지 않는(클라우드 동기화 · 백업에 들지 않는) 폴더나 USB 메모리.
# 키는 비밀번호로 잠긴 파일 하나로 그 폴더에만 생긴다. 이 컴퓨터의 디스크에는 잠기지 않은 키가 한 번도 적히지 않는다.
# 비밀번호는 자바의 keytool이 직접 두 번 묻는다 — 이 스크립트는 비밀번호를 읽지 않는다.
# 끝나면 '앱 지문'을 보여 준다. 지문은 비밀이 아니다: 홈페이지에 적어 두면 누구나 폰에 깔린 앱이 이 키로 서명한 것인지 견줄 수 있다.
#
# 폰은 이미 깔린 앱과 같은 키로 서명한 새 버전만 덮어 깐다. 그래서 이 키와 비밀번호를 잃으면 새 버전을 낼 수 없고,
# 남의 손에 들어가면 그 사람이 이 앱인 척하는 새 버전을 만들 수 있다. 레시피 목록의 키(tools/new-recipe-key.sh)와 달리
# 잃어버린 뒤에 새 키로 갈아 끼울 길이 없다.
set -eu

if [ "$#" -lt 1 ] || [ "$#" -gt 2 ]; then
  echo "쓰는 법: tools/new-app-key.sh <키를 둘 폴더> [<키에 적을 이름>]" >&2
  exit 2
fi
folder=$1
# 서명한 앱마다 이 이름이 함께 들어간다(누구나 볼 수 있다). 전용 앱은 자기 이름을 적는다.
name=${2:-PickyRelay}
case "$name" in
  '' | *[!0-9A-Za-z\ ._-]*)
    echo "키에 적을 이름에는 영어 글자 · 숫자 · 빈칸 · 점 · 밑줄 · 줄표만 쓸 수 있습니다: $name" >&2
    exit 2
    ;;
esac
if [ "${#name}" -gt 64 ]; then
  echo "키에 적을 이름은 64자까지입니다." >&2
  exit 2
fi
if [ ! -d "$folder" ]; then
  echo "폴더가 없습니다: $folder (USB 메모리의 폴더라면 꽂았는지 확인해 주세요)" >&2
  exit 2
fi
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd -P)
folder=$(CDPATH= cd -- "$folder" && pwd -P)
case "$folder/" in
  "$root"/*)
    echo "저장소 폴더 안에는 키를 만들지 않습니다. 저장소 밖의 폴더를 적어 주세요." >&2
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

if ! command -v keytool >/dev/null 2>&1; then
  echo "keytool 이 없습니다. 자바(JDK) 17 이상에 들어 있습니다 — 이 저장소의 빌드가 쓰는 것과 같은 자바입니다." >&2
  exit 2
fi
# 파일을 단단히 잠그는 설정(아래)은 자바 12부터 듣는다. 그보다 옛 자바는 말없이 약한 기본값으로 잠근다.
java_major=$(keytool -J-version 2>&1 | sed -n 's/.* version "\([0-9][0-9]*\).*/\1/p' | sed -n '1p')
if [ -z "$java_major" ] || [ "$java_major" -lt 17 ]; then
  echo "자바 17 이상의 keytool 이 있어야 합니다(지금 것: ${java_major:-알 수 없음}). 이 저장소의 빌드도 자바 17을 씁니다." >&2
  exit 2
fi

# 이미 있는 키를 덮어쓰지도, 모르고 하나 더 만들지도 않는다.
for other in "$folder"/pickyrelay-app-*.p12; do
  if [ -e "$other" ]; then
    echo "이 폴더에 앱 서명 키가 이미 있습니다: $other" >&2
    echo "앱 서명 키는 한 번 정하면 바꿀 수 없습니다 — 내놓은 앱의 새 버전은 처음 쓴 키로만 서명할 수 있습니다." >&2
    echo "아직 앱을 내놓지 않았고 정말 새로 만들려는 것이면, 그 파일을 다른 곳으로 옮긴 뒤 다시 실행해 주세요." >&2
    exit 1
  fi
done
key="$folder/pickyrelay-app-$(date +%Y-%m-%d).p12"

echo "앱 서명 키를 만듭니다. 키 파일을 잠글 비밀번호를 두 번 묻습니다(입력한 글자는 보이지 않습니다)."
echo "  Enter keystore password  → 비밀번호(6자 이상)"
echo "  Re-enter new password    → 같은 비밀번호를 한 번 더"
echo "비밀번호를 잊으면 이 키는 다시 쓸 수 없고, 앱의 새 버전도 낼 수 없습니다."
echo "낱말 여러 개로 길게 정하고, 키 파일과 다른 곳에 적어 두세요."
echo
umask 077

# 키 파일(PKCS #12)을 잠그는 세기. 비밀번호에서 잠금 열쇠를 만드는 계산을 일부러 느리게 해서(60만 번), 파일을 주운 사람이
# 비밀번호를 하나씩 대 보기 어렵게 한다. 자바의 기본값은 1만 번이다. 레시피 목록의 키와 같은 세기다.
set -- \
  -J-Dkeystore.pkcs12.keyProtectionAlgorithm=PBEWithHmacSHA256AndAES_256 -J-Dkeystore.pkcs12.keyPbeIterationCount=600000 \
  -J-Dkeystore.pkcs12.certProtectionAlgorithm=PBEWithHmacSHA256AndAES_256 -J-Dkeystore.pkcs12.certPbeIterationCount=600000 \
  -J-Dkeystore.pkcs12.macAlgorithm=HmacPBESHA256 -J-Dkeystore.pkcs12.macIterationCount=600000

# RSA 4096비트: 구글 플레이가 받는 키는 RSA 2048비트 이상이고, 구글이 스스로 만드는 키가 4096비트다 — 같은 키를 플레이에도
# 쓰기로 정하게 되면 그대로 쓸 수 있다. 쓸 수 있는 기간은 100년: 안드로이드는 25년 이상을 권하고, 키를 바꿀 수 없으니 넉넉히 잡는다.
made=1
keytool -J-Duser.language=en "$@" -genkeypair -storetype PKCS12 -keystore "$key" -alias app \
  -keyalg RSA -keysize 4096 -sigalg SHA256withRSA -validity 36500 -dname "CN=$name" || made=0
# keytool은 비밀번호를 세 번 틀리게 넣어 그만둘 때도 잘 끝난 것처럼 알려 준다. 파일이 생겼는지도 본다.
if [ "$made" != 1 ] || [ ! -s "$key" ]; then
  rm -f "$key"
  echo >&2
  echo "키 파일을 만들지 못했습니다(비밀번호 두 번이 서로 달랐거나 6자보다 짧았을 수 있습니다). 다시 해 주세요." >&2
  exit 1
fi
chmod 400 "$key" 2>/dev/null || true

echo
echo "만든 키가 열리는지 확인합니다. 방금 정한 비밀번호를 한 번 더 묻습니다(Enter keystore password)."
echo "(그 뒤에 나오는 'Certificate stored in file …'은 지문을 읽으려고 잠깐 꺼낸 공개된 쪽입니다. 읽고 나서 지웁니다.)"
# 키의 공개된 쪽(인증서)을 파일로 꺼낸 뒤, 그 파일에서 지문을 읽는다. 비밀번호를 묻는 keytool의 결과를 바로 다른 프로그램으로
# 넘기면(|) 넣는 글자가 화면에 보인다 — 처음에 그렇게 만들었다가 가짜 터미널로 돌려 보고 고쳤다(2026-12-25).
cert=$(mktemp "${TMPDIR:-/tmp}/pickyrelay-cert.XXXXXX")
trap 'rm -f "$cert"' EXIT
trap 'exit 130' INT TERM
print=
if keytool -J-Duser.language=en -exportcert -keystore "$key" -alias app -file "$cert"; then
  print=$(keytool -J-Duser.language=en -printcert -file "$cert" | sed -n 's/^[[:space:]]*SHA256: \([0-9A-F:]*\)$/\1/p' | sed -n '1p') || print=
fi
if [ "${#print}" -ne 95 ]; then
  echo >&2
  echo "키 파일을 열지 못했습니다. 방금 넣은 비밀번호가 처음 두 번과 달랐을 수 있습니다. 키 파일은 그대로 있습니다: $key" >&2
  echo "이 키로 서명한 앱이 아직 없으니, 그 파일을 지우고 처음부터 다시 만드는 것이 가장 쉽습니다." >&2
  exit 1
fi

echo
echo "다 됐습니다."
echo "  앱 서명 키(잠긴 파일): $key"
echo "  → 이 파일을 USB 메모리 2개에도 똑같이 복사해, 서로 다른 곳에 두세요(백업)."
echo "  → 이 키는 바꿀 수 없습니다. 키 파일(사본까지 모두)이나 비밀번호를 잃으면 앱의 새 버전을 낼 수 없습니다."
echo
echo "  앱 지문(비밀이 아님) — 홈페이지에 적어 두는 글자:"
echo "$print"
echo "  같은 지문을 F-Droid에 적는 모양(소문자, 쌍점 없이):"
printf '%s\n' "$print" | tr -d ':' | tr 'ABCDEF' 'abcdef'
