---
name: gotcha-captura-que-varia
description: Capturas falhavam às vezes porque o teste não esperava o que vinha de outra thread, ou esperava por um tempo fixo.
type: gotcha
category: testes
date: 2026-12-23
---

**Sintoma:** sem ninguém mexer na tela, `bichos-escuro.png` vinha com os grãos um pouco fora do lugar, e `celular-lista-deitado.png` trazia o
desenho do volume de um arquivo que antes era uma linha reta. Rodando de novo, passavam. Com o computador cheio, a folha de Compartilhar
saiu com 0% no lugar de 42% e sem o ícone do Retrato.

**Causa:** três, e nenhuma era do app.
- O relógio das animações avançava em saltos de 150 ms. A mudança que o teste acabava de fazer só chegava à tela quando a fila dela rodava,
  em um quadro que dependia da pressa do computador.
- O desenho do volume é medido em outra thread. A foto saía antes ou depois dele, e a captura guardada tinha a versão sem desenho.
- O teste do vídeo em preparo mudava o andamento assim que o trabalho começava, e o trabalho ainda escrevia o dele por cima. As estrelas do
  Retrato eram esperadas por 400 ms, tempo que não basta em uma máquina ocupada.

**Correção:** `MainTestClock.pass`, em `:shots`, avisa a tela do que mudou, esvazia a fila e só então avança um quadro, até completar o tempo.
Quem depende de outra thread espera o resultado antes da foto, como `phoneFile` em `SongsShots` e `starsOf` em `ShareSheetShots`. Um
trabalho que precisa ficar parado avisa que parou, como `SlowCodecs.reached`.

**Como não repetir:** captura que falha às vezes não pede tolerância maior nem espera mais longa. Pergunte o que chega de fora do relógio
do teste e espere por aquilo.

**Evidência:** `Shots.kt`, `PlayShots.kt` e `SongsShots.kt`, com duas rodadas seguidas iguais; `ShareSheetTest.kt`.
