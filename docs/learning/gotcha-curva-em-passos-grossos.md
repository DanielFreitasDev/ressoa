---
name: gotcha-curva-em-passos-grossos
description: Em poucos pontos, o trecho íngreme de uma onda lisa parece um salto; meça a emenda com dez vezes mais pontos.
type: gotcha
category: testes
date: 2026-12-23
---

**Sintoma:** o teste dizia que o desenho do "Mar" não fechava, mesmo depois de quatro mudanças no cálculo da emenda.

**Causa:** a curva estava certa. Em 96 pontos, a diferença entre dois vizinhos no trecho mais íngreme tem o tamanho que o teste chamava de
salto.

**O que funciona:** comparar em 960 pontos. O passo normal encolhe dez vezes, e um degrau de verdade continua do mesmo tamanho.

**Onde vale:** qualquer teste que procura degrau em onda, desenho ou envelope. Antes da quarta correção no código, imprima os números e
desconfie da medida.

**Evidência:** `ToyTimbreTest`, "cada uma tem um desenho proprio".
