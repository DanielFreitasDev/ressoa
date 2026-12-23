"""La donna è mobile, com o violoncelo no lugar do tenor. Ária inteira, com a cadência e a pausa que Verdi escreveu.

As partes são as da partitura de orquestra. Trompas e trompete estão escritos em Mi: descem 8 semitons e sobem 4 para soar.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, corta, move
from levadas import BUMBO, PANDEIRO, PRATO, TRIANGULO_MUDO

BARRA = F(3, 2)
FLAUTA, FLAUTIM, OBOE, FAGOTE, TROMPA_1, TROMPA_2, TROMPETE, TROMBONE = 0, 1, 2, 4, 5, 6, 7, 8
DUQUE, VIOLINO_1, VIOLINO_2, VIOLA, VIOLONCELO, CONTRABAIXO = 10, 11, 12, 13, 14, 15


def c(k: int) -> F:
    """Começo do compasso k."""
    return BARRA * (k - 1)


def monta() -> Arranjo:
    f = Fonte("040-la-donna-e-mobile")
    a = Arranjo(40, "la-donna-e-mobile", "La donna è mobile (Rigoletto)", "La donna è mobile (Rigoletto)", "classicos", tom=(11, False), formula=(3, 8), bpm=70,
                fonte=f, compositor="Giuseppe Verdi", ano="1851",
                curiosidade="Antes da estreia em Veneza, a ária foi ensaiada em sigilo, e o tenor jurou não cantá-la nem assobiá-la fora "
                            "dos ensaios.",
                curiosidade_en="Before the Venice premiere the aria was rehearsed in secret, and the tenor swore not to sing or whistle "
                               "it outside rehearsals.")
    a.fim = c(91)
    a.faixa("MELODY", "cello", "Violoncelo, no lugar do tenor", nivel=2, reverb=0.25)
    violinos = a.faixa("COUNTER", "string-ensemble", "Primeiros violinos", pan=-0.35, reverb=0.3)
    flautas = a.faixa("COUNTER", "flute", "Flauta e flautim", nivel=-1, pan=0.2, reverb=0.3)
    oboe = a.faixa("COUNTER", "oboe", "Oboé", nivel=-4, pan=0.35, reverb=0.3)
    pizz = a.faixa("HARMONY", "pizzicato", "Violinos e violas em pizzicato", nivel=1, pan=-0.15, reverb=0.25)
    metais = a.faixa("HARMONY", "horn", "Trompas e trombones", nivel=-1, pan=0.25, reverb=0.35)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixos", nivel=-1, reverb=0.2)
    percussao = a.faixa("DRUMS", "kit-orchestra", "Bumbo, pandeirola e triângulo", nivel=-6, reverb=0.3)

    parte = lambda p, x=1, y=90: [s for s in f.le(F(0), a.fim, p) if c(x) <= s.inicio < c(y)]

    # o tema: a orquestra apresenta (com os violoncelos de Verdi) e o tenor canta
    for x, y, p in [(2, 9, VIOLONCELO), (11, 45, DUQUE), (45, 52, VIOLONCELO), (54, 90, DUQUE)]:
        a.melodia(c(x), c(y), c(x), p)
    for k, nota in [(16, 61), (18, 58), (24, 61), (26, 58), (59, 61), (61, 58), (67, 61), (69, 58)]:
        a.apojatura(c(k), [nota])

    violinos.poe(parte(VIOLINO_1))
    flautas.poe(parte(FLAUTA))
    flautas.poe([s for s in parte(FLAUTIM, 37, 45) + parte(FLAUTIM, 80, 90)])
    oboe.poe(parte(OBOE))
    pizz.poe(parte(VIOLINO_2) + parte(VIOLA))
    metais.poe(move(parte(TROMPA_1) + parte(TROMPA_2), transpoe=-8))
    metais.poe(parte(TROMBONE) + move(parte(TROMPETE), transpoe=4), forca=4)
    metais.poe(parte(FAGOTE, 28, 32) + parte(FAGOTE, 71, 75), forca=-2)
    baixo.poe(parte(CONTRABAIXO), transpoe=-12)

    # segunda estrofe: a flauta e depois o oboé seguem o canto uma oitava acima
    segunda = parte(DUQUE, 54, 78)
    flautas.poe(corta(segunda, c(54), c(62)), transpoe=12, forca=-6)
    oboe.poe(corta(segunda, c(62), c(70)), transpoe=12, forca=-2)
    flautas.poe([s for s in corta(segunda, c(62), c(70))], transpoe=24, forca=-6)

    # a banda marca a valsa quando a orquestra toca sozinha; no canto, só um triângulo na segunda estrofe
    for k in [*range(1, 9), *range(45, 52)]:
        percussao.poe([Som(c(k), F(1, 2), BUMBO, 0)] + [Som(c(k) + F(j, 2), F(1, 4), PANDEIRO, -4) for j in (1, 2)])
    for k in (3, 46):
        percussao.poe([Som(c(k), F(3, 2), PRATO, -6)])
    for k in range(54, 70):
        percussao.poe([Som(c(k) + F(j, 2), F(1, 4), TRIANGULO_MUDO, -10) for j in (1, 2)])
    for k in [*range(35, 42), *range(78, 85)]:
        percussao.poe([Som(c(k), F(1, 2), BUMBO, -8)] + [Som(c(k) + F(j, 2), F(1, 4), PANDEIRO, -10) for j in (1, 2)])
    for t in (c(44) + F(1, 2), c(89) + F(1, 2)):
        percussao.poe([Som(t, F(1), BUMBO, 6), Som(t, F(1), PRATO, 4)])

    # o acorde final segura junto com o Si do tenor
    a.fermata(F(3))
    ultimo = c(89) + F(1, 2)
    for faixa in (violinos, flautas, oboe, pizz, metais, baixo):
        faixa.sons = [Som(s.inicio, F(5, 2), s.altura, s.forca) if s.inicio == ultimo else s for s in faixa.sons]

    acompanhamento = [s for p in (VIOLINO_2, VIOLA, CONTRABAIXO) for s in parte(p)]
    a.acordes(acordes_das_notas(acompanhamento, F(0), a.fim, BARRA))

    a.excecao("tom", "a ária está em Si maior, mas mais da metade dos compassos é de Fá sustenido com sétima, a dominante", em=0)

    for k, tipo, rotulo in [(1, "INTRO", "A orquestra apresenta"), (11, "A", "La donna è mobile"), (27, "B", "Qual piuma al vento"), (35, "B", "E di pensier"),
                            (45, "BRIDGE", "A orquestra repete"), (54, "A", "Segunda estrofe"), (70, "B", "Qual piuma al vento, mais forte"), (78, "BUILD", "E di pensier"),
                            (86, "OUTRO", "Cadência do tenor")]:
        a.secao(c(k), tipo, rotulo)
    a.dinamica((0, 82), (c(5), 86), (c(6), 76), (c(9), 72), (c(9), 60), (c(11), 66), (c(17), 72), (c(19), 62), (c(25), 70), (c(27), 72), (c(31), 82), (c(32), 90),
               (c(33), 80), (c(33), 66), (c(35), 62), (c(39), 68), (c(42), 84), (c(43), 90), (c(45), 92), (c(45), 86), (c(49), 78), (c(52), 74), (c(52), 58),
               (c(54), 70), (c(60), 78), (c(62), 68), (c(68), 76), (c(70), 78), (c(74), 90), (c(75), 98), (c(76), 88), (c(76), 72), (c(78), 68), (c(82), 74),
               (c(85), 92), (c(86), 100), (c(87) + F(1, 2), 88), (c(88), 98), (c(89), 108), (a.fim, 104))
    for x, y in [(2, 5), (5, 9), (11, 15), (15, 19), (19, 23), (23, 27), (27, 29), (29, 31), (31, 35), (36, 39), (39, 43), (43, 45), (45, 48), (48, 52), (54, 58),
                 (58, 62), (62, 66), (66, 70), (70, 72), (72, 74), (74, 78), (79, 82), (84, 86)]:
        a.frase(c(x), c(y), 7)
    # as pressas e as fermatas da partitura
    canto = 70
    for x, fermata, volta in [(31, 32, 33), (74, 75, 76)]:
        a.desliza(c(x), c(fermata), 62)
        a.andamento(c(fermata), 44)
        a.andamento(c(volta), canto)
    a.desliza(c(43), c(44), 60)
    a.andamento(c(44) + F(1, 2), 72)
    a.andamento(c(54), canto)
    a.andamento(c(85) + 1, 34)
    a.andamento(c(86), 54)
    a.desliza(c(87), c(88), 46)
    a.andamento(c(88), 36)
    a.andamento(c(89), 60)
    for t in (c(19), c(27), c(62), c(70)):
        a.respira(t, 0.92, F(1, 2))
    return a
