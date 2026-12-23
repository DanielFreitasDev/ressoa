"""Dança Húngara nº 5: a peça toda, com o vaivém de andamento escrito na partitura. Só a primeira repetição dos c. 33 a 48 fica de fora.

Melodia, segundas vozes, baixo e acordes vêm da redução para piano. As mudanças de andamento estão no arquivo original
(a_original.abc): a que segura antes do ataque em Ré, o vivace em Sol maior e o "dolce" que segura tudo quatro vezes.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, menos, monta_trechos, move, progressao, superior, toca
from levadas import BUMBO, CAIXA, PRATO, TRIANGULO

# compassos da fonte: (de, até, onde começa na música), com as repetições escritas, menos a primeira dos c. 33 a 48
TRECHOS = [(1, 69, 1), (61, 69, 69), (69, 101, 77), (85, 101, 109), (101, 103, 125)]
TEMA = "Gm | Gm | Cm | Gm | Cm | Gm | D7/F# | Gm"
TUTTI = "Gm | Gm | F#dim7/C | Gm | Cm | Gm | D7/F# | Gm"
RESPOSTA = "Gm | Gm | F#dim7/C | Gm | Eb/G Dm/F | Cm/Eb Gm/D | D7 | Gm"
SEGUNDA = "G7/B | G7/B | Cm | Cm Cm/Bb | F7/A | F7/A | Bb | Bb | D7/F# | D7/F# | Eb | Eb Gm/Bb | D/F# | D | Gm | Cm Gm"
VIVACE = " | ".join(["G"] * 12)
DOLCE = "G C/G | G D/G | G Am | G | G C/G | D7/G G | G D7 | G"
HARMONIA = f"{TEMA} | {RESPOSTA} | {TUTTI} | {RESPOSTA} | {SEGUNDA} | {VIVACE} | {DOLCE} | {DOLCE} | {TEMA} | {RESPOSTA} | {SEGUNDA} | {SEGUNDA} | Cm6 D | Gm"


def c(k: int, tempo=0) -> F:
    return F(2 * (k - 1)) + F(tempo)


def monta() -> Arranjo:
    f = Fonte("044-danca-hungara-5")
    a = Arranjo(44, "danca-hungara-5", "Dança Húngara nº 5", "Hungarian Dance No. 5", "classicos", tom=(7, True), formula=(2, 4), bpm=136, fonte=f,
                compositor="Johannes Brahms", ano="1869",
                curiosidade="Brahms achava que a melodia era folclórica, mas ela vinha de uma csárdás do compositor húngaro Béla Kéler.",
                curiosidade_en="Brahms thought the tune was a folk song, but it came from a csárdás by the Hungarian composer Béla Kéler.")
    a.fim = c(128)
    a.faixa("MELODY", "violin", "Violinos", gainDb=1, pan=-0.2, reverb=0.25)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinetes", nivel=4, pan=0.2, reverb=0.25)
    flauta = a.faixa("COUNTER", "flute", "Flautas", nivel=2, pan=-0.4, reverb=0.3)
    trompete = a.faixa("COUNTER", "trumpet", "Trompetes", nivel=1, pan=0.4, reverb=0.25)
    trompas = a.faixa("HARMONY", "horn", "Trompas", nivel=3, pan=0.3, reverb=0.25)
    pizz = a.faixa("HARMONY", "pizzicato", "Violas em pizzicato", nivel=6, pan=-0.1, reverb=0.2)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixos", nivel=2, reverb=0.2)
    percussao = a.faixa("DRUMS", "kit-orchestra", "Bumbo, caixa, pratos e triângulo", nivel=-2, reverb=0.25)

    trechos = [(c(de), c(ate), c(em)) for de, ate, em in TRECHOS]
    canto = [s for de, ate, em in trechos for s in a.melodia(de, ate, em, partes_=[0, 1])]
    a.fermata(F(4))
    for k in (47, 107, 123):
        a.apojatura(c(k), [81], F(1, 8))  # escrita na partitura

    direita = monta_trechos(f, trechos, [0, 1])
    dentro = menos(direita, superior(direita))
    esquerda = monta_trechos(f, trechos, 2)
    a.acordes(progressao(HARMONIA, F(2)))

    def entre(sons: list[Som], de: int, ate: int) -> list[Som]:
        return [s for s in sons if c(de) <= s.inicio < c(ate)]

    # clarinetes: dobram o tema grave e depois ficam com as terças e sextas da mão direita
    clarinete.poe(entre(canto, 9, 13) + entre(canto, 15, 17), forca=-2)
    clarinete.poe(toca(entre(canto, 13, 15), 0.6), forca=-2)
    clarinete.poe([s for x, y in ((17, 77), (85, 109), (125, 127)) for s in entre(dentro, x, y) if s.altura >= 60])
    clarinete.poe(entre(canto, 81, 85), forca=-3)
    # flautas: oitava de cima no tutti, uníssono no agudo e um flautim longe na volta do tema
    flauta.poe([s for s in entre(canto, 17, 25)], transpoe=12, forca=-3)
    flauta.poe(entre(canto, 29, 32) + entre(canto, 63, 65) + entre(canto, 71, 73) + entre(canto, 89, 92), forca=-2)
    flauta.poe(entre(canto, 55, 61), transpoe=12, forca=-3)
    flauta.poe(entre(canto, 69, 71) + entre(canto, 73, 75), transpoe=12, forca=-4)
    flauta.poe(entre(canto, 77, 81), transpoe=24, forca=-8)
    flauta.poe([s for s in entre(canto, 93, 105) + entre(canto, 109, 128) if s.altura >= 72], forca=-2)
    # trompetes: vivace e a última volta
    trompete.poe(toca([s for s in entre(canto, 55, 61) if s.altura >= 60], 0.6), forca=-2)
    trompete.poe([s for s in entre(superior(dentro), 109, 128) if s.altura >= 60])
    trompete.poe([Som(s.inicio, s.duracao, s.altura - 12) for x in (45, 105, 121) for s in entre(canto, x, x + 2)], forca=-2)

    # mão esquerda: a nota solta e a mais grave de cada ataque no tempo vão para o baixo, o resto é acorde
    grupos: dict[F, list[Som]] = {}
    for s in esquerda:
        grupos.setdefault(s.inicio, []).append(s)
    for t, notas in sorted(grupos.items()):
        notas.sort(key=lambda s: s.altura)
        no_tempo = t % 1 == 0 or len(notas) == 1 or t % 2 == F(7, 4)
        if no_tempo:
            s = notas[0]
            baixo.poe([Som(t, max(s.duracao, F(3, 4)) if t % 1 == 0 and len(notas) == 1 else s.duracao, s.altura if s.altura < 50 else s.altura - 12)])
        resto = notas[1:] if no_tempo else notas
        compasso = int(t // 2) + 1
        curtas = [Som(s.inicio, min(s.duracao, F(2, 5)) if s.duracao <= F(1, 2) else s.duracao, s.altura) for s in resto]
        if compasso < 17 or 29 <= compasso < 32 or 61 <= compasso < 85 or 89 <= compasso < 92:
            pizz.poe(curtas)
        else:
            trompas.poe(curtas)
            pizz.poe(curtas, forca=-3)
    # vivace em Sol: a partitura só tem o pedal de Sol e Ré na mão esquerda; as trompas batem o acorde da mão direita no contratempo
    for k in range(49, 61):
        trompas.poe([Som(c(k, t), F(1, 3), n) for t in (F(1, 2), F(3, 2)) for n in (55, 59, 62)])
    trompas.poe([Som(c(126), F(4), n) for n in (55, 58, 62)])
    pizz.poe([Som(c(126), F(1), n) for n in (55, 58, 62, 67)])

    baixo.poe([Som(c(126), F(4), 31)])
    for faixa in (clarinete, flauta, trompete, trompas, baixo):  # o último acorde dura o mesmo que a melodia
        faixa.sons = [replace(s, duracao=F(4)) if s.inicio == c(126) else s for s in faixa.sons]

    # percussão
    def bate(k: int, peca: int, tempos, forca: int = 0, dura: F = F(1, 4)) -> None:
        percussao.poe([Som(c(k, t), dura, peca, forca) for t in tempos])

    for k in range(9, 16):
        bate(k, TRIANGULO, (0,), -8, F(1))
    for k in [*range(17, 32), *range(33, 45), *range(85, 92), *range(93, 105), *range(109, 121)]:
        forte = 0 if k >= 109 else -4
        bate(k, BUMBO, (0,), forte)
        bate(k, CAIXA, (F(1, 2), F(3, 2)), forte - 8)
        if k >= 109:
            bate(k, CAIXA, (F(7, 4),), -12)
    for k in range(49, 61):
        bate(k, BUMBO, (0, 1), -2)
        bate(k, CAIXA, (F(1, 2), F(3, 2)), -4)
        bate(k, TRIANGULO, (0, F(1, 2), 1, F(3, 2)), -8)
    for x in (61, 65, 69, 73):
        bate(x, TRIANGULO, (0,), -10, F(2))
        bate(x + 2, BUMBO, (0, 1), -4)
        bate(x + 2, CAIXA, (0, F(1, 2), 1, F(3, 2)), -6)
        bate(x + 3, BUMBO, (0,), -2)
        bate(x + 3, CAIXA, (F(1, 2),), -2)
    for k in range(77, 84):
        bate(k, TRIANGULO, (F(1, 2), F(3, 2)), -12)
    for x in (45, 105, 121):  # os golpes em Ré e a corrida de volta
        bate(x, BUMBO, (0,), 2)
        bate(x + 1, CAIXA, (0, 1), -4)
        bate(x + 2, BUMBO, (0, F(1, 2)), 0)
        bate(x + 3, BUMBO, (0, 1), -2)
    for k, x in ((17, -4), (25, -2), (45, 0), (49, 0), (55, -4), (85, -4), (93, -2), (105, 0), (109, 2), (117, -2), (121, 2), (125, 2), (126, 4)):
        bate(k, PRATO, (0,), x, F(2))
    bate(125, PRATO, (1,), 2, F(1))
    bate(125, BUMBO, (0, 1), 4)
    bate(126, BUMBO, (0,), 6)

    a.tom(c(49), 7, False)
    a.tom(c(77), 7, True)
    for k, tipo, rotulo in [(1, "A", "Tema na corda grave"), (17, "A", "Tema com a orquestra"), (33, "B", "Segunda ideia"), (49, "C", "Vivace em Sol maior"),
                            (61, "BRIDGE", "Para e corre"), (77, "A", "Tema com flautim"), (93, "B", "Segunda ideia, com flautas"),
                            (109, "DROP", "Tudo junto"), (121, "OUTRO", "Final")]:
        a.secao(c(k), tipo, rotulo)
    a.dinamica((0, 74), (c(8), 78), (c(9), 80), (c(13), 72), (c(15), 80), (c(16, 1), 92), (c(17), 90), (c(24), 88), (c(25), 92), (c(27), 100), (c(28), 90),
               (c(29), 74), (c(31), 88), (c(32), 100), (c(33), 90), (c(40), 92), (c(41), 88), (c(44, 1), 62), (c(45), 100), (c(48), 92), (c(49), 98),
               (c(60), 102), (c(61), 64), (c(62, F(3, 2)), 60), (c(63), 98), (c(64, 1), 102), (c(65), 62), (c(66, F(3, 2)), 58), (c(67), 98), (c(68, 1), 100),
               (c(69), 66), (c(70, F(3, 2)), 60), (c(71), 100), (c(72, 1), 104), (c(73), 62), (c(74, F(3, 2)), 56), (c(75), 100), (c(76), 102),
               (c(77), 72), (c(84), 78), (c(85), 88), (c(87), 98), (c(88), 88), (c(89), 74), (c(91), 90), (c(92), 100), (c(93), 94), (c(100), 96),
               (c(101), 90), (c(104, 1), 64), (c(105), 102), (c(108), 96), (c(109), 104), (c(116), 106), (c(117), 98), (c(120, 1), 74), (c(121), 110),
               (c(125), 116), (a.fim, 118))
    for x in (1, 5, 9, 17, 21, 25, 33, 37, 77, 81, 85, 93, 97, 109, 113):
        a.frase(c(x), c(x + 4), 6)

    # o vaivém escrito na fonte: segura até quase parar, ataca em tempo, e o dolce lento contra o vivace
    for x, chega in ((41, 70), (101, 68), (117, 64)):
        a.desliza(c(x), c(x + 4), chega)
        a.andamento(c(x + 4), 138 if x < 117 else 146)
    a.andamento(c(49), 148)
    for x in (61, 65, 69, 73):
        a.andamento(c(x), 76)
        a.desliza(c(x), c(x + 2), 58)
        a.andamento(c(x + 2), 148)
    a.andamento(c(77), 132)
    a.andamento(c(85), 140)
    a.andamento(c(109), 146)
    a.andamento(c(125), 132)
    a.respira(c(9), 0.92)
    a.respira(c(17), 0.85)
    a.respira(c(77), 0.7)
    a.acorde_final(2.3)
    return a
