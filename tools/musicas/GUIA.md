# Como arranjar uma música

Do arquivo conferido em `fontes/musicas/<nnn>-<id>/` até o JSON que o app toca. Regra acima de todas: **nenhuma nota da
melodia sai da memória**. Ela vem da fonte por `a.melodia(...)`, e o validador relê a partitura para conferir.

## Passo a passo

```sh
PY=tools/.venv/bin/python        # da raiz do projeto; numa worktree, use o caminho do repositório principal
$PY tools/musicas/gera.py 64 --valida      # número ou id; sem nada, gera todas
$PY tools/musicas/ver.py ciranda-cirandinha   # partitura, piano roll e WAV em fontes/visual/<id>/
$PY tools/musicas/teste_oficina.py
tools/g.sh :theory:test --rerun --console=plain -q   # o app consegue ler? (o Gradle não vê o JSON mudar)
```

1. Leia `fonte.json`: tom, compasso, trecho sugerido e **observações** (divergências entre as fontes, casas em sequência).
2. Copie o piloto mais parecido para `arranjos/<nnn>_<id_com_sublinhado>.py`:

| Sua música | Copie | O que ele mostra |
|---|---|---|
| piano solo | `001_fur_elise.py` | dividir as mãos, pedal, repetição desdobrada, melodia que troca de mão |
| conjunto com partes separadas | `021_primavera.py` | uma faixa por parte, cravo criado da harmonia, forte e piano em blocos |
| redução para orquestrar | `032_rei_da_montanha.py` | dobras, mudança de oitava, camadas que entram, nota errada da fonte |
| hino a quatro vozes | `053_noite_feliz.py` | separar vozes, três voltas diferentes, despedida |
| cantiga, só melodia | `064_ciranda_cirandinha.py` | cifra escrita por você, levada, segunda voz, eco final |
| melodia com cifra | `089_apanhei_te_cavaquinho.py` | cifras da fonte, forma com casas 1 e 2, mudança de tom |

3. Ache os tempos: `Fonte.compasso(n)` diz onde o compasso `n` começa. O tempo é em semínimas (`Fraction`), do começo
   do arquivo. O compasso 0 existe quando há anacruse. Em MIDI com anacruse as barras do arquivo ficam deslocadas: some à mão.
   A ficha também mora no script: `compositor` (só quem fez a música), `ano`, `pais` (só quando não há autor) e a curiosidade
   nas duas línguas, até umas 160 letras. O que muda de uma língua para a outra vai em par. A fonte de cada curiosidade entra em
   `curiosidades.json`; fato sem fonte não entra.
4. Escreva `monta()`, gere, valide e **olhe as imagens**. O validador não sabe se ficou bonito.
5. Acerte os volumes por medida, e não no chute: `tools/estudio.sh misturar <id>` põe cada faixa no lugar dela atrás da melodia, e
   `gera.py` aplica a mudança. Depois rode `tools/estudio.sh volumes <id>` (o app lê o volume final dali) e confira com
   `tools/estudio.sh faixas <id>`: a melodia encoberta em até 10% do tempo é o comum, e o teste do catálogo reprova acima de 30%.

## As peças

- `a.faixa(papel, timbre, nome, nivel=, pan=, reverb=)`: até 8. `nivel` soma ao padrão do papel (`NIVEIS`).
- `a.melodia(de, ate, em, transpoe=)`: copia da fonte e anota a origem. Devolve as notas, para dobrar ou acompanhar.
  `qual="superior"` ignora o que fica por baixo de nota presa; `"todas"` pega a mais aguda de cada ataque (use quando há
  pedal por cima ou a melodia troca de mão).
- `f.le(de, ate, partes)`: notas da fonte para as outras faixas, com o tempo contado de `de`. Depois `faixa.poe(notas, em)`.
- `separa_baixo`, `separa_blocos`, `superior`, `inferior`, `menos`, `ataques`, `pedal`, `toca`: dividem e articulam.
- `progressao("G | Am7 D7 | G", F(2))`, `f.cifras_dos_trechos(...)` ou `acordes_das_notas(...)`: a harmonia. Passe por
  `a.acordes(...)`, que a registra para o app.
- `levadas.py`: `baixo`, `acordes`, `dedilhado`, `percussao`, `camada`, `segunda_voz`, `contracanto`, `sem_choques`. Gêneros:
  ciranda, marcha, valsa, samba, choro, maxixe, toada, baiao, hino, balada. Passe a melodia, para o acorde ficar abaixo dela.
- `a.dinamica((t, força), ...)`: nível geral (p 50, mf 72, f 92). Dois pontos no mesmo tempo fazem um degrau.
- `a.frase(de, ate)`: cresce e descansa. Comece na anacruse, onde o canto começa, e não na barra.
- `a.respira(t)`: segura antes de `t`. `a.andamento(t, bpm)` muda de vez; `a.desliza(de, ate, bpm)` aos poucos.
- `a.apojatura(t, [alturas])`, `a.trinado(t, intervalo)`, `a.mordente(t, intervalo)`: os enfeites. O leitor de partituras os
  deixa mudos; se a obra tem um que todo mundo reconhece, abra o arquivo da fonte, veja onde ele está e ponha aqui. Só os escritos.
- `a.fermata(duração)`: segura a última nota da melodia. `a.fim`: onde a música acaba, sempre em barra de compasso.
- `a.secao(t, tipo, rótulo)`: em barra de compasso. A primeira em 0, a última é `OUTRO`.

## O que faz o arranjo soar bem

- **Uma ideia nova por seção**: entra um instrumento, muda a oitava, a batida ou a força. Repetição igual cansa.
- A primeira vez é a mais simples. O ponto alto fica perto de dois terços ou no fim.
- Baixo entre 33 e 52, acompanhamento entre 52 e 76, melodia acima. Abaixo de 50, só quinta ou oitava.
- Cantiga: suba a melodia uma oitava se a flauta ficar abaixo de 72. Mude a harmonia só na segunda volta.
- Final de verdade: `desliza` nos últimos compassos, acorde inteiro, fermata de 2 a 4 s. Mais do que isso se arrasta.
- Obra escrita: baixo e harmonia são os da partitura. Só acrescente o que falta (contínuo, percussão, dobras).
- Não copie arranjo, digitação ou orquestração moderna. Use da fonte só as notas da obra.

## O que o validador cobra

Compassos fecham; 3 seções ou mais, com `OUTRO`; até 8 faixas; **uma só** faixa `MELODY`, sem duas notas juntas; `BASS` e
harmonia; notas na faixa do timbre; tom declarado igual ao detectado; 60 a 180 s (cantigas, 30 a 60 s); nenhum silêncio
acima de 2 s; até 40 notas juntas; melodia com 12 pontos ou mais de variação de força; seções diferentes; nada mais
forte que a melodia; baixo abaixo dela; 100% das notas iguais à fonte `a`; tema com 98% ou mais contra a fonte `b`;
melodia e baixo terminando no acorde do tom; ritardando.

Aviso não reprova, mas olhe: acompanhamento acima da melodia, semitom contra ela, intervalo fechado no grave.

**Exceções** são declaradas no script, com motivo, e aparecem no laudo. Nunca afrouxe o validador:

- `a.corrige(t, altura, motivo)`: nota errada na fonte. Só com prova (compasso igual em outro lugar **e** segunda fonte).
- `a.excecao("melodia", motivo, de=tique, ate=tique)`: enfeite ou passagem sua.
- `a.excecao("tom", motivo, em=tique)`: a partitura muda a armadura e o detector discorda.
- `a.excecao("final" | "andamento" | "cruzamento", motivo)`: a obra é assim.

## Erros comuns

- **Casas 1 e 2 tocadas em seguida**: as fontes ABC e MIDI trazem as duas em sequência. Desdobre com uma lista de
  `(de, ate, em)`. O último compasso de cada parte costuma trazer a anacruse da próxima.
- **`duas notas juntas na melodia`**: dois trechos se sobrepõem; quase sempre é a anacruse contada duas vezes.
- **Seção fora da barra**: a frase começa na anacruse, a seção começa na barra seguinte.
- **Música com anacruse**: ou `formula` curta no começo (001, 021) ou introdução de compassos inteiros (064, 089).
- **Timbre fora da faixa**: mude a oitava do trecho (`transpoe`), não a nota.
- **Pedal na melodia**: não use. Ela dura o que está escrito.
- **MIDI de LilyPond**: apojatura às vezes empurra a nota principal. Compare com a mão esquerda.

Os JSON em `songs/` e as provas em `conferencias/` são gerados: não edite à mão. Nada de `fontes/` vai para o git.
