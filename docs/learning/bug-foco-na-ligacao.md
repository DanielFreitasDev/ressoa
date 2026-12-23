---
name: bug-foco-na-ligacao
description: Desistir do foco de áudio durante uma ligação faz a música nunca voltar; o Android só devolve o foco a quem esperou.
type: bug
category: android
date: 2026-12-23
---

**Sintoma:** depois de uma ligação longa, a música ficava parada para sempre. Depois de uma curta, voltava.

**Causa:** na ligação o Android tira o foco por um tempo e o devolve no fim, mas só ao app que manteve o pedido. O app abandonava o foco
depois de alguns segundos em silêncio, para economizar bateria.

**Correção:** com o foco emprestado, o pedido fica guardado, e notas novas não soam: `hub.note` devolve `LiveNotes.NONE`, que pode ser
solta sem efeito.

**Como não repetir:** nunca chamar `abandonAudioFocusRequest` entre `AUDIOFOCUS_LOSS_TRANSIENT` e `AUDIOFOCUS_GAIN`. Um novo pedido recusado
durante a ligação não apaga o antigo.

**Evidência:** testes da ligação em `SoundHubTest`.
