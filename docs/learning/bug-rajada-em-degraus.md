---
name: bug-rajada-em-degraus
description: A rajada da bateria e as palmas da Sincronia saíam tortas porque andavam pelo relógio da tela, e não pelo do motor de som.
type: bug
category: som
date: 2026-12-25
---

**Sintoma:** na caixinha, a rajada a 110 por minuto, quatro por tempo, pulava entre 110, 129 e 147 ms no lugar de 136. As palmas, de um em
um segundo, erravam até 30 ms, e o ajuste que elas servem para fazer anda de 5 em 5.

**Causa:** cada batida esperava um `delay` da tela e depois o próximo pedido da saída, que na caixinha vem de 18,4 em 18,4 ms.

**Correção:** a nota ao vivo aceita a amostra em que deve sair (`at`, em `LiveNotes.start` e `release`), e o motor corta o bloco nela. A
tela marca as batidas 0,3 s antes e desmarca as que faltam quando o dedo sai. Ela mostra e grava só as que o motor avisa que saíram: pela
hora marcada, contaria também as que uma ligação calou.

**Como não repetir:** tudo que tem ritmo leva hora marcada. Meça o intervalo entre as batidas no som gravado: a conta de quantas soaram em
um segundo estava certa, e o ouvido não.

**Evidência:** as provas `rajada` e `palmas` de `tools/caixinha.py`: desvio de 0,02 ms na rajada, contra 21,94 antes, e de 0,09 ms nas
palmas. `PlayingTest` exige cada batida na amostra certa com a tela parando por 240 ms.
