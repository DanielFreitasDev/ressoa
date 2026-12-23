---
name: gotcha-gravacao-unica
description: Instrumento gravado com uma força só fica igual quando tocado de leve; o filtro do toque precisa seguir a altura da nota.
type: gotcha
category: musica
date: 2026-12-23
---

**Sintoma:** em sanfona, celesta, cravo, kalimba e ukulele, tocar de leve era só baixar o volume. As notas graves de outros instrumentos
gravados uma vez só tinham o mesmo defeito.

**Causa:** o filtro do toque leve parava em uma frequência fixa. Uma nota grave de flauta quase não tem som acima de 4 kHz, então não havia
nada para tirar.

**O que funciona:** onde só existe uma gravação, o filtro fecha mais e pode descer até perto dos primeiros harmônicos daquela nota
(`SampleVoice::start`). Onde há gravações de forças diferentes, são elas que dizem como o toque leve soa.

**Evidência:** `RecordingsTest`, `host/testes_amostras.cpp` e o commit `fix(engine): escurece o toque leve onde há uma gravação só`.
