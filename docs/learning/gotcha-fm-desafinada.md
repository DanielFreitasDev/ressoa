---
name: gotcha-fm-desafinada
description: Em FM de razão 1:1, desafinar o par em poucos cents cria corrente contínua ou apaga a nota no meio.
type: gotcha
category: motor
date: 2026-12-23
---

**Sintoma:** o piano elétrico (`fm-keys`) caía até 25 dB no meio da nota presa e voltava. Ao desafinar só o modulador, aparecia corrente
contínua de −56 dBFS.

**Causa:** duas portadoras de volume parecido, afinadas com 2,5 cents de diferença, se cancelam por inteiro de tempos em tempos. Já o
modulador 0,7 cent acima da portadora gera a frequência diferença, de uma fração de hertz: corrente contínua na prática.

**Correção:** todos os osciladores na mesma afinação. O movimento vem do chorus e do balanço estéreo.

**Evidência:** `nao estouram nem deixam corrente continua`, em `SynthTimbresTest`.
