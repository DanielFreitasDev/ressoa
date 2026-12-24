---
name: bug-exportacao-sem-protecao
description: O ServiceCompat apaga os tipos de serviço que não conhece, e o Android 15 recusava o que mantém a exportação viva.
type: bug
category: android
date: 2026-12-24
---

**Sintoma:** depois de exportar com o app fora da tela, o aviso "Preparando o arquivo" ficava preso na lista. O arquivo saía, então nada
parecia errado. No registro havia uma linha: "Starting FGS with type none".

**Causa:** `ServiceCompat.startForeground` limpa do tipo pedido tudo que não conhece. O androidx.core 1.20.0 só conhece os tipos do Android
14, e o de processamento de mídia nasceu no 15: o tipo chegava zerado, e o Android recusava o serviço em toda exportação. Sem ele, o app
pode ser congelado assim que sai da tela. Um `catch (e: IllegalStateException)`, posto ali para um caso raro, transformava a recusa em uma
linha de registro que ninguém lia.

**Correção:** o serviço chama o `startForeground` do próprio Android. O `catch` pega só a recusa esperada
(`ForegroundServiceStartNotAllowedException`), e o andamento só aparece quando o serviço está à vista.

**Como não repetir:** confira o tipo que chegou ao Android (`foregroundServiceType` no teste, `dumpsys activity services` no aparelho).
Capture a exceção pelo nome mais estreito. Ao fim de cada passeio pelo app, leia os avisos dele: `adb logcat -d -s Ressoa:W`.

**Evidência:** `ExportServiceTest`: com o código antigo, o tipo que chega é 0, e não 8192.
