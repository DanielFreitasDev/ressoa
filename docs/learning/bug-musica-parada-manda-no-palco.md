---
name: bug-musica-parada-manda-no-palco
description: Uma música em pausa continuava dona do palco, e ele não reagia ao arquivo do celular nem às notas que a pessoa tocava.
type: bug
category: visual
date: 2026-12-23
---

**Sintoma:** depois de pausar uma música do catálogo, um arquivo do celular tocava com o Rio de notas parado no ponto da pausa. O mesmo
valia para Aurora, Fogos e Rio travados na área Notas: a pessoa tocava, e nada se mexia.

**Causa:** a música fica no motor em pausa, pronta para voltar, e os efeitos tratavam "há uma partitura carregada" como "a música está em
cena". Os testes sempre começavam com o motor vazio.

**Correção:** em `SongSense`, em cena fica quem soou por último: a música, o arquivo ou, fora das áreas de música, a onda ou nota ao vivo.
`StageRequest.followsSong` diz à sonda em que tipo de área o palco está.

**Como não repetir:** estar carregado, estar em pausa e soar são três coisas. Teste cada fonte de som com outra em pausa por trás dela.

**Evidência:** `ProbeTest`, "entre a musica e o arquivo, em cena esta quem soou por ultimo" e "fora das areas de musica, a que esta em pausa
cede o palco a nota que a pessoa toca".
