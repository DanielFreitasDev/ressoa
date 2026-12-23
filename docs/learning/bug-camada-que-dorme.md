---
name: bug-camada-que-dorme
description: A troca automática de efeito entre OpenGL e AGSL nunca começava no celular, porque a camada que ia entrar estava dormindo.
type: bug
category: visual
date: 2026-12-23
---

**Sintoma:** no emulador, o botão do alto já mostrava a Placa, mas a imagem seguia sendo a Água por mais de dez segundos, até algo mexer na
tela. No laboratório do computador tudo trocava na hora.

**Causa:** o palco do celular tem duas camadas, uma em OpenGL e outra em AGSL, e a que não está em cena para de desenhar para poupar
bateria. A troca pedida pelo `EffectDirector` era feita por quem desenha, e ninguém avisava a camada parada de que era a vez dela. No
laboratório uma thread só desenha as duas.

**Correção:** `StageTransition` recebe `onStart`, chamado em toda troca que começa, também nas que esperavam a anterior acabar.
`StageController` o liga a `wake()`.

**Como não repetir:** quem muda o que está em cena acorda as camadas. O que depende de duas camadas ou duas threads se confere no emulador,
e não só no laboratório.

**Evidência:** `DirectorTest`, "cada troca que comeca avisa, para a camada que dorme acordar".
