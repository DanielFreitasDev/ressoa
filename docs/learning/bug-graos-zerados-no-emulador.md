---
name: bug-graos-zerados-no-emulador
description: Depois de um desenho que começa no meio do buffer, o OpenGL do emulador lê o desenho seguinte do lugar errado.
type: bug
category: visual
date: 2026-12-24
---

**Sintoma:** só no emulador. No Osciloscópio, uma bola colorida parada no centro do palco e um cordão com 16 mil grãos em vez de 61 mil.
Nas Formas, o círculo grande ralo. Nas Cordas, a limalha da corda do Dó não se mexia quando o Dó tocava.

**Causa:** o tradutor do emulador atende um `glDrawArrays` com `first` diferente de zero mudando o endereço da leitura, e esquece de
voltar. O desenho seguinte, que começa em zero, lê a partir do `first` anterior: repete os grãos de outra fatia. O que passa do fim do
buffer chega zerado, e zero é o centro do palco.

**Correção:** a nossa interface de desenho (`Gl.drawArrays`) não tem mais `first`. Quem desenha um pedaço da memória aponta um vetor de
vértices para ele, com `Gl.readGrains`, e começa do zero.

**Como não repetir:** o laboratório não mostra isto, porque fala direto com a placa. E contar grãos zerados não basta: em Formas e Cordas
cada fatia cabia inteira, então nenhum grão chegava vazio, só o errado. Olhe no aparelho figura por figura. E não conte com `gl_VertexID`
depois de um `first`: lá ele recomeça do zero a cada desenho.

**Evidência:** no emulador, 45.056 de 61.440 grãos zerados no tema escuro e 36.864 de 53.248 no claro. Depois, nenhum, nos 11 efeitos.
