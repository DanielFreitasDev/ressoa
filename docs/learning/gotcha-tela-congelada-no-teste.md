---
name: gotcha-tela-congelada-no-teste
description: Com a regra antiga de testes do Compose, outra thread podia segurar a tela, e o teste seguia vendo a de antes.
type: gotcha
category: testes
date: 2026-12-24
---

**Sintoma:** no GitHub, a foto de uma lista mostrou a música que o teste tinha acabado de apagar. Aconteceu duas vezes, a segunda já com a
pintura forçada antes da foto. Aqui, 160 repetições do mesmo teste passavam, até com o processador disputado.

**Causa:** as regras de `androidx.compose.ui.test.junit4` deixam uma tarefa da tela continuar na thread em que ela terminou de trabalhar. As
linhas da lista buscam o desenho da melodia em outra thread, e essa thread levava junto o laço do Compose que redesenha a tela. Se o sistema
a suspende nessa hora, o relógio do teste não acha nada para fazer e anda 1,8 s simulados em menos de 1 ms. O teste segue com a tela velha.
Quanto menos processadores, mais acontece. No celular as tarefas da tela sempre voltam para a thread principal, então o app não tem esse
defeito.

**Correção:** todas as regras de teste vêm de `androidx.compose.ui.test.junit4.v2`. Nelas, quem volta de outra thread entra na fila que a
thread principal percorre.

**Como não repetir:** não importe `createComposeRule` e suas irmãs de fora de `junit4.v2`. Quando uma foto sair errada, compare-a com todas
as capturas guardadas antes de supor a causa. Esta era igual, ponto por ponto, à tela de antes do toque: nada tinha sido redesenhado, e o
defeito não podia ser da pintura.

**Evidência:** uma tela mínima com uma tarefa que vai a outra thread e volta, 24 threads disputando o processador e 3.000 mudanças. Com a
regra antiga, 19 congeladas em uma rodada e 1.849 em outra, que ainda redesenhou a tela na thread errada (`CalledFromWrongThreadException`).
Com a nova, nenhuma.
