"""Auld Lang Syne, da meia-noite: sinos, violoncelo e harpa, depois cordas, sanfona, rabeca e a marcha da caixa.

As quatro vozes são as da partitura. A harpa, a segunda voz da rabeca, a sanfona e os sinos são deste arranjo. Estrofe e
refrão duas vezes, e a última frase de novo, já com a festa acabada.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, cifra, corta, inferior, menos, move, progressao, superior, toca
from levadas import BUMBO, CAIXA, PRATO, acordes, dedilhado, sem_choques

BARRA = F(4)
PARTE = 8 * BARRA
VOLTA = 2 * PARTE
FA_MAIOR = [5, 7, 9, 10, 0, 2, 4]


def voz_de_cima(melodia: list[Som], harmonia: list) -> list[Som]:
    """Segunda voz acima do canto, em terças e quartas: nota do acorde nos tempos, da escala na passagem."""
    saida = []
    for s in melodia:
        classes = [c for t, c in harmonia if t <= s.inicio][-1].classes
        opcoes = [n for n in range(s.altura + 3, s.altura + 9) if n % 12 in classes and (n - s.altura) % 12 not in (6, 10, 11)]
        if s.duracao < F(1, 2) or (s.duracao == F(1, 2) and s.inicio % 1 != 0) or not opcoes:
            opcoes = [n for n in (s.altura + 3, s.altura + 4) if n % 12 in FA_MAIOR] or opcoes
        saida.append(Som(s.inicio, s.duracao, opcoes[0], s.forca))
    return saida


def monta() -> Arranjo:
    f = Fonte("096-auld-lang-syne")
    a = Arranjo(96, "auld-lang-syne", "Auld Lang Syne", "Auld Lang Syne", "mundo", tom=(5, False), formula=(4, 4), bpm=80, fonte=f,
                ano="1799", pais=("Escócia", "Scotland"),
                curiosidade="Robert Burns escreveu a letra em 1788. A melodia de hoje só foi juntada a ela em 1799.",
                curiosidade_en="Robert Burns wrote the words in 1788. Today's tune was only joined to them in 1799.")
    um = 2 * BARRA  # a barra; a anacruse vem um tempo antes
    refrao1, dois = um + PARTE, um + VOLTA
    refrao2, adeus = dois + PARTE, dois + VOLTA
    ultimo = adeus + BARRA
    a.fim = ultimo + BARRA
    a.faixa("MELODY", "cello", "Violoncelo", gainDb=1, reverb=0.32)
    rabeca = a.faixa("COUNTER", "violin", "Rabeca", nivel=1, pan=0.3, reverb=0.3)
    sinos = a.faixa("COUNTER", "tubular-bells", "Sinos da meia-noite", nivel=-6, pan=-0.35, reverb=0.5)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas", nivel=5, reverb=0.35)
    sanfona = a.faixa("HARMONY", "accordion", "Sanfona", nivel=0, pan=-0.25, reverb=0.25)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa celta", nivel=4, pan=0.15, reverb=0.35)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=0, reverb=0.25)
    marcha = a.faixa("DRUMS", "kit-orchestra", "Caixa, bumbo e pratos", nivel=-6, reverb=0.35)

    canto = a.melodia(0, VOLTA, um - 1)
    volta2 = a.melodia(0, VOLTA, dois - 1)
    canto += volta2 + a.melodia(56, VOLTA, adeus - 1)
    a.fermata(F(4))

    cima, baixa = f.le(F(0), VOLTA, 0), f.le(F(0), VOLTA, 1)
    contralto = menos(cima, superior(cima))
    grave = inferior(baixa)
    tenor = menos(baixa, grave)
    lida = [(t, c) for t, c in acordes_das_notas(cima + baixa, F(0), VOLTA, F(1)) if t > 0]
    harmonia = a.acordes(progressao("F | F C7", BARRA))
    harmonia += a.acordes(lida, um - 1)
    harmonia += a.acordes([(F(0), cifra("C7")), *lida], dois - 1)
    harmonia += a.acordes([(t - 56, c) for t, c in lida if t >= 56], adeus - 1)
    harmonia.sort(key=lambda x: x[0])

    # doze badaladas não cabem: quatro bastam para dizer que é meia-noite
    sinos.poe([Som(F(2 * k), F(3), n, x) for k, (n, x) in enumerate(((77, 4), (72, 0), (69, 0), (65, 2)))])
    sinos.poe([Som(refrao2 + 8 * k, F(3), n, 6) for k, n in enumerate((77, 77, 77, 77))])
    sinos.poe([Som(refrao2 + 8 * k + 4, F(3), n, 0) for k, n in enumerate((72, 65, 72, 65))])
    sinos.poe([Som(ultimo, F(4), 77, -8), Som(ultimo + 2, F(2), 65, -12)])

    # harpa: a mão esquerda toca o baixo da partitura, a direita abre o acorde
    toque = [(F(1, 2), F(7, 2), 0, -3), (F(1), F(3), 1, -2), (F(3, 2), F(5, 2), 2, -4), (F(2), F(2), 3, 0), (F(5, 2), F(3, 2), 2, -4),
             (F(3), F(1), 1, -3), (F(7, 2), F(1, 2), 2, -6)]
    onda = [(F(k, 2), F(4) - F(k, 2), i, 0 if k % 2 == 0 else -5) for k, i in enumerate((0, 1, 2, 3, 1, 2, 3, 2))]
    harpa.poe([Som(F(0), F(8), 41, -4), Som(F(0), F(8), 48, -6)])
    harpa.poe(dedilhado("hino", harmonia, F(0), refrao1, (48, 65), canto, toque, BARRA))
    harpa.poe(corta(grave, F(1), PARTE + 1), um - 1)
    harpa.poe(dedilhado("hino", harmonia, refrao1, dois, (52, 69), canto, onda, BARRA))
    harpa.poe(dedilhado("hino", harmonia, refrao2, adeus - 1, (52, 69), canto, onda, BARRA), forca=-2)
    harpa.poe(dedilhado("hino", harmonia, adeus, ultimo, (48, 65), canto, toque, BARRA))
    harpa.poe(move(corta(grave, F(57), F(61)), F(-56)), adeus - 1)
    for k, n in enumerate((41, 48, 53, 57, 60, 65, 69, 72, 77)):
        harpa.poe([Som(ultimo + F(k, 5), BARRA - F(k, 5), n, 2 - k)])

    # cordas: as vozes de dentro, do refrão em diante, e o acorde de despedida
    cordas.poe(corta(contralto + tenor, PARTE, VOLTA), um - 1, forca=-3)
    cordas.poe(contralto + tenor, dois - 1)
    cordas.poe(corta(grave, PARTE, VOLTA), dois - 1)
    cordas.poe(move(corta(contralto + tenor, F(56), VOLTA), F(-56)), adeus - 1, forca=-6)
    baixo.poe(corta(grave, PARTE, VOLTA), um - 1)
    baixo.poe(toca(grave, 0.85), dois - 1, transpoe=-12, forca=2)
    baixo.poe(move(corta(grave, F(56), F(61)), F(-56)), adeus - 1, forca=-6)
    baixo.poe([Som(ultimo, BARRA, 41, -6)])

    # rabeca: segunda voz na estrofe da festa; no refrão, o canto uma oitava acima
    rabeca.poe(sem_choques(voz_de_cima(corta(volta2, dois - 1, refrao2 - 1), harmonia), canto))
    rabeca.poe([Som(s.inicio, s.duracao, s.altura + 12) for s in corta(volta2, refrao2 - 1, adeus - 1)], forca=2)

    # sanfona: bordão de quinta na introdução e, na festa, o acorde no contratempo da marcha
    sanfona.poe([Som(F(0), F(7), n, -8) for n in (53, 60)])
    passo = [(F(1), F(2, 3), 0), (F(3), F(2, 3), -2), (F(7, 2), F(1, 3), -8)]
    sanfona.poe(sem_choques(acordes("hino", harmonia, dois, adeus - 1, (55, 69), canto, 3, passo), canto))

    batida = [(F(0), BUMBO, 4), (F(1), CAIXA, -4), (F(7, 4), CAIXA, -14), (F(2), BUMBO, 0), (F(3), CAIXA, -2), (F(7, 2), CAIXA, -12), (F(15, 4), CAIXA, -10)]
    cheia = [*batida, (F(3, 2), CAIXA, -12), (F(11, 4), CAIXA, -14)]
    for k in range(16):
        pecas = batida if k < 8 else cheia
        marcha.poe([Som(dois + k * BARRA + q, F(1, 4), p, x) for q, p, x in pecas if k < 15 or q < 2])
    # o rufo que chama a marcha e o que chama o refrão
    for t, n in ((dois, 12), (refrao2, 8)):
        marcha.poe([Som(t - F(n - k, 6), F(1, 6), CAIXA, -24 + 2 * k) for k in range(n)])
    marcha.poe([Som(t, F(3), PRATO, x) for t, x in ((dois, 0), (refrao2, 8), (refrao2 + 16, 2))])

    a.secao(0, "INTRO", "Meia-noite")
    a.secao(um, "A", "Violoncelo e harpa")
    a.secao(refrao1, "B", "Refrão, com as cordas")
    a.secao(dois, "A", "A marcha e a rabeca")
    a.secao(refrao2, "B", "Todos de mãos dadas")
    a.secao(adeus, "OUTRO", "O último abraço")
    a.dinamica((0, 62), (um, 62), (um + 28, 70), (refrao1, 72), (refrao1 + 16, 80), (dois - 4, 72), (dois - 1, 76), (dois, 80), (refrao2 - 2, 86),
               (refrao2, 94), (refrao2 + 13, 100), (refrao2 + 24, 94), (adeus - 1, 80), (adeus - 1, 60), (a.fim, 44))
    for t in (um, refrao1, dois, refrao2):
        a.frase(t - 1, t + 15, 9)
        a.frase(t + 15, t + 31, 9)
    a.frase(adeus - 1, a.fim, 6)
    a.andamento(refrao1, 84)
    a.andamento(dois, 94)
    a.andamento(refrao2, 98)
    for t in (um + 15, refrao1 - 1, refrao1 + 15, adeus - 1):
        a.respira(t, 0.84, F(3, 2))
    a.respira(dois - 1, 0.84, F(1))
    a.andamento(adeus - 1, 74)
    a.desliza(adeus, ultimo, 60)
    a.andamento(ultimo, 66)
    return a
