---
name: bug-sono-devolve-o-eco
description: No fim do tempo de dormir, o volume voltava antes de o eco acabar, e quem dormia ouvia a cauda da música.
type: bug
category: som
date: 2026-12-25
---

**Sintoma:** o tempo de "Dormir" acabava, a música sumia, e meio segundo depois um resto dela voltava, com até −14 dBFS de pico.

**Causa:** o app abaixava o volume até zero, pausava, esperava 0,4 s e o devolvia. Em uma música com muita sala e eco, o som guardado neles
durava até onze segundos.

**Correção:** o volume só volta com o motor em silêncio, e a pausa leva a sala e o eco junto.

**Como não repetir:** depois de abaixar o som para esconder alguma coisa, espere ela acabar, e não um tempo fixo. Teste com a música de
maior eco.

**Evidência:** o teste do sono em `SoundHubTest` exige que o som nunca suba depois da pausa.
