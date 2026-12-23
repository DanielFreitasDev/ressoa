"""Canção de Ninar, de Brahms, com a viola no lugar da voz e a harpa no lugar do piano.

Duas estrofes inteiras e, no fim, a última frase mais uma vez, quase parando, como quem já dorme.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Acorde, Arranjo, Fonte, Som, acordes_das_notas, ataques, cifra, monta_trechos, pedal, superior
from levadas import camada, sem_borrao, sem_choques

BARRA = F(3)
VOZ, DIREITA, ESQUERDA = 0, 1, 2


def c(k: int) -> F:
    """Começo do compasso k na partitura, que tem anacruse de uma colcheia."""
    return F(1, 2) + BARRA * (k - 1)


# os compassos da partitura em que a harmonia muda no meio: o Ré bemol só chega na última colcheia dos c. 10 e 14, e a cadência
# do c. 17 passa pelo Mi bemol com baixo em Si bemol
PARTIDOS = {10: [(F(0), "Eb"), (F(5, 2), "Eb7")], 14: [(F(0), "Eb"), (F(5, 2), "Eb7")], 17: [(F(0), "Bb7"), (F(1), "Eb/Bb"), (F(2), "Bb7")]}

# (de, até, onde começa na música); a anacruse do piano fica fora só na primeira vez
ESTROFE_1 = (c(1), c(19), F(0))
ESTROFE_2 = (F(0), c(19), F(107, 2))
DESPEDIDA = (c(11) - 1, c(19), F(107))


def le_harmonia(sons: list[Som], trechos: list[tuple]) -> list[tuple[F, Acorde]]:
    """Um acorde por compasso, lido das notas; os de `PARTIDOS` têm mais de um."""
    partidos = {em + c(k) - de: acordes for de, ate, em in trechos for k, acordes in PARTIDOS.items() if de <= c(k) < ate}
    inteiros = [(t, acorde) for t, acorde in acordes_das_notas(sons, F(0), BARRA * 44, BARRA) if t not in partidos]
    return sorted(inteiros + [(barra + x, cifra(nome)) for barra, acordes in partidos.items() for x, nome in acordes], key=lambda x: x[0])


def monta() -> Arranjo:
    f = Fonte("043-cancao-de-ninar")
    a = Arranjo(43, "cancao-de-ninar", "Canção de Ninar (Wiegenlied)", "Brahms's Lullaby (Wiegenlied)", "classicos", tom=(3, False), formula=(3, 4), bpm=78,
                fonte=f, compositor="Johannes Brahms", ano="1868",
                curiosidade="Brahms compôs a canção em 1868 e a dedicou a Bertha Faber pelo nascimento do segundo filho dela.",
                curiosidade_en="Brahms wrote the song in 1868 and dedicated it to Bertha Faber to celebrate the birth of her second son.")
    a.fim = BARRA * 45
    a.faixa("MELODY", "viola", "Viola", nivel=2, reverb=0.3)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa", nivel=3, pan=-0.25, reverb=0.3)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinete", nivel=-7, pan=0.3, reverb=0.3)
    celesta = a.faixa("COUNTER", "celesta", "Celesta", nivel=-6, pan=0.2, reverb=0.35)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas em surdina", nivel=0, pan=-0.1, reverb=0.4)
    violoncelo = a.faixa("BASS", "cello", "Violoncelo", nivel=-4, reverb=0.25)

    for de, ate, em in (ESTROFE_1, ESTROFE_2, DESPEDIDA):
        a.melodia(de, ate, em, VOZ)
        for k, notas in ((14, [67]), (17, [70, 68])):  # as notinhas da partitura
            a.apojatura(em + c(k) - de + (1 if k == 17 else 0), notas)

    trechos = [ESTROFE_1, ESTROFE_2, DESPEDIDA]
    voz, direita, esquerda = (monta_trechos(f, trechos, p) for p in (VOZ, DIREITA, ESQUERDA))
    entre = lambda sons, x, y: [s for s in sons if x <= s.inicio < y]
    segunda, frase_2, despedida = F(60), F(84), F(108)

    # harpa: as duas mãos do piano, com o pedal trocado a cada compasso
    trocas = [BARRA * k for k in range(46)]
    harpa.poe(sem_borrao(pedal(direita + esquerda, trocas)))
    graves = [replace(s, duracao=F(2)) for s in ataques(esquerda) if s.inicio % 3 == 0]
    violoncelo.poe([s for s in graves if s.inicio >= BARRA * 2])

    # o Mi bemol grave é um pedal da peça inteira: fica fora da leitura dos acordes
    harmonia = a.acordes(le_harmonia(voz + direita + [s for s in esquerda if s.altura != 39], trechos))
    cordas.poe(sem_choques(camada(harmonia, F(30), F(54), (51, 68), 3), voz), forca=-2)
    cordas.poe(sem_choques(camada(harmonia, segunda, F(132), (51, 70), 4), voz))
    # a celesta responde na introdução, entra na frase alta e fica sozinha com a viola na despedida
    celesta.poe(superior(entre(direita, F(0), F(6))), transpoe=12)
    celesta.poe(superior(entre(direita, F(54), F(60))), transpoe=12)
    celesta.poe(entre(voz, F(30), F(36)), transpoe=12, forca=-4)
    celesta.poe(entre(voz, F(42), F(48)), transpoe=12, forca=-4)
    celesta.poe(entre(voz, F(83), F(107)), transpoe=12, forca=-2)
    celesta.poe(entre(voz, F(107), F(135)), transpoe=24, forca=2)
    # a melodia escondida que Brahms pôs no piano
    clarinete.poe(superior(entre(direita, F(30), F(51))), forca=-4)
    clarinete.poe(superior(entre(direita, segunda, F(107))))

    # o último acorde fica soando até o fim do compasso
    ultimo = BARRA * 43
    a.fermata(F(6))
    for faixa in (harpa, violoncelo, cordas, celesta):
        faixa.sons = [replace(s, duracao=a.fim - s.inicio) if s.fim > ultimo and s.inicio >= ultimo else s for s in faixa.sons]
    cordas.sons = [replace(s, duracao=a.fim - s.inicio) if s.fim >= F(132) else s for s in cordas.sons]
    # e a caixinha sobe o acorde pela última vez
    celesta.poe([Som(ultimo + F(3 * j, 4), a.fim - ultimo - F(3 * j, 4), altura, -6) for j, altura in ((1, 91), (2, 94), (3, 99))])

    for t, tipo, rotulo in [(F(0), "INTRO", "O balanço do berço"), (F(6), "A", "Boa noite"), (F(30), "B", "Amanhã cedo"), (F(54), "BREAK", "O balanço de novo"),
                            (segunda, "A", "Segunda estrofe"), (frase_2, "B", "Amanhã cedo, com todos"), (despedida, "OUTRO", "Já dormiu")]:
        a.secao(t, tipo, rotulo)
    a.dinamica((0, 58), (5, 62), (12, 66), (18, 70), (28, 64), (30, 72), (42, 76), (51, 62), (54, 56), (60, 68), (72, 74), (82, 70), (84, 82), (96, 88), (105, 68), (107, 58),
               (120, 56), (129, 46), (a.fim, 42))
    for x, y in [(5, 12), (11, 18), (17, 24), (23, 29), (29, 35), (35, 41), (41, 47), (47, 53)]:
        a.frase(F(x), F(y), 8)
        a.frase(F(x + 54), F(y + 54), 8)
    for x, y in [(107, 113), (113, 119), (119, 125), (125, 131)]:
        a.frase(F(x), F(y), 6)
    for t in (30, 42, 84, 96):
        a.respira(F(t), 0.88, F(1))
    a.desliza(F(48), F(53), 68)
    a.andamento(F(54), 78)
    a.desliza(F(102), F(107), 66)
    a.andamento(F(108), 72)
    a.desliza(F(120), F(130), 50)
    a.acorde_final(3.5)
    return a
