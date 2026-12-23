---
name: gotcha-atividade-de-teste-no-app
description: Teste de tela no módulo do app não acha a atividade vazia do Compose; ela precisa entrar no manifesto do próprio app.
type: gotcha
category: testes
date: 2026-12-23
---

**Sintoma:** no módulo `:app`, os testes de tela falhavam com `Unable to resolve activity for Intent … ComponentActivity`. Nos módulos das
áreas, os mesmos testes passavam.

**Causa:** a atividade vazia vem de `ui-test-manifest`. Em uma biblioteca o manifesto dos testes a inclui com `testImplementation`; em um
aplicativo, o Robolectric lê o manifesto do app já montado.

**Correção:** no `app/build.gradle.kts`, `debugImplementation(libs.compose.test.manifest)`. O APK final não a leva, porque ela só entra na
variante de testes.

**Evidência:** `EffectSheetTest`.
