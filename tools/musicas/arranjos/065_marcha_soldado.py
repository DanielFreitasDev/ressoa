"""Marcha Soldado, para banda de rua: pife, trompete, trombone, trompa, lira, tuba e tambores. A banda chega, passa e vai embora.

A melodia vem da fonte e as cifras do começo, do álbum que serviu de conferência; toques, contracantos e tambores são deste arranjo.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, cifra, progressao, toca
from levadas import BUMBO, CAIXA, PRATO, acordes, baixo, contracanto, segunda_voz, sem_choques

BARRA = F(2)
ESTROFE = 8 * BARRA
TOM = 5  # a fonte está em Dó; em Fá o pife canta mais alto
FA_MAIOR = [5, 7, 9, 10, 0, 2, 4]
SIMPLES = "C | C | C | G7 | G7 | G7 | G7 | C"
FOGO = "Em | Am | Em | G7 | Dm | C/G | G7 | Am"
CHEIA = "C | Am | C/E | G7 | Dm7 | C/G | G7 | C"

# o trombone responde nas notas longas do pife: (altura, duração)
CONTRACANTO = [(57, 1), (60, 1), (65, 1.5), (62, 0.5), (60, 2), (58, 1), (55, 0.5), (58, 0.5), (64, 1), (60, 1), (58, 1), (55, 1),
               (60, 0.5), (62, 0.5), (64, 0.5), (60, 0.5), (65, 1), (60, 1),
               (57, 1), (60, 1), (62, 1.5), (60, 0.5), (57, 1), (60, 1), (64, 1), (62, 0.5), (60, 0.5), (62, 1), (65, 1), (69, 1), (65, 1),
               (64, 0.5), (62, 0.5), (60, 0.5), (58, 0.5), (57, 2)]


def em_fila(t: F, notas: list[tuple]) -> list[Som]:
    """Notas uma depois da outra, a partir de `t`."""
    saida = []
    for altura, dura in notas:
        saida.append(Som(t, F(dura), altura))
        t += F(dura)
    return saida


def caixa(t: F, *compassos: str) -> list[Som]:
    """Toques de semicolcheia: X forte, o médio, x fraco; r é um rufo curto."""
    saida = []
    for c, texto in enumerate(compassos):
        for k, s in enumerate(texto):
            inicio = t + c * BARRA + F(k, 4)
            if s == "r":
                saida += [Som(inicio, F(1, 8), CAIXA, -8), Som(inicio + F(1, 8), F(1, 8), CAIXA, -6)]
            elif s in "Xox":
                saida.append(Som(inicio, F(1, 4), CAIXA, {"X": 4, "o": -4, "x": -12}[s]))
    return saida


def monta() -> Arranjo:
    f = Fonte("065-marcha-soldado")
    a = Arranjo(65, "marcha-soldado", "Marcha Soldado", "Marcha Soldado (March, Soldier)", "brasil-infantil",
                tom=(5, False), formula=(2, 4), bpm=112, fonte=f,
                pais=("Brasil", "Brazil"),
                curiosidade="Em 1927, o compositor Luciano Gallet já tinha no catálogo uma peça chamada “Marcha, soldado”.",
                curiosidade_en="In 1927, the composer Luciano Gallet already had a piece called “Marcha, soldado” in his catalogue.")
    um = 4 * BARRA
    dois, fogo = um + ESTROFE, um + 2 * ESTROFE
    chamada = fogo + ESTROFE
    tres = chamada + 2 * BARRA
    quatro, longe = tres + ESTROFE, tres + 2 * ESTROFE
    a.fim = longe + 6 * BARRA
    a.faixa("MELODY", "flute", "Pife", reverb=0.18)
    trompete = a.faixa("COUNTER", "trumpet", "Trompete", nivel=-1, pan=0.25, reverb=0.2)
    trombone = a.faixa("COUNTER", "trombone", "Trombone", nivel=-3, pan=-0.3, reverb=0.2)
    lira = a.faixa("COUNTER", "glockenspiel", "Lira", nivel=-9, pan=0.4, reverb=0.25)
    trompa = a.faixa("HARMONY", "horn", "Trompas", nivel=2, pan=-0.2, reverb=0.2)
    tuba = a.faixa("BASS", "tuba", "Tuba", nivel=1)
    tambores = a.faixa("DRUMS", "kit-orchestra", "Caixa, bumbo e pratos", nivel=-1)

    alto = 12 + TOM
    canto_1 = a.melodia(0, 32, um, transpoe=alto)
    canto_2 = a.melodia(16, 32, fogo, transpoe=alto)
    canto_3 = a.melodia(0, 32, tres, transpoe=alto)
    canto_4 = a.melodia(24, 32, longe, transpoe=alto)
    a.fermata(F(4))
    tudo = canto_1 + canto_2 + canto_3 + canto_4

    def em_fa(texto: str) -> list:
        return [(t, c.transpoe(TOM)) for t, c in progressao(texto, BARRA)]

    harmonia = a.acordes([(F(0), cifra("F"))])
    harmonia += a.acordes(em_fa(f"{SIMPLES} | {SIMPLES}"), um) + a.acordes(em_fa(FOGO), fogo)
    harmonia += a.acordes(em_fa("G7 | G7"), chamada)
    harmonia += a.acordes(em_fa(f"{SIMPLES} | {CHEIA}"), tres) + a.acordes(em_fa("G7 | G7 | G7 | C | C | C"), longe)

    # os tambores chamam, o trompete responde
    chama = "X.xoX.xo", "X.xoXrr."
    marcha = "X.xoX.xo", "X.xoX.oo", "X.xoX.xo", "X.xoXrrr"
    tambores.poe(caixa(F(0), *chama, *chama))
    tambores.poe([Som(F(k), F(1, 2), BUMBO, 2 if k % 2 == 0 else -6) for k in range(8)])
    toque = [(0, F(1, 2), 65), (F(1, 2), F(1, 4), 65), (F(3, 4), F(1, 4), 65), (1, F(1, 2), 69), (F(3, 2), F(1, 2), 65), (2, F(3, 2), 72)]
    trompete.poe([Som(4 + t, d, n) for t, d, n in toque])

    # primeira e segunda estrofes: a banda vai se juntando
    for t in (um, dois):
        tambores.poe(caixa(t, *marcha, *marcha))
        tambores.poe([Som(t + k, F(1, 2), BUMBO, 2 if k % 2 == 0 else -8) for k in range(16)])
    tuba.poe(toca(baixo("marcha", harmonia, um, fogo, (33, 48)), 0.8))
    trompa.poe(sem_choques(acordes("marcha", harmonia, dois, fogo, (53, 70), tudo), tudo))
    lira.poe([s for s in canto_1 if s.inicio >= dois and s.inicio % 1 == 0], transpoe=12)

    # o quartel pegou fogo: rufo que cresce, sino de alarme e a harmonia escurece
    tambores.poe([Som(fogo + F(k, 8), F(1, 8), CAIXA, -26 + k // 8 + (4 if k % 8 == 0 else 0)) for k in range(int(ESTROFE) * 8)])
    tambores.poe([Som(fogo + k * BARRA, F(1, 2), BUMBO, 2) for k in range(8)])
    lira.poe([Som(fogo + k * BARRA + q, F(1, 2), n, 4) for k in range(8) for q, n in ((F(1, 2), 96), (F(3, 2), 93))])
    tuba.poe([replace(s, duracao=F(7, 4)) for s in baixo("marcha", harmonia, fogo, chamada, (33, 48)) if s.inicio % 2 == 0])
    trombone.poe(contracanto(harmonia, fogo, chamada, (50, 67), canto_2))
    trompa.poe(sem_choques(acordes("marcha", harmonia, fogo, chamada, (55, 70), tudo, 2, [(1, F(1), 0)]), tudo))

    # chamada: a banda se arruma de novo
    tambores.poe(caixa(chamada, "X.X.Xrrr", "rrrrrrrr"), forca=2)
    tambores.poe([Som(chamada + t, F(1, 2), BUMBO, 4) for t in (0, 1, 2, 3)])
    sinal = [(0, F(1, 2), 67), (F(1, 2), F(1, 4), 67), (F(3, 4), F(1, 4), 67), (1, F(1, 2), 72), (F(3, 2), F(1, 2), 67), (2, F(1), 76), (3, F(3, 4), 79)]
    trompete.poe([Som(chamada + t, d, n, 4) for t, d, n in sinal])
    tuba.poe([Som(chamada + t, F(1, 2), n) for t, n in ((0, 36), (1, 43), (2, 36), (3, 40))])

    # a banda inteira passa pela janela
    for t in (tres, quatro):
        tambores.poe(caixa(t, *marcha, *marcha), forca=2)
        tambores.poe([Som(t + k, F(1, 2), BUMBO, 4 if k % 2 == 0 else -6) for k in range(16)])
        tambores.poe([Som(t, F(2), PRATO, 2)])
    tambores.poe([Som(quatro + k * BARRA, F(1), PRATO, -6) for k in (2, 4, 6)])
    tuba.poe(toca(baixo("marcha", harmonia, tres, longe, (33, 48)), 0.85))
    trompa.poe(sem_choques(acordes("marcha", harmonia, tres, longe, (53, 70), tudo), tudo))
    trompete.poe(segunda_voz([s for s in canto_3 if s.inicio < quatro], harmonia, FA_MAIOR, 5))
    trompete.poe([s for s in canto_3 if s.inicio >= quatro], transpoe=-12, forca=2)
    trombone.poe(sem_choques(em_fila(tres, CONTRACANTO), tudo))
    lira.poe([s for s in canto_3 if s.inicio >= quatro], transpoe=12)

    # a banda some na esquina
    tambores.poe(caixa(longe, *marcha[:3], "X.xoX.o.", "X...x...", "x......."), forca=-6)
    tambores.poe([Som(longe + k, F(1, 2), BUMBO, -4 if k % 2 == 0 else -12) for k in range(9)])
    ultimo = longe + 4 * BARRA
    tuba.poe(toca(baixo("marcha", harmonia, longe, ultimo, (33, 48)), 0.7))
    tuba.poe([Som(ultimo, F(3), 41, -4)])
    trompa.poe([Som(ultimo, F(3), n, 8) for n in (57, 60, 65)])
    lira.poe([Som(ultimo + 2, F(2), 89, 14), Som(ultimo + 2, F(2), 93, 11)])

    a.secao(0, "INTRO", "Os tambores chamam")
    a.secao(um, "A", "O pife na frente")
    a.secao(dois, "A", "Chegam as trompas")
    a.secao(fogo, "B", "O quartel pegou fogo")
    a.secao(chamada, "BRIDGE", "Toque de reunir")
    a.secao(tres, "C", "A banda inteira")
    a.secao(quatro, "C", "Acode a bandeira")
    a.secao(longe, "OUTRO", "A banda some na esquina")
    a.dinamica((0, 66), (um, 72), (dois, 76), (fogo, 78), (fogo, 68), (chamada, 82), (tres, 88), (quatro, 92), (longe, 98), (longe, 70), (ultimo, 50), (a.fim, 38))
    for t in (um, tres):
        for x, y in ((0, 8), (8, 15), (15, 24), (24, 32)):
            a.frase(t + x, t + y, 6)
    a.frase(fogo, fogo + 8, 6)
    a.frase(fogo + 8, chamada, 6)
    a.frase(longe, ultimo, 4)
    a.respira(tres, 0.92)
    a.desliza(longe + 4, a.fim, 88)
    return a
