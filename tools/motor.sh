#!/usr/bin/env bash
# Compila o motor no Linux e roda os testes. Uso: tools/motor.sh [filtro]
#   RTSAN=1     acusa espera, trava ou pedido de memória na thread do som
#   ASAN=1      acusa memória usada fora do lugar e conta sem resultado definido
#   VALGRIND=1  acusa leitura de memória que ninguém preencheu (leva dez minutos)
set -euo pipefail
raiz="$(cd "$(dirname "$0")/.." && pwd)"
sdk="${ANDROID_HOME:-$HOME/Android/Sdk}"
bin="$(ls -d "$sdk"/cmake/*/bin 2>/dev/null | sort -V | tail -1)"
pasta="$raiz/build/host"; extra=(); alvo=(); antes=()
if [ "${RTSAN:-0}" = 1 ]; then pasta="$raiz/build/host-rtsan"; extra=(-DRESSOA_REALTIME_CHECK=ON); fi
if [ "${ASAN:-0}" = 1 ]; then
  pasta="$raiz/build/host-asan"; alvo=(--target ressoa_testes)
  extra=("-DCMAKE_CXX_FLAGS=-fsanitize=address,undefined -fno-sanitize-recover=all")
fi
if [ "${VALGRIND:-0}" = 1 ]; then antes=(valgrind -q --error-exitcode=1); fi
cxx="$(command -v clang++-22 || command -v clang++)"
if [ ! -f "$pasta/build.ninja" ]; then
  "$bin/cmake" -S "$raiz/engine-android/src/main/cpp" -B "$pasta" -G Ninja -DCMAKE_MAKE_PROGRAM="$bin/ninja" \
    -DCMAKE_CXX_COMPILER="$cxx" -DCMAKE_BUILD_TYPE=RelWithDebInfo "${extra[@]}" > /dev/null
fi
"$bin/cmake" --build "$pasta" "${alvo[@]}" | { grep -E "error|warning|FAILED" || true; }
[ "${SO_COMPILAR:-0}" = 1 ] || "${antes[@]}" "$pasta/ressoa_testes" "$@"
