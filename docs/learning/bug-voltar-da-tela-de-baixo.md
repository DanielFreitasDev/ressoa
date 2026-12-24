---
name: bug-voltar-da-tela-de-baixo
description: Logo depois de abrir uma tela por cima, o "voltar" ainda ia para a de baixo, e dois no mesmo quadro fechavam o app.
type: bug
category: app
date: 2026-12-24
---

**Sintoma:** com uma música aberta, abrir Ajustes e voltar em menos de 200 ms fechava a música, e Ajustes ficava. Dois "voltar" antes de a
tela se redesenhar, como em um celular travado, fechavam o app.

**Causa:** a tela coberta segue montada enquanto some, e o `BackHandler` dela, registrado por último, passa na frente. E `leave()` tirava da
pilha sem conferir se ainda havia o que tirar: sem Frequência, `backStack.last()` quebra.

**Correção:** em `Screens`, quem deu lugar a outra tela para já no começo da troca, e um `BackHandler` parado não recebe nada. `leave()` nunca
tira a base da pilha.

**Terceiro caso:** dois gestos de voltar presos na mesma fila contavam como um só. O `PredictiveBackHandler` volta dentro de uma corrotina, e
o começo do segundo gesto cancelava a do primeiro antes de ela andar. O `NavigationBackHandler` chama a volta na hora, sem corrotina.

**Como não repetir:** ao testar uma troca de tela, repita o gesto em cada quadro dela, e com telas que também usam o "voltar". As telas de
mentira do teste não usavam, e por isso ele passava.

**Evidência:** quem revisou lendo o código achou os dois casos. `ScreensTest` e `ShellTest` falham sem a correção.
