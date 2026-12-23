"""Hava Nagila, para banda klezmer: clarinete, violino, trombone, sanfona, violão, coro, tuba e bateria.

Melodia, baixo e acordes são os da partitura, com as paradas em fermata. A música roda três vezes, cada vez mais depressa; na
última, sem repetições e com o clarinete uma oitava acima. As segundas vozes, o trombone e a bateria são deste arranjo.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, corta, inferior, progressao, toca
from levadas import BUMBO, CAIXA, CHIMBAL, LEVADAS, PRATO, Levada, acordes, camada, contracanto, segunda_voz, sem_choques

BARRA = F(4)
MEIA, QUARTO = F(1, 2), F(1, 4)
PALMA, PANDEIROLA = 39, 54
RE_FRIGIO_DOMINANTE, SOL_MENOR = [2, 3, 6, 7, 9, 10, 0], [7, 9, 10, 0, 2, 3, 6]
LEVADAS["hora"] = Levada(F(4), acorde=[(F(k) + MEIA, QUARTO, 0 if k % 2 == 0 else -3) for k in range(4)])
# de onde vem cada parte na fonte, com as repetições: "hava nagila" 0, "hava neranena" 32, "uru" 64, "uru achim" 72 e 80, paradas 88
INTEIRA = [(0, 16), (16, 32), (32, 48), (48, 64), (64, 72), (72, 80), (80, 88), (88, 100)]
CURTA = [(0, 16), (32, 48), (64, 72), (72, 80), (80, 88), (88, 100)]


def cede(sons: list[Som], harmonia: list) -> list[Som]:
    """O Fá sustenido preso sobe para Sol enquanto a harmonia passa por Dó menor, e volta com o Ré maior."""
    saida = []
    for s in sons:
        trocas = [t for t, _ in harmonia if s.inicio < t < s.fim] if s.altura % 12 == 6 else []
        for de, ate in zip([s.inicio, *trocas], [*trocas, s.fim]):
            acorde = [x for t, x in harmonia if t <= de][-1]
            saida.append(replace(s, inicio=de, duracao=ate - de, altura=s.altura + (acorde.raiz == 0)))
    return saida


def monta() -> Arranjo:
    f = Fonte("119-hava-nagila")
    a = Arranjo(119, "hava-nagila", "Hava Nagila", "Hava Nagila", "mundo", tom=(7, True), formula=(4, 4), bpm=88, fonte=f,
                ano="1918",
                curiosidade="A melodia era um nigun, canto religioso hassídico. A versão com letra em hebraico nasceu em Jerusalém, em "
                            "1918.",
                curiosidade_en="The tune was a nigun, a Hasidic religious melody. The version with Hebrew words was born in Jerusalem in "
                               "1918.")
    voltas = [(2 * BARRA, INTEIRA, 0), (2 * BARRA + 100, INTEIRA, 0), (2 * BARRA + 200, CURTA, 12)]
    golpe = voltas[2][0] + sum(y - x for x, y in CURTA)
    a.fim = golpe + BARRA
    a.faixa("MELODY", "clarinet", "Clarinete", gainDb=1, reverb=0.22)
    violino = a.faixa("COUNTER", "violin", "Violino", nivel=1, pan=-0.35, reverb=0.25)
    trombone = a.faixa("COUNTER", "trombone", "Trombone", nivel=-1, pan=0.35, reverb=0.25)
    sanfona = a.faixa("HARMONY", "accordion", "Sanfona", nivel=2, pan=0.2, reverb=0.2)
    violao = a.faixa("HARMONY", "guitar", "Violão", nivel=3, pan=-0.2, reverb=0.15)
    coro = a.faixa("PAD", "synth-choir", "Coro", nivel=5, reverb=0.35)
    tuba = a.faixa("BASS", "tuba", "Tuba", nivel=1, reverb=0.15)
    bateria = a.faixa("DRUMS", "kit-acoustic", "Bateria, palmas e pandeirola", nivel=-6, reverb=0.2)

    # cada pedaço: (volta, começo na fonte, quando toca, quando acaba, o canto)
    pedacos, harmonia = [], a.acordes(progressao("D | D", BARRA))
    for v, (t, trechos, oitava) in enumerate(voltas):
        for de, ate in trechos:
            notas = a.melodia(de, ate, t, 1, transpoe=oitava)
            harmonia += a.acordes(acordes_das_notas(f.le(F(de), F(ate), 0), F(0), F(ate - de), MEIA), t)
            pedacos.append((v, de, t, t + ate - de, notas))
            t += ate - de
    a.fermata(F(7, 2))
    canto = [s for p in pedacos for s in p[4]]

    def levada(de: F, ate: F, pecas: list[tuple]) -> None:
        for k in range(int((ate - de) / BARRA)):
            bateria.poe([Som(de + k * BARRA + q, QUARTO, n, x) for q, n, x in pecas])
    marca = [(F(0), BUMBO, 0), (F(2), BUMBO, -4)]
    hora = [(F(0), BUMBO, 4), (F(2), BUMBO, 2), (F(3, 2), CAIXA, -4), (F(3), CAIXA, 0), *((k + MEIA, CHIMBAL, -6) for k in range(4))]
    corrida = [*((F(k), BUMBO, 4 if k % 2 == 0 else 0) for k in range(4)), *((k + MEIA, CAIXA, 2 if k in (1, 2) else -4) for k in range(4)),
               *((F(k, 2), PANDEIROLA, -4 if k % 2 else -8) for k in range(8))]
    palmas = [(F(1), PALMA, 0), (F(3), PALMA, 2)]

    # introdução: tuba e violão põem a roda para andar
    tuba.poe([Som(F(k), F(3, 4), n) for k, n in enumerate((38, 45) * 4)])
    violao.poe(acordes("hora", harmonia, F(0), 2 * BARRA, (50, 62)))
    levada(BARRA, 2 * BARRA, marca)

    for v, de, t, fim, notas in pedacos:
        esquerda = inferior(f.le(F(de), F(de) + fim - t, 2))
        escala = RE_FRIGIO_DOMINANTE if de < 64 else SOL_MENOR
        primeira = de in (0, 32, 72)
        so_palmas = v == 1 and de == 32  # no meio da segunda volta sobra quase nada
        # a tuba toca a mão esquerda da fonte nos tempos; o contratempo fica para o violão e a sanfona
        tuba.poe(toca([s for s in esquerda if s.inicio % 1 == 0 or (de >= 88 and s.inicio < 4)], 1.4), t)
        if de == 88:  # as duas paradas em fermata, só com golpes, e a saída
            for q in (0, 2):
                sanfona.poe([Som(t + q, F(1), n, 4) for n in (54, 57, 60)])
                violao.poe([Som(t + q, F(1), n, 4) for n in (50, 57, 60)])
                trombone.poe([Som(t + q, F(3, 4), 50, 4)])
                bateria.poe([Som(t + q, QUARTO, BUMBO, 4), Som(t + q, F(1), PRATO, 0)])
                bateria.poe([Som(t + q + 1 + F(k, 8), F(1, 8), CAIXA, -18 + k) for k in range(8)])  # rufo na nota presa
                violino.poe([Som(t + q + 1, F(1), 78 if v < 2 else 81, 0)])
            violao.poe(sem_choques(acordes("hora", harmonia, t + 4, t + 11, (52, 66), canto), canto))
            sanfona.poe(sem_choques(acordes("hora", harmonia, t + 4, t + 11, (55, 69), canto), canto))
            trombone.poe([Som(t + 4, F(2), 57), Som(t + 6, F(2), 54), Som(t + 8, F(5, 2), 55)])
            violino.poe(segunda_voz([s for s in notas if s.inicio >= t + 4], harmonia, SOL_MENOR))
            levada(t + 4, t + 8, corrida if v else hora)
            bateria.poe([Som(t + 8 + q, QUARTO, n, 4) for q, n in ((0, BUMBO), (1, BUMBO), (2, BUMBO), (2, CAIXA))])
            continue
        violao.poe(sem_choques(acordes("hora", harmonia, t, fim, (52, 66), canto), canto), forca=-3 if so_palmas else 0)
        if not so_palmas and (v or de):
            sanfona.poe(sem_choques(acordes("hora", harmonia, t, fim, (55, 69), canto), canto))
        if v == 0 and de == 0:  # a sanfona abre com o fole preso em Ré e Lá
            sanfona.poe([Som(t, F(8), n, -6) for n in (50, 57)] + [Som(t + 8, F(4), n, -6) for n in (48, 55)] + [Som(t + 12, F(4), n, -6) for n in (50, 57)])

        # violino: segunda voz nas repetições; na segunda volta, o canto na oitava; na última, em uníssono com o clarinete grave
        if v == 0 and not primeira:
            violino.poe(segunda_voz(notas, harmonia, escala))
        elif v == 1 and not so_palmas:
            violino.poe([Som(s.inicio, s.duracao, s.altura + 12) for s in notas])
        elif v == 2:
            violino.poe([Som(s.inicio, s.duracao, s.altura - 12) for s in notas], forca=2)
            violino.poe(segunda_voz(notas, harmonia, escala, 4))
        if (v, de) not in ((0, 0), (0, 16), (1, 32)):
            trombone.poe(cede(sem_choques(contracanto(harmonia, t, fim, (50, 62), canto, F(2)), canto), harmonia))
        if de >= 64:  # "uru, achim!": o coro acorda
            coro.poe(sem_choques(acordes("hino", harmonia, t, fim, (50, 65), canto, 3, [(F(0), F(3, 2), 2), (F(2), F(3, 2), 0)]), canto))
        elif v == 2 or (v, de) == (1, 48):
            coro.poe(sem_choques(camada(harmonia, t, fim, (50, 65)), canto), forca=-5)

        if v == 0:
            levada(t, fim, {0: marca[:0], 16: marca, 32: marca + [(F(1), PANDEIROLA, -4), (F(3), PANDEIROLA, -4)]}.get(de, hora))
        elif so_palmas:
            levada(t, fim, palmas)
        else:
            levada(t, fim, corrida if v == 2 or de >= 64 else hora + palmas if de == 48 else hora)
        if de in (64, 80) or (v == 2 and de == 0):
            bateria.poe([Som(t, F(2), PRATO, 2)])
    # rufos que chamam a volta seguinte, no tempo de pausa que a fonte deixa
    for t, _, _ in voltas[1:]:
        bateria.poe([Som(t - 1 + F(k, 4), QUARTO, CAIXA, -8 + 4 * k) for k in range(4)])
        violino.poe([Som(t - 1 + F(k, 4), QUARTO, n, 2 * k) for k, n in enumerate((69, 70, 72, 73))])

    # golpe final, todos em Sol menor
    violino.poe([Som(golpe, F(1), 79, 8)])
    sanfona.poe([Som(golpe, F(1), n, 10) for n in (58, 62, 67)])
    violao.poe([Som(golpe, F(3, 2), n, 10) for n in (43, 55, 58, 62)])
    coro.poe([Som(golpe, F(1), n, 10) for n in (55, 58, 62)])
    trombone.poe([Som(golpe, F(1), 55, 8)])
    tuba.poe([Som(golpe, F(1), 43, 8)])
    bateria.poe([Som(golpe, QUARTO, n, 10) for n in (BUMBO, CAIXA)] + [Som(golpe, F(2), PRATO, 10)])

    inicio = {(v, de): t for v, de, t, _, _ in pedacos}
    a.secao(0, "INTRO", "A roda se forma")
    for chave, tipo, rotulo in (((0, 0), "A", "Clarinete e sanfona"), ((0, 32), "B", "A roda gira"), ((0, 64), "C", "Uru, achim!"),
                                ((1, 0), "A", "Mais depressa, com violino"), ((1, 32), "BREAK", "Só palmas"), ((1, 64), "C", "O coro volta"),
                                ((2, 0), "A", "Última roda, uma oitava acima"), ((2, 64), "C", "Todos")):
        a.secao(inicio[chave], tipo, rotulo)
    a.secao(golpe - BARRA, "OUTRO", "Golpe final")
    a.dinamica((0, 60), (inicio[0, 0], 64), (inicio[0, 16], 70), (inicio[0, 32], 76), (inicio[0, 64], 82), (inicio[0, 88], 92), (inicio[1, 0] - 1, 88),
               (inicio[1, 0], 78), (inicio[1, 32], 84), (inicio[1, 32], 66), (inicio[1, 48], 72), (inicio[1, 48], 84), (inicio[1, 64], 88),
               (inicio[1, 88], 98), (inicio[2, 0] - 1, 94), (inicio[2, 0], 88), (inicio[2, 64], 94), (inicio[2, 88], 102), (a.fim, 106))
    for _, de, t, fim, _ in pedacos:
        a.frase(t, t + (8 if de in (0, 16) else fim - t), 7)
        if de in (0, 16):
            a.frase(t + 8, fim, 7)
    ritmos = {0: ((88, 98), (106, 118), (122, 134), 126), 1: ((120, 132), (136, 148), (150, 162), 150), 2: ((158, 168), (170, 178), (180, 192), 172)}
    for v, (hava, neranena, uru, saida) in ritmos.items():
        meio = inicio[v, 64]
        for t, ate, (x, y) in ((inicio[v, 0], inicio[v, 32], hava), (inicio[v, 32], meio, neranena), (meio, inicio[v, 88], uru)):
            a.andamento(t, x)
            a.desliza(t, ate, y)
        parada = inicio[v, 88]
        for q, bpm in ((0, saida), (1, saida * 0.42), (2, saida * 0.85), (3, saida * 0.42), (4, saida)):
            a.andamento(parada + q, bpm)
    a.respira(inicio[0, 32], 0.86)
    a.respira(inicio[1, 0], 0.85)
    a.acorde_final(2.2)
    return a
