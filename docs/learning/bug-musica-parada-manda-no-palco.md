---
name: bug-musica-parada-manda-no-palco
description: Uma música em pausa continuava dona do palco, e ele não reagia ao arquivo do celular nem às notas que a pessoa tocava.
type: bug
category: visual
date: 2026-12-23
---

**Sintoma:** depois de pausar uma música do catálogo, um arquivo do celular tocava com o Rio de notas parado no ponto da pausa. O mesmo
valia para Aurora, Fogos e Rio travados na área Notas: a pessoa tocava, e nada se mexia. Um dia depois, no celular, Criar mostrava a
constelação de um toque de chamada ouvido em Músicas, logo acima do nome de outra música.

**Causa:** a música fica no motor em pausa, pronta para voltar, e os efeitos tratavam "há uma partitura carregada" como "a música está em
cena". Os testes sempre começavam com o motor vazio. A primeira correção disse ao palco "esta área mostra uma música", mas não qual: o motor
guarda uma música só, e cada tela tem o seu tocador.

**Correção:** o que soa aparece sempre. Parado, só fica em cena o que é da tela aberta: cada tocador se apresenta ao entregar a música
(`SongPlayer.owner`), e `StageRequest.still` diz à sonda se vale a música, o arquivo, o último que soou ou nenhum (`StillSound`).

**Como não repetir:** estar carregado, estar em pausa e soar são três coisas, e de quem é o som é a quarta. Teste cada fonte de som com
outra em pausa por trás dela, e cada tela com a música de outra tela no motor.

**Evidência:** `ProbeTest`, "entre a musica e o arquivo, em cena esta quem soou por ultimo", "fora das areas de musica, a que esta em pausa
cede o palco a nota que a pessoa toca" e "a musica ou o arquivo de outra tela sai de cena quando para"; `ShellTest`, "em Criar, a musica de
outra tela nao fica parada no palco".
