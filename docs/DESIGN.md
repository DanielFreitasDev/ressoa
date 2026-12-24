# Design do Ressoa

Para quem vai construir ou revisar uma tela. A direção visual completa é a seção 8 do pedido original; aqui está como ela virou
peças, medidas e regras. A tela Frequência é a régua: em dúvida, abra `feature/frequency` e faça parecido.

## A ideia

O app é uma placa de metal com areia em cima. O som é o que move a areia, e a interface é usinada na mesma placa: riscos,
teclas em relevo, trilhos e discos. Nada flutua, nada é vidro, nada é cartão.

A pergunta de toda revisão: esta tela só poderia ser do Ressoa, ou serviria para qualquer app?

## Regras de toda tela

1. **Silêncio é quase sem cor.** Texto e traço usam `material.grain` e `material.resting`. Cor só aparece com som, e é sempre a
   cor da nota que soa: `material.note(midi)` ou `material.frequency(hz)`. Não existe cor de marca nem cor decorativa.
2. **A mesma nota tem a mesma cor em todo lugar:** tecla, bloco do editor, contorno da melodia, efeito.
3. **Desenho antes de texto.** Onda, forma da melodia, levada e timbre se mostram pelo desenho dos próprios dados. Se um ícone
   puder ser o dado desenhado, é ele. Emoji nunca.
4. **O palco nunca é tapado por painel flutuante.** Controles ocupam o lugar de outros controles, na metade de baixo. Sem
   diálogo no meio da tela, sem véu escuro. Escolhas longas abrem na `PlateSheet`, que deixa o palco à vista.
5. **Polegar primeiro.** O que se usa tocando fica na metade de baixo. Alvo de toque de 48 dp ou mais, contando a folga.
6. **Um disco só.** Cada tela tem um `PlayDisc`, sempre no meio, embaixo. Ele é a ação principal.
7. **Textos curtos**, em português simples, com inglês em `values-en`. Verbo no botão. Sem promessa de saúde.
8. **Nada estático parecendo vivo e nada vivo sem som.** Com o som parado, nada se mexe sozinho.
9. Nada de `Card`, sombra difusa, degradê colorido, canto muito redondo, `TopAppBar` ou `FloatingActionButton` do Material.

## Esqueleto em pé (S24 Ultra: 384 x 832 dp)

| Faixa | Altura | O que é |
|---|---|---|
| Alto | 52 dp | nome da tela e atalhos (a casca do app desenha) |
| Palco | o que sobrar, metade da tela ou mais quando há som tocando | vivo, com `stageFocus` |
| Título ou número | 64 dp | o assunto da tela, em letra grande, pousado na areia com `stageIsland` |
| Linha de apoio | 24 dp | informação curta à esquerda e uma `QuietAction` à direita |
| Abas | 36 dp | `PlateTabs` |
| Faixa | 50 dp | conteúdo da aba, rolável, com `StripCell` |
| Miolo | o que a tela pedir | roda, fita, teclado, lista |
| Lados e disco | 88 dp | controles, `PlayDisc`, controles |
| Áreas | 58 dp | a casca do app desenha |

Deitado (largura de 560 dp ou mais e altura abaixo de 560) ou largo (840 dp ou mais): duas colunas, palco à esquerda e
controles à direita. Letra a 200%: só crescem as faixas com texto, e o que não couber rola.

Tela dividida ou janela solta, baixa e estreita (`PlateSizes.low`): o palco sai e fica uma tecla de tela cheia ao lado do assunto. O
assunto e o disco não saem do lugar, e o resto rola entre eles. Girar ou dividir a tela não recria nada: o que se digitava continua.

## Peças prontas (`:design`)

| Peça | Para quê |
|---|---|
| `Ressoa.material` | cores do tema: `plate`, `panel`, `outline`, `grain`, `resting`, `raised`, `groove`, `warning`, `onNote`, `note()`, `frequency()` |
| `RessoaType` | letras: `material.*`, `readout`, `key`, `wordmark` |
| `RessoaIcons` | ícones de um traço, 24 dp. Falta um? Desenhe lá, no mesmo traço de 1,8 |
| `Modifier.machined(...)` | peça em relevo na placa |
| `RepeatKey`, `PlateKey` | tecla que repete ao segurar; tecla comum, que pode ficar marcada |
| `QuietAction` | ação de texto e ícone, sem moldura; `bare` esconde a palavra quando a letra grande não deixa lugar |
| `PlateTabs`, `StripCell` | abas gravadas, que se estreitam antes de rolar e, rolando, deixam a próxima aparecer cortada, com um grão na linha por mudança que ficou ligada na aba (`TabMark`); casa de uma faixa rolável, com desenho e nome |
| `Fader` | ajuste contínuo, com trilho e cursor de metal; `center = true` para lados e tom, `large` para tocar sem olhar, `stacked` para o valor descer para uma segunda linha quando a letra é grande |
| `PlayDisc`, `ShapeDisc` | o disco de tocar, na forma do timbre (`TimbreShape`); o mesmo metal com outro desenho no meio, como o de gravar |
| `HzNumber` | número grande, com a largura da letra seguindo a altura do som |
| `WaveGlyph` | o desenho de uma onda, pela mesma função que faz o som |
| `PlateSheet` | gaveta para escolhas longas, sem véu, com o desenho do palco inteiro acima dela; em tela larga toma o lugar dos controles, à direita |
| `SheetColumn` | as linhas de uma gaveta: se não couberem todas, a parte à vista termina no fim de uma linha e some aos poucos |
| `Modifier.plateScroll()`, `Modifier.softEdges(lista)` | rolagem que some aos poucos onde a lista continua, sem texto cortado ao meio |
| `Ribbon` | a fita da música: seções, compassos e a agulha do agora |
| `Contour` | o contorno da melodia, na cor das notas |
| `Piano` | teclado de vários dedos, com teclas acesas e sugeridas |
| `StageFrame`, `PlateSizes`, `StageArea` | o esqueleto da tela com palco, em pé e deitado, e as medidas de cada faixa |
| `PlateHeader`, `PlateRow`, `PlateToggle`, `PlateField` | alto de uma tela sem palco; linha gravada; chave; campo de texto |
| `TimbreGlyph` (em `:sound-ui`) | a forma do timbre em miniatura, a mesma do disco |
| `TimbreSheet`, `SoundPrint` (em `:sound-ui`) | a gaveta de timbres: o primeiro toque deixa ouvir, o segundo escolhe; o risco de cada timbre, tirado do próprio som |
| `SnugText`, `FitText`, `TextStyle.upTo` | texto que se estreita e depois quebra (com `single`, encolhe em vez de quebrar); que encolhe até caber; que cresce só até um tamanho |

Os valores que mudam a cada quadro entram como função (`() -> Float`, `State<Color>`) e são lidos no desenho, não na
composição. É isso que mantém 120 quadros por segundo.

## Palco (`:visual-android`)

- `Modifier.stageFocus(stage)`: a área onde o efeito se centraliza.
- `Modifier.stageClear(stage, bordas…)`: área com texto, de onde a areia sai, estendida até as bordas pedidas.
- `rememberStageIsland()` + `Modifier.stageIsland(island)`: algo pousado na areia que muda de largura.
- `Modifier.stageSheet(stage, folga) { … }`: a gaveta que passa pela frente do palco, para o desenho subir com ela. `PlateSheet` já usa.
- `Modifier.stageTouch()`: o dedo empurra a areia, sem tomar o gesto.
- São seis áreas limpas no máximo, e a casca já usa duas (nome e atalhos).
- O primeiro atalho do alto é o efeito: o botão mostra o desenho do que está em cena e muda com ele. Abre a folha dos 12, com a chave
  "Automático" em cima. Tocar em um trava aquele efeito na área, e a folha fica aberta para comparar: metade do palco segue à vista.
- Os 12 desenhos (`EffectGlyph`, em `:app`) saem da conta de cada efeito, em traço ou em grão, e não de ícones prontos.
- Quem define o efeito em repouso de cada área é `StageDirection`, em `Shell.kt`. Em Criar e Músicas a música troca a cena
  (`EffectDirector`).

## Bordas de lista

Toda lista que rola some aos poucos na beirada em que continua (`plateScroll`, `softEdges`; de lado, `sideEdges`). O conteúdo fica
transparente, e não coberto pela cor da placa: o metal atrás tem outro tom. Perto do fim a faixa se estreita, para não apagar a última
linha.

## Movimento

Molas: `spring(dampingRatio = 0.72..0.85, stiffness = 400..700)`. Conteúdo que troca entra em 160 a 200 ms e sai em 90 a
160 ms, sempre com um deslize curto na direção do gesto. Com "Reduzir efeitos" (`Ressoa.reduced`), só esmaecer.

Toque confirma com vibração curta (`HapticFeedbackType`), inclusive no passo de cada `Fader`.

## Acessibilidade

- Tudo o que é desenhado em `Canvas` tem `contentDescription`, papel e ações em `semantics`.
- Controle contínuo tem `progressBarRangeInfo` e `setProgress`.
- Cor nunca é a única pista: nota tem nome, marcado tem traço embaixo, erro tem texto.
- Setas, espaço e Enter do teclado físico funcionam na ação principal.

## Como conferir uma tela sem emulador

No módulo da área, em `src/test/kotlin`, use a regra `Shots` (módulo `:shots`). Ela abre a tela em pé, deitada, em tablet, clara,
escura, em inglês e com letra a 200%, e guarda um PNG de cada em `src/test/capturas`:

    tools/g.sh :feature:frequency:testDebugUnitTest -Pcapturas=gravar --console=plain -q   # grava
    tools/g.sh :feature:frequency:testDebugUnitTest --console=plain -q                     # compara

Abra cada PNG e julgue. O palco não aparece nessas capturas (ele precisa da placa de vídeo): ali fica só a placa lisa.

## Telas

### Frequência, aba Brincadeiras
- Faixa com as 103, por prateleira, e a primeira casa "Todas", que abre a gaveta com títulos. Tocar em uma não fecha a gaveta: dá para
  ouvir várias antes de escolher. O segundo toque na mesma para o som.
- O desenho é o som em grãos: tempo para a direita, altura para cima, enquadrado na altura do próprio som. O botão de tocar ganha a mesma
  volta: a borda sai onde o som é forte.
- Com uma brincadeira no lugar das ondas, a linha da nota troca "Virar nota" por "Voltar à onda", a estrela some e nenhuma onda aparece
  escolhida nas outras abas.

### Notas

Um instrumento. O palco fica em cima e a superfície de tocar embaixo; em Grade e Teremim a superfície **é** o palco.

- Linha do timbre, pousada na areia: a forma do timbre, o nome dele em letra grande e, à direita, gravar. Tocar no nome abre a
  gaveta de timbres.
- Abas: Teclado, Grade, Teremim, Bateria.
- Faixa: no Teclado e na Grade, quatro acordes para continuar, cada um com sua cor, e "Completar"; na Grade, a escala fica em uma
  linha embaixo dela; no Teremim, a escala em que ele encaixa; na Bateria, os kits.
- **Teclado:** `Piano` com umas dez teclas brancas em pé e uma régua fina de 88 teclas em cima, que se arrasta para trocar de
  região. Escorregar entre teclas liga as notas. Mais embaixo na tecla, mais forte. As próximas notas que combinam acendem com
  um ponto na base da tecla.
- **Grade:** células riscadas na placa, por cima do efeito, em fileiras de quartas; a tônica tem o risco mais fundo. Só notas da
  escala. Cada célula acende na cor da nota sob o dedo.
- **Teremim:** o palco inteiro. Para os lados muda a nota, para cima e para baixo muda o brilho do timbre, e a pressão da
  caneta muda o volume. As notas da escala são riscos verticais finos; o som encaixa nelas com folga ajustável.
- **Bateria:** doze peças em 4 x 3, cada uma com o desenho da peça visto de cima; o toque sacode a areia.
- **Deitado e no tablet:** o Teclado toma a largura toda, e a Bateria fica no lugar do palco. O ponto da nota sugerida mora no canto
  da célula ou na base da tecla, nunca em cima do nome. Nome de peça encolhe ou passa para duas linhas, e não é cortado.
- **Gravar:** o disco vira gravação; ao parar, a fita mostra o que foi tocado, com "Acertar o tempo", "Metade", "Dobro" e
  "Mandar para Criar". O número do andamento abre uma gaveta com a mesma fita e o resto dos acertos: bater no ritmo, mais e menos,
  3/4 ou 4/4 e onde o compasso começa. Descartar, e gravar por cima, deixam "Desfazer" por oito segundos no lugar da faixa.
- **Fábrica de timbres:** tela própria. Em cima, a onda resultante desenhada como na prancheta; embaixo, abas Harmônicos,
  Envelope, Filtro, Movimento e Efeitos. Os 32 harmônicos são trilhos verticais que se riscam com um dedo só. Lados do disco:
  "Inventar" e "Variar"; Variar troca os trilhos por quatro formas, uma para cada parente, que soam ao toque.

### Criar

Uma mesa com uma música sempre pronta para tocar. Na primeira vez, o app já compôs uma.

- Título pousado na areia e, à direita, a estrela de "gostei" e compartilhar. Embaixo do título, a `Ribbon` com as seções.
- Abas: Compor, Camadas, Minhas músicas.
- **Compor:** a faixa mostra os estilos, e o desenho de cada um é a própria levada de bateria dele em pontos (bumbo embaixo,
  caixa no meio, prato em cima). No miolo, clima em linha, duração em `Fader` e "4 notas", que abre o `Piano` para escolher as
  notas ou digitar as frequências. À esquerda do disco, "Compor"; à direita, "Parecidas".
- **Camadas:** uma linha por papel (melodia, acordes, baixo, bateria, enfeites), com cadeado, volume e o desenho das notas da
  camada. "Refazer" muda só o que está destravado.
- **Minhas músicas:** lista gravada na placa, com contorno, nome, estilo e data. Tocar, renomear, duplicar, editar, compartilhar e
  apagar, com desfazer.
- **Fábrica de timbres:** tela própria. No alto, o nome do timbre e um ciclo da onda, grande, desenhado com o som. No meio, cinco abas:
  Harmônicos (32 colunas de grãos que se desenham com o dedo), Envelope e Filtro (curvas que se puxam pelos pontos), Movimento e
  Efeitos. Embaixo, o piano, o disco com a forma do timbre, Inventar, Variar, Desfazer e Meus. Variar troca as barras por quatro
  parentes, cada um com a sua forma. Em uma tira, ficam as abas, o painel e o disco entre as quatro teclas só com desenho; a onda e o
  piano entram conforme sobra altura.
- **Editor:** tela própria, deitada ou em pé. Piano roll com blocos na cor da nota, altura do bloco igual à da tecla da esquerda;
  bateria em passos, uma linha com desenho por peça. Pinça para aproximar, até 8 faixas, andamento, tom, suingue, volumes, desfazer e
  refazer. Os avisos ficam em uma faixa no pé da placa, sem cobrir as ferramentas. Há sempre pelo menos seis linhas de nota à vista: em
  uma tira, a fita e as faixas saem, e as ferramentas viram uma linha só.

### Músicas

- Abas roláveis: Clássicos, Natal, Brasil, Mundo, Eletrônica, Do meu celular, Toques.
- Linha da lista (60 dp): número em letra estreita, título, compositor e ano, o `Contour` do tema na cor das notas e a estrela.
  Sem capa e sem cartão: o contorno é a capa. Título comprido se estreita antes de quebrar (`SnugText`).
  O sulco entre as linhas fica em cima de cada uma, para se encontrar entre colunas.
- A aba Favoritas só existe quando há favoritas.
- Tocar uma linha abre o palco: a lista desce e a tela vira o tocador, com o título pousado na areia.
- **Tocador:** título, compositor e ano, `Ribbon`, abas (Roupagem, Variar, Camadas, Andamento, Junto, Ficha), faixa da aba, disco com
  anterior e próxima. Andamento tem velocidade, tom e trecho repetido (marcado na própria fita). Junto troca a faixa pelo
  `Piano`, com as teclas acendendo um pouco antes. À direita de quem compôs ficam Compartilhar e a lista, em qualquer aba; com letra
  grande ou em uma tira, Compartilhar sobe para o lado do título.
- **Eletrônica:** as abas ganham "Ao vivo", com grave, agudo e filtro em `Fader`, repetir 1, 2 ou 4 compassos e a tecla larga
  "Soltar o drop", que se arma na subida.
- **Do meu celular:** arquivos abertos pelo seletor do Android; no lugar do contorno, o desenho do volume da faixa. O tocador de
  arquivo troca as abas pelos controles ao vivo e a tecla do Treme-caixa.
- **Tela bloqueada:** a capa é uma placa com a areia parada, na figura e na cor da nota do som.
- Tocador pequeno acima das áreas quando a música segue tocando e o usuário está em outra tela.

### Brincar

Para uma criança que ainda não lê. Tela cheia, até as bordas, sem palavra nenhuma. Nove figuras em arco no alto trocam de cenário (seis,
por fora) ou de jogo (três, por dentro); o resto é palco. Cada dedo faz um som e uma forma. Sai segurando os dois cantos de cima por 2
segundos: um anel enche em cada canto enquanto segura. Quem lê é o adulto, e só antes de entrar pela primeira vez: uma gaveta diz como se
sai, até ele tocar em "Começar".

- As figuras são de areia, como na placa. Na placa escura a areia é clara: o olho dos bichos é branco de areia com a pupila vazia. Na
  clara, a pupila é a areia escura. Pupila acesa assusta.
- O volume de um toque é parecido em todas as cenas, medido pelo ouvido (LUFS), e não pelo pico.

### Caixinha

Tela própria, com o nome da caixinha no alto e cinco abas: Ponto (varredura com a curva de tremor desenhada como relevo de areia),
Treme-caixa, Proteção (a curva do volume por cima do relevo), Sincronia (clarão e palma, com um `Fader`, e o teste só de ouvido) e
Salvas. O aviso de proteção aparece na cor `warning`, com texto. Em uma tira saem o relevo e o desenho; medindo, "É aqui!" fica ao
lado do disco.

### Ajustes

Lista gravada na placa: tema (três placas pequenas, uma de cada material), reduzir efeitos, vibrar com o grave, teto de volume do
Brincar, caixinhas, créditos e versão.
