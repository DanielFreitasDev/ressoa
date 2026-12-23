"""Peixe Vivo como moda de viola: duas violas em terças, violão, clarinete de seresta, vibrafone e percussão leve.

Melodia e cifras vêm da fonte. A forma é estrofe, refrão, estrofe, refrão e estrofe; no refrão o vibrafone faz a água.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, progressao
from levadas import ARO, GANZA, SURDO, SURDO_MUDO, abre_acorde, baixo, camada, contracanto, dedilhado, segunda_voz, sem_choques

BARRA = F(2)
TOM = 7  # a fonte está em Dó; em Sol a viola canta nas cordas agudas
SOL_MAIOR = [7, 9, 11, 0, 2, 4, 6]
ESTROFE = "G7 | C | G7 | C | G7 | C | G7 | C"
REFRAO = "C7 | F | F | C | C C7 | F | F | C | C"
ESTROFE_2 = "Dm7 G7 | Em7 Am7 | Dm7 G7 | C | Dm7 G7 | Em7 Am7 | Dm7 G7 | C"
REFRAO_2 = "C7 | F | D7/F# | C/G | C C7 | F | D7/F# | C/G G7 | C"
ESTROFE_3 = "G7 | C | G7 | C A7 | Dm7 G7 | C | Dm7 G7 | C"


def ondas(harmonia: list, t: F, dura: F) -> list[Som]:
    """O vibrafone sobe e desce pelo acorde em semicolcheias, como água que se mexe."""
    saida = []
    for k in range(int(dura * 4)):
        inicio = t + F(k, 4)
        acorde = [c for q, c in harmonia if q <= inicio][-1]
        troca = min([q for q, _ in harmonia if q > inicio], default=inicio + 1)
        n = abre_acorde(acorde, 74, 89, None, 4)
        saida.append(Som(inicio, min(F(1), troca - inicio), n[[0, 1, 2, 3, 2, 1, 2, 1][k % 8]], -abs(k - 3)))
    return saida


def monta() -> Arranjo:
    f = Fonte("070-peixe-vivo")
    a = Arranjo(70, "peixe-vivo", "Peixe Vivo", "Peixe Vivo (Living Fish)", "brasil-infantil",
                tom=(7, False), formula=(2, 4), bpm=102, fonte=f,
                pais=("Brasil", "Brazil"),
                curiosidade="Em 1976, a multidão cantou Peixe Vivo no enterro de Juscelino Kubitschek, em Brasília. Era a música que o "
                            "identificava.",
                curiosidade_en="In 1976, the crowd sang Peixe Vivo at the funeral of former president Juscelino Kubitschek, in Brasília. "
                               "It was the song people linked with him.")
    um = 2 * BARRA
    refrao = um + 8 * BARRA
    dois = refrao + 9 * BARRA
    refrao_2 = dois + 8 * BARRA
    tres = refrao_2 + 9 * BARRA
    adeus = tres + 8 * BARRA
    ultimo = adeus + 2 * BARRA
    a.fim = adeus + 4 * BARRA
    a.faixa("MELODY", "guitar", "Primeira viola", reverb=0.2)
    viola = a.faixa("COUNTER", "guitar", "Segunda viola", nivel=2, pan=0.4, reverb=0.2)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinete", nivel=-4, pan=-0.2, reverb=0.3)
    agua = a.faixa("ARPEGGIO", "vibraphone", "Vibrafone, a água", nivel=-2, pan=0.2, reverb=0.4)
    violao = a.faixa("ARPEGGIO", "guitar", "Violão", nivel=2, pan=-0.4, reverb=0.15)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas", nivel=-1, reverb=0.35)
    grave = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-2)
    ritmo = a.faixa("DRUMS", "kit-brazil", "Surdo, aro e ganzá", nivel=-6)

    # a fonte inteira já traz estrofe, refrão e estrofe; depois ela volta a partir do refrão
    primeira = a.melodia(0, 51, um - 1, transpoe=TOM)
    segunda = a.melodia(18, 51, refrao_2 + 1, transpoe=TOM)
    final = a.melodia(46, 51, adeus + 1, transpoe=TOM)  # "fora da água fria"
    a.fermata(F(7, 2))
    tudo = primeira + segunda + final

    def trecho(sons: list[Som], de: F, ate: F) -> list[Som]:
        return [s for s in sons if de <= s.inicio < ate]

    def em_sol(texto: str) -> list:
        return [(t, c.transpoe(TOM)) for t, c in progressao(texto, BARRA)]

    harmonia = a.acordes(em_sol("G7 | C"))
    for t, texto in ((um, ESTROFE), (refrao, REFRAO), (dois, ESTROFE_2), (refrao_2, REFRAO_2), (tres, ESTROFE_3), (adeus, "C | G7 | C | C")):
        harmonia += a.acordes(em_sol(texto), t)

    # ponteio das duas violas, em terças
    ponteio = [(77, 74), (76, 72), (74, 71), (71, 67), (72, 67)]
    viola.poe([Som(F(k, 2), F(1, 2) if k < 4 else F(1), n + TOM - 12, 4) for k, par in enumerate(ponteio) for n in par])
    grave.poe([Som(F(0), F(3, 2), 38), Som(F(2), F(1), 43)])

    # violão: polegar no baixo e os outros dedos respondendo
    ponta = [(F(0), F(1), 0, 2), (F(1, 2), F(1, 2), 2, -3), (F(3, 4), F(1, 2), 3, -5), (F(1), F(1), 1, 0), (F(3, 2), F(1, 2), 3, -3), (F(7, 4), F(1, 4), 2, -6)]
    # nos refrões ele abre o acorde devagar, e o desenho miúdo volta com a estrofe
    aberto = [(F(0), F(2), 0, 2), (F(1, 2), F(3, 2), 1, -4), (F(1), F(1), 2, -1), (F(1), F(1), 3, -3)]
    for x, y, desenho in ((um, refrao, ponta), (refrao, dois, aberto), (dois, refrao_2, ponta), (refrao_2, tres, aberto), (tres, ultimo, ponta)):
        violao.poe(sem_choques(dedilhado("ciranda", harmonia, x, y, (50, 66), tudo, desenho), tudo))
    grave.poe(baixo("ciranda", harmonia, refrao, dois, (33, 48), so_tonica=True))
    grave.poe(baixo("ciranda", harmonia, dois, ultimo, (33, 48)))

    # segunda viola: entra no meio da primeira estrofe, como dupla caipira
    viola.poe(segunda_voz(trecho(primeira, um + 7, refrao), harmonia, SOL_MAIOR))
    viola.poe(segunda_voz(trecho(primeira, dois - 1, refrao_2), harmonia, SOL_MAIOR))
    viola.poe(segunda_voz(trecho(segunda, tres - 1, adeus), harmonia, SOL_MAIOR))
    viola.poe(segunda_voz(final, harmonia, SOL_MAIOR))

    # refrões: a água do vibrafone; no segundo, o clarinete dobra o canto e as cordas sobem
    for t, compassos in ((refrao, (0, 3, 7)), (refrao_2, (0, 3, 7))):
        for c in compassos:
            agua.poe(ondas(harmonia, t + c * BARRA + (1 if c else 0), F(2) if c else F(1)))
    clarinete.poe(sem_choques(contracanto(harmonia, refrao + BARRA, dois, (57, 67), primeira), tudo))
    clarinete.poe(trecho(segunda, refrao_2 + 1, tres - 1), forca=5)
    cordas.poe(sem_choques(camada(harmonia, refrao_2, tres, (55, 70)), tudo))

    # última estrofe: contracanto de seresta e a água sem parar
    seresta = [(59, 1), (62, 1), (64, 1), (67, 1), (65, 1), (62, 1), (64, 1), (61, 1), (62, 1), (59, 1), (60, 1), (64, 1), (65, 1), (62, 1), (60, F(3, 2))]
    t = tres
    for altura, dura in seresta:
        clarinete.poe([Som(t, F(dura), altura + TOM - 12, 6)])
        t += dura
    cordas.poe(sem_choques(camada(harmonia, tres, adeus, (55, 70)), tudo), forca=-3)

    leve = [(F(k, 4), GANZA, -4 if k % 4 == 2 else -14) for k in range(8)]
    toques = leve + [(F(0), SURDO_MUDO, 2), (F(3, 4), SURDO_MUDO, -8), (F(1), ARO, -2), (F(3, 2), SURDO_MUDO, -4)]
    ritmo.poe([Som(refrao + c * BARRA + q, F(1, 4), p, x - 4) for c in range(9) for q, p, x in leve])
    ritmo.poe([Som(dois + c * BARRA + q, F(1, 4), p, x) for c in range(8) for q, p, x in toques])
    ritmo.poe([Som(refrao_2 + c * BARRA + q, F(1, 4), p, x) for c in range(9) for q, p, x in toques])
    ritmo.poe([Som(tres + c * BARRA + q, F(1, 4), p, x + 2) for c in range(8) for q, p, x in toques])
    ritmo.poe([Som(t, F(1, 4), SURDO, 2) for t in (refrao_2, tres, adeus)])

    # despedida: o peixe mergulha
    violao.poe([Som(ultimo + F(k, 10), F(4) - F(k, 10), n) for k, n in enumerate((43, 50, 55, 59, 62))])
    grave.poe([Som(ultimo, F(4), 43)])
    cordas.poe([Som(ultimo, F(4), n, -6) for n in (55, 59, 62)])
    agua.poe([Som(ultimo + F(3, 4) + F(k, 4), F(3, 2), n, -k) for k, n in enumerate((86, 83, 79, 83, 79, 74))])

    a.secao(0, "INTRO", "Ponteio")
    a.secao(um, "A", "Como pode o peixe vivo")
    a.secao(refrao, "B", "Como poderei viver")
    a.secao(dois, "A", "Dupla de violas")
    a.secao(refrao_2, "B", "Sem a tua companhia")
    a.secao(tres, "A", "Todos à beira do rio")
    a.secao(adeus, "OUTRO", "Fora da água fria")
    a.dinamica((0, 70), (um, 72), (refrao, 74), (refrao, 66), (refrao + 12, 76), (dois - 1, 70), (dois, 76), (refrao_2, 80), (refrao_2 + 12, 92),
               (tres - 1, 84), (tres, 88), (adeus, 90), (adeus + 1, 70), (ultimo, 60), (a.fim, 46))
    for t in (um, dois, tres):
        a.frase(t - 1, t + 7, 7)
        a.frase(t + 7, t + 16, 7)
    for t in (refrao, refrao_2):
        a.frase(t + 1, t + 9, 9)
        a.frase(t + 9, t + 17, 9)
        a.respira(t + 1, 0.9)
    a.andamento(refrao, 98)
    a.andamento(dois, 104)
    a.andamento(refrao_2, 100)
    a.andamento(tres, 106)
    a.andamento(adeus, 96)
    a.desliza(adeus + 1, ultimo, 68)
    return a
