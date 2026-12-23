# Progresso

Para continuar em uma sessão nova: leia `PROMPT.md` e este arquivo.

## Pronto quando (seção 14)

| # | Item | Estado | Prova |
|---|---|---|---|
| 1 | Release compila e testes passam | a versão final compila, assina e abre no emulador (23/12/2026); testes de tudo no fim | `tools/testes.sh` |
| 2 | Roda no Android 17 pela NVIDIA, com capturas nos dois temas | Frequência, Músicas, Criar, Editor, Caixinha e Brincar abertos na versão final, no escuro; falta o claro, Notas e os acertos de hoje | log: `NVIDIA GeForce RTX 3060`, OpenGL ES 3.1 |
| 3 | 60 Hz da tela sai a 60 Hz no PipeWire | feito em debug, repetir na versão final | 60,0000 Hz em 5,97 s sem corte (`tools/medir_saida.py 6 60`), 23/12/2026 |
| 4 | 100 músicas aprovadas | 109 de 109; falta medir o volume de todas depois da última mudança | `docs/MUSICAS.md`, `tools/musicas/teste_lista.py` |
| 5 | Comando de contagens | a fazer | |
| 6 | Seção 12 medida em `docs/RESULTADOS.md` | a fazer | |
| 7 | Três rodadas de revisão visual | a fazer | |
| 8 | Conferência independente do pedido | a fazer | |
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
- [ ] 3. Motor completo, timbres, fontes de músicas e sons (ver a tabela abaixo)
- [ ] 4. Notas, Criar, Músicas, Brincar, Caixinha. Todas na main. Faltam a conferência de Notas, os acertos de Criar e de compartilhar e a
  tela dividida em Editor, Fábrica e Caixinha. Cada tela mora em um módulo e é ligada no app em `Shell.kt`.
- [ ] 5. Os 12 efeitos. Placa, Osciloscópio, Água e Alto-falante prontos. A ligação com a música, o modo automático e a escolha do efeito
  também. Faltam Lissajous, Cordas, Formas, Rio de notas, Aurora, Dunas, Constelação e Fogos.
- [ ] 6. Revisão visual
- [ ] 7. Testes da seção 12
- [ ] 8. README, GitHub e Release

## Partes

Cada parte é feita em uma cópia do repositório em `.wt/<nome>`, com uma branch de mesmo nome, e só entra na `main` depois de conferida.
"Na main" quer dizer: código e testes juntados e passando.

| Parte | Estado |
|---|---|
| Teoria, compositor (48 estilos), editor de músicas, gravação, sugestões, MIDI (`:theory`) | na main |
| Motor de som, sequenciador, efeitos de som, 103 brincadeiras (`:engine`) | na main |
| 33 timbres gravados e 3 baterias (`:samples`) | na main |
| Dados, `.ressoa`, preferências (`:data`) | na main |
| Frequência com as 103 brincadeiras, Ajustes, Músicas, tela bloqueada, widget e botão rápido | na main |
| 51 timbres e 11 baterias de síntese, 5 efeitos de transição | na main; conferidos por outro agente, defeitos corrigidos |
| Fábrica de timbres, inventor e "Virar nota" | na main |
| 30 estilos e 30 faixas eletrônicas originais | na main; conferidas por outro agente; segunda versão em `eletronica2` |
| Mistura automática, volume por música e estúdio de medida (`:studio`) | na main; volumes ainda estimados, medir no fim |
| 109 músicas do Anexo A | na main, cada uma aprovada por um conferente que não a escreveu |
| Polimento das 109 e auditoria das curiosidades | na main: 71 melhoras, 82 curiosidades reescritas com fonte |
| 20 versões eletrônicas de clássicos | na main; falta a conferência de outro agente, junto com a segunda versão das 30 |
| Editor, Caixinha, Criar e Brincar | na main e conferidos; Brincar, Caixinha, Frequência e Músicas já corrigidos; o resto em `acertos-criar` |
| 40 toques, aba Toques, compartilhar em M4A, WAV, MIDI, vídeo e `.ressoa` | na main; conferidos; 15 acertos em `exportar` |
| Dois tocadores sobre o mesmo motor e peças de tela comuns (`:playback`, `:sound-ui`) | na main |
| Osciloscópio, Água, Alto-falante | na main |
| Música e arquivo do celular movendo os efeitos, modo automático, escolha do efeito, vibração com o grave | na main |
| Lissajous, Cordas, Formas, Fogos (`efeitos-notas`); Rio de notas, Aurora, Dunas, Constelação (`efeitos-musica`) | em andamento desde 23/12/2026, 8 h |
| Placa, Osciloscópio, Água e Alto-falante com músicas inteiras (`efeitos-base`) | em andamento desde 23/12/2026, 8 h |
| Assinatura, versão final otimizada, testes no GitHub Actions | na main; o Actions só roda depois do primeiro envio |
| Notas, com a gaveta de timbres e a gravação que abre em Criar | na main; em conferência por outro agente (`rev-notas`) desde 23/12/2026, 9 h |
| Medidas de abertura e fluidez, Baseline Profile (`:benchmark`), jornadas em `docs/jornadas/` | escritos; falta rodar no emulador |
| Créditos, tela Créditos, `docs/MUSICAS.md` e `docs/CREDITOS.md` | na main |

## O que falta lembrar

- As tarefas passadas aos agentes, os relatórios deles e a lista de retoques visuais estão em `.wt/_notas/`, fora do Git.
- Quando as músicas pararem de mudar: `tools/estudio.sh volumes` (mede as músicas nas seis roupagens), `conferir` (ffmpeg) e `pista`,
  com os números em `docs/RESULTADOS.md`. Quem mexe em timbre roda `tools/estudio.sh timbres`.
- `tools/musicas/gera.py --valida` regrava as 109 músicas, o catálogo e os contornos. Só rode os testes de `:theory` e `:songs` depois
  de ele terminar.
- Ao juntar os efeitos: o retrato da Constelação vira papel de parede.
- Tela dividida: em 300 dp de largura, Editor e Fábrica perdem peças, e na Caixinha a seta cruza o texto. Usar `PlateSizes.low`, como
  Frequência e Músicas. Editor e Fábrica também trocam de arranjo por conta própria ao girar, e podem perder o que estava aberto.
- Compartilhar só aparece na aba Ficha do tocador: levar para um lugar sempre à vista.
- Toque que repete se grava assim: a música em laço, a primeira volta jogada fora menos os últimos 960 quadros, uma volta exata, e mais
  960 quadros misturados em rampa sobre os primeiros 960 do arquivo (`ToneStudio.turn`, nos testes de `:songs`).
- Músicas ainda tem cópias próprias do desenho das camadas e da fita: usar as de `:sound-ui` (`LayerGlyph`, `DeckTape`).
- O compositor só dá nomes em português, mesmo com o app em inglês.
- Brincar: falta testar com dez dedos de verdade, a 120 fps, com leitor de tela e com "Reduzir efeitos", e contar os clarões.
- `tools/musicas/contorno.py` precisa rodar depois de qualquer mudança em `eletronica.json`.
- No editor: aceitar timbres criados pela pessoa e trocar o papel de uma faixa (`SongEditor` ainda não faz nenhum dos dois).
- Chave que assina o APK: `~/.config/ressoa/assinatura/`, com um LEIA-ME. Ela nunca entra no repositório.
- Depois que as músicas pararem de mudar, rodar também `tools/creditos.py` e `tools/musicas/lista.py`.
- Abrir pela primeira vez no emulador, com a máquina ocupada, levou 3,0 s: medir de novo com ela livre e com o Baseline Profile.
- Reservas aprovadas e ainda sem uso: 103, 108, 109, 110, 117, 122.
