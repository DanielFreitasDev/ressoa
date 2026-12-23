#!/usr/bin/env bash
# Toca, mede e exporta as músicas no computador. Ex.: tools/estudio.sh faixas fur-elise
# Precisa do motor compilado (SO_COMPILAR=1 tools/motor.sh) e do módulo montado (tools/g.sh :studio:installDist).
set -euo pipefail
raiz="$(cd "$(dirname "$0")/.." && pwd)"
java="${JAVA_HOME:+$JAVA_HOME/bin/}java"
exec "$java" -Xmx1200m -XX:+UseSerialGC --enable-native-access=ALL-UNNAMED \
  -Dressoa.native="$raiz/build/host/libressoa.so" -Dressoa.root="$raiz" ${RESSOA_THREADS:+-Dressoa.threads="$RESSOA_THREADS"} \
  -cp "$raiz/studio/build/install/studio/lib/*" app.ressoa.studio.MainKt "$@"
