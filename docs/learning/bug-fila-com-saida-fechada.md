---
name: bug-fila-com-saida-fechada
description: Com a saída de som fechada ninguém esvazia a fila de comandos; um controle arrastado por muito tempo a enchia, e o "tocar" era recusado.
type: bug
category: motor
date: 2026-12-23
---

**Sintoma:** depois de girar a roda ou desenhar por um tempo com o som parado, "tocar" não fazia som, ou tocava em uma frequência antiga.

**Causa:** a fila de comandos tem 8.192 lugares, e quem a esvazia é a thread de áudio. Poucos segundos depois do silêncio a saída fecha
para economizar bateria. Dali em diante cada movimento do dedo ocupa um lugar, até a fila recusar tudo, inclusive o "tocar".

**Correção:** com o som parado, `AudioEngine.setTone` só guarda os ajustes, e `playTone` manda o estado inteiro (`ToneLayers`). No motor,
com a fila pela metade, ajustes repetidos do mesmo controle viram um só (`Engine::post`).

**Como não repetir:** todo comando que um dedo repete precisa funcionar com a saída fechada. Teste novo desses manda milhares deles sem
chamar `render`.

**Evidência:** `cem mil ajustes com a saída fechada não impedem o tocar`, em `testes_tom.cpp` (91.809 recusados antes, nenhum agora), e
`mexer por muito tempo com o som parado nao impede o tocar`, em `AudioEngineTest`.
