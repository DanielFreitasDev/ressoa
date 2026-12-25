---
name: gotcha-medida-de-um-sorteio-so
description: O pior quadro de uma área pequena depende do sorteio dos grãos; meça com vários sorteios antes de procurar a causa.
type: gotcha
category: testes
date: 2026-12-25
---

**Sintoma:** depois de uma mudança na Placa, `LyingTest` reprovou por areia atrás do nome da tela: 0,40%, para um limite de 0,30%. Quatro
hipóteses no código foram testadas, e nenhuma mexia no número.

**Causa:** não havia defeito. O teste guardava o pior de doze quadros em uma área de 130 por 83 pontos, em que meia dúzia de grãos voando já
soma isso. Com oito começos diferentes da música, a versão antiga e a nova davam a mesma média, e as duas passavam do limite de vez em
quando. Qualquer mudança no sorteio dos grãos troca qual dos quadros é o pior.

**O que funciona:** julgar pela média dos quadros. O defeito procurado, um fio de borda a borda, aparece em todos eles e dá dez vezes mais
do que os grãos soltos.

**Onde vale:** qualquer medida de efeito que sorteia. Quando um número piora depois de uma mudança, repita as duas versões com vários
sorteios antes de formular a primeira hipótese: são dois minutos. Ao trocar a medida, quebre o código de propósito e confira que ela ainda
reprova o defeito.

**Evidência:** `LyingTest`, "nenhum efeito passa por tras dos controles": com o fio do Rio de borda a borda, 0,7% a 1,2%, para um limite de
0,1%.
