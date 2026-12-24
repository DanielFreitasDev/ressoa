---
name: bug-valor-velho-no-compose
description: Gesto, tecla, conteúdo móvel e campo de texto seguem com o valor de quando nasceram, e captura de tela não mostra.
type: bug
category: telas
date: 2026-12-23
---

**Sintoma:** digitar 60 e tocar em **Pronto** não fazia nada. O grave e o tom saíam do meio ao arrastar, e arrastar de volta era
ignorado. As teclas do piano da Fábrica não acendiam com a frase. Renomear uma música com o campo de outra aberto dava a ela o nome da
primeira. Uma busca só por isso achou 17 defeitos em oito telas.

**Causa:** a peça guarda um valor da composição em que nasceu e continua com ele. Os caminhos que apareceram:

- **`::funcaoLocal` em um parâmetro.** O Kotlin considera iguais duas referências à mesma função local, mesmo com outros valores
  capturados. O Compose compara com `equals`, conclui que nada mudou e não refaz a tecla. Uma lambda não tem o problema.
- **`pointerInput(Unit)`.** O bloco nasce uma vez: ele guarda as lambdas, os valores e o tamanho daquela hora.
- **`remember(state) { movableContentOf { … } }`.** O conteúdo móvel guarda tudo o que captura.
- **`rememberSaveable` de um texto, sem chave.** O campo de um item serve ao seguinte.
- **Trabalho longo.** A corrotina lê o estado no começo e grava no fim, por cima do que a pessoa mudou no meio.
- **Hora lida na composição.** O nome da gravação levava a hora em que a tela apareceu, e não a do toque em Gravar. Onze minutos de
  diferença, no emulador. A hora se lê dentro da lambda do toque.

**Correção:** ler o estado dentro da função, na hora do gesto. O parâmetro lido em um bloco que dura passa por `rememberUpdatedState`. O
campo de texto fica em `key(item) { … }`. Quem grava no fim confere antes se a base ainda é a mesma.

**Como não repetir:** captura de tela não mostra este defeito, e girar a tela no meio do teste o esconde, porque recria a peça. O teste
faz o gesto inteiro com o dedo e muda o valor por fora entre um gesto e outro.

**Evidência:** testes "digitar com o dedo e tocar em Pronto escolhe a frequencia" (`FrequencyScreenTest`), "o grave e o tom voltam ao meio
arrastando" (`PlayerTouchTest`), "a frase acende as teclas do piano" (`FactoryTouchTest`) e "o volume mexido enquanto a musica e refeita
entra na nova" (`CreateStateTest`). O primeiro caso apareceu no passeio de `tools/passeio.py`, que digita como uma pessoa. O da hora está em
`PlayingTest`, que troca o fuso com a tela aberta para o relógio pular sem espera.
