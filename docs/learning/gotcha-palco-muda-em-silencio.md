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
