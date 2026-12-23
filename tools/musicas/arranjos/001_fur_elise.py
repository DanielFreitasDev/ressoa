"""Für Elise, para piano. Peça inteira, com a repetição da primeira parte.

A fonte escreve as casas 1 e 2 em sequência; `VOLTAS` desdobra na ordem em que se toca.
"""

from fractions import Fraction as F

from arranjo import (Arranjo, Fonte, acordes_das_notas, menos, monta_trechos, move, pedal, separa_baixo, separa_blocos)

BARRA = F(3, 2)
#          de      até       onde começa na música
VOLTAS = [(0, 12, 0), (0, 11, 12), (12, 33, 23), (F(69, 2), F(315, 2), 44)]
# Nestes trechos o Mi passa de uma mão para a outra; a melodia é a soma das duas.
MAOS_ALTERNADAS = [(F(77, 4), F(87, 4)), (F(305, 4), F(315, 4)), (F(569, 4), F(579, 4))]


def monta() -> Arranjo:
    f = Fonte("001-fur-elise")
    a = Arranjo(1, "fur-elise", "Für Elise", "Für Elise", "classicos", tom=(9, True), formula=(1, 8), bpm=70, fonte=f,
                compositor="Ludwig van Beethoven", ano="1810",
                curiosidade="A peça só foi publicada em 1867, cerca de 40 anos depois da morte de Beethoven.",
                curiosidade_en="It was only published in 1867, about 40 years after Beethoven's death.")
    a.formula(F(1, 2), 3, 8)  # a anacruse é um compasso de 1/8
    a.fim = F(167)
    piano = dict(reverb=0.22)
    mel = a.faixa("MELODY", "piano", "Melodia", **piano)
    vozes = a.faixa("HARMONY", "piano", "Vozes internas", nivel=2, **piano)
    arpejo = a.faixa("ARPEGGIO", "piano", "Arpejos", nivel=2, **piano)
    grave = a.faixa("BASS", "piano", "Baixo", nivel=-3, **piano)

    for de, ate, em in VOLTAS:
        cortes = [de, *[x for t in MAOS_ALTERNADAS if de < t[0] < ate for x in t], ate]
        for k, (x, y) in enumerate(zip(cortes, cortes[1:])):
            duas = k % 2 == 1
            a.melodia(x, y, em + x - de, partes_=[0, 1] if duas else 0, qual="todas" if duas else "superior")

    direita, esquerda = monta_trechos(f, VOLTAS, 0), monta_trechos(f, VOLTAS, 1)
    esquerda = menos(esquerda, mel.sons)
    baixo, resto = separa_baixo(move(esquerda, -F(1, 2)), BARRA)
    baixo, resto = move(baixo, F(1, 2)), move(resto, F(1, 2))
    blocos, soltas = separa_blocos(resto)
    barras = [F(1, 2) + BARRA * k for k in range(112)]
    no_pedal = lambda s: s.inicio < F(91, 2) or 68 <= s.inicio < 101 or s.inicio >= 134
    grave.poe(pedal([s for s in baixo if no_pedal(s)], barras) + [s for s in baixo if not no_pedal(s)])
    arpejo.poe(pedal([s for s in soltas if no_pedal(s)], barras) + [s for s in soltas if not no_pedal(s)])
    vozes.poe(menos(direita, mel.sons) + blocos)
    a.fermata(F(3, 2))
    a.acordes(acordes_das_notas(direita + esquerda, F(1, 2), a.fim, BARRA))

    a.secao(0, "A", "Tema")
    a.secao(F(25, 2), "A", "Tema, de novo")
    a.secao(F(49, 2), "B", "Resposta em Dó maior")
    a.secao(F(91, 2), "C", "Episódio em Fá maior")
    a.secao(68, "A", "Volta do tema")
    a.secao(101, "BRIDGE", "Baixo insistente")
    a.secao(134, "A", "Último tema")
    a.secao(F(319, 2), "OUTRO", "Despedida")

    a.dinamica((0, 58), (F(25, 2), 58), (F(25, 2), 50), (24, 50), (F(49, 2), 64), (30, 70), (F(67, 2), 52), (45, 56),
               (F(91, 2), 74), (55, 80), (62, 72), (67, 54), (68, 56), (80, 66), (90, 54), (100, 56),
               (101, 66), (112, 84), (117, 70), (125, 86), (F(253, 2), 62), (129, 82), (134, 50),
               (146, 64), (152, 54), (F(319, 2), 50), (167, 38))
    for x in [F(1, 2) + 6 * k for k in range(0, 28)]:
        a.frase(x - F(1, 2), x + F(11, 2), 6)
    a.andamento(F(49, 2), 73)
    a.andamento(F(91, 2), 76)
    a.andamento(68, 70)
    a.andamento(101, 73)
    a.andamento(F(253, 2), 80)
    a.andamento(134, 69)
    for t in (F(25, 2), F(49, 2), F(91, 2), 68, 101, 134):
        a.respira(t, 0.8, F(3, 2))
    for t in (34, 90, 146):  # o Mi repetido hesita antes de o tema voltar
        a.respira(t, 0.88, F(3, 2))
    a.desliza(160, 167, 44)
    a.acorde_final(2.2)
    return a
