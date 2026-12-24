---
name: bug-conta-que-segue-o-quadro
description: Uma simulação com um passo por quadro some, estoura ou para de se mexer quando o celular atrasa.
type: bug
category: visual
date: 2026-12-24
---

**Sintoma:** no emulador, a cerca de 25 quadros por segundo, o fio do Rio virava um pente em zigue-zague. No laboratório, a 20 quadros por
segundo, o fio e todos os grãos dele sumiam e não voltavam, e a areia do Alto-falante deixava de pular com o bumbo. A 60 e a 120, nada disso
aparecia.

**Causa:** as duas contas usavam o tempo do quadro como passo. A corda do Rio tem 128 pontos e uma tensão alta: com passos acima de 6 ms o
erro cresce a cada volta, chega ao infinito e vira NaN, que passa para os grãos. A mola do cone não estourava, mas com um passo de 50 ms o
freio tirava 95% do empurrão da batida antes de o cone sair do lugar.

**Correção:** passos fixos, tantos quantos couberem no quadro. `Rope` anda de 2,8 em 2,8 ms, e `SpeakerEffect.move`, de 8,3 em 8,3 ms, junto
com os grãos.

**Como não repetir:** mola, corda e queda andam em passos fixos, nunca em um passo por quadro. Olhe cada efeito também com
`tools/lab.sh … --fps 20`. O `SlowFramesTest` compara os doze a 60 e a 20 quadros por segundo, faixa por faixa da tela: na média da tela
inteira, a chapa vazia escondia os dois defeitos.

**Evidência:** no drop de "Motor a Mil", tema escuro, a faixa do fio media 22,4 de desenho a 60 quadros e 9,3 a 20; agora, 22,4 e 22,5. A
do cone, 42,9 e 27,5; agora, 40,4 e 41,4. Com o código antigo de cada um de volta, o teste reprova o efeito dele.
