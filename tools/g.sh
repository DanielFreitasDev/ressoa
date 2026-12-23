#!/usr/bin/env bash
# Gradle em fila (um build por vez) e com prioridade baixa. Uso: tools/g.sh :app:assembleDebug
# FILA=gradle-principal usa uma segunda fila: serve a quem integra não esperar por todas as cópias de trabalho.
set -euo pipefail
raiz="$(cd "$(dirname "$0")/.." && pwd)"
# Se faltar memória no computador, é este processo que o sistema derruba primeiro, e não os serviços da casa.
exec "$raiz/tools/exclusivo.sh" "${FILA:-gradle}" choom -n 500 -- nice -n 5 "$raiz/gradlew" -p "${PROJETO:-$raiz}" "$@"
