---
name: gotcha-leitor-de-tela
description: Peça com nome e texto dentro é dita duas vezes, foco pedido cedo não chega ao leitor, e o que muda sozinho fala sobre a música.
type: gotcha
category: telas
date: 2026-12-25
---

**Sintoma:** com o TalkBack ligado, uma brincadeira era lida como "Terremoto. O chão tremendo. Terremoto". Um controle deslizante dizia
"40%" sem dizer de quê e parava mais três vezes nas palavras dele. "Encaixe das notas" era lido antes de toda a tela do Editor. Os efeitos
eram contados "1 de 12, 4 de 12, 7 de 12". Entre a primeira e a segunda tecla do piano, ele lia a régua das oitavas, que fica em cima
delas. No tocador, dizia "Favorita, Compartilhar, Lista" e só depois o autor, que está à esquerda dos três. Abrir uma gaveta deixava a
leitura no título do app, atrás dela. Com a música tocando, a fita do tempo repetia "0:19 de 2:48" por cima do som, ou dizia "0,0509". A
fila das brincadeiras contava "4, 2, 3, 4, 2 de 109", e são 103. A Grade ia e voltava entre duas fileiras. Depois de dar um nome a uma
música, a leitura voltava ao alto do app. As capturas estavam certas, e toda peça tinha nome.

**Causa:** cada caso tem a sua.

- **Nome próprio mais texto dentro.** `clickable`, `selectable` e `semantics(mergeDescendants = true)` somam os textos de dentro à
  `contentDescription`, em vez de trocá-los por ela. Sem juntar, cada texto vira uma parada. Calar o texto de dentro e pôr `text` na
  própria peça não basta: havendo algo dentro dela, o Compose entrega a descrição em uma peça à parte, e o leitor diz os dois.
- **Grupo com nome que não é lista.** Sem `selectableGroup()` ou `collectionInfo`, o TalkBack trata o grupo como uma peça a mais.
- **Escolha em mais de uma fileira, ou em fila que rola.** O Compose numera cada peça de um `selectableGroup()` dentro da fileira dela, e
  em uma `LazyRow` conta só as que estão montadas, com os riscos entre elas no total.
- **Ordem pelo lugar na tela.** As peças são lidas por faixas de altura, e as faixas que se sobrepõem viram uma só. Uma tecla de 48 dp em
  uma linha de texto mais baixa sobe até a linha de cima, e é lida com ela. Casas postas por conta em dp se tocam por um pixel, e duas
  fileiras viram uma, lida em zigue-zague. Só `isTraversalGroup` mantém um grupo junto.
- **Foco pedido cedo.** O Compose conta ao leitor o que há na tela de décimo em décimo de segundo. Um foco pedido antes disso é de uma peça
  que o leitor ainda não conhece, e ele o ignora sem avisar.
- **Peça que some com o leitor nela.** Fechar um campo ou um teclado leva a peça embora, e a leitura recomeça do alto da tela.
- **Peça que muda de lugar.** O Compose reconhece as peças de uma fila pela ordem delas. Quando uma entra no começo, todas as outras viram
  peças novas: marcar a primeira favorita fazia surgir uma aba, e a leitura largava a estrela da música e ia para as abas.
- **Peça que muda sozinha.** O TalkBack diz de novo o nome e o estado da peça em que está a cada mudança: a tecla do piano que acendia com
  a música dizia "soando" a cada nota. Com o estado vazio, ele lê o número cru da faixa do controle.
- **Passo contado do lugar lido.** O gesto de ajustar soma um vigésimo ao valor que a peça tinha quando foi lida. Em uma fita que anda, ele
  levava a música para trás.

**Correção:** `clearAndSetSemantics` depois do `clickable`: ele apaga só o que vem depois na cadeia e o que está dentro, e o toque
continua. Os grupos usam `choiceRow`, `choiceGrid` ou `namedRow`, de `Reader.kt`, e nunca `selectableGroup()` direto; uma linha de texto
com teclas usa `readTogether`, e as casas de uma grade desenhada usam `ReadGrid`. `readFrom` espera 300 ms para pedir o foco, e
`rememberReadBack` diz para que peça a leitura volta quando um campo se fecha. Ele fica em quem não sai da tela enquanto o campo está nela,
e o pedido vale por um segundo: esquecido aceso, ele puxaria a leitura bem depois, na próxima vez que a peça aparecesse. As fitas usam
`movingPlace`: ele pergunta ao Compose em que peça o leitor está, e só troca o lugar escrito quando ele sai dali, quando um gesto dele pula
ou quando o som para. Do gesto, vale a distância. O que muda com a música não vira estado da peça, e um teclado que segue a melodia fica
parado com o leitor ligado. Em uma fila que ganha e perde peças, cada uma leva o próprio nome em `key`.

**Como não repetir:** toda captura de tela confere o que o leitor diria e em que ordem (`readAloud`, em `:shots`), e o teste falha com o
motivo e o nome da peça. As falas de cada tela ficam em `build/leitura`, uma por linha: leia as da tela que você mudou. O que isso não vê é
o que acontece ao abrir, ao fechar e com a música tocando: isso se ouve, com o TalkBack ligado. Leia as falas no registro do Android, e não
na legenda delas: com a legenda aberta, o TalkBack acha que as janelas ainda estão mudando e ignora o foco que o app pede. Ele também entra
nesse estado sozinho. Se um foco pedido não chega, procure `windows are not stable` no registro e religue o leitor antes de culpar o app.

**Evidência:** a primeira passada da conferência pelas capturas achou o defeito em todas as áreas do app. `TapeReaderTest` toca 20 segundos
com o leitor parado na fita. No emulador, com o TalkBack 17, abrir o teclado de algarismos diz "60,00 Hz" e segue pelas teclas, e fechá-lo
volta para o número grande.
