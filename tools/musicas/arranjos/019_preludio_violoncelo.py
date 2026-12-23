"""Prelúdio da Suíte para Violoncelo nº 1, para violoncelo solo com contrabaixo e cordas muito suaves. Peça inteira.

A partitura é uma linha só. O contrabaixo e as cordas não vêm dela: são deste arranjo, tirados dos acordes que o
violoncelo desenha em cada compasso, e se calam nas escalas.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, progressao
from levadas import camada, contracanto, sem_choques


def c(n: int) -> F:
    return F(4 * (n - 1))


HARMONIA = ("G | C/G | D7/G | G | Em | A7/C# | D | Em | A7 | D | G#dim/G# | Am/C | D#dim | Em/G | D7/F# | G7 | C/G | D7/G | G | "
            "A7/C# | D7/C | D7/C | D7 | D7 | D7 G | G/D C#dim | A7 | D | D7 | D7/C | D7/A | D | D | D7 | D7 | D | D | D7 | "
            "G/D | D7sus4 | D7 | G")
# compasso: a nota (ou as duas metades) do contrabaixo, abaixo do solo; no 21 os dois se juntam no Dó. No 22 o violoncelo desce ao Dó e fica só.
GRAVES = {5: [28], 6: [33], 7: [38], 8: [28], 9: [33], 10: [38], 11: [32], 12: [33], 13: [39], 14: [40, 33], 15: [38], 16: [31],
          17: [31], 18: [31], 19: [31], 20: [33], 21: [36], 24: [38], 25: [38, 31], 26: [38, 33], 27: [33], 28: [38, 33]}
FINAL, FIM = c(42), c(44)


def monta() -> Arranjo:
    f = Fonte("019-preludio-violoncelo")
    a = Arranjo(19, "preludio-violoncelo", "Prelúdio da Suíte para Violoncelo nº 1", "Prelude from Cello Suite No. 1", "classicos",
                tom=(7, False), formula=(4, 4), bpm=74, fonte=f,
                compositor="Johann Sebastian Bach", ano="c. 1720",
                curiosidade="As suítes eram pouco conhecidas até Pablo Casals achar uma partitura delas num sebo de Barcelona, em 1889, "
                            "aos 13 anos.",
                curiosidade_en="The suites were little known until Pablo Casals, aged 13, found a copy of the score in a Barcelona "
                               "thrift shop in 1889.")
    a.fim = FIM
    a.faixa("MELODY", "cello", "Violoncelo solo", reverb=0.35)
    dobra = a.faixa("HARMONY", "cello", "Violoncelo, cordas dobradas", nivel=12, reverb=0.35)
    viola = a.faixa("COUNTER", "viola", "Viola", nivel=-7, pan=0.3, reverb=0.45)
    violinos = a.faixa("COUNTER", "violin", "Violino", nivel=-5, pan=-0.3, reverb=0.5)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas ao fundo", nivel=-3, reverb=0.5)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-5, reverb=0.3)

    solo = a.melodia(F(0), c(43), F(0))
    a.fermata(F(7))
    harmonia = a.acordes(progressao(HARMONIA, F(4)))
    # a partitura termina com três cordas juntas: a de cima é a melodia, as outras duas ficam aqui
    dobra.poe([Som(FINAL + F(k, 8), F(7) - F(k, 8), n) for k, n in enumerate((43, 59))])

    for n, notas in GRAVES.items():
        dura = F(4, len(notas))
        baixo.poe([Som(c(n) + k * dura, dura, x) for k, x in enumerate(notas)])
    for n in range(33, 42):  # um Ré só até o fim: primeiro em batidas soltas, como um coração, depois preso
        baixo.poe([Som(c(n), F(1), 38), Som(c(n) + 2, F(1), 38, -4)] if n < 37 else [Som(c(n), F(4), 38)])
    baixo.poe([Som(FINAL, F(7), 31)])

    for de, ate, vozes in [(5, 11, 2), (15, 20, 3), (23, 29, 2), (33, 37, 2), (39, 42, 3)]:
        cordas.poe(sem_choques(camada(harmonia, c(de), c(ate), (57, 72), vozes), solo))
    cordas.poe([Som(FINAL, F(7), n) for n in (55, 62, 71)])
    for de, ate in [(11, 15), (20, 22)]:
        viola.poe(contracanto(harmonia, c(de), c(ate), (57, 69), solo, F(4)))
    viola.poe([Som(FINAL, F(7), 62)])

    # o violino dobra, uma oitava acima, a escala que sobe por cima do Ré e as notas agudas da onda final
    subida = [s for s in solo if c(37) + F(3, 2) <= s.inicio < c(39) and s.altura != 50]
    violinos.poe([Som(s.inicio, F(1, 2), s.altura + 12) for s in subida])
    violinos.poe([Som(c(39), F(4), 79), Som(c(40), F(4), 79), Som(c(41), F(4), 78), Som(FINAL, F(7), 79)])

    for n, tipo, rotulo in [(1, "A", "O violoncelo sozinho"), (5, "A", "Alguém escuta ao fundo"), (11, "B", "Harmonias mais escuras"),
                            (16, "A", "De volta ao Sol grave"), (20, "BUILD", "Desce até a corda mais grossa"), (23, "B", "Recomeça do silêncio"),
                            (29, "BUILD", "Escalas, outra vez sozinho"), (33, "BUILD", "O baixo fica parado em Ré"),
                            (37, "BUILD", "Sobe por semitons"), (39, "C", "A onda final"), (42, "OUTRO", "Sol maior")]:
        a.secao(c(n), tipo, rotulo)
    a.dinamica((0, 68), (c(3), 76), (c(5), 72), (c(7), 80), (c(10), 72), (c(11), 76), (c(13), 84), (c(15), 72), (c(16), 68), (c(18), 76),
               (c(20), 74), (c(22), 84), (c(22) + 2, 78), (c(23), 66), (c(24), 78), (c(26), 86), (c(28), 76), (c(29), 70), (c(31), 74),
               (c(33), 76), (c(35), 86), (c(36), 82), (c(37), 84), (c(39), 102), (c(41), 104), (FINAL, 96), (FIM, 80))
    for n, m in [(1, 3), (3, 5), (5, 8), (8, 11), (11, 13), (13, 15), (15, 18), (18, 20), (20, 23), (23, 25), (25, 27), (27, 29), (29, 31),
                 (31, 33), (33, 35), (35, 37), (37, 39), (39, 42)]:
        a.frase(c(n), c(m), 7)
    for n in (5, 11, 16, 20, 29, 33):
        a.respira(c(n), 0.88)
    a.desliza(c(22), c(22) + 1, 60)
    a.andamento(c(22) + 1, 48)  # o Ré agudo respira antes da escala
    a.andamento(c(22) + F(9, 4) + F(1, 4), 66)
    a.desliza(c(22) + 3, c(24), 76)
    a.desliza(c(31), c(36), 80)
    a.desliza(c(37), c(39), 72)
    a.desliza(c(40) + 2, FINAL, 48)
    a.andamento(a.fim - 8, 100)  # o acorde escrito enche dois compassos: devagar, ele se arrastaria por 9 s
    return a
