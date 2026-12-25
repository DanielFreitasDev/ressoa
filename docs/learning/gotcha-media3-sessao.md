---
name: gotcha-media3-sessao
description: Sem addSession() no onCreate do serviço, o Media3 não cria a notificação nem põe o serviço em primeiro plano.
type: gotcha
category: android
date: 2026-12-23
---

`MediaSessionService.onGetSession` só é chamado quando algum controlador se conecta. O app comanda o tocador direto, sem controlador,
então a sessão nunca chegava ao serviço: nem notificação, nem primeiro plano.

**Correção:** o serviço chama `addSession(session)` no `onCreate`.

**Vale lembrar:** depois de uma pausa o Media3 mantém o serviço em primeiro plano por 10 minutos. No Android 17, áudio em segundo plano sem
serviço em primeiro plano falha calado, e `cmd audio set-hardening throw` faz o erro aparecer. A documentação do Google chama o comando de
`set-enable-hardening`: com esse nome ele responde "certo" e não liga nada. Leia o estado de volta, com
`dumpsys audio | grep mHardeningOverride` (3 é ligado). `clear-hardening` volta ao normal. A prova `interrupcoes`, em `tools/aparelho.py`,
faz tudo isso.
