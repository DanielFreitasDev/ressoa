---
name: gotcha-captura-que-varia
description: Duas capturas falhavam de vez em quando porque o teste não esperava uma leitura de outra thread nem avisava a tela da mudança.
type: gotcha
category: testes
date: 2026-12-23
---

**Sintoma:** sem ninguém mexer na tela, `bichos-escuro.png` vinha com os grãos um pouco fora do lugar, e `celular-lista-deitado.png` trazia o
desenho do volume de um arquivo que antes era uma linha reta. Rodando de novo, passavam.

**Causa:** duas, e nenhuma era do app.
- O relógio das animações avançava em saltos de 150 ms. A mudança que o teste acabava de fazer só chegava à tela quando a fila dela rodava,
  em um quadro que dependia da pressa do computador.
- O desenho do volume é medido em outra thread. A foto saía antes ou depois dele, e a captura guardada tinha a versão sem desenho.

**Correção:** `MainTestClock.pass`, em `:shots`, avisa a tela do que mudou, esvazia a fila e só então avança um quadro, até completar o tempo.
Quem depende de outra thread espera o resultado antes da foto, como `phoneFile` em `SongsShots`.

**Como não repetir:** captura que falha às vezes não pede tolerância maior. Pergunte o que chega de fora do relógio do teste.

**Evidência:** `Shots.kt`, `PlayShots.kt` e `SongsShots.kt`, com duas rodadas seguidas iguais.
