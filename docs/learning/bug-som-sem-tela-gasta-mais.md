---
name: bug-som-sem-tela-gasta-mais
description: Som que nasce do widget ou da caixinha usava o modo que gasta mais, porque nenhuma tela saiu de vista para avisar
type: bug
category: som
date: 2026-12-25
---

**Sintoma:** com o app encerrado, a música que começava pelo widget, pelo botão rápido ou pelo botão da caixinha tocava, mas
abria a saída de som pela rota mais rápida, que gasta mais bateria. Com "Vibrar com o grave" ligado, o celular ainda vibrava
sem ninguém olhando para ele.

**Causa:** o modo que poupa só era ligado quando a última tela saía de vista. Um processo que nasce só para tocar nunca teve
tela: o aviso não chega, e ficava valendo o estado inicial, que era o de app aberto.

**Correção:** o app já nasce no modo que poupa. Se há uma tela à vista, o observador do ciclo de vida é avisado na mesma hora em
que se inscreve, e desliga o modo antes de qualquer som.

**Como não repetir:** estado que só muda por aviso precisa nascer com o valor certo para quando nenhum aviso vem. Pergunte o que
acontece se o processo começar pelo serviço, e não pela tela.

**Evidência:** `BoxButtonTest` abre o app pelo botão da caixinha, sem tela, e confere que a saída pedida é a que poupa.
