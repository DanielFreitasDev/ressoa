---
name: bug-escala-das-tabelas
description: A transformada inversa divide por N, e N muda entre os níveis da tabela de onda; sem compensar, o grave sai mais alto e aciona o limitador.
type: bug
category: motor
date: 2026-12-23
---

**Sintoma:** quadrada e serra em 110 Hz com energia fora dos harmônicos em −50 dB, enquanto em 5 kHz ficavam em −145 dB.

**Causa:** cada nível da tabela tem um tamanho, e a transformada inversa divide por esse tamanho. O ganho era calculado só
no primeiro nível, então os menores saíam até 8 vezes mais altos e o limitador distorcia.

**Correção:** multiplicar os coeficientes pelo tamanho do nível em `WaveTable::build`.

**Evidência:** `a fundamental mantém o volume em todas as alturas e o limitador fica parado`, em `testes_tom.cpp`.
