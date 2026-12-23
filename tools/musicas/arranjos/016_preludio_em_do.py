"""Prelúdio em Dó, para harpa, cordas e trompa. Peça inteira, 35 compassos.

A harpa toca todas as notas de Bach, nas duas mãos. As outras partes só seguram notas que já estão no compasso: o violino
e a trompa cantam a mais aguda de cada um, que forma uma melodia lenta escondida nos arpejos.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, inferior, menos


def c(n: int) -> F:
    return F(4 * (n - 1))


ESQUERDA, DIREITA = 0, 1
FIM = c(37)


def monta() -> Arranjo:
    f = Fonte("016-preludio-em-do")
    a = Arranjo(16, "preludio-em-do", "Prelúdio em Dó", "Prelude in C", "classicos", tom=(0, False), formula=(4, 4), bpm=67, fonte=f,
                compositor="Johann Sebastian Bach", ano="1722",
                curiosidade="Mais de um século depois, Charles Gounod compôs a sua Ave Maria por cima deste prelúdio.",
                curiosidade_en="More than a century later, Charles Gounod composed his Ave Maria on top of this prelude.")
    a.fim = FIM
    a.faixa("MELODY", "harp", "Harpa, mão direita", pan=0.1, reverb=0.45)
    tenor = a.faixa("HARMONY", "harp", "Harpa, mão esquerda", nivel=6, pan=-0.1, reverb=0.45)
    violino = a.faixa("COUNTER", "violin", "Violino", nivel=-1, pan=-0.25, reverb=0.5)
    trompa = a.faixa("COUNTER", "horn", "Trompa", nivel=-2, pan=0.3, reverb=0.5)
    brilho = a.faixa("ARPEGGIO", "celesta", "Celesta", nivel=-1, pan=0.35, reverb=0.5)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas", nivel=1, reverb=0.45)
    baixo = a.faixa("BASS", "cello", "Violoncelo", nivel=-2, reverb=0.35)
    fundo = a.faixa("SUB", "double-bass", "Contrabaixo", nivel=-5, reverb=0.3)

    direita = a.melodia(F(0), c(36), F(0), DIREITA)
    a.fermata(F(7))
    escrita = f.le(F(0), c(36), DIREITA)
    esquerda = f.le(F(0), c(36), ESQUERDA)
    graves = inferior(esquerda)
    a.acordes(acordes_das_notas(escrita + esquerda, F(0), c(36), F(4)))

    tenor.poe([s for s in esquerda if s.inicio < c(35)])
    # no último acorde a harpa abre as notas de baixo para cima
    ultimo = sorted(s.altura for s in escrita + esquerda if s.inicio == c(35))[:-1]
    tenor.poe([Som(c(35) + F(k, 8), F(7) - F(k, 8), n) for k, n in enumerate(ultimo)])

    for n in range(1, 36):
        compasso = [s for s in escrita if c(n) <= s.inicio < c(n + 1)]
        arpejo = sorted({s.altura for s in compasso})
        topo = arpejo[-1]
        dura = F(4) if n < 35 else F(7)
        grave = min(s.altura for s in graves if c(n) <= s.inicio < c(n + 1))
        meio = max(s.altura for s in esquerda if c(n) <= s.inicio < c(n + 1))
        baixo.poe([Som(c(n), dura, grave)])
        if 5 <= n <= 19 or 24 <= n <= 32:
            cordas.poe([Som(c(n), dura, x) for x in {meio, *arpejo[:-1]}])
        if n in (33, 34, 35):
            cordas.poe([Som(c(n), dura, x) for x in ((53, 57, 60), (55, 59, 65), (55, 60, 64))[n - 33]])
        if 12 <= n <= 19:
            violino.poe([Som(c(n), dura, topo)])
        if 20 <= n <= 25 or 28 <= n <= 32:
            trompa.poe([Som(c(n), dura, topo)])
        if 24 <= n <= 32:
            violino.poe([Som(c(n), dura, topo + 12)])
        if n >= 5 and n not in (33, 34):  # antes do violino, só uma sombra embaixo do violoncelo
            fundo.poe([Som(c(n), dura, grave - 12 if grave >= 40 else grave, 0 if n >= 12 else -6)])
        if 28 <= n <= 32:
            brilho.poe([Som(s.inicio, F(1), s.altura + 24, -3) for s in compasso if s.inicio % 2 == 1])
    violino.poe([Som(c(35), F(7), 76)])
    brilho.poe([Som(c(35) + 1 + F(k, 2), F(4), n) for k, n in enumerate((84, 88, 91))])

    for n, tipo, rotulo in [(1, "A", "Só a harpa e um baixo"), (5, "A", "Chegam as cordas"), (12, "B", "O violino acha a melodia"),
                            (20, "B", "Sombra: a trompa"), (24, "BUILD", "O baixo fica parado em Sol"), (28, "C", "A onda mais alta"),
                            (32, "B", "Alívio"), (33, "OUTRO", "As últimas voltas da harpa")]:
        a.secao(c(n), tipo, rotulo)
    a.dinamica((0, 58), (c(3), 66), (c(5), 64), (c(7), 72), (c(11), 64), (c(12), 72), (c(14), 78), (c(16), 72), (c(19), 66), (c(20), 62),
               (c(22), 72), (c(23), 76), (c(24), 72), (c(28), 90), (c(29), 97), (c(31), 90), (c(32), 78), (c(33), 72), (c(34), 74),
               (c(35), 62), (FIM, 58))
    for n, m in [(1, 5), (5, 8), (8, 12), (12, 16), (16, 20), (20, 24), (24, 28), (28, 32), (32, 35)]:
        a.frase(c(n), c(m), 5)
    a.andamento(c(24), 65)
    a.desliza(c(26), c(29), 69)
    for n in (5, 12, 20, 24):
        a.respira(c(n), 0.92)
    a.respira(c(32), 0.85, F(2))
    a.desliza(c(33), c(35), 52)
    a.acorde_final(4.6)
    return a
