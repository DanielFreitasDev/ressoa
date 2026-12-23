"""Luar do Sertão, toada para sanfona, viola caipira, violão, flauta e violoncelo. Refrão, estrofe, refrão, estrofe, refrão.

Melodia e cifra vêm de c.abc. Da edição antiga para canto e piano (ref-musicabrasilis-canto-piano.pdf, em Si bemol) saem o
andamento, o baixo cromático da introdução, as sextas do coro e o pedal agudo que ali acompanha a estrofe, "muito suave".
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, cifra, move
from levadas import GANZA, SURDO_MUDO, TRIANGULO, TRIANGULO_MUDO, baixo, contracanto, dedilhado, percussao, sem_choques

BARRA = F(4)
# a segunda voz do coro, nas sete barras de cada frase do refrão: (nota longa, nota curta)
CORO = [(64, 67), (72, 71), (69, 67), (65, 64), (62, 65)]
CORO_1, CORO_2 = CORO + [(59, 59), (60, None)], CORO + [(59, 65), (64, None)]


def coro(em: F) -> list[Som]:
    """As duas frases do refrão; `em` é a barra da primeira nota longa."""
    sons = []
    for frase, inicio in ((CORO_1, em), (CORO_2, em + 8 * BARRA)):
        for k, (longa, curta) in enumerate(frase):
            t = inicio + k * BARRA
            sons.append(Som(t, F(3) if curta else F(7, 2), longa))
            if curta:
                sons.append(Som(t + 3, F(1), curta))
    return sons


def monta() -> Arranjo:
    f = Fonte("093-luar-do-sertao")
    a = Arranjo(93, "luar-do-sertao", "Luar do Sertão", "Luar do Sertão (Moonlight of the Backlands)", "brasil", tom=(0, False), formula=(4, 4),
                bpm=132, fonte=f,
                compositor="João Pernambuco", ano="1914",
                curiosidade="A letra é de Catulo da Paixão Cearense, que ficou com todos os direitos. A melodia só mais tarde foi "
                            "creditada a João Pernambuco.",
                curiosidade_en="The words are by Catulo da Paixão Cearense, who got all the royalties. João Pernambuco was only later "
                               "credited with the tune.")
    c = f.compasso
    em = lambda k: BARRA * k
    # (de, até, onde): cada trecho começa na barra da anacruse
    REFRAO_1, VERSO_1, REFRAO_2, VERSO_2, REFRAO_3, CODA = (em(k) for k in (3, 19, 35, 51, 67, 82))
    trechos = [(c(1), c(17), REFRAO_1), (c(17), c(33), VERSO_1), (c(33), c(49), REFRAO_2), (c(17), c(33), VERSO_2), (c(33), c(48), REFRAO_3), (c(49), f.fim, CODA)]
    a.fim = em(85)
    a.faixa("MELODY", "accordion", "Sanfona", reverb=0.25)
    viola = a.faixa("COUNTER", "ukulele", "Viola caipira", nivel=2, pan=-0.35, reverb=0.2)
    flauta = a.faixa("COUNTER", "flute", "Flauta", nivel=-2, pan=0.35, reverb=0.3)
    violoncelo = a.faixa("COUNTER", "cello", "Violoncelo", nivel=0, pan=0.2, reverb=0.3)
    violao = a.faixa("ARPEGGIO", "guitar", "Violão", nivel=3, pan=-0.15, reverb=0.2)
    harpa = a.faixa("EFFECTS", "harp", "Harpa, o luar", nivel=2, pan=0.3, reverb=0.4)
    contrabaixo = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=0, reverb=0.15)
    ritmo = a.faixa("DRUMS", "kit-brazil", "Surdo, ganzá e triângulo", nivel=-8)

    versos = {onde: a.melodia(de, ate, onde) for de, ate, onde in trechos}
    a.fermata(F(12))
    canto = next(x for x in a.faixas if x.papel == "MELODY").sons

    troca = {}
    for de, ate, onde in trechos:
        for t, acorde in f.cifras(de, ate):
            troca[onde + t] = acorde
    # a introdução do piano antigo: o baixo desce Mi, Ré sustenido, Ré, Sol; a anacruse fica na dominante
    del troca[REFRAO_1 + F(5, 2)]
    troca |= {F(0): cifra("C/E"), em(1): cifra("D#dim7"), em(2): cifra("G7/D"), REFRAO_1: cifra("G7")}
    harmonia = a.acordes(sorted(troca.items(), key=lambda x: x[0]))

    def grave(de: F, ate: F, anda: bool) -> list[Som]:
        """Raiz e quinta, a pisada da toada; sem andar, só a raiz presa."""
        return baixo("toada", harmonia, de, ate, (31, 50)) if anda else [
            Som(s.inicio, F(7, 2), s.altura) for s in baixo("toada", harmonia, de, ate, (31, 50)) if s.inicio % BARRA == 0]

    contrabaixo.poe(grave(F(0), REFRAO_1 + BARRA, False))
    contrabaixo.poe(grave(REFRAO_1 + BARRA, VERSO_2, True))
    contrabaixo.poe(grave(VERSO_2, VERSO_2 + em(8), False))
    contrabaixo.poe(grave(VERSO_2 + em(8), CODA, True))

    colcheias = [(F(k, 2), F(1), i, v) for k, (i, v) in enumerate(((0, 2), (2, -4), (1, -2), (3, 0), (2, -4), (1, -4), (3, -2), (1, -6)))]
    toada = [(F(0), F(3, 2), 0, 2), (F(1), F(1), 2, -2), (F(3, 2), F(1), 3, -4), (F(5, 2), F(1), 1, -2), (F(3), F(1), 2, -2), (F(7, 2), F(1, 2), 3, -6)]
    violao.poe(dedilhado("toada", harmonia, F(0), REFRAO_1 + BARRA, (52, 72), None, colcheias))
    violao.poe(dedilhado("toada", harmonia, REFRAO_1 + BARRA, VERSO_1, (50, 69), canto, toada))
    violao.poe(dedilhado("toada", harmonia, VERSO_1, REFRAO_2, (50, 69), canto, toada))
    violao.poe(dedilhado("toada", harmonia, REFRAO_2, VERSO_2, (50, 69), canto, colcheias))
    violao.poe(dedilhado("toada", harmonia, VERSO_2, REFRAO_3, (50, 69), canto, toada))
    violao.poe(dedilhado("toada", harmonia, REFRAO_3, CODA, (50, 69), canto, colcheias), forca=2)

    violao.sons = sem_choques(violao.sons, canto)

    # viola caipira: as sextas do coro nos refrões e, na estrofe, o ponteio que responde quando a sanfona para
    viola.poe([s for s in coro(REFRAO_1 + BARRA) if s.inicio >= REFRAO_1 + em(9)])
    viola.poe(coro(REFRAO_2 + BARRA))
    viola.poe(coro(REFRAO_3 + BARRA), forca=2)
    ponteio = [(F(k, 2), F(1), i, v) for k, (i, v) in enumerate(((1, 0), (2, -4), (3, 2), (2, -4)))]
    for t in (VERSO_1 + em(7), VERSO_2 + em(7), REFRAO_2 + em(7), REFRAO_3 + em(7)):
        viola.poe(dedilhado("toada", harmonia, t + 1, t + 5, (64, 81), None, ponteio, F(2)))
    violoncelo.poe(contracanto(harmonia, VERSO_1 + em(9), VERSO_1 + em(15), (50, 65), canto, F(4)))
    violoncelo.poe(contracanto(harmonia, REFRAO_2 + BARRA, VERSO_2, (50, 65), canto, F(2)), forca=1)
    violoncelo.poe(contracanto(harmonia, VERSO_2 + BARRA, REFRAO_3, (50, 64), canto, F(4)), forca=-2)
    violoncelo.poe(contracanto(harmonia, REFRAO_3 + BARRA, CODA, (50, 65), canto, F(2)), forca=3)

    # flauta: canto alto na segunda metade do refrão do meio, na estrofe da lua e no último refrão
    flauta.poe(contracanto(harmonia, REFRAO_2 + em(9), REFRAO_2 + em(15), (76, 88), canto, F(4)))
    flauta.poe([s for s in move(versos[VERSO_2], F(0), 12) if s.inicio >= VERSO_2 + em(8)], forca=-3)
    flauta.poe([s for s in move(versos[REFRAO_3], F(0), 12) if s.inicio >= REFRAO_3 + em(8)])

    # o pedal do piano antigo na estrofe: Sol e Dó, Sol e Ré, no alto
    pedal = [79, 84, 79, 86, 79, 86, 79, 86]
    for k in range(8):
        harpa.poe([Som(VERSO_2 + em(1 + k), F(4), pedal[k]), Som(VERSO_2 + em(1 + k) + 2, F(2), pedal[k] - 12, -8)])
    ondas = [(F(k, 2), F(3, 2), i, v) for k, (i, v) in enumerate(((0, 2), (1, -4), (2, -2), (3, 0), (4, 2), (3, -4), (2, -4), (1, -6)))]
    harpa.poe(dedilhado("toada", harmonia, REFRAO_3 + em(9), CODA, (60, 88), None, ondas), forca=-2)

    ritmo.poe(percussao("toada", VERSO_1 + BARRA, REFRAO_2, 8, {GANZA, SURDO_MUDO}))
    ritmo.poe(percussao("toada", REFRAO_2, VERSO_2, 8, {GANZA, SURDO_MUDO}, forca=3))
    ritmo.poe(percussao("toada", VERSO_2 + em(9), REFRAO_3, 0, {GANZA}))
    ritmo.poe(percussao("toada", REFRAO_3, CODA, 8, {GANZA, SURDO_MUDO}, forca=5))
    for de, ate in ((REFRAO_2 + BARRA, VERSO_2), (REFRAO_3 + BARRA, CODA)):
        for t in range(int(de), int(ate), 2):
            ritmo.poe([Som(F(t), F(1, 2), TRIANGULO_MUDO, -10), Som(F(t + 1), F(1), TRIANGULO, -8)])

    # a última nota: Dó maior aberto, a harpa sobe
    dura = a.fim - CODA
    contrabaixo.poe([Som(CODA, dura, 36, 2)])
    violoncelo.poe([Som(CODA, dura, 55)])
    flauta.poe([Som(CODA, dura, 79, -4)])
    viola.poe([Som(CODA + F(k, 8), dura - F(k, 8), n) for k, n in enumerate((64, 67, 72, 76))])
    violao.poe([Som(CODA + F(k, 8), dura - F(k, 8), n) for k, n in enumerate((48, 52, 55, 60, 64))])
    harpa.poe([Som(CODA + 1 + F(k, 2), dura - 1 - F(k, 2), n, -2 * k) for k, n in enumerate((60, 64, 67, 72, 76, 79, 84, 88, 91, 96))])

    for t, tipo, rotulo in ((F(0), "INTRO", "Violão ao luar"), (REFRAO_1 + BARRA, "A", "Refrão, sanfona"), (VERSO_1 + BARRA, "B", "Estrofe, com ganzá"),
                            (REFRAO_2 + BARRA, "A", "Refrão em duas vozes"), (VERSO_2 + BARRA, "B", "Estrofe da lua, com harpa"),
                            (REFRAO_3 + BARRA, "A", "Último refrão, todos"), (CODA, "OUTRO", "A noite fica")):
        a.secao(t, tipo, rotulo)
    a.dinamica((0, 60), (REFRAO_1, 66), (REFRAO_1 + BARRA, 72), (REFRAO_1 + em(9), 76), (VERSO_1, 72), (VERSO_1 + BARRA, 78), (VERSO_1 + em(9), 82), (REFRAO_2, 80),
               (REFRAO_2 + BARRA, 87), (REFRAO_2 + em(9), 91), (VERSO_2, 82), (VERSO_2 + BARRA, 68), (VERSO_2 + em(9), 74), (REFRAO_3, 86),
               (REFRAO_3 + BARRA, 93), (REFRAO_3 + em(9), 99), (CODA - BARRA, 90), (CODA, 82), (a.fim, 70))
    for t in (REFRAO_1, VERSO_1, REFRAO_2, VERSO_2, REFRAO_3):
        for k in (0, 8):
            a.frase(t + em(k), t + em(k + 8), 8)
    for t in (REFRAO_1 + BARRA, VERSO_2 + BARRA, REFRAO_3 + BARRA):
        a.respira(t, 0.82, F(3, 2))
        a.andamento(t, 132 if t != VERSO_2 + BARRA else 126)
    a.andamento(REFRAO_2 + BARRA, 136)
    a.andamento(REFRAO_3 + BARRA, 134)
    a.desliza(CODA - em(2), CODA, 92)
    a.acorde_final(4.8)
    return a
