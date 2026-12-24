---
name: bug-solido-que-sumia
description: Um efeito que atende as vozes na ordem do motor tira a vaga de uma nota que ainda soa.
type: bug
category: visual
date: 2026-12-24
---

**Sintoma:** em trechos cheios, um sólido de Formas sumia de um quadro para o outro, e os vizinhos trocavam de lugar ao mesmo tempo. No
"Sonho de Amor", era o maior da tela.

**Causa:** o quadro de som traz as vozes na ordem das vagas do motor, e não na de nascimento: a nota que acabou de entrar pode vir antes de
outra que soa há segundos. Com 16 sólidos e 18 notas, quem chegava via todos ainda por atender e tomava o de alguém. No quadro seguinte, a
nota roubada chegava "de novo" e tomava o de outra. Os números também enganavam: a música, o teclado, as ondas e os arquivos do celular
contam as notas cada um desde o começo, e a oitava nota da música tinha o número da primeira tocada ao vivo.

**Correção:** primeiro o efeito atende quem já tem lugar, e só depois quem chega. Quem cede a vaga termina de se desfazer onde estava, e
cada nota ganha um sólido uma vez só. O número da nota agora leva a origem (`Origin.mark`).

**Como não repetir:** efeito com menos lugares do que vozes separa os antigos dos novos antes de dar lugar a alguém. No teste, deixe uma
nota curta viva no começo: é ela que abre a primeira vaga do motor para quem chega depois. Sem isso, o código antigo passava.

**Evidência:** com o código antigo, o teste perde 32,4% da área colorida em um quadro; com o novo, no máximo 2%.
