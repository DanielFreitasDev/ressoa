"""Londonderry Air, para oboé e harpa, com cordas, trompa e flauta. Duas voltas, a segunda um tom acima, e um eco.

Da fonte vem só a melodia: a parte de piano dela é um arranjo recente, por isso a harmonia e o acompanhamento são deste script.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, cifra, corta, progressao, superior
from levadas import baixo, camada, contracanto, dedilhado, sem_choques

BARRA = F(4)
ANACRUSE = F(3, 2)
SIMPLES = ("F F7 | Bb | F Dm7 | Gm7 C7 | F F7 | Bb C7 | F C7 | F |"
           " F Bb | F Dm7 | Dm7 Bb | Gm7 C7 | F Bb | F/C Dm7 | F/C C7sus4 | F")
# segunda volta, já escrita um tom acima: o baixo desce por graus vizinhos e o c. 15 troca a tônica por uma dominante
COLORIDA = ("G G7/F | C/E Am7 | G/D Em7 | A7 D7 | G G7/F | C/E D7 | G/D D7 | G |"
            " G Cmaj7 | G/B Em7 | Cmaj7 G/B | Am7 D7 | G/B Cmaj7 | G/D Em7")


def monta() -> Arranjo:
    f = Fonte("123-londonderry-air")
    a = Arranjo(123, "londonderry-air", "Londonderry Air", "Londonderry Air", "mundo", tom=(5, False), formula=(4, 4), bpm=66, fonte=f,
                ano="1855", pais=("Irlanda", "Ireland"),
                curiosidade="A irlandesa Jane Ross recolheu a melodia em Limavady. Mais tarde, ela ganhou a letra de “Danny Boy”.",
                curiosidade_en="Jane Ross collected the tune in Limavady, in the north of Ireland. Later, it was given the words of "
                               "“Danny Boy”.")
    c = lambda n: ANACRUSE + 4 * (n - 1)  # as barras do arquivo ficam deslocadas pela anacruse
    um = 2 * BARRA
    ponte = um + 16 * BARRA
    dois = ponte + 2 * BARRA
    eco = dois + 16 * BARRA
    ultimo = eco + 2 * BARRA
    a.fim = ultimo + BARRA

    a.faixa("MELODY", "oboe", "Oboé", nivel=2, reverb=0.35)
    violinos = a.faixa("COUNTER", "violin", "Violinos", nivel=1, pan=-0.25, reverb=0.4)
    flauta = a.faixa("COUNTER", "flute", "Flauta", nivel=-1, pan=0.25, reverb=0.45)
    celo = a.faixa("COUNTER", "cello", "Violoncelo", nivel=-3, pan=0.15, reverb=0.35)
    trompa = a.faixa("HARMONY", "horn", "Trompas", nivel=1, pan=-0.15, reverb=0.4)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas", nivel=1, reverb=0.5)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa", nivel=3, pan=-0.35, reverb=0.35)
    fundo = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-3, reverb=0.25)

    fim_da_volta = c(16) + F(5, 2)  # o que vem depois já é a anacruse da repetição escrita na fonte
    primeira = a.melodia(F(0), fim_da_volta, um - ANACRUSE)
    segunda = a.melodia(F(0), fim_da_volta, dois - ANACRUSE, transpoe=2)
    final = a.melodia(c(15) - ANACRUSE, fim_da_volta, eco - ANACRUSE, transpoe=2)
    a.fermata(F(7))
    canto = primeira + segunda + final

    harmonia = a.acordes(progressao("F | Bb C7", BARRA))
    harmonia += a.acordes(progressao(SIMPLES, BARRA), um)
    harmonia += a.acordes(progressao("F Bb | Am7 D7", BARRA), ponte)
    harmonia += a.acordes(progressao(COLORIDA, BARRA), dois)
    quinze = dois + 14 * BARRA
    harmonia += a.acordes([(quinze, cifra("D7")), (quinze + 2, cifra("Am7")), (quinze + 3, cifra("D7")), (quinze + 4, cifra("G"))])
    harmonia += a.acordes(progressao("G/D D7sus4 | C/G G | G", BARRA), eco)

    refrao, grande = um + 8 * BARRA, dois + 8 * BARRA
    harpa.poe(sem_choques(dedilhado("balada", harmonia, F(0), ultimo, (50, 69), canto), canto))
    fundo.poe(baixo("hino", harmonia, um, ultimo, (31, 48)))
    fundo.poe([Som(ultimo, BARRA, 31)])
    # as cordas entram no meio da primeira volta; as trompas, só no refrão da segunda
    cordas.poe(sem_choques(camada(harmonia, um + 4 * BARRA, ultimo, (50, 67)), canto))
    trompa.poe(sem_choques(camada(harmonia, grande, eco, (50, 64), 2), canto))
    celo.poe(sem_choques(contracanto(harmonia, refrao, ponte, (48, 64), canto), canto))
    celo.poe(sem_choques(contracanto(harmonia, dois, eco, (48, 64), canto), canto))

    # ponte: a flauta lembra o começo do refrão, e a última nota já cai no acorde que muda o tom
    lembranca = superior(f.le(c(9) - ANACRUSE, c(10), 0))
    flauta.poe(lembranca[:-1] + [replace(lembranca[-1], duracao=F(5, 2))], em=ponte - ANACRUSE, forca=14)
    # respostas: quando o canto para numa nota longa, a flauta repete as três últimas notas uma oitava acima
    for base, volta, compassos in ((um, primeira, (10, 12)), (dois, segunda, (2, 4, 6, 10, 12))):
        for n in compassos:
            parada = max((s for s in volta if base + (n - 1) * BARRA <= s.inicio < base + (n - 1) * BARRA + 2), key=lambda s: s.inicio)
            fala = [s for s in volta if s.inicio <= parada.inicio][-3:]
            for j, s in enumerate(fala):
                flauta.poe([Som(parada.inicio + F(1, 2) + F(j, 2), F(1, 2) if j < 2 else F(1), s.altura + 12, -4 + 2 * j)])

    violinos.poe(corta(segunda, dois + 4 * BARRA - ANACRUSE, eco - ANACRUSE))
    violinos.poe(corta(segunda, dois + 12 * BARRA - ANACRUSE, dois + 13 * BARRA + 2), transpoe=-12)
    for j, n in enumerate((43, 50, 55, 59, 62, 67, 71)):  # último acorde, aberto do grave ao agudo
        harpa.poe([Som(ultimo + F(j, 6), BARRA - F(j, 6), n, 2 - j)])
    cordas.poe([Som(ultimo, BARRA, n) for n in (50, 55, 59)])
    flauta.poe([Som(ultimo + 1, F(3), 74, -10)])

    a.secao(0, "INTRO", "A harpa abre")
    a.secao(um, "A", "O oboé canta")
    a.secao(refrao, "B", "A melodia sobe")
    a.secao(ponte, "BRIDGE", "Um tom acima")
    a.secao(dois, "A", "Os violinos entram")
    a.secao(grande, "DROP", "Todos no refrão")
    a.secao(eco, "OUTRO", "Eco")
    a.tom(dois, 7, False)
    a.dinamica((0, 58), (um - 2, 64), (um + 16, 68), (refrao - 2, 72), (refrao + 16, 82), (refrao + 18, 88), (ponte - 6, 74), (ponte, 62),
               (dois - 2, 70), (dois + 16, 78), (grande - 2, 88), (grande + 14, 98), (grande + 16, 110), (grande + 20, 102), (eco - 6, 84),
               (eco - 2, 66), (ultimo, 54), (a.fim, 48))
    for base in (um, dois):
        for k in range(4):
            a.frase(base + 4 * k * BARRA - ANACRUSE, base + 4 * (k + 1) * BARRA - ANACRUSE, 9)
    for t in (um + 4 * BARRA, refrao, refrao + 4 * BARRA, dois + 4 * BARRA, grande):
        a.respira(t - ANACRUSE, 0.86)
    a.respira(um + 13 * BARRA + F(5, 2), 0.7, F(1))
    a.respira(dois + 13 * BARRA + F(5, 2), 0.6, F(3, 2))  # a fermata escrita no c. 14
    a.respira(ponte, 0.8, F(2))
    a.andamento(dois - ANACRUSE, 69)
    a.andamento(grande, 71)
    a.respira(eco - ANACRUSE, 0.75, F(3, 2))
    a.andamento(eco - ANACRUSE, 60)
    a.desliza(eco, ultimo, 42)
    a.acorde_final(4.8)
    return a
