#!/usr/bin/env bash
# Roda todos os testes: o motor em C++, o mesmo motor sob o verificador de tempo real, e o Kotlin com as capturas de tela.
# Uso: tools/testes.sh [opções do Gradle]
set -euo pipefail
raiz="$(cd "$(dirname "$0")/.." && pwd)"
falhou=0
# Uma falha no motor não esconde as do resto: tudo roda, e o resultado sai no fim.
"$raiz/tools/motor.sh" || falhou=1
# Dentro do verificador, qualquer alocação, trava ou acesso a arquivo na linha do som derruba o teste.
RTSAN=1 "$raiz/tools/motor.sh" || falhou=1
"$raiz/tools/g.sh" testDebugUnitTest :theory:test :engine:test :visual:test :visual-lab:test :studio:test \
  --continue --console=plain "$@" || falhou=1
exit "$falhou"
