---
name: gotcha-fileprovider-no-robolectric
description: O FileProvider guarda as pastas por processo e faz o segundo teste do Robolectric falhar com "Failed to find configured root".
type: gotcha
category: testes
date: 2026-12-23
---

**Sintoma:** o teste que pede o endereço de um arquivo passa sozinho e falha quando roda depois de outro, com "Failed to find configured
root".

**Causa:** o `FileProvider` guarda em uma variável estática as pastas do primeiro app que viu. O Robolectric dá a cada teste pastas novas no
mesmo processo, e as antigas já não valem.

**Correção:** limpar o mapa estático `sCache` antes de cada teste. `Fixtures.kt`, em `:share`, faz isso.

**Evidência:** `share/src/test/kotlin/app/ressoa/share/Fixtures.kt`.
