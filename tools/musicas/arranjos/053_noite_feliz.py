"""Noite Feliz, para flauta, harpa, coro e celesta. Três voltas, cada uma com mais gente, e uma despedida.

As quatro vozes do hino vêm da partitura; a harpa e a introdução são deste arranjo.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, inferior, menos, progressao, superior
from levadas import dedilhado

BARRA = F(3)
VOLTA = 12 * BARRA


def monta() -> Arranjo:
    f = Fonte("053-noite-feliz")
    a = Arranjo(53, "noite-feliz", "Noite Feliz", "Silent Night", "natal", tom=(10, False), formula=(6, 8), bpm=54, fonte=f,
                compositor="Franz Xaver Gruber", ano="1818",
                curiosidade="Gruber compôs a melodia na véspera do Natal de 1818, com acompanhamento de violão, para a missa daquela "
                            "noite.",
                curiosidade_en="Gruber wrote the tune on Christmas Eve 1818, with guitar accompaniment, for that night's mass.")
    um, dois, tres = 2 * BARRA, 2 * BARRA + VOLTA, 2 * BARRA + 2 * VOLTA
    fim_das_voltas = 2 * BARRA + 3 * VOLTA
    a.fim = fim_das_voltas + 3 * BARRA
    a.faixa("MELODY", "flute", "Flauta", reverb=0.35)
    segunda = a.faixa("COUNTER", "oboe", "Oboé, segunda voz", pan=0.2, reverb=0.35)
    celesta = a.faixa("COUNTER", "celesta", "Celesta", nivel=-6, pan=-0.3, reverb=0.4)
    coro = a.faixa("PAD", "synth-choir", "Coro", nivel=2, reverb=0.45)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa", nivel=2, pan=-0.2, reverb=0.35)
    baixo = a.faixa("BASS", "cello", "Violoncelo", nivel=-4, pan=0.1, reverb=0.3)

    cima, graves = f.le(F(0), VOLTA, 0), f.le(F(0), VOLTA, 1)
    soprano = superior(cima)
    contralto = menos(cima, soprano)
    linha_do_baixo = inferior(graves)
    tenor = menos(graves, linha_do_baixo)
    melodias = []
    for t in (um, dois, tres):
        melodias += a.melodia(0, VOLTA, t, transpoe=12)
        baixo.poe(linha_do_baixo, t)
    segunda.poe(contralto, dois, transpoe=12)
    segunda.poe(contralto, tres, transpoe=12)
    coro.poe(contralto + tenor, dois)
    coro.poe(soprano + contralto + tenor, tres)
    celesta.poe([s for s in soprano if s.duracao >= F(1, 2)], tres, transpoe=24)

    # despedida: a última frase volta mais longe, só com harpa e celesta, e o acorde final se apaga
    frase_final = (30, 36)
    melodias += a.melodia(*frase_final, fim_das_voltas, transpoe=12)
    a.fermata(F(9, 2))
    baixo.poe([s for s in linha_do_baixo if s.inicio >= 30], fim_das_voltas - 30)
    coro.poe([s for s in contralto + tenor if s.inicio >= 30], fim_das_voltas - 30, forca=-4)

    lida = acordes_das_notas(cima + graves, F(0), VOLTA, F(3, 2))
    harmonia = a.acordes(progressao("Bb | F7", BARRA))
    for t in (um, dois, tres):
        harmonia += a.acordes(lida, t)
    harmonia += a.acordes([(t - 30, c) for t, c in lida if t >= 30], fim_das_voltas)
    quieto = [(F(k, 2), F(3) - F(k, 2), i, f) for k, i, f in [(0, 0, 2), (1, 1, -4), (2, 2, -2), (3, 3, 0), (4, 2, -4), (5, 1, -4)]]
    cheio = [(F(k, 4), F(3, 2) - F(k % 6, 4), i, 2 if k % 6 == 0 else -3) for k, i in enumerate([0, 1, 2, 3, 2, 1] * 2)]
    ultimo = fim_das_voltas + BARRA
    harpa.poe(dedilhado("valsa", harmonia, F(0), tres, (53, 74), melodias, quieto, BARRA))
    harpa.poe(dedilhado("valsa", harmonia, tres, fim_das_voltas, (53, 74), melodias, cheio, BARRA))
    harpa.poe(dedilhado("valsa", harmonia, fim_das_voltas, ultimo, (53, 74), melodias, quieto, BARRA))
    # arpejo largo no fim: Si bemol, do grave ao agudo
    for k, altura in enumerate((46, 53, 58, 62, 65, 70, 74, 77)):
        inicio = ultimo + F(k, 4)
        harpa.poe([Som(inicio, a.fim - inicio, altura, -k)])
    celesta.poe([Som(ultimo + 2, F(1), 94, -4), Som(ultimo + 2, F(1), 89, -8)])

    a.secao(0, "INTRO", "Harpa")
    a.secao(um, "A", "Flauta sozinha")
    a.secao(dois, "B", "O coro chega")
    a.secao(tres, "C", "Todos")
    a.secao(fim_das_voltas, "OUTRO", "Boa noite")
    a.dinamica((0, 50), (um, 58), (um + 24, 62), (um + 27, 68), (dois, 58), (dois, 66), (dois + 24, 72), (dois + 27, 78), (dois + 33, 66),
               (tres, 74), (tres + 12, 82), (tres + 25, 94), (tres + 30, 86), (fim_das_voltas, 72), (fim_das_voltas, 54), (a.fim, 42))
    for t in (um, dois, tres):
        for x, y in [(0, 6), (6, 12), (12, 18), (18, 24), (24, 30), (30, 36)]:
            a.frase(t + x, t + y, 7)
        a.respira(t + 12, 0.93)
        a.respira(t + 24, 0.93)
    for t in (um, dois, tres, fim_das_voltas):
        a.respira(t, 0.85, F(3, 2))
    a.andamento(dois, 55)
    a.andamento(tres, 57)
    a.andamento(fim_das_voltas, 50)
    a.desliza(fim_das_voltas + 1, ultimo, 38)
    a.acorde_final(4.7)
    return a
