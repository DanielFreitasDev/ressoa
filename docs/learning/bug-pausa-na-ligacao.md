---
name: bug-pausa-na-ligacao
description: Mostrar a perda passageira do foco como pausa faz o Media3 tirar o serviço do primeiro plano em dez minutos, e a volta sai muda.
type: bug
category: android
date: 2026-12-23
---

**Sintoma:** depois de uma ligação de mais de dez minutos com a tela apagada, o app achava que tocava, e nada saía.

**Causa:** na ligação o app parava o som e dizia à sessão que estava pausado. O Media3 mantém o serviço no primeiro plano só por dez
minutos depois de uma pausa. No Android 17, som de app em segundo plano sem esse serviço é calado, sem erro nenhum.

**Correção:** durante a ligação a sessão diz "quero tocar, mas estou suspenso": `playWhenReady` verdadeiro e
`PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS` (`SessionPlayer`, com `SoundHub.waiting`).

**Como não repetir:** pausa é só o que a pessoa pediu. Qualquer outra parada passageira vai como suspensão.

**Evidência:** `em uma ligacao o som fica suspenso, e nao pausado`, em `SessionPlayerTest`. Veja também
[bug-foco-na-ligacao](bug-foco-na-ligacao.md).
