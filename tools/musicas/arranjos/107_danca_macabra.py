"""Dança Macabra, resumida em três minutos, com as mesmas cores da orquestra: violino solo, xilofone dos ossos, oboé do galo.

O arranjo pula compassos só onde a harmonia da partitura permite: o Lá com sétima do c. 64 é o mesmo do c. 116, e o acorde
diminuto do c. 236 cai no Ré com sétima do c. 362. As madeiras ficam com o oboé e os metais com o trombone.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, cifra, corta, inferior, move
from levadas import BUMBO, PRATO, TRIANGULO

# compassos da partitura que entram, em ordem, depois das doze badaladas (o segundo número não entra)
TRECHOS = [(25, 65), (117, 137), (204, 213), (229, 237), (362, 402), (410, 443), (447, 449), (454, 468), (469, 478)]
BADALADAS = 12

# partes da fonte
FLAUTA, OBOE, FAGOTE, TROMPA_SOL, TROMPA_RE, TROMBONE, TUBA = 1, 2, 4, 5, 6, 8, 9
XILOFONE, TRIANG, PRATOS, GRANCASSA, HARPA_D, HARPA_E, SOLO, VIOLINO1, VIOLINO2, VIOLA, BAIXOS = 10, 12, 13, 14, 15, 16, 17, 18, 19, 20, 22
CELO = 21


def monta() -> Arranjo:
    f = Fonte("107-danca-macabra")
    a = Arranjo(107, "danca-macabra", "Dança Macabra", "Danse Macabre", "classicos", tom=(7, True), formula=(3, 4), bpm=196, fonte=f,
                compositor="Camille Saint-Saëns", ano="1874",
                curiosidade="O xilofone imita ossos chacoalhando, e o violino solo tem uma corda afinada mais grave, para soar "
                            "dissonante.",
                curiosidade_en="The xylophone imitates rattling bones, and the solo violin has one string tuned lower, to sound "
                               "dissonant.")
    c = lambda n: F(3 * (n - 1))  # tudo em 3/4; o `compasso` da fonte para no c. 437, onde acaba a parte do flautim
    comeca = {}
    conta = BADALADAS
    for de, ate in TRECHOS:
        for n in range(de, ate):
            comeca[n] = F(3 * conta)
            conta += 1
    comeca[65] = comeca[117]
    t = comeca.__getitem__  # do compasso da partitura para o tempo da música
    a.fim = F(3 * conta)

    mel = a.faixa("MELODY", "violin", "Violino solo", reverb=0.35)
    oboe = a.faixa("COUNTER", "oboe", "Oboé", nivel=-2, pan=-0.25, reverb=0.35)
    xilofone = a.faixa("COUNTER", "xylophone", "Xilofone", nivel=6, pan=0.3, reverb=0.3)
    trombone = a.faixa("COUNTER", "trombone", "Trombones", pan=0.2, reverb=0.35)
    cordas = a.faixa("HARMONY", "string-ensemble", "Cordas", nivel=2, reverb=0.4)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa", nivel=6, pan=-0.35, reverb=0.4)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixos", nivel=2, reverb=0.25)
    percussao = a.faixa("DRUMS", "kit-orchestra", "Bumbo, pratos e triângulo", nivel=-4, reverb=0.35)

    def le(partes: int | list[int], de: int, ate: int) -> list[Som]:
        """As partes da orquestra nos compassos [de, ate), já no tempo da música."""
        partes = [partes] if isinstance(partes, int) else partes
        vistas = {(s.inicio, s.altura): s for p in partes for s in f.le(c(de), c(ate), p)}  # naipes em uníssono viram uma nota
        return corta(move(sorted(vistas.values(), key=lambda s: (s.inicio, s.altura)), t(de)), t(de), t(de) + 3 * (ate - de))

    def solo(de: F, ate: F, parte: int, compasso: int) -> None:
        a.melodia(de, ate, t(compasso) + de - c(compasso), partes_=parte)

    # meia-noite: a harpa bate doze vezes o Ré, uma por compasso ("\repeat percent 12", que o MIDI da fonte toca uma vez só)
    harpa.poe([Som(F(3 * k), F(3), 62, 8) for k in range(BADALADAS)])
    # os acordes presos dos c. 5 e 13 e os passos dos baixos (c. 18-24) soam por cima das badaladas, sem esperar que acabem
    cordas.poe(corta(f.le(c(5), c(9), VIOLINO1) + f.le(c(5), c(9), VIOLINO2), F(0), F(12)), em=F(6), forca=-10)
    cordas.poe([s for p in (VIOLINO1, VIOLINO2, VIOLA) for s in f.le(c(13), c(17), p)], em=F(18), forca=-10)
    baixo.poe(f.le(c(18), c(25), BAIXOS), em=F(15), transpoe=-12)

    # melodia
    solo(c(25), c(33), SOLO, 25)
    solo(c(33), c(41), FLAUTA, 33)
    solo(c(41), c(49) + 1, VIOLINO1, 41)
    solo(c(49) + 1, c(65), SOLO, 49)
    solo(c(65), c(65) + 1, SOLO, 65)  # o tema acaba no primeiro tempo do c. 65, igual ao do c. 117
    solo(c(117) + 1, c(121) + 1, SOLO, 117)
    solo(c(125), c(129) + 1, SOLO, 125)
    solo(c(129) + 1, c(133) + 1, OBOE, 129)
    solo(c(133) + 1, c(137), SOLO, 133)
    solo(c(205), c(213), SOLO, 205)
    solo(c(229), c(229) + 2, SOLO, 229)
    solo(c(229) + 2, c(237), VIOLINO2, 229)
    solo(c(362), c(366), VIOLINO1, 362)
    solo(c(366), c(370), FLAUTA, 366)
    solo(c(370), c(387), VIOLINO2, 370)
    solo(c(387), c(402), VIOLINO1, 387)
    solo(c(410), c(438), VIOLINO1, 410)
    solo(c(455), c(468), SOLO, 455)
    solo(c(469), c(473) + 1, SOLO, 469)
    solo(c(473) + 1, c(478), VIOLINO1, 473)
    # o trêmulo da partitura, "\repeat tremolo 6 {d16 ees}": doze semicolcheias iguais, que o MIDI resume em duas notas longas
    tique = lambda x: int(x * 480)
    for n in (467, 469, 470, 471, 472):
        a.corrige(t(n) + F(3, 2), 62, "a partitura escreve doze semicolcheias, Ré e Mi bemol alternados: a sétima é Ré")
        mel.sons = [replace(s, duracao=F(1, 4)) if t(n) <= s.inicio < t(n) + 3 else s for s in mel.sons]
        for k in (1, 2, 3, 4, 5, 7, 8, 9, 10, 11):
            mel.poe([Som(t(n) + F(k, 4), F(1, 4), 62 + k % 2, -4)])
            a.enfeites.append({"em": tique(t(n) + F(k, 4)), "de": tique(t(n) + (F(3, 2) if k > 6 else 0))})

    # madeiras
    oboe.poe(le(VIOLINO2, 41, 49), forca=4)
    oboe.poe(le(OBOE, 135, 137))
    oboe.poe(le(FLAUTA, 204, 206))
    oboe.poe(le(OBOE, 366, 402))
    oboe.poe(le(OBOE, 410, 438))
    oboe.poe(le(OBOE, 440, 443), forca=26)  # o galo
    oboe.poe([Som(t(473) + F(k, 4), F(1, 4), 62 + k % 2) for k in range(37)])  # o trêmulo, que passa para as madeiras
    oboe.poe(le(OBOE, 476, 478))
    xilofone.poe(le(XILOFONE, 117, 137), transpoe=12)

    # metais
    trombone.poe([s for s in le([TROMBONE, TUBA], 121, 137) if s.altura >= 43], forca=-8)
    trombone.poe(le(TROMBONE, 229, 237), forca=-6)
    trombone.poe(le(TROMBONE, 370, 387), forca=6)
    graves = le([TROMBONE, TUBA], 387, 402) + le([TROMBONE, TUBA], 410, 438)
    trombone.poe([s for s in graves if s.altura >= 43])

    # cordas de acompanhamento
    segunda_corda = le(SOLO, 25, 33) + le(SOLO, 133, 137)
    cordas.poe([s for s in inferior(segunda_corda) if any(x.inicio == s.inicio and x.altura > s.altura for x in segunda_corda)], forca=4)
    trio = [VIOLINO1, VIOLINO2, VIOLA]
    cordas.poe(le(trio, 32, 33))
    cordas.poe(le(trio, 33, 41))
    cordas.poe(le(VIOLA, 41, 49), forca=-6)
    cordas.poe([s for s in le(FAGOTE, 41, 49) if s.altura >= 50])
    cordas.poe(le(VIOLA, 49, 50) + le(trio, 50, 65) + le(trio, 117, 137))
    cordas.poe(le([VIOLINO2, VIOLA], 204, 205))
    for n in (205, 209):  # o acorde preso dos violoncelos, quatro compassos cada
        cordas.poe([replace(s, duracao=F(12)) for s in le(CELO, n, n + 1)], forca=-6)
    cordas.poe(le(VIOLA, 229, 237))
    cordas.poe(le(FAGOTE, 366, 370))
    cordas.poe(le(VIOLA, 370, 378) + le([VIOLINO1, VIOLA], 378, 387) + le(VIOLA, 387, 402) + le(VIOLA, 410, 438))
    cordas.poe(le(TROMPA_SOL, 438, 443), transpoe=-9)  # afinadas em Mi bemol desde o c. 403 ("Changez en Mi b")
    cordas.poe(le(trio, 447, 449) + le(trio, 454, 456), forca=-4)
    # debaixo do adeus, o pedal das trompas em Ré e o acorde das outras duas, ainda em Mi bemol: Sol menor, depois Lá bemol
    cordas.poe([s for s in le(TROMPA_RE, 455, 467) if s.inicio >= t(455)], transpoe=-10, forca=-6)
    cordas.poe(le(TROMPA_SOL, 455, 467), transpoe=-9, forca=-6)
    cordas.poe(le([*trio, FAGOTE], 476, 478), forca=8)

    # harpa: os arpejos dela e, no fim, os pizzicatos das cordas que lembram o tema
    harpa.poe(le([HARPA_D, HARPA_E], 117, 137) + le([HARPA_D, HARPA_E], 205, 213) + le([HARPA_D, HARPA_E], 229, 237))
    lembranca = le(VIOLA, 469, 472) + le(VIOLINO2, 471, 473) + le(VIOLINO1, 472, 474)
    harpa.poe([replace(s, duracao=F(1, 2)) for s in lembranca if s.inicio <= t(473)], forca=6)

    # baixo
    baixo.poe(le(CELO, 33, 41), transpoe=-12)
    baixo.poe([s for s in le(FAGOTE, 41, 50) if s.altura < 50], transpoe=-12)
    baixo.poe(le(BAIXOS, 50, 65) + le(BAIXOS, 117, 137), transpoe=-12)
    baixo.poe([s for s in le(FAGOTE, 118, 121) + le(FAGOTE, 126, 129) if s.altura == 38])
    baixo.poe(le(BAIXOS, 204, 205), transpoe=-12)
    baixo.poe([Som(t(n), F(12), 35) for n in (205, 209)])  # o Si da mão esquerda da harpa, preso
    baixo.poe(le(BAIXOS, 229, 237), transpoe=-12)
    baixo.poe(le(TROMPA_SOL, 362, 367), transpoe=-17)
    baixo.poe(le(BAIXOS, 369, 402) + le(BAIXOS, 410, 438), transpoe=-12)
    # no ponto mais alto os contrabaixos param; aqui eles dobram duas oitavas abaixo o canto dos trombones
    baixo.poe(le(TROMBONE, 371, 377) + le(TROMBONE, 379, 385), transpoe=-24)
    baixo.poe([Som(t(447), F(9), 37), Som(t(455), F(1), 38)])
    baixo.poe(le(BAIXOS, 473, 478), transpoe=-12)

    for parte, peca, dura in ((TRIANG, TRIANGULO, F(1, 2)), (PRATOS, PRATO, F(2)), (GRANCASSA, BUMBO, F(1, 2))):
        for de, ate in TRECHOS:
            percussao.poe([Som(s.inicio, dura, peca) for s in le(parte, de, ate)], forca=-14 if peca == BUMBO and de == 447 else 0)

    harmonia = [s for x in (cordas, harpa, baixo, trombone) for s in x.sons]
    lidos = dict(acordes_das_notas(harmonia, F(0), a.fim, F(3)))
    lidos[t(447)] = cifra("Eb7/Db")
    # o trêmulo Ré e Mi bemol com notas soltas do tema: é Sol menor até a orquestra fechar
    lidos = {k: x for k, x in lidos.items() if not t(469) < k < t(475)} | {t(469): cifra("Gm")}
    a.acordes(sorted(lidos.items(), key=lambda x: x[0]))

    a.secao(0, "INTRO", "Meia-noite")
    a.secao(t(25), "INTRO", "A Morte afina o violino")
    a.secao(t(33), "A", "A dança")
    a.secao(t(49), "B", "O canto do violino")
    a.secao(t(117), "BREAK", "Os ossos respondem")
    a.secao(t(205), "BRIDGE", "Um respiro em Si maior")
    a.secao(t(362), "BUILD", "O vento sobe")
    a.secao(t(370), "DROP", "Todos dançam")
    a.secao(t(394), "B", "Cada vez mais rápido")
    a.secao(t(438), "BREAK", "O galo canta")
    a.secao(t(454), "OUTRO", "O adeus do violino")
    a.tom(t(205), 11, False)
    a.tom(t(362), 7, True)
    a.excecao("tom", "a partitura passa para cinco sustenidos, e o tema traz o Ré e o Sol naturais do modo menor", em=int(t(205) * 480))

    a.dinamica((0, 58), (t(25), 58), (t(25), 92), (t(32), 96), (t(33), 70), (t(41), 74), (t(49), 84), (t(58), 88), (t(64), 80),
               (t(117), 78), (t(128), 84), (t(129), 92), (t(133), 96), (t(136), 96), (t(204), 74), (t(205), 68), (t(212), 72),
               (t(229), 76), (t(233), 80), (t(236), 64), (t(362), 54), (t(366), 62), (t(369), 98), (t(370), 106), (t(386), 110), (t(391), 114),
               (t(394), 90), (t(401), 100), (t(410), 98), (t(415), 106), (t(416), 112), (t(424), 106), (t(430), 114), (t(437), 118),
               (t(438), 64), (t(442), 60), (t(447), 52), (t(454), 50), (t(455), 74), (t(460), 66), (t(467), 58), (t(473), 48), (a.fim, 46))
    for n in (50, 58, 206, 230):
        a.frase(t(n), t(n) + 21, 6)
    a.frase(t(455), t(455) + 12, 8)
    a.frase(t(459), t(459) + 12, 8)
    a.andamento(t(25), 192)
    a.andamento(t(33), 202)
    a.respira(t(205), 0.8, F(2))
    a.andamento(t(205), 186)
    a.desliza(t(235), t(362), 170)
    a.andamento(t(362), 196)
    a.desliza(t(366), t(370), 208)
    a.desliza(t(394), t(416), 226)
    a.andamento(t(416), 232)
    a.andamento(t(438), 196)
    a.andamento(t(454), 160)
    a.respira(t(455), 0.7, F(2))
    a.andamento(t(455), 150)
    a.desliza(t(465), t(467), 128)
    a.andamento(t(469), 168)
    a.desliza(t(474), t(476), 110)
    return a
