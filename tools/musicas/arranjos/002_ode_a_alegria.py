"""Ode à Alegria, para orquestra e coro. O tema cresce como na Nona: começa só nos graves e termina com todos.

As quatro vozes vêm do hino da fonte, levado de Sol para o Ré maior da sinfonia. A última frase usa a harmonia da segunda,
que tem a mesma melodia; o hino troca ali para acordes que não são de Beethoven. A antecipação da volta do tema (c. 12-13),
que o hino alisa, vem da segunda fonte.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, corta, inferior, menos, move, superior, toca
from levadas import dedilhado

VOLTA = 64
OITAVA = 12
RE = -5  # de Sol para Ré, com o tema a partir do Fá# do meio do piano


def monta() -> Arranjo:
    f = Fonte("002-ode-a-alegria")
    b = Fonte("002-ode-a-alegria", "b.ly")
    a = Arranjo(2, "ode-a-alegria", "Ode à Alegria", "Ode to Joy", "classicos", tom=(2, False), formula=(4, 4), bpm=126, fonte=f,
                compositor="Ludwig van Beethoven", ano="1824",
                curiosidade="A melodia foi adotada como Hino da Europa em 1972 pelo Conselho da Europa.",
                curiosidade_en="The Council of Europe adopted the melody as the Anthem of Europe in 1972.")
    graves, violas, violinos, todos = (F(VOLTA * k) for k in range(4))
    de_novo = todos + VOLTA  # segunda metade do tema outra vez, como na sinfonia
    coda = de_novo + 32
    a.fim = coda + 4

    mel = a.faixa("MELODY", "string-ensemble", "Cordas", reverb=0.3)
    celos = a.faixa("COUNTER", "cello", "Violoncelos", nivel=3, pan=0.2, reverb=0.3)
    fagote = a.faixa("COUNTER", "bassoon", "Fagotes", nivel=3, pan=-0.2, reverb=0.3)
    trompete = a.faixa("COUNTER", "trumpet", "Trompetes", nivel=3, pan=0.3, reverb=0.35)
    trompas = a.faixa("HARMONY", "horn", "Trompas", nivel=3, pan=-0.35, reverb=0.35)
    coro = a.faixa("PAD", "synth-choir", "Coro", nivel=12, reverb=0.45)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixos", nivel=1, pan=0.1, reverb=0.25)
    timpano = a.faixa("EFFECTS", "timpani", "Tímpanos", nivel=6, reverb=0.35)

    # o tema: a volta inteira, ou só a segunda metade
    def tema(em: F, transpoe: int, de: int = 0) -> list[Som]:
        sons = a.melodia(de, 44, em, transpoe=transpoe)
        sons += a.melodia(44, 49, em + 44 - de, transpoe=transpoe, fonte=b)
        return sons + a.melodia(49, VOLTA, em + 49 - de, transpoe=transpoe)

    # as quatro vozes; a última frase repete a harmonia da segunda
    altas, baixas = (f.le(F(0), F(48), p) + move(f.le(F(16), F(32), p), F(48)) for p in (0, 1))
    contralto = menos(altas, superior(altas))
    tenor, fundo = superior(baixas), inferior(baixas)
    raso = [replace(s, altura=s.altura + OITAVA if s.altura < 45 else s.altura) for s in fundo]  # o contrabaixo não tem o último Ré
    lida = [(t, c.transpoe(RE)) for t, c in acordes_das_notas(altas + baixas, F(0), F(VOLTA), F(1))]

    # 1: só violoncelos e contrabaixos
    grave = tema(graves, RE - OITAVA)
    celos.poe(grave, forca=6)
    baixo.poe(grave, transpoe=-OITAVA, forca=4)
    # 2: violas com o tema, o tenor do hino nos fagotes e, na segunda metade, o contralto nos violoncelos
    harmonia = a.acordes(lida, graves)
    harmonia += a.acordes(lida, violas)
    tema(violas, RE)
    baixo.poe(toca(raso, 0.9), violas, transpoe=RE - OITAVA)
    fagote.poe(tenor, violas, transpoe=RE)
    celos.poe(corta(contralto, F(32), F(VOLTA)), violas, transpoe=RE)
    # 3: violinos uma oitava acima, trompas com as vozes do meio e os violoncelos em colcheias
    harmonia += a.acordes(lida, violinos)
    terceiro = tema(violinos, RE + OITAVA)
    trompas.poe(contralto + tenor, violinos, transpoe=RE)
    colcheias = [(F(k, 2), F(1, 2), i, 2 if k % 4 == 0 else -3) for k, i in enumerate((0, 1, 2, 1, 0, 1, 2, 3))]
    celos.poe(dedilhado("hino", harmonia, violinos, todos, (45, 62), terceiro, colcheias, F(4)))
    baixo.poe(raso, violinos, transpoe=RE - OITAVA)
    fagote.poe(fundo, violinos, transpoe=RE)
    # 4: todos; na segunda vez os violoncelos voltam às colcheias, para empurrar até o fim
    harmonia += a.acordes(lida, todos)
    harmonia += a.acordes([(t - 32, c) for t, c in lida if t >= 32], de_novo)
    for em, de in ((todos, 0), (de_novo, 32)):
        cheio = tema(em, RE + OITAVA, de)
        parte = lambda sons: move(corta(sons, F(de), F(VOLTA)), -F(de))
        trompete.poe(toca(cheio, 0.9))
        if em == todos:
            celos.poe(cheio, transpoe=-2 * OITAVA)
        coro.poe([replace(s, altura=s.altura if s.altura >= 43 else s.altura + OITAVA)
                  for s in move(parte(contralto + tenor + fundo), em, RE) + move(cheio, transpoe=-OITAVA)])
        trompas.poe(parte(contralto + tenor), em, transpoe=RE)
        baixo.poe(parte(raso), em, transpoe=RE - OITAVA)
        fagote.poe(parte(fundo), em, transpoe=RE)

    celos.poe(dedilhado("hino", harmonia, de_novo, coda - 2, (45, 62), cheio, colcheias, F(4)), forca=5)

    # tímpano: Ré e Lá, só onde cabem no acorde; rufo nas viradas
    def bate(de: F, ate: F, tempos: tuple[int, ...], forca: int) -> None:
        for k in range(int(de), int(ate)):
            acorde = [c for t, c in harmonia if t <= k][-1]
            nota = 45 if 9 in acorde.classes and 2 not in acorde.classes or acorde.raiz == 9 else 50
            if k % 4 in tempos and nota % 12 in acorde.classes:
                timpano.poe([Som(F(k), F(1), nota, forca if k % 4 == 0 else forca - 6)])

    def rufo(de: F, ate: F, nota: int, forca: int, cresce: int) -> None:
        n = int((ate - de) * 4)
        timpano.poe([Som(de + F(k, 4), F(1, 4), nota, forca + cresce * k // n) for k in range(n)])
    bate(violinos + 32, todos - 2, (0,), -8)
    rufo(todos - 2, todos, 45, -16, 18)
    bate(todos, de_novo - 2, (0, 2, 3), 2)
    rufo(de_novo - 2, de_novo, 45, -12, 14)
    bate(de_novo, coda - 4, (0, 2, 3), 4)
    rufo(coda - 4, coda - 2, 45, -6, 10)
    rufo(coda - 2, coda + 3, 50, 0, 6)

    # último acorde de Ré, com todo mundo preso nele
    a.fermata(F(6))
    a.acordes([(F(0), lida[0][1])], coda - 2)
    for faixa, alturas in ((trompete, (78,)), (trompas, (57, 62, 66)), (coro, (50, 57, 62, 66, 69, 74)), (celos, (50,)), (fagote, (45,)), (baixo, (38,))):
        faixa.sons = [s for s in faixa.sons if s.inicio < coda - 2]
        faixa.poe([Som(coda - 2, F(6), n) for n in alturas])

    a.secao(graves, "A", "Só os graves")
    a.secao(violas, "A", "As violas cantam")
    a.secao(violinos, "B", "Os violinos sobem")
    a.secao(todos, "DROP", "Coro e orquestra")
    a.secao(de_novo, "C", "Mais uma vez")
    a.secao(coda - 4, "OUTRO", "Acorde final")
    a.dinamica((0, 58), (32, 61), (44, 66), (47, 68), (48, 59), (violas, 56), (violas + 32, 62), (violas + 47, 72), (violas + 48, 64),
               (violinos, 70), (violinos + 32, 76), (violinos + 47, 84), (violinos + 48, 78), (todos - 2, 82), (todos, 96),
               (todos + 32, 94), (todos + 47, 104), (todos + 48, 100), (de_novo, 88), (de_novo + 15, 106), (de_novo + 16, 104), (coda - 2, 112), (a.fim, 104))
    for em in (graves, violas, violinos, todos):
        for k in range(0, 48, 16):
            a.frase(em + k, em + k + (15 if k == 32 else 16), 6)
        a.frase(em + 47, em + VOLTA, 6)
    a.frase(de_novo, de_novo + 15, 6)
    for t in (violas, violinos, todos):
        a.respira(t, 0.92)
    a.desliza(violas, violas + 32, 132)
    a.andamento(violinos, 134)
    a.andamento(todos, 136)
    a.desliza(coda - 12, coda - 2, 92)
    return a
