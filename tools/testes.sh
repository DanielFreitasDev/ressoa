#!/usr/bin/env bash
# Roda todos os testes: o motor em C++, o mesmo motor sob o verificador de tempo real, e o Kotlin com as capturas de tela.
# Uso: tools/testes.sh [opções do Gradle]
set -euo pipefail
raiz="$(cd "$(dirname "$0")/.." && pwd)"
"$raiz/tools/motor.sh"
# Dentro do verificador, qualquer alocação, trava ou acesso a arquivo na linha do som derruba o teste.
RTSAN=1 "$raiz/tools/motor.sh"
exec "$raiz/tools/g.sh" testDebugUnitTest :theory:test :engine:test :visual:test :visual-lab:test :studio:test --continue --console=plain "$@"
