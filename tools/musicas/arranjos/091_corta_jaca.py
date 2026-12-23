"""Gaúcho (O Corta-jaca), para violão com a pequena orquestra de Chiquinha. Forma inteira, com o ritornelo e o da capo.

O violão lembra a noite de 1914 no Palácio do Catete; oboé, viola, trompas, fagote e tímpanos são os instrumentos que a
própria compositora usou, segundo o Acervo Digital. Melodia, cifra, baixo e acordes vêm da edição para piano do Acervo
(ref-acervo-piano-cifra.pdf). O violão canta uma oitava abaixo do piano; o oboé devolve a altura original.
"""

from fractions import Fraction as F

from abc_leitor import le_abc
from arranjo import Arranjo, Fonte, Som, corta, move, toca
from levadas import AGOGO_AGUDO, AGOGO_GRAVE, PANDEIRO, RECO, SURDO, SURDO_MUDO, camada, contracanto, percussao
from partitura import notas

BARRA = F(2)
CABECA = "X:1\nT:Gaucho\nM:2/4\nL:1/16\nK:F\n"
BATUQUE = "D,,3A,, F,3A,, | E,,3A,, E,3A,, |"
# compassos 1 a 44: o baixo sozinho e os acordes das duas mãos
BAIXO = f"""{BATUQUE} {BATUQUE}
D,,2z2 z4 | E,2z2 z4 | D,2z2 z4 | E,2z2 z4 | {BATUQUE} {BATUQUE}
D,,2z2 z4 | G,,2z2 z4 | A,,2z2 z4 | D,2z2 z4 | D,,2z2 z4 | G,,2z2 z4 | A,,2z2 z4 | D,,3A,, F,3A,, |
E,,3A,, E,3A,, | {BATUQUE} D,,4 D,4 |
E,2z2 C,2z2 | E,2z2 C,2z2 | F,2z2 C,2z2 | F,2z2 C,2z2 | E,2z2 C,2z2 | E,2z2 C,2z2 | C,2z2 F,2z2 | F,2z2 C,2z2 |
E,2z2 C,2z2 | E,2z2 C,2z2 | F,2z2 C,2z2 | F,2z2 C,2z2 | D,2z2 F,2z2 | D,2z2 z4 | A,,2z2 E,2z2 | A,,2A,,2 B,,2=B,,2 |
D,2z2 G,2z2 | C,2z2 E,2z2 | F,2z2 C,2z2 | F,4 A,,4 |]"""
RE, LA = "z[A,DF][A,DF][A,DF] z2[A,DF]2 |", "z[A,^CG][A,CG][A,CG] z2[A,CG]2 |"


def bate(acorde: str, dança: bool = False) -> str:
    """As duas batidas da mão esquerda: a do canto e a do coro."""
    return f"z2{acorde}{acorde} z2{acorde}{acorde} |" if dança else f"z{acorde}2{acorde} {acorde}2{acorde}2 |"


def bate_curto(acorde: str) -> str:
    return f"z{acorde}2{acorde} z2{acorde}2 |"


DO, FA = "[B,CE]", "[A,CF]"
CANTO = "".join(map(bate, ("[^F,C^F]", "[G,B,D]", "[G,A,^C]", "[F,A,D]")))
CORO = f"{bate(DO, True)} {bate_curto(DO)} {bate(FA, True)} {bate_curto(FA)}"
ACORDES = f"""{RE} {LA} {RE} {LA} {"".join(map(bate, ("[F,A,D]", "[G,A,^C]", "[F,A,D]", "[G,A,^C]")))} {RE} {LA} {RE} {LA}
{CANTO} {"".join(map(bate, ("[^F,C^F]", "[G,B,D]", "[G,A,^C]")))} {RE} {LA} {RE} {LA} [DFA]4 [F,A,D]4 |
{CORO} {bate(DO, True)} {bate(DO, True)} {bate(FA, True)} {bate_curto(FA)} {CORO}
{bate("[A,DF]", True)} {bate("[A,DF]")} {bate("[G,A,^CE]", True)} z2A,2 B,2=B,2 |
{bate("[B,DG]", True)} {bate(DO, True)} {bate(FA, True)} [F,A,CF]4 [^C,E,A,]4 |]"""
# a voz de baixo da mão direita no coro (compassos 25 a 44)
TERCAS_CORO = "z4 b4 | ze2_e d2B2 | A4 a4 | z8 |"
TERCAS = f"""{TERCAS_CORO} z4 e4 | z4 e4 | z8 | z8 | {TERCAS_CORO}
z4 A4 | z8 | A4- A2z2 | A8 | z4 d4 | z4 e4 | A8 | A2z2 [^cg]4 |]"""


def le(texto: str) -> list[Som]:
    return [Som(n.inicio, n.duracao, n.altura) for n in notas(le_abc(CABECA + texto), 0, absoluto=True)]


def monta() -> Arranjo:
    f = Fonte("091-corta-jaca")
    a = Arranjo(91, "corta-jaca", "Gaúcho (O Corta-jaca)", "Gaúcho (The Corta-jaca)", "brasil", tom=(2, True), formula=(2, 4), bpm=77, fonte=f,
                compositor="Chiquinha Gonzaga", ano="1895",
                curiosidade="Em 1914, a primeira-dama Nair de Teffé tocou o Corta-jaca ao violão no Palácio do Catete. Rui Barbosa "
                            "protestou no Senado.",
                curiosidade_en="In 1914, first lady Nair de Teffé played it on the guitar at Brazil's presidential palace. A senator, "
                               "Rui Barbosa, protested in the Senate.")
    c = f.compasso
    em = lambda k: BARRA * k
    # (de, até, onde): 1-24, coro com casa 1, coro com casa 2, da capo
    trechos = [(c(1), c(41), F(0)), (c(25), c(37), em(40)), (c(41), c(45), em(52)), (c(1), c(25), em(56))]
    CORO_1, CORO_2, VOLTA, CANTO_2, FIM = em(24), em(40), em(56), em(68), em(79)
    a.fim = em(81)
    a.faixa("MELODY", "guitar", "Violão solo", gainDb=1.5, reverb=0.18)
    oboe = a.faixa("COUNTER", "oboe", "Oboé", nivel=0, pan=0.25, reverb=0.25)
    viola = a.faixa("COUNTER", "viola", "Viola", nivel=-3, pan=-0.35, reverb=0.25)
    violao = a.faixa("HARMONY", "guitar", "Violão de acompanhamento", nivel=1, pan=-0.3, reverb=0.15)
    trompas = a.faixa("PAD", "horn", "Trompas", nivel=2, pan=0.35, reverb=0.3)
    fagote = a.faixa("BASS", "bassoon", "Fagote", nivel=-1, pan=0.1, reverb=0.2)
    timpanos = a.faixa("SUB", "timpani", "Tímpanos", nivel=-3, reverb=0.3)
    ritmo = a.faixa("DRUMS", "kit-brazil", "Reco-reco, pandeiro, surdo e agogô", nivel=-5)

    # o batuque fica na altura do piano; o canto e o coro descem uma oitava para caber no violão
    batuques = [(1, 5), (9, 13)]
    for t in (F(0), VOLTA):
        for de, ate in batuques:
            a.melodia(c(de), c(ate), t + c(de))
        a.melodia(c(5), c(9), t + c(5), transpoe=-12)
        a.melodia(c(13), c(20) + F(1, 4), t + c(13), transpoe=-12)
        a.melodia(c(20) + F(1, 4), c(24), t + c(20) + F(1, 4))
    a.melodia(c(24), c(25), c(24), transpoe=-12)
    a.melodia(c(24), c(25), FIM, transpoe=-12)
    coro_1 = a.melodia(c(25), c(41), CORO_1, transpoe=-12)
    coro_2 = a.melodia(c(25), c(37), CORO_2, transpoe=-12) + a.melodia(c(41), c(45), em(52), transpoe=-12)
    a.fermata(F(3))
    solo = next(x for x in a.faixas if x.papel == "MELODY").sons
    harmonia = a.acordes(sorted(f.cifras_dos_trechos(trechos), key=lambda x: x[0]))

    baixo, acordes, tercas = le(BAIXO), le(ACORDES), le(TERCAS)
    for de, ate, onde in trechos:
        fagote.poe(toca(corta(baixo, de, ate), 0.85), onde - de)
        violao.poe(toca(corta(acordes, de, ate), 0.9), onde - de)

    # na entrada do canto grave o acompanhamento deixa o Fá sustenido agudo, que soaria por cima da melodia no mesmo timbre
    violao.sons = [s for s in violao.sons if not (c(13) <= s.inicio < c(14) and s.altura == 66)]
    canta = lambda de, ate: [s for s in solo if de <= s.inicio < ate]
    sobe = lambda sons: [Som(s.inicio, s.duracao, s.altura + (12 if s.altura + 12 <= 88 else 0), s.forca) for s in sons]
    # oboé: segunda frase do canto, o coro inteiro e a volta
    oboe.poe(sobe(canta(c(17), c(20) + F(1, 4))), forca=-2)
    # a nota que não cabe uma oitava acima fica só com o violão: descer sozinha furava a frase
    oboe.poe(sobe([s for s in coro_1 + coro_2 if s.altura + 12 <= 88]))
    oboe.poe(sobe(canta(VOLTA + c(13), VOLTA + c(20) + F(1, 4))))
    # viola: por baixo do canto; no ritornelo e na casa 2, a segunda voz da mão direita
    viola.poe(contracanto(harmonia, c(13), c(20), (55, 67), solo, F(2)))
    viola.poe(corta(tercas, F(0), 12 * BARRA), CORO_2, transpoe=0)
    viola.poe(corta(tercas, 16 * BARRA, 20 * BARRA), em(36))
    viola.poe(contracanto(harmonia, VOLTA + c(5), VOLTA + c(9), (60, 74), solo, F(1)))
    viola.poe(contracanto(harmonia, VOLTA + c(13), VOLTA + c(20), (55, 67), solo, F(1)), forca=2)
    # trompas: acordes presos no coro que se repete e no canto da volta
    trompas.poe(camada(harmonia, CORO_1 + 8 * BARRA, CORO_1 + 15 * BARRA, (50, 65)))
    trompas.poe(camada(harmonia, CORO_2, VOLTA - 1, (50, 65)), forca=2)
    trompas.poe(camada(harmonia, VOLTA + c(13), VOLTA + c(20), (50, 65)), forca=2)
    # tímpanos: só o batuque da volta e a escada que liga os dois coros
    timpanos.poe(corta(baixo, c(40), c(41)))
    timpanos.poe([Som(em(52) + k * BARRA, F(1), n, -4) for k, n in enumerate((38, 48, 41))])
    for de, ate in batuques + [(20, 24)]:
        timpanos.poe([Som(s.inicio, F(1), s.altura) for s in corta(baixo, c(de), c(ate)) if s.inicio % 1 == F(3, 4) or s.inicio % 2 == 0], VOLTA)

    ritmo.poe(percussao("maxixe", F(0), c(5), 0, {RECO, SURDO_MUDO}))
    ritmo.poe(percussao("maxixe", c(5), c(24), 0, {PANDEIRO}, forca=-3))
    for de, ate in ((9, 13), (20, 24)):
        ritmo.poe(percussao("maxixe", c(de), c(ate), 0, {RECO, SURDO_MUDO}))
    ritmo.poe(percussao("maxixe", CORO_1, CORO_2 - BARRA, 8))
    ritmo.poe(percussao("maxixe", CORO_2, VOLTA - BARRA, 8, forca=2))
    ritmo.poe(percussao("maxixe", VOLTA, FIM, 4, forca=3))
    agogo = [(0, AGOGO_AGUDO), (F(1, 2), AGOGO_AGUDO), (F(3, 4), AGOGO_GRAVE), (F(5, 4), AGOGO_AGUDO), (F(3, 2), AGOGO_GRAVE)]
    for de, ate in batuques + [(20, 24)]:
        ritmo.poe([Som(VOLTA + BARRA * k + q, F(1, 4), n, -8) for k in range(de - 1, ate - 1) for q, n in agogo])
    ritmo.poe([Som(c(40) + F(k, 2), F(1, 4), n, 4) for k, n in enumerate((SURDO_MUDO, SURDO_MUDO, SURDO_MUDO, SURDO))])

    # compasso final: Ré menor embaixo, depois em cima
    resto = a.fim - FIM - 1
    violao.sons = [s for s in violao.sons if s.inicio < FIM + 1]
    fagote.sons = [s for s in fagote.sons if s.inicio < FIM + 1]
    violao.poe([Som(FIM + 1 + F(k, 16), resto - F(k, 16), n, 2) for k, n in enumerate((50, 57, 62, 65))])
    fagote.poe([Som(FIM + 1, resto, 38, 2)])
    timpanos.poe([Som(FIM, F(1), 38, 2), Som(FIM + 1, resto, 38, 6)])
    oboe.poe([Som(FIM, F(1), 74, -4), Som(FIM + 1, resto, 81, -4)])
    viola.poe([Som(FIM, F(1), 65), Som(FIM + 1, resto, 77, -2)])
    trompas.poe([Som(FIM + 1, resto, n) for n in (50, 57, 62)])
    ritmo.poe([Som(FIM + k, F(1, 4), n, 6) for k in (0, 1) for n in (PANDEIRO, SURDO)])

    for t, tipo, rotulo in ((F(0), "INTRO", "Batuque"), (c(5), "A", "Canto"), (CORO_1, "B", "Coro e dança, em Fá maior"),
                            (CORO_2, "B", "Coro, com a orquestra"), (VOLTA, "A", "Volta o batuque"), (CANTO_2, "A", "Último canto"), (FIM, "OUTRO", "Fim")):
        a.secao(t, tipo, rotulo)
    a.tom(CORO_1, 5, False)
    a.tom(VOLTA, 2, True)
    a.dinamica((0, 66), (c(5), 70), (c(5), 78), (c(9), 80), (c(9), 66), (c(13), 72), (c(13), 80), (c(17), 84), (c(20), 80), (c(20), 68), (c(24), 82),
               (CORO_1, 78), (CORO_1 + 8 * BARRA, 80), (em(38), 86), (em(40) - 1, 92), (CORO_2, 86), (em(52), 90), (em(55), 84), (VOLTA - 1, 94),
               (VOLTA, 82), (VOLTA + c(5), 86), (VOLTA + c(9), 88), (VOLTA + c(9), 78), (CANTO_2, 88), (VOLTA + c(17), 96), (VOLTA + c(20), 94),
               (VOLTA + c(20), 80), (FIM, 96), (a.fim, 100))
    for t in (c(5), c(13), c(17), VOLTA + c(5), VOLTA + c(13), VOLTA + c(17)):
        a.frase(t, t + 4 * BARRA, 7)
    for t in (CORO_1, CORO_2):
        for k in range(4):
            a.frase(t + 8 * k, t + 8 * k + 8, 6)
    a.respira(CORO_1, 0.85)
    a.andamento(CORO_1, 80)
    a.respira(CORO_2, 0.9)
    a.andamento(CORO_2, 81)
    a.respira(VOLTA, 0.8)
    a.andamento(VOLTA, 80)
    a.desliza(FIM - 2, FIM + 1, 56)
    return a
