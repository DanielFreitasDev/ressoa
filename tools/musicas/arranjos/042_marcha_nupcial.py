"""Marcha Nupcial, para órgão de igreja, trompetes e sinos: fanfarra, marcha, trio em Fá maior e a volta com todos.

O MIDI da fonte perde um pouco do lugar das mãos a cada ornamento: a partir do c. 94 a mão direita está 1/4 de semínima depois
da barra, e a esquerda e o pedal, 3/4 antes. `le_no_lugar` desfaz isso.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, move, superior
from levadas import BUMBO, CAIXA, PRATO, TRIANGULO_MUDO

BARRA = F(4)
DIREITA, ESQUERDA, PEDAL = 0, 1, 2
ATRASO = {DIREITA: F(1, 4), ESQUERDA: F(-3, 4), PEDAL: F(-3, 4)}  # do c. 94 ao fim

# (do compasso, até o compasso, compasso na música, vale o atraso?)
MARCHA = (1, 42, 0, False)
TRIO = (94, 110, 41, True)
VOLTA = (130, 134, 57, True)
MARCHA_FINAL = (34, 41, 61, False)
FANFARRA_FINAL = (13, 18, 68, False)
FINAL = (178, 189, 73, True)


def c(k: int) -> F:
    """Barra do compasso k, no tempo da mão direita (sem o atraso)."""
    return BARRA * (k - 1) + (F(1) if k >= 94 else F(0))


def monta() -> Arranjo:
    f = Fonte("042-marcha-nupcial")
    a = Arranjo(42, "marcha-nupcial", "Marcha Nupcial (Sonho de uma Noite de Verão)", "Wedding March (A Midsummer Night's Dream)", "classicos", tom=(0, False),
                formula=(4, 4), bpm=132, fonte=f,
                compositor="Felix Mendelssohn", ano="1842",
                curiosidade="A marcha ficou popular em casamentos depois que a princesa Vitória, filha da rainha Vitória, a escolheu "
                            "para o seu, em 1858.",
                curiosidade_en="The march became a wedding favorite after Queen Victoria's daughter, Princess Victoria, chose it for her "
                               "own wedding in 1858.")
    a.fim = BARRA * 83
    a.faixa("MELODY", "pipe-organ", "Órgão, teclado de cima", nivel=2, reverb=0.35)
    manual = a.faixa("HARMONY", "pipe-organ", "Órgão, teclado de baixo", nivel=0, pan=-0.1, reverb=0.35)
    trompetes = a.faixa("COUNTER", "trumpet", "Trompetes", nivel=3, pan=0.25, reverb=0.3)
    trompas = a.faixa("HARMONY", "horn", "Trompas", nivel=2, pan=-0.3, reverb=0.3)
    cordas = a.faixa("COUNTER", "string-ensemble", "Violinos e violas", nivel=-4, pan=-0.35, reverb=0.3)
    sinos = a.faixa("COUNTER", "tubular-bells", "Sinos", nivel=-1, pan=0.35, reverb=0.4)
    pedal = a.faixa("BASS", "pipe-organ", "Pedaleira do órgão", nivel=2, reverb=0.3)
    percussao = a.faixa("DRUMS", "kit-orchestra", "Bumbo, caixa, pratos e triângulo", nivel=-5, reverb=0.3)

    def le_no_lugar(parte: int, trecho: tuple) -> list[Som]:
        de, ate, em, atrasa = trecho
        erro = ATRASO[parte] if atrasa else F(0)
        return move(f.le(c(de) + erro, c(ate) + erro, parte), BARRA * em)

    def canta(trecho: tuple, x: F = F(0), y: F | None = None) -> None:
        """A melodia do trecho, das semínimas x a y contadas do começo dele."""
        de, ate, em, atrasa = trecho
        zero = c(de) + (ATRASO[DIREITA] if atrasa else 0)
        a.melodia(zero + x, zero + (c(ate) - c(de) if y is None else y), BARRA * em + x)

    # a anacruse do trio (c. 93) e a das tercinas (c. 129) entram no quarto tempo do compasso anterior
    canta(MARCHA, F(12))
    a.melodia(c(94) - 1, c(94), BARRA * TRIO[2] - 1)
    a.corrige(BARRA * TRIO[2] - 1, 72, "c. 93: o Dó é uma semínima inteira, como no c. 81 da segunda fonte; o MIDI perde 1/4 aqui", duracao=F(1))
    canta(TRIO, F(0), BARRA * 16 - 1)
    canta(VOLTA, F(-1))
    canta(MARCHA_FINAL)
    canta(FANFARRA_FINAL)
    canta(FINAL)
    for em, de in [(BARRA * (k - 1), 1) for k in (8, 12, 20, 24, 36, 40)] + [(BARRA * (MARCHA_FINAL[2] + k), 1) for k in (2, 6)]:
        a.trinado(em, 2)

    trechos = (MARCHA, TRIO, VOLTA, MARCHA_FINAL, FANFARRA_FINAL, FINAL)
    direita, esquerda, pe = ([s for t in trechos for s in le_no_lugar(p, t)] for p in (DIREITA, ESQUERDA, PEDAL))
    trio, volta, marcha2, fim2, final = (BARRA * t[2] for t in trechos[1:])
    entre = lambda sons, x, y: [s for s in sons if x <= s.inicio < y]
    fora = lambda sons, x, y: [s for s in sons if not x <= s.inicio < y]
    # começo do trio e da volta: os tempos que a costura cortaria
    direita = fora(direita, volta - 1, volta) + move(f.le(c(130) - F(3, 4), c(130) + F(1, 4), DIREITA), volta - 1)
    direita += [replace(s, duracao=F(1)) for s in move(f.le(c(94) - 1, c(94), DIREITA), trio - 1)]
    esquerda = fora(esquerda, volta - 1, volta) + move(f.le(c(94) + ATRASO[ESQUERDA] - 1, c(94) + ATRASO[ESQUERDA], ESQUERDA), trio - 1)
    esquerda.append(Som(final, F(29, 2), 67))  # o Sol que já vinha soando desde o c. 177

    def cabe(sons: list[Som], baixo: int, alto: int) -> list[Som]:
        return [s for s in sons if baixo <= s.altura <= alto]

    linha = superior(direita)
    marcha = lambda x: F(BARRA * x)
    # órgão: a mão esquerda inteira, mais as notas de dentro da direita
    manual.poe(cabe([s for s in fora(esquerda, F(0), F(12)) if s.altura >= 36], 36, 96))
    manual.poe([s for s in direita if s.inicio >= 12 and (s.inicio, s.altura) not in {(o.inicio, o.altura) for o in linha}])
    pedal.poe(cabe(pe, 36, 62))

    # trompetes: as fanfarras e, a partir da terceira vez, a marcha; a anacruse do trio já é só do órgão
    metais = [(marcha(0), marcha(5)), (marcha(13), marcha(17)), (marcha(33), trio - 1), (volta - 1, final + 40)]
    for x, y in metais:
        trompetes.poe(cabe([s for s in entre(direita, x, y) if s.altura >= 60], 60, 84), forca=6 if x == 0 or x == volta - 1 else 0)
        trompas.poe(cabe(entre(esquerda, x, y), 48, 74))
    trompas.poe(cabe(entre(esquerda, marcha(17), marcha(25)), 48, 74), forca=-4)
    # nas pontas do tema os trompetes já anunciam o que vem
    for x in (5, 9):
        trompetes.poe([s for s in entre(linha, marcha(x), marcha(x) + 4)], forca=-4)

    # cordas: cantam junto no episódio em Sol e no trio
    cordas.poe(entre(direita, marcha(17), marcha(25)), forca=-3)
    cordas.poe(entre(direita, marcha(25), marcha(33)), forca=3)
    cordas.poe(entre(linha, marcha(29), marcha(32)), transpoe=12)
    cordas.poe(entre(direita, marcha(33), trio - 1))
    cordas.poe(entre(linha, trio + 32, volta - 1), transpoe=12, forca=2)
    cordas.poe([replace(s, altura=s.altura + 12) if s.altura < 84 else s for s in entre(direita, marcha2, fim2)])
    cordas.poe(entre(esquerda, final, a.fim))
    cordas.poe(entre(direita, final, a.fim))

    # a harmonia muda de dois em dois tempos; na entrada do trio, a cada tempo
    tudo = direita + esquerda + pe
    for x, y, passo_ in ((F(0), trio - 2, F(2)), (trio - 2, trio + 4, F(1)), (trio + 4, a.fim, F(2))):
        a.acordes(acordes_das_notas(tudo, x, y, passo_))

    # sinos: a nota de cima e a do baixo, na chegada de cada frase
    def bate(t: F, dura: F = F(4), forca: int = 0) -> None:
        soam = sorted(s.altura for s in tudo if s.inicio <= t < s.fim)
        sinos.poe([Som(t, dura, 60 + altura % 12, forca + mais) for altura, mais in ((soam[-1], 0), (soam[0], -6))])

    for k in (25, 27, 29):
        bate(marcha(k), forca=-6)
    for k in (33, 34, 35, 36, 40):
        bate(marcha(k), forca=-2)
    for k in range(7):
        bate(marcha2 + marcha(k))
    for t in (fim2 + 6, fim2 + 10, fim2 + 14, fim2 + 16, final, final + 4, final + 12, final + 18, final + 26, final + 32):
        bate(t, forca=2)

    # percussão
    def rufo(x: F, y: F, de: int, ate: int) -> None:
        passos = int((y - x) * 4)
        percussao.poe([Som(x + F(j, 4), F(1, 8), CAIXA, de + (ate - de) * j // passos + (3 if j % 4 == 0 else 0)) for j in range(passos)])

    def passo(x: F, y: F, forca: int) -> None:
        t = x
        while t < y:
            toques = [Som(t, F(1), BUMBO, forca + 4), Som(t + 2, F(1), BUMBO, forca), Som(t + 1, F(1, 4), CAIXA, forca - 8), Som(t + 3, F(1, 4), CAIXA, forca - 8),
                      Som(t + F(7, 2), F(1, 4), CAIXA, forca - 12)]
            percussao.poe([s for s in toques if s.inicio < y])
            t += BARRA

    rufo(F(0), F(3), -26, -14)
    rufo(marcha(4), marcha(5), -22, -2)
    percussao.poe([Som(marcha(k), F(3), PRATO, 0) for k in (5, 9, 17)])
    percussao.poe([Som(marcha(k), F(1), BUMBO, 0) for k in range(5, 13)])
    passo(marcha(17), marcha(25), -10)
    rufo(marcha(32), marcha(33), -24, 0)
    passo(marcha(33), trio - 1, -2)
    percussao.poe([Som(trio + F(2 * j), F(1, 4), TRIANGULO_MUDO, -12) for j in range(16, 32)])
    rufo(volta, marcha2, -28, 2)
    passo(marcha2, fim2 + 4, 2)
    rufo(fim2 + 16, final, -14, 4)
    percussao.poe([Som(t, F(4), PRATO, 4) for t in (marcha(33), marcha(37), marcha2, marcha2 + 16, final, final + 12, final + 32)])
    percussao.poe([Som(t, F(2), BUMBO, 6) for t in (final, final + 2, final + 4, final + 6, final + 8, final + 12, final + 32, final + 34, final + 36)])
    a.fermata(F(4))

    a.tom(trio, 5, False)
    a.tom(volta, 0, False)
    for t, tipo, rotulo in [(F(0), "INTRO", "Fanfarra"), (marcha(5), "A", "Entrada"), (marcha(13), "BREAK", "Os trompetes chamam de novo"), (marcha(17), "A", "A marcha"),
                            (marcha(25), "B", "O cortejo"), (marcha(33), "A", "Marcha com sinos"), (trio, "C", "Trio em Fá maior"), (volta, "BUILD", "Os trompetes voltam"),
                            (marcha2, "DROP", "Todos"), (fim2 + 4, "BREAK", "Última fanfarra"), (final, "OUTRO", "Final")]:
        a.secao(t, tipo, rotulo)
    a.dinamica((0, 76), (marcha(4), 84), (marcha(5), 94), (marcha(12), 90), (marcha(13), 80), (marcha(16), 90), (marcha(17), 88), (marcha(24), 86), (marcha(25), 72),
               (marcha(29), 76), (marcha(32), 90), (marcha(33), 96), (marcha(40), 92), (trio - 1, 62), (trio + 32, 62), (trio + 40, 70), (volta - 1, 60), (volta, 62),
               (marcha2, 98), (marcha2 + 4, 104), (fim2 + 4, 92), (fim2 + 16, 98), (final, 106), (final + 16, 96), (final + 28, 100), (final + 32, 110), (a.fim, 108))
    for k in [5, 9, 17, 21, 25, 29, 33, 45, 49, 53, 61, 65]:
        a.frase(marcha(k), marcha(k + 4), 6)
    a.frase(marcha(37), trio - 1, 6)
    a.frase(trio - 1, marcha(45), 6)
    a.desliza(trio - 4, trio - 1, 118)
    a.andamento(trio - 1, 122)
    a.desliza(volta, marcha2, 132)
    a.andamento(final, 126)
    a.desliza(final + 26, final + 34, 100)
    return a
