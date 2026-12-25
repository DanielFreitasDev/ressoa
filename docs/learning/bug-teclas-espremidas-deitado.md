---
name: bug-teclas-espremidas-deitado
description: Com o celular deitado e letra grande, as teclas ficavam com 12 dp de altura, e as capturas não mostravam.
type: bug
category: telas
date: 2026-12-24
---

**Sintoma:** no emulador deitado, com uma música em pausa e a letra em 200%, as teclas de Frequência ficavam com 2 milímetros de altura.
Todas as capturas de tela deitada passavam.

**Causa:** cada captura fotografava só a tela, em um espaço maior do que o app dá a ela. Faltavam as barras do Android, a linha dos ícones,
a barra das áreas e a da música em pausa: a tela recebia 384 dp de altura no teste e 228 no aparelho. Notas desenhava as barras por conta
própria, com medidas que já tinham mudado.

**Correção:** a barra da música subiu para a linha dos ícones quando o celular está deitado, e o meio da tela rola quando não cabe.

**Como não repetir:** `Shots` recebe onde a tela mora (`Place.AREA`, `SCREEN` ou `WINDOW`) e desconta as barras de verdade, com as medidas
de `ShellSizes`. Toda captura também falha se algo que se toca ficar com menos de 24 dp de altura, a menor medida das regras de
acessibilidade da web. `ShellShots` fotografa o app montado, com uma música em pausa.

**Evidência:** no primeiro dia, a conferência de altura achou mais um caso: o aviso de grave, deitado, deixava as teclas com 21 dp.
