---
name: bug-volume-perdido-ao-guardar
description: Quem confere, suspende e só depois age precisa conferir de novo: o volume mexido durante a ida ao disco se perdia.
type: bug
category: app
date: 2026-12-24
---

**Sintoma:** no GitHub, um teste de Criar falhou. O volume mexido enquanto a música era refeita não entrava na música nova. Aqui ele sempre
tinha passado.

**Causa:** ao refazer a música, o app conferia que nada tinha mudado e só então a guardava no disco, o que suspende a corrotina. O volume
mexido durante essa ida ao disco ficava na música velha, e a nova entrava sem ele. O teste apostava em um momento só, e nem nele acertava
sempre: `withContext` volta sem suspender quando o outro lado termina antes. Em um computador mais rápido, a mesma linha caía em outro
passo.

**Correção:** `keep`, em `CreateState.kt`, confere de novo na volta do disco. Se a pessoa mexeu, desfaz o que guardou, e a música é escrita
outra vez.

**Como não repetir:** cada suspensão entre conferir e agir é uma janela. No teste, pare a thread principal em cada passo dela
(`runOneTask`, do Robolectric) e mexa em todos, um por vez.

**Evidência:** `CreateStateTest`, "o volume mexido em qualquer passo da escrita entra na musica nova". Sem a correção ele falha logo no
primeiro passo.
