"""Angels We Have Heard on High, para caixinha de música, harpa, coro e sinos: o "Gloria" desce como um carrilhão.

As quatro vozes são as da partitura. A caixinha canta sempre uma oitava acima, para ficar fora do caminho do coro. A harpa, os
sinos e a introdução são deste arranjo.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Acorde, Arranjo, Fonte, Som, acordes_das_notas, corta
from levadas import dedilhado, sem_borrao, sem_choques

C = F(4)
VOLTA = 21 * C
GLORIA1, GLORIA2 = 8 * C, 14 * C  # os dois "Gloria" da partitura


def monta() -> Arranjo:
    f = Fonte("062-angels-we-have-heard")
    a = Arranjo(62, "angels-we-have-heard", "Angels We Have Heard on High (Les Anges dans nos campagnes)",
                "Angels We Have Heard on High (Les Anges dans nos campagnes)", "natal", tom=(5, False), formula=(4, 4), bpm=114, fonte=f,
                ano="1842", pais=("França", "France"),
                curiosidade="A publicação mais antiga que se conhece, com letra e música, é francesa e de 1842.",
                curiosidade_en="The oldest known publication with words and music is French and dates from 1842.")
    um = 2 * C
    dois = um + VOLTA
    ultimo = dois + VOLTA
    final = ultimo + 24
    a.fim = final + 2 * C

    a.faixa("MELODY", "music-box", "Caixinha de música", reverb=0.35)
    coro = a.faixa("PAD", "synth-choir", "Coro", nivel=9, reverb=0.5)
    violinos = a.faixa("COUNTER", "violin", "Violinos", nivel=0, pan=-0.3, reverb=0.4)
    sininhos = a.faixa("COUNTER", "glockenspiel", "Glockenspiel", nivel=-5, pan=0.35, reverb=0.4)
    sinos = a.faixa("COUNTER", "tubular-bells", "Sinos", nivel=-4, pan=-0.35, reverb=0.5)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa", nivel=4, pan=0.2, reverb=0.35)
    cordas = a.faixa("HARMONY", "string-ensemble", "Cordas", nivel=4, pan=0.1, reverb=0.4)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=0, reverb=0.3)

    soprano, contralto, tenor, grave = (f.le(F(0), VOLTA, p) for p in range(4))
    vozes = contralto + tenor
    lida = acordes_das_notas(soprano + vozes + grave, F(0), VOLTA, F(1))
    harmonia = a.acordes([(F(0), Acorde(5))])
    melodias = a.melodia(0, VOLTA, um, transpoe=12) + a.melodia(0, VOLTA, dois, transpoe=12) + a.melodia(GLORIA2, VOLTA, ultimo, transpoe=12)
    a.fermata(F(7))
    harmonia += a.acordes(lida, um) + a.acordes(lida, dois) + a.acordes([(t - GLORIA2, c) for t, c in lida if t >= GLORIA2], ultimo)
    preso = lambda sons: [replace(s, duracao=F(7)) if s.inicio == 80 else s for s in corta(sons, GLORIA2, VOLTA)]
    fundo = lambda sons: [replace(s, altura=s.altura - 12) for s in sons]

    # introdução: sinos ao longe, sobre Fá e Dó
    sinos.poe([Som(F(0), F(4), 65, 8), Som(F(4), F(4), 72, 2)])
    harpa.poe([Som(F(k, 2), F(4), n, 2) for k, n in enumerate((41, 48, 53, 57, 60, 65, 69, 72))])
    harpa.poe([Som(4 + F(k, 2), F(3), n, 4) for k, n in enumerate((53, 60, 65, 69, 72, 69, 65, 60))])

    # harpa: arpejos em colcheias. Na primeira estrofe ela também faz o baixo escrito, porque está sozinha.
    onda = [(F(k, 2), F(2), i, 2 if k % 4 == 0 else -4) for k, i in enumerate((0, 1, 2, 3, 1, 2, 3, 2))]
    harpa.poe(corta(grave, F(0), GLORIA1), um)
    harpa.poe(dedilhado("hino", harmonia, um, dois, (55, 72), melodias, onda))
    harpa.poe(dedilhado("hino", harmonia, dois, final, (55, 74), melodias, onda))

    # primeira volta: o coro murmura na repetição da estrofe e canta no "Gloria"
    coro.poe(corta(vozes, F(16), GLORIA1), um, forca=-8)
    coro.poe(corta(soprano + vozes, GLORIA1, VOLTA), um)
    baixo.poe(corta(grave, GLORIA1, GLORIA2), um)
    baixo.poe(fundo(corta(grave, GLORIA2, VOLTA)), um)
    sininhos.poe(corta(soprano, GLORIA2, VOLTA - 16), um, transpoe=24)

    # segunda volta: cordas e segunda voz dos violinos; no "Gloria", violinos com a melodia e os sinos por baixo
    cordas.poe(corta(vozes + grave, F(0), VOLTA), dois)
    baixo.poe(fundo(grave), dois)
    violinos.poe(corta(contralto, F(0), GLORIA1), dois, transpoe=12)
    violinos.poe(corta(soprano, GLORIA1, VOLTA), dois, transpoe=12)
    coro.poe(corta(vozes, F(16), GLORIA1), dois, forca=-6)
    coro.poe(corta(soprano + vozes, GLORIA1, VOLTA), dois)
    sininhos.poe(corta(soprano, GLORIA2, VOLTA), dois, transpoe=24)

    # último "Gloria"
    for faixa, sons, transpoe in ((cordas, vozes + grave, 0), (coro, soprano + vozes, 0), (violinos, soprano, 12), (sininhos, soprano, 24), (baixo, fundo(grave), 0)):
        faixa.poe(preso(sons), ultimo - GLORIA2, transpoe=transpoe, forca=2)

    # carrilhão: a nota do baixo a cada dois tempos, no registro dos sinos
    for em, de, ate in ((um, GLORIA2, F(80)), (dois, GLORIA1, F(80)), (ultimo - GLORIA2, GLORIA2, F(80))):
        for s in corta(grave, de, ate):
            if s.inicio % 2 == 0:
                segue = [c for t, c in lida if t <= s.inicio + 1][-1].classes  # o acorde do tempo seguinte
                sinos.poe([Som(em + s.inicio, F(2 if s.altura % 12 in segue else 1), next(n for n in range(64, 76) if (n - s.altura) % 12 == 0), 0 if s.inicio % 4 == 0 else -6)])
    sinos.poe([Som(final + k, F(8) - k, n, 4 - 2 * k) for k, n in enumerate((77, 72, 69, 65))])
    harpa.poe([Som(final + F(k, 4), F(8) - F(k, 4), n, 2) for k, n in enumerate((41, 48, 53, 57, 60, 65, 69, 72, 77, 81, 84, 89))])
    harpa.sons = sem_borrao(sem_choques(harpa.sons, melodias))

    a.secao(0, "INTRO", "Sinos ao longe")
    a.secao(um, "A", "Caixinha e harpa")
    a.secao(um + GLORIA1, "B", "Gloria")
    a.secao(dois, "A", "Chegam as cordas")
    a.secao(dois + GLORIA1, "B", "Gloria com violinos")
    a.secao(ultimo, "C", "Todos os sinos")
    a.secao(final, "OUTRO", "Último toque")
    a.dinamica((0, 54), (um, 62), (um + 16, 64), (um + GLORIA1, 68), (um + GLORIA2 - 4, 74), (um + GLORIA2, 76), (um + 80, 78), (dois, 70),
               (dois, 68), (dois + 16, 72), (dois + GLORIA1, 80), (dois + GLORIA2, 90), (dois + 80, 92), (ultimo, 94), (ultimo + 20, 102), (final, 98))
    for t in (um, dois):
        for x, y in ((0, 8), (8, 16), (16, 24), (24, 32), (32, 46), (46, 56), (56, 70), (70, 84)):
            a.frase(t + x, t + y, 7)
        a.respira(t + GLORIA1, 0.92)
        a.respira(t + GLORIA2, 0.93)
    a.frase(ultimo, ultimo + 14, 6)
    a.respira(dois, 0.88)
    a.respira(ultimo, 0.88)
    a.andamento(dois, 118)
    a.desliza(ultimo + 14, final, 76)
    a.acorde_final(4.7)
    return a
