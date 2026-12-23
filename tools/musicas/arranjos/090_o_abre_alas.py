"""Ó Abre Alas, para banda de coreto com clarinete, sax, trombone, tuba, surdo e caixa. O cordão chega, passa e sobe o tom.

Melodia e cifra vêm da edição de Felipe Monteiro (c.abc). A chamada da introdução é a da partitura do Acervo Digital Chiquinha
Gonzaga (ref-acervo-canto-piano-cifra.pdf), escrita em Fá menor. A compositora também a orquestrou para trompetes, trombone e
clarinete, segundo o mesmo Acervo.
"""

from fractions import Fraction as F

from abc_leitor import le_abc
from arranjo import Arranjo, Fonte, Som, cifra, move, toca
from levadas import AGOGO_AGUDO, AGOGO_GRAVE, CAIXA, PRATO, SURDO, SURDO_MUDO, acordes, baixo, camada, contracanto, dedilhado, percussao, segunda_voz
from partitura import notas

BARRA = F(2)
CABECA = "X:1\nT:O abre alas\nM:4/4\nL:1/16\nK:Fm\n"
CHAMADA = "z2[CF]A, [CF]2[A,CF]2 z2[=E,B,C]2 z2[B,C=E]2 |"
CHAMADA_BAIXO = "F,,4 C,4 G,,4 C,4 |"
DE_FA_PARA_LA, SOBE = 4, 3
MENOR, HARMONICA = [9, 11, 0, 2, 4, 5, 7], [9, 11, 0, 2, 4, 5, 8]


def le(texto: str) -> list[Som]:
    return [Som(n.inicio, n.duracao, n.altura) for n in notas(le_abc(CABECA + texto), 0, absoluto=True)]


def monta() -> Arranjo:
    f = Fonte("090-o-abre-alas")
    a = Arranjo(90, "o-abre-alas", "Ó Abre Alas", "Ó Abre Alas (Make Way)", "brasil", tom=(9, True), formula=(2, 4), bpm=120, fonte=f,
                compositor="Chiquinha Gonzaga", ano="1899",
                curiosidade="Feita para o cordão Rosa de Ouro, é considerada a primeira marcha de carnaval da história.",
                curiosidade_en="Written for a carnival group called Rosa de Ouro, it is considered the first carnival march in history.")
    em = lambda k: BARRA * k
    c = f.compasso
    V1, V2, PONTE_1, V3, PONTE_2, V4, FIM = em(4), em(20), em(36), em(40), em(56), em(60), em(76)
    a.fim = em(81)
    a.faixa("MELODY", "trumpet", "Trompete", reverb=0.2)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinete", nivel=-1, pan=-0.35, reverb=0.2)
    sax = a.faixa("COUNTER", "saxophone", "Saxofone", nivel=0, pan=0.3, reverb=0.2)
    trombone = a.faixa("COUNTER", "trombone", "Trombone", nivel=0, pan=0.15, reverb=0.2)
    trompas = a.faixa("HARMONY", "horn", "Trompas", nivel=1, pan=-0.15, reverb=0.2)
    cavaquinho = a.faixa("HARMONY", "ukulele", "Cavaquinho", nivel=1, pan=-0.3)
    tuba = a.faixa("BASS", "tuba", "Tuba", nivel=0)
    bateria = a.faixa("DRUMS", "kit-brazil", "Surdo, caixa, prato e agogô", nivel=-4)

    # (de, até, onde, quanto sobe): três voltas em Lá menor, a quarta em Dó menor com o último verso repetido
    trechos = [(c(1), c(17), V1, 0), (c(17), f.fim, V2, 0), (c(1), c(17), V3, 0), (c(17), f.fim, V4, SOBE), (c(29), f.fim, FIM, SOBE)]
    _, v2, v3, v4, cauda = [a.melodia(de, ate, onde, transpoe=sobe) for de, ate, onde, sobe in trechos]
    a.fermata(F(4))
    canto = next(x for x in a.faixas if x.papel == "MELODY").sons

    troca = {}
    for de, ate, onde, sobe in trechos:
        troca[onde] = cifra("Am").transpoe(sobe)  # o compasso da anacruse, sem cifra na edição
        for t, acorde in f.cifras(de, ate):
            if t >= BARRA:
                troca[onde + t] = acorde.transpoe(sobe)
        for barra in (14, 30):  # Mi, Si, Mi: a dominante já está aqui no Acervo (Dó com sétima em Fá menor) e em Rescala; c.abc a atrasa
            if de <= c(barra) < ate:
                troca[onde + c(barra) - de] = cifra("E7").transpoe(sobe)
    pontes = [(F(0), 0), (PONTE_1, 0), (PONTE_2, SOBE)]
    for t, sobe in pontes:
        for k in range(2):
            troca[t + 4 * k], troca[t + 4 * k + 2] = cifra("Am").transpoe(sobe), cifra("E7").transpoe(sobe)
    harmonia = a.acordes(sorted(troca.items(), key=lambda x: x[0]))

    # a chamada: percussão e tuba, depois os metais respondem
    chamada, grave = le(CHAMADA), le(CHAMADA_BAIXO)
    for t, sobe in pontes:
        for k in range(2):
            tuba.poe(toca(grave, 0.8), t + 4 * k, DE_FA_PARA_LA + sobe - (12 if sobe else 0), 2)
            if t or k:
                trompas.poe(toca(chamada, 0.8), t + 4 * k, DE_FA_PARA_LA + sobe, 4)
            if t == PONTE_2 or (t and k):
                sax.poe(toca(chamada, 0.8), t + 4 * k, DE_FA_PARA_LA + sobe, 2)

    for de, ate in ((V1, PONTE_1), (V3 + em(8), PONTE_2), (V4, em(80))):
        tuba.poe(baixo("marcha", harmonia, de, ate, (31, 50)))
    batida = [(F(1, 2), F(1, 4), 0), (F(3, 4), F(1, 4), -8), (F(3, 2), F(1, 4), -2)]
    cavaquinho.poe(acordes("marcha", harmonia, V1, PONTE_1, (62, 74), canto, 3, batida))
    cavaquinho.poe(acordes("marcha", harmonia, V3, PONTE_2, (62, 74), canto, 3, batida))
    cavaquinho.poe(acordes("marcha", harmonia, V4, em(80), (62, 76), canto, 3, batida), forca=2)
    # na anacruse das voltas em Lá menor o trompete já canta Si: o cavaquinho deixa o Dó de fora
    cavaquinho.sons = [s for s in cavaquinho.sons if not (s.inicio in [v + F(3, 2) for v in (V1, V2, V3)] and s.altura == 72)]
    trompas.poe(acordes("marcha", harmonia, V2, PONTE_1, (52, 66), canto))
    trompas.poe(acordes("marcha", harmonia, V4, em(80), (53, 67), canto), forca=3)

    def tercas(sons: list[Som], sobe: int) -> list[Som]:
        """Terças abaixo do canto; sobre a dominante a escala usa a sensível."""
        sobre = lambda s: [x for t, x in harmonia if t <= s.inicio][-1].classes[0] % 12 == (4 + sobe) % 12
        return [v for s in sons for v in segunda_voz([s], harmonia, [(n + sobe) % 12 for n in (HARMONICA if sobre(s) else MENOR)])]

    sax.poe(tercas(v2, 0))
    sax.poe(tercas(v4 + cauda, SOBE), forca=2)
    trombone.poe(contracanto(harmonia, V1 + em(8), V2, (48, 62), canto, F(2)))
    trombone.poe(contracanto(harmonia, V3, PONTE_2, (45, 60), canto, F(2)), forca=2)

    def passeio(de: F, ate: F, forca: int) -> None:
        """O desenho da mão esquerda da partitura do Acervo: raiz, terça e quinta em semicolcheias, raiz em cima."""
        for k in range(int((ate - de) / BARRA)):
            t = de + em(k)
            acorde = [x for q, x in harmonia if q <= t][-1]
            grave = 45 + (acorde.classes[0] - 9) % 12
            grave -= 12 if grave > 52 else 0
            tres, cinco = (grave + (n - grave) % 12 for n in acorde.classes[1:3])
            if k % 4 == 3:  # a melodia para: o trombone sobe em colcheias
                trombone.poe([Som(t + F(j, 2), F(1, 2), n, forca + 4) for j, n in enumerate((grave, tres, cinco, grave + 12))])
            else:
                trombone.poe([Som(t + q, F(d), n, forca) for q, d, n in ((F(0), F(3, 8), grave), (F(1, 2), F(1, 4), tres), (F(3, 4), F(1, 4), cinco),
                                                                      (F(1), F(1, 2), grave + 12), (F(3, 2), F(3, 8), cinco))])

    passeio(V2, PONTE_1, 0)
    passeio(V4, em(79), 2)
    enfeite = [(F(1, 2), F(1, 4), 0, -2), (F(3, 4), F(1, 4), 1, -6), (F(1), F(1, 4), 2, 0), (F(5, 4), F(1, 4), 3, -6), (F(3, 2), F(1, 2), 1, -2)]
    clarinete.poe(dedilhado("marcha", harmonia, V2, PONTE_1 - BARRA, (64, 84), None, enfeite))
    clarinete.poe(move(v3, F(0), 12), forca=-4)
    clarinete.poe(move(v4 + cauda, F(0), 12), forca=-3)

    # surdo e caixa abrem o caminho; na terceira volta ficam quase sozinhos
    zabumba = {SURDO, SURDO_MUDO, CAIXA}
    marca = [(F(0), SURDO_MUDO, -2), (F(1), SURDO, 6)]
    caixa = [(F(1, 2), -4), (F(3, 4), -10), (F(1), -8), (F(3, 2), 0), (F(7, 4), -8)]
    rufo = [(F(k, 4), -10 + 2 * k) for k in range(8)]
    for k in range(80):
        t = em(k)
        soma = -4 if V1 <= t < V2 else 4 if t >= V4 else 0
        bateria.poe([Som(t + q, F(1, 2), n, v + soma) for q, n, v in marca])
        vira = k % 8 == 3 and k > 3 or t in (V1 - BARRA, V3 - BARRA, V4 - BARRA)
        if t >= em(2):
            bateria.poe([Som(t + q, F(1, 8), CAIXA, v + soma) for q, v in (rufo if vira else caixa)])
        if V3 <= t < PONTE_2 or t >= V4:
            bateria.poe([Som(t + q, F(1, 4), n, -9) for q, n in ((F(0), AGOGO_GRAVE), (F(1, 2), AGOGO_AGUDO), (F(1), AGOGO_AGUDO), (F(3, 2), AGOGO_GRAVE))])
    bateria.poe([Som(t, F(1), PRATO, -2) for t in (V2, PONTE_1, PONTE_2, V4, V4 + em(8), FIM)])

    # último acorde: Dó menor em toda a banda
    ultimo = em(79)
    for faixa in a.faixas[1:]:
        faixa.sons = [s for s in faixa.sons if s.inicio < ultimo]
        faixa.sons = [Som(s.inicio, min(s.duracao, ultimo - s.inicio), s.altura, s.forca) for s in faixa.sons]
    dura = a.fim - ultimo
    for faixa, alturas in ((clarinete, (84,)), (sax, (67,)), (trombone, (55,)), (trompas, (60, 63)), (tuba, (36,))):
        faixa.poe([Som(ultimo, dura, n, 2) for n in alturas])
    cavaquinho.poe([Som(ultimo + F(k, 16), dura - F(k, 16), n) for k, n in enumerate((60, 63, 67))])
    bateria.poe([Som(ultimo, F(1, 2), n, 8) for n in (SURDO, CAIXA, PRATO)])

    for t, tipo, rotulo in ((F(0), "INTRO", "O cordão vem chegando"), (V1, "A", "Trompete e cavaquinho"), (V2, "A", "Entra a banda"),
                            (PONTE_1, "BRIDGE", "Chamada"), (V3, "A", "Clarinete e agogô"), (PONTE_2, "BRIDGE", "Chamada, um tom e meio acima"),
                            (V4, "DROP", "O bloco inteiro"), (FIM, "OUTRO", "Último verso")):
        a.secao(t, tipo, rotulo)
    a.tom(PONTE_2, 0, True)
    a.dinamica((0, 62), (V1 - 1, 80), (V1, 78), (V1 + em(8), 82), (V2 - 1, 84), (V2, 87), (PONTE_1 - 1, 92), (PONTE_1, 88), (V3 - 1, 80), (V3, 72),
               (V3 + em(8), 76), (PONTE_2, 82), (V4 - 1, 98), (V4, 96), (V4 + em(8), 98), (FIM, 100), (a.fim, 104))
    for inicio in (V1, V2, V3, V4):
        for k in range(4):
            a.frase(inicio + em(4 * k), inicio + em(4 * k + 4), 6)
    a.andamento(V2, 122)
    a.andamento(V3, 120)
    a.andamento(V4, 126)
    a.desliza(em(77), ultimo, 92)
    return a
