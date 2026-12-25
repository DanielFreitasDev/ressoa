#!/bin/bash
# Liga um emulador do Ressoa desenhado pela NVIDIA, com o som indo para uma saída virtual que dá para gravar.
#
# Uso: tools/emulador.sh [avd] [porta] [opções do emulador]      padrão: ressoa_s24 5590
#      tools/emulador.sh ressoa_s24 5590 -wipe-data              liga como saído da caixa
#      SAIDA=ressoa_teste2 tools/emulador.sh ressoa_a13 5592     com outra saída, para um não soar na medida do outro
#
# A imagem do Android 17 lê a tela por memória compartilhada, e o emulador 37.3 só oferece isso com os dois recursos de
# FEATURES ligados. Sem eles, o SurfaceFlinger cai em repetição e o boot nunca termina.
#
# A janela fica escondida com -qt-hide-window, e não com -no-window: a versão sem janela é compilada sem áudio.
set -euo pipefail
avd=${1:-ressoa_s24}
porta=${2:-5590}
sdk=${ANDROID_HOME:-$HOME/Android/Sdk}
FEATURES=GLDirectMem,HasSharedSlotsHostMemoryAllocator

saida=${SAIDA:-ressoa_teste}
if ! pactl list short sinks | cut -f2 | grep -qx "$saida"; then
  pactl load-module module-null-sink sink_name="$saida" rate=48000 channels=2 format=float32le \
    sink_properties=device.description="$saida" >/dev/null
fi

export PULSE_SINK=$saida
# 48 kHz evita uma conversão para 44,1 no caminho. Um buffer maior que este piora: o som sai em rajadas, com buracos entre elas.
export QEMU_AUDIO_DAC_FIXED_FREQ=48000 QEMU_PA_SAMPLES=${QEMU_PA_SAMPLES:-4096}
export __NV_PRIME_RENDER_OFFLOAD=1 __GLX_VENDOR_LIBRARY_NAME=nvidia
export __EGL_VENDOR_LIBRARY_FILENAMES=/usr/share/glvnd/egl_vendor.d/10_nvidia.json
exec "$sdk/emulator/emulator" -avd "$avd" -port "$porta" -gpu host -feature "$FEATURES" \
  -qt-hide-window -no-boot-anim -no-snapshot -audio pa -memory 3072 "${@:3}"
