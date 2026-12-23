---
name: gotcha-largura-da-roboto-flex
description: Na Roboto Flex, baixar só o eixo da largura quase não estreita a letra; o tamanho óptico precisa subir junto.
type: gotcha
category: design
date: 2026-12-23
---

**Sintoma:** com `wdth` no mínimo, um nome comprido continuava sem caber, e o texto parecia só um pouco mais apertado.

**Causa:** nos tamanhos pequenos a fonte abre as letras e o espaço entre elas para ficar legível (eixo `opsz`), e isso desfaz a largura
menor.

**Correção:** cada corte de `RessoaType` baixa `wdth` e sobe `opsz` juntos. A altura da letra não muda.

**Evidência:** `titleCuts` e `tabCuts` em `Type.kt`, usados por `SnugText`.
