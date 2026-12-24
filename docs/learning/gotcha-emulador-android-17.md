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

**Sintoma 3:** a gravação da saída tem saltos na onda, e o app não anotou falha nenhuma.

**Causa:** quando a ponte de som do emulador se atrasa, ela enfia 34 amostras de chiado (±2 passos de 16 bits) a cada quatro blocos do
Android, e o som do app continua no ponto exato em que parou. O caminho até a gravação também perde blocos de 256 amostras, tamanho que nem
o app nem o Android usam. Fotografar a tela durante a gravação provoca os dois: foram 13 cortes em 10 s com fotos e nenhum sem elas.

**Como medir:** `emenda`, em `tools/medir_saida.py`, tira os pedaços enfiados pela assinatura deles. O corte que sobrar pode ser do app, e
quem decide é a linha `saída fechada: N blocos, 0 falhas` no registro. Nunca fotografe durante uma gravação. `QEMU_PA_SAMPLES` acima de 4096
piora: o som sai em rajadas.

**Evidência:** `tools/emulador.sh` com os recursos ligados; 20, 60, 440, 1.000 e 10.000 Hz medidos com erro de 0,0000 Hz e sem corte.
