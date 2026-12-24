---
name: gotcha-tempo-de-placa-no-mesmo-quadro
description: Comparar o tempo de vídeo de duas qualidades medidas em momentos diferentes acusa um efeito que não tem culpa.
type: gotcha
category: testes
date: 2026-12-23
---

**Sintoma:** o teste que exige "qualidade menor custa menos" acusou o Alto-falante (0,92 contra 0,86 ms) e o Rio (0,86 contra 1,31 ms). Na
hora seguinte, sem mudar nada, os dois passavam.

**Causa:** a qualidade máxima era medida, e segundos depois a mínima. Entre uma e outra, as outras classes de teste, que rodam em paralelo,
e os outros programas do computador usavam a mesma placa de vídeo.

**O que funciona:** desenhar as duas qualidades no mesmo quadro, uma logo depois da outra, e comparar os pares. O que atrapalha uma
atrapalha a outra. O limite do teste não mudou.

**Onde vale:** toda comparação de tempo entre duas versões da mesma coisa: alterne as duas em vez de medir uma inteira e depois a outra.

**Evidência:** `MatterEffectsTest`, `MusicEffectsTest` e `GpuClock` em `:visual-lab`.
