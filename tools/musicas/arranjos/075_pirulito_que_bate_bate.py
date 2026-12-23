"""Pirulito que Bate Bate, para xilofone, celesta, clarinete, cavaquinho e palmas. A brincadeira de bater as mãos, cada vez mais rápida.

A melodia e a cifra vêm das fontes. Quatro voltas: as palmas, o conjunto, a estrofe triste em sinos e a corrida, um tom acima.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, progressao
from levadas import BLOCO, CAIXA, CHIMBAL, PRATO, TRIANGULO, _passos, acordes, baixo, camada, dedilhado, segunda_voz, sem_choques

BARRA = F(2)
VOLTA = 8 * BARRA
TOM = 12  # em Dó, uma oitava acima, onde o xilofone estala
MAIOR = [0, 2, 4, 5, 7, 9, 11]
BUMBO, PALMA = 36, 39
# "bate, bate": a palma cai em cada "bate" e, no resto, alterna as duas mãos
PALMAS = [[(1, 2), (F(3, 2), -4)], [(0, 6), (F(1, 2), 6), (F(3, 2), -6)], [(1, 2), (F(3, 2), -4)], [(0, 6), (F(1, 2), 0), (1, 4)]]
PULA = _passos("X...x...", BUMBO, 0, -6) + _passos("..x...x.", CHIMBAL, 0, -8)
CORRE = _passos("X..xX...", BUMBO, 4, -4) + _passos("x.xxx.xx", CHIMBAL, 0, -10) + _passos("..X...Xx", CAIXA, -4, -12) + _passos("X..X..X.", BLOCO, -4)


def monta() -> Arranjo:
    f = Fonte("075-pirulito-que-bate-bate")
    a = Arranjo(75, "pirulito-que-bate-bate", "Pirulito que Bate Bate", "Pirulito que Bate Bate (Brazilian clapping song)", "brasil-infantil",
                tom=(0, False), formula=(2, 4), bpm=78, fonte=f,
                pais=("Brasil", "Brazil"),
                curiosidade="Apesar do ritmo alegre, a segunda estrofe é triste: conta que a menina amada já morreu.",
                curiosidade_en="Despite the cheerful beat, the second verse is sad: it says the beloved girl has died.")
    um = BARRA
    dois, triste, corre = um + VOLTA, um + 2 * VOLTA, um + 3 * VOLTA
    eco = corre + VOLTA
    a.fim = eco + 3 * BARRA

    a.faixa("MELODY", "xylophone", "Xilofone", reverb=0.18)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinete", nivel=0, pan=0.3, reverb=0.2)
    celesta = a.faixa("COUNTER", "celesta", "Celesta", nivel=-1, pan=-0.3, reverb=0.35)
    cavaco = a.faixa("HARMONY", "ukulele", "Cavaquinho", nivel=2, pan=-0.2)
    vibra = a.faixa("PAD", "vibraphone", "Vibrafone", nivel=4, pan=0.2, reverb=0.35)
    grave = a.faixa("BASS", "tuba", "Tuba", nivel=-1)
    palmas = a.faixa("DRUMS", "kit-acoustic", "Palmas, bloco, chimbal, bumbo e caixa", nivel=0)

    meia = F(1, 2)
    voltas = []
    for t, passo in ((um, 0), (dois, 0), (triste, 0), (corre, 2)):
        voltas.append(a.melodia(0, f.compasso(8) + 1, t - meia, transpoe=TOM + passo))
    canto = [s for v in voltas for s in v]
    # despedida: "gosta dela sou eu", devagar
    canto += a.melodia(f.compasso(7), f.compasso(8) + 1, eco, transpoe=TOM + 2)
    a.fermata(F(3))

    escrita = "C | F | G7 | C | C | F | G7 | C"
    harmonia = a.acordes(progressao("C", BARRA))
    harmonia += a.acordes(progressao(escrita, BARRA), um)
    harmonia += a.acordes(progressao("C | F | Dm G7 | C E7 | Am | F | G7 | C E7", BARRA), dois)
    harmonia += a.acordes(progressao("Am | F | Dm G7 | Em | Am | F Dm | G7 | C A7", BARRA), triste)
    harmonia += a.acordes(progressao("D | G | Em7 A7 | D F#7 | Bm | G Em7 | A7 | D | A7 | D | D", BARRA), corre)

    grave.poe(baixo("marcha", harmonia, dois, triste, (33, 50)))
    grave.poe([Som(t, BARRA, n, -8) for t, n in zip((triste + k * BARRA for k in range(7)), (45, 41, 38, 40, 45, 41, 43))])
    grave.poe([Som(triste + 7 * BARRA, F(1), 36, -6), Som(triste + 7 * BARRA + 1, F(1), 45, 2)])
    grave.poe(baixo("maxixe", harmonia, corre, eco + BARRA, (33, 50)))
    contratempo = [(F(1, 2), F(1, 4), -4), (F(3, 2), F(1, 4), -6)]
    cavaco.poe(sem_choques(acordes("marcha", harmonia, um + 4 * BARRA, dois, (60, 74), canto, ritmo=contratempo), canto))
    cavaco.poe(sem_choques(acordes("marcha", harmonia, dois, triste, (60, 76), canto), canto))
    cavaco.poe(sem_choques(acordes("samba", harmonia, corre, eco, (60, 76), canto), canto))
    clarinete.poe(segunda_voz(voltas[1], harmonia, MAIOR))
    corrida = segunda_voz(voltas[3], harmonia, [(n + 2) % 12 for n in MAIOR])
    # a anacruse cai no Lá com sétima: Dó sustenido, e não Ré
    clarinete.poe([replace(s, altura=s.altura - 1) if s.inicio == corre - meia and s.altura % 12 == 2 else s for s in corrida])
    # a estrofe triste: o vibrafone segura os acordes e a celesta pinga por cima
    vibra.poe(sem_choques(camada(harmonia, triste, corre, (53, 70)), canto))
    gotas = [(F(1, 2), F(1), 1, 0), (F(1), F(1), 2, -2), (F(3, 2), F(1), 3, -4)]
    celesta.poe(dedilhado("marcha", harmonia, triste, corre, (76, 93), None, gotas, BARRA))
    celesta.poe([s for s in voltas[3] if s.duracao >= F(1, 2)], transpoe=12)

    for k in range(24):
        compasso, inicio = k % 4, um + k * BARRA
        if inicio >= triste:
            inicio += VOLTA
        palmas.poe([Som(inicio + q, F(1, 4), PALMA, x + (4 if inicio < dois else 0)) for q, x in PALMAS[compasso]])
    palmas.poe([Som(F(k, 2), F(1, 4), PALMA if k % 2 else BLOCO, 4 if k % 2 else 0) for k in range(3)])

    def bate(desenho: list, de: F, ate: F) -> None:
        t = de
        while t < ate:
            palmas.poe([Som(t + q, F(1, 4), p, x) for q, p, x in desenho])
            t += BARRA
    palmas.poe([Som(um + F(k), F(1, 4), BLOCO, -4 if k % 2 else 2) for k in range(16)])
    bate(PULA, dois, triste)
    palmas.poe([Som(triste + k * BARRA, F(1), TRIANGULO, -10) for k in range(7)])
    palmas.poe([Som(corre - 1 + F(k, 4), F(1, 4), CAIXA, -12 + 4 * k) for k in range(4)])
    palmas.poe([Som(corre, F(1), PRATO, -6)])
    bate(CORRE, corre, eco)

    ultimo = eco + BARRA
    cavaco.poe([Som(ultimo + F(k, 24), a.fim - ultimo - 1, n, 2) for k, n in enumerate((62, 66, 69))])
    vibra.poe([Som(ultimo, a.fim - ultimo, n) for n in (57, 62, 66)])
    celesta.poe([Som(ultimo + F(k + 1, 4), F(1), n, -k) for k, n in enumerate((81, 86, 90, 93))])
    clarinete.poe(segunda_voz([s for s in canto if eco <= s.inicio < ultimo], harmonia, [(n + 2) % 12 for n in MAIOR]))
    clarinete.poe([Som(ultimo, F(3), 69)])
    grave.poe([Som(ultimo, F(3), 38)])
    # duas palmas para fechar
    palmas.poe([Som(ultimo + q, F(1, 4), PALMA, 2) for q in (F(0), F(3), F(7, 2))])

    a.secao(0, "INTRO", "Palmas")
    a.secao(um, "A", "O xilofone e as mãos")
    a.secao(dois, "A", "Entra o conjunto")
    a.secao(triste, "B", "A estrofe triste")
    a.secao(corre, "C", "Correndo, um tom acima")
    a.secao(eco, "OUTRO", "Sou eu")
    a.tom(corre, 2, False)
    a.dinamica((0, 66), (um, 70), (dois - 1, 74), (dois - 1, 78), (triste - 1, 84), (triste - 1, 60), (triste + 10, 66), (corre - 1, 62),
               (corre - 1, 86), (eco - 2, 98), (eco, 84), (a.fim, 72))
    for t in (um, dois, triste, corre):
        a.frase(t - meia, t + 7 + meia, 6)
        a.frase(t + 7 + meia, t + 15 + meia, 7)
    a.andamento(dois, 86)
    a.respira(triste, 0.82)
    a.andamento(triste, 72)
    a.respira(corre, 0.85)
    a.andamento(corre, 100)
    a.desliza(corre + 8, eco - 2, 108)
    a.andamento(eco, 84)
    a.desliza(eco, ultimo, 62)
    return a
