---
name: gotcha-caixinha-virtual
description: O emulador aceita uma caixinha Bluetooth de mentira, que entra no rádio simulado dele e grava o que o app toca nela.
type: gotcha
category: ambiente
date: 2026-12-25
---

**O que funciona:** o Bumble, do Google, fala com o `netsim`, o rádio que todos os emuladores do computador dividem.
`tools/caixinha_virtual.py` aparece no Bluetooth do emulador, recebe o som e tem botões. `tools/caixinha.py` a pareia e faz as provas.

**O que engana:**

- A cada vez que ela liga, o rádio lhe dá outro endereço, e o Android a vê como nova. Guardar a senha da vez anterior só faz o pareamento
  falhar com "incorrect PIN".
- O endereço novo pode repetir um antigo, e aí o Android tenta a senha velha e desiste sem perguntar nada. Se ela aparece e não pareia,
  apague os pareamentos do emulador: Bluetooth desligado, `su 0 rm /data/misc/bluedroid/bt_config.conf`, e ligado de novo.
- Com ela ligada, o som não passa mais pelo computador: `tools/medir_saida.py` grava silêncio.
- O Android ainda manda três segundos de silêncio depois que o som acaba.
- O chiado de um chimbal erra 2 ms na medida de um intervalo. Use uma peça seca, como o aro.

**Como não repetir:** o que depende da caixinha se mede no que chega a ela. A rajada torta e o botão que não retomava só apareceram ali.

**Evidência:** 60, 440 e 1.000 Hz escolhidos na tela chegaram a ela com erro menor que 0,001 Hz.
