---
name: gotcha-emulador-android-17
description: O emulador do Android 17 não termina o boot sem dois recursos ligados, e fica mudo com -no-window.
type: gotcha
category: ambiente
date: 2026-12-23
---

**Sintoma 1:** o boot nunca termina. No log, o SurfaceFlinger cai em repetição com
`Assertion failed: !rcEnc->featureInfo()->hasReadColorBufferDma`.

**Correção:** ligar `-feature GLDirectMem,HasSharedSlotsHostMemoryAllocator` e usar a imagem na revisão 8 ou mais nova.
Só `GLDirectMem` não basta.

**Sintoma 2:** `Could not init 'pa' audio driver`, e nada sai no PipeWire.

**Causa:** `-no-window` chama outro executável, compilado sem PulseAudio.

**Correção:** `-qt-hide-window`, que esconde a janela do executável completo.

**Sintoma 3:** a gravação da saída tem saltos na onda. Com a máquina cheia (carga 22 em 12 threads) foram de 47 a 71 cortes em
5 s; com carga 8, nenhum corte em 6 s.

**Como medir:** `tools/medir_saida.py` usa o maior trecho sem corte e conta os cortes à parte. `QEMU_PA_SAMPLES` acima de 4096
piora: o som sai em rajadas.

**Evidência:** `tools/emulador.sh` com os recursos ligados; 60,0000 Hz medidos em 5,97 s seguidos.
