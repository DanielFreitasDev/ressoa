---
name: bug-chimbal-que-ninguem-via
description: Em um arquivo do celular o chimbal não mexia em Cordas nem em Água, e quase nada em outros três efeitos; o primeiro teste não acusava
type: bug
category: efeitos
date: 2026-12-25
---

**Sintoma:** com uma música do celular, tirar o chimbal não mudava um ponto da tela em Cordas e em Água. Em Placa, Alto-falante e Fogos
mudava até 0,05% dela.

**Causa:** nas músicas do app cada peça da bateria é uma voz, e cada efeito escolheu o que faz com ela. Em um arquivo só chegam o som
misturado e a hora de cada batida, e a do prato ia parar em uma voz de ruído que esses efeitos descartavam.

**Correção:** o quadro de som traz `cymbal` e `cymbalCount`, e cada efeito responde do seu jeito. Na Água ele tem uma vaga só dele: com a
música cheia, as ondas do bumbo ocupam quase todas as outras, e disputando ele nunca pingava.

**Como não repetir:** três medidas enganaram antes de uma servir. Com o chimbal junto do baixo, a resposta ao baixo passava por dele. Com a
filmagem acabando 0,12 s depois da batida, um anel que leva 0,3 s para abrir dava zero. Com os Fogos, tirar uma batida mudava o sorteio das
flores seguintes, e a flor em outro lugar parecia resposta: 3% da tela, quando a verdadeira era 0,04%. Dê um instante só seu a cada parte,
filme até a resposta acabar, não deixe nada novo bater depois dela e **abra a imagem da diferença**.

**Evidência:** `PhoneFileTest`: nos 12 efeitos e nos dois temas, cada parte muda pelo menos 0,1% da tela, e o mesmo som duas vezes, 0,00%.
