---
name: bug-reduzir-efeitos-nao-cumpria
description: A opção "Reduzir efeitos" prometia menos movimento e nenhum clarão, e parte dos efeitos não fazia uma coisa ou a outra.
type: bug
category: visual
date: 2026-12-24
---

**Sintoma:** com "Reduzir efeitos" ligado, cinco dos doze efeitos ainda davam clarões no tema claro, e quatro se mexiam quase como antes.
Ninguém tinha notado: o teste de clarões só olhava o modo normal.

**Causa:** cada efeito tinha o seu freio, posto a olho em uma ou duas contas. O resto seguia na velocidade de sempre. No tema claro, a
matéria é escura: quando muita areia sai do lugar ao mesmo tempo, o fundo claro aparece de uma vez, e isso é um clarão.

**Correção:** o tempo da matéria passa por `StageSettings.pace`, que o corta pela metade. Quem ainda clareava de uma vez passou a mudar aos
poucos: a figura da Placa, a curva de Lissajous, os anéis antigos da Água e o tamanho dos sólidos em Formas.

**Como não repetir:** o que a tela promete vira teste, com as mesmas palavras. Um efeito novo usa `settings.pace(frame)`, e não
`frame.delta`, para tudo o que se mexe. Uma conta que precisa saber o que aconteceu neste quadro, como "esta nota acabou de nascer", segue
com `frame.delta`: em câmera lenta ela perderia metade das notas.

**Evidência:** `FlashTest`, "com efeitos reduzidos o palco se mexe menos e nao tem clarao": 12 efeitos, 2 temas, o rufo e o drop de uma faixa
de 175 BPM; nenhum clarão, e no máximo 85% do movimento normal. A conta de clarões é a de `bug-clarao-em-um-pedaco-da-tela.md`.
