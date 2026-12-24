---
name: gotcha-prato-conta-como-camada
description: Contar uma batida de prato como camada nova fazia um arranjo parado passar na regra das camadas a cada 8 compassos.
type: gotcha
category: testes
date: 2026-12-23
---

**Sintoma:** o teste dizia que em todas as eletrônicas uma camada entrava ou saía a cada 8 compassos. Quem revisou as faixas achou
trechos longos iguais.

**Causa:** bastava uma nota no trecho para a peça de bateria contar. Um prato no primeiro tempo de cada seção cumpria a regra sozinho.

**O que funciona:** só conta a faixa ou a peça que soa em mais de um quarto dos compassos do trecho. Com essa régua, 46 das 50 faixas tinham
pelo menos um trecho parado.

**Onde vale:** toda regra musical que pergunta "existe?" aceita o menor caso possível. Pergunte "quanto soa?".

**A mesma regra em dois lugares:** o compositor do app tinha a régua antiga, em que um filtro em movimento já contava. Medidas com a régua
de `TracksTest`, 22% das voltas das músicas compostas repetiam a anterior. Se duas partes do app cumprem a mesma regra, meça as duas com a
mesma conta.

**Evidência:** `TracksTest`, commit `test(musicas): cobra camada de verdade a cada 8 compassos`; `ClubCriticTest`, commit
`feat(compor): troca de camada a cada 8 compassos`.
