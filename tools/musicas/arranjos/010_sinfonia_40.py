"""Sinfonia nº 40, 1º movimento: a exposição inteira e, do acorde que pede a repetição, o salto para o fim do movimento.

A fonte é a redução de Paul De Bra para oito acordeões e baixo, que guarda todas as partes da orquestra. Aqui cada parte volta ao
instrumento da partitura: os acordeões 3 e 4 soam uma oitava acima do original e descem, e as dobras que só existem para os acordeões saem.
Compassos 1-100 e 276-299. A grade da Breitkopf & Härtel (1893) tirou as dúvidas.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas

EXPOSICAO, CODA = 100, 276
SALTO = EXPOSICAO + 1 - CODA
FIM = 299
V1, V2, FL, OB, CL, TPA, VLA, FG, VC = range(9)
ABAIXO = {CL, TPA, VLA, FG}  # escritas uma oitava acima do que a orquestra toca


def c(k: int) -> F:
    return F(4 * (k - 1))


def aqui(k: int) -> F:
    """Onde o compasso da partitura começa na música."""
    return c(k + SALTO if k >= CODA else k)


def monta() -> Arranjo:
    f = Fonte("010-sinfonia-40")
    a = Arranjo(10, "sinfonia-40", "Sinfonia nº 40, 1º movimento", "Symphony No. 40, 1st movement", "classicos", tom=(7, True), formula=(2, 2), bpm=212, fonte=f,
                compositor="Wolfgang Amadeus Mozart", ano="1788",
                curiosidade="Mozart terminou esta sinfonia em 25 de julho de 1788. Das sinfonias dele que conhecemos, só ela e a nº 25 estão em tom menor.",
                curiosidade_en="Mozart finished this symphony on 25 July 1788. Of his surviving symphonies, only this one and No. 25 are in a minor key.")
    a.fim = aqui(FIM + 1)
    tema = a.faixa("MELODY", "string-ensemble", "Violinos I", pan=-0.15, reverb=0.28, gainDb=1.5)
    cordas = a.faixa("HARMONY", "string-ensemble", "Violinos II e violas", nivel=3, pan=0.25, reverb=0.28)
    flauta = a.faixa("HARMONY", "flute", "Flauta", nivel=3, pan=0.05, reverb=0.35)
    oboes = a.faixa("HARMONY", "oboe", "Oboés", nivel=0, pan=0.15, reverb=0.35)
    clarinetes = a.faixa("HARMONY", "clarinet", "Clarinetes", nivel=4, pan=0.3, reverb=0.35)
    trompas = a.faixa("HARMONY", "horn", "Trompas", nivel=3, pan=-0.3, reverb=0.4)
    fagotes = a.faixa("HARMONY", "bassoon", "Fagotes", nivel=4, pan=-0.1, reverb=0.35)
    baixo = a.faixa("BASS", "double-bass", "Violoncelos e contrabaixos", nivel=3, reverb=0.2)

    def le(parte: int, *trechos: tuple[int, int]) -> list[Som]:
        """As notas da parte nos compassos pedidos (inclusive), no lugar e na oitava da orquestra."""
        desce = 12 if parte in ABAIXO else 0
        return [replace(s, inicio=s.inicio + aqui(x), altura=s.altura - desce) for x, y in trechos for s in f.le(c(x), c(y + 1), parte)]

    def dentro(s: Som, x: int, i: F | int, y: int, j: int) -> bool:
        """A nota começa entre o tempo i do compasso x e o tempo j do compasso y?"""
        return aqui(x) + i <= s.inicio < aqui(y) + j

    # a melodia: quase sempre os violinos I; os sopros respondem. (compasso, tempo) de início e de fim, parte e oitava
    caminho = [((1, 0), (14, 1), V1, 0), ((14, 1), (20, 0), FL, 0), ((20, 0), (43, 0), V1, 0), ((44, 0), (45, 0), V1, 0), ((45, 0), (46, 1), FG, 0),
               ((46, 1), (51, 0), V1, 0), ((51, 0), (52, 0), FG, 0), ((52, 0), (53, 0), TPA, -12), ((53, 0), (54, 1), V1, 0), ((54, 1), (58, 0), TPA, -12),
               ((58, 0), (62, 0), OB, 0), ((62, 0), (64, 0), [V1, V2], 0), ((64, 0), (65, 0), V1, 0), ((65, 0), (66, 0), FL, 0), ((66, 0), (72, 3), V1, 0),
               ((72, 3), (73, 3), CL, -12), ((73, 3), (74, 3), FG, -12), ((74, 3), (75, 3), CL, -12), ((75, 3), (76, 3), FG, -12), ((76, 3), (80, 3), V1, 0),
               ((80, 3), (81, 3), FG, -12), ((81, 3), (82, 3), CL, -12), ((82, 3), (83, 3), FG, -12), ((83, 3), (84, 3), CL, -12), ((84, 3), (101, 0), V1, 0),
               ((276, 0), (285, 0), V1, 0), ((285, 0), (285, 3), FL, 0), ((285, 3), (287, 3), V2, 0), ((287, 3), (291, 3), V1, 0), ((291, 3), (293, 0), FL, 0),
               ((293, 0), (299, 0), V1, 0)]
    for (x, i), (y, j), parte, oitava in caminho:
        a.melodia(c(x) + i, c(y) + j, aqui(x) + i, parte, transpoe=oitava)
    a.melodia(c(299), c(300), aqui(299), FL, qual="inferior")
    a.trinado(aqui(65), 2, F(1, 4))

    # nos compassos em que só as cordas tocam, os outros acordeões dobram o violino II: ficam de fora. No 43, a orquestra inteira se cala.
    cordas.poe(le(V2, (1, 42), (44, 100), (276, 299)))
    cordas.poe(le(VLA, (1, 42), (44, 51), (56, 100), (276, 299)))
    cordas.poe(le(FG, (1, 13), (22, 27)))
    # no compasso 91 a redução sobe a flauta uma oitava a partir da segunda nota; na grade ela fica
    flauta.poe([replace(s, altura=s.altura - 12) if dentro(s, 91, F(1, 2), 92, 0) else s for s in le(FL, (14, 42), (52, 100), (276, 299))])
    oboes.poe(le(OB, (14, 42), (52, 100), (276, 299)))
    clarinetes.poe(le(CL, (14, 42), (45, 46), (51, 100), (276, 299)))
    trompas.poe(le(TPA, (14, 42), (62, 69), (77, 100), (276, 299)))
    fagotes.poe(le(FG, (14, 21), (28, 42), (45, 46), (51, 100), (276, 299)))
    graves = le(VC, (1, 42), (44, 100), (276, 299))
    cordas.poe([s for s in graves if s.altura > 60])
    baixo.poe([s for s in graves if s.altura <= 60])
    baixo.poe([s for s in graves if s.altura >= 40], transpoe=-12)
    # a melodia que passa pelos sopros já soa na faixa dela: aqui os violinos I voltam a ser acompanhamento
    apoio = [(14, 1, 20, 0), (58, 0, 62, 0), (65, 0, 66, 0), (72, 2, 76, 3), (80, 3, 84, 3), (291, 0, 293, 0)]
    cordas.poe([s for s in le(V1, (14, 20), (58, 65), (72, 84), (291, 292)) if any(dentro(s, *t) for t in apoio)])

    a.acordes(acordes_das_notas([s for p in range(9) for s in le(p, (1, 42), (44, 100), (276, 299))], F(0), a.fim, F(2)))
    a.tom(c(28), 10, False)
    a.tom(aqui(CODA), 7, True)

    for k, tipo, rotulo in [(1, "A", "O tema, em segredo"), (16, "BUILD", "A orquestra responde"), (22, "A", "O tema volta e muda de rumo"), (28, "DROP", "Si bemol maior, a toda força"),
                            (44, "B", "Segundo tema: cordas e sopros"), (52, "B", "Agora os sopros começam"), (58, "BUILD", "Tudo sobe"), (72, "BREAK", "Três notas de mão em mão"),
                            (88, "DROP", "A orquestra inteira fecha"), (276, "BRIDGE", "De volta ao Sol menor"), (285, "C", "O tema se despede"), (293, "OUTRO", "Os acordes finais")]:
        a.secao(aqui(k), tipo, rotulo)

    nivel = [(1, 0, 62), (9, 0, 66), (13, 0, 70), (16, 0, 72), (16, 1, 72), (16, 1, 96), (20, 2, 100), (20, 2, 62), (22, 0, 62), (26, 0, 68), (28, 0, 76), (28, 0, 100),
             (34, 0, 102), (38, 0, 104), (42, 3, 106), (44, 0, 106), (44, 0, 64), (51, 0, 64), (52, 0, 70), (55, 3, 72), (58, 0, 66), (62, 0, 70), (64, 0, 94), (64, 0, 102), (66, 0, 102),
             (70, 2, 98), (70, 2, 70), (72, 0, 62), (76, 3, 62), (76, 3, 98), (80, 0, 102), (80, 1, 102), (80, 1, 60), (84, 3, 62), (84, 3, 102), (88, 0, 104), (95, 0, 106), (100, 3, 110),
             (276, 0, 106), (280, 0, 106), (281, 0, 92), (284, 3, 108), (284, 3, 64), (285, 3, 60), (291, 0, 64), (293, 0, 70), (293, 0, 104), (299, 0, 114)]
    a.dinamica(*[(aqui(k) + t, v) for k, t, v in nivel])
    for x, y in [(1, 5), (5, 9), (9, 13), (20, 24), (24, 28), (28, 34), (44, 48), (48, 52), (52, 56), (56, 58), (72, 76), (80, 84), (88, 91), (91, 95), (285, 287), (287, 291)]:
        a.frase(aqui(x) + (3 if x not in (28, 44, 48, 52, 56, 88, 91) else 0), aqui(y) + (3 if y not in (34, 44, 48, 52, 56, 58, 91, 95) else 0), 6)

    a.respira(c(44), 0.9, F(4))
    a.andamento(c(44), 206)  # o segundo tema canta um pouco mais solto
    a.andamento(c(62), 212)
    a.respira(aqui(CODA), 0.85, F(4))
    a.andamento(aqui(CODA), 212)
    a.desliza(aqui(296), aqui(299), 172)
    a.acorde_final(2.0, aqui(299))
    return a
