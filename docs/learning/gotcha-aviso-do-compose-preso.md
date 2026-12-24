---
name: gotcha-aviso-do-compose-preso
description: Às vezes uma classe inteira de testes de tela falha como se os toques não existissem, porque o aviso do Compose se perdeu.
type: gotcha
category: testes
date: 2026-12-23
---

**Sintoma:** em uma de doze repetições, sete dos treze testes de `CreateUiTest` falharam de uma vez. O toque mudava o estado, mas a tela
continuava a de antes: "não está na tela: Travar Melodia". Nas outras onze, tudo passava.

**Causa:** o Compose avisa que um estado mudou por uma mensagem na fila da tela e guarda, em uma variável estática, que já mandou uma.
Entre dois testes o Robolectric esvazia a fila. Se a mensagem estava nela, a variável fica presa em "já mandei", e nenhum outro aviso sai
até o fim do processo. Só redesenha quem tem uma animação em curso, que leva junto as mudanças pendentes. No celular a fila nunca é
esvaziada, então o app não tem esse defeito.

**Correção:** quem anda o relógio à mão usa `MainTestClock.pass`, de `:shots`, que manda os avisos a cada quadro
(`Snapshot.sendApplyNotifications()`). `advanceTimeBy` sozinho não manda.

**Como não repetir:** com `mainClock.autoAdvance = false`, ande só com `pass`. Teste que falha de vez em quando não é azar: guarde o
resultado de cada repetição e veja a ordem das falhas dentro da classe.

**Evidência:** prender a variável de propósito, por reflexão, derrubou exatamente os mesmos sete testes. Com `pass`, os treze passam mesmo
com ela presa.
