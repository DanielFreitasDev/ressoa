# Progresso

Para continuar em uma sessão nova: leia `PROMPT.md` e este arquivo.

## Pronto quando (seção 14)

| # | Item | Estado | Prova |
|---|---|---|---|
| 1 | Release compila e testes passam | a fazer | |
| 2 | Roda no Android 17 pela NVIDIA, com capturas nos dois temas | feito para a tela Frequência | log: `NVIDIA GeForce RTX 3060`, OpenGL ES 3.1 |
| 3 | 60 Hz da tela sai a 60 Hz no PipeWire | feito em debug, repetir na versão final | 60,0000 Hz em 5,97 s sem corte (`tools/medir_saida.py 6 60`), 23/12/2026 |
| 4 | 100 músicas aprovadas | a fazer | |
| 5 | Comando de contagens | a fazer | |
| 6 | Seção 12 medida em `docs/RESULTADOS.md` | a fazer | |
| 7 | Três rodadas de revisão visual | a fazer | |
| 8 | Conferência independente do pedido | a fazer | |
| 9 | Créditos completos | a fazer | |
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
- [x] 2. Fatia completa da Frequência. Capturas em `feature/frequency/src/test/capturas/`. Faltam nela: aba Brincadeiras, seletor de
  efeito e "Virar nota", que dependem de entregas da etapa 3 e 5.
- [ ] 3. Motor completo, timbres, fontes de músicas e sons (ver a tabela abaixo)
- [ ] 4. Notas, Criar, Músicas, Brincar, Caixinha. Músicas pronta; as outras em andamento.
- [ ] 5. Os 12 efeitos. Placa pronta; Osciloscópio, Água e Alto-falante em andamento.
- [ ] 6. Revisão visual
- [ ] 7. Testes da seção 12
- [ ] 8. README, GitHub e Release

## Partes

Cada parte é feita em uma cópia do repositório em `.wt/<nome>`, com uma branch de mesmo nome, e só entra na `main` depois de conferida.
"Na main" quer dizer: código e testes juntados e passando.

| Parte | Estado |
|---|---|
| Teoria, compositor (18 estilos), editor de músicas, gravação, sugestões, MIDI (`:theory`) | na main |
| Motor de som, sequenciador, efeitos de som, 103 brincadeiras (`:engine`) | na main |
| 33 timbres gravados e 3 baterias (`:samples`) | na main |
| Dados, `.ressoa`, preferências (`:data`) | na main |
| Frequência, Ajustes, Músicas, tela bloqueada, widget e botão rápido | na main |
| 46 timbres de síntese (`timbres`) | conferindo |
| 11 baterias de síntese e 5 efeitos de transição (`baterias`) | conferindo |
| Fábrica de timbres, inventor e "Virar nota" (`fabrica`) | em andamento |
| 30 estilos e 30 faixas eletrônicas originais (`eletronica`) | conferindo |
| 103 músicas em 13 grupos (`musicas-a` a `musicas-m`) | em andamento, cada uma com autor e conferente diferentes |
| 20 versões eletrônicas de clássicos (`versoes`) | espera as músicas |
| Osciloscópio, Água, Alto-falante (`efeitos`) | em andamento |
| Lissajous, Cordas, Formas, Rio de notas, Aurora, Dunas, Constelação, Fogos | espera a base de `efeitos` |
| Notas, Criar, Editor, Caixinha, Brincar, compartilhar, 40 toques, tela da Fábrica, Créditos | a fazer |

## O que falta lembrar

- Integrar as músicas: juntar as branches, rodar `tools/musicas/gera.py --valida` (escreve também os contornos), depois `:theory:test` e
  `:songs:testDebugUnitTest`. Os grupos não gravam `catalogo.json`.
- `tools/musicas/contorno.py` precisa rodar depois de qualquer mudança em `eletronica.json`.
- Depois que os timbres e as músicas estiverem juntos: passada de mistura (volume por faixa, melodia acima do acompanhamento) e auditoria das
  curiosidades por outro agente.
- O wrapper do Gradle ainda é o do modelo do Android CLI: rodar `gradlew wrapper` e conferir a soma do jar 9.9.4 antes de publicar.
- Reservas aprovadas e ainda sem uso: 103, 108, 109, 110, 117, 122.
