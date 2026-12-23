---
name: gotcha-batida-pelo-espectro
description: O espectro borra o ataque do bumbo, e no instante do ataque um baixo é igual a ele; a confirmação vem 50 ms depois.
type: gotcha
category: som
date: 2026-12-23
---

**Sintoma:** o detector de batida perdia bumbos e marcava outros atrasados quando lia o espectro que os efeitos já usavam. Depois, já lendo
o volume do grave, ele confundia o baixo galopante de uma faixa de psytrance com bumbo: 13 batidas a mais em 40 s. Mexer nos números não
resolvia: o que acertava as eletrônicas errava as músicas com bumbo gravado, e o contrário.

**Causa:** com 4096 amostras a 48 kHz, cada espectro resume 85 ms de som, e o ataque do bumbo dura menos de 10 ms. E, no instante do ataque,
uma nota de baixo e um bumbo são iguais. A diferença só aparece depois: o tom do bumbo despenca, e o da nota fica onde estava.

**O que funciona:** dois tempos. Um ataque no grave levanta a suspeita, e 50 ms depois a força em três faixas (60 a 90, 90 a 130 e 130 a
200 Hz) diz se foi bumbo. A régua é relativa: cada música tem um bumbo que se repete, e passa quem se parece com as últimas batidas aceitas.
A espera não atrasa o desenho, porque o som de um arquivo é calculado pelo menos 80 ms antes de ser ouvido. A regra está em `KickFinder`. A
vibração, que não pode esperar, usa `BeatDetector`, que só segue o volume.

**Evidência:** com cada música medida fora do treino, 97,5% dos bumbos e 6,0% de batidas a mais em 16 eletrônicas (antes, 96,6% e 12,6%);
98,6% e 3,8% em 6 músicas com bumbo gravado (antes, 91,8% e 12,2%); 98,9% e 4,4% em 60 misturas sorteadas, metade com voz (antes, 98,9% e
7,5%). `KickFinderTest`, `ProbeTest` e `LabTest`.
