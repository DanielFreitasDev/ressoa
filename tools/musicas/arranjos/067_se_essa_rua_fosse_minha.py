"""Se Essa Rua Fosse Minha, para caixinha de música, harpa, celesta, violoncelo, cordas e coro. Duas estrofes e uma lembrança.

A melodia vem da fonte; as cifras da primeira estrofe, de um livro escolar. Na segunda o violoncelo canta junto, uma oitava abaixo, e a
harmonia vira modinha. As partituras se dividem em dois pontos: na sexta nota vale a forma mais comum; na entrada da última frase há empate, e
vale a das duas fontes. A conta está em `versoes.json`.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, cifra, progressao
from levadas import abre_acorde, baixo, camada, dedilhado, sem_choques

BARRA = F(4)
ESTROFE = 8 * BARRA
SI_MENOR = 2  # a fonte está em Lá menor
SIMPLES = "Bm | F# | F#7 | Bm | Bm | Em | F#7 | Bm"
MODINHA = "Bm G7M | F# | F#7 | Bm Bm/A | G B7/D# | Em Em/D | Bm/F# F#7 F#7 F#7 | Bm"
# quando o canto segura a nota, a celesta acende as pedrinhas: compasso da estrofe e tempo em que elas começam
PEDRINHAS = [(3, 1), (5, 1), (7, 1)]


def monta() -> Arranjo:
    f = Fonte("067-se-essa-rua-fosse-minha")
    a = Arranjo(67, "se-essa-rua-fosse-minha", "Se Essa Rua Fosse Minha", "Se Essa Rua Fosse Minha (If This Street Were Mine)", "brasil-infantil",
                tom=(11, True), formula=(4, 4), bpm=86, fonte=f,
                pais=("Brasil", "Brazil"),
                curiosidade="Para a folclorista Oneyda Alvarenga, esta é uma das cantigas de roda criadas no Brasil mais difundidas, com "
                            "jeito de modinha.",
                curiosidade_en="The folklorist Oneyda Alvarenga saw it as one of the best-known ring songs created in Brazil, in the "
                               "style of a sentimental modinha.")
    um = BARRA
    dois = um + ESTROFE
    longe = dois + ESTROFE
    ultimo = longe + BARRA
    a.fim = longe + 3 * BARRA
    a.faixa("MELODY", "music-box", "Caixinha de música", reverb=0.35)
    cello = a.faixa("COUNTER", "cello", "Violoncelo", nivel=2, pan=0.15, reverb=0.35)
    celesta = a.faixa("COUNTER", "celesta", "Celesta, as pedrinhas", nivel=-5, pan=0.35, reverb=0.45)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa", nivel=3, pan=-0.3, reverb=0.35)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas", nivel=1, reverb=0.4)
    coro = a.faixa("PAD", "synth-choir", "Coro, o anjo", nivel=-2, pan=-0.1, reverb=0.5)
    grave = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-4, reverb=0.3)

    canto_1 = a.melodia(0, 32, um - 1, transpoe=SI_MENOR)
    canto_2 = a.melodia(0, 32, dois - 1, transpoe=SI_MENOR)
    final = a.melodia(24, 32, longe - 1, transpoe=SI_MENOR)  # "para o meu, para o meu amor passar"
    a.fermata(F(6))
    tudo = canto_1 + canto_2 + final

    harmonia = a.acordes([(F(0), cifra("Bm"))])
    h1 = a.acordes(progressao(SIMPLES, BARRA), um)
    h2 = a.acordes(progressao(MODINHA, BARRA), dois)
    harmonia += h1 + h2 + a.acordes(progressao("F#7 | Bm | Bm", BARRA), longe)

    ondas = [(F(k, 2), F(2) if k < 5 else F(8 - k, 2), i, x) for k, (i, x) in enumerate([(0, 3), (1, -4), (2, -1), (3, -4), (2, 0), (1, -5), (2, -2), (1, -6)])]
    cheias = [(F(k, 4), F(1), i, 3 if k % 8 == 0 else -4) for k, i in enumerate([0, 1, 2, 3, 2, 1, 2, 1] * 2)]
    harpa.poe(sem_choques(dedilhado("hino", harmonia, F(0), dois + 4 * BARRA, (50, 70), tudo, ondas), tudo))
    harpa.poe(sem_choques(dedilhado("hino", harmonia, dois + 4 * BARRA, longe - BARRA, (50, 70), tudo, cheias), tudo), forca=-3)
    harpa.poe(sem_choques(dedilhado("hino", harmonia, longe - BARRA, ultimo, (50, 70), tudo, ondas), tudo))
    grave.poe(baixo("hino", harmonia, um, dois, (33, 47), so_tonica=True))
    grave.poe(baixo("hino", harmonia, dois, ultimo, (33, 47)))

    # o violoncelo chega no meio da primeira estrofe, em notas longas, e na segunda canta a melodia
    meio = um + 4 * BARRA
    cello.poe([Som(meio + t, d, n) for t, d, n in ((0, F(4), 54), (4, F(2), 55), (6, F(2), 52), (8, F(2), 54), (10, F(2), 52), (12, F(3), 50))])
    cello.poe(canto_2, transpoe=-12, forca=3)
    cordas.poe(sem_choques(camada(harmonia, dois, ultimo, (52, 69)), tudo))
    coro.poe(sem_choques(camada(harmonia, dois + 4 * BARRA, longe, (59, 74)), tudo))

    for inicio, h in ((um, h1), (dois, h2)):
        for compasso, tempo in PEDRINHAS:
            t = inicio + compasso * BARRA + tempo
            acorde = [c for q, c in h if q <= t][-1]
            notas = abre_acorde(acorde, 83, 100, None, 4)
            subida = [notas[0], notas[1], notas[2], notas[3], notas[2], notas[3], notas[1], notas[2]]
            celesta.poe([Som(t + F(k, 4), F(1, 2), n, -k) for k, n in enumerate(subida)])

    # a última luz: a harpa abre o acorde e a celesta responde lá em cima
    grave.poe([Som(ultimo, F(8), 35)])
    cordas.poe([Som(ultimo, F(7), n, -4) for n in (54, 59, 62)])
    harpa.poe([Som(ultimo + F(k, 4), F(8) - F(k, 4), n, -k) for k, n in enumerate((47, 54, 59, 62, 66, 71, 74, 78))])
    celesta.poe([Som(ultimo + F(3) + F(k, 2), F(5) - F(k, 2), n, -2 * k) for k, n in enumerate((86, 90, 95))])

    a.secao(0, "INTRO", "Uma rua à noite")
    a.secao(um, "A", "Se essa rua fosse minha")
    a.secao(meio, "A", "Com pedrinhas de brilhante")
    a.secao(dois, "B", "Nessa rua tem um bosque")
    a.secao(dois + 4 * BARRA, "C", "Dentro dele mora um anjo")
    a.secao(longe, "OUTRO", "Para o meu amor passar")
    a.dinamica((0, 54), (um, 62), (meio, 68), (dois - 2, 60), (dois, 72), (dois + 12, 78), (dois + 16, 84), (dois + 24, 92), (longe - 2, 80),
               (longe - 1, 64), (ultimo, 54), (a.fim, 42))
    for t in (um, dois):
        for x, y in ((-1, 7), (7, 15), (15, 23), (23, 31)):
            a.frase(t + x, t + y, 9)
        a.respira(t + 15, 0.88, F(2))
    a.frase(longe - 1, ultimo, 6)
    a.respira(dois - 1, 0.82, F(2))
    a.andamento(dois - 1, 88)
    a.respira(longe - 1, 0.82, F(2))
    a.andamento(longe - 1, 80)
    a.desliza(longe, ultimo, 60)
    a.andamento(ultimo + 2, 76)
    a.acorde_final(4.7)
    return a
