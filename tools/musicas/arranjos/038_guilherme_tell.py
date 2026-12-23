"""Guilherme Tell, galope final da abertura, inteiro: a chamada das trombetas, o galope e a coda.

A fonte é uma redução para piano. Cada voz dela vai para um naipe, e os sopros e a percussão só dobram o que está escrito.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, corta, menos
from levadas import BUMBO, PRATO

MI, SI = 4, 11


def uma_por_ataque(sons: list[Som]) -> list[Som]:
    """A nota mais grave de cada ataque."""
    vistos: dict[F, Som] = {}
    for s in sorted(sons, key=lambda s: (s.inicio, s.altura)):
        vistos.setdefault(s.inicio, s)
    return list(vistos.values())


def monta() -> Arranjo:
    f = Fonte("038-guilherme-tell")
    c = f.compasso
    a = Arranjo(38, "guilherme-tell", "Guilherme Tell, galope da abertura", "William Tell Overture: Finale", "classicos", tom=(4, False), formula=(4, 4), bpm=156, fonte=f,
                compositor="Gioachino Rossini", ano="1829",
                curiosidade="O galope final virou o tema do Cavaleiro Solitário (The Lone Ranger) no rádio, na TV e no cinema.",
                curiosidade_en="The closing galop became the theme of The Lone Ranger on radio, television and film.")
    a.fim = f.fim
    for k in (46, 50, 76):  # três compassos de dois tempos
        a.formula(c(k), 2, 4)
        a.formula(c(k + 1), 4, 4)
    violinos = a.faixa("MELODY", "violin", "Violinos I", pan=-0.15, reverb=0.25, gainDb=2.0)
    trompetes = a.faixa("COUNTER", "trumpet", "Trompetes", nivel=3, pan=0.1, reverb=0.35)
    cordas = a.faixa("HARMONY", "string-ensemble", "Violinos II e violas", nivel=6, pan=0.25, reverb=0.25)
    flautim = a.faixa("HARMONY", "flute", "Flautas e flautim", nivel=6, pan=-0.3, reverb=0.3)
    trompas = a.faixa("HARMONY", "horn", "Trompas", nivel=7, pan=-0.25, reverb=0.4)
    baixo = a.faixa("BASS", "double-bass", "Violoncelos e contrabaixos", nivel=3, reverb=0.2)
    timpano = a.faixa("EFFECTS", "timpani", "Tímpano", nivel=11, reverb=0.35)
    percussao = a.faixa("DRUMS", "kit-orchestra", "Bumbo e pratos", nivel=-3, reverb=0.35)

    tema = a.melodia(0, a.fim, 0)
    direita, esquerda = f.le(F(0), a.fim, 0), f.le(F(0), a.fim, 1)
    # erro da fonte: nos compassos 81 e 82 o baixo anda em oitavas, mas a de Sol sustenido saiu com Lá embaixo
    esquerda = [replace(s, altura=32) if s.altura == 33 and c(81) <= s.inicio < c(83) else s for s in esquerda]
    recheio = menos(direita, tema)
    levanta = F(7, 2)  # as frases do galope começam na última colcheia do compasso anterior

    # a chamada é dos trompetes, com as trompas por baixo: a dobra dos violinos quase some
    violinos.automatiza("vol", [(F(0), -9.0), (c(6), -9.0), (c(6), -3.0), (c(9), -3.0), (c(9), 0.0), (c(89) + 1, 0.0), (c(89) + 1, -7.0), (c(90), -7.0), (c(90), 0.0)])
    trompetes.poe(corta(tema, c(1), c(9)), forca=10)
    trompas.poe(corta(recheio, c(1), c(9)), forca=4)

    # as cordas: por dentro da mão direita e, na esquerda, o que fica acima do baixo
    graves = [s for s in esquerda if s.altura <= 52 or s.altura <= 57 and s in uma_por_ataque(esquerda)]
    baixo.poe(graves)
    cordas.poe([s for s in recheio if s.inicio >= c(9)] + menos(esquerda, graves))

    # o galope volta sempre com mais gente
    flautim.poe(corta(tema, c(13) + levanta, c(17) + levanta))
    flautim.poe(corta(tema, c(33) + levanta, c(38)))
    flautim.poe(corta(tema, c(46), c(53)), forca=-4)
    flautim.poe(corta(tema, c(61), c(69)), transpoe=12, forca=-4)
    flautim.poe(corta(tema, c(72) + levanta, c(77)), transpoe=12, forca=-2)
    flautim.poe(corta(tema, c(83), c(89)), transpoe=12, forca=-4)
    flautim.poe([s for s in corta(tema, c(94), a.fim - 4) if s.altura >= 60])
    trompetes.poe(corta(tema, c(17) + levanta, c(25) + 2), transpoe=-12)
    trompetes.poe(corta(tema, c(61), c(62) + 2) + corta(tema, c(65), c(66) + 2))
    trompetes.poe(corta(tema, c(68) + levanta, c(77)))
    trompetes.poe(corta(tema, c(81), c(87)))
    trompetes.poe(corta(tema, c(89) + 1, c(98)), forca=2)
    trompetes.poe([s for s in corta(direita, c(100), a.fim) if 64 <= s.altura <= 83])
    # enquanto os violinos trinam, as trompas e depois os trompetes tocam o galope da mão esquerda
    trompas.poe(corta(esquerda, c(25) + levanta, c(27) + levanta), forca=8)
    trompetes.poe(corta(esquerda, c(27) + levanta, c(30)), forca=6)
    for x, y in [(c(17) + levanta, c(25) + 2), (c(38), c(39) + 2), (c(42), c(43) + 2), (c(61), c(62) + 2), (c(65), c(66) + 2), (c(72) + levanta, c(89) + 1), (c(93), a.fim)]:
        trompas.poe([s for s in corta(recheio, x, y) if 52 <= s.altura <= 76])

    # tímpano: as notas Mi e Si do baixo, onde a orquestra toca inteira
    for x, y in [(c(6), c(9)), (c(38), c(39)), (c(42), c(43)), (c(61), c(62)), (c(65), c(66)), (c(73), c(81)), (c(84), c(85)), (c(87), c(90)), (c(94), a.fim)]:
        toques = [s for s in uma_por_ataque(corta(esquerda, x, y)) if s.altura % 12 in (MI, SI) and s.altura < 54]
        timpano.poe([replace(s, altura=40 if s.altura % 12 == MI else 47) for s in toques])
    # bumbo e pratos seguem o baixo nos tempos
    for x, y in [(c(18), c(25) + 2), (c(61), c(62) + 2), (c(65), c(66) + 2), (c(73), c(89) + 1), (c(94), c(98)), (c(100), a.fim)]:
        tempos = [s for s in uma_por_ataque(corta(esquerda, x, y)) if s.inicio.denominator == 1]
        percussao.poe([Som(s.inicio, F(1, 2), BUMBO, 4 if (s.inicio - x) % 2 == 0 else -4) for s in tempos])
    for t in (c(18), c(22), c(61), c(65), c(73), c(83), c(84), c(85), c(86), c(89), c(94), c(100), c(101), c(102)):
        percussao.poe([Som(t, F(2), PRATO, 0)])

    a.acordes(acordes_das_notas(direita + esquerda, F(0), a.fim, F(2)))
    for k, tipo, rotulo in [(1, "INTRO", "A trombeta chama"), (10, "A", "O galope"), (18, "B", "Corrida em tom menor"), (26, "BUILD", "Trompas e trompetes ao longe"),
                            (30, "A", "O galope volta"), (38, "C", "A festa"), (46, "BRIDGE", "As cordas correm baixinho"), (61, "C", "A festa outra vez"),
                            (69, "A", "O galope com todos"), (77, "BUILD", "Subindo"), (83, "DROP", "Reviravolta"), (89, "BREAK", "Chamada e eco"), (94, "OUTRO", "A chegada")]:
        a.secao(c(k), tipo, rotulo)
    a.dinamica((0, 98), (c(6), 94), (c(8), 102), (c(9), 90), (c(9), 64), (c(13), 68), (c(13) + levanta, 78), (c(17) + levanta, 82), (c(17) + levanta, 96), (c(25) + 2, 98),
               (c(25) + 2, 62), (c(27) + levanta, 66), (c(29) + 2, 80), (c(29) + levanta, 66), (c(33), 70), (c(33) + levanta, 80), (c(37), 84), (c(38), 98), (c(39) + 2, 94),
               (c(39) + 2, 72), (c(42), 76), (c(42), 98), (c(43) + 2, 94), (c(43) + 2, 72), (c(46), 66), (c(51), 58), (c(53), 60), (c(57), 64), (c(60), 82), (c(61), 102),
               (c(62) + 2, 98), (c(62) + 2, 76), (c(65), 80), (c(65), 102), (c(66) + 2, 98), (c(66) + 2, 76), (c(68) + levanta, 78), (c(68) + levanta, 90), (c(72) + levanta, 94),
               (c(72) + levanta, 106), (c(77), 104), (c(77), 92), (c(83), 106), (c(86), 110), (c(87), 104), (c(89), 108), (c(89) + 1, 90), (c(90), 88), (c(91), 92),
               (c(92), 70), (c(93), 100), (c(94), 106), (c(98) - F(1, 2), 110), (c(98), 74), (c(100), 108), (c(102), 116), (a.fim, 114))
    for x, y in [(10, 12), (12, 14), (14, 16), (16, 18), (18, 20), (20, 22), (22, 24), (30, 32), (32, 34), (34, 36), (36, 38), (47, 49), (51, 53), (53, 55), (55, 57),
                 (57, 59), (59, 61), (69, 71), (71, 73), (73, 75), (83, 85), (85, 87), (87, 89)]:
        a.frase(c(x), c(y), 5)

    a.andamento(c(8), 120)  # a orquestra segura o acorde antes do galope
    a.andamento(c(9), 156)
    a.respira(c(93), 0.9)
    a.andamento(c(94), 162)
    a.desliza(c(101), c(102), 120)
    return a
