"""Atirei o Pau no Gato, para clarinete, pizzicato, xilofone, fagote e percussão. Três voltas; o miau é da cuíca.

A melodia e a harmonia da primeira volta vêm da fonte. Na segunda o gato anda na ponta dos pés; na terceira, um tom acima, vira marchinha.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, progressao
from levadas import BLOCO, BUMBO, CAIXA, GANZA, PANDEIRO, SURDO, abre_acorde, acordes, baixo, percussao, segunda_voz, sem_choques

BARRA = F(2)
VOLTA = 16 * BARRA
PALMA, CUICA_GRAVE, CUICA_AGUDA = 39, 78, 79
RE_MAIOR = [2, 4, 6, 7, 9, 11, 1]
# "ga-to-TO-TO", "mor-reu-REU-REU": as sílabas repetidas que a roda responde
ECOS = [F(t) for t in (5, 6, 9, 10, 13, 14, 17, 18, 21, 22)]
FONTE_A = "C | C | C | A7 | Dm7 | G7 | C7M | C7 | F | F#dim | C | A7 | Dm | G7 | C F | C"
ESCONDIDA = "C | C | Em7 | A7 | Dm7 | G7 | Am7 | C7 | F | F#dim | C/G | A7 | Dm7 | G7 | C F | A7"
# o fagote anda de semínima em semínima, como quem pisa em telhado
PASSOS = [48, 47, 45, 43, 40, 43, 45, 49, 50, 48, 47, 43, 45, 43, 48, 46, 45, 41, 42, 45, 43, 48, 45, 49, 50, 45, 43, 47, 48, 41, 45, 40]


def miau(t: F, forca: int = 14) -> list[Som]:
    return [Som(t, F(1, 2), CUICA_AGUDA, forca), Som(t + F(1, 2), F(1, 2), CUICA_GRAVE, forca - 2)]


def monta() -> Arranjo:
    f = Fonte("063-atirei-o-pau-no-gato")
    a = Arranjo(63, "atirei-o-pau-no-gato", "Atirei o Pau no Gato", "Atirei o Pau no Gato (I Threw a Stick at the Cat)", "brasil-infantil",
                tom=(0, False), formula=(2, 4), bpm=114, fonte=f,
                pais=("Brasil", "Brazil"),
                curiosidade="Em 1928, o compositor Luciano Gallet já tinha uma peça sobre esta cantiga, com o nome “Atirei um pau no "
                            "gato”.",
                curiosidade_en="In 1928, the composer Luciano Gallet already had a piece named after this song, “Atirei um pau no gato”.")
    um = 2 * BARRA
    dois, tres = um + VOLTA, um + 2 * VOLTA
    fim_das_voltas = tres + VOLTA
    a.fim = fim_das_voltas + 4 * BARRA
    a.tom(tres, 2, False)
    canto = a.faixa("MELODY", "clarinet", "Clarinete", reverb=0.2)
    trompete = a.faixa("COUNTER", "trumpet", "Trompete, segunda voz", nivel=-2, pan=0.25, reverb=0.2)
    xilofone = a.faixa("COUNTER", "xylophone", "Xilofone", nivel=-1, pan=-0.35, reverb=0.2)
    pizz = a.faixa("HARMONY", "pizzicato", "Pizzicato", nivel=4, pan=-0.15, reverb=0.2)
    sanfona = a.faixa("HARMONY", "accordion", "Sanfona", nivel=-1, pan=0.35)
    fagote = a.faixa("BASS", "bassoon", "Fagote", nivel=0, pan=0.1)
    tuba = a.faixa("BASS", "tuba", "Tuba", nivel=-4)
    roda = a.faixa("DRUMS", "kit-brazil", "Surdo, caixa, palmas e cuíca", nivel=-2)

    escrita = (F(0), F(30))  # a volta inteira; o último compasso é só o miau
    volta_1 = a.melodia(*escrita, um, transpoe=12)
    volta_2 = a.melodia(*escrita, dois, transpoe=12)
    volta_3 = a.melodia(*escrita, tres, transpoe=14)
    # despedida: "do berro, do berro que o gato deu"; a anacruse cabe no compasso do miau
    fim_da_letra = a.melodia(F(23), F(30), fim_das_voltas - 1, transpoe=14)
    a.fermata(F(2))
    ecos = {t + e for t in (um, dois, tres) for e in ECOS}
    canto.sons = [replace(s, duracao=F(1, 2)) if s.inicio in ecos else s for s in canto.sons]  # eco curto e brincalhão
    tudo = volta_1 + volta_2 + volta_3 + fim_da_letra

    h1 = a.acordes(progressao(FONTE_A, BARRA), um)
    h2 = a.acordes(progressao(ESCONDIDA, BARRA), dois)
    h3 = a.acordes([(t, c.transpoe(2)) for t, c in progressao(FONTE_A, BARRA)], tres)
    harmonia = a.acordes(progressao("C | G7", BARRA)) + h1 + h2 + h3
    harmonia += a.acordes(progressao("Em7 | A7 | D | D", BARRA), fim_das_voltas)

    # introdução: o gato chega de mansinho
    pizz.poe([Som(F(k, 2), F(1, 4), n, x) for k, (n, x) in enumerate([(60, 2), (64, -4), (67, 0), (64, -4), (65, 2), (62, -4), (59, 0), (55, 0)])])
    fagote.poe([Som(F(k), F(1, 2), n) for k, n in enumerate((48, 43, 43, 47))])

    pizz.poe(sem_choques(acordes("marcha", harmonia, um, dois, (55, 74), tudo), tudo))
    fagote.poe(baixo("marcha", harmonia, um, dois, (36, 52)))
    roda.poe([Som(um + e, F(1, 4), BLOCO, 0) for e in ECOS])  # o pau batendo
    roda.poe(percussao("ciranda", um + 8 * BARRA, dois - BARRA, 0, pecas={GANZA}, forca=-4))

    # segunda volta: quase nada de acompanhamento, passos do fagote e o xilofone fugindo por cima
    fagote.poe([Som(dois + k, F(5, 8), n, 2 if k % 2 == 0 else -3) for k, n in enumerate(PASSOS)])
    contratempo = [(F(1, 2), F(1, 4), 0), (F(3, 2), F(1, 4), -4)]
    pizz.poe(sem_choques(acordes("marcha", harmonia, dois, tres, (55, 71), tudo, 2, contratempo), tudo))
    for c in (2, 4, 6, 8, 10):
        t = dois + c * BARRA
        acorde = [x for q, x in h2 if q <= t][-1]
        notas = abre_acorde(acorde, 79, 96, None, 4)
        desenho = notas + notas[-2:0:-1] if c % 4 == 2 else notas[::-1] + notas[1:3]
        xilofone.poe([Som(t + F(1, 4) * (k + 1), F(1, 4), n, -k) for k, n in enumerate(desenho[:6])])
    roda.poe([Som(dois + k * BARRA + F(3, 2), F(1, 4), BLOCO, -10) for k in range(12)])
    roda.poe([Som(dois + 12 * BARRA + F(k, 2), F(1, 4), CAIXA, -14 + 2 * k) for k in range(6)])

    # terceira volta: marchinha inteira, um tom acima
    trompete.poe(segunda_voz(volta_3, harmonia, RE_MAIOR))
    sanfona.poe(sem_choques(acordes("marcha", harmonia, tres, fim_das_voltas - 1, (57, 76), tudo), tudo))
    pizz.poe(sem_choques(acordes("marcha", harmonia, tres, fim_das_voltas - 1, (55, 72), tudo), tudo))
    fagote.poe(baixo("marcha", harmonia, tres, fim_das_voltas - 1, (45, 57)))
    tuba.poe(baixo("marcha", harmonia, tres, fim_das_voltas - 1, (33, 45)))
    xilofone.poe([s for s in volta_3 if s.inicio >= tres + 15], transpoe=12, forca=-5)
    marcha = [(0, SURDO, 6), (1, SURDO, -4), (F(1, 2), CAIXA, -4), (F(3, 2), CAIXA, -2), (F(7, 4), CAIXA, -10)]
    marcha += [(F(k, 4), PANDEIRO, -4 if k % 4 == 2 else -14) for k in range(8)]
    roda.poe([Som(tres + c * BARRA + q, F(1, 4), p, x) for c in range(15) for q, p, x in marcha])
    roda.poe([Som(tres + e, F(1, 4), PALMA, 6) for e in ECOS])

    # os miaus, no lugar em que a fonte os escreve
    for t in (um, dois, tres):
        roda.poe(miau(t + 15 * BARRA))

    # despedida
    fagote.poe([Som(fim_das_voltas + t, d, n) for t, d, n in ((0, 1, 52), (1, 1, 47), (2, 1, 45), (3, 1, 49), (4, F(2), 50))])
    pizz.poe([Som(fim_das_voltas + t, F(1, 2), n, -2) for t, ns in ((0, (59, 62, 67)), (1, (59, 62, 67)), (2, (61, 64, 67)), (3, (61, 64, 67)), (4, (62, 66, 69))) for n in ns])
    roda.poe(miau(fim_das_voltas + 3 * BARRA - F(1, 2), 10))
    ultimo = fim_das_voltas + 3 * BARRA + 1
    for faixa, ns in ((pizz, (62, 66, 69, 74)), (sanfona, (62, 66, 69)), (xilofone, (86, 90)), (fagote, (50,)), (tuba, (38,))):
        faixa.poe([Som(ultimo, F(1), n, 6) for n in ns])
    roda.poe([Som(ultimo, F(1, 2), BUMBO, 6), Som(ultimo, F(1, 2), PALMA, 4)])

    a.secao(0, "INTRO", "De mansinho")
    a.secao(um, "A", "O pau e o gato")
    a.secao(dois, "B", "Na ponta dos pés")
    a.secao(tres, "C", "Marchinha, um tom acima")
    a.secao(fim_das_voltas, "OUTRO", "O último miau")
    a.dinamica((0, 54), (um, 72), (um + 16, 78), (um + 28, 74), (dois, 58), (dois + 16, 64), (dois + 24, 68), (tres, 84), (tres + 16, 92),
               (tres + 28, 96), (fim_das_voltas - 1, 96), (fim_das_voltas - 1, 74), (fim_das_voltas + 5, 62), (fim_das_voltas + 6, 80), (a.fim, 80))
    for t in (um, dois, tres):
        for x, y in ((0, 7), (7, 15), (15, 23), (23, 30)):
            a.frase(t + x, t + y, 7)
    a.frase(fim_das_voltas - 1, fim_das_voltas + 6, 6)
    a.andamento(dois, 110)
    a.desliza(dois + 28, tres, 118)
    a.respira(fim_das_voltas - 1, 0.9)
    a.andamento(fim_das_voltas - 1, 104)
    a.desliza(fim_das_voltas, fim_das_voltas + 4, 74)
    a.andamento(fim_das_voltas + 6, 104)
    a.andamento(a.fim - 1, 29)  # segura o golpe final
    return a
