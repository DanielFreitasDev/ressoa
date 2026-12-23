"""Danúbio Azul: a primeira valsa inteira, trechos das valsas 1, 2 e 3 e a volta da primeira para fechar.

Três arquivos da mesma pasta se completam: `a.ly` tem as valsas para piano, mas pula a segunda metade da primeira;
`b.abc` tem a melodia dela inteira, copiada da edição de 1901; `c-mutopia.mid` tem o acompanhamento que falta, em Dó.
O segundo tempo, que os vienenses adiantam um fio, vem mais forte que o terceiro; a grade não muda.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, corta, menos, monta_trechos, move, superior, toca
from levadas import BUMBO, CAIXA, PRATO, TRIANGULO

RE = 2  # de Dó (c-mutopia) para Ré
VALSA, VOLTA = 12, 264  # onde começa a primeira valsa, na ida e na volta
# (de, até, onde começa na música) em a.ly. O bloco da valsa 2 encosta no da 3, e a fonte os traz em sequência.
CANTOS = [(47, 70, 106), (47, 70, 130), (70, 94, 155), (70, 154, 179)]
BAIXOS = [(3, 9, 0), (3, 9, 6), (3, 6, 12), (3, 48, 15), (49, 70, 108), (67, 70, 129), (49, 70, 132), (67, 70, 153), (71, 95, 156), (71, 154, 180),
          (3, 6, 264), (3, 48, 267)]


def monta() -> Arranjo:
    f = Fonte("036-danubio-azul")
    tema, final = Fonte("036-danubio-azul", "b.abc"), Fonte("036-danubio-azul", "c-mutopia.mid")
    a = Arranjo(36, "danubio-azul", "Danúbio Azul", "The Blue Danube", "classicos", tom=(2, False), formula=(3, 4), bpm=156, fonte=f,
                compositor="Johann Strauss II", ano="1866",
                curiosidade="A valsa estreou em 1867 numa versão para coro masculino.",
                curiosidade_en="The waltz premiered in 1867 in a version for men's choir.")
    a.fim = F(366)
    a.faixa("MELODY", "violin", "Violinos", pan=-0.2, reverb=0.3)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinetes", nivel=2, pan=0.2, reverb=0.3)
    flauta = a.faixa("COUNTER", "flute", "Flautas", nivel=3, pan=-0.35, reverb=0.3)
    trompas = a.faixa("HARMONY", "horn", "Trompas", nivel=1, pan=0.35, reverb=0.35)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa", nivel=1, pan=-0.3, reverb=0.35)
    baixo = a.faixa("BASS", "pizzicato", "Violoncelos em pizzicato", nivel=2, pan=0.1, reverb=0.2)
    fundo = a.faixa("SUB", "double-bass", "Contrabaixos", nivel=-4, reverb=0.2)
    percussao = a.faixa("DRUMS", "kit-orchestra", "Bumbo, caixa e triângulo", nivel=-4, reverb=0.3)

    ida = a.melodia(0, 94, VALSA, fonte=tema)
    canto = [s for de, ate, em in CANTOS for s in a.melodia(de, ate, em)]
    a.melodia(47, 48, VOLTA - 1, fonte=tema)
    volta = a.melodia(0, 96, VOLTA, fonte=tema)
    a.melodia(97, 98, F(360), transpoe=RE, fonte=final)
    a.fermata(F(4))
    # os enfeites escritos na fonte: a apojatura que puxa cada resposta aguda e os mordentes da valsa 3
    respostas = [(5, [69]), (8, [69]), (17, [69]), (20, [69]), (29, [73]), (32, [73]), (41, [74]), (44, [74])]
    for em in (VALSA, VOLTA):
        for t, alturas in respostas:
            a.apojatura(em + F(t), alturas, F(1, 6))
    a.mordente(F(125 + 109), -2)
    a.mordente(F(137 + 109), -1)

    # a mão direita sem a nota de cima: as terças e sextas das respostas
    dentro = menos(f.le(F(0), F(154), 0), superior(f.le(F(0), F(154), 0)))
    metade = menos(final.le(F(49), F(70), 0), superior(final.le(F(49), F(70), 0)))
    for em, valsa in ((VALSA, ida), (VOLTA, volta)):
        graves = [s for s in valsa if s.altura <= 74 and s.inicio < em + 74]
        clarinete.poe(graves, transpoe=0 if em == VALSA else 12)  # na volta, o arpejo sobe em oitavas
        agudas = [s for s in valsa if s.altura >= 76 and s.inicio < em + 72]
        flauta.poe(agudas)
        flauta.poe([s for s in move(corta(dentro, F(0), F(48)), F(em)) + move(metade, F(em + 48), RE) if s.altura >= 72 and s not in agudas], forca=-6)
    # segundas partes: clarinetes na voz de baixo; na repetição entram as flautas
    clarinete.poe([s for de, ate, em in CANTOS for s in move(corta(dentro, F(de), F(ate)), F(em - de))])
    flauta.poe([s for s in canto if 130 <= s.inicio < 153 or 179 <= s.inicio < 203], forca=-2)
    flauta.poe([s for s in canto if 227 <= s.inicio < 262 and s.altura + 12 >= 74], transpoe=12, forca=-6)
    # na volta, a frase larga do fim ganha a oitava e a sexta de baixo
    clarinete.poe([s for s in volta if s.inicio >= VOLTA + 74], transpoe=-12)
    flauta.poe([s for s in volta if s.inicio >= VOLTA + 74 and s.altura < 90])
    flauta.poe([Som(F(360), F(4), 86)])
    clarinete.poe([Som(F(360), F(4), 66)])

    # acompanhamento de valsa: baixo no primeiro tempo, acorde nos outros dois
    esquerda = monta_trechos(f, BAIXOS, 1) + [s for em in (VALSA, VOLTA) for s in move(final.le(F(49), F(97), 1), F(em + 48), RE)]
    esquerda = [s for s in esquerda if not 106 <= s.inicio < 108]
    solto = {t for t in {s.inicio for s in esquerda} if sum(s.inicio == t for s in esquerda) == 1}
    cheio = [s for s in esquerda if s.inicio not in solto]
    graves = [s for s in esquerda if s.inicio in solto]
    for t in sorted({s.inicio for s in cheio if s.inicio % 3 == 0 and s.duracao >= 2}):  # acorde de compasso inteiro também tem baixo
        graves.append(min((s for s in cheio if s.inicio == t), key=lambda s: s.altura))
    baixo.poe(graves)
    fundo.poe([Som(s.inicio, max(s.duracao, F(3, 2)) if s.inicio % 3 == 0 else s.duracao, s.altura) for s in graves], transpoe=-12)
    acento = {1: 2, 2: -4}
    trompas.poe([Som(s.inicio, s.duracao * F(3, 5) if s.duracao <= 1 else s.duracao, s.altura, acento.get(int(s.inicio % 3), 0)) for s in cheio])
    baixo.poe([Som(F(360), F(4), 38)])
    fundo.poe([Som(F(360), F(4), 38)])
    trompas.poe([Som(F(360), F(4), n) for n in (57, 62, 66)])

    # harpa: arpejos na valsa em Si bemol e na volta do tema
    harmonia = a.acordes(acordes_das_notas(esquerda + ida + canto + volta, F(0), F(360), F(3)) + [(F(360), acordes_das_notas([Som(F(0), F(1), n) for n in (38, 62, 66, 69)], F(0), F(1), F(1))[0][1])])
    for k in [*range(68, 76), *range(88, 112)]:
        t = F(3 * k)
        classes = [x for q, x in harmonia if q <= t][-1].classes
        notas = [n for n in range(50, 92) if n % 12 in classes][:6]
        harpa.poe([Som(t + F(i, 2), F(3) - F(i, 2), n, 2 if i == 0 else -2) for i, n in enumerate(notas)])
    harpa.poe([Som(F(360) + F(i, 6), F(4) - F(i, 6), n) for i, n in enumerate((50, 57, 62, 66, 69, 74, 78, 81, 86))])

    # percussão: quase nada na primeira valsa, triângulo na segunda, conjunto inteiro na volta
    for k in range(36, 52):
        percussao.poe([Som(F(3 * k + 1), F(1, 2), CAIXA, -14), Som(F(3 * k + 2), F(1, 2), CAIXA, -18)] + ([Som(F(3 * k), F(1), BUMBO, -8)] if k >= 44 else []))
    for k in range(60, 68):
        percussao.poe([Som(F(3 * k), F(2), TRIANGULO, -4), Som(F(3 * k), F(1), BUMBO, -8)])
    for k in range(88, 119):
        percussao.poe([Som(F(3 * k), F(1), BUMBO, -2), Som(F(3 * k + 1), F(1, 2), CAIXA, -10), Som(F(3 * k + 2), F(1, 2), CAIXA, -14)])
    percussao.poe([Som(F(t), F(3), PRATO, x) for t, x in ((VOLTA, -8), (VOLTA + 51, -6), (VOLTA + 81, 2), (360, 4))] + [Som(F(360), F(2), BUMBO, 6)])
    percussao.poe([Som(F(357) + F(i, 4), F(1, 4), CAIXA, -22 + 2 * i) for i in range(12)])

    for t, tonica in [(108, 9), (156, 2), (204, 10), (228, 7), (264, 2)]:
        a.tom(F(t), tonica, False)
    a.excecao("tom", "a valsa 2 está em Ré, com dois sustenidos na fonte, mas metade dela fica sobre o Lá com sétima", em=156 * 480)
    for t, tipo, rotulo in [(0, "INTRO", "Um, dois, três"), (12, "A", "O Danúbio"), (108, "B", "Passinhos curtos"), (156, "C", "O salto"),
                            (180, "C", "O salto, com flautas"), (204, "BRIDGE", "Remanso em Si bemol"), (228, "B", "Valsa em Sol"),
                            (264, "A", "O Danúbio volta"), (336, "OUTRO", "Última volta no salão")]:
        a.secao(F(t), tipo, rotulo)
    a.dinamica((0, 50), (12, 62), (60, 66), (84, 74), (93, 92), (102, 80), (106, 66), (117, 68), (117, 82), (130, 80), (130, 74), (141, 78), (141, 92),
               (153, 88), (155, 70), (179, 72), (179, 86), (203, 88), (204, 74), (222, 66), (227, 64), (250, 78), (262, 74), (263, 86), (312, 92),
               (336, 96), (345, 112), (354, 108), (a.fim, 114))
    for x, y in [(12, 24), (24, 36), (36, 48), (48, 60), (60, 72), (72, 84), (84, 96), (96, 106), (106, 118), (130, 142), (155, 167), (167, 179), (179, 191),
                 (191, 203), (203, 215), (215, 227), (227, 239), (239, 251), (251, 263), (263, 275), (275, 287), (287, 299), (299, 311), (311, 323), (323, 336)]:
        a.frase(F(x), F(y), 6)
    # a valsa vienense hesita na saída e só depois gira
    a.desliza(F(12), F(36), 174)
    for t, fator in [(12, 0.9), (108, 0.88), (156, 0.86), (204, 0.9), (228, 0.86), (264, 0.62)]:
        a.respira(F(t), fator, F(2))
    a.andamento(F(204), 166)
    a.andamento(F(228), 172)
    a.andamento(F(264), 160)
    a.desliza(F(264), F(288), 180)
    a.desliza(F(342), F(346), 158)
    a.andamento(F(348), 176)
    a.desliza(F(351), F(360), 120)
    return a
