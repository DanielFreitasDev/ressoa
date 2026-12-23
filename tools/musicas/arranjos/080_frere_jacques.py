"""Frère Jacques, para flauta, oboé, clarinete, fagote, sinos, harpa e contrabaixo. Um cânone a quatro vozes nas matinas.

Todas as vozes tocam a mesma melodia da fonte, cada uma dois compassos depois da outra. A flauta canta sozinha uma vez, o cânone
se arma e, no fim, todos param juntos no "din, dan, don".
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, progressao
from levadas import abre_acorde

BARRA = F(4)
VOLTA = 8 * BARRA
ENTRADA = 2 * BARRA  # a distância entre as vozes
TOM = 5  # a fonte soa em Ré; em Sol, os sinos alcançam "din, dan, don"


def monta() -> Arranjo:
    f = Fonte("080-frere-jacques")
    a = Arranjo(80, "frere-jacques", "Frère Jacques", "Frère Jacques (Are You Sleeping?)", "mundo-infantil",
                tom=(7, False), formula=(4, 4), bpm=126, fonte=f,
                ano="c. 1780", pais=("França", "France"),
                curiosidade="É cantada tradicionalmente em cânone e fala de um frade que dormiu demais e precisa tocar o sino das "
                            "matinas.",
                curiosidade_en="It is traditionally sung as a round and tells of a friar who overslept and has to ring the bell for "
                               "matins.")
    um = 2 * BARRA
    canone = um + VOLTA
    cheio = canone + 3 * ENTRADA  # a quarta voz entra e o cânone está completo
    eco = canone + 2 * VOLTA
    ultimo = eco + BARRA
    a.fim = eco + 3 * BARRA

    a.faixa("MELODY", "flute", "Flauta, primeira voz", reverb=0.3)
    oboe = a.faixa("COUNTER", "oboe", "Oboé, segunda voz", nivel=4, pan=-0.45, reverb=0.3)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinete, terceira voz", nivel=4, pan=0.45, reverb=0.3)
    fagote = a.faixa("COUNTER", "bassoon", "Fagote, quarta voz", nivel=5, pan=0.15, reverb=0.3)
    sinos = a.faixa("COUNTER", "tubular-bells", "Sinos", nivel=0, pan=-0.15, reverb=0.5)
    harpa = a.faixa("HARMONY", "harp", "Harpa", nivel=4, pan=0.25, reverb=0.3)
    grave = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-1, reverb=0.2)

    for t in (um, canone, canone + VOLTA):
        a.melodia(0, VOLTA, t, partes_=1, transpoe=TOM + 12)
    a.melodia(6 * BARRA, VOLTA, eco, partes_=1, transpoe=TOM + 12)
    a.fermata(F(5))
    tema = f.le(F(0), VOLTA, 1)
    din_don = [s for s in tema if 6 * BARRA <= s.inicio < 7 * BARRA]

    # cada voz entra dois compassos depois da anterior e segue em roda até o fim do cânone
    for k, (faixa, oitava) in enumerate(((oboe, 0), (clarinete, 0), (fagote, -12)), 1):
        t = canone + k * ENTRADA
        while t < eco:
            faixa.poe([s for s in tema if t + s.inicio < eco], t, transpoe=TOM + oitava)
            t += VOLTA
    # os sinos: chamam na introdução, dobram o "din, dan, don" e, com o cânone cheio, marcam a cada entrada
    for t in (F(0), BARRA):
        sinos.poe(din_don, t - 6 * BARRA, transpoe=TOM)
    for t in (um, canone, canone + VOLTA):
        sinos.poe(din_don + [Som(s.inicio + BARRA, s.duracao, s.altura) for s in din_don], t, transpoe=TOM)
    for t in range(int(cheio), int(eco) - 8, 8):
        sinos.poe([Som(F(t), F(4), 67, 2)])

    # tônica e dominante sobre o baixo parado: serve a qualquer combinação das vozes
    harmonia = a.acordes([(t + BARRA * k, c) for k in range(int(ultimo / BARRA)) for t, c in progressao("G D7 G G", BARRA)])
    a.acordes(progressao("G", BARRA), ultimo)
    posicao = None
    for t, acorde in harmonia:
        if t < um + ENTRADA:  # os dois primeiros compassos são da flauta
            continue
        posicao = abre_acorde(acorde, 55, 71, posicao)
        if t % BARRA == 0:
            harpa.poe([Som(t, F(1), posicao[0], 2)])
        else:
            harpa.poe([Som(t, F(1, 2) if t >= canone else F(1), n) for n in posicao])
        if t >= cheio:  # com as quatro vozes, a harpa responde nos contratempos
            harpa.poe([Som(t + F(1, 2), F(1, 2), posicao[1], -5)])

    for k in range(2, int(ultimo / BARRA)):
        t = k * BARRA
        if t < canone:
            grave.poe([Som(t, F(2), 43), Som(t + 2, F(2), 38, -4)] if t >= um + 4 * BARRA else [Som(t, F(4), 43, -4)])
        elif t < cheio:
            grave.poe([Som(t, F(1), 43, 2), Som(t + 1, F(1), 38, -2), Som(t + 2, F(3, 2), 43)])
        else:
            grave.poe([Som(t, F(1), 43, 4), Som(t + 1, F(1), 38), Som(t + 2, F(1), 43, 2), Som(t + 3, F(1), 38 if k % 2 else 47, -2)])

    # o cânone se desfaz: todos juntos no "din, dan, don"
    for faixa, oitava in ((oboe, 0), (clarinete, 0), (fagote, -12), (sinos, 0)):
        faixa.poe(din_don, eco - 6 * BARRA, transpoe=TOM + oitava)
    for faixa, din, dan, don, dura in ((oboe, 67, 62, 71, F(5)), (clarinete, 67, 62, 67, F(5)), (fagote, 55, 50, 55, F(5)), (grave, 43, 38, 43, F(5)),
                                       (sinos, 67, 62, 67, a.fim - ultimo - 2)):
        faixa.poe([Som(ultimo, F(1), din), Som(ultimo + 1, F(1), dan), Som(ultimo + 2, dura, don, 2)])
    harpa.poe([Som(ultimo + 2 + F(k, 4), a.fim - ultimo - 2 - F(k, 4), n, -k) for k, n in enumerate((55, 59, 62, 67, 71, 74, 79))])

    a.secao(0, "INTRO", "O sino chama")
    a.secao(um, "A", "A flauta sozinha")
    a.secao(canone, "B", "O cânone se arma")
    a.secao(cheio, "C", "Quatro vozes em roda")
    a.secao(eco, "OUTRO", "Din, dan, don")
    a.dinamica((0, 64), (um, 68), (canone - 4, 76), (canone, 74), (cheio, 84), (cheio + VOLTA, 94), (eco, 92), (ultimo + 2, 76), (a.fim, 66))
    for t in range(int(um), int(eco), 8):
        a.frase(F(t), F(t + 8), 6)
    a.respira(canone, 0.93)
    a.respira(eco, 0.86, F(2))
    a.andamento(eco, 104)
    a.desliza(eco, ultimo + 2, 74)
    return a
