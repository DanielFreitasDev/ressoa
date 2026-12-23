---
name: gotcha-espera-na-thread-da-tela
description: runBlocking em teste de tela trava para sempre quando a resposta do banco volta pela mesma thread.
type: gotcha
category: testes
date: 2026-12-23
---

**Sintoma:** um teste de tela que lia uma preferência com `runBlocking { … first() }` nunca terminava, sem erro.

**Causa:** no Robolectric o teste roda na thread principal. O banco responde por ela, e ela está parada esperando a resposta.

**Correção:** iniciar a leitura em uma corrotina e girar o relógio da tela (`ShadowLooper.idleMainLooper()`) até ela chegar, com limite de
tempo. `Bench.read` faz isso.

**Evidência:** `Bench.kt`, nos testes de `:feature:notes`.
