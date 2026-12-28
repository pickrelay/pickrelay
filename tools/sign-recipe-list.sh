#!/bin/sh
# 레시피 목록을 관리자 키로 서명해서, 앱이 내려받을 파일을 만든다 (recipes/README.md · contracts/list.md).
#
#   tools/sign-recipe-list.sh <키 파일> [<또 다른 키 파일> …]
#
# 만든 파일은 홈페이지가 그대로 내보내는 자리에 둔다(site/static/recipes/v1/list.json — site/README.md).
# 커밋도 올리기도 하지 않는다: 그 파일을 커밋해서 GitHub에 올려야 홈페이지에 나간다.
# 키 파일은 비밀번호가 걸린 채로 저장소 밖에 있는 것을 그대로 가리킨다. 저장소 폴더 안으로 복사하지 않는다.
# 비밀번호는 openssl이 직접 묻는다 — 이 스크립트도 빌드도 비밀번호나 비밀 쪽 키를 읽거나 적어 두지 않는다.
# 키를 바꾸는 동안에는 옛 키와 새 키를 함께 적는다(서명이 둘 들어간다).
set -eu

if [ "$#" -lt 1 ]; then
  echo "쓰는 법: tools/sign-recipe-list.sh <키 파일> [<또 다른 키 파일> …]" >&2
  exit 2
fi
if [ "$#" -gt 8 ]; then
  echo "서명은 8개까지 들어갑니다." >&2
  exit 2
fi

root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd -P)
for key in "$@"; do
  if [ ! -f "$key" ]; then
    echo "키 파일이 없습니다: $key (USB 메모리의 파일이라면 꽂았는지 확인해 주세요)" >&2
    exit 2
  fi
  key_dir=$(CDPATH= cd -- "$(dirname -- "$key")" && pwd -P)
  case "$key_dir/" in
    "$root"/*)
      echo "키 파일이 저장소 폴더 안에 있습니다: $key" >&2
      echo "비밀 쪽 키는 저장소 폴더 안에 두지 않습니다. 저장소 밖에 있는 파일을 가리켜 주세요." >&2
      exit 2
      ;;
  esac
done

cd "$root"

# 서명하는 목록은 저장소에 올라간 것과 같아야 한다: 커밋하지 않은 레시피는 서명하지 않는다.
if command -v git >/dev/null 2>&1 && git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  if [ -n "$(git status --porcelain -- recipes)" ]; then
    echo "recipes/ 에 커밋하지 않은 변경이 있습니다. 먼저 커밋하거나 되돌려 주세요:" >&2
    git status --short -- recipes >&2
    exit 1
  fi
fi

out="$root/app/build/recipe-list"
list="$out/unsigned/recipes/list.json"
signatures="$out/signatures"
signed="$out/signed/v1/list.json"

# 전에 만든 서명과 파일은 먼저 지운다: 중간에 멈추면 올릴 파일이 남아 있지 않아야 한다.
rm -rf "$signatures" "$out/signed"

# 서버 쪽 해석기(parsers/)도 같은 목록을 같은 결과로 읽어야 한다. 그 시험에 node 와 python3 가 쓰인다.
for tool in node python3; do
  if ! command -v "$tool" >/dev/null 2>&1; then
    echo "$tool 이(가) 없습니다. 서버 쪽 해석기(parsers/)의 시험을 돌리는 데 필요합니다. 서명은 하지 않았습니다." >&2
    exit 1
  fi
done

echo "1/3 레시피를 검사하고 목록 파일을 만듭니다…"
if ! ./gradlew --quiet :contracts:test :build-logic:test :app:testDirectDefaultDebugUnitTest --tests 'io.github.pickyrelay.recipe.*' :app:recipeList; then
  echo >&2
  echo "검사에서 걸렸습니다. 위에 나온 까닭을 고친 뒤 다시 실행해 주세요. 서명은 하지 않았습니다." >&2
  exit 1
fi

# 해석기에 넣어 둔 목록이 방금 만든 것과 같아야 한다: 폰과 서버가 같은 레시피로 읽는다.
for copy in parsers/js/recipe-list.json parsers/python/src/pickyrelay_parser/recipe-list.json; do
  if ! cmp -s "$list" "$root/$copy"; then
    echo >&2
    echo "$copy 이(가) recipes/ 와 다릅니다." >&2
    echo "./gradlew :app:parserRecipeLists 를 실행하고, 바뀐 파일을 커밋한 뒤 다시 실행해 주세요. 서명은 하지 않았습니다." >&2
    exit 1
  fi
done

echo "    서버 쪽 해석기(JS · Python)도 같은 결과로 읽는지 봅니다…"
if ! (cd "$root/parsers/js" && node --test) > "$out/parser-js.log" 2>&1; then
  tail -n 60 "$out/parser-js.log" >&2
  echo >&2
  echo "JS 해석기의 시험에서 걸렸습니다(전체 기록: $out/parser-js.log). 서명은 하지 않았습니다." >&2
  exit 1
fi
if ! (cd "$root/parsers/python" && python3 -m unittest discover -s tests) > "$out/parser-python.log" 2>&1; then
  tail -n 60 "$out/parser-python.log" >&2
  echo >&2
  echo "Python 해석기의 시험에서 걸렸습니다(전체 기록: $out/parser-python.log). 서명은 하지 않았습니다." >&2
  exit 1
fi

mkdir -p "$signatures"
to_sign="$out/to-sign.bin"
# 서명하는 바이트: 정해 둔 첫 줄 + 목록 파일 (contracts/list.md §3).
{ printf 'pickyrelay-recipes/1\n'; cat "$list"; } > "$to_sign"

echo
echo "서명할 목록:"
sed -n '1p' "$list" | cut -c1-120
echo "  크기 $(wc -c < "$list" | tr -d ' ') 바이트 · SHA-256 $(openssl dgst -sha256 -r "$list" | cut -d' ' -f1)"
echo
echo "2/3 서명합니다. 키 파일의 비밀번호를 묻습니다(입력한 글자는 보이지 않습니다)."
n=0
for key in "$@"; do
  n=$((n + 1))
  if ! openssl dgst -sha256 -sign "$key" -out "$signatures/$n.sig" "$to_sign"; then
    rm -rf "$signatures" "$to_sign"
    echo >&2
    echo "서명하지 못했습니다(비밀번호가 틀렸을 수 있습니다): $key" >&2
    echo "올릴 파일은 만들지 않았습니다. 다시 실행해 주세요." >&2
    exit 1
  fi
done
rm -f "$to_sign"

echo "3/3 앱이 받아들일 서명인지 확인하고 파일을 만듭니다…"
if ! ./gradlew --quiet :app:sealRecipeList; then
  rm -rf "$out/signed"
  echo >&2
  echo "서명이 앱에 넣어 둔 공개 쪽 키(brand.json 의 recipes.publicKeys)와 맞지 않습니다." >&2
  echo "다른 키 파일로 서명했거나, 공개 쪽 키를 아직 brand.json 에 넣지 않았을 수 있습니다. 올릴 파일은 만들지 않았습니다." >&2
  exit 1
fi

# 홈페이지가 그대로 내보내는 자리에 둔다. 홈페이지를 만드는 도구(site/build.mjs)가 올리기 전에 서명을 한 번 더 확인한다.
published="site/static/recipes/v1/list.json"
mkdir -p "$root/site/static/recipes/v1"
cp "$signed" "$root/$published"

echo
echo "다 됐습니다. 서명한 목록을 홈페이지가 내보내는 자리에 두었습니다:"
echo "  $published"
echo "이 파일을 커밋해서 GitHub에 올리면 홈페이지가 그대로 내보내고, 앱이 하루 안에 받아 갑니다."
