---
name: bug-texto-de-uma-tela-em-outra
description: Dois módulos com um texto de mesmo nome ficavam com um valor só no app montado, e uma tela mostrava a palavra de outra.
type: bug
category: telas
date: 2026-12-23
---

**Sintoma:** no app instalado, a tecla de desfazer da Fábrica dizia "Voltar à música de…", cortada, e a de cancelar um arquivo dizia
"Fechar". As capturas das mesmas telas estavam certas.

**Causa:** cada módulo tinha o seu `undo`, o seu `cancel`, o seu `save`. Ao montar o app, o Android junta os recursos de todos, e de cada
nome sobra um valor. O teste de um módulo só enxerga os recursos dele, por isso passava. Eram 17 nomes repetidos, 7 com textos diferentes.

**Correção:** cada nome existe uma vez. O que é mesmo comum a duas telas, como o nome das camadas, mora na `:sound-ui`.

**Como não repetir:** `ResourceNamesTest`, no módulo do app, lê os recursos de todos os módulos e falha com nome repetido.

**Evidência:** foto da Fábrica no emulador, e o teste.
