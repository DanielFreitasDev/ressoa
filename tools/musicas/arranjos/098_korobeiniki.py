"""Korobeiniki, para orquestra de balalaicas: balalaica, bayan, violino, coro de homens, violão, contrabaixo e bateria.

A melodia e o baixo são os da partitura. Os acordes, a segunda voz do bayan e as linhas do violino são deste arranjo.
A cada parte o andamento sobe, de 132 a 186, e o fim alarga antes do último grito.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, corta, inferior, move, progressao, toca
from levadas import BUMBO, CAIXA, CHIMBAL, PRATO, acordes, camada, segunda_voz, sem_choques

BARRA = F(4)
PARTE = 8 * BARRA
PALMA, PANDEIROLA = 39, 54
RE_MENOR = [2, 4, 5, 7, 9, 10, 1]
TEMA, LARGA = "Dm | Dm | A7/E | Dm | Gm | Dm/F | A7/E | Dm", "Dm | Gm6/D | Dm | A7/C# | Dm | Gm6/D | Dm | A7/E"
# notas longas do violino por cima do tema
VIOLINO = "81:4  77:2 74:2  76:2 79:2  77:4  82:4  81:2 77:2  76:2 73:2  74:3 -:1"


def frase(texto: str, em: F, forca: int = 0) -> list[Som]:
    """"60:1 -:1/2 62:1/2" vira notas em sequência (altura MIDI : duração); o traço é pausa."""
    sons, t = [], F(em)
    for peca in texto.split():
        altura, dura = peca.split(":")
        if altura != "-":
            sons.append(Som(t, F(dura), int(altura), forca))
        t += F(dura)
    return sons


def tremulo(sons: list[Som], figura: F = F(1, 4)) -> list[Som]:
    """A nota longa da balalaica é a mesma corda ferida muitas vezes; aqui, só no naipe que dobra o canto."""
    return [Som(s.inicio + k * figura, figura, s.altura, s.forca - (0 if k % 2 == 0 else 6)) for s in sons for k in range(int(s.duracao / figura))]


def monta() -> Arranjo:
    f = Fonte("098-korobeiniki")
    a = Arranjo(98, "korobeiniki", "Korobeiniki", "Korobeiniki", "mundo", tom=(2, True), formula=(4, 4), bpm=132, fonte=f,
                ano="1861", pais=("Rússia", "Russia"),
                curiosidade="Fora da Rússia, ficou famosa como o tema do jogo Tetris. A letra vem de um poema de Nikolai Nekrasov, de "
                            "1861.",
                curiosidade_en="Outside Russia, it is famous as the theme of the game Tetris. The words come from an 1861 poem by "
                               "Nikolay Nekrasov.")
    p = [2 * BARRA + k * PARTE for k in range(8)]
    coda = p[7]
    a.fim = coda + 3 * BARRA
    a.faixa("MELODY", "ukulele", "Balalaica", gainDb=1.5, reverb=0.18)
    naipe = a.faixa("COUNTER", "ukulele", "Balalaicas em trêmulo", nivel=-1, pan=0.12, reverb=0.25)
    bayan = a.faixa("COUNTER", "accordion", "Bayan", nivel=1, pan=0.3, reverb=0.2)
    violino = a.faixa("COUNTER", "violin", "Violino", nivel=1, pan=-0.35, reverb=0.25)
    coro = a.faixa("PAD", "synth-choir", "Coro de homens", nivel=6, reverb=0.35)
    violao = a.faixa("HARMONY", "guitar", "Violão, no contratempo", nivel=2, pan=-0.15)
    baixo = a.faixa("BASS", "double-bass", "Balalaica contrabaixo", nivel=1)
    bateria = a.faixa("DRUMS", "kit-acoustic", "Bateria, palmas e pandeirola", nivel=-6, reverb=0.15)

    # as quatro partes da fonte: tema, tema de novo, notas largas, tema
    origem = [0, 32, 64, 96, 32, 64, 96]
    partes = [a.melodia(o, o + PARTE, p[k]) for k, o in enumerate(origem)]
    fecho = a.melodia(120, 128, coda)
    a.fermata(F(3))
    canto = [s for x in partes for s in x] + fecho
    larga = {2, 5}

    harmonia = a.acordes(progressao("Dm | Dm", BARRA))
    for k in range(7):
        harmonia += a.acordes(progressao(LARGA if k in larga else TEMA, BARRA), p[k])
    harmonia += a.acordes(progressao("A7/E | Dm | Dm", BARRA), coda)

    grave = f.le(F(0), 4 * PARTE, 1)
    baixo.poe(toca(corta(grave, F(0), 2 * BARRA), 0.6))
    for k, o in enumerate(origem):
        linha = inferior(move(corta(grave, F(o), F(o) + PARTE), F(-o)))  # nas notas largas a fonte põe a quinta junto
        curta = 0.95 if k in larga else 0.5 if k == 4 else 0.75
        baixo.poe(toca(linha, curta), p[k], transpoe=0 if k in (0, 4) else -12)
    baixo.poe(toca(move(corta(grave, F(120), F(126)), F(-120)), 0.8), coda, transpoe=-12, forca=4)

    violao.poe(acordes("marcha", harmonia, F(0), p[1], (50, 65), canto), forca=-2)
    violao.poe(sem_choques(acordes("marcha", harmonia, p[1], p[4], (50, 65), canto), canto))
    violao.poe(sem_choques(acordes("marcha", harmonia, p[5], coda, (50, 65), canto), canto), forca=2)

    for k in larga:
        naipe.poe(tremulo(partes[k]))
    naipe.poe(tremulo([s for s in fecho if s.inicio >= coda + 3]), forca=2)

    # bayan: terças por baixo na repetição, o canto nas notas largas, e acordes de fole quando todos correm
    bayan.poe(segunda_voz(partes[1], harmonia, RE_MENOR))
    bayan.poe(partes[2], transpoe=-12)
    bayan.poe(segunda_voz(partes[3], harmonia, RE_MENOR))
    bayan.poe([Som(s.inicio, s.duracao, s.altura + 12, s.forca - 4) for s in partes[5]])
    bayan.poe(segunda_voz(partes[6], harmonia, RE_MENOR), forca=2)
    violino.poe([Som(s.inicio, s.duracao, s.altura + 12) for s in partes[2]])
    violino.poe(sem_choques(frase(VIOLINO, p[3]), canto))
    violino.poe(sem_choques(frase("77:4 79:4 77:4 76:4 77:4 79:4 77:4 76:4", p[5]), canto))
    violino.poe([Som(s.inicio, s.duracao, s.altura + 12) for s in partes[6] + fecho[:-1]], forca=2)

    # coro de homens: a harmonia cheia nas notas largas e um "hei!" no fim de cada frase do tema
    coro.poe(sem_choques(camada(harmonia, p[2], p[3], (46, 61)), canto))
    coro.poe(sem_choques(camada(harmonia, p[5], p[6], (46, 61), 4), canto), forca=3)
    hei = [(k, t) for k in (3, 6) for t in (F(15), F(31))]
    for k, t in hei:
        coro.poe([Som(p[k] + t, F(1, 2), n, 8) for n in (50, 57, 62)])
    coro.poe(camada(harmonia, p[6], coda, (46, 60)), forca=-6)
    coro.poe([Som(coda, BARRA, n, 2) for n in (49, 52, 57)] + [Som(coda + BARRA, F(4), n, 4) for n in (50, 53, 57)])

    def batida(de: F, ate: F, pecas: list[tuple]) -> None:
        for k in range(int((ate - de) / BARRA)):
            bateria.poe([Som(de + k * BARRA + q, F(1, 4), n, x) for q, n, x in pecas])
    contratempo = [F(1, 2) + k for k in range(4)]
    passo = [(F(0), BUMBO, 4), (F(1), CAIXA, 0), (F(2), BUMBO, 2), (F(3), CAIXA, 0), *((q, CHIMBAL, -8) for q in contratempo)]
    galope = [*((F(k), BUMBO, 4 if k % 2 == 0 else 0) for k in range(4)), *((q, CAIXA, 0) for q in contratempo), *((F(k), PANDEIROLA, -4) for k in range(4)),
              *((q, PANDEIROLA, -10) for q in contratempo)]
    batida(p[1], p[2], [(F(k), PANDEIROLA, -2 if k % 2 else -8) for k in range(4)] + [(F(0), BUMBO, -4), (F(2), BUMBO, -8)])
    batida(p[2], p[3], [(F(0), BUMBO, 0), (F(2), PANDEIROLA, -4), (F(3), PANDEIROLA, -10)])
    batida(p[3], p[4], passo)
    batida(p[4], p[5] - BARRA, [(F(1), PALMA, 2), (F(3), PALMA, 2)])
    batida(p[4] + 4 * BARRA, p[5] - BARRA, [(q, PALMA, -8) for q in (F(3, 2), F(7, 2))])
    batida(p[5], p[6], passo + [(F(k), PANDEIROLA, -6) for k in range(4)])
    batida(p[6], coda, galope)
    for t, n in ((p[3], 4), (p[5], 16), (p[6], 8), (coda + 8, 8)):  # rufos que chamam a parte seguinte
        bateria.poe([Som(t - F(n - k, 4), F(1, 4), CAIXA, -18 + 20 * k // n) for k in range(n)])
    bateria.poe([Som(t, F(2), PRATO, x) for t, x in ((p[2], -4), (p[3], 2), (p[5], 4), (p[6], 6), (coda, 4))])

    # o fecho alarga; depois do Ré preso, um acorde seco e o grito
    bateria.poe([Som(coda + q, F(1, 4), n, 4) for q, n in ((F(0), BUMBO), (F(2), BUMBO), (F(4), BUMBO), (F(5), BUMBO))])
    violao.poe([Som(coda + q, F(1), n, 4) for q, c in ((0, (52, 57, 61)), (2, (52, 57, 61)), (4, (50, 57, 62)), (5, (50, 57, 62))) for n in c])
    baixo.poe([Som(coda + 6, F(2), 38, 4)])
    bayan.poe([Som(coda + 6, F(2), n, 2) for n in (53, 57)])
    violino.poe([Som(coda + 6, F(2), 74, 2)])
    grito = coda + 8
    violao.poe([Som(grito, F(3, 2), n, 10) for n in (50, 57, 62, 65)])
    coro.poe([Som(grito, F(3, 4), n, 12) for n in (50, 57, 62)])
    bayan.poe([Som(grito, F(3, 4), n, 6) for n in (57, 62)])
    violino.poe([Som(grito, F(3, 4), 74, 6)])
    baixo.poe([Som(grito, F(2), 38, 8)])
    bateria.poe([Som(grito, F(2), PRATO, 10), Som(grito, F(1, 4), BUMBO, 10), Som(grito, F(1, 4), CAIXA, 8)])

    a.secao(0, "INTRO", "O contrabaixo marca")
    for k, (tipo, rotulo) in enumerate((("A", "Balalaica"), ("A", "Entra o bayan"), ("B", "Violino e coro"), ("A", "Agora com bateria"),
                                        ("BREAK", "Só palmas"), ("B", "Todos, mais depressa"), ("A", "Correria"))):
        a.secao(p[k], tipo, rotulo)
    a.secao(coda, "OUTRO", "Hei!")
    a.dinamica((0, 62), (p[0], 68), (p[1] - 1, 72), (p[1], 74), (p[2], 76), (p[2] + 28, 86), (p[3], 86), (p[4] - 1, 90), (p[4], 66), (p[5] - 4, 74),
               (p[5], 92), (p[6], 96), (coda, 102), (a.fim, 104))
    for k in range(7):
        a.frase(p[k], p[k] + 16, 7)
        a.frase(p[k] + 16, p[k] + 32, 7)
    for k, bpm in enumerate((132, 138, 138, 148, 150, 164, 176)):
        a.andamento(p[k], bpm)
    a.desliza(p[4] + 16, p[5] - 1, 164)
    a.desliza(p[6] + 8, coda - 1, 186)
    a.respira(p[2], 0.9)
    a.respira(p[3], 0.88)
    a.andamento(coda, 132)
    a.desliza(coda, coda + 6, 78)
    a.andamento(grito, 150)
    a.acorde_final(2.2)
    return a
