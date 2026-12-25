---
name: bug-app-aberto-so-para-a-copia
description: na volta da cópia de segurança o Android abre o app sem a RessoaApp; o widget caía nessa hora, e os dados se perdiam
type: bug
category: android
date: 2026-12-25
---

**Sintoma:** com o widget na tela inicial, `bmgr restore` deixava o banco vazio. No registro: `Unable to create agent` e
`ClassCastException: android.app.Application cannot be cast to app.ressoa.RessoaApp`, em `FavoriteWidget.onUpdate`. Sem o widget, a mesma
prova passava.

**Causa:** para copiar ou devolver os dados, o Android abre o processo em modo reduzido, com um `Application` qualquer no lugar da
`RessoaApp`. Na volta, os avisos continuam chegando, e um deles manda o widget se redesenhar. O processo caía no meio, com os dados de antes
já apagados. O botão rápido, o da caixinha, o serviço de som e a tela faziam a mesma conversão.

**Correção:** `Context.ressoaApp`, em `RessoaApp.kt`, devolve nulo nessa hora, e quem recebe nulo não faz nada. `RestoringTest` chama cada
ponto de entrada com um `Application` comum.

**Regra:** o que o Android pode chamar sozinho (receptor, serviço, tela) pede o app por `ressoaApp`, e não por conversão. A prova
`tools/aparelho.py copia` só vale com o widget na tela inicial.
