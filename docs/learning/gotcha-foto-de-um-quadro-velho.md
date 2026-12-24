---
name: gotcha-foto-de-um-quadro-velho
description: No Android 37 simulado, a thread de desenho pula quadros muito próximos, e a foto da tela saía branca ou com o quadro anterior.
type: gotcha
category: testes
date: 2026-12-24
---

**Sintoma:** no GitHub, duas telas saíram inteiras brancas. Aqui tudo passava. Repetindo a mesma foto no mesmo processo, as falhas
começavam depois de umas trezentas e cresciam até quase todas. Só as telas escuras e paradas falhavam.

**Causa:** no Android 37, o Robolectric pinta a janela de verdade, na thread de desenho, e a foto lê o que já foi pintado. Essa thread pula
o quadro pedido menos de 2 ms depois do anterior, porque entende que já desenhou naquele pulso da tela, e só o pinta 16 ms mais tarde, no
relógio de verdade. No teste os quadros nascem quase juntos. Quanto mais rápido o computador e mais aquecido o teste, mais a foto chega
antes desses 16 ms. As telas claras escapavam porque pintam um quadro a mais, o da barra de status.

**Correção:** antes da foto, `paintNow`, em `Shots.kt`, força a pintura do quadro atual em todas as janelas (`forceDrawNextFrame`) e espera
a thread de desenho terminar (`fence`). Custa 4 ms por foto.

**Como não repetir:** foto que sai errada às vezes, e certa ao repetir sem mudar nada, aponta para a foto, e não para a tela. Repita a
mesma centenas de vezes no mesmo processo e conte: com a causa certa, o número vai a zero. Se a foto mostra a tela de antes de um toque,
veja também `gotcha-tela-congelada-no-teste`.

**Evidência:** `sem caixinha`, de `SpeakerShots`, repetido: 118 falhas em 1.200 fotos sem nada, 150 em 1.500 só com a espera, 0 em 1.500
com a pintura forçada. A regra dos 2 ms está em `CanvasContext::prepareTree`, no código do Android.
