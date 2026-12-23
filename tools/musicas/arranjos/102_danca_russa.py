"""Dança Russa (Trepak): a peça inteira, sem corte e sem repetição a mais.

Tudo vem da redução para piano a três mãos. Nos compassos 2 e 10 ela esqueceu a última colcheia, que vem da partitura
orquestral (b.abc). No meio, a melodia está nos graves (partes 1 e 2 se revezam) e os violinos a tocam na corda Sol.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, menos, progressao, superior, toca
from levadas import BUMBO, CAIXA, PANDEIRO, PRATO, TRIANGULO

# quem canta em cada compasso do meio: (de, até, parte, oitava)
GRAVES = [(33, 34, 1, 12), (34, 35, 2, 0), (35, 36, 1, 12), (36, 37, 2, 0), (37, 39, 1, 12), (39, 41, 2, 0),
          (41, 42, 1, 12), (42, 43, 2, 0), (43, 44, 1, 12), (44, 45, 2, 0), (45, 47, 1, 12), (47, 49, 2, 0)]
FRASE = "G | Am G/B C % | G | Em D/F# G % | D7 G | D7"
MEIO = "D | Em/B Em | A7 | F#m Bm | Em7 F#m | Em/G G#m7b5"
GIRO = "D7/C Em/B | D/A D7/C | G/D D7/C | Em/B G/D"
HARMONIA = (f"{FRASE} | G | D7 | {FRASE} | G D7 | Am C G % | {FRASE} | G | D7 | {FRASE} | G D7 | G/B D7 G % | {MEIO} | A7 | D/F# A7 | {MEIO} | A7 | A7/C# D | "
            "Cm G % % | G % % D | Cm G % % | G % % D | Cm G % D | Cm G % D | Cm D Cm D | Cm D % % | "
            f"G | Am G/B C % | G | Em D/F# G % | D7/C Em/B | D/A D7/C | G/D Em/B | D7/C Em/B D7/C % | G | Am G/B C % | G | Em D/F# G % | {GIRO} | {GIRO} | "
            "D7/C D7/A | G Em/B | D7/C D7/A | G Em/B | D7/C Em/B | D7/C Em/B | D7/C Em/B | D7/C G/B G %")


def c(k: int, tempo=0) -> F:
    return F(2 * (k - 1)) + F(tempo)


def monta() -> Arranjo:
    f, orquestra = Fonte("102-danca-russa"), Fonte("102-danca-russa", "b.abc")
    a = Arranjo(102, "danca-russa", "Dança Russa (Trepak)", "Russian Dance (Trepak)", "classicos", tom=(7, False), formula=(2, 4), bpm=156, fonte=f,
                compositor=("Piotr Ilitch Tchaikovsky", "Pyotr Ilyich Tchaikovsky"), ano="1892",
                curiosidade="O trepak é uma dança popular russa e ucraniana. Em muitas montagens do balé, quem o dança são bengalas "
                            "doces.",
                curiosidade_en="The trepak is a Russian and Ukrainian folk dance. In many stagings of the ballet, candy canes dance it.")
    a.fim = c(86)
    a.faixa("MELODY", "violin", "Violinos", gainDb=1, pan=-0.2, reverb=0.2)
    flauta = a.faixa("COUNTER", "flute", "Flautas", nivel=5, pan=-0.4, reverb=0.25)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinetes", nivel=5, pan=0.15, reverb=0.2)
    trompete = a.faixa("COUNTER", "trumpet", "Trompetes", nivel=2, pan=0.4, reverb=0.25)
    trompas = a.faixa("HARMONY", "horn", "Trompas", nivel=5, pan=0.3, reverb=0.25)
    fagote = a.faixa("COUNTER", "bassoon", "Fagotes", nivel=3, pan=0.05, reverb=0.2)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixos", nivel=3, reverb=0.15)
    percussao = a.faixa("DRUMS", "kit-orchestra", "Pandeiro, bumbo, caixa e pratos", reverb=0.25)

    canto = []
    for de, ate, compasso_b in ((1, 2, 0), (2, 3, 2), (3, 10, 0), (10, 11, 2), (11, 33, 0)):
        if compasso_b:
            canto += a.melodia(orquestra.compasso(2), orquestra.compasso(3), c(de), fonte=orquestra)
        else:
            canto += a.melodia(c(de), c(ate), c(de))
    for de, ate, parte, oitava in GRAVES:
        canto += a.melodia(c(de), c(ate), c(de), partes_=parte, transpoe=oitava)
    canto += a.melodia(c(49), c(85), c(49))
    a.fermata(F(3))
    a.acordes(progressao(HARMONIA, F(2)))

    direita = f.le(F(0), f.fim, 0)
    dentro = menos(direita, superior(direita))
    esquerda = f.le(F(0), f.fim, [1, 2])

    def entre(sons: list[Som], de: int, ate: int) -> list[Som]:
        return [s for s in sons if c(de) <= s.inicio < c(ate)]

    # sopros: o clarinete dá o ataque do tema, a flauta entra na repetição e as segundas vozes vão chegando
    clarinete.poe(entre(canto, 1, 17), forca=-2)
    clarinete.poe([s for x, y in ((17, 33), (49, 85)) for s in entre(dentro, x, y) if s.altura >= 60])
    flauta.poe([s for s in entre(canto, 9, 16) if s.altura <= 83], transpoe=12, forca=-3)
    flauta.poe([s for x, y in ((16, 33), (49, 85)) for s in entre(canto, x, y) if s.altura >= 72], forca=-1)
    segunda = superior(dentro)
    trompete.poe([s for x, y in ((17, 33), (49, 57)) for s in entre(segunda, x, y) if s.altura - 12 >= 54], transpoe=-12)
    trompete.poe(entre(superior(f.le(F(0), f.fim, 1)), 57, 85), forca=1)
    # no meio, os sopros batem as oitavas alternadas; na segunda vez as trompas cantam com os violinos
    alternadas = [s for s in entre(direita, 33, 49)]
    clarinete.poe(toca([s for s in alternadas if s.inicio % 1 == 0], 0.7), forca=-9)
    flauta.poe(toca([s for s in alternadas if s.inicio % 1 != 0], 0.7), forca=-9)
    fagote.poe(entre(canto, 33, 41), transpoe=-12, forca=3)
    fagote.poe(entre(canto, 41, 49), transpoe=-12, forca=3)
    trompas.poe(entre(canto, 41, 49), forca=9)

    # mão esquerda e terceira mão: a nota grave para os baixos, o acorde para as trompas, a linha solta para os fagotes
    grupos: dict[F, dict[int, F]] = {}
    for s in esquerda:
        grupos.setdefault(s.inicio, {})[s.altura] = s.duracao
    for t, notas in sorted(grupos.items()):
        k = int(t // 2) + 1
        if 33 <= k < 53:
            continue
        grave = min(notas)
        nota = grave
        while nota > 50:
            nota -= 12
        baixo.poe([Som(t, notas[grave], nota)])
        outras = [n for n in sorted(notas) if n != grave]
        if len(notas) == 1:
            fagote.poe([Som(t, notas[n], n) for n in notas if n <= 74])
        else:
            vozes = sorted({n + 12 if n < 50 else n for n in outras})
            trompas.poe([Som(t, notas.get(n, notas.get(n - 12)), n) for n in vozes[-3:]])
            if k >= 17:
                fagote.poe([Som(t, notas[n], n) for n in outras if 43 <= n <= 62][:2], forca=-3)
    baixo.poe(entre(f.le(F(0), f.fim, 1), 33, 49))
    # nos golpes, a linha escrita na parte 1 fica com os fagotes e o Sol-Ré dos tímpanos (parte 2) com os contrabaixos
    linha, timpanos = entre(f.le(F(0), f.fim, 1), 49, 53), entre(f.le(F(0), f.fim, 2), 49, 53)
    acordes = [s for s in linha if sum(o.inicio == s.inicio for o in linha) > 1]
    fagote.poe(menos(linha, acordes))
    baixo.poe([s for s in timpanos if s.altura <= 43])
    baixo.poe([s for s in acordes if s.altura in (38, 48)])
    trompas.poe([replace(s, altura=s.altura + 12) for s in acordes if s.altura < 60])
    for faixa in (flauta, clarinete, trompete, trompas, fagote, baixo):  # o último acorde dura o mesmo que a melodia
        faixa.sons = [replace(s, duracao=F(3)) if s.inicio == c(84, 1) else s for s in faixa.sons]

    # percussão: o pandeiro marca o trepak, e os pratos só os começos de frase e os golpes
    def bate(k: int, peca: int, tempos, forca: int = 0, dura: F = F(1, 4)) -> None:
        percussao.poe([Som(c(k, t), dura, peca, forca) for t in tempos])

    meio, colcheias = F(1, 2), (0, F(1, 2), 1, F(3, 2))
    for x in (1, 9, 17, 25, 57, 65):
        forte = -4 if x < 17 else 0 if x < 57 else 3
        for k in (x, x + 2):  # acorde seco e o eco do tema
            bate(k, BUMBO, (0,), forte + 2)
            bate(k, PANDEIRO, (0, meio, F(3, 4), 1, F(3, 2)), forte - 2)
        bate(x, PRATO, (0,), forte, F(1))
        for k in (x + 1, x + 3):
            bate(k, PANDEIRO, colcheias, forte - 4)
    for k in [*range(5, 9), *range(13, 17), *range(21, 25), *range(29, 33), *range(61, 65), *range(69, 84)]:
        forte = -8 if k < 17 else -4 if k < 33 else 0 if k < 69 else 1
        bate(k, BUMBO, (0, 1), forte)
        bate(k, PANDEIRO, (meio, F(3, 2)), forte)
        if k >= 21:
            bate(k, CAIXA, (meio, F(3, 2)), forte - 4)
        if k >= 77:
            bate(k, CAIXA, (F(3, 4), F(7, 4)), forte - 8)
    for k in range(33, 49):
        bate(k, TRIANGULO if k < 41 else PANDEIRO, (meio, F(3, 2)), -10 if k < 41 else -6)
    for s in entre(direita, 48, 57):  # um golpe em cada acorde cheio
        if sum(o.inicio == s.inicio for o in direita) >= 3 and s.altura == max(o.altura for o in direita if o.inicio == s.inicio):
            percussao.poe([Som(s.inicio, F(1, 2), BUMBO, 0), Som(s.inicio, F(1, 4), CAIXA, 0)])
    for k, t in ((49, 0), (51, 0), (53, 0), (55, 0), (56, 0), (73, 0), (77, 0), (81, 0)):
        bate(k, PRATO, (t,), -2, F(1))
    percussao.poe([Som(c(56, F(3, 2) + F(i, 6)), F(1, 6), CAIXA, -4 + 3 * i) for i in range(3)])
    bate(84, BUMBO, (0, 1), 6)
    bate(84, PANDEIRO, colcheias[:3], 2)
    bate(84, CAIXA, colcheias[:3], 0)
    bate(84, PRATO, (1,), 6, F(3))

    a.tom(c(33), 2, False)
    a.tom(c(49), 7, False)
    for k, tipo, rotulo in [(1, "A", "Trepak"), (17, "A", "Orquestra cheia"), (33, "B", "O tema nos graves"), (41, "B", "Com as trompas"),
                            (49, "BUILD", "Golpes"), (57, "DROP", "Trepak de volta"), (73, "OUTRO", "Cada vez mais rápido")]:
        a.secao(c(k), tipo, rotulo)
    a.dinamica((0, 92), (c(5), 76), (c(8), 82), (c(9), 94), (c(13), 80), (c(16), 90), (c(17), 102), (c(21), 94), (c(24), 98), (c(25), 104), (c(29), 96),
               (c(33), 98), (c(33), 84), (c(40), 86), (c(41), 92), (c(48), 96), (c(49), 104), (c(52), 100), (c(56), 110), (c(57), 108), (c(65), 108),
               (c(69), 102), (c(77), 106), (c(84), 116), (a.fim, 118))
    for x in (1, 9, 17, 25, 33, 37, 41, 45, 57, 65):
        a.frase(c(x), c(x + 4), 5)

    # um pouco menos que os 168 da partitura no começo, para sobrar corrida no fim
    a.andamento(c(17), 158)
    a.andamento(c(33), 150)
    a.desliza(c(33), c(49), 158)
    a.andamento(c(57), 162)
    a.desliza(c(65), c(83), 186)
    a.andamento(c(84), 176)
    a.andamento(c(84, 1), 120)
    a.respira(c(33), 0.8)
    a.respira(c(57), 0.85)
    a.acorde_final(2.1)
    return a
