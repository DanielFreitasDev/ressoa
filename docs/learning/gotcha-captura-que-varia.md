---
name: gotcha-captura-que-varia
description: Capturas falhavam às vezes porque o teste não esperava o que vinha de outra thread, ou esperava por um tempo fixo.
type: gotcha
category: testes
date: 2026-12-24
---

**Sintoma:** sem ninguém mexer na tela, `bichos-escuro.png` vinha com os grãos um pouco fora do lugar, e `celular-lista-deitado.png` trazia
o desenho do volume de um arquivo que antes era uma linha reta. Rodando de novo, passavam. Com o computador cheio, a folha de Compartilhar
saiu com 0% no lugar de 42% e sem o ícone do Retrato.

**Causa:** onze, e nenhuma era do app.
- O relógio das animações avançava em saltos de 150 ms. A mudança que o teste acabava de fazer só chegava à tela quando a fila dela rodava,
  em um quadro que dependia da pressa do computador.
- O desenho do volume é medido em outra thread. A foto saía antes ou depois dele, e a captura guardada tinha a versão sem desenho.
- O teste do vídeo em preparo mudava o andamento assim que o trabalho começava, e o trabalho ainda escrevia o dele por cima. As estrelas do
  Retrato eram esperadas por 400 ms, tempo que não basta em uma máquina ocupada.
- O teste do Editor criava uma nota assim que a música chegava do disco. A placa só vai à altura das notas no quadro seguinte, então ela
  ora seguia a nota nova, ora não.
- O sorteio dos grãos partia do número de um recurso do Android, e esses números mudam quando qualquer módulo ganha uma palavra.
- O app montado compõe uma música sorteada na primeira abertura, e a foto de Criar trazia o nome dela.
- O relógio do Android ficava parado enquanto o das animações andava. A nota de prova da Fábrica, que termina por ele, nunca terminava.
- A onda do toque é do Android e corre na thread de desenho, no relógio de verdade. No GitHub, duas fotos a pegaram pela metade.
- Logo depois de mandar trocar a roupagem, o teste perguntava se a música estava aberta. A troca ainda não tinha começado, e a resposta era
  sim.
- Uma conta em outra thread sai da lista de tarefas um instante antes de entregar o resultado. Com o computador cheio, a thread parou bem
  ali, e a curva da Caixinha chegou alguns quadros depois.
- O texto de uma licença, que vem do disco, não era esperado por ninguém. A curva da Caixinha e as sugestões de Notas, que são contas de
  outra thread, eram esperadas por 400 ms.

**Correção:** `MainTestClock.pass`, em `:shots`, avisa a tela do que mudou, avança o relógio do Android em um quadro e depois o das
animações, até completar o tempo. As fotos saem sem a onda do toque (`LocalRippleConfiguration`). A cada quadro, `Shots` espera as tarefas
que a tela tem em outra thread e as threads que ainda correm (`isBusyOn`), e `SpeakerRig` e `NotesShots` fazem o mesmo. Quem espera outra
coisa pergunta por ela antes da foto, como `phoneFile` em `SongsShots` e `starsOf` em `ShareSheetShots`. Quem manda trocar algo espera a
coisa trocada, como `dress` em `SongsShots`, e não um aviso de "pronto" que já estava aceso. Um trabalho que precisa ficar parado avisa que
parou, como `SlowCodecs.reached`. No Editor, `Bench.settle` deixa a placa se arrumar antes de o teste mexer nela. O sorteio parte de um
número fixo. No app montado, o teste guarda uma música antes, como quem já usou o app.

**Como não repetir:** captura que falha às vezes não pede tolerância maior nem espera mais longa. Pergunte o que chega de fora do relógio
do teste e espere por aquilo. Depois de gravar, rode de novo em outro processo comparando: gravar sempre passa e esconde o sorteio.

**Evidência:** `Shots.kt`, `PlayShots.kt` e `SongsShots.kt`, com duas rodadas seguidas iguais; `ShareSheetTest.kt`; `BusyTest.kt`.
