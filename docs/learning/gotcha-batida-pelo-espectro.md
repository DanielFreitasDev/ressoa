---
name: gotcha-batida-pelo-espectro
description: A janela do espectro dura 85 ms e borra o ataque; o bumbo se acha no volume da faixa grave.
type: gotcha
category: som
date: 2026-12-23
---

**Sintoma:** o detector de batida perdia bumbos e marcava outros atrasados quando lia o espectro que os efeitos já usavam.

**Causa:** com 4096 amostras a 48 kHz, cada espectro resume 85 ms de som. O ataque do bumbo dura menos de 10 ms e some na média, e uma
nota grave longa parece uma batida.

**O que funciona:** seguir o volume da faixa de 70 a 150 Hz, somado a um quarto da faixa de 150 a 400 Hz, com subida de 2 ms e descida de
45 ms, e comparar com o que a música vinha fazendo. A regra completa está em `BeatDetector`.

**Evidência:** em 40 misturas sorteadas o detector achou 98,9% dos bumbos, com 2,7% de sobras; com voz por cima, 92,9% e 10,8%. Em arquivo,
contra a partitura das faixas do app: 74 de 74, 78 de 79, 64 de 66 e 51 de 51 (`ProbeTest`).
