# Decisões

Cada item diz o que foi escolhido, por quê e o que se perde com isso.

## D01. Código em inglês, textos em português
Nomes de classes e funções em inglês, como as bibliotecas do Android; comentários, documentação e commits em português.
Evita misturar dois idiomas na mesma linha de código. Perde-se a leitura direta para quem não lê inglês.

## D02. Identificador `io.github.danielfreitasdev.ressoa`
O identificador precisa ser único e de um endereço que o autor controla. `br.com.ressoa` sugeriria um domínio que não existe.

## D03. Injeção de dependência manual
Um objeto `AppContainer` monta as peças e as entrega pelos construtores. São poucas dependências, então uma biblioteca
só acrescentaria tempo de build e de abertura do app.

## D04. Efeitos testáveis no computador
Os efeitos não importam nada do Android. Adaptadores finos os ligam ao AGSL e ao OpenGL ES do celular e, no PC, ao Skia
e ao OpenGL ES da NVIDIA. Assim dá para revisar sequências de quadros sem disputar o emulador.

## D05. AGSL para o que é 2D, OpenGL ES para partículas e 3D
AGSL é a linguagem de shader do Android (programa que calcula a cor de cada ponto da tela). Ela não guarda estado entre
quadros, e os 30 mil grãos da Placa precisam lembrar onde estavam. Esses casos usam OpenGL ES 3.

## D06. Saída de som virtual nos testes
Os testes gravam de uma saída virtual do PipeWire (`ressoa_teste`), que passa pelo mesmo caminho da saída real.
Evita tocar tons graves nas caixas do computador durante a madrugada.

## D07. Areia em compute shader do OpenGL ES 3.1
Os grãos são movidos na placa de vídeo, com a posição guardada entre quadros. O AGSL não guarda estado, e mover 60 mil grãos
no processador ocuparia o tempo da interface. O app passa a exigir OpenGL ES 3.1, que todo celular com Android 13 tem.

## D08. Ordem dos modos da placa cresce com a frequência
Uma placa real tem uma lista de frequências próprias muito irregular. O app usa os modos da fórmula de Chladni em ordem de
energia, com 60 Hz perto do quinto, para o desenho ficar mais fino à medida que o som sobe e nunca pular para trás.

## D09. Uma superfície só atrás do app inteiro
O palco é uma superfície própria (`SurfaceView`) atrás da interface, com thread separada. Um botão que se move não atrasa a
areia, e a areia pesada não trava um botão. Os efeitos em AGSL são desenhados por cima dela pela própria interface.

## D10. Compilar contra o Android 37.1
O Compose 1.13 exige a revisão 37.1 do SDK. `targetSdk` continua 37, então o comportamento do app é o pedido.

## D11. Room 3
A Room 3.0 é a linha estável atual e trocou o pacote para `androidx.room3`. Começar nela evita uma migração logo adiante.

## D12. Estrutura de testes própria no motor
Os testes do C++ usam um cabeçalho pequeno em vez de uma biblioteca: cada caso roda em um processo separado, vários ao mesmo
tempo. Um travamento derruba só o próprio caso, e o verificador de tempo real aponta qual foi.

## D13. Ícone com um modo puro
A figura de 60 Hz, vista pequena e dentro da máscara redonda, parecia só um círculo. O ícone usa o modo 3,2 da mesma fórmula,
que continua reconhecível em 48 pixels.

## D14. Gravações da Universidade de Iowa
VCSL e VSCO 2 têm várias fontes em 16 bits ou 44,1 kHz. Onde a coleção da Universidade de Iowa oferece 24 bits e 96 kHz, ela
foi preferida. A licença permite qualquer uso, sem restrição.

## D15. Volume das amostras igualado antes do app
Cada gravação entra em −18 LUFS (medida do volume percebido). A força do toque muda o volume pelo motor, e as camadas de
intensidade mudam só o brilho. Assim nenhuma nota salta de volume quando a gravação troca.

## D16. Frequência como instrumento de peças fixas
Ondas, mistura, movimento e brincadeiras são abas de uma mesma faixa, e os ajustes aparecem ao lado do botão de tocar. Nenhum
painel cobre a placa. Perde-se espaço para textos longos, que a tela não tem.

## D17. Reconhecer a caixinha pelo nome
O Android só entrega o endereço Bluetooth com mais uma permissão. O nome mostrado já basta para achar o grave mínimo anunciado,
e o medidor de tremor completa o que a lista não sabe. Fontes em `docs/fontes/caixinhas.json`.

## D18. Um som de cada vez
Frequência, músicas, arquivos do celular e notas ao vivo passam pelo mesmo ponto (`SoundHub`), que cuida de foco de áudio,
saída, proteção e segundo plano. Quando uma área começa a tocar, a outra para. Perde-se misturar um tom com uma música.

## D19. Efeitos de som na mesa, e não em cada instrumento
Sala, eco e coro são da faixa. Só as peças de uma bateria têm envio próprio, porque a caixa pede sala e o bumbo não. Trocar o
timbre de uma faixa não muda o espaço em que ela soa.

## D20. Instrumentos do app ficam na memória
Depois de aberto, um timbre do app não é liberado enquanto couber no limite de 192 MB. Trocar de música é imediato, e o motor
nunca precisa esperar um arquivo.

## D21. Gravações de volume igual, com limite para o estalo da baqueta
No glockenspiel e no xilofone o clique da baqueta passava 20 dB do som da nota e puxava o limitador. O preparo das amostras
baixa só esse clique, até a crista (distância entre o pico e o volume médio) ficar em 16,5 dB.

## D22. Caixinha de música por síntese
As gravações livres encontradas pedem cadastro, e o pedido proíbe cadastro em nome do usuário. O timbre é um modelo dos dentes
de metal da caixinha, com os modos de vibração de uma lâmina presa em uma ponta.

## D23. Desenho da melodia no lugar da capa
Cada música do catálogo guarda o contorno dos primeiros oito compassos, escrito por um só programa
(`tools/musicas/contorno.py`). A lista mostra a melodia de verdade, e nenhuma imagem precisa ser criada ou licenciada. Um teste
acusa contorno velho.

## D24. Widget sem Glance
O Glance traria o WorkManager e quatro permissões que o app não usa. O widget tem um botão e um nome, e `RemoteViews`, a peça
básica do Android, resolve.

## D25. Arquivos do celular com o volume igualado
O app mede cada arquivo uma vez, guarda o resultado e toca todos perto de −14 LUFS, sem subir mais de 6 dB nem passar do pico.
Quem alterna entre as músicas do app e as do celular não leva susto.

## D26. Treme-caixa nos arquivos do celular
Uma música pronta não pode ter o baixo mudado de oitava. O app reforça em 8 dB a faixa estreita em volta do ponto da caixinha.

## D27. Ajustes que ficam entre as músicas
Roupagem, velocidade e tom valem para a próxima música, como em uma vitrola. Camadas caladas e trecho repetido, não: dependem
de cada música.

## D28. Letras que se estreitam
Títulos compridos e abas usam cortes mais estreitos da mesma fonte antes de quebrar ou rolar. É a mesma ideia do número de Hz,
que muda de largura com a frequência.

## D29. Fontes das partituras
Só entram as notas de obras em domínio público, com arranjo próprio. Os arquivos baixados ficam fora do repositório, porque
algumas edições têm licença restrita. Fonte e licença de cada uma estão em `docs/CREDITOS.md`.

## D30. Matriz de capturas
A abertura de cada tela é fotografada em claro, escuro, em pé, deitado, tablet, inglês e letra de 200 %. Os outros estados, em
claro, escuro, deitado e letra de 200 %. Mais que isso dobraria o tempo sem mostrar defeito novo.

## D31. Um tocador por área, um motor só
Músicas e Criar têm cada uma a sua música aberta, mas o motor toca uma de cada vez. A que sai guarda ponto, velocidade, tom e
trecho, e volta como estava. Dois motores gastariam o dobro de processador e misturariam dois sons que ninguém pediu juntos.

## D32. Lugar das telas aberto antes de fazê-las
Módulos, rotas e estados das próximas telas entraram vazios na `main`. Assim cada tela é feita em paralelo, em seu módulo, sem
duas pessoas mexerem nas mesmas linhas.

## D33. Custo do som medido em notas de seno
O teste de custo das baterias compara o tempo delas com o de 16 senos do próprio motor, calculados no mesmo instante. Medir em
porcentagem do processador reprovava ou aprovava conforme a carga da máquina. O limite equivale ao antigo.

## D34. As 112 músicas aprovadas entram, não só 100
O pedido permite incluir as reservas quando as 100 estiverem prontas. Três das 100 (010, 076 e 085) ficaram no começo sem fonte
confiável, e uma segunda busca achou duas fontes para cada uma. Entram as 100 do Anexo A e doze reservas aprovadas.

## D35. Volume de cada música guardado à parte
As músicas saem em −16 LUFS por um ganho medido para cada uma nas seis roupagens (`songs/volumes.json`), aplicado depois do
compressor. Um nivelador ao vivo daria trabalho ao aparelho e mudaria o volume dentro da música. O que nasce no app usa uma
estimativa pela tabela dos timbres, com erro perto de 1 dB.

## D36. Mistura automática pelo papel de cada faixa
Os arranjos foram escritos sem ninguém ouvir. Em vez de confiar nos volumes do script, a mistura põe cada papel a uma distância
da melodia, conforme o tipo de música (tema com acompanhamento, pista, treme-caixa). A mesma conta serve ao catálogo, às
roupagens, ao compositor, às variações de ritmo e à troca de instrumento no editor.

## D37. Estúdio no computador
O módulo `:studio` toca as músicas pelo mesmo motor do celular e mede volume, andamento, grave e distância da melodia. Fica
fora do app: serve para fazer e conferir, não para usar.

## D38. A Caixinha acha o ponto mesmo acima do limite do sensor
Sem permissão especial, o acelerômetro entrega até 200 leituras por segundo, e um tremor acima de 100 Hz aparece dobrado para
baixo. Como a varredura é do próprio app, a conta sabe em que frequência procurar e desfaz a dobra. O relevo mostra a velocidade
do tremor (aceleração dividida por 2πf), porque a aceleração sozinha favoreceria sempre o agudo.

## D39. No editor, a cópia nasce na primeira mudança
Uma música do catálogo abre inteira, com todas as faixas. Só quando a pessoa muda algo nasce a cópia, com as faixas parecidas
unidas em 8, e um aviso explica. Abrir para olhar não enche "Minhas músicas" de cópias.

## D40. Calar uma faixa no editor não muda a música
Ouvir só uma faixa ou calar outra serve para trabalhar. O volume da faixa é que faz parte da música.

## D41. O teto de volume de Brincar mora no limitador
Um ganho menor não segura dez dedos juntos: a soma encosta no máximo do mesmo jeito. No modo infantil o próprio limitador do motor
passa a parar no teto escolhido, então nenhum acúmulo de notas passa dele.

## D42. De Brincar se sai pelos dois cantos de cima
Embaixo ficam as mãos e o gesto do Android. O gesto de voltar não sai: só mostra os cantos que é preciso segurar. Quem usa leitor de
tela tem um botão de sair, porque dois cantos ao mesmo tempo não funcionam com ele.

## D43. Cada música composta guarda o pedido que a gerou
Refazer uma camada e pedir parecidas exigem estilo, humor, tom, notas dadas e semente. O pedido fica ao lado da música no banco. Música
sem pedido (importada, gravada ou muito editada) toca e se edita, mas não oferece essas duas teclas.

## D44. "Gostei" também salva
Marcar que gostou de uma composição e perdê-la ao pedir outra seria uma surpresa ruim.
O mesmo vale para mexer: uma nota ou um volume mudado põe a música em "Minhas músicas". Só o que o app escreveu e ninguém tocou é
rascunho, e só rascunho se descarta.

## D45. "Virar nota" guarda o som como ele é
O som da Frequência vira um timbre guardado, com nome, e a área Notas abre com ele escolhido (D74). Na Fábrica, ele só vira barras quando a
pessoa pede, com o aviso de que pode mudar um pouco: onda desenhada, várias ondas somadas e movimento não cabem inteiros em 32 harmônicos.
"Variar" também precisa das barras, e avisa antes.

## D46. Toque de celular é partitura
Os 40 toques são guardados como notas e viram som na hora de salvar no celular, pelo mesmo motor. O arquivo que repete é gravado depois
de uma volta de aquecimento, e o começo recebe a cauda do fim em 20 ms: a emenda não se ouve. A melodia mora entre 500 Hz e 4 kHz, onde
o alto-falante do celular fala.

## D47. Uma brincadeira por vez, no lugar das ondas
As brincadeiras têm até 8 camadas já afinadas entre si; somadas às 4 ondas da pessoa, virariam ruído e disputariam o volume. Escolher uma
guarda as ondas como estão, e "Voltar à onda" as devolve. Mexer em qualquer onda ou movimento também volta. A roda leva a brincadeira
até uma oitava para cada lado: mais que isso, o bicho vira outro. O desenho de cada uma é o retrato do próprio som, e não um ícone.

## D48. O efeito lê a partitura, e o arquivo do celular é escutado
Nas músicas do app o palco recebe a partitura inteira, com o que ainda vai chegar: por isso as notas podem viajar até a linha do agora e o
bumbo cai no quadro certo. Um arquivo do celular não tem partitura. Dele saem as notas mais fortes do espectro (até 8), o bumbo e o prato,
o bastante para os 12 efeitos reagirem. Não é transcrição, e o app não promete isso.

## D49. Batida se acha no volume do grave, e não no espectro
A janela do espectro tem 85 ms e borra o ataque. O detector segue o volume da faixa de 70 a 150 Hz, com um quarto da faixa de 150 a 400 Hz,
e compara com o que a música vinha fazendo. Em 40 misturas sorteadas achou 98,9% dos bumbos, com 2,7% de sobras; com voz por cima, 92,9% e
10,8%.

## D50. O palco e a vibração leem a música antes do acerto para caixa pequena
No alto-falante do celular, o grave que ele não toca vira harmônicos. Medindo depois disso, o bumbo sumia do desenho e da vibração
justamente em quem ouve pelo celular. A cópia para o visual sai antes desse acerto, com o mesmo atraso e o mesmo limite de volume.

## D51. A vibração só manda o que mudou
O celular recebe uma batida por bumbo ou um tremor longo que segue o baixo, e nada enquanto a nota não muda. A força é medida contra o
grave da própria música, para uma faixa baixa também chegar à mão. Ela para enquanto a Caixinha mede: o acelerômetro sentiria o celular.

## D52. Cada música tem um roteiro de cenas
No automático, a seção diz que tipo de efeito cabe (calmo na introdução e na pausa, crescente na subida, forte no drop) e o nome da música
escolhe qual. Assim a mesma música é sempre igual, e duas músicas não são. No drop a troca é um corte na hora exata; nas outras, o efeito
novo começa a chegar 1,2 s antes. A última cena é sempre a Constelação, que fecha com o retrato da melodia.

## D53. Travar o efeito vale por área
Quem gosta do Osciloscópio nas ondas pode querer o Rio de notas nas músicas. Por isso a trava é guardada em cada área. Na Frequência, o
automático segue a família da brincadeira: grave treme no Alto-falante, natureza vai para a Água, bicho desenha a onda.

## D54. O pedido de som não é devolvido durante uma ligação
Quando o telefone toca, o Android avisa que a perda é passageira e devolve a vez no fim. Se o app desistisse do pedido, a música nunca
voltaria sozinha.

## D55. As versões eletrônicas citam a melodia sem retoque
Seis regras do conferente de músicas julgam a composição (motivo, frases, contraste, tempos fortes, saltos e ponto alto) e não valem para
uma melodia que já existe. No lugar delas entraram dois testes: o tema tem as notas da música de origem, e o acorde novo combina com ele
quase tanto quanto o original.

## D56. La Cumparsita fica
Está no pedido e é livre pela autoria registrada: Matos Rodríguez morreu em 1948. Roberto Firpo, morto em 1969, dizia ter composto parte
dela. A ressalva aparece em `docs/MUSICAS.md`.

## D57. O APK só tem 64 bits e dois idiomas
O motor é compilado para arm64 e x86_64. Sem esse corte, as bibliotecas de terceiros fariam o APK se oferecer a celulares de 32 bits, onde
ele fecharia ao abrir. O mesmo corte vale para os textos: ficam português e inglês.

## D58. A língua do app é a dos textos na tela
Nomes de timbre, estilo e efeito vêm em par, português e inglês. Quem decide qual mostrar é um texto do próprio app, e não a lista de
línguas do celular: num aparelho em francês e inglês, o Android escolhe os textos em inglês, e os nomes seguem juntos.

## D59. A chave que assina mora fora do projeto
O Gradle lê o endereço e a senha de um arquivo na pasta de configuração do usuário ou da variável `RESSOA_ASSINATURA`. Sem ela o projeto
compila do mesmo jeito, só que a versão final sai sem assinatura.

## D60. No Teclado, escorregar depende do timbre
Em um som que dura (violino, sintetizador), a nota desliza até a tecla seguinte. Em um que some logo (piano, harpa), cada tecla ataca de
novo: sem ataque, a segunda nota mal se ouviria. Os instrumentos gravados só deslizam até quatro semitons, porque mais longe perdem o corpo.

## D61. O Teremim tem o próprio timbre e um canal por dedo
O timbre do Teclado costuma ser o piano, que some logo, e no teremim a nota precisa durar. O volume e o brilho são do canal do motor, e não
da nota: com cinco canais, cada dedo e a caneta mudam só o próprio som. O brilho abre o filtro e soma harmônicos, porque abrir o filtro de
um som quase puro não muda nada.

## D62. Em tela deitada, Notas troca o palco por espaço para os dedos
O Teclado ocupa a largura toda e a Bateria vai para o lugar do palco. Dez dedos não cabem em meia tela, e ali tocar vale mais que olhar. Em
pé, os dois continuam com o palco em cima.

## D63. Na gaveta de timbres, o primeiro toque deixa ouvir
O segundo toque, ou "Usar", escolhe. Assim dá para provar vários sem perder o de agora. O desenho de cada um é um ciclo do próprio som, que
cresce e some no tempo em que ele cresce e some, medido no motor.

## D64. Em Notas, o efeito automático segue o jeito de tocar
Teclado chama as Cordas (os harmônicos da nota), Grade chama o Lissajous (o intervalo entre as notas), Teremim chama o Osciloscópio (a onda
que o dedo muda) e Bateria chama as Formas (o golpe que nasce e se dissolve).

## D65. Música que não abre só é pulada se ninguém a escolheu
Quando a fila chega nela sozinha, ou por "próxima" e "anterior", o tocador passa adiante e avisa. A que a pessoa tocou na lista fica na
tela com o motivo: pular daria a impressão de que o toque foi em outra.

## D66. O widget não apaga o que estava sendo montado
Tocar a favorita pelo widget ou pelo botão rápido guarda a mistura que estava na tela. Ela volta quando a favorita para sem ser mexida, e
também pode ser pedida de volta na própria tela.

## D67. O app grava o próprio MP4
O gravador do Android (`MediaMuxer`) não escreve nome, autor nem capa, e não deixa dizer quanto silêncio o codificador pôs no começo. O
nosso (`Mp4Writer`) escreve, conta o tempo em amostras de som e põe o índice na frente, para o vídeo tocar na conversa antes de baixar
inteiro.

## D68. O vídeo sai em H.264, com 30 segundos por padrão
H.264 abre em qualquer celular e em qualquer conversa; HEVC, não. Uma música de dois minutos passava de 300 MB, que nenhuma conversa aceita.
O padrão é o trecho mais conhecido, a 16 Mb/s, e "inteiro" continua a um toque.

## D69. Uma tabela diz o trecho famoso de 24 músicas
Para a maioria, a parte mais cheia (o drop ou o tema) é a que todos conhecem. Em 24, como a Quinta Sinfonia e a Tocata e Fuga, não é, e
`Famous.kt` diz qual é. O corte começa na primeira nota da frase, e não no compasso: em Parabéns, faltavam as duas primeiras.

## D70. Preparar arquivo é um serviço do próprio app, sem WorkManager
O pedido nasce de um toque e a pessoa espera por ele: não há o que agendar. O WorkManager traria quatro permissões que o app não usa.

## D71. A licença de avisar só é pedida quando faz falta
Sem ela o Android esconde o andamento do preparo. O app a oferece no primeiro vídeo ou WAV, com uma tecla "Avisar", e quem recusa recebe o
arquivo do mesmo jeito. A música tocando não precisa dela.

## D72. O app se oferece para abrir arquivos de tipo desconhecido
WhatsApp e Drive entregam um `.ressoa` como "arquivo qualquer", sem o nome. O app aparece na lista para esse tipo, confere o conteúdo e
recusa com um aviso o que não for dele. A leitura tem tetos (5 MB, 30 minutos, 16 faixas, 100 mil notas) e conta os valores antes de montar
a árvore, para um arquivo malfeito não esgotar a memória.

## D73. Os toques têm o próprio tocador
Provar um toque na aba Toques não troca a música que estava aberta: ela para, e ao voltar está no mesmo ponto. O arquivo do toque é WAV de
16 bits, que repete sem o silêncio que o AAC põe nas pontas.

## D74. "Virar nota" termina em Notas, pronta para tocar
Antes a Fábrica se abria com o som novo. Quem toca no botão quer tocar aquele som, e não ajustá-lo: a Fábrica continua a um toque, na gaveta
de timbres. O botão está sempre à mão em Frequência, inclusive com uma brincadeira ou uma mistura tocando.

## D75. Uma brincadeira vira nota como gravação do próprio motor
Um latido ou um laser junta camadas, batidas e sorteios que não cabem em um timbre de síntese. O app grava nove segundos dela com o motor,
acha dois instantes parecidos para o laço e toca essa gravação mais grave ou mais aguda, como um instrumento gravado. O que se guarda é só
o nome da brincadeira e a frequência: a gravação é refeita ao abrir. A tecla que a toca como ela é fica no meio do teclado.

## D76. Onde uma gravação só serve a todas as forças, o toque leve escurece mais
Sanfona, celesta, cravo, kalimba e ukulele livres só existem gravados com uma intensidade, e algumas regiões de outros instrumentos também.
Nelas o filtro do toque leve fecha 1,75 vez mais oitavas do que onde há outra gravação: sem isso, tocar de leve seria só baixar o volume.
Nas notas graves de som escuro, como as da flauta, isso não bastava, porque o filtro parava acima de tudo o que elas têm: ali ele desce até
perto do terceiro harmônico da nota. No cravo de verdade a força não muda o som, mas quem toca na tela espera resposta. Procurei mais
camadas em VCSL, FreePats, Musical Artifacts e coleções do SFZ e não achei com licença livre e sem cadastro.

## D77. Uma faixa calada some de todos os efeitos
Os efeitos leem as vozes que soam no motor. Calar uma faixa deixava as notas dela acesas até a cauda acabar, e cada efeito teria de saber
disso. Quem lê o motor (`SoundProbe`) já entrega a lista sem as faixas caladas.

## D78. A saída de som muda de modo na troca de música
Trocar entre pouca latência e economia fecha e abre a saída, com um corte curto. Tocando músicas, a troca espera o começo da próxima ou, em
"Só esta", a volta ao começo da mesma. Um tom contínuo da Frequência não tem próxima: com o app fora da tela por alguns segundos, ele
abaixa, troca de saída e volta.

## D79. Mesa ao vivo só onde ela muda alguma coisa
Filtro de DJ, grave, agudo e pular para o drop aparecem nas faixas eletrônicas e nos arquivos do celular. Nas outras músicas eles não
estavam no pedido e tomavam o lugar de "Tocar junto".

## D80. A versão de testes tem outro nome de pacote
`io.github.danielfreitasdev.ressoa.teste` se instala ao lado da versão final. Assim ela faz o papel de "outro app tocando" nas provas, e
quem desenvolve não perde as próprias músicas ao trocar de versão.

## D81. O retrato da Constelação é um formato de Compartilhar
No fim da música sobra o desenho completo, que é sempre o mesmo para a mesma melodia. Ele se salva pela folha Compartilhar, ao lado de áudio
e vídeo, no tamanho da tela, escuro ou claro, e abre a tela do Android que troca o papel de parede. Assim qualquer música tem o retrato,
mesmo a de quem nunca abriu esse efeito.

## D82. No automático, o retrato espera o último drop acabar
A Constelação fecha a música com o retrato da melodia. Ela entrava em qualquer virada do fim e, em 32 das 50 eletrônicas, tirava do último
drop a cena mais forte. Agora entra na primeira virada depois do último ápice. Uma música sem bumbo não tem drop de pista: o ápice dela
recebe uma cena que cresce devagar, sem corte seco.

## D83. Camada é o que soa em mais de um quarto do trecho
O pedido manda entrar ou sair uma camada a cada 8 compassos. O teste contava uma batida de prato, e 46 das 50 faixas passavam com trechos
parados. Agora só conta a faixa, ou a peça de bateria, que soa em mais de um quarto dos compassos do trecho.

## D84. O timbre da pessoa é medido na hora da troca
Os timbres do app têm uma tabela de volume feita no computador. Um timbre que nasceu no celular não está nela: ao ser provado ou escolhido,
o app o toca sem som por uns dezesseis segundos de áudio, bem mais rápido que o relógio, e a troca de timbre não muda o volume da faixa.

## D85. O volume estimado conta os filtros da mesa
O app mistura o que compõe sem tocar nada: estima o volume de cada faixa por uma tabela medida no computador. A conta ignorava os cortes de
grave e de agudo, e os baixos de pista, que vivem atrás de um corte, pareciam até 7 dB mais altos do que soam e saíam fracos. Agora a tabela
também guarda como a energia de cada timbre se reparte pelas frequências, e a estimativa desconta o que o corte tira. Em 76 faixas de dez
composições, o desvio caiu de 1,55 para 0,94 dB e o pior baixo, de 7,0 para 2,6 dB. As 50 eletrônicas prontas não usam essa conta: o volume
delas foi acertado com o motor, faixa a faixa.

## D86. Os efeitos são conferidos em duas marcas de placa
O computador desenha com uma placa da NVIDIA, que perdoa contas sem resultado definido pela norma, e o celular tem uma da Qualcomm. Um
compilador de referência lê os 49 programas de vídeo em cada teste, e os 12 efeitos também foram desenhados na placa da AMD do próprio
computador, quadro a quadro ao lado dos da NVIDIA. Os grupos de cálculo têm 128 pontos, o mínimo que a norma garante a qualquer aparelho.

## D87. O bumbo de um arquivo se confirma 50 ms depois
No instante do ataque, uma nota de baixo é igual a um bumbo, e nenhum ajuste do detector servia ao mesmo tempo às eletrônicas e às músicas com
bumbo gravado. O som de um arquivo é calculado pelo menos 80 ms antes de ser ouvido, então o palco usa essa folga: espera 50 ms, vê se o tom
caiu e só então confirma a batida, que ainda aparece na hora certa. A vibração não pode esperar e segue reagindo a todo ataque do grave.

## D88. Em silêncio, cada efeito descansa em uma imagem que é só dele
"Com o som desligado, nada continua dançando" não quer dizer tela vazia: parado, o palco é a primeira coisa que se vê ao abrir o app. A
placa guarda a última figura, com cada grão em um lugar que depende só dele; a água parada mostra os anéis da nota escolhida; Formas deixa a
areia no gabarito da figura; a Aurora mantém os cordões. O desenho fica igual de um quadro para o outro, e o palco para de gastar bateria.

## D89. A cena espera a interface
Na abertura, o palco e a interface disputavam o processador e a placa de vídeo, e o palco desenhava por baixo da tela de abertura, sem que
ninguém visse. Agora ele só pinta a cor da placa até a interface entregar o primeiro quadro, e aí a areia aparece. O motor de som faz o
contrário: começa a se preparar antes da tela, porque ela precisa dele assim que nasce.

## D90. Até 168 MB de gravações abertas
Cada instrumento gravado fica na memória sem compressão, e só o piano inteiro ocupa 122 MB. O limite sai de uma conta sobre as 162
músicas: a que mais usa gravações pede 90 MB, e a pior dupla de música e piano inteiro, a do "Tocar junto", pede 163 MB. Com 168 MB ninguém
perde som, e o resto do app cabe com folga nos 400 MB. Quando falta espaço, sai primeiro a gravação que ninguém usa há mais tempo.

## D91. No GitHub, os testes longos de desenho ficam de fora
As máquinas do GitHub Actions não têm placa de vídeo, e quem desenha ali é o processador, cem vezes mais devagar. Rodam os testes de conta,
os sombreadores no compilador de referência e um teste que desenha os 12 efeitos. Os dez grupos que desenham músicas inteiras ou medem o
tempo da placa aparecem como pulados, com o motivo escrito. Em um computador com placa de vídeo, nada é pulado.

## D92. As músicas de pista compostas na hora também andam a cada 8 compassos
O pedido manda uma camada entrar ou sair a cada 8 compassos nas 50 eletrônicas. Medidas com a mesma régua, as que o app compõe repetiam as
camadas em 22% das voltas, quase sempre dentro de um drop longo. Agora o segundo drop começa sem a novidade dele, que chega na segunda
volta, e depois o apoio sai e volta; a pausa longa começa mais nua; a parte B ganha o pad. Em 2.610 músicas, de 20 s a 5 min, nenhuma volta
repete a anterior.

## D93. De uma caixinha desconhecida se espera o grave de uma comum
A lista de modelos tem 59 caixinhas, e a do meio alcança 60 Hz. Esse é o limite provisório da proteção para uma que não está na lista, até a
pessoa achar o ponto ou digitar o número da embalagem, e as telas dizem que ainda é um palpite. O Bluetooth clássico apresenta fone e
caixinha do mesmo jeito. O fone, que alcança o grave inteiro, é reconhecido pelo nome ("Buds", "Pods", "Fone") e fica sem limite.
Com a proteção desligada, o grave das músicas também sai inteiro.

## D94. Músicas volta onde parou, e parada
O app guarda a aba, a música, o ponto, a ordem da fila, a roupagem, a velocidade e o tom. A música volta parada, e só quando a área Músicas
aparece, para não pesar na abertura do app. Se o Android já encerrou o app, o botão de tocar da caixinha traz a mesma música do disco e
segue do ponto guardado. Variação, camadas caladas e trecho em repetição não voltam: são um jeito de ouvir daquele momento.

## D95. O pedido original fica fora do repositório
O documento que descreve o app inteiro tem detalhes pessoais. Ele continua na pasta do projeto, fora do Git. O que interessa a quem lê o
código está aqui, em `docs/PLANO.md` e no README, e a lista das músicas, em `docs/MUSICAS.md`.

## D96. A ação de guardar se chama "Salvar"
O app usava "Guardar" em umas telas e "Salvar" em outras. Ficou uma palavra só, a do pedido.

## D97. A percussão das eletrônicas também é sintetizada
O pedido quer bateria, baixo e efeitos por síntese nas 50 eletrônicas, e nove delas ainda usavam atabaque, cuíca e pandeiro gravados. As
peças agora nascem no app (`KitPercussion`), cada uma medida contra a gravada. As baterias gravadas continuam em Compor e nas músicas
acústicas.

## D98. A versão de uma cantiga se escolhe ponto a ponto
Cantiga muda de região para região, e quase nenhuma partitura é igual a outra do começo ao fim. A escolha olha cada ponto em que as edições
divergem e fica com a forma mais comum. Se houver empate, vale a das duas fontes comparadas. Cada escolha está em `docs/MUSICAS.md`.

## D99. A fita de Notas guarda os tempos da mão
Acertar o tempo muda o começo de cada nota, e a pessoa pode voltar atrás. Por isso a fita guarda, em um arquivo só dela, os tempos como
foram tocados e o quanto acertar. Se o Android encerrar o app, ela volta inteira, com o ajuste ainda em aberto.

## D100. Clarão se conta por pedaço da tela
O limite é de 3 clarões fortes por segundo, e a luz média da tela escondia efeito que piscava de um lado só. O `FlashTest` divide a tela em
32 partes e conta um clarão quando um quarto delas clareia junto. Para caber no limite, o rastro do Osciloscópio ganhou peso e as Cordas
fecham mais devagar. Na música mais agitada do catálogo, nenhum efeito passa de 2 por segundo.

## D101. Na Placa, a nota nova chega em onda
Quando todos os grãos saltavam juntos para a figura nova, a sombra deles escurecia a tela clara a cada nota. Agora a nota sai do centro,
onde o som entra em uma placa de verdade, e leva um quarto de segundo até a borda. O grão espera a onda na figura antiga e troca de lugar e
de cor no mesmo instante: dentro da onda já se vê a figura nova, e fora dela a antiga continua inteira.

## D102. A fita da música tem pelo menos 24 riscos
A fita mostra um risco por compasso, e uma gravação de dois compassos virava dois riscos soltos. Com poucos compassos, cada um se divide
pelas batidas. O dedo continua encaixando no começo do compasso.

## D103. No Editor, a batida adiantada pertence ao passo que vem
Quem toca bateria adianta algumas batidas em poucos milésimos. Na grade, elas caíam no fim do passo anterior e viravam um risco quase
invisível. Agora, a batida que cai a menos de um dezesseis avos de tempo antes de uma linha aparece no passo que essa linha abre. O tempo
dela continua o que a mão tocou: só muda o lugar em que o dedo a encontra.

## D104. A prancheta de desenhar toma o lugar do palco
Com "Desenhe sua onda" aberto, qualquer efeito por trás atrapalha o risco. A areia para, o botão de efeito sai, e o palco volta igual quando
a pessoa termina.

## D105. Parada, uma música só fica no palco da tela dela
O motor guarda uma música por vez, e Criar e Músicas têm cada um a sua. Se a pessoa pausa em Músicas e abre Criar, o palco mostra a placa em
repouso: o retrato da outra, acima do nome desta, enganaria. O que está soando aparece em qualquer tela, com o nome na barra de baixo.

## D106. Deitado, a música em pausa vai para a barra do alto
O celular deitado tem 284 dp de altura para uma área, e a barra da música tirava 56 deles: com letra grande, sobravam teclas de 12 dp.
Agora ela divide a linha do alto com os ícones quando as áreas ficam ao lado. O que ainda não couber rola no meio da tela, com o número em
cima e as teclas embaixo parados. O palco passou a aceitar até 6 áreas limpas, porque deitado há uma a mais, a da barra ao lado.

## D107. A primeira versão pública é a 0.9.0
O pedido queria tudo medido antes de publicar. No dia 24/12/2026 o dono pediu para ver o app antes disso. A 0.9.0 sai com o que já foi
testado, dito no README como está, e a 1.0.0 sai quando a seção 12 estiver inteira em `docs/RESULTADOS.md`. As duas têm a mesma assinatura:
uma instala por cima da outra sem apagar nada.

## D108. O histórico público guarda só a última versão das imagens
Cada mudança de tela regravava centenas de capturas, e as versões antigas somavam mais de 200 MB em um clone. Antes da primeira publicação,
o histórico foi reescrito: cada pasta de capturas e as imagens do README entram uma vez, no commit em que chegaram ao que são. Os commits de
código seguem um a um, com data e texto. O pedido original, `PROMPT.md`, também ficou de fora, porque tem dados pessoais.

## D109. A aba mostra o que ficou ligado nela
Uma segunda onda ou um vibrato continuam soando quando a pessoa troca de aba, e voltam quando o app reabre. O número grande dizia 60 Hz, e
nada explicava por que se ouvia outra coisa. Agora um grão por mudança pousa na linha, embaixo do nome da aba, e o leitor de tela diz o que
é ("2 ondas", "Vibrato"). Vale também para as abas do tocador de Músicas e de Criar.

## D110. A gaveta empurra o desenho do palco para cima dela
A gaveta deixa o palco à vista para a pessoa ver cada escolha, mas o desenho ficava no lugar de antes: o cone aparecia cortado ao meio, e o
chão dos Fogos sumia. Agora a área livre acaba onde a gaveta começa, e acompanha a gaveta quadro a quadro. No laboratório, os 12 efeitos
sobem junto sem salto, nos dois temas. Com o celular deitado a gaveta fica do lado direito. Em Notas, onde o palco vai de ponta a ponta, o
desenho passa para a esquerda dela; nas outras áreas o palco já está à esquerda, e nada se mexe.

## D111. A troca de telas é nossa, e a pilha é da Navigation 3
O pedido cita a Navigation 3. A parte dela que desenha a troca, o `NavDisplay`, fechava o app quando um toque caía no quadro em que a troca
anterior terminava. A versão usada, 1.2.2, é a última estável. Ficou o que o app precisa dela: a pilha, o estado guardado de cada tela e o
contrato das entradas. A troca, com a prévia do gesto de voltar, cabe em `Screens`, com a transição do Compose. A 1.3.0, ainda em teste
(alpha07), muda justamente o trecho do defeito: quando ela sair, dá para voltar trocando um arquivo.

## D112. Um efeito que a placa de vídeo recusa dá lugar a outro
Cada marca de placa de vídeo tem o seu compilador, e o app só foi desenhado em duas do computador. Os testes conferem cada programa contra a
norma do OpenGL, mas um driver ainda pode recusar um deles, e isso fechava o app. Agora o motivo vai para o registro do Android, a cena
segue com o primeiro efeito que o aparelho desenha, e a gaveta de efeitos diz qual não funciona ali. Continua falhando alto o que é erro
nosso, como uma conta errada em quem escolhe a cena: esconder isso atrasaria o conserto.

## D113. Com o mouse, um canto só basta para sair de Brincar
O pedido manda segurar dois cantos por dois segundos, para a criança não sair sem querer. No DeX quem segura é o mouse, que é um só, e o
adulto ficava preso. Com ele, um canto por dois segundos vale pelos dois. Para os dedos nada muda.

## D114. "Reduzir efeitos" é câmera lenta
Os Ajustes prometem "Menos movimento e nenhum clarão", e cada efeito cumpria isso do seu jeito, com um freio posto a olho. Medidos, cinco
ainda davam clarões no tema claro, e quatro se mexiam quase como antes. Agora a ideia é uma só para os doze: a matéria anda na metade da
velocidade, e só a música segue no tempo dela. O que clareava de uma vez ganhou um jeito próprio de mudar. A figura da Placa passa devagar
pela chapa, a areia de Lissajous vai de uma curva à outra grão a grão, os anéis antigos da Água se apagam no passo deles, e em Formas nada
cresce no drop. As cores e as figuras continuam as mesmas: quem liga a opção não perde o desenho da música.

## D115. Deitado, a areia da bateria fica em cima dos controles
As doze peças ocupam o lado do palco, e a areia passava por trás delas: com Formas, o nome "Tom agudo" sumia no meio dos sólidos. Do outro
lado, em cima dos controles, sobrava um lugar vazio. Agora o palco inteiro mora ali, e as peças ficam limpas. Grade e Teremim continuam por
cima da areia: neles o desenho é o próprio instrumento, e os nomes já têm um halo da cor da placa.

Essa sobra é um sétimo da tela, e a Placa usava nela a areia da tela inteira: as figuras cheias viravam um tapete. Agora, com menos tela
livre do que em Frequência com o celular em pé, ela perde grãos na mesma medida, e os recebe de volta quando a área cresce.

## D116. De uma tela para outra, o desenho desliza
Quando a área muda ou a tela cheia abre, a parte livre do palco muda de lugar, e a figura inteira pulava para lá de um quadro para o outro.
Agora ela vai em três décimos de segundo, com uma mola que não passa do ponto. Com uma gaveta o desenho continua colado na borda dela. Com
"Reduzir efeitos" ele troca de uma vez: para quem pediu menos movimento, a tela inteira deslizando incomoda mais do que um corte.

Manda no palco a tela que chegou por último. A que está saindo ainda se mexe, com as barras do Android, e por um quadro tomava o palco de
volta. A areia parada da Placa se ajeita grão a grão, em 0,4 segundo, e já nasce tão limpa quanto fica depois de um som: antes, a cada
troca, ela passava um segundo se varrendo em silêncio.

## D117. Os textos saem do palco como cortinas
Na tela cheia, o lugar dos controles aparecia vazio. Com música, a areia levava mais de dois segundos para chegar até lá, e na volta
sobrava matéria por cima dos controles. Agora as áreas com texto também andam: cada uma entra e sai pela borda da tela em que encosta, com a
mesma mola do desenho, e a cena aparece pronta por baixo. Por isso a areia nova já nasce parada na figura. Vindo de longe, ela mostraria
justamente o vazio que a cortina esconde.

O que está solto some debaixo do texto que chega: os grãos no ar das Dunas, a poeira do Osciloscópio e os respingos do Rio. As Cordas
acompanham o lado comprido da área livre e giram um quarto de volta até ele. Trocando de lado em um quadro, elas pareciam outro desenho.
Com "Reduzir efeitos" não há cortina nem giro: tudo troca de uma vez, como no D116.

## D118. Sem fio, a saída de som fecha logo depois da pausa
Enquanto um app mantém a saída de som aberta, mesmo em silêncio, o Android diz à caixinha Bluetooth que a música toca. O botão dela pede
então outra pausa, e a música não volta. O app segurava a saída aberta por dois segundos e meio depois de qualquer som, e sem prazo nas
telas de tocar com o dedo, para a nota seguinte não atrasar.

Na caixinha, a pausa agora fecha a saída assim que o motor se cala, e para isso a sala e o eco da música somem em meio segundo. As telas de
tocar a seguram por meio minuto de silêncio. Com o som no celular ou em um fone com fio nada mudou.

O que foi descartado: entender uma segunda pausa como "tocar", porque um fone que sai da orelha manda pausa; dizer ao Android que o som é
de jogo, o que muda o volume e o trato com os outros apps; e nunca deixar a saída pronta nessas telas, porque a primeira nota se atrasaria.

## D119. Quem marca ritmo pede a nota com hora
A saída busca som em pedaços, de 18 em 18 ms em uma caixinha Bluetooth, e um pedido de nota só valia no pedaço seguinte. A rajada da
bateria e as palmas da Sincronia andavam pelo relógio da tela e saíam mancando. Agora a nota pode levar a amostra exata em que deve soar. A
tela continua decidindo o que bate, 0,3 s antes, e o motor cuida de quando.

Fazer a rajada inteira no motor daria a mesma precisão, mas o acento, o andamento que muda no meio e a contagem da gravação teriam de
existir nos dois lugares. O que o dedo toca segue saindo o mais cedo possível: ali o que importa é não atrasar.

## D120. A 0.9.2 sai antes da 1.0.0
Em 25/12/2026 a máquina precisou ser desligada no meio das últimas provas, e o dono do projeto pediu para publicar o que estava pronto. A
1.0.0 é, pelo pedido, a versão com tudo medido. Faltavam as provas longas: duas horas tocando, ligação no meio da música, memória no pior
caso e o Android 13. Chamar esta de 1.0.0 seria afirmar o que não foi testado.

## D121. O chimbal de um arquivo do celular tem resposta própria
Em um arquivo só se sabe a hora de cada batida, e não as peças. Cinco dos doze efeitos deixavam o prato passar sem se mexer. Agora ele chega
a todos como um sinal à parte: arrepia as cordas em ondas miúdas, pinga na água, faz o papel do alto-falante tremer, estala no céu dos fogos
e solta uns grãos da placa. A resposta é pequena de propósito: a nota e o bumbo continuam mandando na cena.

O limite do teste é 0,1% da tela, um quadrado de uns 20 dp. Para o chimbal, pedir mais transformaria oito batidas por compasso em
agitação sem parar. As músicas do app ficaram como estavam, porque ali cada peça da bateria já tem o seu papel.

## D122. O anel do Teremim passa da beira
Na primeira e na última nota, o anel do dedo é mais largo do que a sobra até a beira do palco, e saía cortado. As notas poderiam ficar mais
para dentro, mas cada uma perderia largura, e é ela que faz o dedo acertar. O anel agora passa por cima da folga ao lado do palco. Os
controles são desenhados depois dele e continuam legíveis.

## D123. O cadeado vale para a camada que ele prendeu, e não para a próxima música
Travar uma camada em Criar serve para "Refazer" mudar só o resto. Ao compor outra música, abrir uma salva ou levar uma parecida, o cadeado
continuava fechado sobre uma melodia que ninguém tinha escolhido. Agora ele abre quando a música é outra. Ao voltar e avançar, ele só fica se
a camada tem as mesmas notas, que é o que acontece entre duas versões da mesma música.

## D124. "Soltar o drop" com a música parada começa no drop
O botão não fazia nada com a música em pausa. Havia dois caminhos: desligá-lo, ou começar a tocar já no próximo drop. Ficou o segundo: quem
toca nele quer ouvir o drop, e um botão aceso que não responde parece defeito.
