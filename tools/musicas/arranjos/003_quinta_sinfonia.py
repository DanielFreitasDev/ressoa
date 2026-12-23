"""5ª Sinfonia, 1º movimento: a exposição inteira e, depois de um silêncio, a coda. Orquestra completa.

A fonte das notas é a grade de orquestra (b.mid), que diz quem toca o quê; a redução para piano (a.mid) confirma o tema e as colcheias repetidas.
Compassos 1-123 e 374-507 da grade.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, corta, superior


def c(k: int) -> F:
    return F(2 * (k - 1))


CORTE, CODA = 374, 124  # o compasso 374 da grade é o 124 da música
FL, OB, CL, FG, TPA, TPT, TIMP, V1, V2, VLA, VC, CB = range(12)
SALTO = CODA - CORTE
# notas do acompanhamento que destoam do acorde na grade em MIDI; a redução para piano traz a certa. (parte, semínima, altura): a certa
ERRATA = {(V1, 38, 57): 56, (V2, 38, 57): 56, (VLA, 162, 62): 63, (FL, 185, 92): 93, (CL, 220, 74): 75, (CL, 228, 74): 75}


def aqui(k: int) -> int:
    """Compasso da grade para o compasso da música."""
    return k + SALTO if k >= CORTE else k


def repica(sons: list[Som]) -> list[Som]:
    """A grade em MIDI perdeu a abreviatura das colcheias repetidas; a redução para piano as traz por extenso."""
    return [Som(s.inicio + F(k, 2), F(1, 2), s.altura, s.forca - (3 if k % 2 else 0)) for s in sons for k in range(int(s.duracao * 2))]


def monta() -> Arranjo:
    g = Fonte("003-quinta-sinfonia", "b.mid")
    a = Arranjo(3, "quinta-sinfonia", "5ª Sinfonia, 1º movimento", "Symphony No. 5, 1st movement", "classicos", tom=(0, True), formula=(2, 4), bpm=212, fonte=g,
                compositor="Ludwig van Beethoven", ano="1808",
                curiosidade="A estreia foi em 22 de dezembro de 1808, em Viena, regida pelo próprio Beethoven.",
                curiosidade_en="Beethoven himself conducted the premiere, in Vienna on 22 December 1808.")
    a.fim = c(aqui(508))
    tema = a.faixa("MELODY", "string-ensemble", "Violinos I", pan=-0.15, reverb=0.3, gainDb=1.5)
    cordas = a.faixa("HARMONY", "string-ensemble", "Violinos II e violas", nivel=6, pan=0.25, reverb=0.3)
    madeiras = a.faixa("HARMONY", "flute", "Flautas e oboés", nivel=4, pan=0.1, reverb=0.35)
    clarinetes = a.faixa("HARMONY", "clarinet", "Clarinetes", nivel=5, pan=0.3, reverb=0.35)
    trompas = a.faixa("HARMONY", "horn", "Trompas e fagotes", nivel=7, pan=-0.25, reverb=0.4)
    trompetes = a.faixa("HARMONY", "trumpet", "Trompetes", nivel=1, pan=-0.05, reverb=0.35)
    baixo = a.faixa("BASS", "double-bass", "Violoncelos e contrabaixos", nivel=3, reverb=0.2)
    timpano = a.faixa("EFFECTS", "timpani", "Tímpano", nivel=12, reverb=0.35)

    def le(parte: int) -> list[Som]:
        """As notas da parte, já nos compassos da música. A coda entra depois do primeiro tempo, que ainda é da reexposição."""
        coda = [s for s in g.le(c(CORTE), c(508), parte) if s.inicio >= F(1, 2)]
        if parte == VC:  # na partitura o Dó e o Sol graves do sussurro vão ligados até o golpe; a grade os ataca de novo no c. 496
            golpe = c(496) - c(CORTE)
            coda = [replace(s, duracao=s.duracao + F(1, 2)) if s.inicio + s.duracao == golpe else s for s in coda if s.inicio != golpe]
        inicio = [replace(s, altura=ERRATA.get((parte, s.inicio, s.altura), s.altura)) for s in g.le(F(0), c(CODA), parte)]
        return inicio + [replace(s, inicio=s.inicio + c(CODA)) for s in coda]

    # a melodia passa de mão em mão: (início, o que já não entra, partes da grade, linha)
    meio = F(1, 2)
    caminho = [(c(1), c(6), V1), (c(6), c(13), [V1, V2, VLA]), (c(13), c(25), V1), (c(25), c(33), [V1, V2, VLA]), (c(33), c(59), V1), (c(59), c(63), TPA),
               (c(63), c(67), V1), (c(67), c(71), CL), (c(71), c(110) + meio, V1), (c(110) + meio, c(113) + meio, FL), (c(113) + meio, c(114) + meio, V1),
               (c(114) + meio, c(117) + meio, FL), (c(117) + meio, c(123), V1),
               (c(374) + meio, c(392), V1), (c(392), c(394), CL), (c(394), c(401), V1), (c(401), c(403), FL), (c(403), c(405), VLA), (c(405), c(445), V1),
               (c(445), c(447), FL), (c(447), c(449), V1), (c(449), c(451), FL), (c(451), c(453), V1), (c(453), c(455), FL), (c(455), c(457), V1),
               (c(457), c(461), FL), (c(461), c(462), V1), (c(462), c(463), FL), (c(463), c(464), V1), (c(464), c(466), [V1, OB]), (c(466), c(469), V1),
               (c(469), c(470), FL), (c(470), c(472), V1), (c(472), c(474), [V1, OB]), (c(474), c(477) + 1, V1), (c(477) + 1, c(480), FL),
               (c(480) + meio, c(488), V1), (c(488), c(496), [V1, V2]), (c(496), c(508), V1)]
    for de, ate, partes in caminho:
        a.melodia(de, ate, de + (2 * SALTO if de >= c(CORTE) else 0), partes)
    a.melodia(c(480), c(480) + meio, c(aqui(480)), FL, qual="inferior")
    tema.sons.sort(key=lambda s: s.inicio)

    # colcheias repetidas: os compassos em que a redução para piano as escreve
    tremem = [(c(aqui(x)), c(aqui(y))) for x, y in [(44, 56), (379, 400), (480, 484)]]
    for p in (V2, VLA, VC):
        sons = [s for s in le(p) if p != VC or s.altura > 60]
        for de, ate in tremem:
            trecho = corta(sons, de, ate)
            longas = [s for s in trecho if s.duracao >= 2]
            sons = [s for s in sons if s not in longas] + repica(longas)
        cordas.poe(sons)
    madeiras.poe(le(FL) + le(OB))
    clarinetes.poe(le(CL))
    trompas.poe(le(TPA) + le(FG))
    trompetes.poe(le(TPT))
    timpano.poe(le(TIMP))
    baixo.poe([s for s in le(VC) if s.altura <= 60])
    baixo.poe([s for s in le(CB) if s.altura >= 40], transpoe=-12)
    baixo.poe([s for s in le(CB) if s.altura < 40])

    # solos: a trompa chama e o clarinete responde; a dobra das cordas quase some
    for faixa, de, ate in [(trompas, 59, 62), (clarinetes, 67, 71), (clarinetes, 392, 394)]:
        x, y = c(aqui(de)), c(aqui(ate))
        faixa.sons = [replace(s, forca=s.forca + 14) if x <= s.inicio < y else s for s in faixa.sons]
    fora = [(59, 63), (67, 71), (392, 394)]
    pontos = [(F(0), 0.0)]
    for de, ate in fora:
        x, y = c(aqui(de)), c(aqui(ate))
        pontos += [(x, 0.0), (x, -8.0), (y, -8.0), (y, 0.0)]
    tema.automatiza("vol", pontos)
    a.fermata(F(2))
    for faixa in a.faixas:
        faixa.sons = [replace(s, duracao=F(2)) if s.inicio == a.fim - 2 else s for s in faixa.sons]

    a.acordes(acordes_das_notas([s for p in range(12) if p != TIMP for s in le(p)], F(0), a.fim, F(2)))
    a.tom(c(59), 3, False)
    a.tom(c(CODA), 0, False)
    a.tom(c(aqui(387)), 0, True)
    for k, tipo, rotulo in [(1, "INTRO", "Três curtas e uma longa"), (6, "A", "O motivo corre pelas cordas"), (25, "BUILD", "De novo, crescendo"),
                            (44, "B", "A orquestra inteira"), (59, "BREAK", "A trompa chama"), (63, "B", "Segundo tema"), (94, "DROP", "Mi bemol maior"),
                            (374, "BRIDGE", "A coda explode"), (403, "C", "Um canto novo no grave"), (428, "C", "A marcha"), (464, "BUILD", "Cordas contra sopros"),
                            (480, "DROP", "O motivo volta inteiro"), (488, "OUTRO", "Um sussurro e o golpe final")]:
        a.secao(c(aqui(k)), tipo, rotulo)
    golpe = F(1, 2)  # o ff começa depois da pausa de colcheia
    nivel = [(1, 108), (5, 106), (6, 106), (6, 60), (14, 62), (18, 92), (21, 98), (22, 98), (22, 108), (25, 104), (25, 60), (33, 64), (38, 72), (44, 102), (52, 104),
             (58, 100), (59, 98), (63, 92), (63, 62), (71, 66), (75, 64), (83, 70), (90, 88), (94, 108), (101, 102), (109, 106), (123, 108),
             (374, 108), (391, 112), (392, 108), (392, 64), (394, 66), (395, 110), (403, 108), (403, 88), (412, 92), (420, 96), (428, 106), (436, 100), (444, 104),
             (447, 98), (460, 96), (463, 104), (466, 94), (471, 104), (474, 108), (480, 112), (487, 112), (488, 110), (488, 52), (495, 54)]
    a.dinamica(*[(c(aqui(k)), v) for k, v in nivel], (c(aqui(496)) + golpe, 54), (c(aqui(496)) + golpe, 112), (c(aqui(507)), 116))
    for x, y in [(6, 10), (10, 14), (14, 18), (25, 29), (29, 33), (33, 44), (44, 48), (48, 52), (52, 56), (63, 67), (67, 71), (71, 75), (75, 79), (79, 83), (83, 94),
                 (94, 101), (101, 110), (403, 412), (412, 420), (420, 428), (428, 432), (432, 436), (436, 440), (440, 444), (444, 451), (451, 457), (457, 461),
                 (466, 469), (488, 492), (492, 496)]:
        a.frase(c(aqui(x)), c(aqui(y)), 5)

    # fermatas: o tempo quase para na nota longa e volta de uma vez
    for de, ate, bpm in [(2, 3, 92), (5, 6, 88), (21, 22, 130), (24, 25, 92), (484, 485, 80), (487, 488, 66)]:
        a.andamento(c(aqui(de)), bpm)
        a.andamento(c(aqui(ate)), 212)
    a.desliza(a.fim - 6, a.fim - 2, 176)
    return a
