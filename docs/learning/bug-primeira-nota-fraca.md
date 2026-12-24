---
name: bug-primeira-nota-fraca
description: A primeira nota depois do silêncio saía com os acertos pela metade e até 7 dB mais fraca; compare a primeira vez com a segunda.
type: bug
category: motor
date: 2026-12-24
---

**Sintoma:** ninguém ouviu nem viu. Na gravação da saída, todas as músicas batiam com a referência, menos nos primeiros 100 ms, e só na
primeira vez.

**Causa 1:** os acertos da saída (corte da caixinha, grave, agudo, filtro de DJ, modo infantil) entram em rampa, para não estalar. A
rampa anda por bloco calculado, e em silêncio nenhum bloco sai: ela começava junto com a primeira nota.

**Causa 2:** a cola, o compressor que junta as faixas, só é calculada enquanto a música soa. Parada em um trecho forte, ela congelava
apertada e soltava em cima do primeiro ataque da volta.

**Correção:** em silêncio, o acerto vai direto ao valor pedido (`Mixer::settleOutput` e `settleGain`). E a cola acorda limpa, como os
canais da mesa.

**Como não repetir:** todo efeito que dorme precisa acordar como novo, e toda rampa precisa saber que não há som para proteger. O teste
toca a mesma música duas vezes e exige a mesma saída, amostra por amostra.

**Evidência:** `acerto feito em silêncio já vale inteiro na primeira nota` e `a música já começa com os acertos dela`, em
`testes_mesa.cpp`. Antes, a diferença chegava a −8 dBFS; agora é zero.
