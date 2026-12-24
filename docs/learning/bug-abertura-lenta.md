---
name: bug-abertura-lenta
description: A abertura esperava as tabelas de onda na thread da tela e dividia a placa de vídeo com uma cena que ninguém via.
type: bug
category: app
date: 2026-12-23
---

**Sintoma:** na versão final, o app levava de 2,3 a 4,8 segundos para abrir no emulador com o computador ocupado, e perto de 1 segundo com
ele livre. O pedido é até 1 segundo.

**Causa:** duas esperas escondidas. O motor montava sete tabelas de onda, uma depois da outra, dentro do `onCreate` da tela. E o palco
começava a compilar os programas da cena e a desenhar quadros pesados enquanto a interface ainda montava o primeiro quadro dela, por baixo
da tela de abertura: 145 a 360 ms de processador e a placa de vídeo, no pior momento, para imagens que ninguém via.

**Correção:** as tabelas são montadas em threads, uma para cada, e a conta começa em `Application.attachBaseContext`, enquanto o Android
ainda abre o app. O palco só pinta a cor da placa até a interface entregar o primeiro quadro (`registerFrameCommitCallback`), e aí a cena
começa.

**Como não repetir:** o tempo total não diz quem atrasa. Grave um rastro com o Perfetto e olhe todas as threads até o primeiro quadro, e não
só a da tela. Para comparar duas versões, alterne as instalações: a carga da máquina muda o número mais do que o código.

**Evidência:** as tabelas novas e as antigas são iguais byte a byte. Até o primeiro quadro, a thread do palco caiu para uns 65 ms.
