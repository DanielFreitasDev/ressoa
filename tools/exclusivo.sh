#!/bin/bash
# Só um processo por vez usa cada recurso pesado (gradle, emulador). Quem chega depois espera.
# Uso: tools/exclusivo.sh gradle ./gradlew :app:assembleDebug
set -u
nome=${1:?informe o recurso: gradle ou emulador}; shift
exec 9>"${XDG_RUNTIME_DIR:-/tmp}/ressoa-$nome.lock"
flock -w 3600 9 || { echo "a trava '$nome' não liberou em 1 hora" >&2; exit 75; }
# O 9>&- fecha a trava no processo filho: sem isso, o daemon do Gradle ficaria com ela para sempre.
"$@" 9>&-
