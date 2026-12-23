"""Ciranda, Cirandinha, para flauta, cavaquinho, violão, sanfona e percussão de roda. Duas voltas e um eco.

A melodia vem da fonte; o acompanhamento é deste arranjo. Na segunda volta mudam a harmonia, a segunda voz e a batida.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, progressao
from levadas import GANZA, PANDEIRO, SURDO, acordes, baixo, dedilhado, percussao, segunda_voz, sem_choques

BARRA = F(2)
SOL_MAIOR = [7, 9, 11, 0, 2, 4, 6]


def monta() -> Arranjo:
    f = Fonte("064-ciranda-cirandinha")
    a = Arranjo(64, "ciranda-cirandinha", "Ciranda, Cirandinha", "Ciranda, Cirandinha (Brazilian ring song)", "brasil-infantil",
                tom=(7, False), formula=(2, 4), bpm=94, fonte=f,
                pais=("Brasil", "Brazil"),
                curiosidade="A ciranda, a dança de roda da cantiga, veio de Portugal e ganhou fama em Pernambuco nas décadas de 1960 e "
                            "1970.",
                curiosidade_en="The ciranda, the ring dance in the song, came from Portugal and became famous in Pernambuco, Brazil, in "
                               "the 1960s and 1970s.")
    um, dois = 2 * BARRA, 18 * BARRA
    eco = dois + 16 * BARRA
    a.fim = eco + 3 * BARRA
    a.faixa("MELODY", "flute", "Flauta", reverb=0.2)
    segunda = a.faixa("COUNTER", "accordion", "Sanfona, segunda voz", nivel=-2, pan=0.25, reverb=0.2)
    cavaco = a.faixa("HARMONY", "ukulele", "Cavaquinho", nivel=1, pan=-0.3)
    violao = a.faixa("ARPEGGIO", "guitar", "Violão", nivel=2, pan=0.2)
    grave = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-2)
    roda = a.faixa("DRUMS", "kit-brazil", "Surdo, ganzá, caixa e pandeiro", nivel=-2)

    meia = F(1, 2)  # a anacruse: "Ci-"
    primeira = a.melodia(0, f.compasso(16) + F(3, 2), um - meia, transpoe=12)
    volta = a.melodia(0, f.compasso(16) + F(3, 2), dois - meia, transpoe=12)
    final = a.melodia(f.compasso(15), f.compasso(16) + F(3, 2), eco, transpoe=12)
    a.fermata(F(3))
    canto = primeira + volta + final

    simples = "G | G | D7 | G | D7 | D7 | G D7 | G"
    colorida = "G | Em7 | Am7 D7 | G G7 | C | D7 | Em7 D7 | G"
    harmonia = a.acordes(progressao("G | D7", BARRA))
    harmonia += a.acordes(progressao(f"{simples} | {simples}", BARRA), um)
    harmonia += a.acordes(progressao(f"{colorida} | {colorida}", BARRA), dois)
    harmonia += a.acordes(progressao("G D7 | G", BARRA), eco)

    ultimo = eco + BARRA
    violao.poe(sem_choques(dedilhado("ciranda", harmonia, F(0), ultimo, (50, 69), canto), canto))
    cavaco.poe(sem_choques(acordes("ciranda", harmonia, um + 8 * BARRA, ultimo, (60, 76), canto), canto))
    grave.poe(baixo("ciranda", harmonia, um, ultimo, (33, 50)))
    segunda.poe(segunda_voz(volta, harmonia, SOL_MAIOR))
    roda.poe(percussao("ciranda", F(0), um, pecas={GANZA}))
    roda.poe(percussao("ciranda", um, um + 8 * BARRA, 8, pecas={SURDO, GANZA}))
    roda.poe(percussao("ciranda", um + 8 * BARRA, dois, 8))
    roda.poe(percussao("ciranda", dois, eco, 4, forca=2))
    roda.poe([Som(dois + k * BARRA + 1, F(1, 4), PANDEIRO, -4) for k in range(16)])
    # acorde final junto, de baixo para cima
    violao.poe([Som(ultimo + F(k, 16), a.fim - ultimo - F(k, 16), n, 2) for k, n in enumerate((55, 59, 62, 67))])
    cavaco.poe([Som(ultimo + F(1, 4) + F(k, 24), a.fim - ultimo - F(1, 4) - F(k, 24), n) for k, n in enumerate((67, 71, 74))])
    grave.poe([Som(ultimo, a.fim - ultimo, 43)])
    roda.poe([Som(ultimo, F(1, 4), SURDO, 4)])

    a.secao(0, "INTRO", "A roda se forma")
    a.secao(um, "A", "Primeira volta")
    a.secao(um + 8 * BARRA, "A", "Entra o cavaquinho")
    a.secao(dois, "B", "Segunda volta, a duas vozes")
    a.secao(eco, "OUTRO", "Eco")
    a.dinamica((0, 60), (um, 70), (um + 14, 74), (um + 16, 74), (dois - 2, 80), (dois, 84), (dois + 16, 88), (eco - 2, 92), (eco, 72), (a.fim, 54))
    for t in (um, dois):
        for k in range(4):  # "Vamos todos" e "Volta e meia" começam no segundo tempo do compasso anterior
            a.frase(t - 1 + 8 * k, t + 7 + 8 * k, 7)
    a.respira(dois - meia, 0.9)
    a.andamento(dois, 97)
    a.respira(eco, 0.82, F(3, 2))
    a.andamento(eco, 84)
    a.desliza(eco, ultimo, 62)
    return a
