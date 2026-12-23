"""Parabéns a Você, como valsa de salão: cordas, harpa, celesta, violoncelo, trompete e trompas. Uma festa em quatro voltas.

A melodia vem da fonte. As velas se acendem com harpa e celesta, a valsa entra, sobe um tom com os metais e para na fermata
do nome, que está na partitura. No fim, só palmas e bateria no ritmo do "é pique", e três acordes para o "ra-tim-bum".
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, corta, progressao, toca
from levadas import BUMBO, CAIXA, PRATO, TRIANGULO, acordes, baixo, camada, dedilhado, sem_choques

BARRA = F(3)
VOLTA = 8 * BARRA
MEIA, QUARTO = F(1, 2), F(1, 4)
PALMA, PANDEIROLA, TOM_GRAVE, TOM_AGUDO = 39, 54, 41, 50


def frase(texto: str, em: F, forca: int = 0) -> list[Som]:
    """"60:1 -:1/2 62:1/2" vira notas em sequência (altura MIDI : duração); o traço é pausa."""
    sons, t = [], F(em)
    for peca in texto.split():
        altura, dura = peca.split(":")
        if altura != "-":
            sons.append(Som(t, F(dura), int(altura), forca))
        t += F(dura)
    return sons


VELAS = ("-:3  -:1 88:1/2 91:1/2 94:1  -:3  -:1 89:1/2 93:1/2 96:1  -:3  -:1 86:1/2 89:1/2 94:1  -:3  -:1 96:1/2 93:1/2 89:1")
VIOLONCELO = "58:2 57:1  55:2 52:1  53:2 52:1  53:1 57:1 60:1  57:2 60:1  55:1 58:2  60:2 58:1  57:2 54:1"
FANFARRA = "-:3  -:1 66:1/2 69:1/2 72:1  -:3  -:1 67:1/2 71:1/2 74:1  -:3  -:1 64:1/2 67:1/2 72:1  -:3  -:1 74:1/2 71:1/2 67:1"
TENOR = "59:2 62:1  60:2 57:1  54:2 60:1  59:2 55:1  59:1 62:1 65:1  64:3  62:2 60:1  59:3"  # violoncelo na última volta


def monta() -> Arranjo:
    f = Fonte("084-parabens-a-voce")
    a = Arranjo(84, "parabens-a-voce", "Parabéns a Você", "Happy Birthday to You", "mundo-infantil", tom=(5, False), formula=(3, 4),
                bpm=130, fonte=f, compositor=("Mildred e Patty Hill", "Mildred and Patty Hill"), ano="1893",
                curiosidade="A melodia nasceu como “Good Morning to All”. Só em 2015 a Justiça dos EUA derrubou a cobrança de direitos "
                            "sobre a canção.",
                curiosidade_en="The tune began as “Good Morning to All”. Only in 2015 did a US court strike down the copyright claim on "
                               "the song.")
    um = 2 * BARRA
    dois, tres, quatro = um + VOLTA, um + 2 * VOLTA, um + 3 * VOLTA
    pique = um + 4 * VOLTA
    ratimbum = pique + 8
    a.fim = ratimbum + 4
    a.formula(pique, 4, 4)
    a.faixa("MELODY", "string-ensemble", "Cordas", reverb=0.3)
    cantor = a.faixa("COUNTER", "cello", "Violoncelo", nivel=2, pan=0.2, reverb=0.25)
    velas = a.faixa("COUNTER", "celesta", "Celesta, as velas", nivel=0, pan=-0.3, reverb=0.35)
    trompete = a.faixa("COUNTER", "trumpet", "Trompete", nivel=1, pan=0.3, reverb=0.25)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa", nivel=3, pan=-0.2, reverb=0.28)
    trompas = a.faixa("HARMONY", "horn", "Trompas", nivel=2, pan=0.1, reverb=0.28)
    grave = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-2)
    festa = a.faixa("DRUMS", "kit-acoustic", "Palmas, caixa, pandeirola e triângulo", nivel=-5, reverb=0.15)

    canto = [s for t, n in ((um, 12), (dois, 12), (tres, 14), (quatro, 14)) for s in a.melodia(0, f.fim, t - 1, transpoe=n)]

    harmonia = a.acordes(progressao("F | C7", BARRA))
    harmonia += a.acordes(progressao("F | C7 | C7 | F | F | Bb | F/C F/C C7 | F", BARRA), um)
    harmonia += a.acordes(f.cifras(F(1), f.fim), dois)  # na segunda volta, os acordes da edição
    harmonia += a.acordes([(BARRA - 1, progressao("D7", BARRA)[0][1])], tres - BARRA)
    harmonia += a.acordes(progressao("G | D7 | D7 | G | G7 | C | G/D G/D D7 | G G D7", BARRA), tres)
    harmonia += a.acordes(progressao("G | Am7 Am7 D7 | D7/F# | G | G7/B | C | G/D G/D D7 | G", BARRA), quatro)
    harmonia += a.acordes(progressao("G", F(12)), pique)

    abre = [(F(k, 2), BARRA - F(k, 2), i, 0 if k == 0 else -4) for k, i in enumerate([0, 1, 2, 3, 2, 1])]
    harpa.poe(dedilhado("valsa", harmonia, F(0), dois, (50, 69), canto, abre))
    harpa.poe(dedilhado("valsa", harmonia, dois, tres, (50, 69), canto))
    corre = [(F(k, 4), F(1), i, 0 if k % 4 == 0 else -5) for k, i in enumerate([0, 1, 2, 3, 2, 1, 2, 3, 2, 1, 2, 1])]
    harpa.poe(sem_choques(dedilhado("valsa", harmonia, quatro, quatro + 5 * BARRA, (55, 74), canto, corre), canto))
    harpa.poe(camada(harmonia, quatro + 5 * BARRA, pique, (55, 72)))
    grave.poe(baixo("valsa", harmonia, um, dois, (33, 48)), forca=-6)
    grave.poe(toca(baixo("valsa", harmonia, dois, pique, (33, 48)), 0.45))
    pam_pam = [(1, F(2, 5), 0), (2, F(2, 5), -3)]
    trompas.poe(sem_choques(acordes("valsa", harmonia, dois, tres, (55, 67), canto, ritmo=pam_pam), canto), forca=-4)
    trompas.poe(sem_choques(acordes("valsa", harmonia, tres, quatro + 5 * BARRA, (55, 69), canto, ritmo=pam_pam), canto))
    trompas.poe(sem_choques(camada(harmonia, quatro + 5 * BARRA, pique, (55, 69)), canto))

    velas.poe(frase("89:1 93:1 96:1  94:1 91:1", F(0)))
    velas.poe(frase(VELAS, um))
    velas.poe(corta(canto, quatro - 1, quatro + 5 * BARRA + 2), transpoe=12, forca=-2)
    cantor.poe(frase(VIOLONCELO, dois))
    cantor.poe(frase(TENOR, quatro))
    trompete.poe(toca(frase(FANFARRA, tres), 0.85))
    trompete.poe(corta(canto, quatro + 6 * BARRA - 1, pique), transpoe=-12)

    # valsa: triângulo, depois palmas nos tempos 2 e 3, depois a bateria toda
    festa.poe([Som(dois + 2 * k * BARRA, F(2), TRIANGULO, 0) for k in range(4)])
    for k in range(8):
        t = tres + k * BARRA
        festa.poe([Som(t, MEIA, BUMBO, 0), Som(t + 1, QUARTO, PALMA, 0), Som(t + 2, QUARTO, PALMA, -4)])
        festa.poe([Som(t + F(q, 2), QUARTO, PANDEIROLA, -8 if q % 2 else -4) for q in range(6)])
        if k in (3, 7):
            festa.poe([Som(t + 1 + F(q, 4), QUARTO, CAIXA, -12 + 2 * q) for q in range(8)])
    for k in (0, 1, 2, 3, 4, 6, 7):
        t = quatro + k * BARRA
        festa.poe([Som(t, MEIA, BUMBO, 4), Som(t + 1, QUARTO, CAIXA, -2), Som(t + 2, QUARTO, CAIXA, -4)])
        festa.poe([Som(t + F(q, 2), QUARTO, PANDEIROLA, -6 if q % 2 else -2) for q in range(6)])
    festa.poe([Som(t, F(2), PRATO, x) for t, x in ((tres, -4), (quatro, 2), (quatro + 6 * BARRA, 0))])

    # "é pique, é pique, é pique-pique-pique": um, dois, três-e-quatro
    for vez in range(2):
        t = pique + 4 * vez
        for q in (F(0), F(1), F(2), F(5, 2), F(3)):
            festa.poe([Som(t + q, QUARTO, PALMA, 8), Som(t + q, QUARTO, CAIXA if vez else TOM_AGUDO, 4)])
        festa.poe([Som(t + q, MEIA, BUMBO, 4) for q in (0, 1, 2, 3)])
    festa.poe([Som(ratimbum - 1 + F(k, 4), QUARTO, CAIXA, -8 + 4 * k) for k in range(1, 4)])
    for q, dura, alturas, tambor in ((F(0), MEIA, (50, 55, 59, 62, 67), CAIXA), (F(1), MEIA, (50, 57, 60, 62, 66), TOM_AGUDO), (F(2), F(2), (43, 55, 62, 67, 71), BUMBO)):
        t = ratimbum + q
        trompas.poe([Som(t, dura, n, 8) for n in alturas[1:4]])
        trompete.poe([Som(t, dura, alturas[-1], 6)])
        cantor.poe([Som(t, dura, alturas[0], 6)])
        grave.poe([Som(t, dura, 38 if q == 1 else 43, 6)])
        harpa.poe([Som(t, dura, n, 4) for n in (*alturas[1:], alturas[1] + 24)])
        festa.poe([Som(t, QUARTO, tambor, 10), Som(t, QUARTO, PALMA, 6)])
    festa.poe([Som(ratimbum + 2, F(2), PRATO, 8), Som(ratimbum + 2, F(1), TOM_GRAVE, 8)])
    velas.poe([Som(ratimbum + 2, F(2), n, 4) for n in (91, 95, 98)])

    a.secao(0, "INTRO", "As velas se acendem")
    a.secao(um, "A", "Cantando baixinho")
    a.secao(dois, "A", "A valsa entra")
    a.secao(tres, "B", "Um tom acima, com palmas")
    a.secao(quatro, "C", "Todo mundo, com fermata no nome")
    a.secao(pique, "OUTRO", "É pique! Ra-tim-bum!")
    a.tom(tres, 7, False)
    a.dinamica((0, 58), (um, 62), (dois - 2, 66), (dois, 74), (tres - 2, 80), (tres, 84), (quatro - 2, 90), (quatro, 94), (quatro + 15, 100),
               (quatro + 18, 96), (pique, 100), (a.fim, 104))
    for t in (um, dois, tres, quatro):
        for x, y in ((0, 6), (6, 12), (12, 17), (17, 23)):
            a.frase(t - 1 + x, t - 1 + y, 8)
    a.andamento(dois, 134)
    a.andamento(quatro, 136)
    # a fermata do nome, escrita na fonte sobre a segunda nota do sexto compasso
    nome = quatro + 5 * BARRA + 1
    a.desliza(nome - 1, nome, 104)
    a.andamento(nome, 44)
    a.andamento(nome + 1, 100)
    a.desliza(nome + 1, nome + 4, 134)
    a.andamento(ratimbum, 112)
    a.desliza(ratimbum + 1, ratimbum + 2, 84)
    a.andamento(ratimbum + 2, 56)  # segura o último acorde
    return a
