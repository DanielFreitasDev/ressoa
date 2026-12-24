---
name: bug-clarao-em-um-pedaco-da-tela
description: No tema claro, dois efeitos piscavam mais de três vezes por segundo em parte da tela, e a luz média da tela não mostrava.
type: bug
category: visual
date: 2026-12-24
---

**Sintoma:** no drop de uma faixa de 175 BPM, o Osciloscópio claro tinha nove clarões por segundo, e Cordas, quatro. O limite do app é três.

**Causa:** os testes antigos olhavam a luz média da tela. Um traço que salta de lugar apaga uma região e acende outra, e na média uma
coisa esconde a outra. No Osciloscópio, o traço mudava de forma depressa demais, e no começo do drop trocava de uma vez a cada quadro. Em
Cordas, o véu claro abria e fechava a cada batida.

**Correção:** o traço ganhou peso, com um limite de velocidade, e só corta seco nos primeiros 0,05 s do drop. As cordas fecham em 0,30 s,
com um véu mais leve.

**Como não repetir:** clarão se conta por região. `LightWatch` divide a tela em 32 quadrados e conta quando oito deles clareiam juntos.
Efeito novo entra no `FlashTest`, nos dois temas, com a faixa de bateria mais cerrada.

**Evidência:** `FlashTest`: 12 efeitos, 2 temas, 175 BPM; o pior segundo tem 2 clarões.
