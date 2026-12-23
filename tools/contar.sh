#!/usr/bin/env bash
# Conta tudo o que vem no app, nas mesmas listas que as telas leem, e falha se faltar algo do que foi pedido.
set -uo pipefail
raiz="$(cd "$(dirname "$0")/.." && pwd)"
"$raiz/tools/g.sh" :app:testDebugUnitTest --tests '*CountsTest*' --rerun --info --console=plain 2>&1 | sed -n 's/^ *CONTAGEM /  /p'
exit "${PIPESTATUS[0]}"
