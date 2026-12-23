---
name: gotcha-volume-das-faixas
description: Volumes de faixa escritos sem ouvir deixam a melodia encoberta em mais da metade do tempo; a mistura precisa ser medida.
type: gotcha
category: musica
date: 2026-12-23
---

**Sintoma:** arranjos corretos na partitura, mas a melodia ficava 2 LU ou mais abaixo do resto em 57% do tempo, na média das 109 músicas.

**Causa:** cada timbre soa em um volume próprio, que muda com a altura, a força e a duração da nota. Quem escreve o arranjo não ouve isso.

**O que funciona:** estimar o volume de cada faixa pela tabela medida dos timbres (`LoudnessModel`, erro médio de 0,2 dB) e pôr cada
papel no seu lugar atrás da melodia (`AutoMix`). O tempo encoberto caiu para 5%. Medir tocando tudo dá o mesmo resultado e leva uma hora
no lugar de 3 segundos.

**Cuidados:** quem muda ou cria um timbre roda `tools/estudio.sh timbres` (um teste cobra). A mistura parte sempre do volume escrito no
arranjo, senão cada nova rodada empurra as faixas mais um pouco. O compressor da mesa sobe a música suave em até 3 dB: a conta do volume
total precisa incluí-lo (`LoudnessModel.glued`).

**Evidência:** `AutoMixTest`, `TimbreTableTest` e `tools/estudio.sh faixas`.
