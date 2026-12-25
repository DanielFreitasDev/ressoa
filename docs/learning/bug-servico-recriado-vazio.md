---
name: bug-servico-recriado-vazio
description: Encerrado na pausa, o app era recriado pelo Android com uma sessão vazia, que tomava o botão da caixinha e não fazia nada.
type: bug
category: android
date: 2026-12-25
---

**Sintoma:** com a música em pausa, o Android encerrava o app para liberar memória. O botão de tocar da caixinha não fazia mais nada até a
pessoa abrir o app. Com o app fechado por ela, o mesmo botão funcionava.

**Causa:** o `MediaSessionService` do Media3 responde `START_STICKY` ao Android, que por isso recria o serviço um segundo depois da queda.
Ele nascia sem música, mas com uma sessão. O botão vai para a sessão que existir, e só na falta dela chega ao `BoxButtonReceiver`, que sabe
buscar a última música no disco.

**Correção:** `SoundService.onStartCommand` responde `START_NOT_STICKY`. O serviço só nasce por um pedido, e o botão encontra o receptor.

**Como não repetir:** prove cada controle de fora do app em três estados: aberto, fechado pela pessoa e encerrado pelo Android no meio de
uma pausa. O último se faz com `kill -9`, porque `am force-stop` também cancela o que o Android recriaria.

**Evidência:** `encerrado na pausa, o botão da caixinha traz a música de volta`, na prova `interrupcoes` de `tools/aparelho.py`: a sessão
voltava em `NONE` e agora volta em `PLAYING`, do ponto em que parou. `BoxButtonTest` guarda a resposta do serviço.
