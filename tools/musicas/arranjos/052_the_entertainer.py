"""The Entertainer, para piano, sem pressa, como pede a partitura. Introdução, A duas vezes, B duas vezes e A de volta.

Todas as notas são da edição do Mutopia. Do arquivo de Craig Sapp vêm duas indicações de Joplin que o MIDI não traz:
a dinâmica em ondas de quatro compassos e o "Repeat 8va", que manda repetir o B uma oitava acima.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, menos, progressao, toca

BARRA = F(2)
MEIA = F(1, 2)


def monta() -> Arranjo:
    f = Fonte("052-the-entertainer")
    c = f.compasso
    a = Arranjo(52, "the-entertainer", "The Entertainer", "The Entertainer", "classicos", tom=(0, False), formula=(2, 4), bpm=75, fonte=f,
                curiosidade_en="In 1974 it reached No. 3 on the US charts as the theme of the 1973 film The Sting.")
    # a ficha da fonte diz 1973, que é o ano do filme; a gravação de Marvin Hamlisch chegou às paradas em 1974
    a.curiosidade = "Em 1974 chegou ao 3º lugar das paradas dos Estados Unidos, como tema do filme Golpe de Mestre, de 1973."
    tema, repete, segunda, oitava, volta, fim = c(5), c(21), c(37), c(53), c(69), c(85)
    a.fim = fim + BARRA
    piano = dict(reverb=0.16)
    a.faixa("MELODY", "piano", "Mão direita, melodia", **piano)
    recheio = a.faixa("HARMONY", "piano", "Mão direita, oitavas e terças", nivel=8, **piano)
    acordes = a.faixa("HARMONY", "piano", "Mão esquerda, acordes", nivel=2, **piano)
    grave = a.faixa("BASS", "piano", "Mão esquerda, baixo", nivel=-3, **piano)

    # nos compassos 3 e 4 a frase desce para a mão esquerda; a anacruse do B repetido e o B todo soam oitava acima
    no_grave = c(4) + 1
    b_alto = (oitava, c(68) + F(5, 4))
    trechos = [(F(0), c(3), 0, "superior", 0), (c(3), no_grave, [0, 1], "todas", 0), (no_grave, b_alto[0], 0, "superior", 0),
               (*b_alto, 0, "superior", 12), (b_alto[1], fim, 0, "superior", 0)]
    canto = [s for de, ate, maos, linha, sobe in trechos for s in a.melodia(de, ate, de, maos, transpoe=sobe, qual=linha)]
    a.fermata(F(3))

    direita = [Som(s.inicio, s.duracao, s.altura + (12 if b_alto[0] <= s.inicio < b_alto[1] else 0)) for s in f.le(F(0), fim, 0)]
    recheio.poe(menos(direita, canto))
    esquerda = menos(f.le(F(0), fim, 1), canto)
    # o vaivém da esquerda: oitavas ou notas sós no tempo, acordes no contratempo
    por_ataque: dict[F, list[Som]] = {}
    for s in esquerda:
        por_ataque.setdefault(s.inicio, []).append(s)
    ultimo = max(por_ataque)
    for t, sons in por_ataque.items():
        oitavas = len({s.altura % 12 for s in sons}) == 1
        if t == ultimo:
            grave.poe([Som(t, F(3), s.altura) for s in sons])
        elif t < tema:
            grave.poe(sons)  # a introdução é um uníssono, sem salto
        else:
            (grave if oitavas else acordes).poe(toca(sons, 0.7 if oitavas else 0.55))
    acordes.poe([Som(ultimo, F(3), 55), Som(ultimo, F(3), 60)])  # o pedal segura o último acorde
    recheio.sons = [Som(s.inicio, F(3), s.altura) if s.inicio == ultimo else s for s in recheio.sons]

    a.acordes(progressao("G7 | G7 | G7 | G7", BARRA))
    a.acordes(acordes_das_notas(f.le(tema, fim, [0, 1]), F(0), fim - tema, F(1)), tema)
    for n in (18, 34, 82):  # Lá e Lá bemol no baixo, com Fá e Dó na mão esquerda; o Mi e o Ré são da melodia
        a.acordes(progressao("F/A Fm/Ab", BARRA), c(n))
    for n in (36, 42, 58):  # só o baixo passeia por notas de passagem
        a.acordes(progressao("C C", BARRA), c(n))

    a.secao(0, "INTRO", "Descida em oitavas")
    a.secao(tema, "A", "O tema")
    a.secao(repete, "A", "O tema, mais solto")
    a.secao(segunda, "B", "Segunda parte")
    a.secao(oitava, "B", "Repete oitava acima")
    a.secao(volta, "A", "Volta do tema")
    a.secao(c(81), "OUTRO", "Última frase")

    # p nos dois primeiros compassos, cresce, f no terceiro, recolhe no quarto; a última frase de cada A fica em f
    ondas = [(0, 84), (c(4), 80), (c(4) + F(3, 2), 60)]
    for inicio, piano_, forte in ((tema, 58, 80), (repete, 62, 86), (volta, 56, 84)):
        for k in range(4):
            t = inicio + 8 * k
            if k < 3:
                ondas += [(t, piano_), (t + 2, piano_ + 2), (t + 4, forte), (t + 6, forte - 4), (t + F(15, 2), piano_)]
            else:
                ondas += [(t, forte - 6), (t + 4, forte + 4), (t + 6, forte)]
    ondas += [(segunda - 1, 82), (segunda, 88), (segunda + 14, 90), (segunda + 16, 74), (segunda + 24, 66), (segunda + 28, 88), (segunda + 30, 86)]
    ondas += [(oitava - 1, 70), (oitava, 66), (oitava + 14, 72), (oitava + 16, 60), (oitava + 24, 62), (oitava + 28, 82), (oitava + 30, 74)]
    ondas += [(a.fim, 70)]
    a.dinamica(*ondas)
    for inicio in (tema, repete, segunda, oitava, volta):
        for k in range(4):
            antes = MEIA if inicio in (tema, repete, volta) else F(3, 4)
            a.frase(inicio - antes + 8 * k, inicio - antes + 8 * k + 8, 6)
    a.respira(tema - MEIA, 0.86)
    for t in (repete, segunda, oitava, volta):
        a.respira(t, 0.9)
    a.andamento(segunda, 78)
    a.andamento(oitava, 76)
    a.andamento(volta, 74)
    a.desliza(c(83), ultimo, 52)
    return a
