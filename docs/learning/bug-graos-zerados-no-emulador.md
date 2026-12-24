---
name: bug-graos-zerados-no-emulador
description: Depois de um desenho que começa no meio do buffer, o OpenGL do emulador lia só uma parte dos grãos do desenho seguinte.
type: bug
category: visual
date: 2026-12-24
---

**Sintoma:** só no emulador, uma bola colorida parada no centro do palco no Osciloscópio, e um cordão ralo, com 16 mil grãos em vez de 61
mil.

**Causa:** depois de um `glDrawArrays` com `first` diferente de zero, o tradutor do emulador guarda "tamanho menos `first`" como limite de
leitura. O desenho seguinte, que começa em zero, lê só até ali. O resto dos grãos chega zerado, e zero é o centro do palco.

**Correção:** todo desenho de grãos começa em zero, com o vetor de vértices apontado para a fatia dele (`Gl.readGrains`).

**Como não repetir:** o laboratório não mostra isto, porque fala direto com a placa. Rode `GrainReadingTest` também no aparelho. E não
conte com `gl_VertexID` depois de um `first`: lá ele recomeça do zero a cada desenho, e aqui não.

**Evidência:** no emulador, 45.056 de 61.440 grãos zerados no tema escuro e 36.864 de 53.248 no claro. Depois, nenhum, nos 11 efeitos.
