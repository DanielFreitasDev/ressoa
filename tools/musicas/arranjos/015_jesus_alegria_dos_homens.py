"""Jesus, Alegria dos Homens, para oboé, coro, trompete, harpa e cordas. Compassos 2 a 58, sem a repetição.

As notas são as da versão para órgão: a mão direita fica com o oboé, a esquerda com as cordas e o pedal com o violoncelo.
Nas frases do coral o órgão larga as tercinas; aqui a harpa as continua, com os acordes da própria partitura.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, corta, move
from levadas import dedilhado, sem_choques

DIREITA, ESQUERDA, PEDAL = 1, 2, 3
# O compasso 1 é contagem; o 18 é a casa da repetição, que não se toca.
TRECHOS = [(F(3), F(51), F(0)), (F(54), F(174), F(48))]
FIM = F(171)


def c(n: int) -> F:
    """Onde o compasso n da partitura cai na música."""
    return F(3 * (n - 2) if n < 18 else 3 * (n - 3))


CORAL = [(c(10), c(14)), (c(15), c(19)), (c(27), c(31)), (c(33), c(37)), (c(39), c(43)), (c(44), c(47))]


def monta() -> Arranjo:
    f = Fonte("015-jesus-alegria-dos-homens")
    a = Arranjo(15, "jesus-alegria-dos-homens", "Jesus, Alegria dos Homens", "Jesu, Joy of Man's Desiring", "classicos", tom=(7, False),
                formula=(3, 4), bpm=69, fonte=f,
                compositor="Johann Sebastian Bach", ano="1723",
                curiosidade="O coral pertence à cantata BWV 147, escrita para a festa da Visitação de Maria.",
                curiosidade_en="The chorale belongs to the cantata BWV 147, written for the feast of the Visitation of Mary.")
    a.fim = FIM
    a.faixa("MELODY", "oboe", "Oboé", pan=-0.1, reverb=0.35)
    trompete = a.faixa("COUNTER", "trumpet", "Trompete, coral", nivel=-2, pan=0.2, reverb=0.45)
    flauta = a.faixa("COUNTER", "flute", "Flauta", nivel=-2, pan=-0.3, reverb=0.4)
    coro = a.faixa("PAD", "synth-choir", "Coro", nivel=6, reverb=0.5)
    cordas = a.faixa("HARMONY", "string-ensemble", "Cordas", reverb=0.35)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa", nivel=2, pan=0.3, reverb=0.3)
    baixo = a.faixa("BASS", "cello", "Violoncelo", nivel=-1, reverb=0.3)
    fundo = a.faixa("SUB", "double-bass", "Contrabaixo", nivel=-4, reverb=0.25)

    oboe = []
    for de, ate, em in TRECHOS:
        oboe += a.melodia(de, ate, em, DIREITA)
    a.fermata(F(5))

    def escrita(parte: int) -> list[Som]:
        sons = f.le(F(0), F(180), parte)
        if parte == ESQUERDA:  # o leitor dá cinco tempos ao compasso 47 desta mão, e tudo depois dele sai dois tempos tarde
            sons = [replace(s, inicio=s.inicio - 2) if s.inicio >= 143 else s for s in sons]
        return [s for de, ate, em in TRECHOS for s in move(corta(sons, de, ate), em - de)]

    direita, esquerda, pedal = escrita(DIREITA), escrita(ESQUERDA), escrita(PEDAL)
    harmonia = a.acordes(acordes_das_notas(direita + esquerda + pedal, F(0), c(58) + 3, F(1)))

    def segura(sons: list[Som]) -> list[Som]:
        return [replace(s, duracao=F(6)) if s.inicio == c(58) else s for s in sons]

    cordas.poe(segura(esquerda))
    baixo.poe(segura(pedal))
    for s in segura(pedal):
        if s.inicio >= c(10):  # uma oitava abaixo até onde o contrabaixo alcança
            fundo.poe([s], transpoe=-12 if s.altura >= 40 else 0)

    for de, ate in CORAL:
        # o coro canta os acordes inteiros da mão direita; o oboé, que faz as tercinas entre as frases, fica fora
        coro.poe([s for s in corta(direita, de, ate) if s.duracao > F(1, 3)])
        if de >= c(27):
            trompete.poe([s for s in corta(oboe, de, ate) if s.duracao != F(1, 3)])
    coro.poe(segura([s for s in esquerda if s.inicio == c(58)]))
    trompete.poe([Som(c(58), F(6), 67)])

    desenho = [(F(k, 3), F(2, 3), i, 0 if k % 3 == 0 else -4) for k, i in enumerate((0, 1, 2, 3, 2, 1, 2, 3, 1))]
    for de, ate in CORAL:
        harpa.poe(sem_choques(dedilhado("valsa", harmonia, de, ate, (57, 72), oboe, padrao=desenho), oboe))
    harpa.poe(sem_choques(dedilhado("valsa", harmonia, c(47), c(51), (57, 72), oboe, padrao=desenho), oboe))
    harpa.poe([Som(c(58) + F(k, 3), F(6) - F(k, 3), n, -2 * k) for k, n in enumerate((55, 59, 62, 67, 71, 74, 79))])

    flauta.poe(corta(oboe, c(51), c(58)), transpoe=12)
    flauta.poe([Som(c(58), F(6), 79)])

    for t, tipo, rotulo in [(c(2), "A", "O oboé passeia"), (c(10), "B", "Entra o coro"), (c(19), "A", "O passeio volta"),
                            (c(27), "B", "Coro e trompete, mais escuro"), (c(33), "B", "O sol abre em Dó maior"), (c(39), "C", "O coral inteiro"),
                            (c(47), "BUILD", "O baixo para e espera"), (c(51), "A", "O passeio com a flauta"), (c(58), "OUTRO", "Chegada")]:
        a.secao(t, tipo, rotulo)
    a.dinamica((0, 62), (c(6), 70), (c(9), 66), (c(10), 72), (c(12), 78), (c(14), 70), (c(17), 78), (c(19), 66), (c(23), 74), (c(26), 68),
               (c(27), 74), (c(29), 82), (c(31), 72), (c(33), 80), (c(35), 86), (c(37), 74), (c(39), 86), (c(41), 94), (c(43), 82), (c(44), 90),
               (c(46), 96), (c(47), 74), (c(50), 88), (c(51), 86), (c(55), 84), (c(57), 74), (c(58), 70), (FIM, 60))
    cortes = [c(n) for n in (2, 6, 10, 12, 14, 15, 17, 19, 23, 27, 29, 31, 33, 35, 37, 39, 41, 43, 44, 47, 51, 55, 58)] + [FIM]
    for x, y in zip(cortes, cortes[1:]):
        a.frase(x, y, 5)
    for n in (10, 19, 27, 33, 39, 47):
        a.respira(c(n), 0.93)
    a.respira(c(51), 0.85, F(2))
    a.desliza(c(56), c(58) + 1, 48)
    a.acorde_final(3.7)
    return a
