#!/usr/bin/env bash
# Gradle em fila (um build por vez) e com prioridade baixa. Uso: tools/g.sh :app:assembleDebug
set -euo pipefail
raiz="$(cd "$(dirname "$0")/.." && pwd)"
# Se faltar memória no computador, é este processo que o sistema derruba primeiro, e não os serviços da casa.
exec "$raiz/tools/exclusivo.sh" gradle choom -n 500 -- nice -n 5 "$raiz/gradlew" -p "${PROJETO:-$raiz}" "$@"
