---
name: bug-grao-sem-tamanho
description: Um grão que encolhia até o tamanho zero aparecia como um quadradinho cinza, porque a conta do contorno dividia por zero.
type: bug
category: visual
date: 2026-12-23
---

**Sintoma:** com o som parado, sobravam na tela uns quadradinhos: um ponto escuro de 2 pixels e uma mancha cinza de 7, sempre retos.

**Causa:** `putGrain` divide pelo tamanho do grão para saber onde fica a borda dele. Com tamanho zero dá infinito, a conta seguinte dá NaN,
e a placa de vídeo pinta o ponto inteiro em vez de nada.

**Correção:** grão sem tamanho sai da tela. E a sombra de um grão menor que um ponto perde tinta junto com ele.

**Como não repetir:** o que some encolhendo passa por zero. Desenhe um grão em tamanhos decrescentes e meça a tinta: ela só pode cair.

**Evidência:** `GrainTest`. Antes: tamanho zero deixava a tinta de um grão de 1 pixel.
