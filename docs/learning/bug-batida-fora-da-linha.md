---
name: bug-batida-fora-da-linha
description: No Editor, a batida gravada um pouco antes da linha virava um risco invisível, e o dedo não a encontrava
type: bug
category: telas
date: 2026-12-24
---

**Sintoma:** ao abrir no Editor uma bateria gravada em Notas, um bumbo do segundo compasso aparecia como um risco de um ponto de largura.
Tocar na casa onde ele se ouvia punha outro bumbo por cima, em vez de tirá-lo.

**Causa:** a casa de uma batida era a conta inteira de tique dividido por passo. Dez tiques antes da linha, ela pertencia à casa anterior e
só tinha dez tiques de largura para ser desenhada.

**Correção:** a menos de 30 tiques da linha seguinte, a batida é da casa que a linha abre, sem sair da hora em que foi tocada. A mesma conta
(`Steps`) serve ao desenho, ao dedo, ao leitor de tela e à mudança de força. De quebra, mudar a força não encaixa mais a batida na linha, e
um passo depois do fim aumenta a música.

**Como não repetir:** as músicas do catálogo caem sempre na linha. Teste cada tela de edição com o que a mão toca: adiantado, atrasado, duas
notas no mesmo passo e depois do fim.

**Evidência:** `EditorStateTest` (três casos) e `BoardMathTest` (dois), que falhavam antes. Capturas `bateria-tocada`.
