"""Odeon, para o piano de Nazareth com a orquestrinha da sala de espera do cinema: cordas, clarinete e percussão leve.

Forma: A B A trio (duas vezes) A. Na parte A quem canta é a mão esquerda. O tema vem da edição Musica Brasilis (b.abc, até o
compasso 7) e o resto da melodia vem do arranjo para violão (a.musicxml), devolvido ao tom e às oitavas do piano. Baixo e
acordes foram copiados da edição para piano (ref-musicabrasilis.pdf).
"""

from fractions import Fraction as F

from abc_leitor import le_abc
from arranjo import Arranjo, Fonte, Som, corta, move, progressao, toca
from levadas import PANDEIRO, RECO, SURDO_MUDO, TRIANGULO, contracanto, percussao
from partitura import notas

BARRA = F(2)
UM = F(1)  # a anacruse ocupa um compasso de 1/4

CABECA = "X:1\nT:Odeon\nM:2/4\nL:1/16\nK:E\n"
A_ACORDES = """z2[G,CEG]2 z2[G,^B,F]2 | z2[G,CE]2 z2[^E,G,C]2 | z2[F,A,C]2 z2[^E,B,C]2 | z2[F,A,C]2 z4 |
z2[Ac]2 z2[FAc]2 | z2[FA]2 z2[E=GA]2 | z2[DFG]2 [D,F,G,]2^B,2 | [C,E,G,C]4 GEC[^B,D] |
z2[G,CEG]2 z2[G,^B,F]2 | z2[G,CE]2 z2[^E,G,C]2 | z2[F,A,C]2 z2[^E,B,C]2 | z2[F,A,C]2 z2[F,A,=C]2 |
z[^B,F]2[B,F] z[F^B]2[FB] | z[EG]2[EG] z[CF]2[CF] | z[CE]2[CE] z[F,^B,]2[F,B,] | E,2[G,E]2 E,4 |"""
A_BAIXO = """z8 | z8 | z8 | z8 | z8 | z8 | z8 | C,4 z4 | z8 | z8 | z8 | z8 |
D,,3D,, G,,3G,, | C,,3C,, F,,3^^F,, | G,,3G,, G,,,3G,,, | C,,4 z4 |"""
B_ESQUERDA = """z[F,^A,E]2[F,A,E] z2[=A,B,F]2 | z[G,B,E]2[G,B,E] z2[B,E]2 | z[A,B,D]2[A,B,D] z2[A,B,D]2 | z[G,B,=D]2[G,B,D] z2[G,B,D]2 |
z[CF]2[CF] A,2^A,2 | B,3B, ^A,2A,2 | =A,3A, A,2A,2 | z[G,B,]2[G,B,] z2[E,G,B,]2 |
z[F,^A,E]2[F,A,E] z2[=A,B,F]2 | z[G,B,E]2[G,B,E] z2[B,E]2 | z[A,B,D]2[A,B,D] z2[A,B,D]2 | z[G,B,=D]2[G,B,D] z2[G,B,D]2 |
z[CF]2[CF] A,2^A,2 | B,3B, ^A,2A,2 | =A,3A, A,2A,2 | [E,G,]2[EGB]2 z4 |"""
B_DIREITA = """ze2e zd2d | zB2B z4 | za2a za2a | zg2g z[=dg]2[dg] | z[cf]2[cf] z[A=c]2[Ac] | z[GB]2[GB] z[E=G]2[EG] | z[DF]2[DF] zD2D | z8 |
ze2e zd2d | zB2B z4 | za2a za2a | zg2g z[=dg]2[dg] | z[cf]2[cf] z[A=c]2[Ac] | z[GB]2[GB] z[E=G]2[EG] | zD2D DD2D | z8 |"""
B_BAIXO = """C,2z2 D,2z2 | E,2z2 G,2z2 | F,2z2 F,2z2 | =F,2z2 F,2z2 | A,2z2 A,,2^A,,2 | B,,3B,, B,,2B,,2 | B,,3B,, B,,2B,,2 | E,2z2 B,,2z2 |
C,2z2 D,2z2 | E,2z2 G,2z2 | F,2z2 F,2z2 | =F,2z2 F,2z2 | A,2z2 A,,2^A,,2 | B,,3B,, B,,2B,,2 | B,,3B,, B,,2B,,2 | E,2E,,2 z4 |"""
TRIO_13_ESQUERDA = """z8 | z8 | z3[B,D] z2[B,D]2 | z3[B,E] z2[B,E]2 | z8 | z8 | z3[B,D] z2[B,D]2 | z3[B,E] z2[B,E]2 |
z3[G,B,=D] z2[G,B,D]2 | z3[A,C] z2[A,C]2 | z3[G,^B,] z2[G,B,]2 | z3[G,C] z2[G,C]2 | z3[E,=G,C] z2[E,G,C]2 |"""
TRIO_13_DIREITA = """[=DG]zz[DG] z4 | [DA]zz[DA] z4 | zAAA zAAA | zGGG z4 | [=DG]zz[DG] z4 | [DA]zz[DA] z4 | z[Ad][Ad][Ad] z[Ad][Ad][Ad] | zGGG z4 |
z[B=d][Bd][Bd] z[Bd][Bd][Bd] | z[Ac][Ac][Ac] z[Ac][Ac][Ac] | z[G^B][GB][GB] z[GB][GB][GB] | z[Gc][Gc][Gc] z[Gc][Gc][Gc] | z[E=G][EG][EG] z[EG][EG][EG] |"""
TRIO_13_BAIXO = """=F,,3=F, F,,4 | F,,3F, F,,4 | B,,3z A,2z2 | E,3z G,2z2 | =F,,3=F, F,,4 | F,,3F, F,,4 | B,,3z A,2z2 | E,3z G,2z2 |
=F,3z F,2z2 | F,3z F,2z2 | D,3z F,2z2 | C,3z E,2z2 | ^A,,3z A,,2z2 |"""
CASA_1 = ("z3[E,G,B,] z2[E,G,B,]2 | ^A,3A, A,2A,2 | =A,3A, z4 |", "z[EG][EG][EG] zEEE | z[CE][CE][CE] z[CE][CE][CE] | zDD[DF] z4 |",
          "B,,3z B,,2z2 | B,,3B,, B,,2B,,2 | B,,3B,, B,,4 |")
CASA_2 = ("z3[E,G,B,] z2[B,E]2 | z[CF]2^A, B,2[=A,B,D]2 | z2[G,B,E]2 z4 |", "z8 | z8 | z2[gbe'g'b'e'']2 z4 |",
          "B,,3z G,2z2 | A,2z^A,, B,,2z2 | E,2z2 z4 |")

HARMONIA_A = """C#m/E G#7/D# | C#m C#7/B | F#m/A C#7/G# | F#m | F#m F#m/E | D#tr A7/C# | G#7/B# G#7/D# | C#m |
C#m/E G#7/D# | C#m C#7/B | F#m/A C#7/G# | F#m F#m7(b5)/E | D#° G#7 | C#m F#m | C#m/G# G#7 | C#m |"""
B_OITO_CIFRA = "F#7/C# B7/D# | E E/G# | B7/F# | F° | F#m/A A° | E/B A#°/B | B7 | E E/B"
HARMONIA_B = f"{B_OITO_CIFRA} | F#7/C# B7/D# | E E/G# | B7/F# | F° | F#m/A A° | E/B A#°/B | B7 | E"
TRIO_13_CIFRA = "F° | B7/F# | B7 | E | F° | B7/F# | B7 | E | F° | F#m | G#7/D# | C#m | A#°"


def le(texto: str) -> list[Som]:
    return [Som(n.inicio, n.duracao, n.altura) for n in notas(le_abc(CABECA + texto + "]"), 0, absoluto=True)]


def no_grave(sons: list[Som]) -> list[Som]:
    """O contrabaixo soa uma oitava abaixo da mão esquerda, menos nas notas que já são graves."""
    return [Som(s.inicio, s.duracao, s.altura - 12 if s.altura >= 48 else s.altura, s.forca) for s in sons]


def monta() -> Arranjo:
    f, tema = Fonte("087-odeon"), Fonte("087-odeon", "b.abc")
    a = Arranjo(87, "odeon", "Odeon", "Odeon", "brasil", tom=(1, True), formula=(1, 4), bpm=75, fonte=f,
                compositor="Ernesto Nazareth", ano="1909",
                curiosidade="O título homenageia o Cinema Odeon, no Rio, onde Nazareth tocava piano na sala de espera.",
                curiosidade_en="The title honors the Cinema Odeon in Rio de Janeiro, where Nazareth played the piano in the waiting room.")
    a.formula(UM, 2, 4)
    em = lambda k: UM + BARRA * k
    A1, B, A2, T1, T2, A3, FIM = (em(k) for k in (0, 16, 32, 48, 64, 80, 95))
    a.fim = em(97)
    piano = dict(reverb=0.2)
    a.faixa("MELODY", "piano", "Piano, melodia", **piano)
    acordes = a.faixa("HARMONY", "piano", "Piano, acordes", nivel=3, **piano)
    violoncelo = a.faixa("COUNTER", "cello", "Violoncelo", nivel=1, pan=0.3, reverb=0.25)
    violino = a.faixa("COUNTER", "violin", "Violino", nivel=-1, pan=-0.35, reverb=0.25)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinete", nivel=-2, pan=-0.15, reverb=0.25)
    beliscado = a.faixa("HARMONY", "pizzicato", "Cordas em pizzicato", nivel=4, pan=0.2, reverb=0.2)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixo", reverb=0.15)
    ritmo = a.faixa("DRUMS", "kit-brazil", "Reco-reco e pandeiro", nivel=-8)

    c, b, q = f.compasso, tema.compasso, F(1, 4)
    canto_grave, canto = {}, {}
    for t in (A1, A2, A3):
        grave = a.melodia(0, b(7) + 1, t - 3 * q, qual="inferior", fonte=tema)
        a.melodia(c(8) + 5 * q, c(9) + 1, t + 6 * BARRA + 5 * q, voz="1", transpoe=11)
        grave += a.melodia(c(9) + 5 * q, c(14), t + 7 * BARRA + 5 * q, qual="inferior", transpoe=-1)
        canto[t] = a.melodia(c(14), c(17) + (0 if t == A3 else 1), t + 12 * BARRA, voz="1", transpoe=-1)
        canto_grave[t] = grave
    # parte B: o violão do arranjo soa uma oitava abaixo do piano, e tudo volta ao lugar com 11 semitons
    canto[B] = a.melodia(c(18) + 5 * q, c(27), B - 3 * q, voz="1", transpoe=11)
    canto[B] += a.melodia(c(19), c(25), B + 8 * BARRA, voz="1", transpoe=11)
    canto[B] += a.melodia(c(27), c(28) + 1, B + 14 * BARRA, voz="1", transpoe=11)
    canto[T1] = a.melodia(c(29) + 5 * q, c(46), T1 - 3 * q, voz="1", transpoe=11)
    canto[T2] = a.melodia(c(30), c(43), T2, voz="1", transpoe=11)
    corrida = a.melodia(c(46), c(48) + F(1, 2), T2 + 13 * BARRA, transpoe=23, voz="1")
    a.corrige(T2 + 13 * BARRA + 7 * q, 96, "o arranjo para violão tira o sustenido deste Si, que está na edição para piano (Musica Brasilis, compasso 53)")
    a.melodia(c(17), c(17) + 1, FIM, voz="1", transpoe=-1)
    a.melodia(c(49) + 1, f.fim, FIM + 1, voz="1", transpoe=11)
    a.fermata(F(3))
    rapida = F(1, 12)
    for t in (B - 3 * q, B + 7 * BARRA + 5 * q):
        a.apojatura(t, [71, 75], rapida)
    for t in (B + BARRA + 5 * q, B + 9 * BARRA + 5 * q):
        a.apojatura(t, [76, 80], rapida)
    a.apojatura(B + 7 * BARRA + q, [63, 66], rapida)

    harmonia = []
    for t in (A1, A2, A3):
        harmonia += a.acordes(progressao(HARMONIA_A, BARRA), t)
    harmonia += a.acordes(progressao(HARMONIA_B, BARRA), B)
    harmonia += a.acordes(progressao(f"{TRIO_13_CIFRA} | E/B | F#7/B | B7", BARRA), T1)
    harmonia += a.acordes(progressao(f"{TRIO_13_CIFRA} | E/B E/G# | F#m/A B7 | E", BARRA), T2)
    harmonia.sort(key=lambda x: x[0])

    # piano: a mão que acompanha; as duas mãos do trio se dividem entre o piano e o pizzicato
    parte_a, baixo_a = le(A_ACORDES), le(A_BAIXO)
    for t in (A1, A2, A3):
        ate = 15 * BARRA if t == A3 else 16 * BARRA
        acordes.poe(toca(corta(parte_a, F(0), ate), 0.9), t)
        baixo.poe(corta(baixo_a, 12 * BARRA, ate), t)
    acordes.poe(toca(le(B_ESQUERDA), 0.8), B)
    acordes.poe(toca(le(B_DIREITA), 0.9), B, forca=-2)
    baixo.poe(no_grave(le(B_BAIXO)), B)
    for t, casa in ((T1, CASA_1), (T2, CASA_2)):
        acordes.poe(toca(le(f"{TRIO_13_ESQUERDA} {casa[0]}"), 0.8), t)
        direita = le(f"{TRIO_13_DIREITA} {casa[1]}")
        acordes.poe([s for s in direita if s.altura <= 84], t, forca=-3)
        beliscado.poe([s for s in direita if s.altura <= 88], t, forca=0 if t == T1 else 3)
        baixo.poe(no_grave(le(f"{TRIO_13_BAIXO} {casa[2]}")), t)

    # violoncelo: dobra o tema grave a partir da segunda frase; no trio e na parte B canta por baixo
    dobra = lambda sons, de, ate: [s for s in sons if de <= s.inicio < ate and s.altura >= 36]
    violoncelo.poe(dobra(canto_grave[A1], A1 + 7 * BARRA + 1, A1 + 12 * BARRA))
    violoncelo.poe(dobra(canto_grave[A2], A2 - 1, A2 + 12 * BARRA), forca=3)
    violoncelo.poe(dobra(canto_grave[A3], A3 - 1, A3 + 12 * BARRA), forca=5)
    violoncelo.poe(contracanto(harmonia, B + 8 * BARRA, B + 15 * BARRA, (50, 64), canto[B], F(1)))
    violoncelo.poe(contracanto(harmonia, T1 + 8 * BARRA, T1 + 16 * BARRA - 1, (48, 62), canto[T1], F(2)))
    violoncelo.poe(contracanto(harmonia, T2 + 8 * BARRA, T2 + 15 * BARRA, (48, 62), canto[T2] + corrida, F(2)), forca=2)
    # contrabaixo: na segunda e na terceira parte A, pisca as notas do tema uma oitava abaixo
    for t in (A2, A3):
        baixo.poe([Som(s.inicio, F(1, 2), s.altura - 12, -2) for s in canto_grave[t] if t <= s.inicio < t + 12 * BARRA and s.inicio % 1 == 0])
    # violino: dobra a segunda metade da parte B, o trecho "mimoso" do trio e o fim de cada parte A
    violino.poe([s for s in canto[B] if s.inicio >= B + 7 * BARRA + 1])
    violino.poe([s for s in canto[T2] if s.inicio >= T2 + 8 * BARRA], forca=3)
    violino.poe([Som(T2 + 13 * BARRA, F(2), 76), Som(T2 + 14 * BARRA, F(1), 78), Som(T2 + 14 * BARRA + 1, F(1), 75), Som(T2 + 15 * BARRA, F(1), 76)])
    violino.poe(canto[A3], transpoe=12, forca=2)
    # clarinete: sustenta por dentro na segunda parte A e responde no trio
    clarinete.poe(contracanto(harmonia, A2 + 8 * BARRA, A2 + 15 * BARRA, (61, 74), canto_grave[A2] + canto[A2], F(1)))
    clarinete.poe(canto[A2][-1:], transpoe=0)
    clarinete.poe(contracanto(harmonia, T2, T2 + 8 * BARRA, (59, 69), canto[T2], F(2)))
    clarinete.poe(contracanto(harmonia, A3, A3 + 15 * BARRA, (61, 74), canto_grave[A3] + canto[A3], F(1)), forca=2)
    # pizzicato: pontua os acordes da parte A quando ela volta
    for t in (A2, A3):
        forca = -4 if t == A2 else 0
        beliscado.poe(corta(parte_a, F(0), 4 * BARRA) + corta(parte_a, 8 * BARRA, 12 * BARRA), t, transpoe=12, forca=forca)
        beliscado.poe(corta(parte_a, 4 * BARRA, 6 * BARRA), t, forca=forca)

    ritmo.poe(percussao("maxixe", B, B + 15 * BARRA, 8, {RECO}))
    ritmo.poe(percussao("maxixe", A2, A2 + 12 * BARRA, 8, {RECO}, forca=-3))
    for t in (T1, T2):
        ritmo.poe(percussao("maxixe", t, t + 15 * BARRA, 8, {PANDEIRO, SURDO_MUDO}))
    ritmo.poe([Som(T2 + BARRA * k, F(1, 2), TRIANGULO, 0) for k in (0, 4, 8)])
    ritmo.poe(percussao("maxixe", A3, A3 + 15 * BARRA, 8, forca=2))

    # "para terminar": Dó#, Sol# e o acorde de Dó# menor
    acordes.poe([Som(FIM, F(1), 52, 2)] + [Som(FIM + 1, F(3), n, 2) for n in (73, 76, 80)])
    baixo.poe([Som(FIM, F(1, 2), 37), Som(FIM + F(1, 2), F(1, 2), 44), Som(FIM + 1, F(3), 37, 4)])
    violoncelo.poe([Som(FIM + 1, F(3), 49)])
    violino.poe([Som(FIM + 1, F(3), 80, -4)])
    clarinete.poe([Som(FIM + 1, F(3), 64, -2)])
    beliscado.poe([Som(FIM + 1, F(1), n, 2) for n in (61, 64, 68, 73)])
    ritmo.poe([Som(FIM + 1, q, PANDEIRO, 6), Som(FIM + 1, q, SURDO_MUDO, 4)])

    for t, tipo, rotulo in ((F(0), "A", "A mão esquerda canta"), (B, "B", "Espressivo, em Mi maior"), (A2, "A", "Tema, com violoncelo"),
                            (T1, "C", "Trio, com brilho"), (T2, "C", "Trio, com a orquestra"), (A3, "A", "Último tema"), (FIM, "OUTRO", "Para terminar")):
        a.secao(t, tipo, rotulo)
    mf = lambda t, k, v: (t + BARRA * k, v)
    a.dinamica((0, 70), mf(A1, 6, 76), mf(A1, 8, 72), mf(A1, 13, 82), mf(A1, 15, 74), mf(B, -1, 84), mf(B, 4, 86), mf(B, 6, 74), mf(B, 7, 82), mf(B, 9, 88),
               mf(B, 12, 84), mf(B, 15, 74), mf(A2, 0, 70), mf(A2, 7, 78), mf(A2, 13, 84), mf(A2, 15, 80))
    for t, soma in ((T1, 0), (T2, 5)):  # ff, menos, ff, mimoso, como na partitura
        a.dinamica(mf(t, 0, 92 + soma), mf(t, 2, 90 + soma), mf(t, 2, 78 + soma), mf(t, 4, 80 + soma), mf(t, 4, 92 + soma), mf(t, 7, 88 + soma),
                   mf(t, 8, 72 + soma), mf(t, 12, 76 + soma), mf(t, F(31, 2), 88 + soma))
    a.dinamica(mf(A3, F(-1, 4), 80), mf(A3, 6, 88), mf(A3, 8, 86), mf(A3, 13, 98), (FIM, 92), (a.fim, 96))
    for t in (A1, B, A2, T1, T2, A3):
        for k in range(4):
            de = t - 3 * q + 4 * BARRA * k
            a.frase(max(de, F(0)), de + 4 * BARRA, 6)
    for t in (B, A2, T1, A3):
        a.respira(t - 3 * q, 0.86)
    a.andamento(B, 78)
    a.andamento(A2, 75)
    a.andamento(T1, 80)
    a.desliza(T1 + 14 * BARRA, T1 + 15 * BARRA + 1, 68)  # "f e rit." da casa 1
    a.andamento(T2, 81)
    a.andamento(A3 - 3 * q, 76)
    a.desliza(FIM - 2, FIM + 1, 54)
    return a
