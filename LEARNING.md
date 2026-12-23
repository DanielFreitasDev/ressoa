# LEARNING.md: o que custou a descobrir

Leia só as entradas ligadas à sua tarefa. Os detalhes ficam em `docs/learning/`.

## Bugs e correções

- [A transformada inversa muda o volume de cada nível da tabela de onda](docs/learning/bug-escala-das-tabelas.md): a divisão por N precisa ser desfeita por nível.
- [Uma voz reaproveitada herdava o filtro da nota anterior](docs/learning/bug-vaga-herda-filtro.md): timbre medido sozinho não mostra o defeito.

## Som e música

- [Volume de faixa escrito sem ouvir encobre a melodia](docs/learning/gotcha-volume-das-faixas.md): a mistura é medida, não chutada.
- [FM desafinada em poucos cents apaga a nota ou cria corrente contínua](docs/learning/gotcha-fm-desafinada.md): deixe o movimento para o chorus.

## Ambiente e bibliotecas

- [music21 trava em `stripTies()` com muitas ligaduras de expressão](docs/learning/gotcha-music21-ligaduras.md): some as notas ligadas com código próprio.
- [O emulador do Android 17 não liga sem dois recursos e fica mudo com `-no-window`](docs/learning/gotcha-emulador-android-17.md): use `tools/emulador.sh`.
