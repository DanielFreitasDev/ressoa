---
name: bug-toque-no-ultimo-quadro-da-troca
description: O NavDisplay da Navigation 3 fechava o app quando uma troca de tela começava no quadro em que a anterior terminava.
type: bug
category: telas
date: 2026-12-24
---

**Sintoma:** em um teste de toques ao acaso, o app fechou depois de 33 mil: `Key AnimatedSceneKey(...) is missing in the map`, dentro do
`NavDisplay` da Navigation 3 1.2.2. Nenhum outro teste tinha visto, e a versão 0.9.0 saiu assim.

**Causa:** quando uma troca de tela termina, o `NavDisplay` esquece todas as telas menos a que chegou. Se o toque em outra área cai nesse
mesmo quadro, ele procura a tela que ainda está saindo, e ela já não existe. A janela dura um quadro, uns 220 ms depois do toque anterior.

**Correção:** `Screens`, no módulo do app, usa a pilha da Navigation 3 e a transição do Compose. Cada tela que sai carrega a própria
entrada, e não há mapa para esquecer.

**Como não repetir:** o defeito de uma animação mora no último quadro dela. Dê o segundo toque em cada quadro da troca, de 16 em 16 ms, e
não em um momento escolhido.

**Evidência:** `ScreensTest`, com telas de mentira, e `ShellTest`, com o app montado. Com o `NavDisplay`, o segundo falha a 224 ms.
