---
name: bug-tela-cheia-vazia-embaixo
description: Com música, a tela cheia abria com o lugar dos controles vazio por dois segundos, e na volta sobrava areia por cima deles.
type: bug
category: visual
date: 2026-12-25
---

**Sintoma:** ao abrir a tela cheia com uma música tocando, a figura deslizava para o meio, mas a metade de baixo continuava vazia por mais
de dois segundos. Alguns efeitos a enchiam em um quadro só. Ao fechar, sobrava matéria por cima dos controles por meio segundo ou mais, e
as Cordas trocavam de deitadas para em pé no meio do caminho.

**Causa:** eram três.

- **O palco só conhecia os textos de agora.** Eles sumiam da conta em um quadro, e cada efeito levava a matéria até o lugar novo no tempo
  dele, porque nada contava que o lugar se abria.
- **Cada efeito tinha a própria demora.** O fio do Rio seguia o palco com 0,3 segundo de atraso, a poeira do Osciloscópio levava 0,55
  segundo para sumir, e os grãos no ar das Dunas não sabiam onde havia texto. Somadas ao deslize do palco, essas demoras cobriam os
  controles.
- **O feitio da área livre muda no caminho.** Ela passa de larga a alta, e quem escolhia o lado comprido trocava em um quadro.

**Correção:** as áreas com texto entram e saem como cortinas (`StageGlide`). A areia que cabe no lugar que se abre já nasce nele
(`StageChange`). As Cordas giram (`QuarterTurn`), e o fio do Rio segue o palco sem demora própria (`Wire`).

**Como não repetir:** ao mexer em onde o palco acaba, olhe os 12 efeitos nos dois temas, em pé, deitado e com "Reduzir efeitos". A ação
`screen` do laboratório troca de tela no meio da cena, sem o emulador. Suavize dentro do efeito só o que é dele: o palco já desliza. Para
saber se falta areia, compare com um palco que nasceu daquele tamanho, e não com um limite por quadro. Um fio fino quase não conta como
matéria: teste a geometria dele à parte, sem placa de vídeo.

**Evidência:** `CurtainTest` nos 12 efeitos e dois temas, "em silencio, a areia ja esta no lugar que a cortina mostra" (`SheetTest`),
"quando a area muda de feitio, o instrumento gira ate o lugar sem pular nem cobrir os textos" e "deitado, o fio do Rio anda com a cortina"
(`StageTest`) e "os textos saem do palco no quadro em que a tela cheia abre, e voltam no quadro em que ela fecha" (`ShellTest`).
