---
name: bug-palco-sem-lugar
description: Em meia tela dividida o efeito passava por trás de todos os textos, porque "nenhuma área livre" era lido como "a janela toda livre".
type: bug
category: telas
date: 2026-12-24
---

**Sintoma:** com o celular em pé e a tela dividida ao meio, não se lia Notas > Bateria: as formas passavam por cima dos nomes. Em Músicas,
Criar e Frequência a areia também corria por trás dos textos.

**Causa:** em meia tela os controles tomam a altura inteira, e o palco fica com zero de altura. A área livre vazia era jogada fora, e sem
ela os efeitos usam a janela toda, que é o certo só em tela cheia.

**Correção:** `StageController.crowded` diz quando a menor medida da área livre não chega a 24 dp. Aí a placa lisa cobre o desenho, e o
palco descansa. "Ver em tela cheia" o traz de volta.

**Como não repetir:** as capturas de tela não desenham o palco, porque o Robolectric não tem placa de vídeo. O que passa por trás dos textos
só se vê no aparelho, no laboratório ou em `ShellTest`, que lê o pedido feito ao palco. Zero e "não sei" são respostas diferentes: não
guarde as duas do mesmo jeito.

**Evidência:** `ShellTest` em meia tela (384 x 387 dp) falha sem a correção e passa com ela. Em dois terços da tela (384 x 551 dp) ainda há
palco, e a areia desvia de tudo o que se toca.
