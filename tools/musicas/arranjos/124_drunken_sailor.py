"""Drunken Sailor, para sanfona e uma tripulação que vai chegando: violoncelo, rabeca, flauta de lata, coro, violão e pés no convés.

A melodia vem da fonte, com estrofe e refrão em cada volta. A cada volta entra mais uma voz; na quinta ficam só coro, sanfona
e palmas, bem pesados, e a última acelera um tom acima.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, corta, move, progressao, toca
from levadas import BUMBO, CAIXA, CHIMBAL, PRATO, acordes, baixo, camada, segunda_voz, sem_choques

BARRA = F(4)
VOLTA = 8 * BARRA
REFRAO = 4 * BARRA
MEIA, QUARTO = F(1, 2), F(1, 4)
PALMA, PANDEIROLA, TOM_GRAVE, SINO = 39, 54, 41, 56
DORICO = [2, 4, 5, 7, 9, 11, 0]
# o mesmo galope da letra ("what shall we do with a"): colcheia e duas semicolcheias
GALOPE = [(F(k) + q, d, x - k % 2 * 2) for k in range(4) for q, d, x in ((MEIA, QUARTO, 0), (F(3, 4), F(1, 5), -6))]
FLAUTA = ("86:3/2 88:1/2 89:1 86:1  84:3/2 86:1/2 88:1 84:1  89:1 88:1/2 86:1/2 83:1 86:1  84:1/2 81:1/2 83:1/2 84:1/2 86:2  "
          "89:1 86:1/2 89:1/2 93:1 89:1  91:1 88:1/2 84:1/2 88:1 91:1  93:1 89:1 91:1/2 89:1/2 86:1  88:1 84:1 86:2")


def frase(texto: str, em: F, forca: int = 0) -> list[Som]:
    """"60:1 -:1/2 62:1/2" vira notas em sequência (altura MIDI : duração); o traço é pausa."""
    sons, t = [], F(em)
    for peca in texto.split():
        altura, dura = peca.split(":")
        if altura != "-":
            sons.append(Som(t, F(dura), int(altura), forca))
        t += F(dura)
    return sons


def monta() -> Arranjo:
    f = Fonte("124-drunken-sailor")
    a = Arranjo(124, "drunken-sailor", "Drunken Sailor", "Drunken Sailor", "mundo", tom=(2, True), formula=(4, 4), bpm=104, fonte=f,
                ano="1839",
                curiosidade="Marinheiros a cantavam para puxar cabos juntos. O registro mais antigo é de uma viagem de baleeiro, em 1839.",
                curiosidade_en="Sailors sang it while hauling ropes together. The oldest record is from a whaling voyage in 1839.")
    v = [2 * BARRA + k * VOLTA for k in range(6)]
    coda = v[5] + VOLTA
    a.fim = coda + 2 * BARRA
    a.faixa("MELODY", "accordion", "Sanfona", reverb=0.18)
    marujos = a.faixa("COUNTER", "cello", "Violoncelo, os marujos", nivel=2, pan=-0.2, reverb=0.2)
    rabeca = a.faixa("COUNTER", "violin", "Rabeca", nivel=0, pan=0.35, reverb=0.2)
    flauta = a.faixa("COUNTER", "flute", "Flauta de lata", nivel=-1, pan=-0.4, reverb=0.25)
    coro = a.faixa("PAD", "synth-choir", "Coro da tripulação", nivel=4, reverb=0.35)
    violao = a.faixa("HARMONY", "guitar", "Violão", nivel=2, pan=0.15)
    grave = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=0)
    conves = a.faixa("DRUMS", "kit-acoustic", "Pés no convés, palmas e sino", nivel=-3, reverb=0.2)

    # quem puxa o canto começa na altura escrita, sozinho; com a tripulação, a sanfona sobe uma oitava
    oitavas = [0, 12, 12, 12, 0, 14]
    voltas = [a.melodia(0, VOLTA, v[k], 1, transpoe=oitavas[k]) for k in range(6)]
    fecho = a.melodia(28, 32, coda, 1, transpoe=14)
    a.fermata(F(5))
    canto = [s for x in voltas for s in x] + fecho

    simples = " | ".join(["Dm | C | Dm | C Dm"] * 2)
    clara = " | ".join(["Dm | C | F G | Am Dm"] * 2)
    harmonia = a.acordes(progressao("Dm | Dm", BARRA))
    for k in (0, 1, 2, 4):
        harmonia += a.acordes(progressao(simples if k != 2 else "Dm | C | Dm | C Dm | Dm | C | F | C Dm", BARRA), v[k])
    harmonia += a.acordes(progressao(clara, BARRA), v[3])
    harmonia += a.acordes([(t, c.transpoe(2)) for t, c in progressao(clara, BARRA)], v[5])
    harmonia += a.acordes(progressao("Bm Em | Em", BARRA), coda)
    harmonia.sort(key=lambda x: x[0])

    # contrabaixo: nota presa enquanto o canto está só, depois tônica e quinta
    grave.poe([Som(v[0] - 2 * BARRA, 2 * BARRA, 38, -6)])
    grave.poe(baixo("hino", harmonia, v[0] + REFRAO, v[1], (33, 47), so_tonica=True), forca=-4)
    grave.poe(toca(baixo("hino", harmonia, v[1], v[4], (33, 47)), 0.7))
    grave.poe(baixo("hino", harmonia, v[4], v[4] + REFRAO, (33, 47), so_tonica=True), forca=-4)
    grave.poe(toca(baixo("marcha", harmonia, v[4] + REFRAO, coda, (33, 47)), 0.9))
    grave.poe(baixo("hino", harmonia, coda, coda + BARRA, (33, 47), so_tonica=True) + [Som(coda + BARRA, BARRA, 40)])
    violao.poe(sem_choques(acordes("hino", harmonia, v[1], v[4], (50, 65), canto, ritmo=GALOPE), canto))
    violao.poe(sem_choques(acordes("hino", harmonia, v[5], coda, (52, 67), canto, ritmo=GALOPE), canto))

    # os marujos dobram o canto na oitava grave; a rabeca faz a segunda voz; a flauta passa por cima
    marujos.poe([Som(F(0), 2 * BARRA, 50, -8), Som(BARRA, BARRA, 57, -8)])
    marujos.poe([Som(s.inicio, s.duracao, s.altura - 12) for s in corta(voltas[1], v[1], v[2])])
    marujos.poe([Som(s.inicio, s.duracao, s.altura - 12) for s in corta(voltas[2], v[2] + REFRAO, v[3])])
    marujos.poe(frase("50:3 53:1  48:3 52:1  53:2 55:2  57:2 50:2  50:1 53:1 57:2  52:1 55:1 60:2  57:2 59:2  57:1 52:1 50:2", v[3]))
    marujos.poe([Som(s.inicio, s.duracao, s.altura - 14) for s in corta(voltas[5], v[5], coda) + fecho[:-1]], transpoe=2)
    rabeca.poe(segunda_voz(voltas[2], harmonia, DORICO))
    rabeca.poe(segunda_voz(corta(voltas[3], v[3] + REFRAO, v[4]), harmonia, DORICO, 5))
    escala_nova = [(n + 2) % 12 for n in DORICO]
    rabeca.poe(segunda_voz(voltas[5] + fecho[:-1], harmonia, escala_nova))
    flauta.poe(frase(FLAUTA, v[3]))
    flauta.poe(move(corta(frase(FLAUTA, F(0)), F(0), VOLTA), v[5], 2))

    # coro: notas longas nos refrãos; na quinta volta ele carrega a harmonia sozinho
    coro.poe(camada(harmonia, v[1] + REFRAO, v[2], (50, 65)), forca=-6)
    coro.poe(camada(harmonia, v[2] + REFRAO, v[3], (50, 65)), forca=-4)
    coro.poe(camada(harmonia, v[3] + REFRAO, v[4], (50, 67)), forca=-2)
    puxa = [(F(0), F(3, 2), 2), (F(2), F(3, 2), 0)]
    coro.poe(sem_choques(acordes("hino", harmonia, v[4], v[4] + REFRAO, (45, 60), None, 4, puxa), voltas[4]), forca=2)
    coro.poe(sem_choques(acordes("hino", harmonia, v[4] + REFRAO, v[5], (48, 65), None, 4, puxa), voltas[4]), forca=4)
    coro.poe(sem_choques(camada(harmonia, v[5], coda + BARRA, (52, 69), 4), canto))

    # convés: pé nos tempos fortes, palma nos fracos, caixa e pandeirola quando a tripulação cresce
    def batida(de: F, ate: F, pecas: list[tuple]) -> None:
        for k in range(int((ate - de) / BARRA)):
            conves.poe([Som(de + k * BARRA + q, QUARTO, p, x) for q, p, x in pecas])
    pe = [(F(0), BUMBO, 2), (F(2), BUMBO, 0)]
    fundo = [(F(0), TOM_GRAVE, 0), (F(2), TOM_GRAVE, -4)]
    palmas = [(F(1), PALMA, 0), (F(3), PALMA, 0)]
    caixa = [(k + q, CAIXA, x) for k in range(4) for q, x in ((F(0), -6 if k % 2 == 0 else 0), (MEIA, -14), (F(3, 4), -12))]
    pandeirola = [(F(k, 2), PANDEIROLA, -10 if k % 2 == 0 else -4) for k in range(8)]
    conves.poe([Som(q, F(1), SINO, x) for q, x in ((F(0), 2), (MEIA, -2), (F(2), 2), (F(5, 2), -2))])  # o sino de bordo
    batida(BARRA, v[1], pe)
    batida(v[0] + REFRAO, v[1], palmas)
    batida(v[1], v[2], pe + palmas + [(F(k) + MEIA, CHIMBAL, -10) for k in range(4)])
    batida(v[2], v[4] - BARRA, pe + caixa)
    batida(v[3], v[4] - BARRA, pandeirola)
    batida(v[4] - BARRA, v[4], pe)
    batida(v[4], v[5], pe + fundo + palmas)
    batida(v[4] + REFRAO, v[5] - BARRA, [(F(k, 2), PALMA, -8) for k in (1, 5)])
    conves.poe([Som(v[5] - 2 + F(k, 4), QUARTO, CAIXA, -14 + 2 * k) for k in range(8)])
    batida(v[5], coda, pe + caixa + pandeirola + palmas)
    batida(coda, coda + BARRA, pe)
    conves.poe([Som(t, F(2), PRATO, x) for t, x in ((v[3], -6), (v[5], 2), (v[5] + REFRAO, 0), (coda + BARRA, 2))])

    ultimo = coda + BARRA
    violao.poe([Som(ultimo + F(k, 12), BARRA - F(k, 12), n, 4) for k, n in enumerate((40, 47, 52, 55, 59, 64))])
    violao.poe(sem_choques(acordes("hino", harmonia, coda, ultimo, (52, 64), canto, ritmo=[(0, 2, 0), (2, 2, 0)]), canto))
    coro.poe([Som(ultimo, BARRA, n, 4) for n in (52, 59, 64, 67)])
    marujos.poe([Som(ultimo, BARRA, 52, 2)])
    rabeca.poe([Som(ultimo, BARRA, 71, 0)])
    flauta.poe([Som(ultimo, BARRA, 88, -4)])
    conves.poe([Som(ultimo, QUARTO, BUMBO, 6), Som(ultimo, QUARTO, TOM_GRAVE, 6)])

    a.secao(0, "INTRO", "Sino de bordo")
    a.secao(v[0], "A", "Um puxa o canto")
    a.secao(v[0] + REFRAO, "B", "Refrão, com palmas")
    a.secao(v[1], "A", "Chegam os marujos")
    a.secao(v[2], "A", "Chega a rabeca")
    a.secao(v[3], "A", "Chega a flauta de lata")
    a.secao(v[4], "BREAK", "Só vozes, pés e palmas")
    a.secao(v[5], "C", "Todos a bordo, um tom acima")
    a.secao(coda, "OUTRO", "Early in the morning")
    a.tom(v[5], 4, True)
    a.dinamica((0, 62), (v[0], 66), (v[1] - 2, 72), (v[1], 74), (v[2] - 2, 80), (v[2], 82), (v[3], 86), (v[4] - 4, 92), (v[4] - 2, 84), (v[4], 72),
               (v[4] + REFRAO, 78), (v[5] - 2, 92), (v[5], 98), (coda - 2, 104), (coda, 102), (a.fim, 92))
    for t in v:
        for k in range(4):
            a.frase(t + 8 * k, t + 8 * k + 8, 7)
    a.desliza(v[0], v[1], 109)
    a.desliza(v[1], v[2], 113)
    a.desliza(v[2], v[4] - 4, 120)
    a.desliza(v[4] - 4, v[4] - 1, 100)
    a.andamento(v[4], 98)
    a.desliza(v[4] + REFRAO, v[5] - 1, 124)
    a.andamento(v[5], 128)
    a.desliza(v[5], coda, 136)
    a.desliza(coda, ultimo, 84)
    return a
