#!/usr/bin/env bash
# Compila o motor no Linux e roda os testes. Uso: tools/motor.sh [filtro]   (RTSAN=1 liga o verificador de tempo real)
set -euo pipefail
raiz="$(cd "$(dirname "$0")/.." && pwd)"
sdk="${ANDROID_HOME:-$HOME/Android/Sdk}"
bin="$(ls -d "$sdk"/cmake/*/bin 2>/dev/null | sort -V | tail -1)"
pasta="$raiz/build/host"; extra=()
if [ "${RTSAN:-0}" = 1 ]; then pasta="$raiz/build/host-rtsan"; extra=(-DRESSOA_REALTIME_CHECK=ON); fi
cxx="$(command -v clang++-22 || command -v clang++)"
if [ ! -f "$pasta/build.ninja" ]; then
  "$bin/cmake" -S "$raiz/engine-android/src/main/cpp" -B "$pasta" -G Ninja -DCMAKE_MAKE_PROGRAM="$bin/ninja" \
    -DCMAKE_CXX_COMPILER="$cxx" -DCMAKE_BUILD_TYPE=RelWithDebInfo "${extra[@]}" > /dev/null
fi
"$bin/cmake" --build "$pasta" | { grep -E "error|warning|FAILED" || true; }
[ "${SO_COMPILAR:-0}" = 1 ] || "$pasta/ressoa_testes" "$@"
