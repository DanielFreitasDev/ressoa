#!/usr/bin/env bash
# Desenha efeitos na placa de vídeo do computador e salva quadros. Compila antes, se precisar.
# Uso: tools/lab.sh --effect plate --theme dark,light --script "0 hz 60; 0.2 play; 3 stop" --at 0,1,2,4 --out /tmp/quadros
set -euo pipefail
raiz="$(cd "$(dirname "$0")/.." && pwd)"
[ "${SEM_BUILD:-0}" = 1 ] || { SO_COMPILAR=1 "$raiz/tools/motor.sh"; "$raiz/tools/g.sh" :visual-lab:installDist --console=plain -q; }
# RESSOA_PLACA=1 desenha na segunda placa que o EGL lista: outra marca não perdoa as mesmas coisas.
[ -n "${RESSOA_PLACA:-}" ] || export __EGL_VENDOR_LIBRARY_FILENAMES=/usr/share/glvnd/egl_vendor.d/10_nvidia.json
export JAVA_OPTS="-Dressoa.native=$raiz/build/host/libressoa.so -Dressoa.root=$raiz"
exec "$raiz/visual-lab/build/install/visual-lab/bin/visual-lab" "$@"
