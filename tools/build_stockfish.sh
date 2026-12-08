#!/usr/bin/env bash
# Cross-compiles Stockfish for Android arm64 (two flavours: armv8 and armv8-dotprod).
# Output goes to app/src/main/jniLibs/arm64-v8a/ as lib*.so so Android extracts them as executables.
set -eo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
# Path to the Android NDK (r27+). Set NDK=... or ANDROID_NDK_HOME.
NDK="${NDK:-${ANDROID_NDK_HOME:-}}"
[ -d "$NDK" ] || { echo "Set NDK (or ANDROID_NDK_HOME) to your Android NDK folder" >&2; exit 1; }
case "$(uname -s)" in
  Linux*)  HOST=linux-x86_64;   EXE= ;;
  Darwin*) HOST=darwin-x86_64;  EXE= ;;
  *)       HOST=windows-x86_64; EXE=.exe ;;
esac
BIN="$NDK/toolchains/llvm/prebuilt/$HOST/bin"
CXX="$BIN/clang++$EXE"
JOBS="${JOBS:-$(nproc 2>/dev/null || echo 8)}"
SRC="$ROOT/stockfish/src"
OUT="$ROOT/app/src/main/jniLibs/arm64-v8a"
mkdir -p "$OUT"
build() {
  name=$1; shift
  obj="$ROOT/build/sf-$name"; mkdir -p "$obj"
  flags="--target=aarch64-linux-android29 -std=c++17 -O3 -fno-exceptions -DNDEBUG -DIS_64BIT -DUSE_POPCNT -DUSE_NEON=8 -DNNUE_EMBEDDING_OFF -pthread -fPIE $*"
  (cd "$SRC"; find . -name '*.cpp' | grep -Ev '^./(incbin|universal)/') | xargs -P "$JOBS" -I{} sh -c "o=\"$obj/\$(echo {} | tr '/.' '__').o\"; \"$CXX\" $flags -c \"$SRC/{}\" -o \"\$o\"" 
  "$CXX" --target=aarch64-linux-android29 -pie -Wl,-z,max-page-size=16384 -static-libstdc++ -pthread -O3 "$obj"/*.o -o "$OUT/libstockfish_$name.so"
  "$BIN/llvm-strip$EXE" "$OUT/libstockfish_$name.so"
  ls -la "$OUT/libstockfish_$name.so"
}
build armv8
build dotprod -march=armv8.2-a+dotprod -DUSE_NEON_DOTPROD
mkdir -p "$ROOT/app/src/main/assets"
NET=$(grep -o 'nn-[0-9a-f]*\.nnue' "$SRC/evaluate.h" | head -1)
[ -f "$ROOT/app/src/main/assets/$NET" ] || curl -fsSL -o "$ROOT/app/src/main/assets/$NET" "https://tests.stockfishchess.org/api/nn/$NET"
# Stockfish names each net after the start of its sha256, so the download can be verified without a stored hash
WANT=${NET#nn-}; WANT=${WANT%.nnue}
GOT=$(sha256sum "$ROOT/app/src/main/assets/$NET" | cut -c1-${#WANT})
[ "$GOT" = "$WANT" ] || { echo "NNUE net checksum mismatch ($GOT != $WANT)" >&2; rm -f "$ROOT/app/src/main/assets/$NET"; exit 1; }
