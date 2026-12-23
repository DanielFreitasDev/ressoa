"""Ave Maria de Schubert, para violoncelo, harpa, cordas e coro. Uma estrofe inteira e a volta da segunda metade.

Canto, harpa e baixo são os da partitura. A introdução junta o primeiro meio compasso de cada um dos dois compassos do piano,
para o canto chegar em 6 s. Cordas, coro e violino só seguram as notas que a harpa desenha.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, menos, monta_trechos, move

BARRA = F(4)


def segura(sons: list[Som]) -> list[Som]:
    """As notas de cada tempo do arpejo, presas; a que se repete no tempo seguinte continua soando."""
    presas: list[Som] = []
    for k in sorted({s.inicio // 1 for s in sons}):
        for altura in sorted({s.altura for s in sons if s.inicio // 1 == k}):
            antes = next((i for i, s in enumerate(presas) if s.altura == altura and s.fim == k and k % 4 != 0), None)
            if antes is None:
                presas.append(Som(F(k), F(1), altura))
            else:
                presas[antes] = Som(presas[antes].inicio, k + 1 - presas[antes].inicio, altura)
    return presas


def monta() -> Arranjo:
    f = Fonte("105-ave-maria")
    a = Arranjo(105, "ave-maria", "Ave Maria (Ellens dritter Gesang, D. 839)", "Ave Maria (Ellen's Third Song, D. 839)", "classicos",
                tom=(10, False), formula=(4, 4), bpm=37, fonte=f,
                compositor="Franz Schubert", ano="1825",
                curiosidade="Nasceu como canção sobre versos de Walter Scott, em que a personagem Ellen reza à Virgem Maria.",
                curiosidade_en="It began as a song on verses by Walter Scott, in which the character Ellen prays to the Virgin Mary.")
    c = f.compasso
    estrofe = BARRA
    volta = estrofe + c(16) - c(3)  # depois da ponte (c. 14-15), a segunda metade do canto volta
    trechos = [(c(1), c(1) + 2, 0), (c(2), c(2) + 2, 2), (c(3), c(16), estrofe), (c(9), f.fim, volta)]
    a.fim = volta + f.fim - c(9)
    despedida = volta + c(14) - c(9)

    mel = a.faixa("MELODY", "cello", "Violoncelo, o canto", nivel=4, reverb=0.35)
    violino = a.faixa("COUNTER", "violin", "Violino, oitava acima", nivel=-4, pan=-0.25, reverb=0.4)
    cordas = a.faixa("HARMONY", "string-ensemble", "Cordas em surdina", nivel=-4, pan=0.2, reverb=0.4)
    coro = a.faixa("PAD", "synth-choir", "Coro", nivel=4, reverb=0.5)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa", nivel=2, pan=-0.15, reverb=0.35)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-2, reverb=0.3)

    a.melodia(c(3), c(14) + 1, estrofe)
    a.melodia(c(9), c(14) + 1, volta)
    # as notinhas do canto (c. 4, 8, 11 e 12); a figura é curta onde a nota anterior, que cede o tempo, também é
    a.apojatura(estrofe + c(4) - c(3) + 3, [74, 72], F(1, 8))
    a.apojatura(estrofe + c(8) - c(3) + F(5, 3), [72, 70], F(1, 24))
    for em in (estrofe - c(3), volta - c(9)):
        a.apojatura(em + c(11) + 2, [77], F(1, 12))
        a.apojatura(em + c(12), [74], F(1, 8))
    dobra = sorted((s for s in mel.sons if s.inicio >= volta), key=lambda s: s.inicio)  # com as notinhas
    dobra = [replace(s, duracao=min(s.duracao, p.inicio - s.inicio)) for s, p in zip(dobra, dobra[1:])] + dobra[-1:]
    violino.poe(dobra, transpoe=12)

    # a harpa toca a mão direita do piano: na altura escrita quando está só, uma oitava abaixo quando há canto
    arpejo = monta_trechos(f, trechos, 1)
    cantando = lambda t: any(s.inicio // 1 <= t < s.fim for s in mel.sons) or estrofe <= t < estrofe + 44 or volta <= t < despedida
    acorde_final = [s for s in arpejo if s.duracao > 1]
    arpejo = menos(arpejo, acorde_final)
    harpa.poe([s for s in arpejo if not cantando(s.inicio)])
    harpa.poe([s for s in arpejo if cantando(s.inicio)], transpoe=-12)
    # sem canto, o violino segura a ponta de cada tempo do arpejo: é a linha que desce até o fim
    for de, ate in ((volta - 6, volta), (despedida + 2, a.fim - BARRA)):
        ponta = [max((s for s in arpejo if s.inicio // 1 == k), key=lambda s: s.altura) for k in range(int(de), int(ate))]
        violino.poe([Som(F(s.inicio // 1), F(1), s.altura, 6) for s in ponta])
    graves = monta_trechos(f, trechos, 2)
    ultimo = a.fim - BARRA
    dedos = sorted({s.altura for s in acorde_final + graves if s.inicio == ultimo} | {65, 70, 74})
    for k, altura in enumerate(dedos):
        harpa.poe([Som(ultimo + F(k, 6), a.fim - ultimo - F(k, 6), altura, -k)])
    # a mão esquerda é em oitavas: a de cima na harpa, a de baixo no contrabaixo, presa até o próximo tempo
    for t in sorted({s.inicio for s in graves if s.inicio < ultimo}):
        par = sorted(s.altura for s in graves if s.inicio == t)
        harpa.poe([Som(t, F(1), par[-1], 2)])
        baixo.poe([Som(t, F(1), par[0] if par[0] >= 28 else par[-1])])
    baixo.poe([Som(ultimo, a.fim - ultimo, 34)])

    # notas presas do arpejo: cordas no meio da estrofe, coro e cordas na volta
    abaixo = segura([Som(s.inicio, s.duracao, s.altura - 12) for s in arpejo])
    meio = estrofe + c(9) - c(3)
    cordas.poe([s for s in abaixo if meio <= s.inicio < volta])
    cordas.poe([s for s in abaixo if volta <= s.inicio < despedida + 8 and s.altura < 60])
    coro.poe([s for s in abaixo if volta <= s.inicio < despedida + 8])
    coro.poe([Som(ultimo, a.fim - ultimo, n, -6) for n in (58, 62, 65)])
    cordas.poe([Som(ultimo, a.fim - ultimo, n, -4) for n in (46, 53, 58)])

    a.acordes(acordes_das_notas(arpejo + graves + acorde_final, F(0), a.fim, F(1)))
    a.secao(0, "INTRO", "Harpa")
    a.secao(estrofe, "A", "Ave Maria")
    a.secao(meio, "B", "Entram as cordas")
    a.secao(volta, "C", "Coro e violino")
    a.secao(despedida, "OUTRO", "Despedida")
    a.dinamica((0, 52), (estrofe, 58), (estrofe + 12, 66), (estrofe + 20, 62), (meio, 66), (meio + 10, 80), (meio + 16, 66), (meio + 20, 58),
               (volta - 4, 54), (volta, 70), (volta + 8, 84), (volta + 10, 94), (volta + 14, 86), (volta + 16, 76), (despedida, 62), (a.fim, 48))
    for de, ate in [(0, 8), (8, 16), (16, 24), (24, 32), (32, 40), (40, 45)]:
        a.frase(estrofe + de, estrofe + ate, 8)
    for de, ate in [(0, 8), (8, 16), (16, 21)]:
        a.frase(volta + de, volta + ate, 8)
    a.respira(estrofe, 0.92)
    a.respira(meio, 0.9)
    a.respira(meio + 16, 0.88)
    a.respira(volta, 0.88)
    a.andamento(volta, 39)
    a.respira(volta + 16, 0.82, F(2))
    a.andamento(volta + 16, 36)
    a.desliza(despedida + 8, ultimo, 30)
    a.andamento(ultimo, 49)  # o acorde escrito tem quatro tempos: a 30 por minuto ele se arrastaria por 8 s
    return a
