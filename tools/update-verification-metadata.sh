#!/bin/sh
# 빌드가 내려받는 파일의 지문 목록(gradle/verification-metadata.xml)을 다시 만든다 (docs/구상.md §8의 1).
#
#   tools/update-verification-metadata.sh
#
# 라이브러리나 빌드 도구(Gradle 플러그인)를 더하거나 판을 바꾼 뒤에 돌린다. 끝나면 바뀐 줄을 읽어 보고 함께 커밋한다.
# 인터넷이 있어야 하고, 빈 자리가 3GB는 있어야 한다. 15분쯤 걸린다. 받는 곳은 빌드가 늘 쓰는 두 곳뿐이다(settings.gradle.kts).
# 이 컴퓨터의 Gradle 설정(~/.gradle 의 gradle.properties · init.d)은 쓰이지 않는다 — 저장소에 든 설정만으로 만든 목록이어야 한다.
#
# 하는 일:
#   1. 목록에서 지문을 모두 비운다. 맨 위의 설명과 설정(<configuration>)은 그대로 둔다. 이제 쓰지 않는 파일의 지문이 남지 않는다.
#   2. 기억해 둔 것이 없는 새 Gradle 폴더에서 — 처음 빌드하는 컴퓨터처럼 — 빌드 파일에 이름이 있는 것(앱 · 시험 · 빌드 도구가 쓰는
#      라이브러리)을 모두 풀고, 그동안 Gradle이 읽는 파일의 지문을 적게 한다.
#      - 새 폴더에서: 처음 빌드하는 컴퓨터만 읽는 파일이 있다. 라이브러리의 설명 파일(.pom)이 가리키는 다른 설명 파일이 그렇다.
#        Gradle은 설명 파일을 한 번 읽으면 그 결과를 기억해 두고 다시 읽지 않는다. 그래서 늘 쓰는 Gradle 폴더로 만든 목록에는
#        그것이 빠지고, 처음 빌드하는 컴퓨터(F-Droid · 처음 빌드하는 사람 · 받아 둔 것이 지워진 GitHub의 검사)에서 빌드가 멈춘다
#        (2026-12-24에 아홉 파일로 확인 — docs/이어서-개발하기.md).
#      - 받아 둔 파일은 다시 받지 않는다: 새 폴더에 이 컴퓨터가 받아 둔 파일로 가는 길(하드 링크)만 놓고, 기억은 옮기지 않는다.
#        Gradle은 파일마다 받는 곳에 물어서, 받는 곳이 내놓은 지문(SHA-1)과 같을 때만 그 파일을 쓴다(다르거나 없으면 새로 받는다).
#        통째로 새로 받으면 800MB쯤이다. Maven Central은 같은 큰 파일을 하루에 여러 번 달라고 하면 그 파일을 하루 동안
#        거절한다(429) — 2026-12-24에 통째로 받기를 몇 번 한 뒤에 겪었고, 같은지 묻기만 한 요청에서도 거절이 시작됐다.
#        그래서 이 도구도 하루에 여러 번 돌리지 않는다. 거절당하면 멈추고 그렇게 알려 준다.
#      - 소리 내어 푼다: Gradle은 목록을 적을 때 스스로도 모든 것을 풀어 보지만, 그때 받지 못한 파일이 있어도 말없이 넘어간다.
#        그러면 그 파일의 지문만 빠진 목록이 아무 탈 없는 것처럼 만들어진다(2026-12-24에 거절당한 그 파일이 그렇게 빠졌다).
#        그래서 먼저 작업으로 풀어서, 받지 못한 것이 하나라도 있으면 멈춘다.
#   3. 같은 폴더에서 두 판 만들기(assemble)와 묶음 만들기(bundle)를 처음부터 실제로 돌린다. 안드로이드 빌드 도구가 일하는 중에
#      따로 받는 것 둘(aapt2 · lint)은 작업이 돌아야만 적힌다. 시험은 돌리지 않는다 — 시험이 걸려 있어도 목록은 만들 수 있다.
#   4. aapt2를 세 운영체제 것 모두 적는다. 안드로이드 빌드 도구는 빌드가 도는 운영체제의 aapt2 하나만 받는다. 그래서 맥에서 만든
#      목록에는 리눅스 것이 없고, 그대로 두면 GitHub의 검사와 F-Droid의 빌드가 멈춘다.
#   5. 판이 같은데 지문이 달라진 파일이 있으면 멈춘다. 한 번 내놓은 파일은 바뀌지 않아야 한다.
#
# 중간에 걸리거나 멈추게 하면(Ctrl-C) 목록은 돌리기 전 그대로 돌아간다. 새 Gradle 폴더는 끝나면 지운다.
set -eu

root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd -P)
cd "$root"

file="gradle/verification-metadata.xml"
work="build/verification-metadata"
before="$work/before.xml"

if [ ! -f "$file" ]; then
  echo "$file 이(가) 없습니다. 저장소에 들어 있는 파일입니다 — 지웠다면 git으로 되살린 뒤 다시 실행해 주세요." >&2
  exit 2
fi

rm -rf "$work"
mkdir -p "$work"
cp "$file" "$before"

# 기억해 둔 것이 없는 새 Gradle 폴더. 프로젝트 폴더 밖에 만들고, 끝나면(걸려도) 지운다.
home=$(mktemp -d "${TMPDIR:-/tmp}/pickyrelay-gradle-home.XXXXXX")
finished=0
cleanup() {
  trap '' INT TERM
  if [ "$finished" != 1 ]; then
    # 멈추게 했거나 걸렸으면, 이 폴더로 띄운 Gradle이 아직 꺼지는 중일 수 있다. 그동안 목록을 되돌리거나 폴더를 지우면 Gradle이
    # 그 뒤에 다시 쓴다. 그래서 다 꺼질 때까지 기다린다(20초까지) — 이 폴더의 길이 명령줄에 들어 있는 프로그램이 그것이다.
    waited=0
    while pgrep -f "$home" >/dev/null 2>&1 && [ "$waited" -lt 20 ]; do
      if [ "$waited" = 0 ]; then
        echo "Gradle이 꺼지기를 기다립니다(20초까지)…" >&2
      fi
      sleep 1
      waited=$((waited + 1))
    done
    # 그래도 남아 있으면 끈다. 메모리가 꽉 찬 채 헛도는 코틀린 번역기는 스스로 꺼지지 않고, 꺼 달라는 신호도 듣지 않는다
    # (2026-12-24에 보았다). 이 폴더는 이 도구가 방금 만든 것이라, 다른 프로그램이 걸려들 일은 없다.
    if pgrep -f "$home" >/dev/null 2>&1; then
      pkill -f "$home" 2>/dev/null || true
      sleep 5
      pkill -KILL -f "$home" 2>/dev/null || true
      sleep 1
    fi
    if [ -f "$before" ] && cp "$before" "$file"; then
      echo "목록은 돌리기 전 그대로 두었습니다: $file" >&2
    fi
  fi
  rm -rf "$home" 2>/dev/null || true
  if [ -e "$home" ]; then
    echo "새 Gradle 폴더를 다 지우지 못했습니다. 지워 주세요: $home" >&2
  fi
}
trap cleanup EXIT
trap 'exit 130' INT TERM

free_kb=$(df -Pk "$home" | awk 'NR == 2 { print $4 }')
if [ "$free_kb" -lt $((3 * 1024 * 1024)) ]; then
  echo "빈 자리가 모자랍니다: $((free_kb / 1024))MB 남았습니다($home 이 있는 디스크). 3GB는 있어야 합니다 — 새로 받는 것과 Gradle이 풀어 두는 것이 그만큼 쓸 수 있고, 끝나면 지웁니다." >&2
  exit 1
fi

# Gradle 자체는 다시 받지 않는다: 이 컴퓨터에 풀어 둔 것이 있으면 그것을 가리킨다. Gradle의 지문은 gradle-wrapper.properties가 지킨다.
usual="${GRADLE_USER_HOME:-$HOME/.gradle}"
if [ -d "$usual/wrapper/dists" ]; then
  mkdir -p "$home/wrapper"
  ln -s "$usual/wrapper/dists" "$home/wrapper/dists"
fi

# 이 컴퓨터가 받아 둔 파일로 가는 길(하드 링크)을 새 폴더에 놓는다. 파일을 두는 곳(files-2.1)만이다 — 그 옆의 기억(어느 파일을
# 언제 어디서 받았고 무엇이 적혀 있었나)은 옮기지 않는다. 링크를 만들 수 없으면(다른 디스크 등) 놓지 않고, 모두 새로 받는다.
store="caches/modules-2/files-2.1"
linked=0
if [ -d "$usual/$store" ]; then
  mkdir -p "$home/caches/modules-2"
  if cp -Rl "$usual/$store" "$home/$store" 2>/dev/null; then
    linked=1
  else
    rm -rf "$home/$store"
  fi
fi

# 새 폴더에서, 일이 끝나면 꺼지는 Gradle로(--no-daemon), 만들어 둔 결과를 쓰지도 남기지도 않고(--no-build-cache), 읽는 파일의 지문을 적는다.
record() {
  GRADLE_USER_HOME="$home" ./gradlew --no-daemon --no-build-cache --no-configuration-cache --write-verification-metadata sha256 "$@"
}

# 한 줄에 하나씩: 모듈(묶음:이름:판) · 파일 이름 · 지문. Gradle이 쓰는 모양(한 줄에 꼬리표 하나) 그대로 읽는다.
entries() {
  awk -F'"' '
    /^ *<component /  { module = $2 ":" $4 ":" $6 }
    /^ *<artifact /   { name = $2 }
    /^ *<sha256 /     { print module " " name " " $2 }
  ' "$1" | sort
}

echo "1/5 목록에서 지문을 비웁니다…"
sed -e '/^[[:space:]]*<components>[[:space:]]*$/,/^[[:space:]]*<\/components>[[:space:]]*$/d' "$before" > "$file"
if grep -q '<component ' "$file" || ! grep -q '<configuration>' "$file" || ! grep -q '</verification-metadata>' "$file"; then
  echo "$file 의 모양이 Gradle이 쓰는 모양과 다릅니다. 손으로 고친 곳이 있는지 보아 주세요(git diff -- $file)." >&2
  exit 1
fi

echo "2/5 처음 빌드하는 컴퓨터처럼, 빌드 파일에 이름이 있는 것을 모두 풉니다. 몇 분 걸립니다…"
if [ "$linked" = 1 ]; then
  echo "    이 컴퓨터에 받아 둔 파일은 다시 받지 않습니다 — 받는 곳의 것과 같은지만 파일마다 물어봅니다."
else
  echo "    이 컴퓨터에 받아 둔 파일을 쓸 수 없어서 모두 새로 받습니다(800MB쯤)."
fi
# 이 한 번에만 쓰는 Gradle 설정이다. 프로젝트마다 '받을 것 묶음'(configuration)을 모두 풀어서 Gradle이 그 지문을 적게 하고,
# 풀지 못한 것이 있으면 작업이 걸리게 한다. 함께 빌드되는 build-logic에도 읽혀서, 거기에도 같은 작업이 생긴다.
cat > "$work/resolve-everything.init.gradle.kts" <<'KTS'
import org.gradle.api.artifacts.component.ModuleComponentSelector
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.result.UnresolvedDependencyResult

fun why(failure: Throwable): String =
    generateSequence(failure) { it.cause }
        .map { (it.message ?: it.javaClass.simpleName).lineSequence().map(String::trim).filter(String::isNotEmpty).take(4).joinToString(" / ") }
        .distinct()
        .joinToString(" ← ")

allprojects {
    val everything = configurations
    val where = if (gradle.parent == null) path else ":" + rootProject.name + path.removeSuffix(":")
    tasks.register("resolveEverything") {
        doLast {
            val refused = mutableListOf<String>()
            var files = 0
            everything.filter { it.isCanBeResolved }.sortedBy { it.name }.forEach { configuration ->
                try {
                    val unresolved = configuration.incoming.resolutionResult.allDependencies
                        .filterIsInstance<UnresolvedDependencyResult>()
                    // 판 번호 없이 적힌 것만 풀리지 않는 묶음은 본디 풀리지 않는다(판 번호를 정해 주는 묶음과 떨어져 있다) — 건너뛴다.
                    // Gradle이 스스로 풀어 볼 때에도 이런 묶음은 넘어간다.
                    val real = unresolved.filterNot { (it.attempted as? ModuleComponentSelector)?.version == "" }
                    if (real.isNotEmpty()) {
                        real.forEach { refused += "${configuration.name}: ${why(it.failure)}" }
                    } else if (unresolved.isEmpty()) {
                        files += configuration.incoming.artifactView {
                            componentFilter { it !is ProjectComponentIdentifier }
                        }.files.files.size
                    }
                } catch (failure: Exception) {
                    refused += "${configuration.name}: ${why(failure)}"
                }
            }
            if (refused.isNotEmpty()) {
                throw GradleException("$where — 풀지 못한 것:\n" + refused.distinct().joinToString("\n") { "  - $it" })
            }
            if (files > 0) println("    $where — 파일 ${files}개")
        }
    }
}
KTS
if ! record --quiet --continue --init-script "$work/resolve-everything.init.gradle.kts" resolveEverything :build-logic:resolveEverything; then
  echo >&2
  echo "풀지 못한 것이 있습니다. 위에 나온 까닭을 보아 주세요." >&2
  echo "'429'나 'Too Many Requests'가 보이면, 받는 곳이 그 파일을 오늘 너무 여러 번 달라고 했다며 거절한 것입니다 — 하루 뒤에 다시 실행해 주세요." >&2
  echo "그사이에 다시 실행하면 거절당하는 파일이 늘 수 있습니다." >&2
  exit 1
fi

echo "3/5 두 판과 묶음을 처음부터 만들어서, 만드는 중에만 받는 도구(aapt2 · lint)의 지문도 적습니다. 10분쯤 걸립니다…"
echo "    30분이 넘도록 끝나지 않으면 Ctrl-C로 멈추고 다시 실행해 주세요."
# 한 번에 한 가지 일만 한다(--max-workers=1). 두 판 · 두 묶음을 만드는 코틀린 번역 넷이 한꺼번에 돌면 번역기의 메모리
# (gradle.properties의 kotlin.daemon.jvmargs)가 꽉 차서, 끝나지도 걸리지도 않고 멈춘다 — 2026-12-24에 이 도구를 돌리다가 보았다
# (docs/이어서-개발하기.md). 느려지지만 어느 컴퓨터에서나 끝난다.
if ! record --max-workers=1 --rerun-tasks assemble bundle; then
  echo >&2
  echo "빌드가 걸렸습니다. 위에 나온 까닭을 고친 뒤 다시 실행해 주세요." >&2
  exit 1
fi

echo "4/5 다른 운영체제의 aapt2도 적습니다…"
aapt2=$(sed -n 's/^ *<component group="com\.android\.tools\.build" name="aapt2" version="\([^"]*\)">$/\1/p' "$file")
if [ -z "$aapt2" ] || [ "$(printf '%s\n' "$aapt2" | wc -l | tr -d ' ')" != 1 ]; then
  echo "목록에 aapt2가 한 판으로 적혀 있지 않습니다(찾은 것: ${aapt2:-없음})." >&2
  echo "안드로이드 빌드 도구가 aapt2를 받는 방식이 바뀌었을 수 있습니다. 이 스크립트의 4번을 고쳐야 합니다." >&2
  exit 1
fi
# 이 한 번에만 쓰는 Gradle 설정이다. 세 운영체제의 aapt2를 달라고 해서 Gradle이 그 지문을 적게 한다. 받기만 하고 돌리지 않는다.
# 이 설정은 함께 빌드되는 build-logic에도 읽힌다. 거기에는 -P로 넘긴 값이 가지 않으므로, 맨 바깥 빌드에서만 일한다.
cat > "$work/every-platform.init.gradle.kts" <<'KTS'
if (gradle.parent == null) {
    gradle.rootProject {
        val aapt2Version = gradle.startParameter.projectProperties.getValue("pickyrelay.aapt2")
        tasks.register("aapt2OfEveryPlatform") {
            val jars = configurations.detachedConfiguration(
                *listOf("linux", "osx", "windows")
                    .map { dependencies.create("com.android.tools.build:aapt2:$aapt2Version:$it@jar") }
                    .toTypedArray()
            )
            doLast { jars.files.forEach { println("    " + it.name) } }
        }
    }
}
KTS
if ! record --quiet --init-script "$work/every-platform.init.gradle.kts" "-Ppickyrelay.aapt2=$aapt2" aapt2OfEveryPlatform; then
  echo >&2
  echo "다른 운영체제의 aapt2를 받지 못했습니다. 인터넷이 되는지 보고 다시 실행해 주세요." >&2
  exit 1
fi
for platform in linux osx windows; do
  if ! grep -F -q "<artifact name=\"aapt2-$aapt2-$platform.jar\">" "$file"; then
    echo "목록에 aapt2-$aapt2-$platform.jar 이(가) 적히지 않았습니다." >&2
    exit 1
  fi
done

echo "5/5 판이 같은데 지문이 달라진 파일이 없는지 봅니다…"
entries "$before" > "$work/before.txt"
entries "$file" > "$work/after.txt"
changed=$(awk 'NR == FNR { was[$1 " " $2] = $3; next }
  ($1 " " $2) in was && was[$1 " " $2] != $3 { print "  " $2 " (" $1 ")\n    적어 둔 지문 " was[$1 " " $2] "\n    방금 읽은 것 " $3 }' "$work/before.txt" "$work/after.txt")
if [ -n "$changed" ]; then
  echo >&2
  echo "판이 같은데 지문이 달라진 파일이 있습니다:" >&2
  printf '%s\n' "$changed" >&2
  echo >&2
  echo "한 번 내놓은 파일은 바뀌지 않으므로, 있어서는 안 되는 일입니다 — 받는 곳의 파일이 바뀌었거나, 받는 길에서 바뀐 것입니다." >&2
  echo "한 번 더 실행해 보세요. 그래도 같으면 커밋하지 말고, 그 라이브러리를 만든 곳과 받는 곳에 알려야 합니다." >&2
  exit 1
fi

finished=1
total=$(wc -l < "$work/after.txt" | tr -d ' ')
added=$(awk 'NR == FNR { was[$1 " " $2] = 1; next } !(($1 " " $2) in was)' "$work/before.txt" "$work/after.txt" | wc -l | tr -d ' ')
removed=$(awk 'NR == FNR { now[$1 " " $2] = 1; next } !(($1 " " $2) in now)' "$work/after.txt" "$work/before.txt" | wc -l | tr -d ' ')

echo
echo "다 됐습니다: $file"
echo "  지문이 적힌 파일 ${total}개 — 새로 적힌 것 ${added}개 · 빠진 것 ${removed}개"
echo "바뀐 줄을 읽어 보고(git diff -- $file) 함께 커밋해 주세요. 더하거나 판을 바꾼 것과 그것이 끌고 온 것만 바뀌어야 합니다."
