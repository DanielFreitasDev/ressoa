---
name: bug-vaga-herda-filtro
description: Uma voz reaproveitada guardava o tipo do filtro da nota anterior; timbres sem filtro sumiam ao tocar junto com a bateria.
type: bug
category: motor
date: 2026-12-23
---

**Sintoma:** o sub quase mudo (−64 LUFS) dentro de uma música, e no volume certo quando tocado sozinho. O mesmo com `bass-808`,
`sine`, ondas puras e outros 15 timbres sem filtro, principalmente em músicas com chimbal.

**Causa:** `RampedFilter::reset()` limpava a memória, mas não o tipo do filtro. O timbre sem filtro não chama `set()`, então a nota
passava pelo passa-altas do chimbal que usou aquela vaga antes.

**Correção:** `reset()` volta o tipo para `Off`.

**Como não repetir:** medir um timbre em um motor novo nunca mostra esse tipo de defeito. O teste precisa sujar as vagas com um timbre
que use todas as partes da voz e exigir a mesma saída, amostra por amostra.

**Evidência:** `vozes: a vaga deixada por um timbre toca o próximo como se fosse nova`, em `testes_vozes.cpp`.
