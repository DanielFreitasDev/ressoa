"""Deck the Halls, para harpa galesa, flauta, rabeca e tambor: uma dança em que a harpa chama e todos respondem.

A melodia, "Nos Galan", foi publicada por um harpista, então quem canta é a harpa. A cada verso ela toca sozinha, e a roda
inteira entra no "fa la la". As quatro vozes são as do cancioneiro; o tambor e a segunda harpa são deste arranjo.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, corta, toca
from levadas import dedilhado, sem_choques

C = F(4)
VOLTA = 16 * C
TAMBOR, PANDEIROLA, ARO = 41, 54, 37
FALALA = [(8, 16), (24, 32), (40, 48), (56, 64)]  # os compassos do refrãozinho, dentro da volta


def _tambor(de: F, ate: F, cheio: bool) -> list[Som]:
    """Tambor de mão em ritmo de reel; cheio, ganha a pandeirola nos contratempos."""
    saida, t = [], F(de)
    while t < ate:
        saida += [Som(t + F(k, 2), F(1, 2), TAMBOR, g) for k, g in ((0, 6), (3, -8), (4, 0), (6, -4), (7, -10))]
        if cheio:
            saida += [Som(t + F(k, 2), F(1, 4), PANDEIROLA, 0 if k in (2, 6) else -10) for k in range(8)]
        else:
            saida += [Som(t + k, F(1, 4), ARO, -8) for k in (1, 3)]
        t += C
    return saida


def monta() -> Arranjo:
    f = Fonte("056-deck-the-halls")
    a = Arranjo(56, "deck-the-halls", "Deck the Halls", "Deck the Halls", "natal", tom=(5, False), formula=(4, 4), bpm=132, fonte=f,
                ano="1794", pais=("País de Gales", "Wales"),
                curiosidade="A melodia é de Nos Galan, canto galês de Ano-Novo. A letra de Natal em inglês só foi escrita em 1862.",
                curiosidade_en="The tune comes from Nos Galan, a Welsh New Year's Eve song. The English Christmas words were only "
                               "written in 1862.")
    um = 2 * C
    dois, tres = um + VOLTA, um + 2 * VOLTA
    despedida = tres + VOLTA
    final = despedida + 3 * C + 2
    a.fim = despedida + 6 * C

    a.faixa("MELODY", "harp", "Harpa", reverb=0.3)
    flauta = a.faixa("COUNTER", "flute", "Flauta", nivel=2, pan=0.3, reverb=0.3)
    rabeca = a.faixa("COUNTER", "violin", "Rabeca", nivel=3, pan=-0.3, reverb=0.25)
    segunda_harpa = a.faixa("ARPEGGIO", "harp", "Segunda harpa", nivel=3, pan=-0.15, reverb=0.3)
    pizzicato = a.faixa("HARMONY", "pizzicato", "Pizzicato", nivel=4, pan=0.15, reverb=0.25)
    sanfona = a.faixa("PAD", "accordion", "Sanfona", nivel=2, pan=0.1, reverb=0.25)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=2, reverb=0.2)
    tambor = a.faixa("DRUMS", "kit-acoustic", "Tambor de mão e pandeirola", nivel=-4, reverb=0.25)

    soprano, contralto, tenor, grave = (f.le(F(0), VOLTA, p) for p in range(4))
    fundo = lambda sons: [replace(s, altura=s.altura - 12 if s.altura >= 48 else s.altura) for s in sons]
    lida = acordes_das_notas(soprano + contralto + tenor + grave, F(0), VOLTA, F(1))
    harmonia = a.acordes([(F(0), lida[0][1])])
    melodias = []
    for t in (um, dois, tres):
        melodias += a.melodia(0, VOLTA, t, transpoe=0 if t == um else 12)  # a harpa sobe uma oitava quando os outros chegam
        harmonia += a.acordes(lida, t)
    melodias += a.melodia(48, 64, despedida, transpoe=12)
    a.fermata(F(6))
    harmonia += a.acordes([(t - 48, c) for t, c in lida if t >= 48], despedida)

    # introdução: a segunda harpa balança em Fá e Dó, e o tambor puxa a dança
    balanco = [(F(k, 2), F(2) if k % 4 == 0 else F(1), n, g) for k, (n, g) in enumerate(((53, 4), (60, -4), (65, 0), (60, -6)) * 2)]
    for c in (F(0), C):
        segunda_harpa.poe([Som(c + q, d, n, g + 6) for q, d, n, g in balanco])
    baixo.poe([Som(F(0), F(4), 41), Som(C, F(4), 41)])
    tambor.poe(_tambor(F(0), um, False), forca=6)

    # primeira volta: a harpa sozinha no verso, flauta e rabeca no "fa la la"
    for t in (um, dois, tres):
        cheia = t != um
        baixo.poe(toca(fundo(grave), 0.9), t)
        for de, ate in FALALA:
            flauta.poe(corta(soprano, de, ate), t, transpoe=12)
            rabeca.poe(corta(contralto, de, ate), t, transpoe=12)
            pizzicato.poe(toca(corta(contralto + tenor, de, ate), 0.6), t)
            tambor.poe(_tambor(t + de, t + ate, cheia))
        versos = [(0, 8), (16, 24), (32, 40), (48, 56)]
        onda = [(F(k, 2), F(4) - F(k, 2), i, 0 if k % 2 == 0 else -4) for k, i in enumerate((0, 1, 2, 3, 2, 1, 2, 1))]
        for de, ate in versos:
            segunda_harpa.poe(dedilhado("hino", harmonia, t + de, t + ate, (50, 70), melodias, onda))
            if cheia:
                tambor.poe(_tambor(t + de, t + ate, False), forca=-4)
    # segunda volta: a rabeca canta por baixo do verso, com o tenor do coral
    for de, ate in ((0, 8), (16, 24), (32, 40), (48, 56)):
        rabeca.poe(corta(tenor, de, ate), dois, transpoe=12)
        sanfona.poe(corta(contralto + tenor, de, ate), tres)
        rabeca.poe(corta(soprano, de, ate), tres)
        pizzicato.poe(toca(corta(contralto + tenor, de, ate), 0.6), tres)
    for de, ate in FALALA:
        sanfona.poe(corta(contralto + tenor, de, ate), dois)
        sanfona.poe(corta(contralto + tenor, de, ate), tres)

    # despedida: o último verso volta uma vez, mais largo, com todos
    ultimos = lambda sons: [s if s.inicio < 62 else replace(s, duracao=F(6)) for s in corta(sons, F(48), VOLTA)]
    baixo.poe(ultimos(fundo(grave)), despedida - 48)
    flauta.poe(ultimos(soprano), despedida - 48, transpoe=12)
    rabeca.poe(ultimos(contralto), despedida - 48, transpoe=12)
    sanfona.poe(ultimos(contralto + tenor), despedida - 48)
    pizzicato.poe(toca(corta(contralto + tenor, F(48), F(62)), 0.6), despedida - 48)
    tambor.poe(_tambor(despedida, despedida + 3 * C, True))
    tambor.poe([Som(final, F(2), TAMBOR, 8), Som(final, F(1), PANDEIROLA, 6)])
    for k, n in enumerate((41, 48, 53, 57, 60, 65, 69, 72, 77, 81)):  # a harpa varre o acorde de Fá até em cima
        segunda_harpa.poe([Som(final + F(k, 6), F(8) - F(k, 6), n, 4)])
    segunda_harpa.sons = sem_choques(segunda_harpa.sons, melodias)

    a.secao(0, "INTRO", "Tambor e harpa")
    a.secao(um, "A", "A harpa chama")
    a.secao(um + 8 * C, "B", "Segunda parte")
    a.secao(dois, "A", "Rabeca por baixo")
    a.secao(dois + 8 * C, "B", "Segunda parte")
    a.secao(tres, "C", "A roda inteira")
    a.secao(despedida, "OUTRO", "Mais uma vez")
    a.dinamica((0, 58), (um, 64), (um + 8, 64), (um + 8, 70), (um + 32, 66), (um + 44, 76), (um + 56, 72), (dois, 68), (dois + 32, 74), (dois + 44, 86),
               (dois + 56, 78), (tres, 82), (tres + 32, 86), (tres + 44, 98), (tres + 56, 92), (despedida, 90), (final, 102))
    for t in (um, dois, tres):
        for k in range(8):
            a.frase(t + 8 * k, t + 8 * k + 8, 6)
    for t in (dois, tres):
        a.respira(t, 0.92)
    a.andamento(dois, 136)
    a.andamento(tres, 140)
    a.desliza(despedida + 4, final, 92)
    a.acorde_final(4.8)
    return a
