"""Brejeiro, para bandinha de coreto: clarinete, flauta, bombardino, cavaquinho, violão, tuba e percussão. Forma inteira.

A melodia e a cifra vêm da edição do IMS. O acompanhamento é a mão esquerda do piano de Nazareth, copiada da edição
Musica Brasilis (ref-musicabrasilis-piano.pdf): o violão toca a mão inteira e a tuba fica com as notas que ela apoia.
No trio, a flauta dobra a oitava de cima, que está escrita no piano.
"""

from fractions import Fraction as F

from abc_leitor import le_abc
from arranjo import Arranjo, Fonte, Som, ataques, corta, move, toca
from levadas import PANDEIRO, RECO, SURDO, acordes, contracanto, percussao, sem_choques
from partitura import notas

BARRA = F(2)
# Mão esquerda, compassos 1 a 52 (o 36 é a casa "Fine", que prepara o trio) e a coda.
ESQUERDA = """X:1
T:Brejeiro, mao esquerda
M:2/4
L:1/16
K:A
A,,2E,E,, C,2E,E,, | B,,2E,E,, D,2E,E,, | A,,2E,E,, C,2E,E,, | B,,2E,E,, D,2E,E,, |
A,,2E,E,, C,2E,E,, | B,,2E,E,, D,2E,E,, | A,,2E,E,, C,2E,E,, | B,,2E,E,, D,2E,E,, |
A,,2E,E,, C,2E,E,, | B,,2E,E,, D,2E,E,, | A,,2E,E,, C,2E,E,, | B,,2E,E,, E,,2E,,2 |
C,2^E,C, B,,2C,B,, | A,,C,2A,, F,,A,,2F,, | B,,2^D,B,, A,,2B,,A,, | G,,E,2G,, =D,E,2D, |
C,2E,C, C,,2C,C,, | D,,2D,D,, B,,,2B,,B,,, | E,,2E,E,, E,,,2E,,E,,, | [A,,,A,,]4 z4 |
A,,[E,A,C]2[E,A,C] E,,2[E,A,C]2 | B,,[E,G,D]2[E,G,D] E,,2[E,G,D]2 | A,,[E,A,C]2[E,A,C] E,,2[E,A,C]2 | B,,[E,G,D]2[E,G,D] E,,2[E,G,D]2 |
A,,[E,A,C]2[E,A,C] E,,2[E,A,C]2 | B,,[E,G,D]2[E,G,D] E,,2[E,G,D]2 | A,,[E,A,C]2[E,A,C] E,,2[E,A,C]2 | B,,[E,G,D]2[E,G,D] E,,2[E,G,D]2 |
C,[B,C^E]2[B,CE] C,2[B,CE]2 | F,[A,CF]2[A,CF] [A,CF]2[A,CF]2 | ^D,[A,B,^D]2[A,B,D] B,,2[A,B,D]2 | E,[G,=DE]2[G,DE] [G,DE]2[G,DE]2 |
C,[E,A,C]2[E,A,C] C,2[E,A,C]2 | D,[F,B,D]2[F,B,D] D,4 | B,,[D,E,G,]2[D,E,G,] E,,2[D,E,G,]2 | [A,,C,E,A,]4 z2[B,,,B,,]2 ||
[K:E] E,,[G,B,E]2[G,B,E] G,,2[G,B,E]2 | F,,[A,B,D]2[A,B,D] B,,2[A,B,D]2 | [E,,E,][G,B,]2[G,B,] [G,,G,]2[=G,,=G,]2 | [F,,F,][D,A,B,]2[D,A,B,] B,,2[D,A,B,]2 |
E,,[G,B,E]2[G,B,E] G,,2[G,B,E]2 | D,,[B,DG]2[B,DG] [B,DG]2[B,DG]2 | ^A,,2[CD^^F]2 D,,2[CDF]2 | G,,2[G,B,]2 F,,2[=A,B,D]2 |
E,,[G,B,E]2[G,B,E] G,,2[G,B,E]2 | F,,[A,B,D]2[A,B,D] B,,2[A,B,D]2 | [E,,E,][G,B,]2[G,B,] [G,,G,]2[=G,,=G,]2 | [F,,F,][D,A,B,]2[D,A,B,] B,,2[D,A,B,]2 |
E,[G,B,E]2[G,B,E] D,[G,^B,F]2[G,B,F] | C,[G,CE]2[G,CE] A,,[A,CF]2[A,CF] | B,,[G,B,E]2[G,B,E] B,,2[A,B,D]2 | [E,G,B,E]4 [E,,E,]4 ||
[K:A] [A,,C,E,A,]4 [A,,,A,,]4 |]
"""


def monta() -> Arranjo:
    f = Fonte("088-brejeiro")
    a = Arranjo(88, "brejeiro", "Brejeiro", "Brejeiro (The Mischievous One)", "brasil", tom=(9, False), formula=(2, 4), bpm=80, fonte=f,
                compositor="Ernesto Nazareth", ano="1893",
                curiosidade="Em 1904, Mário Pinheiro gravou Brejeiro com letra de Catulo da Paixão Cearense e outro nome: “O sertanejo "
                            "enamorado”.",
                curiosidade_en="In 1904, Mário Pinheiro recorded Brejeiro with words by Catulo da Paixão Cearense and a new title: “O "
                               "sertanejo enamorado”.")
    c = f.compasso
    tema, alto, trio, volta, volta_alta, coda = (BARRA * k for k in (4, 20, 36, 52 + 4, 52 + 20, 52 + 35))
    inicio_volta = BARRA * 52
    a.fim = coda + 2 * BARRA
    clarinete = a.faixa("MELODY", "clarinet", "Clarinete", pan=-0.05, reverb=0.18)
    flauta = a.faixa("COUNTER", "flute", "Flauta, oitava acima", nivel=1, pan=0.3, reverb=0.2)
    bombardino = a.faixa("COUNTER", "horn", "Bombardino", nivel=0, pan=-0.3, reverb=0.2)
    cavaco = a.faixa("HARMONY", "ukulele", "Cavaquinho", nivel=1, pan=0.35)
    violao = a.faixa("ARPEGGIO", "guitar", "Violão, mão esquerda do piano", nivel=5, pan=-0.2)
    tuba = a.faixa("BASS", "tuba", "Tuba", nivel=-2)
    ritmo = a.faixa("DRUMS", "kit-brazil", "Pandeiro, reco-reco e surdo", nivel=-4)

    # de, até, onde: a introdução é só acompanhamento, e a coda troca o compasso 36 pelo 53
    trechos = [(c(1), c(53), F(0)), (c(1), c(36), inicio_volta), (c(53), f.fim, coda)]
    primeira = a.melodia(c(5), c(37), tema)
    meio = a.melodia(c(37), c(53), trio)
    segunda = a.melodia(c(5), c(36), volta)
    a.melodia(c(53), f.fim, coda)
    a.fermata(F(3))
    canto = clarinete.sons
    harmonia = a.acordes(sorted(f.cifras_dos_trechos(trechos), key=lambda x: x[0]))

    escrita = [Som(n.inicio, n.duracao, n.altura) for n in notas(le_abc(ESQUERDA), 0, absoluto=True)]
    esquerda = [s for de, ate, em in trechos for s in move(corta(escrita, de, ate), em - de)]
    for s in esquerda:
        if s.altura >= 40 and s.inicio < coda + 1:
            violao.poe([s])
    # a tuba apoia a primeira nota de cada tempo; abaixo do Dó#1 ela sobe uma oitava
    apoios = [s for s in ataques(esquerda) if s.inicio % 1 == 0 and s.altura < 53 and s.inicio < coda + 1]
    tuba.poe([Som(s.inicio, F(1, 2), s.altura if s.altura >= 33 else s.altura + 12, s.forca) for s in apoios])

    maxixe = [(F(1, 4), F(1, 4), 2), (F(3, 4), F(1, 4), -2), (F(1), F(1, 4), 0), (F(3, 2), F(1, 4), 0)]
    for de, ate, chao in ((alto, trio, 62), (trio, inicio_volta, 59), (inicio_volta, volta, 60), (volta, volta_alta, 58), (volta_alta, coda, 62)):
        cavaco.poe(sem_choques(acordes("maxixe", harmonia, de, ate, (chao, chao + 14), canto, ritmo=maxixe), canto))

    # c. 39 e 47: o violão passa por Sol natural no fim do compasso, e o cavaquinho larga o Sol sustenido
    passa = [trio + k * BARRA + F(3, 2) for k in (2, 10)]
    cavaco.sons = [s for s in cavaco.sons if not (s.inicio in passa and s.altura % 12 == 8)]
    # flauta: no trio, a oitava escrita no piano, menos onde passaria do agudo dela; na volta, dobra o tema grave
    agudos = {trio + 5 * BARRA, inicio_volta - BARRA}
    for s in meio:
        flauta.poe([s], transpoe=0 if s.inicio // BARRA * BARRA in agudos else 12)
    flauta.poe(corta(segunda, volta, volta_alta - 1), transpoe=12, forca=-3)
    # bombardino: responde na metade da primeira parte, canta por baixo do trecho agudo e dobra o fim
    bombardino.poe(contracanto(harmonia, tema + 8 * BARRA, alto - BARRA, (50, 62), canto, F(1)), forca=-2)
    bombardino.poe(contracanto(harmonia, alto + 8 * BARRA, trio - F(1, 2), (52, 67), canto, F(1)))
    bombardino.poe(contracanto(harmonia, trio + 8 * BARRA, inicio_volta, (52, 66), canto, F(1)))
    bombardino.poe(corta(segunda, volta_alta, volta_alta + 8 * BARRA), transpoe=-12)
    bombardino.poe(contracanto(harmonia, volta_alta + 8 * BARRA, coda, (52, 67), canto, F(1)), forca=2)

    ritmo.poe(percussao("maxixe", F(0), tema, 0, {RECO}))
    ritmo.poe(percussao("maxixe", tema, alto, 8, {PANDEIRO, RECO}))
    ritmo.poe(percussao("maxixe", alto, trio - 1, 8, {PANDEIRO}, forca=-2))
    ritmo.poe(percussao("maxixe", trio, inicio_volta - 1, 8))
    ritmo.poe(percussao("maxixe", inicio_volta, volta, 4, {PANDEIRO, RECO}))
    ritmo.poe(percussao("maxixe", volta, volta_alta - 1, 8))
    ritmo.poe(percussao("maxixe", volta_alta, coda, 8, forca=3))

    # coda: dois acordes, o último preso
    fim = a.fim - coda - 1
    for t, dur, forca in ((coda, F(3, 4), 4), (coda + 1, fim, 6)):
        cavaco.poe([Som(t + F(k, 24), dur - F(k, 24), n, forca) for k, n in enumerate((61, 64, 69) if t == coda else (64, 69, 73))])
        flauta.poe([Som(t, dur, 73 if t == coda else 85, forca - 6)])
        bombardino.poe([Som(t, dur, 57 if t == coda else 61, forca - 4)])
        tuba.poe([Som(t, dur, 45 if t == coda else 33, forca)])
        ritmo.poe([Som(t, F(1, 4), PANDEIRO, 6), Som(t, F(1, 4), SURDO, 4)])
    violao.poe([Som(coda + 1 + F(k, 16), fim - F(k, 16), n, 0) for k, n in enumerate((45, 52, 57, 61))])

    for t, tipo, rotulo in ((F(0), "INTRO", "O violão ginga"), (tema, "A", "Tema, no grave do clarinete"), (alto, "A", "Com delicadeza, uma oitava acima"),
                            (trio, "B", "Trio em Mi maior"), (inicio_volta, "BRIDGE", "Da capo"), (volta, "A", "Tema, com flauta"),
                            (volta_alta, "A", "A banda inteira"), (coda, "OUTRO", "Para terminar")):
        a.secao(t, tipo, rotulo)
    a.tom(trio, 4, False)
    a.tom(inicio_volta, 9, False)
    a.excecao("tom", "a armadura é de Mi maior nas duas edições; a passagem por Sol# menor e Ré# com sétima confunde o detector", em=int(trio * 480))
    # os pontos da primeira parte são os da partitura: f nos compassos 13 e 15, ff no 17, p no 21, f no trio
    for t, extra in ((F(0), 0), (inicio_volta, 6)):
        x = lambda k: t + BARRA * (k - 1)
        a.dinamica((x(1), 62 + extra), (x(5), 70 + extra), (x(12), 74 + extra), (x(13), 84 + extra), (x(15), 74 + extra), (x(15), 84 + extra),
                   (x(17), 76 + extra), (x(17), 92), (x(19), 88), (x(21), 64 + extra), (x(28), 70 + extra), (x(29), 80 + extra), (x(33), 86 + extra), (x(35), 84 + extra))
    a.dinamica((trio - F(1, 2), 84), (trio + 8 * BARRA, 86), (trio + 8 * BARRA, 80), (inicio_volta - 2, 94), (inicio_volta, 90))
    a.dinamica((coda, 98), (a.fim, 98))
    for t in (tema, alto, volta, volta_alta):
        for k in range(4):
            a.frase(t + 8 * k, t + 8 * k + 8, 6)
    for k in range(4):
        a.frase(trio - F(1, 2) + 8 * k, trio + F(15, 2) + 8 * k, 6)
    a.respira(alto, 0.8, F(3, 2))
    a.andamento(alto, 78)
    a.respira(trio, 0.88)
    a.andamento(trio, 83)
    a.respira(inicio_volta, 0.8)
    a.andamento(inicio_volta, 81)
    a.respira(volta_alta, 0.85)
    a.andamento(volta_alta, 84)
    a.desliza(coda - 3, coda + 1, 58)
    return a
