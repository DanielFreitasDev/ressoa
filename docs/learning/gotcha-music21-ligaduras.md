---
name: gotcha-music21-ligaduras
description: O stripTies() do music21 entra em recursão infinita em partituras com muitas ligaduras de expressão.
type: gotcha
category: partituras
date: 2026-12-22
---

`Score.stripTies()` copia a partitura inteira, e a cópia segue as ligaduras de expressão sem fim em peças como Clair de Lune.
`notas()` em `tools/musicas/partitura.py` soma as notas ligadas por conta própria, sem copiar nada. Também ficou mais rápido:
0,4 s em 72 compassos.
