"""Cavalgada das Valquírias, com o tema no trompete e os metais por baixo.

A redução de Tausig (a.mxl) dá a melodia, a harmonia e toda a segunda metade. Até o c. 33 as cordas, as madeiras e as trompas
são as da partitura de orquestra (b.mid), que conta os compassos igual. Da abertura ficam quatro compassos, para o tema chegar cedo;
o c. 75 emenda na cadência do c. 162, que começa igual ao c. 76.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, ataques, move
from levadas import BUMBO, CAIXA, PRATO, TRIANGULO_MUDO

BARRA = F(9, 2)
OITAVO = F(1, 2)
PULSO = F(3, 2)
COMPASSOS = [1, 6, 11, 12, *range(13, 76), *range(162, 172)]
FLAUTAS, OBOES, TROMPAS, TEMA_TROMPAS = [0, 1, 2, 3], [4, 5], [13, 14], [15, 16]
VIOLINOS_1, VIOLINOS_2, VIOLAS, CELOS = 19, 20, 21, 22
LONGAS = "2"  # a voz da mão direita que segura o tema; a outra toca a mesma nota curta e segue no arpejo


def fonte(k: int) -> F:
    """Começo do compasso k na partitura, que tem anacruse de uma colcheia."""
    return OITAVO + BARRA * (k - 1)


def n(k: int) -> F:
    """Começo do compasso k da partitura na música."""
    return BARRA * COMPASSOS.index(k)


def dobra(sons: list[Som], baixo: int, alto: int) -> list[Som]:
    """Traz cada nota, por oitavas, para dentro da faixa do instrumento."""
    saida = []
    for s in sons:
        altura = s.altura
        while altura < baixo:
            altura += 12
        while altura > alto:
            altura -= 12
        saida.append(replace(s, altura=altura))
    return saida


def dobra_frases(sons: list[Som], baixo: int, alto: int) -> list[Som]:
    """Como `dobra`, mas a frase inteira muda de oitava junta, para não perder o desenho. A pausa separa as frases."""
    frases: list[list[Som]] = []
    for s in sorted(sons, key=lambda s: s.inicio):
        if frases and s.inicio <= max(o.fim for o in frases[-1]) + OITAVO:
            frases[-1].append(s)
        else:
            frases.append([s])
    saida = []
    for frase in frases:
        desce = 0
        while max(s.altura for s in frase) - desce > alto and min(s.altura for s in frase) - desce - 12 >= baixo:
            desce += 12
        saida += dobra([replace(s, altura=s.altura - desce) for s in frase], baixo, alto)
    return saida


def monta() -> Arranjo:
    f, orquestra = Fonte("041-valquirias"), Fonte("041-valquirias", "b.mid")
    a = Arranjo(41, "valquirias", "Cavalgada das Valquírias", "Ride of the Valkyries", "classicos", tom=(11, True), formula=(9, 8), bpm=141,
                fonte=f, compositor="Richard Wagner", ano="1870",
                curiosidade="Wagner não queria a Cavalgada tocada fora da ópera. Mesmo assim, a partitura foi impressa e vendida à parte.",
                curiosidade_en="Wagner did not want the Ride performed apart from the opera. Even so, the score was printed and sold "
                               "separately.")
    a.fim = BARRA * len(COMPASSOS)
    a.faixa("MELODY", "trumpet", "Trompetes", nivel=2, reverb=0.3)
    trompas = a.faixa("HARMONY", "horn", "Trompas", nivel=4, pan=-0.25, reverb=0.35)
    trombones = a.faixa("HARMONY", "trombone", "Trombones", nivel=5, pan=0.25, reverb=0.3)
    violinos = a.faixa("COUNTER", "string-ensemble", "Violinos", nivel=-2, pan=-0.4, reverb=0.25)
    violas = a.faixa("ARPEGGIO", "viola", "Violas", nivel=2, pan=0.35, reverb=0.25)
    madeiras = a.faixa("COUNTER", "flute", "Flautas e oboés", nivel=-9, pan=0.15, reverb=0.3)
    baixo = a.faixa("BASS", "double-bass", "Violoncelos e contrabaixos", nivel=2, reverb=0.2)
    percussao = a.faixa("DRUMS", "kit-orchestra", "Bumbo, caixa, pratos e triângulo", nivel=-4, reverb=0.3)

    tema: list[Som] = []

    def canta(k: int, x: F, y: F, mao: int, oitava: int, qual: str = "superior", voz: str | None = None) -> None:
        nonlocal tema
        tema += a.melodia(fonte(k) + F(x), fonte(k) + F(y), n(k) + F(x), mao, transpoe=oitava, qual=qual, voz=voz)

    # a anacruse e o primeiro tema, na mão esquerda de Tausig, duas oitavas acima: a altura das trompas de Wagner
    canta(12, 4, BARRA, 1, 24)
    for k in (13, 20):
        canta(k, 0, BARRA * 3 + PULSO + 1, 1, 24, "inferior")
    # a resposta em Mi menor, que passa de uma mão para a outra
    for k in (27, 32):
        canta(k, 0, PULSO, 1, 24)
        canta(k, PULSO, 2, 0, 24, voz=LONGAS)
        canta(k, 4, BARRA, 1, 12)
        canta(k + 1, 0, PULSO, 1, 12)
        canta(k + 1, PULSO, 2, 0, 12, voz=LONGAS)
        canta(k + 1, 4, BARRA, 1, 12)
        canta(k + 2, 0, PULSO, 1, 12)
        canta(k + 2, PULSO, 2, 0, 0, voz=LONGAS)
        canta(k + 2, 3, F(13, 4), 1, 12)
        canta(k + 3, 0, PULSO, 0, 0)
    canta(30, PULSO, 2, 1, 12)
    canta(35, PULSO, 2, 1, 24, "inferior")
    # o tema de novo; em Ré maior sobe uma oitava
    canta(37, 4, BARRA * 4 + 3, 1, 24, "inferior")
    canta(41, 4, BARRA * 4 + 2, 1, 36, "inferior")
    # no c. 39 a fonte traz Fá sustenido no lugar do Ré da mesma frase do c. 14; a mão direita e a partitura de orquestra confirmam o Ré
    troca = n(39) + 1
    a.corrige(troca, 62, "c. 39: Fá sustenido trocado por Ré, como no c. 14 e na mão direita do próprio compasso")
    em_re = lambda sons: [replace(s, altura=s.altura - 4) if s.inicio == troca and s.altura % 12 == 6 else s for s in sons]
    tema = em_re(tema)
    # o chamado das valquírias
    for k in (46, 50):
        canta(k, 0, BARRA * 2, 0, -12)
    for k in (48, 52):
        canta(k, 0, OITAVO, 0, 0)
    for k in (54, 55, 56, 57):
        canta(k, 0, 1, 1, 0)
        canta(k, PULSO, F(7, 2), 1, 12)
        canta(k, F(15, 4), BARRA, 1, 12)
    # o tema em Si maior: a cada compasso a frase troca de mão
    canta(59, 4, BARRA, 0, 0)
    for k in (60, 61, 62, 64, 65, 66):
        canta(k, 0, PULSO, 1, 12)
        canta(k, PULSO, 4, 0, 0, voz=LONGAS)
    for k, oitava in ((63, 24), (67, 12)):
        canta(k, 0, 2, 0, 0, voz=LONGAS)
        canta(k, 4, BARRA, 1, oitava)
    for k in (68, 69, 72, 73):
        canta(k, 0, PULSO, 1, 12)
        canta(k, PULSO, BARRA, 0, 0, voz=LONGAS)
    for k, oitava in ((70, 12), (74, 24)):
        canta(k, 0, PULSO, 1, oitava)
        canta(k, PULSO, 4, 0, 0, voz=LONGAS)
    canta(71, 0, 2, 0, 0, voz=LONGAS)
    canta(71, 4, BARRA, 1, 12)
    canta(75, 0, BARRA, 0, -12)
    # a cadência: a escada desce, volta e sobe por semitons até o último Si
    canta(162, 0, F(1, 4), 0, -12)
    canta(162, PULSO, BARRA * 2, 0, -12)
    canta(164, 0, F(1, 4), 0, 0)
    canta(164, PULSO, BARRA * 2, 0, 0)
    canta(166, 0, BARRA * 3, 0, 12)
    # as mãos se alternam em oitavas, e a escada é a nota que as duas têm em comum: a de cima na esquerda, a de baixo na direita
    for j in range(8, 36):
        mao_esquerda = j % 2 == 0 or j == 9  # a primeira nota fora do tempo ainda está escrita na esquerda
        canta(169, F(j, 4), F(j + 1, 4), int(mao_esquerda), 0, "inferior" if j % 2 else "superior")
    canta(171, 0, OITAVO, 0, 0, "inferior")

    def da_orquestra(k: int, partes: int | list[int], em: int | None = None) -> list[Som]:
        """As notas do compasso k da partitura de orquestra, no lugar dele ou no de outro compasso."""
        return [s for s in move(orquestra.le(fonte(k), fonte(k) + BARRA, partes), n(em or k)) if s.duracao > 0]

    # até o c. 33, a orquestra de Wagner
    for k in [k for k in COMPASSOS if k <= 33]:
        violinos.poe(dobra(da_orquestra(k, [VIOLINOS_1, VIOLINOS_2]), 55, 93))
        violas.poe(dobra(da_orquestra(k, VIOLAS), 48, 88))
        madeiras.poe(dobra(da_orquestra(k, FLAUTAS), 60, 93))
        madeiras.poe(dobra(da_orquestra(k, OBOES), 60, 93), forca=-3)
        trompas.poe(dobra(da_orquestra(k, TROMPAS), 36, 77), forca=-3)
        trompas.poe(dobra(da_orquestra(k, TEMA_TROMPAS), 48, 77))
        baixo.poe(dobra(da_orquestra(k, CELOS), 36, 74), transpoe=-12)
    # a abertura cresce do trinado sozinho
    madeiras.poe(dobra(move(orquestra.le(fonte(1), fonte(2), [6, 9]), n(1)), 60, 93), forca=4)
    # o tema volta com a mesma cavalgada das cordas por baixo
    for k, igual in zip(range(38, 46), (13, 14, 15, 16, 20, 21, 22, 23)):
        violinos.poe(dobra(da_orquestra(igual, [VIOLINOS_1, VIOLINOS_2], k), 55, 93))
        violas.poe(dobra(da_orquestra(igual, VIOLAS, k), 48, 88))
        madeiras.poe(dobra(da_orquestra(igual, FLAUTAS, k), 60, 93))
        trompas.poe(dobra(da_orquestra(igual, TROMPAS, k), 36, 77), forca=-3)

    # do c. 34 em diante, a redução repartida: mão direita nos violinos e nas flautas, esquerda nas violas, nos metais e nos graves
    direita = [s for k in COMPASSOS for s in move(f.le(fonte(k), fonte(k) + BARRA, 0), n(k))]
    esquerda = em_re([s for k in COMPASSOS for s in move(f.le(fonte(k), fonte(k) + BARRA, 1), n(k))])
    # a escada do c. 170 anda em oitavas; o Fá embaixo do primeiro Mi é engano da fonte
    esquerda = [replace(s, altura=52) if (s.inicio, s.altura) == (n(170), 53) else s for s in esquerda]
    entre = lambda sons, x, y: [s for s in sons if n(x) <= s.inicio < n(y) + BARRA]
    for x, y in ((34, 37), (46, 75), (162, 171)):
        violinos.poe(dobra(entre(direita, x, y), 57, 93))
        violas.poe(dobra([s for s in entre(esquerda, x, y) if s.altura >= 46], 48, 84))
        baixo.poe(dobra([s for s in ataques(entre(esquerda, x, y)) if s.inicio % OITAVO == 0 or s.duracao > F(1, 4)], 31, 50))
    baixo.poe(dobra(ataques(entre(esquerda, 38, 45)), 28, 44))
    for x, y in ((34, 36), (46, 53), (60, 67), (69, 69), (73, 75), (162, 163), (171, 171)):
        madeiras.poe(dobra(ataques(entre(direita, x, y), "agudo"), 76, 96), forca=3)
    # trombones e trompas dobram o tema embaixo a partir da volta
    for x, y in ((37, 45), (54, 57), (59, 75), (162, 165)):
        trombones.poe(dobra_frases(entre(tema, x, y), 41, 72))
        trompas.poe(dobra_frases(entre(tema, x, y), 53, 77))
    trombones.poe(dobra(entre(tema, 20, 23) + entre(tema, 27, 35), 41, 62), forca=-6)
    for x, y in ((46, 53), (58, 59), (75, 75), (166, 171)):
        blocos = [s for s in entre(esquerda, x, y) if s.duracao >= F(1, 4)]
        # no meio da escada do c. 75, que anda em uma oitava só, as trompas não repetem as duas oitavas escritas
        blocos = [s for s in blocos if s.inicio not in (n(75) + F(7, 4), n(75) + F(9, 4)) or s.altura < 60]
        trombones.poe(dobra(blocos, 41, 62), forca=-3)
        trompas.poe(dobra(blocos, 53, 74), forca=-3)

    # percussão
    def cavalgada(x: int, y: int, forca: int) -> None:
        for k in range(COMPASSOS.index(x), COMPASSOS.index(y) + 1):
            for j in range(3):
                t = BARRA * k + PULSO * j
                percussao.poe([Som(t, F(1, 2), BUMBO, forca + (4 if j == 0 else 0)), Som(t + F(3, 4), F(1, 4), CAIXA, forca - 10), Som(t + 1, F(1, 4), CAIXA, forca - 6)])

    def rufo(x: F, y: F, de: int, ate: int) -> None:
        passos = int((y - x) * 4)
        percussao.poe([Som(x + F(j, 4), F(1, 8), CAIXA, de + (ate - de) * j // passos) for j in range(passos)])

    for k in range(20, 27):
        percussao.poe([Som(n(k) + PULSO * j, F(1, 4), TRIANGULO_MUDO, -10) for j in range(3)])
    rufo(n(37), n(38), -26, -6)
    cavalgada(38, 45, -6)
    for k in (48, 49, 52, 53):
        rufo(n(k) + OITAVO, n(k) + BARRA, -22, -16)
    rufo(n(58), n(59) + 3, -26, 2)
    cavalgada(60, 75, 0)
    cavalgada(162, 165, 0)
    rufo(n(166), n(171), -26, 6)
    for k in (13, 20, 27, 32, 38, 42, 46, 50, 60, 64, 68, 72, 75, 162, 164):
        percussao.poe([Som(n(k), F(3), PRATO, -14 if k < 38 else 2)])

    # o último acorde fica soando
    a.fermata(F(4))
    percussao.poe([Som(n(171), F(4), peca, 8) for peca in (BUMBO, PRATO)])
    for faixa in (trompas, trombones, violinos, violas, madeiras, baixo):
        faixa.sons = [replace(s, duracao=F(4)) if s.inicio == n(171) else s for s in faixa.sons]

    a.acordes(acordes_das_notas(direita + esquerda, F(0), a.fim, PULSO))
    a.tom(n(60), 11, False)
    for k, tipo, rotulo in [(1, "INTRO", "O trinado levanta voo"), (13, "A", "O tema"), (20, "A", "Em Ré maior"), (27, "B", "Resposta"), (38, "A", "Todos os metais"),
                            (46, "C", "O chamado das valquírias"), (58, "BUILD", "Prepara"), (60, "DROP", "O tema em Si maior"), (68, "B", "Resposta em Si maior"),
                            (162, "OUTRO", "Cadência")]:
        a.secao(n(k), tipo, rotulo)
    a.dinamica((0, 52), (n(6), 70), (n(12), 78), (n(13), 78), (n(17), 80), (n(19), 74), (n(20), 82), (n(24), 82), (n(26), 74), (n(27), 80), (n(30), 88), (n(31), 78),
               (n(32), 82), (n(35), 94), (n(37), 84), (n(38), 92), (n(42), 96), (n(45), 98), (n(46), 86), (n(54), 82), (n(57), 90), (n(58), 70), (n(59) + 3, 100),
               (n(60), 102), (n(68), 98), (n(75), 106), (n(162), 100), (n(165), 92), (n(166), 80), (n(169), 92), (n(171), 112), (a.fim, 108))
    for x, y in [(13, 15), (15, 17), (20, 22), (22, 24), (27, 29), (29, 31), (32, 34), (34, 36), (38, 40), (40, 42), (42, 44), (44, 46), (46, 48), (50, 52), (54, 56),
                 (56, 58), (60, 62), (62, 64), (64, 66), (66, 68), (68, 70), (70, 72), (72, 74), (74, 162)]:
        a.frase(n(x), n(y), 6)
    a.desliza(n(170), n(171), 118)
    return a
