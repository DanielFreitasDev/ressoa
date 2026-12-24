---
name: gotcha-memoria-das-amostras
description: Desenhar com quatro amostras por ponto reserva oito vezes a memória da imagem, e o emulador informa zero de memória de vídeo.
type: gotcha
category: visual
date: 2026-12-24
---

**Sintoma:** o Alto-falante reservava 108 MB de memória de vídeo em 1440 x 3120. Os outros efeitos ficam entre 4 e 18 MB. Nenhuma medida
do aparelho mostrava isso: no emulador, a linha `Graphics` do `dumpsys meminfo` é sempre zero.

**Causa:** cada ponto guarda quatro cores e quatro profundidades, 32 bytes no lugar dos 4 da imagem pronta. Em tela cheia são 94 MB que só
servem durante o desenho.

**Correção:** o corpo sai em faixas de 256 linhas, e a mesma memória serve a todas. Deslocar o `viewport` por um número inteiro de linhas
não muda a imagem. O OpenGL ES só junta as amostras no mesmo lugar em que elas estão, então cada faixa passa por uma imagem do tamanho
dela antes de ir para a sua linha.

**Como não repetir:** todo efeito novo entra no `VideoMemoryTest`, que soma os pedidos feitos à placa e exige que tudo volte no fim.

**Evidência:** 108,3 MB antes e 30,0 MB depois. Em 24 quadros nas duas placas, menos de 230 dos 4,5 milhões de pontos mudaram, todos em
bordas. Na placa integrada, o tempo foi de 5,6 para 5,7 ms no escuro e de 7,0 para 6,9 ms no claro.
