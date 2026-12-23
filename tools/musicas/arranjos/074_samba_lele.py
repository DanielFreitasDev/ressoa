"""Samba Lelê, para saxofone, trombone, cavaquinho, violão, contrabaixo e batucada. Estrofe na conversa, refrão na roda.

A melodia vem da fonte, escrita em 2/2; as levadas da oficina são de 2/4, por isso o acompanhamento é pensado em 2/4 e esticado.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, progressao
from levadas import (AGOGO_AGUDO, AGOGO_GRAVE, CAIXA, GANZA, PANDEIRO, SURDO, TAMBORIM, _passos, acordes, baixo, contracanto, dedilhado, segunda_voz,
                     sem_choques)

BARRA = F(4)
MEIA = F(2)  # o mesmo compasso, na conta de 2/4
TOM = 10  # de Dó para Si bemol, o tom dos sopros
SIB_MAIOR = [10, 0, 2, 3, 5, 7, 9]
PALMA, CUICA_GRAVE, CUICA_AGUDA = 39, 78, 79
CONVERSA = _passos("x...X...", SURDO, 4, -10) + _passos("XxxXxxXx", PANDEIRO, -2, -12)
ESTROFE = CONVERSA + _passos("x.xx.x.x", TAMBORIM, 0, -6)
REFRAO = (_passos("x...X.x.", SURDO, 8, -4) + _passos("XxxXxxXx", PANDEIRO, 0, -10) + _passos("X.xX.x.X", TAMBORIM, 2, -4)
          + _passos("xxxxxxxx", GANZA, 0, -12) + _passos("..X...X.", PALMA, -4))
AGOGO = _passos("X.x...x.", AGOGO_AGUDO, -6, -10) + _passos("....X..x", AGOGO_GRAVE, -6, -10)
VIRADA = _passos("x...X.XX", SURDO, 8, -4) + _passos("X.XxX.XX", TAMBORIM, 2, -4) + _passos("..xxXxXX", CAIXA, 0, -8)


def estica(sons: list[Som]) -> list[Som]:
    """Do 2/4 das levadas para o 2/2 da partitura."""
    return [replace(s, inicio=2 * s.inicio, duracao=2 * s.duracao) for s in sons]


def monta() -> Arranjo:
    f = Fonte("074-samba-lele")
    a = Arranjo(74, "samba-lele", "Samba Lelê", "Samba Lelê (Brazilian samba song)", "brasil-infantil",
                tom=(TOM, False), formula=(2, 2), bpm=184, fonte=f,
                pais=("Brasil", "Brazil"),
                curiosidade="Em 1932, Villa-Lobos fez um arranjo desta cantiga para piano, no Guia Prático.",
                curiosidade_en="In 1932, Villa-Lobos arranged this song for piano in his Guia Prático (Practical Guide).")
    um = 2 * BARRA
    refrao = 8 * BARRA
    dois = um + 16 * BARRA
    eco = dois + 16 * BARRA
    ultimo = eco + 3 * BARRA
    a.fim = eco + 5 * BARRA

    a.faixa("MELODY", "saxophone", "Saxofone", reverb=0.18)
    trombone = a.faixa("COUNTER", "trombone", "Trombone", nivel=0, pan=0.3, reverb=0.2)
    flauta = a.faixa("COUNTER", "flute", "Flautim, resposta", nivel=-3, pan=-0.3, reverb=0.2)
    cavaco = a.faixa("HARMONY", "ukulele", "Cavaquinho", nivel=2, pan=-0.35)
    violao = a.faixa("ARPEGGIO", "guitar", "Violão", nivel=3, pan=0.2)
    grave = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=1)
    batucada = a.faixa("DRUMS", "kit-brazil", "Surdo, pandeiro, tamborim, agogô e cuíca", nivel=-2)

    c9 = f.compasso(9)

    def canta(em: F) -> list[Som]:
        return (a.melodia(0, c9, em, transpoe=TOM) + a.melodia(c9, f.fim, em + refrao, transpoe=TOM)
                + a.melodia(c9, f.fim, em + refrao + 4 * BARRA, transpoe=TOM))
    primeira, segunda = canta(um), canta(dois)
    canto = primeira + segunda + a.melodia(c9, f.fim, eco, transpoe=TOM)
    a.fermata(F(4))
    curto = [replace(s, inicio=s.inicio / 2, duracao=s.duracao / 2) for s in canto]  # o canto na conta de 2/4

    estrofe = "Bb | F7 | F7 | Bb"
    roda = "Bb | F7 | F7 | Bb"
    estrofe2 = "Bb Gm7 | Cm7 F7 | Cm7 F7 | Bb"
    roda2 = "Bb Bb7 | Eb F7 | Cm7 F7 | Bb"
    texto = f"Bb | F7 | {estrofe} | {estrofe} | {roda} | {roda} | {estrofe2} | {estrofe2} | {roda2} | {roda2} | {roda2} | Bb"
    curta = progressao(texto, MEIA)
    a.acordes([(2 * t, c) for t, c in curta])

    def meio(t: F) -> F:
        return t / 2
    # primeira volta: violão e baixo; o cavaquinho espera o refrão
    violao.poe(estica(sem_choques(dedilhado("samba", curta, F(0), meio(ultimo), (50, 68), curto), curto)))
    grave.poe(estica(baixo("samba", curta, meio(um), meio(ultimo), (34, 50))))
    for de, ate in ((um + refrao, dois), (dois, ultimo)):
        cavaco.poe(estica(sem_choques(acordes("samba", curta, meio(de), meio(ate), (60, 77), curto), curto)))
    harmonia = [(2 * t, c) for t, c in curta]
    # trombone: primeiro responde de longe, depois canta em terças e, no refrão, segura as notas da harmonia
    trombone.poe(contracanto(harmonia, um + refrao, dois, (53, 65), primeira, BARRA))
    trombone.poe(segunda_voz([s for s in segunda if s.inicio < dois + refrao], harmonia, SIB_MAIOR, 5))
    trombone.poe(contracanto(harmonia, dois + refrao, ultimo, (55, 67), canto, BARRA / 2))
    # o flautim responde nas notas longas do refrão ("ô Lelê", "ô Lalá")
    for t in (dois + refrao, dois + refrao + 4 * BARRA, eco):
        for compasso, notas in ((1, (81, 84, 87)), (3, (82, 86, 89))):
            if t + compasso * BARRA < ultimo:
                flauta.poe([Som(t + compasso * BARRA + F(5, 2) + F(k, 2), F(1, 2), n, k * 2) for k, n in enumerate(notas)])
    for t in (dois, dois + 4 * BARRA):  # e enfeita a segunda estrofe
        flauta.poe([Som(t + 3 * BARRA + F(3) + F(k, 2), F(1, 2), n, k) for k, n in enumerate((82, 86))])

    def bate(desenho: list, de: F, ate: F, forca: int = 0) -> None:
        t = meio(de)
        while t < meio(ate):
            batucada.poe(estica([Som(t + q, F(1, 4), p, x + forca) for q, p, x in desenho]))
            t += MEIA
    bate(_passos("x.xx.x.x", TAMBORIM, 0, -6), F(0), um)
    bate(_passos("XxxXxxXx", PANDEIRO, -2, -12), BARRA, um)
    bate(CONVERSA, um, um + refrao - BARRA)
    bate(VIRADA, um + refrao - BARRA, um + refrao, -4)
    bate(REFRAO, um + refrao, dois - BARRA, -3)
    bate(VIRADA, dois - BARRA, dois, -3)
    bate(ESTROFE, dois, dois + refrao - BARRA, 1)
    bate(VIRADA, dois + refrao - BARRA, dois + refrao)
    bate(REFRAO, dois + refrao, eco - BARRA, 1)
    bate(AGOGO, dois + refrao, eco - BARRA)
    bate(VIRADA, eco - BARRA, eco, 2)
    bate(REFRAO, eco, ultimo, 1)
    bate(AGOGO, eco, ultimo)
    for t in (um + 3 * BARRA, um + 7 * BARRA, dois + 3 * BARRA, dois + refrao + 3 * BARRA):  # a cuíca ri no fim da frase
        batucada.poe([Som(t + q, F(1, 2), p, x) for q, p, x in ((F(1), CUICA_AGUDA, -2), (F(3, 2), CUICA_GRAVE, -6), (F(5, 2), CUICA_AGUDA, 0), (F(3), CUICA_AGUDA, -4))])

    # breque: o conjunto fecha junto com o canto, "saia, ô Lalá", e o último acorde fica
    for t, dura in ((ultimo, F(1, 2)), (ultimo + F(1, 2), F(1)), (ultimo + F(3, 2), F(1, 2)), (ultimo + F(2), a.fim - ultimo - 2)):
        cavaco.poe([Som(t, dura, n, 2) for n in (62, 65, 70)])
        violao.poe([Som(t, dura, n, 2) for n in (53, 58)])
        trombone.poe([Som(t, dura, 58, 2)])
        grave.poe([Som(t, dura, 46 if dura < 2 else 34, 2)])
        batucada.poe([Som(t, F(1, 2), SURDO, 4), Som(t, F(1, 2), TAMBORIM, 2)])
    batucada.poe([Som(ultimo + 2 + F(k, 4), F(1, 4), PANDEIRO, -2 - k) for k in range(12)])

    a.secao(0, "INTRO", "Tamborim chama")
    a.secao(um, "A", "Samba Lelê, na conversa")
    a.secao(um + refrao, "B", "Refrão, entra o cavaquinho")
    a.secao(dois, "A", "Segunda volta, com o trombone")
    a.secao(dois + refrao, "B", "Refrão com a roda toda")
    a.secao(eco, "OUTRO", "Mais uma e breque")
    a.dinamica((0, 62), (um, 68), (um + refrao - 2, 72), (um + refrao, 80), (dois - 2, 82), (dois, 78), (dois + refrao - 2, 84),
               (dois + refrao, 90), (eco, 94), (ultimo, 98), (a.fim, 90))
    for t in range(9):
        inicio = um + 4 * BARRA * t
        a.frase(inicio, inicio + 2 * BARRA, 6)
        a.frase(inicio + 2 * BARRA, inicio + 4 * BARRA, 7)
    a.andamento(dois, 188)
    a.andamento(ultimo, 160)
    a.desliza(ultimo, ultimo + 2, 128)
    return a
