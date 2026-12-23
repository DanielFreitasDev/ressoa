"""Marcha Radetzky: banda, trio e a volta com as palmas da plateia, como no concerto de Ano Novo.

A fonte traz só a melodia, e as cifras dela são automáticas (há acordes de outro tom em marcha simples). A harmonia
daqui é a de costume, escrita em `MARCHA` e `TRIO`. Os compassos 5 a 32 foram relidos contra a terceira fonte citada em
fonte.json: ela está uma oitava abaixo e muda apenas repetições de nota. O trio só existe na fonte a.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, corta, move, progressao, toca
from levadas import BUMBO, CAIXA, PRATO, acordes, baixo, segunda_voz, sem_choques

PALMA = 39
TEMA = "D | D | D | D | A7 | D | A/E E7 | A"
FECHO = "D | D | D | D | E7 | D/A | A7 | D"
MARCHA = f"D | D | E7 | A | {TEMA} | {FECHO} | G/D | G/D | D | D | A7 | D/A | A7 | D | A7 | D | F#7 Bm | F#7 Bm | D Bm | D Bm | D | {TEMA} | {FECHO}"
FRASE_DO_TRIO = "A A/E | A A/E | A A/E | A A/E | E7 | E7 | A A/E | A"
TRIO = f"E | E | E | E7 | {FRASE_DO_TRIO} | {FRASE_DO_TRIO}"


def c(k: int, tempo=0) -> F:
    return F(4 * (k - 1)) + F(tempo)


def monta() -> Arranjo:
    f = Fonte("037-marcha-radetzky")
    a = Arranjo(37, "marcha-radetzky", "Marcha Radetzky", "Radetzky March", "classicos", tom=(2, False), formula=(4, 4), bpm=196, fonte=f,
                compositor="Johann Strauss I", ano="1848",
                curiosidade="A marcha encerra o Concerto de Ano-Novo de Viena, com o público batendo palmas no ritmo.",
                curiosidade_en="The march traditionally closes Vienna's New Year's Concert, with the audience clapping along to the beat.")
    a.fim = c(88)
    a.faixa("MELODY", "trumpet", "Trompetes", reverb=0.25)
    violinos = a.faixa("COUNTER", "violin", "Violinos", nivel=7, pan=-0.35, reverb=0.25)
    clarinetes = a.faixa("COUNTER", "clarinet", "Clarinetes, segunda voz", nivel=0, pan=0.3, reverb=0.25)
    sininhos = a.faixa("COUNTER", "glockenspiel", "Lira da banda", nivel=-4, pan=0.15, reverb=0.3)
    trompas = a.faixa("HARMONY", "horn", "Trompas", nivel=3, pan=0.35, reverb=0.25)
    tuba = a.faixa("BASS", "tuba", "Tuba", nivel=1, reverb=0.2)
    banda = a.faixa("DRUMS", "kit-orchestra", "Bumbo, caixa e pratos", nivel=1, reverb=0.25)
    palmas = a.faixa("DRUMS", "kit-acoustic", "Palmas da plateia", nivel=-4, reverb=0.35)

    # (de, até, onde começa, oitava do trompete): os violinos ficam sempre na oitava escrita
    trechos = [(c(1), c(51, 3), c(1), -12), (c(52), c(63, 3), c(52), 0), (c(56), c(63, 3), c(64), 0),
               (c(4, 3), c(20), c(71, 3), -12), (c(51), c(52), c(87), -12)]
    agudo = []
    for de, ate, em, oitava in trechos:
        agudo += move(a.melodia(de, ate, em, transpoe=oitava), transpoe=-oitava)
    a.fermata(F(2))
    # a apojatura do tema, escrita na segunda fonte (b.ly): Sol antes de cada "Fá#, Mi#, Fá#"
    for x in (4, 12, 35, 43, 71, 79):
        for k, tempo in ((x, 3), (x + 1, 1), (x + 1, 3), (x + 2, 3), (x + 3, 1), (x + 3, 3)):
            if (k, tempo) not in ((12, 3), (43, 3), (79, 3)):  # a segunda metade do tema chega por Lá e Sol
                a.apojatura(c(k, tempo), [67], F(1, 6))

    harmonia = a.acordes(progressao(f"{MARCHA} | {TRIO} | {TEMA} | {FECHO}", F(4)))
    violinos.poe(corta(agudo, c(1), c(52)) + corta(agudo, c(64), a.fim))
    re, la = [1, 2, 4, 6, 7, 9, 11], [1, 2, 4, 6, 8, 9, 11]
    segunda = segunda_voz(corta(agudo, c(20, 3), c(35, 3)) + corta(agudo, c(71, 3), a.fim), harmonia, re)
    segunda += segunda_voz(corta(agudo, c(52), c(71, 3)), harmonia, la)
    clarinetes.poe(sem_choques(segunda, agudo))
    sininhos.poe(corta(agudo, c(20, 3), c(25)) + corta(agudo, c(64), c(71, 3)), transpoe=12)
    # na volta do tema a lira marca só os tempos fortes e dobra tudo do c. 80 em diante: metal agudo sem parar cansa
    sininhos.poe([s for s in corta(agudo, c(71, 3), c(80)) if s.inicio % 2 == 0], transpoe=12, forca=-6)
    sininhos.poe(corta(agudo, c(80), a.fim), transpoe=12, forca=-10)

    # acompanhamento de marcha: tuba nos tempos fortes, trompas no contratempo
    canto = [Som(s.inicio, s.duracao, s.altura - (0 if c(52) <= s.inicio < c(71, 3) else 12)) for s in agudo]
    tuba.poe(toca(baixo("hino", harmonia, c(5), c(33), (33, 50)) + baixo("hino", harmonia, c(35), c(51), (33, 50)), 0.6))
    tuba.poe(toca(baixo("hino", harmonia, c(56), c(87), (33, 50)), 0.6))
    trompas.poe(acordes("hino", harmonia, c(5), c(33), (52, 69), canto, ritmo=[(F(1), F(1, 2), 0), (F(3), F(1, 2), -2)]))
    trompas.poe(acordes("hino", harmonia, c(35), c(51), (52, 69), canto, ritmo=[(F(1), F(1, 2), 0), (F(3), F(1, 2), -2)]))
    trompas.poe(acordes("hino", harmonia, c(56), c(87), (52, 69), canto, ritmo=[(F(1), F(1, 2), 0), (F(3), F(1, 2), -2)]))
    # abertura, clímax e entrada do trio: todos no ritmo da melodia
    for x, y in ((1, 4), (33, 35), (51, 56), (87, 88)):
        ataques = [s for s in agudo if c(x) <= s.inicio < c(y) and (s.duracao >= 1 or x in (1, 51, 87))]
        ritmo = [(s.inicio - c(x), s.duracao, 0) for s in ataques]
        for quando, dura, _ in ritmo:
            t = c(x) + quando
            trompas.poe(acordes("hino", harmonia, t, t + dura, (52, 66), canto, ritmo=[(F(0), dura, 0)]))
            tuba.poe(baixo("hino", harmonia, t, t + dura, (33, 50), so_tonica=True))
    trompas.poe([Som(c(4), F(1), n) for n in (52, 57, 61)])
    tuba.poe([Som(c(4), F(1), 45)])

    # percussão: rufo na abertura, caixa leve no tema, pratos no tutti
    def compasso(k: int, forca: int, rufo: bool) -> list[Som]:
        toques = [(0, BUMBO, 2), (1, CAIXA, -2), (2, BUMBO, 0), (3, CAIXA, -2)] + ([(F(5, 2), CAIXA, -8), (F(7, 2), CAIXA, -6)] if rufo else [])
        return [Som(c(k, t), F(1, 4), p, x + forca) for t, p, x in toques]

    for k in [*range(5, 33), *range(35, 51), *range(56, 87)]:
        leve = 5 <= k < 17 or 56 <= k < 64
        banda.poe(compasso(k, -10 if leve else -2, not leve))
    for s in corta(agudo, c(1), c(4)) + corta(agudo, c(51), c(52)) + corta(agudo, c(87), c(88)):
        banda.poe([Som(s.inicio, F(1, 4), CAIXA, 0)] + ([Som(s.inicio, F(1), BUMBO, 2)] if s.inicio % 2 == 0 else []))
    for k in (33, 34):
        banda.poe([Som(c(k, t), F(1, 4), p, x) for t, p, x in ((0, BUMBO, 4), (0, CAIXA, 2), (1, CAIXA, -4), (F(3, 2), CAIXA, -4), (2, BUMBO, 4), (2, CAIXA, 2),
                                                            (3, CAIXA, -4), (F(7, 2), CAIXA, -4))])
    banda.poe([Som(c(4, F(i, 2)), F(1, 4), CAIXA, -20 + 2 * i) for i in range(2, 7)] + [Som(c(71, F(i, 2)), F(1, 4), CAIXA, -14 + 2 * i) for i in range(2, 7)])
    for t, x in ((c(1), 0), (c(17), -6), (c(21), -4), (c(33), 4), (c(34), 2), (c(36), -2), (c(52), -8), (c(72), 4), (c(80), 0), (c(84), 2), (c(87, 2), 4)):
        banda.poe([Som(t, F(2), PRATO, x)])

    # a plateia bate palmas nos trechos fortes, em todos os tempos
    for x, y, forca in ((36, 44, -8), (72, 80, -2), (80, 87, 4)):
        palmas.poe([Som(c(k, t), F(1, 4), PALMA, forca + (2 if t % 2 == 0 else -2)) for k in range(x, y) for t in range(4)])

    a.tom(c(56), 9, False)
    a.tom(c(72), 2, False)
    for k, tipo, rotulo in [(1, "INTRO", "Chamada"), (5, "A", "O tema da marcha"), (21, "B", "Segunda parte"), (33, "BUILD", "Todos juntos"),
                            (36, "A", "Tema com palmas"), (52, "BREAK", "Trio"), (64, "C", "Trio, com sininhos"), (72, "A", "A plateia inteira"),
                            (84, "OUTRO", "Final")]:
        a.secao(c(k), tipo, rotulo)
    a.dinamica((0, 98), (c(4), 92), (c(4, 3), 70), (c(9), 72), (c(13), 72), (c(16), 82), (c(17), 92), (c(20), 94), (c(21), 96), (c(25), 88), (c(25), 76),
               (c(29), 78), (c(32), 98), (c(33), 110), (c(35), 104), (c(35, 3), 92), (c(47), 98), (c(51), 100), (c(52), 84), (c(55), 70), (c(56), 68),
               (c(63), 74), (c(64), 80), (c(70), 86), (c(71, 3), 102), (c(80), 106), (c(84), 110), (a.fim, 116))
    for x, y in [(4, 8), (8, 12), (12, 16), (35, 39), (39, 43), (43, 47), (71, 75), (75, 79), (79, 83)]:
        a.frase(c(x, 3), c(y, 3), 5)
    for x, y in [(56, 60), (60, 64), (64, 68), (68, 71)]:
        a.frase(c(x), c(y), 6)
    for t, fator in ((c(5, -1), 0.9), (c(52), 0.86), (c(72, -1), 0.8)):
        a.respira(t, fator)
    a.andamento(c(52), 184)
    a.andamento(c(72, -1), 200)
    a.desliza(c(85), c(87, 2), 164)
    return a
