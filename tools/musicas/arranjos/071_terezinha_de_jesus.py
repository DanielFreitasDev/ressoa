"""Terezinha de Jesus, valsa para oboé e harpa. Os três cavalheiros respondem um a um: fagote, trompa e viola.

A melodia vem da fonte. Dela é também a harmonia da primeira estrofe, menos no compasso 5: o Dó menor impresso soa como erro,
e entra o Dó com sétima que leva a Fá e à cadência. O final em maior é deste arranjo.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, progressao
from levadas import baixo, camada, contracanto, dedilhado, segunda_voz, sem_choques

BARRA = F(3)
ESTROFE = 8 * BARRA
TOM = 7  # a fonte está em Ré menor; em Lá menor o oboé canta na região mais doce
LA_MENOR = [9, 11, 0, 2, 4, 5, 7]
SIMPLES = "Dm | Dm | Gm | Gm | C7 | Gm Dm Dm | A7 | Dm"
CAVALHEIROS = "Dm | Dm/C Dm/C D7 | Gm | Gm/F | C7/E | F | Em7b5 A7 A7 | Dm"
MAO = "Bb7M | Dm/A Dm/A D7 | Gm | Gm/F | C7/E | F Dm Dm | Bb A7 A7 | Dm"
# respostas, em Ré menor: (altura ou None para pausa, duração)
PAI = [(50, 3), (50, 0.5), (53, 0.5), (57, 0.5), (62, 0.5), (57, 1), (58, 1), (55, 2)]
IRMAO = [(None, 9), (55, 0.5), (58, 0.5), (62, 0.5), (67, 0.5), (65, 1), (64, 2), (60, 1)]
AQUELE = [(None, 12), (64, 1.5), (67, 0.5), (70, 1), (69, 1), (65, 2), (67, 1), (64, 1), (61, 1), (62, 2)]


def em_fila(t: F, notas: list[tuple], transpoe: int) -> list[Som]:
    """Notas uma depois da outra, a partir de `t`."""
    saida = []
    for altura, dura in notas:
        if altura is not None:
            saida.append(Som(t, F(dura), altura + transpoe))
        t += F(dura)
    return saida


def segue_acorde(sons: list[Som], harmonia: list) -> list[Som]:
    """A levada de valsa dá um baixo por compasso. Se o acorde troca no meio e a nota não é dele, o baixo vai para o novo."""
    saida = []
    for s in sons:
        for t, acorde in harmonia:
            if s.inicio < t < s.fim and s.altura % 12 not in (acorde.grave, *acorde.classes):
                perto = min((n for n in range(s.altura - 6, s.altura + 6) if n % 12 == acorde.grave), key=lambda n: abs(n - s.altura))
                saida.append(replace(s, duracao=t - s.inicio))
                s = Som(t, s.fim - t, perto)
        saida.append(s)
    return saida


def monta() -> Arranjo:
    f = Fonte("071-terezinha-de-jesus")
    a = Arranjo(71, "terezinha-de-jesus", "Terezinha de Jesus", "Terezinha de Jesus (Little Teresa of Jesus)", "brasil-infantil",
                tom=(9, True), formula=(3, 4), bpm=104, fonte=f,
                curiosidade_en="A songbook from around 1911 already recorded “Therezinha de Jesus” as sung in Rio and in Minas Gerais.")
    um = 4 * BARRA
    dois, tres = um + ESTROFE, um + 2 * ESTROFE
    maos_dadas = um + 3 * ESTROFE
    ultimo = maos_dadas + BARRA
    a.fim = maos_dadas + 3 * BARRA
    a.faixa("MELODY", "oboe", "Oboé, Terezinha", reverb=0.32)
    viola = a.faixa("COUNTER", "viola", "Viola, aquele a quem deu a mão", nivel=1, pan=0.25, reverb=0.32)
    trompa = a.faixa("COUNTER", "horn", "Trompa, o irmão", nivel=0, pan=-0.3, reverb=0.35)
    fagote = a.faixa("COUNTER", "bassoon", "Fagote, o pai", nivel=1, pan=0.35, reverb=0.3)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa", nivel=4, pan=-0.2, reverb=0.32)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas", nivel=1, reverb=0.4)
    grave = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-4, reverb=0.25)

    # a anacruse "Te-re-" cai no terceiro tempo do compasso anterior
    canto_1 = a.melodia(0, 24, um - 1, transpoe=TOM)
    canto_2 = a.melodia(0, 24, dois - 1, transpoe=TOM)
    canto_3 = a.melodia(0, 24, tres - 1, transpoe=TOM)
    final = a.melodia(18, 24, maos_dadas - 1, transpoe=TOM)
    a.fermata(F(5))
    tudo = canto_1 + canto_2 + canto_3 + final

    def em_la(texto: str) -> list:
        return [(t, c.transpoe(TOM)) for t, c in progressao(texto, BARRA)]

    harmonia = a.acordes(em_la("Dm | Bb | Em7b5 | A7"))
    harmonia += a.acordes(em_la(SIMPLES), um) + a.acordes(em_la(CAVALHEIROS), dois) + a.acordes(em_la(MAO), tres)
    harmonia += a.acordes(em_la("Em7b5 A7 A7 | D | D"), maos_dadas)

    ondas = [(F(k, 2), F(3, 2) if k < 4 else F(6 - k, 2), i, x) for k, (i, x) in enumerate([(0, 3), (1, -4), (2, -1), (3, -3), (2, -2), (1, -5)])]
    cheias = [(F(k, 4), F(1), i, 3 if k % 6 == 0 else -4) for k, i in enumerate([0, 1, 2, 3, 2, 1, 2, 3, 2, 1, 2, 1])]
    harpa.poe(sem_choques(dedilhado("valsa", harmonia, F(0), tres, (50, 67), tudo, ondas), tudo))
    harpa.poe(sem_choques(dedilhado("valsa", harmonia, tres, maos_dadas, (50, 67), tudo, cheias), tudo), forca=-4)
    harpa.poe(sem_choques(dedilhado("valsa", harmonia, maos_dadas, ultimo, (50, 67), tudo, ondas), tudo))
    # três notas soltas lá em cima abrem a história
    harpa.poe([Som(F(t), F(3), n, -4) for t, n in ((1, 76), (4, 77), (7, 74))])
    grave.poe(segue_acorde(baixo("valsa", harmonia, um, ultimo, (33, 48)), harmonia))

    # segunda estrofe: "o primeiro foi seu pai, o segundo seu irmão, o terceiro foi aquele..."
    fagote.poe(sem_choques(em_fila(dois, PAI, TOM - 12), tudo), forca=5)
    trompa.poe(sem_choques(em_fila(dois, IRMAO, TOM - 12), tudo), forca=4)
    viola.poe(sem_choques(em_fila(dois, AQUELE, TOM - 12), tudo), forca=5)

    # terceira estrofe: a viola canta de mãos dadas com o oboé, e os outros dois sustentam
    viola.poe(segunda_voz([s for s in canto_3 + final if s.inicio < ultimo], harmonia, LA_MENOR, 8), forca=2)
    muda, cadencia = tres + 5, tres + 19  # aqui o acorde troca no meio do compasso, e a trompa sai da frente
    longas = contracanto(harmonia, tres, maos_dadas, (52, 64), canto_3, BARRA)
    for troca in (muda, cadencia):
        longas = [replace(s, duracao=troca - s.inicio) if s.inicio < troca < s.fim else s for s in longas]
    trompa.poe(longas + [Som(cadencia, F(2), 56)])  # na cadência ela desce de Lá para Sol sustenido, a terça do Mi maior
    fagote.poe(segue_acorde(baixo("valsa", harmonia, tres, maos_dadas, (45, 57)), harmonia), forca=-4)
    cordas.poe(sem_choques(camada(harmonia, dois + 4 * BARRA, tres, (55, 69)), tudo))
    cordas.poe(sem_choques(camada(harmonia, tres, maos_dadas, (59, 69), 2), tudo))

    # fim em maior
    grave.poe([Som(ultimo, F(6), 33)])
    fagote.poe([Som(ultimo, F(5), 45, -4)])
    trompa.poe([Som(ultimo, F(5), 57, -4)])
    viola.poe([Som(ultimo, F(1), 64), Som(ultimo + 1, F(4), 61)])
    cordas.poe([Som(ultimo, F(6), n, -4) for n in (52, 57, 61, 64)])
    harpa.poe([Som(ultimo + F(k, 4), F(6) - F(k, 4), n, -k) for k, n in enumerate((45, 52, 57, 61, 64, 69, 73, 76, 81))])

    a.secao(0, "INTRO", "Era uma vez")
    a.secao(um, "A", "De uma queda foi ao chão")
    a.secao(dois, "B", "Os três cavalheiros")
    a.secao(tres, "C", "Aquele a quem deu a mão")
    a.secao(maos_dadas, "OUTRO", "Final feliz")
    a.dinamica((0, 54), (um, 64), (um + 12, 74), (dois - 2, 62), (dois, 68), (dois + 12, 78), (tres - 2, 72), (tres, 82), (tres + 13, 96),
               (maos_dadas - 2, 80), (maos_dadas - 1, 66), (ultimo, 58), (a.fim, 44))
    for t in (um, dois, tres):
        for x, y in ((-1, 5), (5, 11), (11, 17), (17, 23)):
            a.frase(t + x, t + y, 8)
        a.respira(t + 11, 0.9)
    a.frase(maos_dadas - 1, a.fim, 5)
    for t in (dois, tres):
        a.respira(t - 1, 0.85, F(2))
    a.andamento(tres - 1, 108)
    a.respira(maos_dadas - 1, 0.85, F(2))
    a.andamento(maos_dadas - 1, 96)
    a.desliza(maos_dadas - 1, ultimo, 66)
    return a
