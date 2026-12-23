"""O Tannenbaum, para dois violões, violoncelo, sanfona e celesta: música de sala, perto da lareira.

Melodia, baixo e harmonia vêm da partitura (a mão esquerda do piano corrige a cifra no terceiro compasso: Sol com sétima,
Mi com sétima). O dedilhado, o contracanto do violoncelo e a segunda voz são deste arranjo.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, inferior, progressao
from levadas import acordes, camada, dedilhado, segunda_voz, sem_choques

BARRA = F(3)
VOLTA = 12 * BARRA
CANTO, FIM = F(5, 2), F(38)  # da anacruse à última nota, no tempo da partitura
RETORNO = F(53, 2)           # anacruse da volta do primeiro tema (compasso 9 da partitura)
SOL = [7, 9, 11, 0, 2, 4, 6]

# doze compassos, a partir do primeiro inteiro
TEMA = "G G D | G7/F E7 E7/D | Am/C Am/C D7 | D7/G G G"
CIFRA = f"{TEMA} | G7 C/G C/G | D7/A | D7 | G | {TEMA}"

# contracanto do violoncelo: (altura, duração)
CELO_A = [(59, 2), (57, 1), (55, 1), (56, 2), (57, 2), (60, 1), (60, F(3, 4)), (59, F(1, 4)), (59, 1)]
CELO = [*CELO_A, (62, F(1, 2)), (65, F(1, 2)), (65, 1), (64, 2), (62, 1), (66, 2), (66, 1), (62, 1), (60, 1), (59, 2), (62, 1), *CELO_A, (59, 1)]


def _linha(notas: list, em: F) -> list[Som]:
    saida, t = [], F(em)
    for altura, dura in notas:
        saida.append(Som(t, F(dura), altura))
        t += dura
    return saida


def monta() -> Arranjo:
    f = Fonte("058-o-tannenbaum")
    a = Arranjo(58, "o-tannenbaum", "O Tannenbaum", "O Christmas Tree (O Tannenbaum)", "natal", tom=(7, False), formula=(3, 4), bpm=88, fonte=f,
                ano="1824", pais=("Alemanha", "Germany"),
                curiosidade="A letra alemã nasceu de uma canção popular que não tinha nada a ver com o Natal.",
                curiosidade_en="The German lyrics grew out of a folk song that had nothing to do with Christmas.")
    um = 2 * BARRA
    dois, tres = um + VOLTA, um + 2 * VOLTA
    despedida = um + 3 * VOLTA
    final = despedida + 3 * BARRA + 1
    a.fim = despedida + 6 * BARRA

    a.faixa("MELODY", "guitar", "Violão", reverb=0.25)
    violao = a.faixa("ARPEGGIO", "guitar", "Segundo violão", nivel=-1, pan=0.3, reverb=0.25)
    celo = a.faixa("COUNTER", "cello", "Violoncelo", nivel=0, pan=-0.25, reverb=0.3)
    sanfona = a.faixa("COUNTER", "accordion", "Sanfona, segunda voz", nivel=-3, pan=0.2, reverb=0.25)
    violas = a.faixa("PAD", "viola", "Violas", nivel=4, pan=-0.1, reverb=0.35)
    celesta = a.faixa("COUNTER", "celesta", "Celesta", nivel=-7, pan=0.35, reverb=0.35)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-1, reverb=0.2)

    grave = [replace(s, altura=s.altura - 12 if s.altura > 47 else s.altura) for s in inferior(f.le(BARRA, F(39), 2))]
    grave = [s for s in grave if s.inicio != F(47, 2)]  # a anacruse da volta já é do violão
    harmonia = a.acordes(progressao("G | D7", BARRA))
    voltas = {}
    for t in (um, dois, tres):
        voltas[t] = a.melodia(CANTO, FIM, t - BARRA + CANTO)
        harmonia += a.acordes(progressao(CIFRA, BARRA), t)
        baixo.poe(grave, t)
    voltas[despedida] = a.melodia(RETORNO, FIM, despedida - 27 + RETORNO)
    a.fermata(F(7))
    harmonia += a.acordes(progressao(TEMA, BARRA), despedida)
    melodias = [s for v in voltas.values() for s in v]
    baixo.poe([Som(F(0), F(3), 43), Som(BARRA, F(3), 38)])
    baixo.poe([s for s in grave if s.inicio < 10], despedida)
    baixo.poe([Som(final, F(7), 31, 2)])

    # segundo violão: dedilhado em colcheias do começo ao fim, mais aberto na parte do meio
    onda = [(F(k, 2), F(2), i, 2 if k == 0 else -3) for k, i in enumerate((0, 1, 2, 3, 2, 1))]
    violao.poe(dedilhado("valsa", harmonia, F(0), final, (50, 64), melodias, onda))
    for k, n in enumerate((43, 50, 55, 59, 62, 67)):
        violao.poe([Som(final + F(k, 4), F(7) - F(k, 4), n, 2 - k)])

    # violoncelo na segunda e na terceira volta; na segunda, a sanfona só marca o segundo e o terceiro tempos do meio
    celo.poe(_linha(CELO, dois))
    celo.poe(_linha(CELO, tres))
    celo.poe(_linha([*CELO_A[:-1], (59, 7)], despedida))
    meio = [(F(1), F(3, 4), 0), (F(2), F(3, 4), -4)]
    violas.poe(acordes("valsa", harmonia, dois + 12, dois + 24, (55, 69), melodias, ritmo=meio))
    violas.poe(camada([(t, c) for t, c in harmonia if tres <= t < despedida], tres, despedida, (55, 67)))

    # terceira volta: a sanfona canta em sextas por baixo, e a celesta brilha uma oitava acima
    dueto = voltas[tres] + voltas[despedida]
    sanfona.poe([s for s in segunda_voz(voltas[dois], harmonia, SOL, 8) if s.inicio >= dois + F(47, 2)])
    sanfona.poe(segunda_voz([s for s in dueto if s.inicio < final], harmonia, SOL, 8) + [Som(final, F(7), 59)])
    celesta.poe([s for s in voltas[tres] if tres + F(23, 2) <= s.inicio < tres + F(47, 2)], transpoe=12)
    celesta.poe([Som(tres + q, F(1), n, -4) for q, n in ((2, 86), (5, 83), (8, 90), (26, 86), (29, 83), (32, 90))])
    celesta.poe([Som(final + 1 + F(k, 2), F(5) - F(k, 2), n, -k) for k, n in enumerate((79, 83, 86, 91))])
    violao.sons = sem_choques(violao.sons, melodias)
    violas.sons = sem_choques(violas.sons, melodias)

    a.secao(0, "INTRO", "Dedilhado")
    a.secao(um, "A", "Violão")
    a.secao(um + 12, "B", "Mais alto")
    a.secao(dois, "A", "Violoncelo")
    a.secao(dois + 12, "B", "Violas")
    a.secao(tres, "C", "Todos na sala")
    a.secao(despedida, "OUTRO", "Boa noite")
    a.dinamica((0, 58), (um, 64), (um + 12, 66), (um + 21, 76), (um + 36, 64), (dois, 68), (dois + 12, 70), (dois + 21, 82), (dois + 36, 70),
               (tres, 78), (tres + 12, 82), (tres + 21, 96), (tres + 26, 86), (despedida - F(1, 2), 80), (despedida - F(1, 2), 66), (final, 56))
    for t in (um, dois, tres):
        for x, y in ((F(-1, 2), 11), (F(23, 2), 23), (F(47, 2), 35)):
            a.frase(t + x, t + y, 7)
        a.respira(t + F(23, 2), 0.92, F(1))
        a.respira(t + F(47, 2), 0.88, F(1))
    for t in (dois, tres, despedida):
        a.respira(t - F(1, 2), 0.84, F(3, 2))
    a.andamento(dois - F(1, 2), 91)
    a.andamento(tres - F(1, 2), 94)
    a.andamento(despedida - F(1, 2), 82)
    a.desliza(despedida + 3, final, 58)
    a.acorde_final(4.1)
    return a
