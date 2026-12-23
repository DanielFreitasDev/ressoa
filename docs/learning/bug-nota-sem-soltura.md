---
name: bug-nota-sem-soltura
description: Nota tocada sem ninguém para soltar contava como presa para sempre, e o som de Brincar abaixava a cada toque; medir pelo pico escondia isso.
type: bug
category: som
date: 2026-12-23
---

**Sintoma:** em Brincar, o som ficava mais baixo quanto mais se brincava (20 dB em oito foguetes), e um toque nos tambores soava 21 dB mais
baixo que um no mar. Nos testes tudo parecia certo, porque o pico das cenas era parecido.

**Causa:** para dez dedos não estourarem, a força de cada nota diminui com o número de notas presas. Foguete, gota e tambor tocam e
esquecem: ninguém chama `release`, e a conta só subia.

**Correção:** duas funções em `KidSound`: `strike`, para a nota que acaba sozinha e não entra na conta, e `hold`, para a que o dedo segura.

**Como não repetir:** comparar volumes pelo LUFS momentâneo, que imita o ouvido, e não pelo pico: uma batida curta e uma nota longa com o
mesmo pico soam muito diferentes. Testar também depois de muito uso, e não só o primeiro toque.

**Evidência:** `brincar por muito tempo nao abaixa o som` e `trocar de cena nao muda o volume de um toque`, em `PlaySoundTest`.
