"""Oh! Susanna, para rabeca, banjo (cavaquinho), violão, sanfona, contrabaixo e palmas. Baile de estrada com uma pausa na sala.

A canção inteira, estrofe e refrão, vem da edição alemã (b.ly). No meio, a estrofe volta lenta com o acompanhamento de piano
da edição francesa (a.ly), passado para violão e contrabaixo. Depois o baile recomeça um tom acima.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, corta, inferior, progressao, toca
from levadas import ARO, BUMBO, CAIXA, CHIMBAL, PRATO, acordes, baixo, camada, dedilhado, segunda_voz, sem_choques

BARRA = F(4)
MEIA, QUARTO = F(1, 2), F(1, 4)
PALMA, PANDEIROLA = 39, 54
SOL_MAIOR = [7, 9, 11, 0, 2, 4, 6]
LA_MAIOR = [9, 11, 1, 2, 4, 6, 8]
ROLO = [(F(k, 2), F(3, 4), i, 2 if k in (0, 3, 6) else -4) for k, i in enumerate([0, 1, 3, 1, 2, 3, 1, 3])]  # polegar em 1, 2-e e 4
CHACOALHA = [(1, F(2, 5), 0), (3, F(2, 5), -2)]


def frase(texto: str, em: F, forca: int = 0) -> list[Som]:
    """"60:1 -:1/2 62:1/2" vira notas em sequência (altura MIDI : duração); o traço é pausa."""
    sons, t = [], F(em)
    for peca in texto.split():
        altura, dura = peca.split(":")
        if altura != "-":
            sons.append(Som(t, F(dura), int(altura), forca))
        t += F(dura)
    return sons


# respostas da sanfona nas notas longas do canto, nos compassos 4 e 8 da estrofe
NO_RE = "-:1 62:1/2 64:1/2 66:1/2 69:1/2 72:1"
NO_SOL = "-:1 71:1/2 69:1/2 67:1/2 64:1/2 62:1"


def monta() -> Arranjo:
    fa, fb = Fonte("121-oh-susanna"), Fonte("121-oh-susanna", "b.ly")
    a = Arranjo(121, "oh-susanna", "Oh! Susanna", "Oh! Susanna", "mundo", tom=(7, False), formula=(4, 4), bpm=186, fonte=fa,
                compositor="Stephen Foster", ano="1848",
                curiosidade="Foster ganhou só 100 dólares pela canção, que vendeu mais de 100 mil cópias da partitura.",
                curiosidade_en="Foster earned just 100 dollars from the song, which sold more than 100,000 copies of sheet music.")
    um, dois = 4 * BARRA, 20 * BARRA
    sala = 36 * BARRA
    tres = sala + 32  # 16 compassos de 2/4
    ultimo_refrao = tres + 16 * BARRA
    coda = ultimo_refrao + 8 * BARRA
    fim_do_canto = coda + BARRA
    a.fim = coda + 3 * BARRA
    a.formula(sala, 2, 4)
    a.formula(tres, 4, 4)
    REFRAO = 8 * BARRA  # onde o refrão começa dentro de cada volta

    a.faixa("MELODY", "violin", "Rabeca", reverb=0.18)
    sanfona = a.faixa("COUNTER", "accordion", "Sanfona", nivel=0, pan=0.3, reverb=0.18)
    segunda = a.faixa("COUNTER", "violin", "Segunda rabeca", nivel=-2, pan=-0.35, reverb=0.2)
    banjo = a.faixa("ARPEGGIO", "ukulele", "Banjo", nivel=4, pan=-0.25)
    violao = a.faixa("HARMONY", "guitar", "Violão", nivel=2, pan=0.2)
    grave = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=0)
    pes = a.faixa("DRUMS", "kit-acoustic", "Pés, palmas, caixa e pandeirola", nivel=-5)

    # no baile a rabeca toca uma oitava acima, por cima do banjo; na sala, na altura escrita. b.ly começa com um tempo de anacruse; a.ly, com meio
    voz = 1
    primeira = a.melodia(0, 64, um - 1, voz, transpoe=12, fonte=fb)
    segunda_volta = a.melodia(0, 64, dois - 1, voz, transpoe=12, fonte=fb)
    lenta = a.melodia(0, fa.fim, sala - MEIA)
    terceira = a.melodia(0, 64, tres - 1, voz, transpoe=14, fonte=fb)
    refrao_final = a.melodia(33, 64, ultimo_refrao, voz, transpoe=14, fonte=fb)
    fecho = a.melodia(57, 64, coda, voz, transpoe=14, fonte=fb)
    a.fermata(F(8))
    canto = primeira + segunda_volta + lenta + terceira + refrao_final + fecho

    harmonia = a.acordes(progressao("G | G | G | D7", BARRA))
    harmonia += a.acordes(progressao("G | G | G | D7 | G | G | G D7 | G | C | C | G | D7 | G | G | G D7 | G", BARRA), um)
    harmonia += a.acordes(progressao("G | Em | G | A7 D7 | G | Em | G D7 | G G7 | C | Am | G/B | A7 D7 | G | Em | G D7 | G", BARRA), dois)
    direita, esquerda = fa.le(F(0), fa.fim, 1), fa.le(F(0), fa.fim, 2)
    a.acordes(acordes_das_notas(direita + esquerda, MEIA, fa.fim - 1, F(1)), sala - MEIA)
    danca = a.acordes(progressao("A | A | A | E7 | A | A/C# | A E7 | A A7 | D | D | A | E7 | A | F#m | A E7 | A A7", BARRA), tres)
    danca += a.acordes(progressao("D | Bm | A/C# | B7 E7 | A | F#m | A/E E7 | A", BARRA), ultimo_refrao)
    danca += a.acordes(progressao("A/E E7 | A | A", BARRA), coda)

    # o baile
    for h, de, ate in ((harmonia, F(0), sala), (danca, tres, fim_do_canto)):
        banjo.poe(sem_choques(dedilhado("hino", h, de, ate, (57, 72), canto, ROLO), canto))
        violao.poe(sem_choques(acordes("hino", h, max(de, um), ate, (50, 64), canto, ritmo=CHACOALHA), canto))
        grave.poe(toca(baixo("hino", h, max(de, um), ate, (33, 47)), 0.5))
    # a sala: o piano da edição francesa
    violao.poe([s for s in toca(direita, 0.9) if s.inicio < tres - 1 - (sala - MEIA)], sala - MEIA)  # o último tempo já é a anacruse em Lá
    grave.poe(inferior(esquerda), sala - MEIA, forca=-4)
    segunda.poe(corta(segunda_voz(lenta, a.harmonia, SOL_MAIOR), sala + 15, tres - 1), forca=-4)

    sanfona.poe(segunda_voz(corta(primeira, um + REFRAO, dois), harmonia, SOL_MAIOR))
    for k in (0, 4):
        sanfona.poe(camada(harmonia, dois + k * BARRA, dois + (k + 3) * BARRA, (59, 71), 2), forca=-6)
    sanfona.poe(frase(NO_RE, dois + 3 * BARRA) + frase(NO_SOL, dois + 7 * BARRA) + frase(NO_RE, dois + 11 * BARRA))
    refrao = segunda_voz(corta(segunda_volta, dois + REFRAO, sala), harmonia, SOL_MAIOR, 8)
    # c. 32: o Dó sustenido do Lá com sétima cede ao Dó natural quando o acorde vira Ré com sétima
    vira = dois + 11 * BARRA
    refrao = [replace(s, duracao=F(2)) if s.inicio == vira and s.duracao > 2 else s for s in refrao]
    segunda.poe(refrao + [Som(vira + 2, F(3, 4), 72)])
    sanfona.poe(camada(harmonia, dois + 12 * BARRA, sala, (57, 67), 2), forca=-4)
    segunda.poe(segunda_voz(terceira, danca, LA_MAIOR, 8))
    sanfona.poe(frase(NO_RE, tres + 3 * BARRA) + frase(NO_SOL, tres + 7 * BARRA) + frase(NO_RE, tres + 11 * BARRA), transpoe=2)
    sanfona.poe(refrao_final + fecho[:-1], transpoe=-12, forca=-2)
    segunda.poe(segunda_voz(refrao_final + fecho[:-1], danca, LA_MAIOR), forca=2)

    # pés e mãos: só o pé no começo, caixa no refrão, palmas na última volta
    def batida(de: F, ate: F, pecas: list[tuple]) -> None:
        for k in range(int((ate - de) / BARRA)):
            pes.poe([Som(de + k * BARRA + q, QUARTO, p, x) for q, p, x in pecas])
    pe = [(F(0), BUMBO, 0), (F(2), BUMBO, -2)]
    aro = [(F(1), ARO, 0), (F(3), ARO, 0)]
    trem = [(F(k, 2), CAIXA, 2 if k in (2, 6) else -14) for k in range(8)]  # a caixa imita o trem
    batida(F(0), um, pe)
    batida(um, um + REFRAO, pe + aro)
    batida(um + REFRAO, dois, pe + trem)
    batida(dois, dois + REFRAO, pe + aro + [(F(k, 2), CHIMBAL, -10) for k in range(8)])
    batida(dois + REFRAO, sala - BARRA, pe + trem)
    batida(sala - BARRA, sala, pe[:1] + aro[:1])
    pes.poe([Som(tres - 1 + F(k, 4), QUARTO, CAIXA, -10 + 3 * k) for k in range(4)])
    batida(tres, coda, pe + trem + [(F(1), PALMA, 2), (F(3), PALMA, 2)])
    batida(ultimo_refrao, coda, [(F(k, 2), PANDEIROLA, 0 if k in (2, 6) else -8) for k in range(8)])
    batida(coda, fim_do_canto, pe + aro)
    pes.poe([Som(t, F(2), PRATO, x) for t, x in ((tres, -4), (ultimo_refrao, 2))])

    # final: acorde cheio, e dois golpes secos para despedir
    for t, dura, x in ((fim_do_canto, F(4), 0), (a.fim - 4, F(1, 2), 6), (a.fim - 2, F(2), 8)):
        banjo.poe([Som(t + F(k, 16), dura - F(k, 16), n, x) for k, n in enumerate((61, 64, 69, 73))])
        violao.poe([Som(t, dura, n, x) for n in (45, 52, 57, 61, 64)])
        grave.poe([Som(t, dura, 33, x)])
        pes.poe([Som(t, QUARTO, BUMBO, x), Som(t, QUARTO, PALMA, x)])
    sanfona.poe([Som(fim_do_canto, F(8), n, -2) for n in (61, 69)])
    segunda.poe([Som(fim_do_canto, F(8), 76, 0)])

    a.secao(0, "INTRO", "Banjo e pé no chão")
    a.secao(um, "A", "Estrofe")
    a.secao(um + REFRAO, "B", "Refrão")
    a.secao(dois, "A", "A sanfona responde")
    a.secao(dois + REFRAO, "B", "Refrão a duas vozes")
    a.secao(sala, "BRIDGE", "Na sala, bem devagar")
    a.secao(tres, "A", "O baile volta, um tom acima")
    a.secao(tres + REFRAO, "B", "Refrão com palmas")
    a.secao(ultimo_refrao, "C", "Refrão final")
    a.secao(coda, "OUTRO", "Fecho")
    a.tom(tres, 9, False)
    a.dinamica((0, 62), (um, 70), (um + REFRAO, 76), (um + REFRAO, 80), (dois, 82), (dois, 76), (dois + REFRAO, 84), (sala - 4, 88), (sala - 2, 64),
               (sala, 58), (sala + 16, 68), (sala + 28, 56), (tres - 1, 84), (tres, 88), (tres + REFRAO, 92), (ultimo_refrao, 100), (coda, 102), (a.fim, 94))
    for t in (um, dois, tres):
        for k in range(4):
            if k != 2:
                a.frase(t - 1 + 16 * k, t + 15 + 16 * k - (1 if k == 1 else 0), 7)
            else:
                a.frase(t + 32, t + 47, 7)
    a.frase(ultimo_refrao, ultimo_refrao + 15, 6)
    a.frase(ultimo_refrao + 15, coda, 6)
    for k in range(4):
        a.frase(sala - MEIA + 8 * k, sala + F(15, 2) + 8 * k, 10)
    a.andamento(um + REFRAO, 190)
    a.desliza(sala - 6, sala - 1, 110)
    a.andamento(sala - MEIA, 74)
    for k in (8, 16, 24):
        a.respira(sala - MEIA + k, 0.85)
    a.desliza(sala + 28, sala + F(61, 2), 58)
    a.andamento(tres - 1, 180)
    a.andamento(tres, 192)
    a.andamento(ultimo_refrao, 196)
    a.desliza(coda, fim_do_canto, 150)
    a.andamento(fim_do_canto, 170)
    a.acorde_final(2.4)
    return a
