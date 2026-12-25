---
name: bug-aparelho-informa-atraso-impossivel
description: No emulador do Android 13, a saída informava o som 4,6 s atrás do real, e o palco e a agulha da música seguiam esse número
type: bug
category: audio
date: 2026-12-25
---

**Sintoma:** no Android 13, a tecla acendia, o som saía em 0,2 s, e a corda só se mexia 4,6 s depois. A agulha da música andava com o mesmo
atraso. Nos sons contínuos ninguém percebia: a cena já estava em movimento.

**Causa:** o palco segue o instante que o Android diz estar soando (`getTimestamp`). Essa conta vem do programa do fabricante que fala com o
chip de som, e o do emulador se perde depois de alguns engasgos: passa a informar segundos de atraso, quando a fila tem centésimos.

**Correção:** `HeardClock` recusa a medida que diz que o som está mais de um segundo longe do que já foi entregue. Vale a última boa, que anda
com o relógio; sem nenhuma, vale o tamanho da fila. Ao fechar a saída, o registro do app conta quantas medidas foram recusadas.

**Como não repetir:** número que vem do aparelho se confere contra o que é fisicamente possível. E prove o palco com um toque curto, porque
som contínuo esconde o atraso.

**Evidência:** a tela filmada com três toques: 4,60, 4,65 e 4,62 s entre a tecla e a corda. `testes_saida.cpp` cobre a conta.
