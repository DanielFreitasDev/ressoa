---
name: gotcha-estilo-do-texto-no-compose
description: No Compose, um TextLayoutResult desenhado em contorno continua em contorno na vez seguinte, se o preenchimento não for pedido.
type: gotcha
category: telas
date: 2026-12-23
---

**Sintoma:** para separar o nome da nota da areia, a letra ganhou um contorno por baixo. Os nomes viraram borrões, e nenhum teste falhou.

**Causa:** `drawText(texto, drawStyle = Stroke(…))` guarda o estilo dentro do próprio texto medido. No desenho seguinte, `drawStyle = null`
quer dizer "deixe como está", e não "preencha".

**Correção:** o segundo desenho pede `drawStyle = Fill` (`OverSand.kt`).

**Como não repetir:** quem desenha o mesmo texto duas vezes diz o estilo nas duas. E abra a captura: ela é regravada sem reclamar.

**Evidência:** capturas `grade-*` antes e depois.
