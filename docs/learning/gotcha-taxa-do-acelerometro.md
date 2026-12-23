---
name: gotcha-taxa-do-acelerometro
description: A taxa do sensor sai da mediana dos intervalos; pela média, leituras perdidas a fazem parecer menor.
type: gotcha
category: android
date: 2026-12-23
---

**Sintoma:** a Caixinha avisava que o celular tinha sido mexido sem ninguém tocar nele, e às vezes errava o ponto que mais treme.

**Causa:** duas contas. A taxa saía da média dos intervalos, e as leituras que o Android perde faziam o sensor parecer mais lento: a faixa
cega, onde o tremor se confunde com outro, era calculada no lugar errado. No teste, o simulador integrava pelo método mais simples e puxava
o pico 1,6% para cima em 170 Hz.

**Correção:** mediana dos intervalos no app e integração pelo ponto médio no simulador.

**Como não repetir:** quando um teste com sensor simulado erra por pouco e sempre para o mesmo lado, confira o simulador antes do app.

**Evidência:** testes de `Tremor` em `feature/speaker`, com perda de leituras e picos de 45, 80, 140 e 170 Hz.
