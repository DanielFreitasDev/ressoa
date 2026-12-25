---
name: bug-caixinha-acha-que-toca
description: Com a saída de som aberta em silêncio, o Android diz à caixinha Bluetooth que a música toca, e o botão dela não a retoma.
type: bug
category: android
date: 2026-12-25
---

**Sintoma:** pausada pelo botão da caixinha, a música só voltava com ele depois de cinco segundos. Com o teclado de "Junto" à vista, não
voltava nunca. No celular, a sessão dizia "pausada", como devia.

**Causa:** desde o Android 16 QPR2, `MediaPlayerList` conta como tocando qualquer app com uma saída de música aberta, ainda que só passe
silêncio, e responde isso à caixinha no lugar do estado da sessão. O botão de tocar e pausar é um só: achando que toca, ela pede pausa.

**Correção:** sem fio, `SoundHub` fecha a saída assim que o motor se cala depois de uma pausa (decisão D118).

**Como não repetir:** pergunte à caixinha, e não só ao celular. `dumpsys media_session` estava certo o tempo todo.

**Onde vale:** no código do Android, leia o ramo da versão instalada (`android17-release`). Em `main`, esse trecho é outro.

**Evidência:** a prova `botoes` de `tools/caixinha.py`. A caixinha soube da pausa em 1,7 s no tocador, em "Junto" e com a tela apagada, e o
botão retomou nas três. `SoundHubTest` guarda o prazo de cada saída.
