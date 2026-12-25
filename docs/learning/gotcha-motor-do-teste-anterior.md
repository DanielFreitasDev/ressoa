---
name: gotcha-motor-do-teste-anterior
description: Uma corrotina cancelada em um teste acordava no seguinte e desligava o arquivo do motor novo, nascido no mesmo endereço.
type: gotcha
category: testes
date: 2026-12-25
---

**Sintoma:** com a máquina cheia, `DeckFailureTest > a fila anda um arquivo por vez…` ficou 40 segundos com o arquivo "tocando" e parado em
0,0. Em quarenta repetições isoladas, nenhuma falha.

**Causa:** cancelar um escopo não espera as corrotinas dele. A do teste anterior ainda fechava o arquivo quando o motor foi apagado, e só
depois mandou o motor soltá-lo. O motor do teste seguinte costuma nascer no mesmo endereço de memória: foi ele que perdeu o arquivo. No
app isso não acontece, porque o motor dele vive tanto quanto o processo.

**Correção:** `scope.stopAll()`, que cancela e espera, antes de `engine.close()`, em toda classe de teste que fecha um motor.

**Regra:** falha rara com a máquina cheia tem uma ordem que a provoca. Aqui, provocar o fechamento lento logo antes do teste mostrou a falha
em 2 de 6 tentativas; com a espera, em nenhuma.

**Evidência:** `StopAll.kt`, em `:shots`.
