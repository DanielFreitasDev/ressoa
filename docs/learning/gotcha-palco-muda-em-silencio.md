---
name: gotcha-palco-muda-em-silencio
description: Efeito visto só com a área livre parada esconde o que acontece quando um painel abre ou fecha em silêncio.
type: gotcha
category: visual
date: 2026-12-23
---

**Sintoma:** no emulador, abrir o teclado de números deixava uma faixa grossa de areia na borda do painel. Ao fechar, a figura voltava
sem a parte de baixo.

**Causa:** o painel empurrava os grãos para fora, e com a chapa parada nada os trazia de volta para a linha. No laboratório a área livre
era a mesma do começo ao fim, e o defeito não aparecia.

**Correção:** em silêncio cada grão tem um lugar certo, calculado pela figura e pela área livre (`rest`, em `PlateEffect`). Mudou a
área, a areia vai direto para lá.

**Como não repetir:** prove efeito com superfície inteira também com `focus` e `covered` mudando no roteiro do laboratório:
`--script "1 covered 0,900,1440,3120; 1 focus 0,190,1440,900"`.

**Evidência:** `um painel que abre em silencio nao amontoa a areia na borda e fechar devolve a figura`, em `MatterEffectsTest`. Na versão
antiga a borda tinha três vezes mais areia que o palco.

## Outros casos, vistos no emulador em 24/12/2026

- **Areia parada no ar, embaixo do título, ao voltar do Editor.** O descanso do palco era contado no relógio: enquanto o Editor o cobria, o
  prazo vencia, e na volta ele dormia com a areia no meio do caminho. Agora `StageRest` conta tempo de cena, quadro a quadro.
- **Colunas e montinhos nas Cordas, e um punhado longe do fio no Rio.** Os grãos soltos guardam o lugar na placa, e não na corda. Quando o
  palco muda, eles vão junto (`uWas` nas Cordas, `uMoved` no Rio).
- **Anéis da Água nascendo na borda.** Lugar fixo em unidades do palco não serve quando a altura muda. Em Criar o palco é mais baixo.
- **O vão entre o título e os ícones aberto só em Criar.** O limite estava em unidades do palco, que encolhem com ele. O vão é de texto, e
  se mede pela tela.
- **A gaveta de efeitos apagava a Constelação.** Ela montava o céu de novo quando o tamanho mudava mais de 8%, e jogava fora as estrelas de
  quem tinha acabado de tocar. A conferência dos doze efeitos com a gaveta subindo não viu, porque começava com o palco vazio. Olhe também
  com o que a pessoa já fez na tela (`SheetTest`).
- **Uma mancha de luz no teclado deitado, e areia atrás dos nomes das áreas.** Ali o palco é uma tira de 33 dp, e tudo que se mede em
  unidades dele encolhe junto: a luz larga da chapa, a figura da Placa e até o "fora da tela", que era fixo em vinte unidades. Nenhum
  roteiro do laboratório tinha um palco tão baixo; só as fotos do app deitado mostraram. Prove também com a tira:
  `--size 3120x1440 --focus 315,195,3120,319`.
- **O fio do Rio por trás dos controles, com o celular deitado.** Em pé ele vai de borda a borda e não cruza nada. Deitado, riscava os
  nomes do painel e o das áreas. O passeio deitado não viu, porque a música escolheu outro efeito para a foto. Agora ele acaba em um pino
  onde o palco acaba. `LyingTest` olha os doze efeitos com os controles dos dois lados.

Um roteiro para os doze efeitos: tocar, pausar, encurtar o palco, esperar, abrir em tela cheia. Provas em `StageTest`, `NoteEffectsTest` e
`MatterTest`.
