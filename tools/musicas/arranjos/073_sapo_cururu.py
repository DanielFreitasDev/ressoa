"""Sapo Cururu, para oboé, fagote, clarinete, pizzicato, marimba e percussão. O fagote é o sapo: coaxa quando o canto segura a nota.

A melodia vem da fonte; harmonia, coaxos e levada são deste arranjo. Na segunda volta mudam a harmonia, a segunda voz e a batida.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, progressao
from levadas import BLOCO, GANZA, PANDEIRO, RECO, SURDO, TRIANGULO, TRIANGULO_MUDO, _passos, acordes, baixo, dedilhado, segunda_voz, sem_choques

BARRA = F(2)
TOM = 5  # de Dó para Fá, o registro que canta no oboé
FA_MAIOR = [5, 7, 9, 10, 0, 2, 4]
GRILOS = _passos("x.xx..x.", TRIANGULO_MUDO, 0, -12)
BREJO = _passos("X...x...", SURDO, 2, -6) + _passos("..x...x.", BLOCO, 0, -10) + _passos("x.xx..x.", TRIANGULO_MUDO, 0, -12)
FESTA = _passos("X..xX.x.", SURDO, 4, -6) + _passos("x.xxx.xx", GANZA, 0, -8) + _passos("..X...Xx", PANDEIRO, -2, -8) + _passos("X..X..X.", BLOCO, -6)


def monta() -> Arranjo:
    f = Fonte("073-sapo-cururu")
    a = Arranjo(73, "sapo-cururu", "Sapo Cururu", "Sapo Cururu (The Cururu Toad)", "brasil-infantil",
                tom=(TOM, False), formula=(2, 4), bpm=90, fonte=f,
                pais=("Brasil", "Brazil"),
                curiosidade="Mário de Andrade publicou a melodia em 1928, no Ensaio sobre a Música Brasileira. Ela tinha sido recolhida "
                            "em Araraquara (SP).",
                curiosidade_en="Mário de Andrade published the tune in 1928, in his Essay on Brazilian Music. It had been collected in "
                               "Araraquara, São Paulo.")
    volta = 16 * BARRA
    um = 2 * BARRA
    dois = um + volta
    eco = dois + volta
    a.fim = eco + 4 * BARRA

    a.faixa("MELODY", "oboe", "Oboé", reverb=0.2)
    sapo = a.faixa("COUNTER", "bassoon", "Fagote, o sapo", nivel=5, pan=-0.35, reverb=0.2)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinete, a mulher do sapo", nivel=0, pan=0.35, reverb=0.2)
    pizz = a.faixa("HARMONY", "pizzicato", "Cordas beliscadas", nivel=4, pan=0.1, reverb=0.2)
    marimba = a.faixa("ARPEGGIO", "marimba", "Marimba", nivel=3, pan=-0.2, reverb=0.2)
    grave = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-1)
    brejo = a.faixa("DRUMS", "kit-brazil", "Reco-reco, triângulo, bloco e surdo", nivel=-2)

    casa1, casa2 = f.compasso(7), f.compasso(9)

    def canta(em: F) -> list[Som]:
        return (a.melodia(0, casa2, em, transpoe=TOM) + a.melodia(0, casa1, em + 8 * BARRA, transpoe=TOM)
                + a.melodia(casa2, f.fim, em + 14 * BARRA, transpoe=TOM))
    primeira, segunda = canta(um), canta(dois)
    canto = primeira + segunda + a.melodia(casa2, f.fim, eco, transpoe=TOM)
    a.fermata(F(5, 2))

    simples = "F | F | F | F | F | C7 | Bb | F | F | F | F | F | Dm | C7 | C7 | F"
    colorida = "F | Dm | F | F7 | Dm | C7 | Bb | F | F | Dm | F | F7 | Dm | Gm7 C7 | C7 | F"
    harmonia = a.acordes(progressao("F | F", BARRA))
    harmonia += a.acordes(progressao(simples, BARRA), um)
    harmonia += a.acordes(progressao(colorida, BARRA), dois)
    harmonia += a.acordes(progressao("C7 | F | F | F", BARRA), eco)

    contratempo = [(F(1, 2), F(1, 4), 0), (F(3, 2), F(1, 4), 0)]
    pizz.poe(sem_choques(acordes("marcha", harmonia, um, eco + BARRA, (55, 74), canto, ritmo=contratempo), canto))
    grave.poe(baixo("marcha", harmonia, um, dois, (33, 50)))
    grave.poe(baixo("maxixe", harmonia, dois, eco + BARRA, (33, 50)))
    marimba.poe(sem_choques(dedilhado("maxixe", harmonia, um + 8 * BARRA, dois, (53, 72), canto), canto))
    pingos = [(F(k, 4), F(1, 4), i, 2 if k in (0, 3, 6) else -5) for k, i in enumerate((0, 2, 1, 3, 2, 1, 3, 2))]
    marimba.poe(sem_choques(dedilhado("maxixe", harmonia, dois, eco, (53, 72), canto, pingos, BARRA), canto))
    clarinete.poe(segunda_voz([s for s in segunda if s.inicio < dois + volta], harmonia, FA_MAIOR))

    def coaxa(faixa, t: F, baixa: int, alta: int, forca: int = 0) -> None:
        """"Cu-ru-ru": duas notas curtas e uma que salta, com o reco-reco raspando junto."""
        for quando, dura, altura, x in ((F(0), F(1, 5), baixa, 0), (F(1, 4), F(1, 5), baixa, -2), (F(1, 2), F(2, 5), alta, 4)):
            faixa.poe([Som(t + quando, dura, altura, x + forca)])
            brejo.poe([Som(t + quando, F(1, 4), RECO, x + forca - 4)])
    meia = F(1, 2)
    coaxa(sapo, meia, 48, 53)
    coaxa(clarinete, BARRA + meia, 60, 65, 4)
    # o sapo responde em cada nota comprida; a mulher dele, no fim da frase
    for t in (um, um + 8 * BARRA, dois, dois + 8 * BARRA):
        coaxa(sapo, t + BARRA + meia, 48, 53)
        if t < dois:
            coaxa(clarinete, t + 3 * BARRA + meia, 60, 65, 2)
        else:
            coaxa(sapo, t + 3 * BARRA + meia, 51, 57, 2)
    coaxa(clarinete, um + 7 * BARRA + meia, 57, 60, 2)
    coaxa(sapo, um + 15 * BARRA + meia, 48, 53)
    # na segunda volta o fagote canta o baixo da frase alta
    sapo.poe([Som(t + q, F(1, 2), n) for t in (dois + 4 * BARRA, dois + 12 * BARRA)
              for q, n in ((0, 50), (F(1), 53), (F(2), 52), (F(3), 48))])

    def bate(desenho: list, de: F, ate: F, forca: int = 0) -> None:
        t = de
        while t < ate:
            brejo.poe([Som(t + q, F(1, 4), p, x + forca) for q, p, x in desenho])
            t += BARRA
    bate(GRILOS, F(0), um)
    bate(BREJO, um, dois)
    bate(FESTA, dois, eco)
    bate(GRILOS, eco, eco + 2 * BARRA)
    brejo.poe([Som(t, F(1, 2), TRIANGULO, -4) for t in (dois, dois + 8 * BARRA, eco + 3 * BARRA)])

    # o acorde final, e o sapo tem a última palavra
    ultimo = eco + BARRA
    pizz.poe([Som(ultimo + F(k, 16), F(1), n, 2) for k, n in enumerate((53, 57, 60, 65))])
    marimba.poe([Som(ultimo + F(k, 4), F(1, 2), n, -k) for k, n in enumerate((53, 57, 60, 65, 69))])
    grave.poe([Som(ultimo, F(2), 41)])
    coaxa(clarinete, eco + 2 * BARRA + meia, 60, 65, 2)
    coaxa(sapo, eco + 3 * BARRA, 48, 53, 6)
    grave.poe([Som(eco + 3 * BARRA + meia, F(1), 41, 2)])
    pizz.poe([Som(eco + 3 * BARRA + meia, F(1), n) for n in (57, 60, 65)])

    a.secao(0, "INTRO", "Noite no brejo")
    a.secao(um, "A", "Na beira do rio")
    a.secao(um + 8 * BARRA, "A", "Entra a marimba")
    a.secao(dois, "B", "Segunda volta, a duas vozes")
    a.secao(dois + 8 * BARRA, "B", "Os sapos cantam juntos")
    a.secao(eco, "OUTRO", "A última palavra")
    a.dinamica((0, 62), (um, 66), (um + 16, 72), (dois - 2, 74), (dois, 80), (dois + 16, 86), (eco - 4, 94), (eco, 74), (a.fim, 62))
    for t in (um, um + 16, dois, dois + 16):
        a.frase(t, t + 4, 5)
        a.frase(t + 4, t + 8, 5)
        a.frase(t + 8, t + 16, 8)
    a.respira(dois, 0.9)
    a.andamento(dois, 95)
    a.respira(eco, 0.85, F(3, 2))
    a.andamento(eco, 80)
    a.desliza(eco, eco + 2 * BARRA, 62)
    a.acorde_final(2.4)
    return a
