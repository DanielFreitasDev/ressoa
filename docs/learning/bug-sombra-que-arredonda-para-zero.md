---
name: bug-sombra-que-arredonda-para-zero
description: Uma sombra que escurece menos de um tom some na cor de 8 bits, mesmo que milhares delas caiam no mesmo lugar
type: bug
category: visual
date: 2026-12-24
---

# Mil sombras fracas somavam zero

## Sintoma

No Lissajous, a sombra do cordão tinha uma falha no ponto em que a figura mais sobe. Perto da falha, ela ficava de um cinza liso, sem grão.
No tema escuro, metade da sombra nunca aparecia.

## Causa

A sombra de cada grão clareia com a altura, porque se espalha. Lá em cima, cada uma escurecia menos de meio tom, e a imagem da tela, que
guarda 256 tons, arredondava isso para nada. Dez mil vezes nada é nada. Um pouco acima desse valor, a soma parava em um cinza fixo: o tom em
que um passo volta a valer menos de meio. A placa escura tem uns 24 tons, e por isso ali o corte vem muito antes.

## Correção

Com a altura, passa a cair a quantidade de sombras, e não a força de cada uma abaixo de um mínimo (0,026 no claro e 0,080 no escuro). Quem
fica é sorteado pelo número do grão, para não tremer. A soma dá o mesmo resultado, e a placa de vídeo ainda desenha menos.

## Como não repetir

Quando muitos desenhos fracos se somam, pergunte quanto vale cada um em tons da tela. O `PrecisionTest` desenha o mesmo quadro em uma imagem
de 8 bits e em outra de alta precisão, e compara as duas em todos os efeitos em OpenGL.

## Evidência

Maior diferença entre as duas imagens no Lissajous: 58,6 tons no claro e 16,4 no escuro antes; 6,4 e 5,7 depois. Nos outros dez efeitos, no
máximo 6,1. Tempo de placa em 1440 × 3120: de 0,80 e 0,84 ms para 0,65 e 0,62 ms.
