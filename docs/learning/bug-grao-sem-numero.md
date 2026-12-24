---
name: bug-grao-sem-numero
description: Um sorteio em cada dez mil tirava a raiz de um número negativo, e o grão sorteado sumia da tela para sempre.
type: bug
category: visual
date: 2026-12-24
---

**Sintoma:** nenhum que se veja em uma foto. Efeitos que ficam horas na tela iam perdendo grãos, alguns por quadro.

**Causa:** o sorteio em sino usa `sqrt(-2.0 * log(sorteio + 1e-4))`. Com o sorteio muito perto de 1, o logaritmo passa de zero e a raiz é
de um número negativo. Na placa de vídeo isso dá NaN. O lugar do grão vira NaN, e nenhuma conta seguinte o traz de volta.

**Correção:** uma função só, `strays`, que nunca tira raiz de negativo, usada pelos cinco efeitos que sorteiam assim.

**Como não repetir:** efeito que guarda o estado de um quadro para o outro guarda também o erro. Leia o buffer de volta e conte os números
que não são números; olhar a tela não serve. Em GLSL, também não têm resultado `pow` de negativo, `atan(0, 0)` e `normalize` de zero.

**Evidência:** `GrainReadingTest` com a conta antiga: Placa 1 a 3 grãos perdidos por desenho, Osciloscópio 5 e 8. Com a nova, nenhum.
