"""Marcha Fúnebre da Sonata nº 2, para banda de sopros, sinos, tímpanos e harpa, como num cortejo de rua.

Marcha (c. 1 a 20 e 29 a 30), a primeira parte do trio (31 a 37 e 55) e a volta já no trecho forte (66 a 75, 84 e 85).
Ficam de fora só repetições e a parte do meio do trio, para caber em três minutos sem correr.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, ataques, corta, menos, monta_trechos, progressao, toca
from levadas import camada, sem_choques

# (primeiro e último compasso na partitura, primeiro compasso na música)
BLOCOS = [(1, 20, 1), (29, 37, 21), (55, 55, 30), (66, 75, 31), (84, 85, 41)]

CLIMAX = "Db Db Db Ab | Fm/Ab Ab7 Ab7 Ab7 | Bbm Bbm Bbm/Db Bbm/F | Edim/F Edim/F F F | Ab7 Ab7 Db Db | F7 F7 Gb Bbm/F |"
PASSO = "Bbm Gb/Db Bbm Gb/Db |"
HARMONIA = (PASSO * 13 + "Bbm Gb/Db Bbm Ab7 |" + CLIMAX + PASSO + "Bbm Gb/Db Bbm Ab7 |"
            + "Db | Ab7/Eb | Ab7 | Db | Db Bb7 | Ebm Ebm/Gb | Gdim Ab7 | Ab7 Db |"
            + PASSO * 3 + "Bbm Gb/Db Bbm Ab7 |" + CLIMAX + PASSO + "Bbm Gb/Db Bbm Bbm")


def c(k: int) -> F:
    """Começo do compasso k da música."""
    return F(4 * (k - 1))


def monta() -> Arranjo:
    f = Fonte("028-marcha-funebre")
    a = Arranjo(28, "marcha-funebre", "Marcha Fúnebre (Sonata nº 2)", "Funeral March (Sonata No. 2)", "classicos", tom=(10, True), formula=(4, 4),
                bpm=57, fonte=f, compositor="Frédéric Chopin", ano="1839",
                curiosidade="A marcha foi tocada no enterro do próprio Chopin, em 1849, em versão para orquestra.",
                curiosidade_en="The march was played at Chopin's own funeral, in 1849, in an orchestral version.")
    a.fim = c(43)
    mel = a.faixa("MELODY", "clarinet", "Clarinetes", pan=-0.15, reverb=0.35)
    trompas = a.faixa("COUNTER", "horn", "Trompas", nivel=5, pan=0.25, reverb=0.4)
    trompetes = a.faixa("COUNTER", "trumpet", "Trompetes", nivel=1, pan=0.35, reverb=0.35)
    trombones = a.faixa("HARMONY", "trombone", "Trombones", nivel=2, pan=-0.3, reverb=0.35)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa", nivel=6, pan=-0.2, reverb=0.4)
    tuba = a.faixa("BASS", "tuba", "Tuba", nivel=-2, reverb=0.3)
    timpanos = a.faixa("EFFECTS", "timpani", "Tímpanos", nivel=2, pan=0.1, reverb=0.45)
    sinos = a.faixa("EFFECTS", "tubular-bells", "Sinos", nivel=0, pan=0.4, reverb=0.6)

    trechos = [(c(de), c(ate + 1), c(em)) for de, ate, em in BLOCOS]
    for de, ate, em in trechos:
        a.melodia(de, ate, em)
    tema = list(mel.sons)
    direita, esquerda = monta_trechos(f, trechos, 0), monta_trechos(f, trechos, 1)
    trio = lambda s: c(23) <= s.inicio < c(31)
    forte = lambda s: c(11) <= s.inicio < c(13) or c(15) <= s.inicio < c(19) or c(31) <= s.inicio < c(33) or c(35) <= s.inicio < c(39)

    # as trompas dobram o canto: em uníssono no grave e, onde a mão direita toca em oitavas, na oitava de baixo
    em_oitavas = lambda s: c(11) <= s.inicio < c(19) or c(31) <= s.inicio < c(39)
    em_cena = {(s.inicio, s.altura) for s in direita if em_oitavas(s)}
    dobra = [replace(s, altura=s.altura - 12) if (s.inicio, s.altura - 12) in em_cena else s for s in tema if not trio(s)]
    trompas.poe([s for s in dobra if s.altura <= 77])
    internas = [s for s in menos(menos(direita, tema), dobra) if not trio(s)]
    trompetes.poe([s for s in internas if forte(s) and 54 <= s.altura <= 86])
    trombones.poe([s for s in internas if not forte(s) and 40 <= s.altura <= 72])

    # a mão esquerda: baixo na tuba, o resto nos trombones. A primeira edição alemã escreve Sol bemol no segundo trinado do
    # baixo, mas as notinhas de preparo (Mi, Fá) e a segunda fonte pedem Fá
    marcha = [s for s in esquerda if not trio(s)]
    trinados = [c(19), c(20), c(39), c(40)]
    marcha = [replace(s, altura=41) if s.inicio in trinados and s.altura == 42 else s for s in marcha]
    graves = [s if s.altura >= 28 else replace(s, altura=s.altura + 12) for s in ataques(marcha) if s.altura <= 49]
    trombones.poe(toca([s for s in menos(marcha, graves) if 41 <= s.altura <= 72], 0.9))
    solene = lambda s: c(15) <= s.inicio < c(21) or c(35) <= s.inicio < c(41)
    segura = [replace(s, duracao=min([g.inicio for g in graves if g.inicio > s.inicio] + [a.fim]) - s.inicio) if solene(s) else s for s in graves]
    tuba.poe([s if solene(s) else toca([s], 0.85)[0] for s in segura])

    # no trio, só a harpa sob o clarinete; na segunda metade as trompas seguram o acorde e a tuba pisa de leve
    harpa.poe([replace(s, duracao=F(2) - s.inicio % 2) for s in esquerda if trio(s)])
    harmonia = a.acordes(progressao(HARMONIA, F(4)))
    trompas.poe(sem_choques(camada(harmonia, c(27), c(30) + 3, (51, 65), vozes=2), tema), forca=-8)
    tuba.poe([replace(s, duracao=F(2)) for s in esquerda if c(27) <= s.inicio < c(31) and s.inicio % 2 == 0 and s.altura <= 48], forca=-6)

    # tímpanos: o passo do cortejo, com as notas do próprio baixo, e rufo onde a partitura tem trinado
    figura = F(1, 12)
    rufo = lambda t, dura, altura, forca=0: [Som(t + k * figura, figura, altura, forca if k == 0 else forca - 10) for k in range(int(dura / figura))]
    for k in [*range(1, 15), 21, 22, *range(31, 35), 41]:
        batidas = [(0, 46), (1, 49), (2, 46), (3, 49)] if k > 30 else [(0, 46), (2, 46)]
        timpanos.poe([Som(c(k) + t, F(1), altura, 0 if t % 2 == 0 else -6) for t, altura in batidas if (k, t) not in ((14, 3), (22, 3), (34, 3))])
    for t in trinados:
        timpanos.poe(rufo(t, F(2), 44 if t in (c(19), c(39)) else 41, 2))
    for k in (15, 35):
        timpanos.poe([Som(c(k), F(1), 49, 6), Som(c(k + 1), F(1), 44, 6), Som(c(k + 2), F(1), 46, 6), Som(c(k + 2) + 2, F(1), 49, 6), Som(c(k + 3), F(1), 41, 6)])
    timpanos.poe(rufo(c(34) + 3, F(1), 44, -2) + [Som(c(42), F(1), 46), Som(c(42) + 2, F(2), 46)])
    # o Si bemol, comum aos dois acordes do passo, é o sino que dobra
    for k in (1, 5, 9, 13, 21, 31, 33, 41):
        sinos.poe([Som(c(k), F(4), 70, 4 if k > 30 else 0)])
    sinos.poe([Som(c(42) + 2, F(2), 70)])

    # enfeites escritos na fonte
    for k, tempo, alturas in [(6, 0, [65]), (7, 1, [68]), (8, 1, [68]), (10, 0, [61]), (22, 0, [61]), (42, 0, [61])]:
        a.apojatura(c(k) + tempo, alturas)
    for k in (11, 12, 31, 32):
        a.apojatura(c(k) + 1, [68, 73, 80], F(1, 12))
    a.mordente(c(28), 2, F(1, 8))
    a.apojatura(c(29), [72, 73])
    a.trinado(c(29), 2, ate=c(29) + F(7, 4))
    a.apojatura(c(29) + 2, [72, 73])

    for k, tipo, rotulo in [(1, "A", "O cortejo ao longe"), (5, "A", "Mais vozes no passo"), (11, "BUILD", "O lamento sobe"), (15, "B", "A procissão passa"),
                            (21, "BREAK", "O passo de novo"), (23, "C", "Trio: a lembrança"), (31, "A", "O cortejo volta, inteiro"),
                            (35, "B", "O último clamor"), (41, "OUTRO", "Vai embora")]:
        a.secao(c(k), tipo, rotulo)
    a.dinamica((0, 58), (c(5), 64), (c(7), 70), (c(9), 64), (c(11), 80), (c(13), 80), (c(14), 76), (c(15), 90), (c(16), 100), (c(17), 92), (c(18), 98),
               (c(19), 84), (c(20) + 2, 64), (c(21), 58), (c(22) + 3, 56), (c(23), 52), (c(26), 58), (c(28), 64), (c(29), 70), (c(30), 56), (c(31), 52),
               (c(31), 96), (c(33), 94), (c(34), 96), (c(35), 104), (c(36), 114), (c(37), 104), (c(38), 110), (c(39), 88), (c(40) + 2, 64), (c(41), 54),
               (a.fim, 42))
    for x, y in [(1, 3), (3, 5), (5, 7), (7, 9), (9, 11), (11, 13), (13, 15), (15, 17), (17, 19), (23, 25), (25, 27), (27, 29), (29, 31), (31, 33), (33, 35),
                 (35, 37), (37, 39)]:
        a.frase(c(x), c(y), 5)
    a.respira(c(23), 0.85, F(1))
    a.andamento(c(23), 63)
    a.desliza(c(29), c(30) + 3, 54)
    a.respira(c(31), 0.85, F(1))
    a.andamento(c(31), 58)
    a.andamento(c(35), 60)
    a.desliza(c(39), c(41), 54)
    a.desliza(c(41), c(42) + 2, 44)
    return a
