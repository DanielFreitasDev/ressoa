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

**Correção:** recriado, o serviço recebe um `onStartCommand` sem `Intent`. Ele redesenha o widget e sai, e o botão encontra o receptor.
Responder `START_NOT_STICKY` também soltava o botão, mas deixava o widget aceso, dizendo "parar" sem som nenhum: ninguém mais nascia para
corrigi-lo.

**Como não repetir:** prove cada controle de fora do app em três estados: aberto, fechado pela pessoa e encerrado pelo Android no meio de
uma pausa. O último se faz com `kill -9`, porque `am force-stop` também cancela o que o Android recriaria.

**Evidência:** as provas `interrupcoes` e `defora` de `tools/aparelho.py`: a sessão voltava em `NONE` e agora volta em `PLAYING`, do ponto
em que parou, e o widget volta ao repouso. `BoxButtonTest` guarda o que o serviço recriado faz.
