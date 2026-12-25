# Progresso

Para continuar em uma sessão nova: leia `PROMPT.md`, que fica na pasta do projeto e fora do Git, e este arquivo.

## Versões

- **0.9.0**, 24/12/2026: a primeira versão pública, antes das medidas finais, a pedido do dono do projeto (D107).
- **0.9.1**, 24/12/2026: conserta os defeitos que fechavam ou travavam o app na 0.9.0 (`docs/versoes/0.9.1.md`).
- **0.9.2**, 25/12/2026: Caixinha, celular deitado, trocas de tela, leitor de tela e som mais leve (`docs/versoes/0.9.2.md`). Saiu antes das
  provas longas porque a máquina ia ser desligada (D120).
- **1.0.0**: sai quando os doze itens abaixo estiverem feitos. Só existe a `main`: crie uma branch a partir dela para seguir. O próximo
  `versionCode` é 4.

## Pronto quando (seção 14)

| # | Item | Estado | O que falta |
|---|---|---|---|
| 1 | Release compila e testes passam | feito na 0.9.1. Na 0.9.2 rodaram aqui só os módulos mexidos | a rodada inteira na versão final |
| 2 | Roda no Android 17 pela NVIDIA, com capturas nos dois temas | feito: o passeio de `tools/passeio.py` fotografa as telas no claro e no escuro. O registro do Android mostra `NVIDIA GeForce RTX 3060`, OpenGL ES 3.1 | repetir na versão final |
| 3 | 60 Hz da tela sai a 60 Hz na saída de som | feito: `tools/medir_saida.py 6 60` | repetir na versão final |
| 4 | 100 músicas aprovadas | feito: 112 de 112, e o volume das 162 medido (`docs/MUSICAS.md`, `docs/RESULTADOS.md`) | |
| 5 | Comando de contagens | feito: `tools/contar.sh` falha se faltar algo do pedido | |
| 6 | Seção 12 medida em `docs/RESULTADOS.md` | medido o que cabe no computador | o que está marcado `a medir` |
| 7 | Três rodadas de revisão visual | feito, com antes e depois (`docs/revisao/README.md`) | |
| 8 | Conferência independente do pedido | os três auditores leram o pedido duas vezes. Os defeitos das partes A e B foram corrigidos | os três achados da parte C e as provas no emulador |
| 9 | Créditos completos | feito: os testes acusam som, partitura ou biblioteca sem crédito (`docs/CREDITOS.md`) | |
| 10 | Repositório público e README conferido | no ar desde 24/12/2026. Página e Release abertas em largura de computador e de celular, nos dois temas e nos dois idiomas: as 24 imagens carregam | os resultados finais |
| 11 | Release publicada e APK testado | feito na 0.9.0: o APK baixado da Release confere com o SHA-256, instala e abre em um emulador zerado. A 0.9.2 entra por cima da 0.9.1 e a música salva volta idêntica | o mesmo com a 1.0.0 |
| 12 | Relatório final | a fazer | |

## O que falta para a 1.0.0

Nesta ordem. Os detalhes de cada prova ficam em `.wt/_notas/continuar.md`, só na máquina de desenvolvimento.

1. **Defeitos conhecidos, ainda sem conserto**
   - Teremim com o celular deitado: o anel do dedo sai cortado na beira da área (`clipToBounds` em `ThereminPad.kt`).
   - Tema claro com a gaveta de Brincadeiras aberta, deitado: em 1 de 58 fotos o relógio e a linha de gestos ficaram brancos. Achar a causa.
   - Cordas não responde ao chimbal de um arquivo do celular, e Água também não quando há um acorde soando.
2. **Ligação no meio da música.** Em 25/12, em uma prova com a máquina ocupada, a música ainda tocava 5 s depois de o telefone tocar. A
   prova passou a esperar a ligação começar, mas não foi repetida. Repetir cinco vezes antes de qualquer outra coisa.
3. **Android 13 e tablet.** Os emuladores `ressoa_a13` e `ressoa_tablet` nunca rodaram o app.
4. **Provas longas no APK final:** 64 vozes com a máquina livre, memória com as músicas mais pesadas, 2 horas tocando, 10 minutos de tela
   apagada, 100 mil toques e a cópia de segurança do Android.
5. **As provas no emulador** que os três auditores pediram e os 13 roteiros de `docs/jornadas/`, feitos por quem não escreveu o app.
6. **Uma rodada completa** dos testes e da seção 12 na versão final. A tabela "Custo no processador" de `docs/RESULTADOS.md` é de antes de
   os filtros ficarem mais leves: medir de novo.
7. **Publicar:** imagens novas no README, a Release 1.0.0, o APK baixado e instalado em um emulador zerado, e o relatório final.

## Ambiente (22/12/2026)

- Celular S24 Ultra: não conectado.
- Android CLI 1.1, NDK 30.0.16248370, CMake 4.4.5, Clang 22 (RealtimeSanitizer testado: acusa alocação e trava).
- Emuladores: `ressoa_s24` (Android 17, 1440 x 3120, 120 Hz), `ressoa_a13` (Android 13), `ressoa_tablet` (Android 17).
- O limite é de 3 emuladores ao mesmo tempo, somando os de outros projetos, que não se encerram.

## Etapas

- [x] 1. Preparação
- [x] 2. Fatia completa da Frequência. Capturas em `feature/frequency/src/test/capturas/`.
- [x] 3. Motor completo, timbres, músicas e sons. Tudo feito, conferido por quem não fez e corrigido. As 162 músicas estão aprovadas.
- [x] 4. Notas, Criar, Músicas, Brincar, Caixinha. Feitas, conferidas por outro agente e corrigidas.
- [x] 5. Os 12 efeitos. Todos feitos, conferidos por três agentes que não os escreveram e corrigidos.
- [x] 6. Revisão visual: três rodadas, com antes e depois.
- [ ] 7. Testes da seção 12: falta o que pede o emulador.
- [ ] 8. README, GitHub e Release: publicadas a 0.9.0, a 0.9.1 e a 0.9.2, falta a 1.0.0.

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
| 40 toques, compartilhar em M4A, WAV, MIDI, vídeo, retrato e `.ressoa` | prontos, conferidos e exportados no emulador |
| Os 12 efeitos, modo automático, vibração com o grave, qualidade automática | prontos, conferidos e corrigidos; as contas passam pelo compilador de referência do OpenGL ES e os quadros batem em duas placas (NVIDIA e AMD) |
| Batida das músicas do celular | pronta: separa bumbo de baixo em duas etapas e atrasa a imagem junto com o som |
| Assinatura, versão final otimizada, testes no GitHub Actions | prontos |
| Medidas de abertura e fluidez, Baseline Profile (`:benchmark`), provas no aparelho (`tools/aparelho.py`), 13 jornadas (`docs/jornadas/`) | escritas; falta rodar no emulador |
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
- Chave que assina o APK: `~/.config/ressoa/assinatura/`, com um LEIA-ME. Ela nunca entra no repositório.
- Abrir pela primeira vez no emulador, com a máquina ocupada, levou 3,0 s: medir de novo com ela livre e com o Baseline Profile.
- Reservas aprovadas e ainda sem uso: 103, 108, 109, 110, 117, 122.
