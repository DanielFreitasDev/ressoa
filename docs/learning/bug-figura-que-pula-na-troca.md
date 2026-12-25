---
name: bug-figura-que-pula-na-troca
description: Ao abrir a tela cheia, a figura pulava para o meio por um quadro e voltava. As fotos de antes e de depois estavam certas.
type: bug
category: visual
date: 2026-12-25
---

**Sintoma:** ao abrir a tela cheia, a figura aparecia no meio da tela por um quadro, voltava para o lugar de antes e, dois décimos de
segundo depois, pulava de novo para o meio. A areia parada enchia o lugar dos controles também em um quadro. Na saída do Brincar, a cena
encolhia por dois quadros. Nenhuma foto mostrava isso, porque antes e depois da troca tudo estava certo.

**Causa:** eram quatro.

- **A tela que sai ainda é medida.** Enquanto ela some, as barras do Android andam, e cada passo delas muda o tamanho da tela. Ela anunciava
  de novo a área dela, e quem anunciava por último mandava no palco.
- **O lugar do desenho trocava em um quadro só.** Nada levava a figura de uma área livre à outra.
- **O tamanho vinha do que está em volta.** O alto e a barra das áreas voltam no primeiro quadro da saída, e a tela que some se espremia
  entre os dois.
- **O dedo contava como barulho.** Quem abre a tela cheia é um toque no palco, e a areia esperava mais de meio segundo depois dele para se
  arrumar. Até lá, a figura deslizava suja.

**Correção:** manda a tela que chegou por último, e não a que falou por último (`StageController.focus`). O desenho desliza até a área nova
(`StageGlide`). A tela que sai guarda o tamanho que tinha (`Modifier.over`), e não ouve mais o dedo. A Placa conta o silêncio do som
separado do sossego da areia (`silence` e `quietSeconds`).

**Como não repetir:** troca de tela se confere em filme, com o computador calmo. `tools/aparelho.py trocas` filma as trocas e falha se um
pedaço do palco muda e volta em até três quadros, ou se a figura pula em vez de deslizar. Com outros programas pesados rodando, o emulador
grava três quadros por segundo, e o filme não prova nada. Com "Reduzir efeitos" ligado, o corte é de propósito: desligue antes de filmar.

**Evidência:** testes "em tela cheia, a area que some nao toma o palco de volta" e "o Brincar some do tamanho em que estava" (`ShellTest`),
"quando a tela troca de area, o desenho desliza ate a nova" (`StageTest`) e "em silencio, a areia ja esta no lugar que a cortina mostra"
(`SheetTest`). O que vem depois está em `bug-tela-cheia-vazia-embaixo.md`.
