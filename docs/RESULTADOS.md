# Resultados dos testes

Cada linha da seção 12 do pedido, com o método, o comando que repete a medida e o número que saiu. Esta página acompanha a versão 0.9.0. O
que ainda não foi medido está escrito como `a medir` e fica para a 1.0.0; o que depende do celular de verdade, como `não testado no
celular`.

- **Computador:** Ryzen 5 4600G, RTX 3060 12 GB, Kubuntu 26.04.
- **Emulador:** Android 17 (`ressoa_s24`), 1440 x 3120 a 120 Hz, desenhado pela RTX 3060.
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
| Volume das músicas | −16 LUFS ±1, pico até −1 dBTP | −16,2 a −16,0 LUFS, pico até −1,00 dBTP, em 972 medidas | sim |
| Volume dos sons | pico até −1 dBTP | pico de −1,0 dBTP no pior de 325 sons | sim |
| Carga | 99% dos blocos em menos da metade do tempo | a medir | |
| Caminho completo | 60 Hz ±0,1 na saída do computador | 60,0000 Hz, com o APK da 0.9.0 no emulador; as notas das músicas, a medir | em parte |
| Músicas | validador e conferência | 112 de 112 aprovadas | sim |
| Compositor | 200 músicas em 18 estilos | 3.762 músicas em 48 estilos, nenhuma fora das regras | sim |
| Salvar | volta idêntica | a música voltou depois de o app ser encerrado à força; comparar nota por nota, a medir | em parte |
| Compartilhar | todos abrem e soam certo | os seis formatos saem do app e abrem no computador; `.ressoa` em outro aparelho, a medir | em parte |
| Telas | claro, escuro, em pé, deitado, fonte 100% e 200% | a medir | |
| Tema | muda na hora, sem falha no som | muda na hora com música tocando; a gravação do som na troca, a medir | em parte |
| Jornadas | todas completas | a medir | |
| Resistência | 100 mil eventos e 2 horas tocando | a medir | |
| Interrupções | reage como um bom player | tela apagada, rotação, app encerrado e reaberto: sim; ligação, outro app e troca de saída, a medir | em parte |
| Fluidez | 95% abaixo de 8,3 ms no celular; 60 quadros por segundo no emulador | a medir no emulador; não testado no celular | |
| Memória e abertura | até 400 MB; abre em até 1 s | 372 a 392 MB tocando; abertura de 0,7 a 1,4 s, a medir de novo na final | em parte |
| Andamento das eletrônicas | igual ao declarado | desvio de até 0,01 BPM nas 50 | sim |
| Grave em mono | mono abaixo de 120 Hz | diferença entre os lados de −47 dB na saída e −58 dB ou menos nas músicas | sim |
| Drop | 3 LU acima da pausa | 3,5 LU no menor das 50 | sim |
| Volume das eletrônicas | −16 LUFS ±1, pico até −1 dBTP | −16,2 a −16,0 LUFS, pico até −1,15 dBTP, em 300 dessas medidas | sim |
| Arquivos do celular | MP3, M4A, FLAC, WAV e OGG | os cinco tocam no emulador e movem o palco | sim |

## Som

### Frequência, pureza e limpeza

`tools/motor.sh` gera o som pelo motor e mede por transformada de Fourier com ajuste de fase. 24/12/2026, 139 testes, nenhuma falha.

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

`tools/estudio.sh volumes` toca cada música inteira nas seis roupagens e guarda o ganho que a leva a −16 LUFS. 23/12/2026, 75 minutos.

| Músicas | Medidas | Volume | Maior pico | Maior corte do limitador |
|---|---|---|---|---|
| 112 do catálogo, 6 roupagens | 672 | −16,2 a −16,0 LUFS | −1,00 dBTP | 10,0 dB, em toques secos de xilofone |
| 50 eletrônicas, 6 roupagens | 300 | −16,2 a −16,0 LUFS | −1,15 dBTP | 4,6 dB |

O limitador segura os picos que passariam do teto. Em "Ponte de Londres" e "Pirulito que bate bate" ele trabalha mais, por instantes: nunca
mais de 1,8% do tempo da música.

### Custo no processador

Cada linha é o custo de 64 vozes ao mesmo tempo. A porcentagem de um núcleo muda com o que mais o computador está fazendo; por isso ela vem
ao lado do custo em notas de seno puro medidas na mesma execução, que não muda. `tools/motor.sh`, 24/12/2026.

| 64 vozes | Em notas de seno | De um núcleo do computador |
|---|---|---|
| Típicas: duas ondas, filtro e oscilador lento | 165 | 12,4% |
| Corda | 67 | 5,3% |
| FM de quatro osciladores | 184 | 14,5% |
| Escada com saturação | 235 | 19,4% |
| Sete serras em estéreo, com filtro | 288 | 23,1% |
| Pior caso: sete serras, distorção e vogal | 380 | 27,5% |
| Música de 16 faixas com todos os efeitos ligados | 140 | 10,5% |

### Erros de memória no motor

Os 139 testes do motor também rodaram com quem procura defeitos que não aparecem no som, em 24/12/2026. Nenhum achou nada:

| Ferramenta | O que procura |
|---|---|
| Valgrind | leitura de memória que ninguém preencheu ou que já foi devolvida |
| AddressSanitizer e UndefinedBehaviorSanitizer | escrita fora do lugar e conta sem resultado definido |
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
| Lado contra meio abaixo de 120 Hz | −58,2 dB no pior caso, "Subsolo" |
| Primeiro drop acima da pausa mais forte | de 3,5 LU, em "Estádio Vazio", a 8,8 LU |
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

## No emulador

Medido em 24/12/2026, no Android 17 e com o APK assinado. O que está `a medir` no resumo é o que falta desta parte.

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

### Arquivos do celular

`PcmReaderTest` roda no aparelho, decodifica oito arquivos e compara cada um com o som original: WAV e FLAC de 16 e de 24 bits, WAV em ponto
flutuante, MP3, M4A e OGG. Os cinco sem perda voltam iguais. Os três com perda ficam acima de 0,995 de semelhança e a menos de 1% do volume.

No app, um arquivo de cada formato foi escolhido em "Do meu celular", tocou e moveu o palco. O volume medido na saída foi de −16,2 LUFS no
WAV, −15,5 no FLAC e −14,5 em MP3, M4A e OGG.

### Memória e abertura

Tocando, com as quatro áreas já abertas e vários timbres carregados, o app ficou entre 372 e 392 MB. A abertura levou de 676 a 1.411 ms, com
a mediana pouco abaixo de 1 s, ainda sem o perfil que o Android usa para compilar o começo do app antes da hora (Baseline Profile).

### Vida do app

Vistos funcionando: controles na tela bloqueada, timer de sono com a tela apagada, widget, botão das Configurações rápidas, botão da
caixinha depois de o app sair da memória, troca de tema com música tocando e rotação. Depois de encerrado à força, o app volta com a
música, o ponto, a roupagem, a fita de Notas e o rascunho de Criar.
