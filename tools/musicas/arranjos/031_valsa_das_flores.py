"""Valsa das Flores: o tema das trompas, a melodia dos violinos, o meio em Sol e a coda, com cortes só entre frases.

Tudo vem da redução a quatro mãos de Eduard Langer. As duas partes do meio têm compassos quebrados na cadência da harpa,
que não entra aqui, e ficam numeradas dois compassos à frente das outras: `Partitura` alinha as quatro pelo número da
parte de cima. Conferido compasso a compasso contra o baixo.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, menos, move, progressao, superior
from levadas import BUMBO, CAIXA, PRATO, TRIANGULO, sem_choques

# compassos da fonte: (de, até, onde começa na música)
BLOCOS = [(34, 90, 1), (141, 150, 57), (212, 242, 66), (278, 285, 96), (309, 340, 103)]
FIM = 135

# quem tem a melodia: (compasso, tempo) de início e de fim, parte e oitava
CANTO = [((38, 0), (50, 0), 1, 0), ((50, 0), (52, 0), 0, 0), ((52, 0), (64, 0), 1, 0), ((64, 0), (89, 1), 0, 0), ((89, 1), (90, 0), 1, 0),
         ((141, 0), (150, 0), 0, 0), ((212, 0), (220, 0), 0, 0), ((220, 0), (223, 0), 1, 0), ((223, 0), (226, 0), 2, 12),
         ((226, 0), (241, 0), 1, 0), ((241, 0), (242, 0), 0, 0), ((278, 0), (285, 0), 0, 0), ((309, 0), (340, 0), 0, 0)]


def c(k: int, tempo=0) -> F:
    return F(3 * (k - 1)) + F(tempo)


def onde(k: int) -> int:
    """O compasso da música em que cai o compasso k da fonte."""
    return next(em + k - de for de, ate, em in BLOCOS if de <= k < ate)


def no(k: int, tempo=0) -> F:
    return c(onde(k), tempo)


class Partitura:
    """As quatro partes lidas pelo mesmo número de compasso."""

    def __init__(self, fonte: Fonte):
        self.fonte = fonte
        self.comeco = []
        for p, parte in enumerate(fonte._partes):
            avanco = 2 if p in (1, 2) else 0
            self.comeco.append({m.number - avanco: F(m.getOffsetBySite(parte)) for m in parte.getElementsByClass("Measure")})

    def t(self, parte: int, k: int, tempo=0) -> F:
        return self.comeco[parte].get(k, self.comeco[parte].get(k - 1, F(0)) + 3) + F(tempo)

    def le(self, parte: int, de: int, ate: int) -> list[Som]:
        """As notas dos compassos [de, até) da fonte, já no lugar que ocupam na música."""
        return [s for k in range(de, ate) for s in move(self.fonte.le(self.t(parte, k), self.t(parte, k) + 3, parte), no(k))]


def por_ataque(sons: list[Som]) -> list[list[Som]]:
    grupos: dict[F, list[Som]] = {}
    for s in sons:
        grupos.setdefault(s.inicio, []).append(s)
    return [sorted(v, key=lambda s: s.altura) for _, v in sorted(grupos.items())]


def monta() -> Arranjo:
    f = Fonte("031-valsa-das-flores")
    p = Partitura(f)
    a = Arranjo(31, "valsa-das-flores", "Valsa das Flores", "Waltz of the Flowers", "classicos", tom=(2, False), formula=(3, 4), bpm=172, fonte=f,
                compositor=("Piotr Ilitch Tchaikovsky", "Pyotr Ilyich Tchaikovsky"), ano="1892",
                curiosidade="A valsa foi ouvida em concerto antes do balé: a suíte estreou em março de 1892, e quase todos os números "
                            "foram bisados.",
                curiosidade_en="The waltz was heard in concert before the ballet: the suite premiered in March 1892, and almost every "
                               "number was encored.")
    a.fim = c(FIM)
    a.faixa("MELODY", "violin", "Violinos", pan=-0.2, reverb=0.3)
    trompas = a.faixa("COUNTER", "horn", "Trompas", nivel=7, gainDb=2, pan=0.3, reverb=0.35)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinetes", nivel=5, pan=0.15, reverb=0.3)
    flauta = a.faixa("COUNTER", "flute", "Flautas", nivel=5, pan=-0.35, reverb=0.3)
    cordas = a.faixa("HARMONY", "string-ensemble", "Violas e violoncelos", nivel=4, pan=0.1, reverb=0.3)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa", nivel=4, pan=-0.3, reverb=0.35)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixos", nivel=1, reverb=0.2)
    percussao = a.faixa("DRUMS", "kit-orchestra", "Triângulo, bumbo, caixa e pratos", nivel=-3, reverb=0.3)

    canto = []
    for (k, t), (ate, t_ate), parte, oitava in CANTO:
        canto += a.melodia(p.t(parte, k, t), p.t(parte, ate, t_ate), no(k, t), partes_=parte, transpoe=oitava)
    a.fermata(F(4))
    # na primeira vez quem canta é o quarteto de trompas: os violinos só acompanham o contorno; na repetição eles aparecem
    mel = a.faixas[0]
    mel.sons = [replace(s, forca=s.forca - 16) if no(38) <= s.inicio < no(45) else s for s in mel.sons]

    def entre(sons: list[Som], de: int, ate: int) -> list[Som]:
        """Pelos compassos da fonte, dentro de um bloco só."""
        return [s for s in sons if no(de) <= s.inicio < no(ate - 1) + 3]

    partes = [[s for de, ate, _ in BLOCOS for s in p.le(parte, de, ate)] for parte in range(4)]
    dentro = menos(partes[0], superior(partes[0]))

    # o quarteto das trompas: a melodia da parte 1 com a voz grave que a parte 2 segura
    quarteto = [(38, 42), (42, 45), (54, 58), (58, 61), (226, 230), (230, 233)]
    for de, ate in quarteto:
        trompas.poe(entre(partes[1], de, ate), forca=9 if de < 54 else 3)
        for notas in por_ataque(entre(partes[2], de, ate)):
            tempo = notas[0].inicio % 3
            junto = [s for s in notas if s.duracao > 1 or s.duracao < 1 or tempo == 0]
            trompas.poe(junto)
            harpa.poe([s for s in notas if s not in junto])
        # a harpa responde na nota comprida
        if ate - de == 4:
            for j, n in enumerate((62, 66, 69, 74, 78, 81, 78, 74, 69, 66)):
                harpa.poe([Som(no(de + 2, 1) + F(j, 2), F(1), n, -2)])

    # os clarinetes respondem às trompas e fazem a segunda voz dos violinos
    clarinete.poe(entre(canto, 45, 54) + entre(canto, 61, 70) + entre(canto, 233, 242), forca=2)
    flauta.poe([s for s in entre(superior(partes[0]), 226, 242)], forca=-1)
    flauta.poe(entre(canto, 66, 70), forca=-3)
    for de, ate in ((78, 89), (141, 150), (212, 220), (278, 285), (309, 340)):
        flauta.poe([s for s in entre(canto, de, ate) if s.altura >= 60], forca=-1 if de != 78 else -4)

    for de, ate in ((45, 54), (61, 90), (141, 150), (212, 226), (233, 242), (278, 285), (309, 340)):
        coda = de >= 278
        clarinete.poe([s for s in entre(dentro, de, ate) if s.altura >= 60], forca=-3)
        for notas in por_ataque(entre(partes[1], de, ate)):
            if (notas[0].inicio, notas[-1].altura) in {(s.inicio, s.altura) for s in canto}:
                continue
            if 212 <= de < 226:
                harpa.poe(notas)
            elif len(notas) == 1 and notas[0].duracao <= F(1, 2):
                clarinete.poe(notas, forca=-2)
            elif notas[0].duracao < F(1, 3):
                clarinete.poe(notas[-1:], forca=-3)
            else:
                cordas.poe(notas)
        for notas in por_ataque(entre(partes[2], de, ate)):
            tempo = notas[0].inicio % 3
            if (notas[0].inicio, notas[-1].altura + 12) in {(s.inicio, s.altura) for s in canto} and de == 212:
                trompas.poe(notas)
            elif coda:
                trompas.poe(notas, forca=-2)
            elif len(notas) == 1 and notas[0].duracao <= F(1, 2):
                (clarinete if de == 212 else trompas).poe(notas, forca=-3)
            elif tempo in (1, 2) and de != 212:
                harpa.poe(notas)
            else:
                cordas.poe(notas)

    # parte 3: a nota grave para os contrabaixos, os acordes para as cordas e a harpa
    for notas in por_ataque(partes[3]):
        grave = notas[0]
        if len(notas) >= 2 and grave.altura >= 50:
            cordas.poe(notas)
            harpa.poe(notas, transpoe=12)
            continue
        altura = grave.altura
        while altura < 33:
            altura += 12
        while altura > 50:
            altura -= 12
        sozinha = not any(0 < s.inicio - grave.inicio < 1 for s in partes[3])
        baixo.poe([Som(grave.inicio, max(grave.duracao, F(1)) if sozinha else grave.duracao, altura)])
        cordas.poe([s for s in notas[1:] if (s.altura - grave.altura) % 12], forca=-2)

    # abertura: a harpa abre dois compassos sobre o Ré e as cordas começam a girar
    for j, n in enumerate((50, 54, 57, 62, 66, 69, 74, 78, 81, 86, 81, 78)):
        harpa.poe([Som(F(j, 2), F(3, 2), n, 4 if j % 6 == 0 else 0)])
    for k in (36, 37):
        harpa.poe(entre(partes[2], k, k + 1))
        cordas.poe(entre(partes[2], k, k + 1), forca=-4)

    # na valsa em Sol a fonte só tem o canto, o contracanto e o baixo: a harpa completa o segundo e o terceiro tempos
    meio = progressao("D7/F# | D7 | G | Em | Am | A7 | D7 | G/B", F(3), no(142))
    for t, acorde in meio:
        batidas = [Som(t + b, F(3, 4), n, -2 * (b == 2)) for b in (1, 2) for n in range(57, 69) if n % 12 in acorde.classes]
        harpa.poe(sem_choques(batidas, canto))

    ultimo = no(339)
    for faixa in (flauta, clarinete, trompas, cordas, baixo):  # o último acorde dura o mesmo que a melodia
        faixa.sons = [replace(s, duracao=F(4)) if s.inicio == ultimo else s for s in faixa.sons]
    harpa.poe([Som(ultimo + F(j, 6), F(4) - F(j, 6), n, 6) for j, n in enumerate((38, 45, 50, 54, 57, 62, 66, 69, 74, 78, 81, 86))])

    # cada faixa com uma nota de cada altura por ataque
    for faixa in (trompas, clarinete, flauta, cordas, harpa):
        unicas: dict[tuple[F, int], Som] = {}
        for s in faixa.sons:
            velha = unicas.get((s.inicio, s.altura))
            unicas[(s.inicio, s.altura)] = s if velha is None or s.duracao > velha.duracao else velha
        faixa.sons = list(unicas.values())

    tudo = partes[0] + partes[1] + partes[2] + partes[3]
    a.acordes([x for x in acordes_das_notas(tudo, F(0), no(309), F(3)) if not no(142) <= x[0] < no(149) + 3] + meio)
    a.acordes(acordes_das_notas(tudo, no(309), no(339) + 3, F(1)))

    # percussão
    def bate(k: int, peca: int, tempos, forca: int = 0, dura: F = F(1, 4)) -> None:
        percussao.poe([Som(no(k, t), dura, peca, forca) for t in tempos])

    for k in range(54, 69, 2):
        bate(k, TRIANGULO, (0,), -8, F(2))
    for k in [*range(70, 88), *range(212, 218)]:
        bate(k, BUMBO, (0,), -8)
        bate(k, TRIANGULO, (1, 2), -12)
    for k in range(226, 241, 2):
        bate(k, TRIANGULO, (0,), -6, F(2))
    for k in [*range(278, 285), *range(310, 338)]:
        bate(k, BUMBO, (0,), 0)
        bate(k, CAIXA, (1, 2), -8)
    for k, x in ((70, -6), (78, -8), (86, -4), (212, -6), (278, 4), (282, 2), (310, 2), (314, 0), (318, 0), (326, 4), (328, 0), (330, 0), (332, 2), (336, 4), (339, 6)):
        bate(k, PRATO, (0,), x, F(3))
    for k in (241, 309, 325):
        percussao.poe([Som(no(k, F(j, 4)), F(1, 4), CAIXA, -24 + 2 * j) for j in range(12)])
    bate(338, BUMBO, (0, 1, 2), 2)
    bate(338, CAIXA, (0, 1, 2), 0)
    bate(339, BUMBO, (0,), 6)

    a.tom(no(142), 7, False)
    a.tom(no(216), 2, False)
    for k, tipo, rotulo in [(34, "INTRO", "A harpa abre"), (38, "A", "As trompas"), (54, "A", "As trompas de novo"), (70, "B", "Os violinos"),
                            (141, "C", "Valsa em Sol"), (212, "C", "Sol com harpa"), (226, "A", "Trompas e flautas"), (278, "DROP", "A orquestra inteira"),
                            (326, "OUTRO", "Final")]:
        a.secao(no(k), tipo, rotulo)
    a.dinamica((0, 62), (no(38), 70), (no(53), 74), (no(54), 76), (no(61), 78), (no(69), 90), (no(70), 88), (no(77), 90), (no(84), 94), (no(86), 104),
               (no(88), 96), (no(89, 1), 78), (no(141), 80), (no(149), 82), (no(212), 90), (no(217), 88), (no(222), 72), (no(225), 66), (no(226), 74),
               (no(237), 82), (no(240), 86), (no(241, 2), 104), (no(278), 108), (no(284), 100), (no(309), 100), (no(310), 106), (no(318), 100),
               (no(320), 88), (no(325), 104), (no(326), 110), (no(328), 98), (no(332), 102), (no(336), 112), (a.fim, 118))
    for x, y in [(38, 42), (42, 46), (46, 50), (50, 54), (54, 58), (58, 62), (62, 66), (66, 70), (70, 74), (74, 78), (78, 82), (82, 86), (142, 146),
                 (146, 150), (212, 216), (226, 230), (230, 234), (234, 238), (278, 282), (310, 314), (314, 318)]:
        a.frase(no(x), no(y - 1) + 3, 6)

    a.andamento(no(70), 182)
    a.andamento(no(141), 176)
    a.andamento(no(212), 182)
    a.desliza(no(218), no(226), 166)
    a.andamento(no(226), 172)
    a.andamento(no(278), 184)
    a.desliza(no(310), no(336), 202)
    a.andamento(no(337), 184)
    a.desliza(no(337), no(339), 150)
    for k, fator in ((38, 0.88), (54, 0.86), (70, 0.84), (141, 0.86), (226, 0.8), (278, 0.82)):
        a.respira(no(k), fator, F(2))
    a.acorde_final(2.4)
    return a
