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
- [ ] 2. Fatia completa
- [ ] 3. Motor completo, timbres, fontes de músicas e sons
- [ ] 4. Notas, Criar, Músicas, Brincar, Caixinha
- [ ] 5. Os 12 efeitos
- [ ] 6. Revisão visual
- [ ] 7. Testes
- [ ] 8. README, GitHub e Release
