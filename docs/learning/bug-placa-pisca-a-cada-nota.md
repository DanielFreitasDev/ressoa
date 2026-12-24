---
name: bug-placa-pisca-a-cada-nota
description: A Placa clara escurecia inteira a cada nota, e o que escurecia era a sombra dos grãos no ar, e não os grãos.
type: bug
category: visual
date: 2026-12-24
---

**Sintoma:** no tema claro, música rápida fazia a placa piscar em cinza a cada nota. Parada, em foto, ela estava bonita.

**Causa:** os grãos saltavam todos juntos para a figura nova. No ar, cada um tem a própria sombra, longe dele: por um instante havia o
dobro de tinta escura na tela.

**Correção:** a nota nova se espalha em onda a partir do centro, e o grão troca de cor e de lugar no mesmo instante. Grão rápido e a sombra
dele perdem tinta com a velocidade, menos logo depois de um drop.

**Como não repetir:** a conta de clarões por segundo não pega isto. Meça a luz média da área livre quadro a quadro, nos dois temas, em uma
música de notas rápidas, e olhe o maior salto entre dois quadros.

**Evidência:** `voo-do-besouro` a 60 quadros por segundo: a luz caía de 0,47 para 0,21 a cada nota, com 82 saltos maiores que 0,03. Agora
fica entre 0,37 e 0,54, sem nenhum.
