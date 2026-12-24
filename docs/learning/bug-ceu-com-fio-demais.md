---
name: bug-ceu-com-fio-demais
description: Uma única música do catálogo tinha um fio de estrela além do lugar reservado, e a Constelação fechava o app.
type: bug
category: visual
date: 2026-12-24
---

**Sintoma:** nenhum, até uma sonda passar o catálogo inteiro pelo laboratório: o "Inverno" fechava o app na Constelação. No automático ela
é a última cena de toda música, então bastava ouvir o "Inverno" até perto do fim. A versão 0.9.0 saiu assim.

**Causa:** o desenho reservava lugar para 90 fios entre estrelas, e essa música tem 91. O mapa limitava as estrelas a 60, mas dava uma a
mais a cada altura nova, e ninguém conferia os fios. Um arquivo MIDI com melodia variada passaria longe do limite.

**Correção:** `StarMap` declara o máximo de estrelas e de fios e o garante. `StarSky` reserva lugar pelas mesmas constantes.

**Como não repetir:** o limite é de quem preenche, e quem reserva lugar usa a constante dele. E passe o catálogo inteiro por todo código
que lê música: os testes dos efeitos usavam sempre as mesmas poucas.

**Evidência:** `AnySongTest`: 202 músicas do app, 48 compostas e 40 sorteadas passam pelos doze efeitos em 40 s. `StarMapTest` confere o
limite com melodias de todas as teclas.
