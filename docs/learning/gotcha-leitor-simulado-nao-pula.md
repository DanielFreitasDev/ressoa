---
name: gotcha-leitor-simulado-nao-pula
description: O leitor de som simulado do Robolectric não pula para um ponto. Um teste que pede "aos 12 s" lê do começo, sem erro.
type: gotcha
category: testes
date: 2026-12-24
---

**Sintoma:** o teste que abria um arquivo no ponto guardado passava, mas a medida mostrava que o som vinha do começo.

**Causa:** `ShadowMediaExtractor` não implementa `seekTo` nem `getSampleTime`. As chamadas não dão erro: a primeira não faz nada, e a
segunda responde zero.

**Correção:** `SeekingExtractor`, em `DeckFailureTest`, completa o simulado: pula de verdade e diz onde está.

**Como não repetir:** antes de confiar em um teste sobre uma peça simulada do Android, confira se o simulado implementa o que ele usa. Uma
boa prova é estragar o código de propósito: o teste tem que falhar.

**Evidência:** `DeckFailureTest`, "o arquivo da ultima vez abre parado no mesmo ponto e segue dali".
