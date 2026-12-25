---
name: gotcha-dex-no-emulador
description: O DeX se prova no emulador com um monitor simulado, e gesto de dois dedos não existe para quem só tem o mouse.
type: gotcha
category: android
date: 2026-12-24
---

**Sintoma:** em um monitor, só com o mouse, não havia como sair de Brincar. Nenhum teste de tela mostrava, porque todos usam dedos, e a
janela larga já tinha capturas certas.

**Causa:** a saída pede dois cantos segurados ao mesmo tempo, e o mouse é um ponteiro só. O gesto de voltar, ali, apenas mostra os cantos.

**Correção:** o mouse segurando um canto vale pelos dois (`PlayState.down(…, mouse)`). Na mesma prova, a roda de frequência ganhou a
rodinha do mouse.

**Como não repetir:** todo gesto de dois dedos precisa de um caminho para o mouse. Prove no emulador, que aceita um monitor de mentira:

- `settings put global overlay_display_devices "1920x1080/160,should_show_system_decorations"` cria o monitor. Vazio, ele some, como quem
  puxa o cabo.
- `settings put global enable_freeform_support 1`, e `am start --display 2 --windowingMode 5 -n <app>` abre em janela. O número sai em
  `dumpsys display`.
- `am task resize <tarefa> <esquerda> <topo> <direita> <base>` muda o tamanho, `input mouse -d 2 tap x y` e `input keyboard -d 2 keyevent n`
  usam o monitor, e `screencap -d <número grande de "dumpsys SurfaceFlinger --display-id">` fotografa.

**Evidência:** quatro tamanhos de janela, de 360 x 340 a 1920 x 1000 dp, o teclado e o mouse. Com uma música tocando, tirar o monitor levou
o app para a tela do celular sem parar o som.
