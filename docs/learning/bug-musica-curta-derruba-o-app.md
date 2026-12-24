---
name: bug-musica-curta-derruba-o-app
description: Quatro batidas gravadas e enviadas para Criar fechavam o app, porque o roteiro das cenas contava com pelo menos 8 segundos de música.
type: bug
category: visual
date: 2026-12-23
---

**Sintoma:** gravar quatro toques de bateria em Notas e escolher "Mandar para Criar" fechava o app, com `NoSuchElementException` na thread
do palco. Metade dos toques de celular e o vídeo de uma música curta cairiam do mesmo jeito.

**Causa:** `EffectDirector` procurava a última troca de cena que deixasse 8 s para o retrato final. Em uma música mais curta do que isso não
há nenhuma, e `last { }` lança exceção. Os testes do roteiro só usavam as músicas do catálogo, todas com mais de 30 s.

**Correção:** música menor que o retrato ganha uma cena só. E a seção sem duração, comum em MIDI com duas marcas no mesmo lugar, não ganha
cena.

**Como não repetir:** o que recebe músicas da pessoa se testa com as músicas da pessoa: sem nota, com uma nota, com um segundo. `first { }`,
`last { }` e `single { }` sobre dados que vêm de fora pedem a pergunta "e se não houver nenhum?".

**Evidência:** `DirectorTest`, "musica curta demais para um retrato tem uma cena so" e "qualquer formato de musica ganha um roteiro que cabe
nela"; `ShortSongTest`, com os 12 efeitos.
