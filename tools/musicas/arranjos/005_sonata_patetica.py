"""Sonata Patética, 2º movimento, para piano: o tema duas vezes, o primeiro episódio (c. 1-28), a última volta do tema em
tercinas e a despedida (c. 59-73). O corte passa da dominante para a tônica, como a obra faz do c. 28 para o 29.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, menos, monta_trechos, pedal

VOLTA = 56  # onde a música salta do c. 29 para o 59


def monta() -> Arranjo:
    f = Fonte("005-sonata-patetica")
    a = Arranjo(5, "sonata-patetica", "Sonata Patética, 2º movimento", "Pathétique Sonata, 2nd movement", "classicos", tom=(8, False),
                formula=(2, 4), bpm=33, fonte=f,
                compositor="Ludwig van Beethoven", ano="1799",
                curiosidade="O título \"Pathétique\" foi dado pelo editor, com a aprovação de Beethoven.",
                curiosidade_en="The title \"Pathétique\" was given by the publisher, with Beethoven's approval.")
    trechos = [(f.compasso(1), f.compasso(29), 0), (f.compasso(59), f.fim, VOLTA)]
    naquele = lambda compasso, t=F(0): VOLTA + f.compasso(compasso) - f.compasso(59) + t  # compasso da obra, depois do corte
    a.fim = naquele(74)
    piano = dict(reverb=0.24)
    mel = a.faixa("MELODY", "piano", "Canto", **piano)
    dentro = a.faixa("COUNTER", "piano", "Voz de dentro", nivel=2, **piano)
    arpejo = a.faixa("ARPEGGIO", "piano", "Acompanhamento", nivel=2, **piano)
    blocos = a.faixa("HARMONY", "piano", "Acordes", nivel=2, **piano)
    grave = a.faixa("BASS", "piano", "Baixo", nivel=-4, **piano)

    for de, ate, em in trechos:
        a.melodia(de, ate, em)
    direita, esquerda = monta_trechos(f, trechos, 0), monta_trechos(f, trechos, 1)
    direita = menos(direita, mel.sons)
    esquerda = menos(esquerda, mel.sons)

    # baixo: a nota mais grave de cada ataque longo ou de acorde, e a primeira do compasso quando a mão sobe em arpejo
    por_ataque: dict[F, list[Som]] = {}
    for s in esquerda:
        por_ataque.setdefault(s.inicio, []).append(s)
    primeira = {k: min(s.altura for s in esquerda if s.inicio // 2 == k) for k in {s.inicio // 2 for s in esquerda}}
    baixo = []
    for t, juntas in sorted(por_ataque.items()):
        nota = min(juntas, key=lambda s: (s.altura, -s.duracao))
        if len(juntas) > 1 or nota.duracao >= F(1, 2) or (nota.altura == primeira[t // 2] and nota.altura <= 50):
            baixo.append(nota)
    resto = menos(esquerda, baixo)

    episodio = (F(32), F(VOLTA))  # c. 17-28: acordes repetidos e a linha cromática no meio, sem pedal
    pulsa = lambda s: episodio[0] <= s.inicio < episodio[1]
    coda = naquele(66)
    trocas = {F(k) for k in range(int(a.fim))} | {s.inicio for s in baixo if s.duracao == F(1, 2)}
    trocas -= {F(23), F(25), naquele(62, F(1)), naquele(63, F(1))}  # um arpejo só, do grave ao meio, no mesmo pedal
    trocas = sorted(trocas)
    com_pedal = lambda sons: pedal([s for s in sons if not pulsa(s) and s.inicio < coda], trocas) + [s for s in sons if pulsa(s) or s.inicio >= coda]
    linha = [s for s in direita if 46 <= s.inicio < VOLTA and s.duracao <= F(1, 4)]
    direita = menos(direita, linha)
    dentro.poe(linha)
    curtas = [s for s in direita + resto if s.duracao <= F(1, 4) and not 32 <= s.inicio < 44 and s.inicio < naquele(73)]
    arpejo.poe(com_pedal(curtas))
    blocos.poe(menos(direita + resto, curtas))
    grave.poe(com_pedal(baixo))

    # enfeites escritos: três grupetos, as três notinhas que levam ao c. 22 e as três apojaturas da despedida
    def grupeto(dona: F, comeca: F, figura: F, acima: int, abaixo: int) -> None:
        faixa, k = a._escrita_em(dona)
        nota = faixa.sons[k]
        faixa.sons[k] = Som(nota.inicio, comeca - nota.inicio, nota.altura, nota.forca)
        for j, intervalo in enumerate((acima, 0, -abaixo, 0)):
            a._enfeita(faixa, Som(comeca + figura * j, figura, nota.altura + intervalo, -4), dona)
    grupeto(F(77, 2), F(39), F(1, 8), 1, 2)
    grupeto(F(41), F(165, 4), F(1, 8), 2, 2)
    a.apojatura(F(42), [71, 72, 74], F(1, 40))
    grupeto(naquele(68), naquele(68, F(1, 8)), F(1, 16), 2, 1)
    for compasso, altura in ((70, 75), (71, 72), (72, 60)):
        a.apojatura(naquele(compasso, F(1)), [altura])
    a.acordes(acordes_das_notas(mel.sons + monta_trechos(f, trechos, [0, 1]), F(0), a.fim, F(1)))

    a.tom(F(38), 3, False)  # o episódio modula para Mi bemol maior
    a.tom(F(VOLTA), 8, False)
    for t in (0, VOLTA):
        a.excecao("tom", "a partitura está em Lá bemol; o Mi bemol repetido do acompanhamento pesa mais e engana o detector", em=t * 480)
    a.secao(0, "A", "Canto")
    a.secao(16, "A", "Uma oitava acima")
    a.secao(32, "B", "Pergunta")
    a.secao(46, "BRIDGE", "Meia-voz")
    a.secao(VOLTA, "A", "O tema em tercinas")
    a.secao(coda, "OUTRO", "Despedida")

    a.dinamica((0, 60), (4, 66), (8, 72), (12, 64), (15, 56), (16, 68), (22, 78), (26, 74), (31, 60), (32, 62), (34, 76), (36, 66), (39, 72), (42, 74),
               (45, 56), (46, 52), (52, 48), (55, 54), (VOLTA, 72), (VOLTA + 4, 80), (VOLTA + 8, 90), (VOLTA + 12, 78), (coda - 1, 64),
               (coda, 60), (coda + 2, 72), (coda + 4, 62), (coda + 6, 76), (coda + 8, 58), (coda + 10, 52), (coda + 12, 46), (a.fim - 2, 40), (a.fim, 42))
    for de, ate in ((0, 8), (8, 15), (16, 24), (24, 31), (32, 38), (38, F(89, 2)), (VOLTA, VOLTA + 8), (VOLTA + 8, coda)):
        a.frase(F(de), F(ate), 6)
    for t in (8, 24, VOLTA + 8):
        a.respira(F(t), 0.93)
    for t in (16, 32, VOLTA, coda):
        a.respira(F(t), 0.86)
    a.andamento(F(32), 35)
    a.desliza(F(46), F(VOLTA), 32)
    a.andamento(F(VOLTA), 34)
    a.desliza(naquele(70), a.fim - 1, 25)
    return a
