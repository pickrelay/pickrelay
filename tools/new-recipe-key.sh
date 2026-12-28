#!/bin/sh
# 레시피 목록에 서명할 관리자 키를 새로 만든다 (recipes/README.md). 처음 한 번, 그리고 키를 바꿀 때만 쓴다.
#
#   tools/new-recipe-key.sh <키를 둘 폴더>
#
# 폴더는 저장소 밖이어야 한다 — 저절로 다른 곳에 올라가지 않는(클라우드 동기화 · 백업에 들지 않는) 폴더나 USB 메모리.
# 비밀 쪽 키는 비밀번호로 잠긴 파일 하나로 그 폴더에만 생긴다. 이 컴퓨터의 디스크에는 잠기지 않은 키가
# 한 번도 적히지 않는다. 비밀번호는 openssl이 직접 두 번 묻는다 — 이 스크립트는 비밀번호를 읽지 않는다.
# 끝나면 공개 쪽 키 한 줄을 보여 준다. 그 줄은 비밀이 아니고, brand.json 에 넣는다.
set -eu

if [ "$#" -ne 1 ]; then
  echo "쓰는 법: tools/new-recipe-key.sh <키를 둘 폴더>" >&2
  exit 2
fi
folder=$1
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

key="$folder/pickyrelay-recipes-$(date +%Y-%m-%d).key.pem"
if [ -e "$key" ]; then
  echo "같은 이름의 파일이 이미 있습니다. 지우지 않고 멈춥니다: $key" >&2
  exit 1
fi

echo "키를 만듭니다. 키 파일을 잠글 비밀번호를 두 번 묻습니다(입력한 글자는 보이지 않습니다)."
echo "비밀번호를 잊으면 이 키는 다시 쓸 수 없습니다. 길게 정하고, 키 파일과 다른 곳에 적어 두세요."
umask 077

# 잠기지 않은 키는 두 프로그램 사이(파이프)로만 지나가고, 파일로는 잠긴 것만 적힌다.
new_key() {
  openssl genpkey -algorithm EC -pkeyopt ec_paramgen_curve:P-256 -pkeyopt ec_param_enc:named_curve
}
# 비밀번호에서 잠금 열쇠를 만드는 계산을 일부러 느리게 해서(60만 번), 파일을 주운 사람이 비밀번호를 하나씩 대 보기
# 어렵게 한다. 이 설정을 모르는 openssl(맥에 처음부터 있는 것 등)에서는 그 프로그램의 기본값으로 잠근다.
if openssl pkcs8 -help 2>&1 | grep -q -- '-iter'; then
  new_key | openssl pkcs8 -topk8 -v2 aes-256-cbc -iter 600000 -out "$key" || made=no
else
  echo
  echo "알림: 이 컴퓨터의 openssl은 비밀번호를 하나씩 대 보기 어렵게 하는 설정(-iter)을 모릅니다."
  echo "      그 프로그램의 기본값으로 잠급니다. 비밀번호를 낱말 여러 개로 길게 정해 주세요."
  echo "      더 단단히 잠그려면 지금 멈추고(Ctrl+C) OpenSSL 3을 깐 뒤 다시 실행합니다."
  new_key | openssl pkcs8 -topk8 -v2 aes-256-cbc -out "$key" || made=no
fi

if [ "${made:-yes}" = no ] || [ ! -s "$key" ] || ! grep -q 'BEGIN ENCRYPTED PRIVATE KEY' "$key"; then
  rm -f "$key"
  echo "키 파일을 만들지 못했습니다(비밀번호 두 번이 서로 달랐을 수 있습니다). 다시 해 주세요." >&2
  exit 1
fi
chmod 400 "$key" 2>/dev/null || true

echo
echo "만든 키가 열리는지 확인합니다. 방금 정한 비밀번호를 한 번 더 묻습니다."
public=$(openssl pkey -in "$key" -pubout -outform DER | openssl base64 -A)
if [ -z "$public" ]; then
  echo "키 파일을 열지 못했습니다. 비밀번호를 확인해 주세요. 키 파일은 그대로 있습니다: $key" >&2
  exit 1
fi

echo
echo "다 됐습니다."
echo "  비밀 쪽 키(잠긴 파일): $key"
echo "  → 이 파일을 USB 메모리 2개에도 똑같이 복사해, 서로 다른 곳에 두세요(백업)."
echo
echo "  공개 쪽 키(비밀이 아님) — brands/default/brand.json 의 recipes.publicKeys 에 넣는 한 줄:"
echo "$public"
