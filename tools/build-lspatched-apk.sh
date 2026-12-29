#!/usr/bin/env bash
# 用法：tools/build-lspatched-apk.sh <原版.apk> [模块.apk] [输出目录]
# 模块 APK 不再入库：不传第二个参数时，使用 lspatch-module 本地构建产物
# （先在 lspatch-module 目录执行 ./gradlew :app:assembleRelease）。
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SRC_APK="${1:-}"
MODULE_APK="${2:-}"
OUT_DIR="${3:-$ROOT/out}"
LSPATCH_JAR="$ROOT/tools/lspatch-v1.2-492.jar"

if [[ -z "$MODULE_APK" ]]; then
  MODULE_APK="$(find "$ROOT/lspatch-module/app/build/outputs/apk/release" -maxdepth 1 -name '*.apk' 2>/dev/null | head -n 1 || true)"
  if [[ -z "$MODULE_APK" ]]; then
    echo "未找到模块 APK：请先在 lspatch-module 目录执行 ./gradlew :app:assembleRelease，或把模块 APK 路径作为第二个参数传入" >&2
    exit 2
  fi
fi

if [[ -z "$SRC_APK" ]]; then
  echo "用法: $0 <原版天猫校园.apk> [模块apk] [输出目录]" >&2
  exit 2
fi
[[ -f "$SRC_APK" ]] || { echo "找不到原版 APK: $SRC_APK" >&2; exit 1; }
[[ -f "$MODULE_APK" ]] || { echo "找不到模块 APK: $MODULE_APK" >&2; exit 1; }
[[ -f "$LSPATCH_JAR" ]] || { echo "找不到 lspatch.jar: $LSPATCH_JAR" >&2; exit 1; }

WANT_SHA="576e6ef5a9023b0ab585ef1427a10fd12c15dbb89e1483a6234e821d9163cb41"
GOT_SHA="$(sha256sum < "$LSPATCH_JAR" | awk '{print $1}')"
if [[ "$GOT_SHA" != "$WANT_SHA" ]]; then
  echo "LSPatch SHA-256 不符（期望 $WANT_SHA，实际 $GOT_SHA）" >&2
  exit 1
fi

# 优先用仓库内的便携 JDK
JAVA_BIN="java"
for cand in "$ROOT"/tools/jdk21/*/bin/java; do
  [[ -x "$cand" ]] && JAVA_BIN="$cand" && break
done
"$JAVA_BIN" -version

mkdir -p "$OUT_DIR"
BASE="$(basename "$SRC_APK" .apk)"
# 版本号从文件名里取（5.8.0 / 5.8.6 …），取不到就退回原名
VER="$(printf '%s' "$BASE" | grep -oE '[0-9]+\.[0-9]+\.[0-9]+' | head -1 || true)"
[[ -z "$VER" ]] && VER="$(printf '%s' "$BASE" | tr -d ' ')"

echo "→ 原版: $SRC_APK"
echo "→ 模块: $MODULE_APK"
echo "→ 输出: $OUT_DIR/tmcampus-$VER-lspatched.apk"

# 每次使用独立目录，避免把已有补丁包误当成本次产物。
WORK_DIR="$(mktemp -d "$OUT_DIR/.lspatch.XXXXXXXX")"
trap 'rm -rf -- "$WORK_DIR"' EXIT
"$JAVA_BIN" -Xmx4g -jar "$LSPATCH_JAR" "$SRC_APK" \
  -m "$MODULE_APK" -l 2 --force -o "$WORK_DIR"

shopt -s nullglob
outputs=("$WORK_DIR"/*-lspatched.apk)
if (( ${#outputs[@]} != 1 )) || [[ ! -s "${outputs[0]}" ]]; then
  echo "未找到唯一的非空 LSPatch 产物" >&2
  exit 1
fi
TARGET="$OUT_DIR/tmcampus-$VER-lspatched.apk"
mv -f -- "${outputs[0]}" "$TARGET"
echo "完成: $TARGET"
sha256sum "$TARGET"
