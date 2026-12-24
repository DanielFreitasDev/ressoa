# Plano do Ressoa

O pedido original tem dados pessoais e fica fora do repositório. Este arquivo diz como o app vai ser construído, em que ordem e por quê.
O estado de cada item fica em `docs/PROGRESSO.md` e as escolhas em `docs/DECISOES.md`.

## Módulos

| Módulo | Tipo | O que faz |
|---|---|---|
| `:theory` | Kotlin puro | notas, escalas, acordes, modelo de música, MIDI, compositor, sugestões, variações, roupagens |
| `:engine` | Kotlin puro | controle do motor: timbres, brincadeiras, estado do som, chamadas nativas |
| `:engine-android` | Android + C++20 | código nativo do motor, saída Oboe/AAudio, carga de amostras, atraso da saída |
| `:visual` | Kotlin puro | os 12 efeitos (AGSL e OpenGL ES), cores em OKLCH |
| `:visual-android` | Android | o palco em Compose, a linha de desenho OpenGL, gravação de vídeo |
| `:visual-lab` | JVM (só no computador) | desenha os efeitos na placa de vídeo do PC, para revisar quadros e gerar arte |
| `:design` | Android | tema, tipografia, componentes |
| `:data` | Android | Room, DataStore, arquivos, exportação |
| `:feature:*` | Android | uma por área: `frequency`, `notes`, `create`, `songs`, `play`, `speaker` |
| `:app` | Android | navegação, serviço de mídia, widget, botão rápido |
| `:benchmark` | Android | Baseline Profile e medições de fluidez e abertura |
| `tools/` | Python e shell | importar e conferir partituras, medir som, contar o conteúdo |

O motor é o mesmo código C++ no celular e no Linux. No computador, os testes chamam a mesma biblioteca por JNI
(a ponte entre Kotlin e C++), então uma música renderizada no PC é a mesma que toca no celular.

## Caminho do som

    interface -> fila sem trava -> motor (sequenciador, 64 vozes, efeitos, limitador) -> Oboe -> saída
                                       |
                                       +-> histórico do áudio e eventos de nota -> efeitos visuais

O visual lê o histórico no instante que a saída de áudio diz que está sendo ouvido, e não no que acabou de ser calculado.

## Etapas

1. Preparação: ambiente, versões, emuladores, plano.
2. Fatia completa: tela Frequência, motor real, efeito Placa, 60 Hz medidos na saída.
3. Motor completo e timbres. Em paralelo: fontes das músicas e das amostras.
4. Notas, Criar, Músicas, Brincar e Caixinha.
5. Os 12 efeitos, nos dois temas.
6. Três rodadas de revisão visual.
7. Testes da seção 12 do pedido, correções e nova rodada.
8. README, GitHub e Release.

## Eletrônica (acréscimo de 22/12/2026)

Entra nas mesmas etapas, sem etapa nova:

- **Motor (3):** bateria por síntese, baixo ácido, supersaw, 808 longo, subidas e impactos; automação por faixa
  (curvas que movem filtro, volume e efeitos), sidechain, sub em mono e até 16 faixas por música.
- **Músicas (4):** 30 originais, 20 versões do Anexo A (só depois de o tema estar conferido) e a aba "Do meu celular".
- **Compor (4):** 18 estilos do pedido original mais os 30 eletrônicos.
- **Efeitos (5):** marcas de seção na música (subida, drop, pausa) para a troca de cena; nos arquivos do celular, a
  batida e as bandas de frequência são medidas em tempo real.

## Trabalho em paralelo

- Quem escreve código usa uma worktree própria (cópia isolada ligada ao mesmo repositório) e uma lista fechada de arquivos.
- Builds do Gradle e uso do emulador passam por uma trava (`tools/exclusivo.sh`), porque a memória do computador é limitada.
- Quem faz não aprova: outro agente confere contra o pedido.
