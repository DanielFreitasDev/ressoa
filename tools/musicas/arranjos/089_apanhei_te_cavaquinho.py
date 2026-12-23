"""Apanhei-te, Cavaquinho, para regional de choro: flauta, cavaquinho, violões, clarinete e pandeiro. Forma inteira.

A fonte traz melodia e cifra, com as casas em sequência; `VOLTAS` desdobra A A B B A C C A e a coda. A flauta soa uma
oitava acima do escrito, como o piano de Nazareth. O ritmo do cavaquinho é o da mão esquerda do original.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, progressao, toca
from levadas import PANDEIRO, acordes, baixo, contracanto, dedilhado, percussao

BARRA = F(2)
INTRO = 2 * BARRA
PARTE = 16 * BARRA


def voltas(f: Fonte) -> list[tuple[F, F, F]]:
    """(de, ate, em): cada parte traz no último compasso a anacruse da seguinte."""
    c = f.compasso
    saida = [(F(0), c(17), INTRO - c(1))]
    for k, (primeiro, casa) in enumerate([(1, 17), (18, 33), (18, 34), (1, 35), (36, 51), (36, 52)], start=1):
        em = INTRO + k * PARTE
        saida += [(c(primeiro), c(primeiro + 15), em), (c(casa), c(casa + 1), em + 15 * BARRA)]
    em = INTRO + 7 * PARTE
    return saida + [(c(1), c(16), em), (c(53), f.fim, em + 15 * BARRA)]


def monta() -> Arranjo:
    f = Fonte("089-apanhei-te-cavaquinho")
    a = Arranjo(89, "apanhei-te-cavaquinho", "Apanhei-te, Cavaquinho", "Apanhei-te, Cavaquinho (Caught you, little guitar)", "brasil",
                tom=(7, False), formula=(2, 4), bpm=104, fonte=f,
                compositor="Ernesto Nazareth", ano="1914",
                curiosidade="O próprio Nazareth gravou esta peça ao piano, em 1930.",
                curiosidade_en="Nazareth himself recorded this piece at the piano, in 1930.")
    ini = [INTRO + k * PARTE for k in range(9)]
    a.fim = ini[8] + BARRA
    a.faixa("MELODY", "flute", "Flauta", reverb=0.18)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinete, contracanto", nivel=-3, pan=0.3, reverb=0.2)
    cavaco = a.faixa("HARMONY", "ukulele", "Cavaquinho", nivel=2, pan=-0.3)
    violao = a.faixa("ARPEGGIO", "guitar", "Violão", nivel=0, pan=0.25)
    sete = a.faixa("BASS", "guitar", "Violão de baixaria", nivel=1, pan=0.05)
    pandeiro = a.faixa("DRUMS", "kit-brazil", "Pandeiro e surdo", nivel=-4)

    trechos = voltas(f)
    canto = [s for de, ate, em in trechos for s in a.melodia(de, ate, em, transpoe=12)]
    harmonia = a.acordes(progressao("G/B | D7", BARRA))
    harmonia += a.acordes(sorted(f.cifras_dos_trechos(trechos), key=lambda x: x[0]))
    fim = ini[8] - BARRA  # a coda são dois acordes secos

    sete.poe(toca(baixo("choro", harmonia, F(0), fim, (40, 55)), 0.9))
    cavaco.poe(acordes("choro", harmonia, F(0), fim, (60, 77), canto))
    for k in (1, 2, 3, 5, 6, 7):  # o segundo violão descansa na primeira vez de cada volta do tema
        violao.poe(dedilhado("choro", harmonia, ini[k], min(ini[k + 1], fim), (52, 69), canto), forca=-2)
    for k in (1, 3, 6, 7):  # na repetição de cada parte o clarinete responde
        clarinete.poe(contracanto(harmonia, ini[k], min(ini[k + 1], fim), (58, 72), canto, F(2)))
    pandeiro.poe(percussao("choro", F(0), ini[2], 8, {PANDEIRO}))
    pandeiro.poe(percussao("choro", ini[2], ini[3], 8, {PANDEIRO}, forca=-6))
    pandeiro.poe(percussao("choro", ini[3], fim, 8))

    for t, dur in ((fim, F(1, 2)), (fim + 1, F(1, 2)), (fim + 2, F(2))):
        cavaco.poe([Som(t, dur, n, 6) for n in (62, 67, 71)])
        violao.poe([Som(t, dur, n, 4) for n in (55, 59, 62)])
        sete.poe([Som(t, dur, 47 if t == fim else 43, 6)])
        pandeiro.poe([Som(t, F(1, 4), PANDEIRO, 8)])

    a.secao(0, "INTRO", "O regional se ajeita")
    for k, (tipo, rotulo) in enumerate([("A", "Tema"), ("A", "Tema, com clarinete"), ("B", "Mi menor"), ("B", "Mi menor, com resposta"),
                                        ("A", "Volta do tema"), ("C", "Trio em Dó maior"), ("C", "Trio, com clarinete"), ("A", "Último tema")]):
        a.secao(ini[k], tipo, rotulo)
    a.secao(fim, "OUTRO", "Coda")
    a.tom(ini[2], 4, True)
    a.tom(ini[4], 7, False)
    a.tom(ini[5], 0, False)
    a.tom(ini[7], 7, False)
    a.excecao("tom", "a edição do IMS dá Mi menor; os acordes de dominante com Sol# e Ré# confundem o detector", em=int(ini[2] * 480))
    a.excecao("tom", "a edição do IMS muda a armadura para Dó maior no trio; a melodia insiste no Mi", em=int(ini[5] * 480))

    a.dinamica((0, 66), (ini[0], 78), (ini[1], 80), (ini[1], 74), (ini[2], 80), (ini[2], 66), (ini[3], 72), (ini[3], 76), (ini[4], 82),
               (ini[4], 84), (ini[5], 82), (ini[5], 70), (ini[6], 76), (ini[6], 80), (ini[7], 86), (ini[7], 90), (fim, 96), (a.fim, 98))
    for t in ini[:8]:
        for k in range(4):
            a.frase(t - F(3, 4) + 8 * k, t - F(3, 4) + 8 * k + 8, 6)
    for k in (2, 4, 5, 7):
        a.respira(ini[k], 0.9)
    a.andamento(ini[2], 100)
    a.andamento(ini[4], 105)
    a.andamento(ini[5], 101)
    a.andamento(ini[7], 107)
    a.desliza(fim - 2, fim + 1, 80)
    a.acorde_final(2.2)
    return a
