# LEARNING.md: o que custou a descobrir

Leia só as entradas ligadas à sua tarefa. Os detalhes ficam em `docs/learning/`.

## Bugs e correções

- [A transformada inversa muda o volume de cada nível da tabela de onda](docs/learning/bug-escala-das-tabelas.md): a divisão por N precisa ser desfeita por nível.

## Ambiente e bibliotecas

- [music21 trava em `stripTies()` com muitas ligaduras de expressão](docs/learning/gotcha-music21-ligaduras.md): some as notas ligadas com código próprio.
- [O emulador do Android 17 não liga sem dois recursos e fica mudo com `-no-window`](docs/learning/gotcha-emulador-android-17.md): use `tools/emulador.sh`.
