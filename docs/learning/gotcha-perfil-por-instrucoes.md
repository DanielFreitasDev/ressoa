---
name: gotcha-perfil-por-instrucoes
description: O perfil por instruções apontou a leitura das ondas; o tempo estava nos filtros, onde cada amostra espera a anterior.
type: gotcha
category: motor
date: 2026-12-25
---

**Sintoma:** com 64 vozes o motor passava do limite de carga, e o callgrind dizia que a parte mais cara era ler as tabelas de onda.
Reescrita com menos instruções, a leitura levou o mesmo tempo.

**Causa:** o callgrind conta instruções, e não tempo. Num filtro recursivo cada amostra depende da anterior, e o processador passa boa
parte do tempo parado, à espera dela. A leitura das ondas tem muito mais instruções, mas elas não dependem umas das outras, e ele faz
várias por vez.

**Correção:** os filtros da voz calculam os dois lados do estéreo na mesma conta, em um vetor de dois números, pelo preço de um. As 64
vozes mais pesadas do app foram de 20,7% para 14,1% de um núcleo, com o som igual bit a bit.

**O que funciona:** em uma cópia do código, tirar uma parte da conta por vez e medir quanto o tempo cai. O melhor de 300 rodadas de 40 ms,
timbre por timbre, se repete com menos de 1% de diferença, mesmo com o computador ocupado.

**Onde vale:** qualquer conta em que uma amostra depende da anterior: filtro, eco, envelope, compressor.

**No emulador:** a prioridade dele no computador entra na medida. Aberto com `nice -n 5` ao lado de outros dois, o mesmo motor passou no
limite em uma de cinco rodadas; com a prioridade normal, em cinco de seis.

**Evidência:** `RampedFilter` em `voice_parts.cpp`; `LoadTest` em `:benchmark`.
