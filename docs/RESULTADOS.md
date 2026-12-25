# Resultados dos testes

Cada linha da seção 12 do pedido, com o método, o comando que repete a medida e o número que saiu. Esta página acompanha a versão 1.0.0. As
provas no emulador são de 25/12/2026, com o APK assinado dela, salvo onde há outra data. Três foram feitas com o APK de poucas horas antes,
que só não tinha os consertos da cópia de segurança e do cadeado de Criar: as jornadas, as fotos do Android 15 e do tablet, e a música que
passa de um aparelho para outro. O que depende do celular de verdade está escrito como `não testado no celular`.

- **Computador:** Ryzen 5 4600G, RTX 3060 12 GB, Kubuntu 26.04.
- **Emuladores:** Android 17 (`ressoa_s24`), 1440 x 3120 a 120 Hz, onde sai toda medida sem outra indicação; Android 13 e Android 15, 1080 x
  2400; e um tablet com Android 17, 2560 x 1600. Todos desenhados pela RTX 3060.
- **Celular:** o S24 Ultra não estava conectado. Nada daqui foi medido nele.

O motor de som é o mesmo código em C++ no celular e no computador. Por isso as medidas de pureza, volume e estalos valem para os dois: o que
muda no aparelho é só a saída de som dele.

## Resumo

| O quê | Pedido | Medido | Passa |
|---|---|---|---|
| Frequência exata | erro até 0,01 Hz | erro abaixo de 0,000001 Hz em 20, 60, 440, 1.000 e 10.000 Hz | sim |
| Pureza do seno | THD+N de −100 dB ou melhor | −145,1 dB no pior caso, de 20 Hz a 18 kHz | sim |
| Quadrada e serra limpas | 70 dB abaixo da fundamental | −140,9 dB na pior onda, em 5 kHz | sim |
| Estalos | abaixo de −80 dBFS acima de 10 kHz | −103,8 dBFS ao ligar, desligar e mudar o seno de 60 Hz | sim |
| Volume das músicas | −16 LUFS ±1, pico até −1 dBTP | −16,3 a −16,0 LUFS, pico até −1,1 dBTP, em 972 medidas | sim |
| Volume dos sons | pico até −1 dBTP | pico de −1,0 dBTP no pior de 325 sons | sim |
| Carga | 99% dos blocos em menos da metade do tempo | 36 a 39% em oito rodadas no emulador: as oito passam | sim |
| Caminho completo | 60 Hz ±0,1 na saída do computador | 20, 60, 440, 1.000 e 10.000 Hz com erro de 0,0000 Hz e nenhum corte; as notas de sete músicas na hora e na altura escritas | sim |
| Músicas | validador e conferência | 112 de 112 aprovadas | sim |
| Compositor | 200 músicas em 18 estilos | 3.762 músicas em 48 estilos, nenhuma fora das regras | sim |
| Salvar | volta idêntica | criada, salva, app encerrado à força e reaberto: a música volta igual, byte a byte, e toca | sim |
| Compartilhar | todos abrem e soam certo | os seis formatos saem do app e abrem no computador; um `.ressoa` do Android 17 abre no 15 | sim |
| Telas | claro, escuro, em pé, deitado, fonte 100% e 200% | 597 testes de tela, nenhuma falha; 1.042 capturas iguais às aprovadas | sim |
| Tema | muda na hora, sem falha no som | muda em até 1 s; seis trocas com o seno de 60 Hz soando, nenhum corte na gravação | sim |
| Jornadas | todas completas | as 13, por quem não escreveu o app, no Android 13 | sim |
| Resistência | 100 mil eventos e 2 horas tocando | 100 mil toques no Android 13: nenhuma queda, nenhum travamento; duas horas tocando no Android 15: não parou, e a memória não cresceu | sim |
| Interrupções | reage como um bom player | ligação, outro app, fone tirado, caixinha que liga e que some, rotação, tela apagada, app encerrado e reaberto | sim |
| Fluidez | 95% abaixo de 8,3 ms no celular; 60 quadros por segundo no emulador | de 89 a 119 quadros por segundo nos 12 efeitos, no emulador; não testado no celular | em parte |
| Memória e abertura | até 400 MB; abre em até 1 s | até 390 MB com a música mais pesada, o piano inteiro, as imagens de tela e o efeito; abertura de 0,60 a 0,70 s, mediana de 0,64 s | sim |
| Andamento das eletrônicas | igual ao declarado | desvio de até 0,01 BPM nas 50 | sim |
| Grave em mono | mono abaixo de 120 Hz | diferença entre os lados de −47 dB na saída e −60 dB ou menos nas músicas | sim |
| Drop | 3 LU acima da pausa | 3,5 LU no menor das 50 | sim |
| Volume das eletrônicas | −16 LUFS ±1, pico até −1 dBTP | −16,3 a −16,0 LUFS, pico até −1,1 dBTP, em 300 dessas medidas | sim |
| Arquivos do celular | MP3, M4A, FLAC, WAV e OGG | os cinco tocam no emulador e movem o palco | sim |

## Som

### Frequência, pureza e limpeza

`tools/motor.sh` gera o som pelo motor e mede por transformada de Fourier com ajuste de fase. 25/12/2026, 151 testes, nenhuma falha.

| Seno pedido | Medido em 10 s | Distorção mais ruído a −6 dBFS |
|---|---|---|
| 20 Hz | 20,000000 Hz | −146,8 dB |
| 60 Hz | 60,000000 Hz | −146,7 dB |
| 440 Hz | 440,000000 Hz | −146,5 dB |
| 1.000 Hz | 1000,000000 Hz | −146,7 dB (medida em 997 Hz) |
| 10.000 Hz | 10000,000000 Hz | −145,1 dB |

Energia fora dos harmônicos em 5 kHz, em relação à fundamental:

| Quadrada | Serra subindo | Serra descendo | Triangular | Pulso | Meia-onda | Escada |
|---|---|---|---|---|---|---|
| −144,9 dB | −141,0 dB | −141,0 dB | −142,8 dB | −140,9 dB | −142,3 dB | −141,6 dB |

### Estalos

O pior trecho acima de 10 kHz em cada situação. O pedido é ficar abaixo de −80 dBFS.

| Situação | Pior trecho |
|---|---|
| Ligar, desligar e mudar um seno de 60 Hz | −103,8 dBFS |
| Trocar de onda e de cena com o som ligado | −114,0 dBFS |
| Varredura de 30 a 200 Hz da Caixinha | −138,7 dBFS |
| Começar e soltar uma nota | −88,9 dBFS |
| Trocar de voz com as 64 ocupadas | −98,4 dBFS |
| Soltar, calar e chegar ao fim de uma gravação | −87,8 dBFS |
| Calar uma nota no meio | −86,9 dBFS |
| Mexer em cada controle dos efeitos de som, com 60 Hz passando | −85,7 dBFS no pior deles |
| Volume subindo e descendo sem parar | −82,7 dBFS |
| Pausar, pular e secar um arquivo do celular | −142,0 dBFS |

### Volume

`tools/estudio.sh sons` escreve cada som em WAV e mede com o `ffmpeg` (filtro `ebur128`). 23/12/2026.

| Sons | Quantos | Volume | Maior pico |
|---|---|---|---|
| Timbres, uma nota | 84 | −31,7 a −17,3 LUFS | −1,7 dBTP |
| Timbres, acorde de 4 notas na força máxima | 84 | −21,7 a −8,0 LUFS | −1,0 dBTP |
| Baterias | 14 | −20,1 a −17,8 LUFS | −1,3 dBTP |
| Brincadeiras | 103 | −24,5 a −17,8 LUFS | −1,3 dBTP |
| Toques | 40 | −20,2 a −13,9 LUFS | −1,2 dBTP |

`tools/estudio.sh volumes` toca cada música inteira nas seis roupagens e guarda o ganho que a leva a −16 LUFS. `tools/estudio.sh conferir`
toca tudo de novo com esses ganhos e mede com o `ffmpeg`. 24/12/2026, com o motor da 1.0.0.

| Músicas | Medidas | Volume | Maior pico | Maior corte do limitador |
|---|---|---|---|---|
| 112 do catálogo, 6 roupagens | 672 | −16,2 a −16,0 LUFS | −1,1 dBTP | 10,0 dB, em toques secos de xilofone |
| 50 eletrônicas, 6 roupagens | 300 | −16,3 a −16,0 LUFS | −1,1 dBTP | 4,6 dB |

O limitador segura os picos que passariam do teto. Em "Ponte de Londres" e "Pirulito que bate bate" ele trabalha mais, por instantes: nunca
mais de 1,8% do tempo da música.

### Custo no processador

Cada linha é o custo de 64 vozes ao mesmo tempo. A porcentagem de um núcleo muda com o que mais o computador está fazendo; por isso ela vem
ao lado do custo em notas de seno puro medidas na mesma execução, que não muda. `tools/motor.sh custo`, 25/12/2026.

| 64 vozes | Em notas de seno | De um núcleo do computador |
|---|---|---|
| Típicas: duas ondas, filtro e oscilador lento | 141 | 9,3% |
| Corda | 55 | 3,7% |
| FM de quatro osciladores | 168 | 11,0% |
| Escada com saturação | 231 | 15,2% |
| Sete serras em estéreo, com filtro | 182 | 12,0% |
| Pior caso: sete serras, distorção e vogal | 376 | 25,1% |
| Música de 16 faixas com todos os efeitos ligados | 125 | 7,9% |

No emulador, `LoadTest`, em `:benchmark`, ocupa as 64 vozes com todos os efeitos ligados e mede cada bloco de 2 milissegundos. Em oito
rodadas seguidas, 99% dos blocos ficaram prontos em até 36 a 39% do tempo deles; o limite é 50%. Com a máquina ocupada por outras tarefas, a
mesma prova já deu mais de 50%.

### Erros de memória no motor

Os 151 testes do motor também rodaram com quem procura defeitos que não aparecem no som, em 25/12/2026. Nenhum achou nada:

| Ferramenta | O que procura |
|---|---|
| Valgrind (`VALGRIND=1 tools/motor.sh`) | leitura de memória que ninguém preencheu ou que já foi devolvida |
| AddressSanitizer e UndefinedBehaviorSanitizer (`ASAN=1 tools/motor.sh`) | escrita fora do lugar e conta sem resultado definido |
| RealtimeSanitizer (`RTSAN=1 tools/motor.sh`) | qualquer espera ou pedido de memória na thread do som |

### Memória das gravações

As gravações abertas ficam na memória sem compressão, com teto de 168 MB. `SampleRoomTest` abre, com os arquivos de verdade, cada uma das
162 músicas e o piano inteiro por cima dela, como no "Tocar junto": nenhuma perde som, e o pior caso usa 167 MB.

## Músicas

### Conferência

Cada uma das 112 músicas conhecidas passou pelo validador (`tools/musicas/gera.py --valida`), que confere duração, faixas, tom, choques
entre notas, mistura e o tema contra uma segunda fonte. Depois, um conferente que não a escreveu deu o veredito. O resultado, a fonte e a
porcentagem de acordo de cada uma estão em [MUSICAS.md](MUSICAS.md).

### Compositor

`:theory:test` compõe 1.152 músicas nos 48 estilos, e nenhuma sai das regras. As quatro notas escolhidas pela pessoa abrem a melodia nas 384
composições pedidas assim. Outras 2.610 músicas de pista, de 20 segundos a 5 minutos, passaram pela regra que vale para as 50 programadas:
em nenhuma delas uma volta de 8 compassos repete as camadas da volta anterior. Vinte e duas composições tocadas pelo motor ficaram entre
−16,3 e −15,0 LUFS, com pico de até −1,2 dBTP.

### As 50 eletrônicas

`tools/estudio.sh pista` toca cada música e mede no áudio, sem olhar a partitura. 24/12/2026.

| Medida | Nas 50 |
|---|---|
| Andamento medido contra o declarado | desvio de até 0,01 BPM |
| Lado contra meio abaixo de 120 Hz | −60,1 dB no pior caso, "Lacrimosa Dubstep" |
| Primeiro drop acima da pausa mais forte | de 3,5 LU, em "Estádio Vazio", a 8,9 LU |
| Segundo drop acima do primeiro | de 0,6 a 2,0 LU |

"Na Gruta do Rei da Montanha" acelera de 130 a 150 BPM, como o pedido manda. A média medida no áudio, 139,74 BPM, é a mesma da partitura.

### Batida nos arquivos do celular

O palco acha os bumbos de um áudio qualquer sem ter a partitura dele. A medida compara com os bumbos que estão escritos nas músicas do app,
com cada música fora do treino do detector. Um bumbo vale se for achado de 20 ms antes a 50 ms depois do certo.

| Material | Bumbos | Achados | Batidas a mais |
|---|---|---|---|
| 16 eletrônicas de estilos diferentes | 4.825 | 97,5% | 6,0% |
| 6 músicas com bumbo gravado | 794 | 98,6% | 3,8% |
| 60 misturas sorteadas de bumbo, baixo e acordes | 2.751 | 98,9% | 4,4% |

O pior caso é "Coração de Trovão", um hardstyle em que o próprio bumbo distorcido faz a linha de baixo: 88% achados e 56% a mais.

## Visual

### Tempo para desenhar um quadro

O laboratório desenha os efeitos com o código do app em 1440 x 3120, na qualidade máxima, e cronometra a placa de vídeo. A RTX 3060 é muito
mais rápida que a de um celular. A placa que vem dentro do processador (AMD Renoir Vega) fica mais perto da realidade de um aparelho comum.
Em milésimos de segundo, mediana e 95% dos quadros na placa da AMD, 23/12/2026:

| Efeito | Escuro | Claro |
|---|---|---|
| Cordas | 2,6 / 3,9 | 2,6 / 4,0 |
| Fogos | 3,5 / 8,5 | 4,4 / 9,8 |
| Constelação | 3,9 / 4,3 | 3,8 / 4,2 |
| Aurora | 4,3 / 5,0 | 4,6 / 5,4 |
| Rio de notas | 4,6 / 5,4 | 4,6 / 5,5 |
| Osciloscópio | 5,4 / 6,5 | 6,1 / 7,1 |
| Alto-falante | 6,7 / 8,1 | 8,0 / 9,0 |
| Formas | 6,9 / 9,3 | 8,8 / 11,1 |
| Lissajous | 6,9 / 8,1 | 7,5 / 9,5 |
| Água | 8,8 / 17,7 | 8,6 / 17,5 |
| Placa | 12,6 / 15,1 | 18,3 / 23,1 |
| Dunas | 15,8 / 16,4 | 16,0 / 16,6 |

Quando um aparelho não acompanha a tela, o app baixa a qualidade sozinho. `QualityTest` simula dez minutos em um celular lento: no máximo
0,21% dos quadros atrasam.

Se mesmo assim faltar tempo, o desenho não pode desandar. `SlowFramesTest` põe cada efeito no drop de "Motor a Mil" a 60 e a 20 quadros por
segundo e compara o detalhe da imagem em 12 faixas da tela, nos dois temas. Em 24/12/2026, a faixa que mais perdeu guardou 80% do detalhe. O
teste achou dois defeitos, já corrigidos: a 20 quadros por segundo o fio do Rio de notas sumia e o cone do Alto-falante parava de bater.

### Qualquer som

`AnySongTest` passa o app inteiro pelos 12 efeitos, no começo, no meio e no fim de cada música: as 162 músicas, os 40 toques, uma música
composta em cada um dos 48 estilos e 40 partituras sorteadas, com até 16 faixas e 128 alturas. Depois vêm dezenas de notas ao vivo entrando
e saindo a cada quadro, e arquivos com silêncio, chiado no volume máximo, um lado só, estalos e cem ondas juntas. Todos desenham. Na 0.9.0,
o "Inverno" fechava a Constelação. As 162 músicas também abrem em todas as abas do tocador e em todas as faixas do Editor.

### Clarões

O pedido aceita no máximo 3 clarões fortes por segundo. `FlashTest` desenha os 12 efeitos na virada e no drop de "Motor a Mil", a música
mais agitada do app: 175 BPM e até 7 bumbos por segundo. Ele divide a tela em 32 partes e conta um clarão quando um quarto delas clareia
junto. O pior segundo de cada efeito, em 24/12/2026:

| Efeito | Escuro | Claro |
|---|---|---|
| Cordas | 1 | 2 |
| Placa, Osciloscópio, Água e Lissajous | 0 | 2 |
| Formas e Fogos | 0 | 1 |
| Alto-falante, Rio de notas, Aurora, Dunas e Constelação | 0 | 0 |
| Troca automática de efeito no drop | 0 | 0 |

A Placa clara também foi medida quadro a quadro com notas rápidas, em "Voo do Besouro": a luz média fica entre 0,37 e 0,54, e a maior
diferença entre dois quadros é de 0,02.

Com "Reduzir efeitos", os Ajustes prometem menos movimento e nenhum clarão. O mesmo teste toca o trecho de novo com ele ligado: nos dois
temas, nenhum efeito tem clarão. O movimento é o quanto a luz de cada pedaço do palco muda em um décimo de segundo. O que sobra dele:

| Efeito | Escuro | Claro |
|---|---|---|
| Fogos | 24% | 28% |
| Placa | 34% | 27% |
| Água | 42% | 39% |
| Lissajous | 41% | 43% |
| Alto-falante | 46% | 46% |
| Dunas | 47% | 50% |
| Cordas | 51% | 52% |
| Constelação | 53% | 52% |
| Formas | 65% | 65% |
| Rio de notas | 72% | 69% |
| Osciloscópio | 74% | 74% |
| Aurora | 84% | 83% |

### Grãos

`GrainReadingTest` pergunta à placa de vídeo o lugar de cada grão que ela leu. Nos 11 efeitos desenhados em OpenGL, nos dois temas, nenhum
grão se perdeu, no computador e no emulador. O décimo segundo efeito, a Água, não usa grãos.

### Memória de vídeo

O emulador não informa quanta memória de vídeo o app usa. `VideoMemoryTest` soma o que cada efeito pede em 1440 x 3120:

| Efeito | Memória |
|---|---|
| Alto-falante | 30,0 MB |
| Constelação | 17,6 MB |
| Dunas | 16,5 MB |
| Placa | 11,1 MB |
| Osciloscópio | 8,3 MB |
| Lissajous | 7,3 MB |
| Formas | 5,5 MB |
| Rio de notas | 5,3 MB |
| Cordas | 4,7 MB |
| Aurora | 4,4 MB |
| Fogos | 4,3 MB |

O palco guarda no máximo três efeitos, e uma troca pede mais 34,3 MB enquanto dura. O pior caso fica abaixo de 100 MB.

## Telas

`tools/testes.sh` monta cada tela no computador, com o app e o motor de verdade e só a caixa de som de mentira. Em 25/12/2026, os
597 testes de tela passaram, e as 1.042 capturas saíram iguais às aprovadas. As aprovadas ficam em `*/src/test/capturas`, para qualquer
pessoa olhar.

| Condição | Capturas |
|---|---|
| Tema escuro, claro | 609 e 433 |
| Celular deitado | 220 |
| Letra em 200% | 267 |
| Tela dividida ou janela solta, até 300 x 198 dp | 302 |
| Tablet | 38 |
| Em inglês | 51 |

Tirar a foto também confere a tela: ela falha se uma palavra não cabe na tecla, ou se uma peça fica com menos de 24 dp para o dedo.

## No emulador

Medido em 24 e 25/12/2026, no Android 17 e com o APK assinado.

### O caminho completo do som

`tools/caminho.py hertz` digita a frequência na tela, toca e grava a saída de som do computador:

| Escolhida na tela | Medida na saída | Trecho seguido | Cortes no som do app |
|---|---|---|---|
| 20 Hz | 20,0000 Hz | 5,7 s | 0 |
| 60 Hz | 60,0000 Hz | 5,8 s | 0 |
| 440 Hz | 440,0000 Hz | 5,8 s | 0 |
| 1.000 Hz | 1.000,0000 Hz | 5,7 s | 0 |
| 10.000 Hz | 10.000,0000 Hz | 5,8 s | 0 |

`tools/caminho.py notas` toca o começo de sete músicas e confere 15 segundos de cada uma de dois jeitos: contra a mesma partitura tocada no
computador, a cada meio segundo, e nota por nota da melodia, contra o que está escrito.

| Música | Meios segundos iguais | Notas da melodia certas | Com tudo um semitom acima |
|---|---|---|---|
| Für Elise | 97% | 51 de 51 | 4 de 51 |
| Ode à Alegria | 100% | 29 de 29 | 1 de 29 |
| Cânone em Ré | 100% | 7 de 7 | 1 de 7 |
| Odeon | 100% | 44 de 44 | 4 de 44 |
| Sonata ao Luar Synthwave | 100% | 45 de 45 | 2 de 45 |
| Dança da Fada Açucarada Trap | 100% | 43 de 43 | 6 de 43 |
| The Entertainer Electro Swing | 100% | 21 de 21 | 1 de 21 |

A última coluna é o controle: a mesma conta com a partitura errada de propósito, para mostrar que a prova não aceita qualquer coisa. Os 3%
da Für Elise são meio segundo em que a gravação, e não o app, pulou um pedaço.

O emulador corta o próprio som: quando se atrasa, enfia 34 amostras de chiado a cada quatro blocos. As ferramentas reconhecem esses pedaços
e os tiram. O som do app continua depois deles no ponto exato em que parou, e o registro dele não anota falha nenhuma.

### Uma caixinha Bluetooth de mentira

`tools/caixinha_virtual.py` entra no rádio simulado do emulador como uma JBL Go 4. Ela recebe o som pelo caminho que uma de verdade usaria,
tem os botões e lê o que o celular lhe conta. `tools/caixinha.py` mede o que chega a ela, em 25/12/2026:

| Prova | Resultado |
|---|---|
| 60, 440 e 1.000 Hz escolhidos na tela | 60,000, 440,000 e 1.000,000 Hz |
| "Proteger a caixinha", com 60 Hz em uma caixinha que alcança 90 Hz | pico de −9,5 dBFS; sem a proteção, −1,3 |
| Treme-caixa no ponto dela | 153,40 Hz para 153,4 Hz |
| "Músicas no ponto dela", com "Für Elise" na roupagem Treme-caixa | abaixo de 104 Hz, onde ela quase não soa, 10 dB a menos; daí a 220 Hz, 4 dB a mais |
| "Completar o grave", na mesma música | de 104 a 440 Hz, de 1,3 a 2,2 dB a mais |
| Nome, artista e duração da música | chegam certos |
| Botão de pausar | vale na hora, e ela fica sabendo em 1,7 a 1,8 s |
| Botão de tocar: no tocador, em "Junto" e com a tela apagada | retoma em 0,2 s |
| Rajada da bateria a cada 90,91 ms | de 90,86 a 90,95 ms em 76 batidas |
| Palmas da Sincronia, uma por segundo | de 999,91 a 1.000,16 ms |
| Primeira nota depois que a saída de som se fechou | tão forte e tão longa quanto a segunda |
| Botão de tocar depois de 12 minutos de pausa, com a tela apagada | a música volta, com o serviço de som já encerrado pelo Android |
| Botão de tocar com o app encerrado pelo Android | a música volta |
| Ela liga no meio da música | a música passa do celular para ela em menos de 8 s, sem parar nem recomeçar |
| Ela desliga no meio da música | o app pausa, nada soa no celular, e o botão dela retoma quando ela volta |

A busca do ponto roda inteira, mas quem sente o tremor é o acelerômetro, que o emulador não tem: aqui ela termina dizendo que quase não
sentiu. O ponto acima foi marcado à mão, em "É aqui!".

### Troca de tema com som

`tools/aparelho.py tema` troca o tema do celular seis vezes em nove segundos, com o seno de 60 Hz soando. A gravação saiu inteira, sem
corte, o app anotou 3.012 blocos e nenhuma falha, e a tela já estava no outro tema um segundo depois de cada troca.

### Fluidez

`tools/aparelho.py efeitos` passa pelos 12 efeitos com "Motor a Mil" tocando e lê, por 10 segundos em cada um, os quadros que o Android
mostrou:

| Efeito | Quadros por segundo | 95% dos quadros vêm em até |
|---|---|---|
| Placa | 90 | 17 ms |
| Osciloscópio | 90 | 16 ms |
| Água | 119 | 9 ms |
| Alto-falante | 90 | 17 ms |
| Lissajous | 90 | 17 ms |
| Cordas | 90 | 17 ms |
| Formas | 90 | 16 ms |
| Rio de notas | 90 | 16 ms |
| Aurora | 90 | 17 ms |
| Dunas | 90 | 16 ms |
| Constelação | 89 | 17 ms |
| Fogos | 90 | 17 ms |

Em Brincar, uma chuva de toques no cenário Fogos, com dezenas de fogos no céu, ficou acima de 110 quadros por segundo, com 1% a 3% deles
atrasados. Sem som, o palco para de desenhar em poucos segundos.

### Trocas de tela

`tools/aparelho.py trocas` filma o palco enquanto as telas abrem e fecham e olha o filme quadro a quadro. Nada pisca ao abrir e fechar a
tela cheia, os Ajustes, a gaveta de efeitos, as áreas, a gaveta de timbres, a Caixinha e Brincar. Com a tela cheia a figura desliza: o pior
quadro leva 6% do caminho na ida e 5% na volta. A mesma prova reprova o código de antes, em que ela piscava na ida e, na volta, andava 28%
do caminho em um quadro.

Com música, os textos saem da frente como uma cortina, e a cena já está pronta por baixo. `CurtainTest` compara cada quadro com o de um
palco que já nasceu em tela cheia: nos 12 efeitos e nos dois temas, o pedaço descoberto mostra de 71% a 110% da matéria que teria. Na volta
passa por trás dos controles no máximo 0,70% dela, e nada 0,4 s depois. Antes, a metade de baixo abria vazia. Os 12 efeitos foram filmados
no emulador com música, em pé e deitados, em 25/12/2026, e olhados quadro a quadro.

No Automático, a cena troca no drop: em "Subsolo", a onda do Osciloscópio vira a Placa na batida. Com um efeito travado, ela fica.

### O som de Brincar

Nos seis cenários, sob a mesma chuva de toques e com o volume do Android no máximo, o pico ficou entre −18,5 e −8,0 dBFS. O que passa de
8 kHz ficou pelo menos 54 dB abaixo do resto do som.

### Compartilhar

A mesma música, "Batuque da noite", saiu do app em cada formato, foi puxada do emulador e aberta no computador:

| Formato | O que saiu |
|---|---|
| Áudio | M4A em AAC-LC, 48 kHz, 256 kb/s; −16,8 LUFS, pico de −1,3 dBTP |
| WAV | 24 bits |
| Vídeo | MP4 em H.264, 1080 x 1920, 60 quadros por segundo; som a −16,9 LUFS |
| MIDI | formato 1, com as 3 faixas |
| Retrato | PNG de 1440 x 3120 |
| `.ressoa` | 676 bytes; aberto de novo, dá a mesma música |

O vídeo termina mesmo com o app fora da tela: o Android aceita o serviço que segura a exportação (`dumpsys activity services` mostra
`types=0x00002000`), e o arquivo aparece pronto em `Movies/Ressoa`.

Tocado no gerenciador de arquivos do Android, um `.ressoa` abre no Editor, onde se muda e se desfaz uma nota. Em "Enviar", nos seis
formatos, o Android mostra a lista de aplicativos com o nome do arquivo e deixa quem a pessoa escolher ler só ele. O aplicativo de mensagens
do emulador recusa qualquer anexo, até uma imagem que não veio do Ressoa: a chegada do arquivo a uma conversa não foi testada.

### Arquivos do celular

`PcmReaderTest` roda no aparelho, decodifica oito arquivos e compara cada um com o som original: WAV e FLAC de 16 e de 24 bits, WAV em ponto
flutuante, MP3, M4A e OGG. Os cinco sem perda voltam iguais. Os três com perda ficam acima de 0,995 de semelhança e a menos de 1% do volume.

No app, um arquivo de cada formato foi escolhido em "Do meu celular", tocou e moveu o palco. O volume medido na saída foi de −16,2 LUFS no
WAV, −15,5 no FLAC e −14,5 em MP3, M4A e OGG.

### Do GitHub ao aparelho

O APK da Release 0.9.0 foi baixado da página, conferido com o SHA-256 dela, instalado em um emulador zerado e aberto. Ele abriu em
60,00 Hz, em inglês e no tema claro, como o emulador vem de fábrica, e soou com o primeiro toque. Depois, em português e no tema escuro,
mostrou "Si1, −49 cents". O registro do Android não tem nenhuma queda.

### Salvar e reabrir

`tools/caminho.py salvar` faz o que a pessoa faria: compõe, salva, compartilha como `.ressoa`, encerra o app à força, reabre, acha a música
em Minhas músicas, toca e compartilha de novo. Os dois arquivos saíram iguais byte a byte, com 2.449 notas em 6 faixas, e a música soou na
saída do computador.

### Trocar de celular

A cópia automática do Android leva o que a pessoa criou. `tools/aparelho.py copia` compõe e salva uma música, inventa e salva um timbre,
marca uma favorita e escolhe o tema escuro. Depois faz a cópia, desinstala o app e instala o APK de novo: o Android devolve os dados
sozinho, e o banco e os ajustes voltaram idênticos.

A volta também é pedida uma segunda vez, com o widget na tela inicial. Até a 0.9.2, o Android chamava o widget no meio dela, o app caía, e
os dados se perdiam (`docs/learning/bug-app-aberto-so-para-a-copia.md`). Agora a volta termina, sem queda, com tudo igual.

### Atualizar o app

Com a 0.9.2 da página de versões instalada, foram criados uma música, um timbre e uma favorita. A 1.0.0 entrou por cima: o banco e os ajustes
continuaram idênticos, e a música aparece em "Minhas músicas".

### Tela dividida, monitor e letra grande

Vistos no emulador em 24/12/2026, com o app montado:

- **Tela dividida:** as quatro áreas na metade de cima, na de baixo e, com o celular deitado, na do lado. Os controles cabem, o palco só
  aparece onde sobra lugar, e "Ver em tela cheia" abre dentro da metade.
- **Monitor:** um monitor simulado de 1920 x 1080, com o app em janelas de cinco tamanhos e em tela cheia, usado só com mouse e teclado. As
  setas, o espaço e a rodinha funcionam, e segurar um canto com o mouse sai de Brincar. Puxar o cabo com uma música tocando não a para.
- **Letra em 200%:** as quatro áreas continuam inteiras, e Notas foi vista nas quatro abas, em pé e deitada.
- **Voltar com o dedo:** a tela de baixo aparece enquanto o dedo puxa, em pé e deitado, e a de cima volta ao lugar se ele desiste.
- **Tema:** trocá-lo com Créditos, Caixinha ou Editor abertos muda a tela na hora e não a fecha.

### Leitor de tela

Toda captura também confere o que o TalkBack diria: se cada peça tem nome, se algo é dito duas vezes, se um grupo é contado certo e se a
leitura segue a ordem em que se vê. A captura falha com o nome da peça. As falas de cada tela ficam em `build/leitura`, uma por linha.

No emulador, com o TalkBack 17 ligado e só os gestos dele, em 24/12/2026: o número, o teclado de algarismos, as brincadeiras e a roda de
Frequência; o teclado, a bateria e a gravação de Notas; a Fábrica; Criar e o Editor; uma música do começo ao fim, com a fita do tempo; os 12
efeitos. Em 25/12/2026, também as cinco abas da Caixinha com uma ligada, a Grade e o Teremim. Dá para tocar, gravar, compor, dar um nome,
salvar e voltar sem olhar a tela.

### Efeito recusado pelo chip de vídeo

Cada celular tem o próprio compilador para os programas de vídeo. Com três efeitos quebrados de propósito, o app não fecha: avisa, passa
para outro efeito e deixa o recusado apagado na gaveta. O vídeo compartilhado faz a mesma troca, em vez de falhar.

### As jornadas

Os 13 roteiros de `docs/jornadas/` dizem, passo a passo, o que uma pessoa faria: tocar, compor, editar, salvar, compartilhar, brincar. Quem
os executou não escreveu o app e leu só os roteiros e a tela. Foi no Android 13, o mais antigo que o app aceita.

A primeira volta achou um defeito grave, que vinha desde a 0.9.0: compor alguns estilos ou vestir uma música de Eletrônica fechava o app no
Android 13 e no 14. O código chamava uma função que só existe do Android 15 em diante, e nenhum teste no computador via isso. Com a versão
final, 14 composições seguidas e as 10 músicas do começo da lista vestidas de Eletrônica não fecharam o app nenhuma vez; antes caíam 3 em
13 e 7 em 10. Para não depender de sorte, `tools/funcoes_novas.py` lê o APK pronto e compara cada função que ele chama com a versão do
Android em que ela nasceu: entre 112 mil chamadas, nenhuma sem proteção. Essa conferência roda também no GitHub.

### Outras versões do Android e o tablet

`tools/passeio.py` abre o app, visita 41 telas com som e fotografa cada uma. As fotos foram olhadas.

| Emulador | Fotos | O que mais foi feito |
|---|---|---|
| Android 13 | 82, nos dois temas | as jornadas, 100 mil toques ao acaso, tecla contra palco, girar com música, exportar um vídeo |
| Android 15 | 41, no tema escuro | girar com música, exportar um vídeo, compor 8 músicas seguidas, abrir um `.ressoa` vindo do Android 17 |
| Tablet, Android 17 | 82, nos dois temas | girar com música: ela segue do mesmo ponto |

No Android 14 e no 16 rodou uma prova curta, com o APK final. O app abriu, compôs 14 músicas seguidas, tocou "Odeon", girou com ela, seguiu
por 20 segundos com a tela apagada e obedeceu à tecla de tocar e pausar, sem nenhuma queda. Os 60 Hz da tela saíram a 60,0000 Hz nos dois.

### A tecla, o som e o desenho

A tela foi filmada enquanto uma nota era tocada três vezes em Notas. No Android 13, a corda do palco começa a se mexer de 0,05 a 0,09 s
depois de a tecla acender. Antes do conserto levava 4,6 s: aquele emulador informa um atraso de som que não existe, e o palco acreditava
nele.

### Toques ao acaso

`tools/aparelho.py acaso` prende o app na tela e solta sobre ele, em voltas de mil, toques, arrastos, beliscões e teclas sorteados pelo
`monkey` do Android. Cada volta começa em uma das quatro áreas, em pé ou deitado. Em 25/12/2026, no Android 13,
foram 100 mil: nenhuma queda, nenhum travamento, e a memória entre 105 e 264 MB.

Foi esta prova que achou dois dos defeitos consertados na 0.9.1: a troca rápida de área, depois de 33 mil toques na 0.9.0, e a troca seguida
de timbres em Notas.

### Duas horas tocando

`tools/aparelho.py toca 120`, no Android 15, com "Odeon" em laço. O Android conta, segundo a segundo, a força do som que ele mistura: foram
7.197 segundos em duas horas, e nenhum silêncio passou de um segundo, que é o respiro entre o fim da música e o começo. O processo foi o
mesmo do começo ao fim. A memória ficou entre 127 e 137 MB, com subida de 2,7 MB por hora.

Uma conferência da mesma prova não passou: 99% dos blocos de som ficaram prontos em até 80% do tempo, acima do limite de 50%, e 13 blocos em
710.909 atrasaram. Naquelas duas horas o computador também rodava a bateria inteira de testes e outros dois emuladores. Para saber se a
causa era essa, a medida foi repetida no mesmo aparelho:

| Computador | Blocos | Atrasos | 99% prontos em até |
|---|---|---|---|
| Calmo, 4 minutos | 24.170 | 0 | 25% do tempo |
| Calmo, 30 minutos | 174.471 | 0 | 25% do tempo |
| Com todos os núcleos ocupados de propósito, 1 minuto | 6.635 | 2 | 60% do tempo |

O computador cheio repete o sintoma, e em meia hora o custo não cresceu. As duas horas inteiras com o computador calmo não foram repetidas.

### Interrupções

| O que acontece no meio da música | O que o app faz |
|---|---|
| Uma ligação, cinco vezes | cala nas cinco e volta sozinho, a no máximo 0,2 s do ponto em que parou |
| Outro app toca | para, e só o outro soa; não volta sozinho, e a tecla tocar traz a música de volta |
| O fone sai | para, e só volta com a tecla |
| O celular gira | segue |
| Dez minutos com a tela apagada | segue: 20 medidas, nenhuma muda |
| Onze minutos em pausa | o botão da caixinha traz a música, do mesmo ponto |
| O Android encerra o app na pausa | o botão da caixinha traz a música, do mesmo ponto |
| O app é encerrado e aberto de novo | cala e reabre em 0,8 s |

A prova liga um castigo do Android 17 que derruba quem toca sem o serviço certo (`cmd audio set-hardening throw`). Nenhuma queda.

### Memória e abertura

O número que o Android informa no emulador deixa de fora as imagens de tela e o que o efeito ocupa na placa de vídeo. `tools/aparelho.py
pesadas` soma tudo: toca as três músicas com mais gravações, com o Alto-falante, o efeito que mais ocupa, e abre o piano inteiro por cima.

| Música | App | Com o piano | Imagens de tela | Efeito | Soma |
|---|---|---|---|---|---|
| Odeon | 123 MB | 223 MB | 137 MB | 30 MB | 390 MB |
| Atraente | 148 MB | 219 MB | 137 MB | 30 MB | 386 MB |
| Maple Leaf Rag | 156 MB | 219 MB | 137 MB | 30 MB | 386 MB |

A meta vale para um efeito, e o palco pode guardar três prontos, de quem troca de um para outro. Com os três mais pesados, que são o
Alto-falante, a Constelação e as Dunas, a conta chega a 424 MB. Ela passa de 400 MB quando os guardados somam mais de 40 MB.

Do toque no ícone até a primeira tela, com o app fora da memória, em três rodadas de dez (`tools/aparelho.py abertura`): medianas de 634,
638 e 641 ms, e nenhuma das trinta passou de 695 ms.

### Vida do app

Vistos funcionando: controles na tela bloqueada, timer de sono com a tela apagada, widget, botão das Configurações rápidas, botão da
caixinha depois de o app sair da memória, troca de tema com música tocando e rotação. Depois de encerrado à força, o app volta com a
música, o ponto, a roupagem, a fita de Notas e o rascunho de Criar.
