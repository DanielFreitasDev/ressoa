# Progresso

Para continuar em uma sessão nova: leia `PROMPT.md`, que fica na pasta do projeto e fora do Git, e este arquivo.

## Versões

- **0.9.0**, 24/12/2026: a primeira versão pública, antes das medidas finais, a pedido do dono do projeto (D107).
- **0.9.1**, 24/12/2026: conserta os defeitos que fechavam ou travavam o app na 0.9.0 (`docs/versoes/0.9.1.md`).
- **0.9.2**, 25/12/2026: Caixinha, celular deitado, trocas de tela, leitor de tela e som mais leve (`docs/versoes/0.9.2.md`). Saiu antes das
  provas longas porque a máquina ia ser desligada (D120).
- **1.0.0**, 25/12/2026: a primeira versão completa, com as provas longas feitas (`docs/versoes/1.0.0.md`). O próximo `versionCode` é 5.

## Pronto quando (seção 14)

| # | Item | Estado | O que falta |
|---|---|---|---|
| 1 | Release compila e testes passam | feito: 1.297 testes em Kotlin e 151 em C++, nenhuma falha | |
| 2 | Roda no Android 17 pela NVIDIA, com capturas nos dois temas | feito: o passeio de `tools/passeio.py` fotografa as telas no claro e no escuro. O registro do Android mostra `NVIDIA GeForce RTX 3060`, OpenGL ES 3.1 | |
| 3 | 60 Hz da tela sai a 60 Hz na saída de som | feito: `tools/medir_saida.py 6 60` | |
| 4 | 100 músicas aprovadas | feito: 112 de 112, e o volume das 162 medido (`docs/MUSICAS.md`, `docs/RESULTADOS.md`) | |
| 5 | Comando de contagens | feito: `tools/contar.sh` falha se faltar algo do pedido | |
| 6 | Seção 12 medida em `docs/RESULTADOS.md` | feito no computador e nos emuladores | o que só o celular responde, marcado `não testado no celular` |
| 7 | Três rodadas de revisão visual | feito, com antes e depois (`docs/revisao/README.md`) | |
| 8 | Conferência independente do pedido | feita: três auditores leram o pedido duas vezes, outro executou as 13 jornadas, e outro leu o código que mudou na 1.0.0. O que acharam foi corrigido | |
| 9 | Créditos completos | feito: os testes acusam som, partitura ou biblioteca sem crédito (`docs/CREDITOS.md`) | |
| 10 | Repositório público e README conferido | feito: página e Release abertas em largura de computador e de celular, nos dois temas e nos dois idiomas | |
| 11 | Release publicada e APK testado | feito: o APK baixado da Release confere com o SHA-256, instala e abre em um emulador zerado do Android 16, e entra por cima da 0.9.2 sem perder nada | |
| 12 | Relatório final | entregue na conversa | |

## O que só o celular responde

O Galaxy S24 Ultra não estava conectado, e o emulador não substitui o aparelho nisto:

1. 120 quadros por segundo de verdade, calor e bateria.
2. O atraso entre o dedo e o som, no alto-falante e pelo Bluetooth.
3. A vibração, os dez dedos ao mesmo tempo e a S Pen.
4. A busca do ponto da caixinha pelo tremor, que usa o sensor de movimento.
5. Uma caixinha de verdade. A tela Caixinha foi medida com uma simulada.
6. Os sons, ouvidos por uma pessoa. Tudo foi conferido por medida, por espectro e contra a partitura.

No Android 14 e no 16 só a prova curta rodou: abrir, tocar, compor, girar, apagar a tela e usar a tecla da caixinha.

## Ambiente

- Celular S24 Ultra: não conectado.
- Android CLI 1.1, NDK 30.0.16248370, CMake 4.4.5, Clang 22 (RealtimeSanitizer testado: acusa alocação e trava).
- Emuladores: `ressoa_s24` (Android 17, 1440 x 3120, 120 Hz), `ressoa_a13`, `ressoa_a14`, `ressoa_a15` e `ressoa_a16` (Android 13 a 16), `ressoa_tablet` (Android 17).
- O limite é de 3 emuladores ao mesmo tempo, somando os de outros projetos, que não se encerram.

## Etapas

- [x] 1. Preparação
- [x] 2. Fatia completa da Frequência. Capturas em `feature/frequency/src/test/capturas/`.
- [x] 3. Motor completo, timbres, músicas e sons. Tudo feito, conferido por quem não fez e corrigido. As 162 músicas estão aprovadas.
- [x] 4. Notas, Criar, Músicas, Brincar, Caixinha. Feitas, conferidas por outro agente e corrigidas.
- [x] 5. Os 12 efeitos. Todos feitos, conferidos por três agentes que não os escreveram e corrigidos.
- [x] 6. Revisão visual: três rodadas, com antes e depois.
- [x] 7. Testes da seção 12.
- [x] 8. README, GitHub e Release: da 0.9.0 à 1.0.0.

## Partes

Cada parte é feita em uma cópia do repositório em `.wt/<nome>`, com uma branch de mesmo nome. Ela entra primeiro em `integra`, onde se testa
tudo junto, e só depois `main` avança até `integra`.

| Parte | Estado |
|---|---|
| Teoria, compositor (48 estilos), editor de músicas, gravação, sugestões, MIDI (`:theory`) | pronta |
| Motor de som, sequenciador, efeitos de som, 103 brincadeiras (`:engine`) | pronto |
| 51 timbres e 11 baterias de síntese, 33 timbres e 3 baterias gravados | prontos e conferidos |
| Dados, `.ressoa`, preferências (`:data`) | prontos |
| Frequência, Ajustes, Músicas, tela bloqueada, widget e botão rápido | prontos e conferidos |
| Criar, Editor, Fábrica, Caixinha, Brincar, também em tela dividida | prontos e conferidos |
| Notas | pronta, conferida e corrigida |
| "Virar nota" de uma onda ou de uma brincadeira, terminando em Notas | pronto |
| Timbres da pessoa em Notas, Criar e Editor; nomes das faixas em inglês | prontos |
| 112 músicas: as 100 do Anexo A e 12 reservas | prontas, cada uma aprovada por um conferente que não a escreveu |
| 30 eletrônicas originais e 20 versões de clássicos | prontas, no volume certo e aprovadas por conferentes que não as escreveram |
| 40 toques, compartilhar em M4A, WAV, MIDI, vídeo, retrato e `.ressoa` | prontos, conferidos e exportados no emulador |
| Os 12 efeitos, modo automático, vibração com o grave, qualidade automática | prontos, conferidos e corrigidos; as contas passam pelo compilador de referência do OpenGL ES e os quadros batem em duas placas (NVIDIA e AMD) |
| Batida das músicas do celular | pronta: separa bumbo de baixo em duas etapas e atrasa a imagem junto com o som |
| Assinatura, versão final otimizada, testes no GitHub Actions | prontos |
| Medidas de abertura e fluidez, Baseline Profile (`:benchmark`), provas no aparelho (`tools/aparelho.py`), 13 jornadas (`docs/jornadas/`) | prontas |
| Créditos, tela Créditos, `docs/MUSICAS.md` e `docs/CREDITOS.md` | prontos |
| README nas duas línguas | pronto, com imagens feitas pelo próprio app (`tools/readme/`) |

## O que falta lembrar

- As tarefas passadas aos agentes, os relatórios deles e a lista de retoques visuais estão em `.wt/_notas/`, fora do Git.
- Se uma música ou um timbre mudar de novo: `tools/estudio.sh timbres`, depois `volumes` com os nomes do que mudou (`conferir` mede com o
  ffmpeg), `sons`, `trechos` e `pista`, com os números em `docs/RESULTADOS.md`. Em seguida `tools/creditos.py`, `tools/musicas/lista.py` e
  `tools/readme/listas.py`.
- `tools/musicas/gera.py --valida` regrava as 112 músicas, o catálogo e os contornos. Só rode os testes de `:theory` e `:songs` depois
  de ele terminar. `tools/musicas/contorno.py` precisa rodar depois de qualquer mudança em `eletronica.json`.
- Toque que repete se grava assim: a música em laço, a primeira volta jogada fora menos os últimos 960 quadros, uma volta exata, e mais
  960 quadros misturados em rampa sobre os primeiros 960 do arquivo (`ToneStudio.turn`, nos testes de `:songs`).
- Brincar foi visto no emulador a mais de 110 quadros por segundo, com o leitor de tela e com "Reduzir efeitos". Dez dedos de verdade, só
  no celular.
- O que depende de uma caixinha Bluetooth se prova com `tools/caixinha_virtual.py` e `tools/caixinha.py`.
- Para testar a perda da vez para outro app, instale também a versão de testes, que tem o pacote terminado em `.teste`.
- Quando há uma gaveta aberta sobre a Frequência, tocar no número abre o teclado por baixo dela. O "voltar" fecha primeiro o teclado e depois
  a gaveta. Não atrapalha, mas ficaria melhor fechar a gaveta.
- `tools/aparelho.py copia` só vale com o widget na tela inicial (`docs/learning/bug-app-aberto-so-para-a-copia.md`).
- Antes de publicar, `tools/funcoes_novas.py <apk> [mapping.txt]`: nenhuma função mais nova que o Android 13 sem proteção.
- Chave que assina o APK: `~/.config/ressoa/assinatura/`, com um LEIA-ME. Ela nunca entra no repositório.
- Reservas aprovadas e ainda sem uso: 103, 108, 109, 110, 117, 122.
