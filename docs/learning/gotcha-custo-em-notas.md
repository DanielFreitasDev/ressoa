---
name: gotcha-custo-em-notas
description: Porcentagem de CPU muda um terço conforme os outros programas; compare com uma nota simples medida na mesma hora.
type: gotcha
category: testes
date: 2026-12-24
---

**Sintoma:** o teste que limita o custo das baterias passava numa hora e falhava na outra, sem mudança no código.

**Causa:** a porcentagem de um núcleo depende da frequência do processador e do que mais está rodando.

**O que funciona:** medir, na mesma execução, o custo de uma nota de seno do próprio motor e dar o limite nessa unidade ("a bateria custa no
máximo tantas notas").

**Onde a régua não chega:** em outro processador. No do GitHub Actions tudo é quase duas vezes mais rápido, mas o seno barateou mais que os
filtros, e a escada com saturação passou de 258 para 347 notas com o mesmo código. Por isso o limite é exato só no processador em que foi
medido; nos outros, `folga()` e `costSlack` o esticam uma vez e meia.

**Onde vale:** qualquer teste de desempenho que rode no computador de todo dia ou no GitHub Actions. Tempo absoluto só em aparelho parado.

**Evidência:** `SynthKitsTest`; `custo()` em `host/palco.h`. O teste das 16 faixas falhou por 0,04 ponto com a máquina em carga 33. Em
porcentagem, o mesmo código variava 60% de uma hora para outra; em notas, 12%. A primeira rodada no GitHub, em 24/12/2026, parou neste
limite.
