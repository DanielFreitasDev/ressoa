#!/usr/bin/env bash
# Conta tudo o que vem no app, nas mesmas listas que as telas leem, e falha se faltar algo do que foi pedido.
set -uo pipefail
raiz="$(cd "$(dirname "$0")/.." && pwd)"
registro="$(mktemp)"
trap 'rm -f "$registro"' EXIT
"$raiz/tools/g.sh" :app:testDebugUnitTest --tests '*CountsTest*' --rerun --info --console=plain > "$registro" 2>&1
codigo=$?
sed -n 's/^ *CONTAGEM /  /p' "$registro"
# Sem isto, uma falha de compilação sairia como uma contagem vazia, sem dizer o motivo.
if [ "$codigo" -ne 0 ]; then
  grep -A 40 -m 1 -E '^(FAILURE|e: )|FAILED$' "$registro" || tail -n 40 "$registro"
fi
exit "$codigo"
