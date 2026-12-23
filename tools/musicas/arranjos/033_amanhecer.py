"""Amanhecer, da suíte Peer Gynt nº 1: flauta e oboé conversam até o sol aparecer nas cordas.

A fonte é um trio em Dó maior; aqui a música volta ao Mi maior de Grieg e à oitava da flauta. O trio tem só três
vozes, e as cordas completam os acordes que elas deixam subentendidos (`HARMONIA`).
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, corta, progressao
from levadas import camada, dedilhado

COMPASSO = F(3)
MI = 4  # de Dó maior para Mi maior
HARMONIA = """C | C | C Am | C | C | C | C Am | E | E | E | E E+ | E | E | E | E Am | G | G | G | G | G |
              C | C | C Am/C | Dm | Dm | Dm | Dm G7/D | Em C/E | F Dm/F | E5 | F/A G7 | C/G F/A | C/G F | C/E Ebdim | G7/D |
              C Am/C | C Am/C | C Am/C | C F/C | C | Am | C"""


def c(k: int, tempo=0) -> F:
    return COMPASSO * (k - 1) + F(tempo)


def monta() -> Arranjo:
    f = Fonte("033-amanhecer")
    a = Arranjo(33, "amanhecer", "Amanhecer", "Morning Mood", "classicos", tom=(4, False), formula=(6, 8), bpm=86, fonte=f,
                compositor="Edvard Grieg", ano="1875",
                curiosidade="Parece um amanhecer na Noruega, mas a cena é no Marrocos: na peça Peer Gynt, o herói acorda abandonado no "
                            "deserto.",
                curiosidade_en="It sounds like dawn in Norway, but the scene is Morocco: in the play Peer Gynt, the hero is stranded in "
                               "the desert.")
    a.fim = c(44)  # um compasso a mais para o último acorde
    a.faixa("MELODY", "flute", "Flauta", pan=-0.1, reverb=0.35)
    oboe = a.faixa("COUNTER", "oboe", "Oboé", nivel=8, gainDb=3, pan=0.2, reverb=0.35)
    violinos = a.faixa("COUNTER", "violin", "Violinos", nivel=9, gainDb=1.5, pan=-0.35, reverb=0.35)
    celos = a.faixa("COUNTER", "cello", "Violoncelos", nivel=3, pan=0.3, reverb=0.3)
    trompas = a.faixa("HARMONY", "horn", "Trompas", nivel=2, pan=0.25, reverb=0.4)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas", nivel=5, reverb=0.35)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa", nivel=2, pan=-0.25, reverb=0.35)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixos", nivel=-3, reverb=0.25)

    # (de, até, pauta, oitava da flauta, o oboé canta?). Nas frases do oboé a flauta dobra em voz baixa.
    for x, y, pauta, oitava, com_oboe in [(1, 5, 0, 12, False), (5, 9, 0, 0, True), (9, 13, 0, 12, False), (13, 17, 2, 12, True), (17, 18, 0, 12, False),
                                          (18, 19, 0, 0, True), (19, 20, 0, 12, False), (20, 21, 0, 0, True), (21, 32, 0, 12, False), (32, 35, 1, 12, False),
                                          (35, 36, 0, 12, False), (36, 38, 0, -12, True), (38, 43, 0, 0, False)]:
        frase = a.melodia(c(x), c(y), c(x), partes_=pauta, transpoe=MI + oitava, forca=-6 if com_oboe else 0)
        if com_oboe:
            oboe.poe(frase)
    a.fermata(F(9, 2))
    # as apojaturas estão na partitura de orquestra (b.abc), nos compassos 2 e 3 da flauta
    a.apojatura(c(2, F(1, 2)), [80, 81])
    a.apojatura(c(3), [80, 81], F(1, 12))
    a.trinado(c(35), 1)

    um, dois, tres = (f.le(F(0), c(43), p) for p in range(3))
    violinos.poe(corta(um, c(21), c(36)), transpoe=MI)
    oboe.poe(corta(um, c(27), c(31)), transpoe=MI, forca=-14)
    trompas.poe(corta(dois, c(5), c(17)), transpoe=MI - 12)
    trompas.poe(corta(dois, c(17), c(21)), transpoe=MI, forca=-4)
    trompas.poe(corta(dois, c(21), c(32)), transpoe=MI - 12)
    trompas.poe(corta(dois, c(32), c(35)), transpoe=MI, forca=10)
    trompas.poe(corta(dois, c(35), c(41)) + corta(dois, c(42), c(43)), transpoe=MI - 12)
    trompas.poe(corta(dois, c(41), c(42)), transpoe=MI)  # uma oitava acima, para abrir o penúltimo acorde
    celos.poe([s for s in corta(tres, F(0), c(43)) if not c(13) <= s.inicio < c(17)], transpoe=MI)

    harmonia = a.acordes([(t, x.transpoe(MI)) for t, x in progressao(HARMONIA, COMPASSO)])
    cordas.poe(camada(harmonia, F(0), c(21), (54, 70)))
    cordas.poe(camada(harmonia, c(21), c(36), (52, 74), 4))
    cordas.poe(camada(harmonia, c(36), a.fim - F(3, 2), (54, 70)))
    ondas = [(F(k, 4), F(1), i, 2 if k % 6 == 0 else -3) for k, i in enumerate([0, 1, 2, 3, 2, 1, 0, 1, 2, 3, 2, 1])]
    harpa.poe(dedilhado("valsa", harmonia, c(21), c(36), (52, 79), padrao=ondas))
    harpa.poe([Som(c(42) + F(k, 4), F(9, 2) - F(k, 4), n) for k, n in enumerate((52, 59, 64, 68, 71, 76, 80, 83))])

    # contrabaixo: as notas presas do violoncelo; onde ele canta o tema, a fundamental do acorde
    baixo.poe([s for s in tres if s.duracao >= 1 and not c(13) <= s.inicio < c(17) and s.inicio < c(42)], transpoe=MI - 12)
    baixo.poe([Som(c(13), F(6), 44), Som(c(15), F(3, 2), 44), Som(c(15, F(3, 2)), F(3, 2), 37), Som(c(16), F(3), 35)])
    baixo.poe([Som(c(42), F(9, 2), 40)])

    for k, tipo, rotulo in [(1, "INTRO", "A flauta acorda"), (5, "A", "O oboé responde"), (9, "B", "Mais luz"), (13, "B", "A luz se espalha"),
                            (17, "BUILD", "Pergunta e resposta"), (21, "DROP", "O sol aparece"), (32, "BRIDGE", "As trompas cantam"),
                            (36, "A", "Manhã clara"), (40, "OUTRO", "Tudo calmo")]:
        a.secao(c(k), tipo, rotulo)
    a.dinamica((0, 58), (c(5), 60), (c(8), 64), (c(9), 66), (c(13), 66), (c(16), 64), (c(17), 72), (c(20), 80), (c(20, 2), 88), (c(21), 98), (c(24), 92),
               (c(27), 96), (c(30), 112), (c(31), 100), (c(32), 84), (c(34), 82), (c(35), 90), (c(36), 72), (c(38), 66), (c(40), 58), (a.fim, 46))
    for x, y in [(1, 3), (3, 5), (5, 7), (7, 9), (9, 11), (11, 13), (13, 15), (15, 17), (17, 19), (19, 21), (21, 24), (24, 27), (32, 35), (36, 38), (38, 40), (40, 43)]:
        a.frase(c(x), c(y), 7)
    for t, fator in [(c(5), 0.92), (c(9), 0.92), (c(13), 0.92), (c(17), 0.9), (c(21), 0.82), (c(36), 0.8)]:
        a.respira(t, fator)
    a.andamento(c(17), 90)
    a.desliza(c(29), c(31), 80)
    a.andamento(c(32), 88)
    a.andamento(c(36), 86)
    a.desliza(c(39), c(42), 58)
    return a
