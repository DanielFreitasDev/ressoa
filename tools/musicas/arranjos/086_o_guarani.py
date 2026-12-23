"""O Guarani (abertura), para orquestra: metais e cordas no tema, cordas no canto de amor, volta do tema e final.

A melodia vem de c.abc, que traz os trechos principais em Dó. Tom, oitavas, baixo, arpejos e o contracanto das trombetas são da
redução Ricordi de 1892 (ref-ricordi-sinfonia): o tema em Lá maior; o canto, a volta e o final em Mi maior. Na página 12 o canto
aparece leve, com fecho próprio; na página 14, cheio, com as trombetas. Onde c.abc simplifica, o compasso igual e certo dela
mesma entra no lugar: o 33 pelo 4 e o 31 pelo 30 (ritmo), o 25 pelo 24 (a Ricordi escreve duas vezes a mesma barra).
"""

from fractions import Fraction as F

from abc_leitor import le_abc
from arranjo import Arranjo, Fonte, Som, cifra, move, toca
from levadas import BUMBO, CAIXA, PRATO, camada, sem_choques
from partitura import notas

BARRA = F(4)
CABECA = "X:1\nT:Il Guarany\nM:4/4\nL:1/8\nK:E\n"
EM_LA, EM_MI = -3, 4  # c.abc está em Dó
# mão esquerda do canto, a partir da barra depois da anacruse (Ricordi, páginas 12 e 14)
CANTO = """E,G,B,E G,B,EG | E,G,B,E G,B,EG | F,A,CE A,CEF | B,,B,DF AFDB, | B,,B,DF AFDB, | B,,F,A,B, DB,A,F, |
E,G,B,E G,B,EG | =G,,=G,=CE =G,B,=D=F | =C,E,=G,=C E,G,CE | A,,F,=CE F,^A,^CE | B,,D,F,B, D,F,B,D | B,,D,F,B, ^B,,F,A,D |"""
FECHO_1 = "C,G,CE A,,F,A,C | B,,G,B,E [B,,A,D]4 | E,G,B,E B,,2 z2 |"
FECHO_2 = """C,G,CE ^B,,F,A,D | C,E,G,C A,,C,D,F, | G,,^B,,D,G, A,,C,D,F, | G,,^B,,D,G, A,,C,D,F, |
[^A,,^A,]4 [B,,B,]4 | [^B,,^B,]2 [C,C]2 [^^C,^^C]2 [D,D]2 | z2 [B,,F,A,B,]3 z z2 | z4 [B,,F,A,][B,,F,A,][B,,F,A,][B,,F,A,] |"""
CANTO_BAIXO = """E,,8 | E,,8 | F,,8 | B,,,8 | B,,,8 | B,,,8 | E,,8 | =G,,8 | =C,8 | A,,4 F,,4 | B,,8 | B,,4 ^B,,4 |"""
FECHO_1_BAIXO = "C,4 A,,4 | B,,4 B,,,4 | E,,6 B,,,2 |"
FECHO_2_BAIXO = """C,4 ^B,,4 | C,4 A,,4 | G,,4 A,,4 | G,,4 A,,4 | ^A,,4 B,,4 | ^B,,,2 C,,2 ^^C,,2 D,,2 |
z2 B,,,3 z z2 | z4 B,,,B,,,B,,,B,,, |"""
TROMBETAS = """(3G2c2B2 B4- | B4 E4 | A3G A4 | z8 | (3A2d2c2 c4- | c4 F4 | G3^^F G4 | z8 |
(3E2A2=G2 G4- | =G z z6 | (3D2^G2F2 F4- | F z z6 |"""
# acordes do final (página 16), já no ritmo escrito
FINAL = """[E,G,B,][E,G,B,]z[B,,D,F,B,] [E,G,B,][E,G,B,]z[B,,D,F,B,] | [E,G,B,][E,G,B,]z[B,,D,F,B,] [E,G,B,][E,G,B,]z[B,,D,F,B,] |
[E,G,B,]>[E,G,B,] [E,G,B,]>[E,G,B,] [E,G,B,]>[E,G,B,] [E,G,B,]>[E,G,B,] | [E,G,B,]>[E,G,B,] [E,G,B,]>[E,G,B,] [G,B,E]>[G,B,E] [B,EG]>[B,EG] |
[E,G,B,E]2 z2 [G,^B,DG]2 z2 | [E,G,B,E]2 z2 [G,^B,DG]2 z2 | [E,G,B,E]2 z2 E,2 E,2 |"""
FINAL_BAIXO = """E,E,zB,, E,E,zB,, | E,E,zB,, E,E,zB,, | E,>E, E,>E, E,>E, E,>E, | E,>E, B,,>B,, G,,>G,, E,,>E,, |
E,,2 z2 G,,2 z2 | E,,2 z2 G,,2 z2 | E,,2 z2 E,,2 E,,2 |"""


def le(texto: str) -> list[Som]:
    return [Som(n.inicio, n.duracao, n.altura) for n in notas(le_abc(CABECA + texto), 0, absoluto=True)]


def tremula(alturas: tuple[int, ...], de: F, ate: F, passo: F, de_forca: int = 0, ate_forca: int = 0) -> list[Som]:
    """Tremolo de arco ou rufo: a mesma nota repetida, crescendo ou sumindo."""
    total = int((ate - de) / passo)
    return [Som(de + k * passo, passo, n, de_forca + (ate_forca - de_forca) * k // total) for k in range(total) for n in alturas]


def monta() -> Arranjo:
    f = Fonte("086-o-guarani")
    a = Arranjo(86, "o-guarani", "O Guarani (abertura)", "Il Guarany (Overture)", "brasil", tom=(9, False), formula=(4, 4), bpm=66, fonte=f,
                compositor="Carlos Gomes", ano="1870",
                curiosidade="A abertura de O Guarani ficou conhecida de gerações de brasileiros por abrir o programa de rádio A Voz do "
                            "Brasil.",
                curiosidade_en="Generations of Brazilians know this overture as the opening of the national radio program A Voz do "
                               "Brasil.")
    c = f.compasso
    em = lambda k: BARRA * k
    CANTO_1, CANTO_2, VOLTA, CODA = em(8), em(24), em(45), em(49)
    a.fim = em(59)
    a.faixa("MELODY", "string-ensemble", "Cordas", gainDb=1, reverb=0.35)
    trombeta = a.faixa("COUNTER", "trumpet", "Trombetas", nivel=11, pan=0.25, reverb=0.35)
    trombone = a.faixa("COUNTER", "trombone", "Trombones", nivel=7, pan=0.35, reverb=0.35)
    trompas = a.faixa("HARMONY", "horn", "Trompas", nivel=7, pan=-0.3, reverb=0.35)
    violoncelo = a.faixa("ARPEGGIO", "cello", "Violoncelos", nivel=6, pan=0.15, reverb=0.3)
    contrabaixo = a.faixa("BASS", "double-bass", "Contrabaixos", nivel=0, reverb=0.25)
    timpanos = a.faixa("SUB", "timpani", "Tímpanos", nivel=0, reverb=0.35)
    percussao = a.faixa("DRUMS", "kit-orchestra", "Bumbo, caixa e pratos", nivel=-4, reverb=0.35)

    # melodia: (de, até, onde, quanto muda)
    def toca_barras(lista: list[tuple[int, int, int]], onde: F) -> F:
        for de, ate, muda in lista:
            a.melodia(c(de), c(ate), onde, transpoe=muda)
            onde += c(ate) - c(de)
        return onde

    toca_barras([(1, 4, EM_LA), (33, 34, EM_LA), (5, 8, EM_LA + 12)], F(0))
    a.melodia(c(8), c(8) + 3, em(7), transpoe=EM_LA + 12)
    a.melodia(c(8) + 3, c(9), em(7) + 3, transpoe=EM_MI)
    # primeira vez: até o fecho da página 12, e a barra 8 resolve
    toca_barras([(9, 22, EM_MI)], CANTO_1)
    a.melodia(c(23), c(23) + 2, em(21), transpoe=EM_MI)
    a.melodia(c(23) + 2, c(24), em(21) + 2, transpoe=EM_MI - 12)
    toca_barras([(25, 26, EM_MI - 12), (8, 9, EM_MI)], em(22))
    # segunda vez: a barra repetida entra no grave, como na redução, e a subida leva à volta do tema
    toca_barras([(9, 23, EM_MI)], CANTO_2)
    a.melodia(c(23), c(23) + 2, em(38), transpoe=EM_MI)
    a.melodia(c(23) + 2, c(24), em(38) + 2, transpoe=EM_MI - 12)
    toca_barras([(25, 26, EM_MI - 12), (25, 27, EM_MI - 12), (27, 30, EM_MI)], em(39))
    # o quarto compasso da volta fecha em Si natural, como em c.abc: na Ricordi (página 15) o Si sustenido leva a mais desenvolvimento,
    # e aqui a música vai direto para a coda em Mi
    toca_barras([(31, 32, EM_MI), (31, 34, EM_MI)], VOLTA)
    toca_barras([(34, 36, EM_MI + 12), (36, 43, EM_MI)], CODA)
    a.melodia(c(43), f.fim, em(58), transpoe=EM_MI)
    a.fermata(F(4))
    cordas = next(x for x in a.faixas if x.papel == "MELODY").sons

    def progressao(texto: str, onde: F) -> list:
        """Um acorde por barra; "x,y" divide a barra em partes iguais."""
        saida = []
        for k, barra in enumerate(texto.split()):
            partes = barra.split(",")
            saida += [(onde + em(k) + BARRA * j / len(partes), cifra(p)) for j, p in enumerate(partes)]
        return saida

    canto = "B7 E E F#m7 B7 B7 B7 E C/G,G7 C F#m7b5/A,F#7 B B,B#dim7"
    harmonia = a.acordes(
        progressao("A,F#m A,F#m A,F#m E7 A,F#m A,D A,C#7/G# F#m,F#m,D#m7b5,B7", F(0)) + progressao(canto + " C#m,F#m/A E/B,B7 E,E,E,B7", CANTO_1)
        + progressao(canto + " C#m,B#dim7 C#m,D#m7b5/A G#7,D#m7b5/A G#7,D#m7b5/A A#7,G#tr/B G#7/B#,A/C#,A#7/D,D#m B7 B7", CANTO_2)
        + progressao("E,C#m E,C#m E,C#m,C#m,C#m B7 E E E E E,E,G#,G# E,E,G#,G# E E E E", VOLTA))

    # o tema dos metais, primeiro em Lá, depois em Mi
    tema = lambda de, ate, onde, muda: move(f.le(c(de), c(ate)), onde, muda)
    for metal, em_la, em_mi in ((trombeta, EM_LA, EM_MI - 12), (trombone, EM_LA - 12, EM_MI - 24)):
        metal.poe(tema(1, 4, F(0), em_la) + tema(33, 34, em(3), em_la))
        metal.poe(tema(5, 6, em(4), em_la) + [Som(em(5), F(2), 76 + em_la)])
        metal.poe(tema(31, 32, VOLTA, em_mi) + tema(31, 34, em(46), em_mi), forca=2)
    violoncelo.poe(tema(33, 34, em(3), EM_LA - 24))
    violoncelo.poe(tema(33, 34, em(48), EM_MI - 24))
    trombeta.poe(le(TROMBETAS), em(25), forca=-3)
    trombeta.poe(tema(36, 37, em(51), EM_MI) + tema(37, 41, em(52), EM_MI - 12)[:-2], forca=2)
    trombeta.poe([Som(em(55) + 2 + k, F(1), 64, 2) for k in (0, 1)])

    # acordes da abertura: Lá maior e Fá sustenido menor em mínimas, depois em tremolo
    for k in range(3):
        trompas.poe([Som(em(k) + q, F(2), n) for q, ns in ((0, (57, 61, 64)), (2, (57, 61, 66))) for n in ns])
        violoncelo.poe(toca([Som(em(k) + q, F(2), n) for q, ns in ((0, (45, 52, 57)), (2, (42, 49, 54))) for n in ns], 0.9))
        contrabaixo.poe([Som(em(k), F(2), 33), Som(em(k) + 2, F(2), 30)])
    contrabaixo.poe([Som(em(3), F(4), 40)])
    fuso = F(1, 8)
    for k, notas_do_tremolo, baixo, de, ate in ((8, (45, 52), 33, 0, 0), (9, (42, 49), 30, 0, 0), (10, (45, 52), 33, 0, -4), (11, (50, 54), 38, -10, -10),
                                                (12, (45, 52), 33, -8, -8), (13, (44, 49), 32, -8, -10)):
        violoncelo.poe(tremula(notas_do_tremolo, F(2 * k), F(2 * k + 2), fuso, de, ate))
        contrabaixo.poe([Som(F(2 * k), F(2), baixo)])
    # a barra 8 desce Fá#, Fá, Mi, Ré# em colcheias (Ricordi, página 5); o Ré# espera a anacruse do canto, em Si com sétima
    for grave in (violoncelo, contrabaixo):
        grave.poe([Som(em(7) + F(k, 2), F(1, 2) if k < 3 else F(3, 2), 42 - k, -4) for k in range(4)])
    trompas.poe([Som(em(4) + q, F(2), n) for q, ns in ((0, (57, 61, 64)), (2, (57, 61, 66)), (4, (57, 61, 64))) for n in ns])
    trompas.poe([Som(em(6), F(2), 61), Som(em(6), F(2), 64), *[Som(em(6) + 2, F(2), n) for n in (56, 61, 65)],
                 *[Som(em(7), F(3), n) for n in (57, 61, 66)]])

    # o canto: arpejos destacados no violoncelo, baixo preso, trompas que entram na segunda frase
    for inicio, fecho, fecho_baixo in ((em(9), FECHO_1, FECHO_1_BAIXO), (em(25), FECHO_2, FECHO_2_BAIXO)):
        violoncelo.poe(toca(le(CANTO), 0.85), inicio)
        violoncelo.poe(toca(le(fecho), 0.9), inicio + em(12))
        contrabaixo.poe(le(CANTO_BAIXO), inicio)
        contrabaixo.poe(toca(le(fecho_baixo), 0.95), inicio + em(12))
    trompas.poe(sem_choques(camada(harmonia, em(15), em(23) + 3, (54, 69)), cordas), forca=-3)
    trompas.poe(sem_choques(camada(harmonia, em(25), em(42), (54, 70)), cordas))
    pontas = le(FECHO_2)
    for metal in (trompas, trombone):  # as oitavas que sobem e os acordes de Si com sétima
        metal.poe([s for s in pontas if s.inicio >= 16 and (metal is trombone or s.inicio >= 24)], em(37), forca=2)

    # volta do tema: tremolo embaixo, acordes nas trompas
    for k, notas_do_tremolo, baixo, acorde in ((0, (52, 59), 40, (56, 59, 64)), (2, (49, 56), 37, (56, 61, 64))):
        for barra in (45, 46, 47):
            ate = 1 if barra == 47 and k == 0 else 2
            de = 1 if barra == 47 and k == 2 else k
            t, fim = em(barra) + de, em(barra) + k + ate
            violoncelo.poe(tremula(notas_do_tremolo, t, fim, F(1, 4)))
            contrabaixo.poe([Som(t, fim - t, baixo)])
            trompas.poe([Som(t, fim - t, n, 2) for n in acorde])
    trompas.poe([Som(em(48), F(4), n, 2) for n in (59, 63, 66)])
    contrabaixo.poe([Som(em(48), F(4), 35)])

    # final
    acordes, baixos = toca(le(FINAL), 0.85), toca(le(FINAL_BAIXO), 0.85)
    trompas.poe(acordes, CODA, forca=2)
    violoncelo.poe([s for s in acordes if s.altura <= 64], CODA)
    trombone.poe(baixos, CODA, 0, 2)
    contrabaixo.poe([Som(s.inicio, s.duracao, s.altura - 12 if s.altura >= 45 else s.altura) for s in baixos], CODA)
    violoncelo.poe(tremula((40, 52), em(56), em(58), F(1, 4), -14, 6))
    contrabaixo.poe([Som(em(56), F(8), 28)])
    trompas.poe([Som(em(56) + 4, F(4), n, -4) for n in (52, 56, 59)])
    for metal, alturas in ((trombeta, (68, 71)), (trombone, (52, 59)), (trompas, (56, 59, 64)), (violoncelo, (40, 52)), (contrabaixo, (28,))):
        metal.poe([Som(em(58), F(4), n, 4) for n in alturas])

    # tímpanos e pratos
    toques = [(0, 45), (2, 42), (4, 45), (6, 42), (8, 45), (10, 42), (12, 40), (14, 40), (15, 40)]
    timpanos.poe([Som(F(t), F(1), n, 2) for t, n in toques])
    timpanos.poe(tremula((45,), em(4), em(5) + 2, fuso, 4, 0) + tremula((45,), em(6), em(6) + 2, fuso, -8, -18))
    timpanos.poe([Som(em(b) + q, F(1), n, v) for b, q, n, v in ((31, 0, 40, -10), (39, 2, 45, -4), (40, 2, 45, 0), (41, 0, 46, 0), (41, 2, 47, 2), (43, 1, 47, 4))])
    timpanos.poe([Som(em(42) + q, F(1), n, 2) for q, n in enumerate((48, 49, 50, 51))])
    timpanos.poe(tremula((47,), em(44), VOLTA, F(1, 4), -8, 6))
    timpanos.poe([Som(em(b) + q, F(1), n, 4) for b in (45, 46) for q, n in ((0, 40), (2, 49))])
    timpanos.poe([Som(em(47), F(1), 40, 4), Som(em(47) + 1, F(1), 49, 4), Som(em(47) + 3, F(1), 49, 4)] + tremula((47,), em(48), CODA, F(1, 4), -4, 6))
    timpanos.poe([Som(s.inicio, F(1, 2), 40 if s.altura % 12 == 4 else 47 if s.altura % 12 == 11 else 44, 2) for s in baixos], CODA)
    timpanos.poe(tremula((40,), em(56), em(58), F(1, 4), -12, 8) + [Som(em(58), F(4), 40, 8)])
    percussao.poe([Som(F(t), F(1), BUMBO, 0) for t in range(0, 12, 2)])
    percussao.poe([Som(t + q, F(2), n, v) for t in (em(4), VOLTA, em(46), CODA, em(53), em(54), em(55), em(58)) for q, n, v in ((0, PRATO, 0), (0, BUMBO, 4))])
    percussao.poe(tremula((CAIXA,), em(44) + 2, VOLTA, F(1, 4), -14, 2) + tremula((CAIXA,), em(57), em(58), F(1, 4), -16, 4))
    percussao.poe([Som(CODA + em(b) + q, F(1, 2), CAIXA, -4) for b in (0, 1) for q in (F(0), F(1, 2), F(3, 2), F(2), F(5, 2), F(7, 2))])

    for t, tipo, rotulo in ((F(0), "A", "O tema, em Lá maior"), (CANTO_1, "B", "Canto das cordas, em Mi maior"), (CANTO_2, "B", "Canto com as trombetas"),
                            (VOLTA, "DROP", "Volta o tema"), (CODA, "OUTRO", "Final")):
        a.secao(t, tipo, rotulo)
    a.tom(CANTO_1, 4, False)
    a.excecao("tom", "a armadura é de Lá maior nas duas edições; Lá alterna com Fá# menor, e a página 5 da Ricordi fecha em Fá# menor", em=0)
    a.dinamica((0, 98), (em(3), 102), (em(4), 108), (em(5) + 1, 106), (em(5) + 2, 72), (em(7), 66), (CANTO_1, 66), (em(12), 76), (em(16), 78), (em(17), 68),
               (em(20), 82), (em(22), 74), (CANTO_2 - 1, 80), (CANTO_2, 90), (em(29), 96), (em(33), 84), (em(36), 96), (em(39), 84), (em(41), 92), (em(43), 104),
               (em(44), 98), (VOLTA, 108), (em(48), 106), (CODA, 102), (em(53), 110), (em(56), 100), (a.fim, 112))
    for t in (em(9), em(13), em(17), em(25), em(29), em(33)):
        a.frase(t, t + em(4), 6)
    a.respira(em(5) + 2, 0.9)
    a.desliza(em(6) + 2, em(7) + 2, 48)
    a.andamento(CANTO_1, 112)
    a.desliza(em(21), em(23), 84)
    a.andamento(CANTO_2, 120)
    a.desliza(em(41), em(44), 132)
    a.respira(VOLTA, 0.75, F(2))
    a.andamento(VOLTA, 92)
    a.andamento(CODA, 120)
    a.desliza(em(55), em(56), 96)
    a.andamento(em(58), 76)
    return a
