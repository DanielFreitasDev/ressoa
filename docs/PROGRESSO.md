# Progresso

Para continuar em uma sessão nova: leia `PROMPT.md`, que fica na pasta do projeto e fora do Git, e este arquivo.

## Pronto quando (seção 14)

| # | Item | Estado | Prova |
|---|---|---|---|
| 1 | Release compila e testes passam | a versão final compila, assina e abre no emulador (23/12/2026); testes de tudo no fim | `tools/testes.sh` |
| 2 | Roda no Android 17 pela NVIDIA, com capturas nos dois temas | Frequência, Músicas, Criar, Editor, Caixinha e Brincar abertos na versão final, no escuro; falta o claro, Notas, os efeitos novos e os acertos de hoje | log: `NVIDIA GeForce RTX 3060`, OpenGL ES 3.1 |
| 3 | 60 Hz da tela sai a 60 Hz no PipeWire | feito em debug, repetir na versão final | 60,0000 Hz em 5,97 s sem corte (`tools/medir_saida.py 6 60`), 23/12/2026 |
| 4 | 100 músicas aprovadas | feito: 112 de 112, e o volume das 162 medido depois da última mudança | `docs/MUSICAS.md`, `tools/musicas/teste_lista.py`, `docs/RESULTADOS.md` |
| 5 | Comando de contagens | feito; falha se faltar algo do que foi pedido | `tools/contar.sh` |
| 6 | Seção 12 medida em `docs/RESULTADOS.md` | medido o que dá para medir no computador; o que pede emulador está marcado `a medir` | `docs/RESULTADOS.md` |
| 7 | Três rodadas de revisão visual | duas feitas, com antes e depois; na terceira, nada impede publicar, e a última lista de efeitos está sendo corrigida | `docs/revisao/README.md` |
| 8 | Conferência independente do pedido | a prévia de 23/12/2026 foi corrigida; a final começou em 24/12/2026, com três auditores, e volta ao emulador no fim | |
| 9 | Créditos completos | feito; os testes acusam som, partitura ou biblioteca sem crédito | `docs/CREDITOS.md`, `tools/teste_creditos.py`, `:app:confereBibliotecas` |
| 10 | Repositório público e README conferido | a fazer | |
| 11 | Release publicada e APK testado | a fazer | |
| 12 | Relatório final | a fazer | |

## Ambiente (22/12/2026)

- GitHub: `gh` logado, com permissão `repo` e `workflow`. O repositório `ressoa` ainda não existe lá.
- Celular S24 Ultra: não conectado.
- Android CLI 1.1, NDK 30.0.16248370, CMake 4.4.5, Clang 22 (RealtimeSanitizer testado: acusa alocação e trava).
- Emuladores: `ressoa_s24` (Android 17, 1440 x 3120, 120 Hz), `ressoa_a13` (Android 13), `ressoa_tablet` (Android 17).
- Há emuladores de outro projeto rodando nesta máquina: não encerrar. O limite é de 3 ao mesmo tempo, somando todos.

## Etapas

- [x] 1. Preparação
- [x] 2. Fatia completa da Frequência. Capturas em `feature/frequency/src/test/capturas/`.
- [x] 3. Motor completo, timbres, músicas e sons. Tudo feito, conferido por quem não fez e corrigido. As 162 músicas estão aprovadas.
- [x] 4. Notas, Criar, Músicas, Brincar, Caixinha. Feitas, conferidas por outro agente e corrigidas.
- [x] 5. Os 12 efeitos. Todos feitos, conferidos por três agentes que não os escreveram e corrigidos.
- [ ] 6. Revisão visual
- [ ] 7. Testes da seção 12
- [ ] 8. README, GitHub e Release

## Partes

Cada parte é feita em uma cópia do repositório em `.wt/<nome>`, com uma branch de mesmo nome. Ela entra primeiro em `integra`, onde se testa
tudo junto, e só depois `main` avança até `integra`.

| Parte | Estado em 24/12/2026 |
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
| 40 toques, compartilhar em M4A, WAV, MIDI, vídeo, retrato e `.ressoa` | prontos e conferidos; falta provar no aparelho |
| Os 12 efeitos, modo automático, vibração com o grave, qualidade automática | prontos, conferidos e corrigidos; as contas passam pelo compilador de referência do OpenGL ES e os quadros batem em duas placas (NVIDIA e AMD) |
| Batida das músicas do celular | pronta: separa bumbo de baixo em duas etapas e atrasa a imagem junto com o som |
| Assinatura, versão final otimizada, testes no GitHub Actions | prontos; o Actions só roda depois do primeiro envio, e foi simulado aqui sem placa de vídeo |
| Medidas de abertura e fluidez, Baseline Profile (`:benchmark`), provas no aparelho (`tools/aparelho.py`), 13 jornadas (`docs/jornadas/`) | escritas; falta rodar no emulador |
| Créditos, tela Créditos, `docs/MUSICAS.md` e `docs/CREDITOS.md` | prontos |
| README nas duas línguas | texto pronto, com a capa, a animação da placa e os 12 efeitos (`tools/readme/imagens.py`); faltam a galeria do emulador e os resultados |

## O que falta lembrar

- As tarefas passadas aos agentes, os relatórios deles e a lista de retoques visuais estão em `.wt/_notas/`, fora do Git.
- Se uma música ou um timbre mudar de novo: `tools/estudio.sh timbres`, depois `volumes` com os nomes do que mudou (`conferir` mede com o
  ffmpeg), `sons`, `trechos` e `pista`, com os números em `docs/RESULTADOS.md`. Em seguida `tools/creditos.py`, `tools/musicas/lista.py` e
  `tools/readme/listas.py`.
- `tools/musicas/gera.py --valida` regrava as 112 músicas, o catálogo e os contornos. Só rode os testes de `:theory` e `:songs` depois
  de ele terminar. `tools/musicas/contorno.py` precisa rodar depois de qualquer mudança em `eletronica.json`.
- Toque que repete se grava assim: a música em laço, a primeira volta jogada fora menos os últimos 960 quadros, uma volta exata, e mais
  960 quadros misturados em rampa sobre os primeiros 960 do arquivo (`ToneStudio.turn`, nos testes de `:songs`).
- Brincar: falta testar no emulador a 120 fps, com leitor de tela e com "Reduzir efeitos". Dez dedos de verdade, só no celular.
- Para testar a perda da vez para outro app, instale também a versão de testes, que tem o pacote terminado em `.teste`.
- Chave que assina o APK: `~/.config/ressoa/assinatura/`, com um LEIA-ME. Ela nunca entra no repositório.
- Abrir pela primeira vez no emulador, com a máquina ocupada, levou 3,0 s: medir de novo com ela livre e com o Baseline Profile.
- Reservas aprovadas e ainda sem uso: 103, 108, 109, 110, 117, 122.
- Antes de publicar: quebrar em 72 colunas o corpo dos commits antigos que passaram disso.
