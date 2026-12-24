---
name: bug-wav-e-flac-lidos-errado
description: Pedir ponto flutuante ao decodificador fazia todo WAV e FLAC chegar como números inválidos, com o som cortado e a tela preta.
type: bug
category: som
date: 2026-12-23
---

**Sintoma:** em "Do meu celular", WAV e FLAC tocavam aos pedaços, sem o desenho do volume, e o fundo do palco ficava preto no tema claro.
MP3, M4A e OGG tocavam certo.

**Causa:** `PcmReader` mudava `KEY_PCM_ENCODING` para ponto flutuante em todo arquivo. No MP3 isso é um pedido: diz como o som deve sair do
decodificador. De um WAV ou FLAC o `MediaExtractor` já entrega o som pronto (`audio/raw`), e ali o mesmo campo descreve como os números
estão guardados. Com ele trocado, o Android leu 16 bits como ponto flutuante: metade das amostras, muitas delas NaN. Um NaN atravessa
filtros e shaders, então o motor calava e a placa era pintada de preto.

**Correção:** o pedido só vai para o que ainda precisa ser decodificado. E `Pcm` troca por silêncio o número que nenhuma gravação teria.

**Como não repetir:** teste de computador não pega isto: o extrator de mentira entrega o que se manda entregar. O que depende de um
decodificador do aparelho se confere no aparelho, com um arquivo de cada formato comparado com o som que o gerou.

**Evidência:** `PcmReaderTest`, no emulador. Antes: 12 mil quadros em vez de 24 mil e semelhança NaN nos cinco arquivos sem perda.
