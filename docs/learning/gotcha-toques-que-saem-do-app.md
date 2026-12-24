---
name: gotcha-toques-que-saem-do-app
description: Os toques ao acaso do Android fugiam para a cortina de avisos ou ficavam presos em Brincar, e a prova passava sem tocar no app.
type: gotcha
category: testes
date: 2026-12-24
---

**Sintoma:** a prova dos toques ao acaso andava sem nenhuma queda. Uma foto no meio dela mostrou a cortina de avisos do Android aberta, e
outra, a tela de Brincar, sempre a mesma.

**Causa:** o `monkey` sorteia pontos da tela inteira. Um arrasto na beirada abre a cortina, e o resto dos toques cai nela. Brincar só sai
com dois cantos segurados por dois segundos, o que o sorteio nunca faz: quem entra ali não sai mais.

**Correção:** `tools/aparelho.py acaso` prende o app na tela (`am task lock`), desliga a cortina (`cmd statusbar disable-for-setup true`) e
reabre o app a cada mil toques, em uma área de cada vez, em pé e deitado.

**Como não repetir:** em uma prova longa e cega, fotografe a tela no meio. "Nenhuma queda" só vale se os toques caíram no app.

**Evidência:** com o app preso, a mesma prova achou em 33 mil toques a queda da troca de tela, que estava na 0.9.0.
