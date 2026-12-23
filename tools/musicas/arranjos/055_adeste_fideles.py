"""Adeste Fideles, para órgão, coro, trompetes e sinos: o hino enche a igreja aos poucos.

As quatro vozes são as do hinário. O "Venite adoremus" já cresce por entradas na partitura (duas vozes, três, quatro), e o
arranjo segue essa ideia: cada entrada traz mais gente. Sinos, tímpano e a linha aguda dos violinos são deste arranjo.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, corta
from levadas import contracanto

# tempos da partitura: o canto começa na anacruse (tempo 3), e o refrão, na do compasso 14
CANTO, REFRAO, FIM = F(3), F(51), F(83)
VOLTA = FIM - CANTO
TIMPANO = {9: 45, 4: 40, 2: 50}


def _acorde(harmonia: list, t: F):
    return [c for quando, c in harmonia if quando <= t][-1]


def monta() -> Arranjo:
    f = Fonte("055-adeste-fideles")
    a = Arranjo(55, "adeste-fideles", "Adeste Fideles", "O Come, All Ye Faithful (Adeste Fideles)", "natal", tom=(9, False), formula=(4, 4),
                bpm=98, fonte=f,
                compositor="John Francis Wade", ano="c. 1743",
                curiosidade="Os manuscritos mais antigos do hino têm a assinatura de John Francis Wade, inglês que vivia de copiar "
                            "partituras na França.",
                curiosidade_en="The oldest known manuscripts of the hymn are signed by John Francis Wade, an Englishman who made a "
                               "living copying music in France.")
    segunda = VOLTA                          # quanto somar ao tempo da partitura na segunda volta
    ultimo = CANTO + 2 * VOLTA - REFRAO      # e no refrão final
    final = ultimo + 80
    a.fim = final + 8

    a.faixa("MELODY", "pipe-organ", "Órgão, soprano", reverb=0.45)
    orgao = a.faixa("HARMONY", "pipe-organ", "Órgão, contralto e tenor", nivel=7, pan=-0.1, reverb=0.45)
    pedaleira = a.faixa("BASS", "pipe-organ", "Pedaleira do órgão", nivel=1, reverb=0.4)
    coro = a.faixa("PAD", "synth-choir", "Coro", nivel=8, reverb=0.5)
    trompetes = a.faixa("COUNTER", "trumpet", "Trompetes", nivel=3, pan=0.25, reverb=0.4)
    violinos = a.faixa("COUNTER", "violin", "Violinos, por cima", nivel=-1, pan=-0.3, reverb=0.4)
    sinos = a.faixa("COUNTER", "tubular-bells", "Sinos", nivel=-3, pan=0.35, reverb=0.5)
    timpano = a.faixa("BASS", "timpani", "Tímpano", nivel=-3, pan=0.1, reverb=0.4)

    soprano, contralto, tenor, grave = (f.le(F(0), FIM, p) for p in range(4))
    lida = acordes_das_notas(soprano + contralto + tenor + grave, F(0), FIM, F(1))
    harmonia = a.acordes(lida) + a.acordes([(t, c) for t, c in lida if t >= CANTO], segunda)
    harmonia += a.acordes([(t, c) for t, c in lida if t >= REFRAO], ultimo)

    m1 = a.melodia(CANTO, FIM, CANTO)
    m2 = a.melodia(CANTO, FIM, CANTO + segunda)
    m3 = a.melodia(REFRAO, FIM, REFRAO + ultimo)
    a.fermata(F(7))
    for de, desloca in ((CANTO, F(0)), (CANTO, segunda), (REFRAO, ultimo)):
        orgao.poe(corta(contralto + tenor, de, FIM), desloca)
        pedaleira.poe(corta(grave, de, FIM), desloca)
    for desloca in (segunda, ultimo):  # o registro de 16 pés: a pedaleira dobra uma oitava abaixo quando todos tocam
        pedaleira.poe([s for s in corta(grave, REFRAO + 16, FIM) if s.altura >= 48], desloca, transpoe=-12)

    # o coro entra na segunda volta: três vozes na estrofe, e as entradas do refrão com o soprano junto
    coro.poe(corta(contralto + tenor, CANTO, REFRAO), segunda)
    coro.poe(corta(soprano + contralto + tenor, REFRAO + 8, FIM), segunda)
    coro.poe(corta(soprano + contralto + tenor, REFRAO, FIM), ultimo, forca=2)

    # trompetes: a terceira entrada do refrão e, no fim, o refrão inteiro, com o contralto como segundo trompete
    trompetes.poe(corta(soprano, REFRAO + 16, FIM), segunda)
    trompetes.poe(corta(soprano, REFRAO, FIM), ultimo, forca=3)
    trompetes.poe(corta(contralto, REFRAO + 16, FIM), ultimo, forca=-6)

    # violinos: notas longas por cima, da metade da segunda estrofe em diante
    # nos compassos 31 e 32 a harmonia muda a cada tempo, e a linha anda junto com ela
    alto = [s for s in contracanto(harmonia, segunda + 36, segunda + REFRAO, (76, 88), m2) if not 120 <= s.inicio < 128]
    violinos.poe(alto + [Som(F(t), F(d), n) for t, d, n in ((120, 1, 81), (121, 1, 80), (122, 2, 81), (124, 1, 80), (125, 3, 81))])
    violinos.poe(corta(soprano, REFRAO + 16, FIM), ultimo, transpoe=12)

    # sinos: dois toques abrem a música, e no refrão final eles marcam cada compasso com uma nota do acorde
    sinos.poe([Som(F(0), F(4), 69, 16), Som(F(2), F(4), 69, 6)])
    sinos.poe([Som(CANTO + segunda - 3 + k, F(4), n, -4) for k, n in enumerate((69, 76))])
    for k in range(int(ultimo + 52), int(final), 2):
        # o sino dura dois tempos: a nota precisa servir aos dois acordes
        agora, depois = _acorde(harmonia, F(k)).classes, _acorde(harmonia, F(k + 1)).classes
        classe = next((agora[i] for i in ((0, 2, 1) if k % 4 == 0 else (2, 0, 1)) if agora[i] in depois), agora[0])
        sinos.poe([Som(F(k), F(2 if classe in depois else 1), next(n for n in range(64, 77) if n % 12 == classe), 0 if k % 4 == 0 else -8)])
    sinos.poe([Som(final + F(3 * k, 4), F(4) - F(3 * k, 4), n, -k) for k, n in enumerate((69, 76, 73, 69, 64))])

    # tímpano: só nas notas em que o baixo é Lá, Mi ou Ré
    def bate(de: F, ate: F, desloca: F) -> None:
        for s in corta(grave, de, ate):
            if s.inicio % 2 == 0 and s.altura % 12 in TIMPANO:
                timpano.poe([Som(s.inicio + desloca, F(1), TIMPANO[s.altura % 12], 0 if s.inicio % 4 == 0 else -6)])
    bate(REFRAO + 16, F(80), segunda)
    bate(REFRAO + 16, F(80), ultimo)
    rufo = lambda t, tempos, altura, de, ate: [Som(t + F(k, 6), F(1, 6), altura, round(de + (ate - de) * k / (6 * tempos))) for k in range(6 * tempos)]
    timpano.poe(rufo(ultimo + REFRAO - 1, 1, 40, -16, -4))
    timpano.poe([Som(ultimo + REFRAO + t, F(1), n, 0) for t, n in ((0, 45), (8, 45))])
    timpano.poe(rufo(final - 2, 2, 40, -14, 2))
    timpano.poe(rufo(final, 3, 45, 0, -14) + [Som(final + 3, F(1), 45, 4)])

    # o último acorde segura até o fim em todos os naipes
    for faixa in (orgao, pedaleira, coro, trompetes, violinos):
        faixa.sons = [replace(s, duracao=F(7)) if s.inicio == final else s for s in faixa.sons]

    a.secao(0, "INTRO", "Sinos")
    a.secao(F(4), "A", "Órgão")
    a.secao(F(52), "B", "Venite adoremus")
    a.secao(segunda + 4, "A", "O coro chega")
    a.secao(segunda + 52, "B", "Cada entrada, mais vozes")
    a.secao(ultimo + 52, "C", "Todos")
    a.secao(final, "OUTRO", "Último acorde")
    a.dinamica((0, 60), (CANTO, 60), (F(32), 66), (REFRAO, 58), (REFRAO + 8, 64), (REFRAO + 16, 74), (FIM, 68),
               (FIM, 66), (segunda + 35, 74), (segunda + REFRAO, 66), (segunda + REFRAO + 8, 76), (segunda + REFRAO + 16, 86), (ultimo + REFRAO, 88),
               (ultimo + REFRAO, 90), (ultimo + REFRAO + 16, 98), (final, 106))
    for desloca in (F(0), segunda):
        for x, y in ((3, 19), (19, 35), (35, 51), (51, 59), (59, 67), (67, 83)):
            a.frase(desloca + x, desloca + y, 6)
    for x, y in ((51, 59), (59, 67), (67, 80)):
        a.frase(ultimo + x, ultimo + y, 6)
    for t in (F(35), REFRAO, FIM, segunda + 35, segunda + REFRAO):
        a.respira(t, 0.9)
    a.respira(ultimo + REFRAO, 0.78, F(2))
    a.andamento(segunda + CANTO, 102)
    a.andamento(ultimo + REFRAO, 94)
    a.desliza(final - 8, final, 62)
    a.acorde_final(3.8, de=final)
    return a
