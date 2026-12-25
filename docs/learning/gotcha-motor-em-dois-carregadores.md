---
name: gotcha-motor-em-dois-carregadores
description: libressoa.so só abre uma vez por processo; misturar teste comum e Robolectric no mesmo módulo dá UnsatisfiedLinkError.
type: gotcha
category: testes
date: 2026-12-23
---

**Sintoma:** `UnsatisfiedLinkError: Native Library …/libressoa.so already loaded in another classloader`, só quando os testes do módulo
rodam juntos.

**Causa:** o Java aceita uma biblioteca nativa em um carregador de classes por processo. O teste comum abre o motor no carregador normal, e
o Robolectric tem o próprio.

**Correção:** no módulo em que algum teste usa o Robolectric e o motor, toda classe que toca no motor usa `RobolectricTestRunner`.

**Evidência:** `ExporterTest` e `ExcerptTest`, em `:share`.
