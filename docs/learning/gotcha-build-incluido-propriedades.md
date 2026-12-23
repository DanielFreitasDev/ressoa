---
name: gotcha-build-incluido-propriedades
description: O build-logic não herda o gradle.properties da raiz e abre um segundo compilador Kotlin de mais de 1 GB.
type: gotcha
category: build
date: 2026-12-23
---

**Sintoma:** com várias cópias de trabalho compilando, a memória acabava. Havia dois compiladores Kotlin por build, um deles só para os
plugins do projeto.

**Causa:** o build incluído (`includeBuild("build-logic")`) lê só o `gradle.properties` da pasta dele. Os ajustes de memória e de compilador
da raiz não valem lá.

**Correção:** `build-logic/gradle.properties` com `kotlin.compiler.execution.strategy=in-process`, que compila dentro do próprio Gradle.
