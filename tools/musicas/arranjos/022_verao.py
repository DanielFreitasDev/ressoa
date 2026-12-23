"""O Verão, 3º movimento (a tempestade), para violino solo, cordas, cravo e tímpano. Movimento inteiro.

As cordas são as da partitura. O cravo realiza o baixo contínuo e o tímpano, acrescentado aqui, faz os trovões
só em Sol e Ré, como os dois tambores de uma orquestra barroca.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, corta, progressao, toca
from levadas import acordes

S = F(1, 4)
SOL, RE = 43, 50


def c(k: int) -> F:
    return F(3 * (k - 1))


HARMONIA = """
Gm | % | % | % | % | D7 | % | % | % | % |
Gm | % | Cm | % | Eb | % | Gm | % | % | % |
D | D7 | Gm/D | D | D | D7 | Gm/D | D | Gm | % | % |
G | Cm | A7 | Dm | Asus4 | A | Dm | % | % |
% | % | % | % | % | % | % | % | % | % |
Dm | % | Dm A Dm A Dm A | Dm A Dm A Dm A |
Dm | Gm | C7 | F | Bb | Eb | Ab | G7/B | G7 | Cm | % | % | Cm/Eb | Fm | G | Cm | % | % | % |
Cm | G | Cm | Bb | Eb | Eb/G | % | Fm/Ab | F/A | Gm/Bb | G/B |
Cm | Ab/C | G/B | Gm/Bb | F/A | Fm/Ab | Cm/G | Cm/Eb | D/F# | Dm/F | C/E | Cm/Eb |
D | % | % | % | D7 |
Gm | % | Cm | % | Eb | % | Gm | % | % | % | % | % | % | % |
D7 | % | % | % | D7 |
Gm/Bb | Cm6 | D | Gm | Cm6 | D | Gm | % | % | %
""".replace("\n", " ")


def monta() -> Arranjo:
    f = Fonte("022-verao")
    a = Arranjo(22, "verao", "Verão, 3º movimento", "Summer, 3rd movement", "classicos", tom=(7, True), formula=(3, 4), bpm=150, fonte=f,
                compositor="Antonio Vivaldi", ano="1725",
                curiosidade="Este movimento é uma tempestade: no soneto que acompanha o concerto, há trovões, raios e granizo que "
                            "derruba o trigo.",
                curiosidade_en="This movement is a storm: the sonnet that goes with the concerto tells of thunder, lightning and hail "
                               "that cuts down the grain.")
    a.fim = c(131)
    mel = a.faixa("MELODY", "violin", "Violino solo", pan=-0.1, reverb=0.25)
    primeiro = a.faixa("COUNTER", "string-ensemble", "Violinos I", nivel=-2, pan=-0.4, reverb=0.25)
    segundo = a.faixa("COUNTER", "string-ensemble", "Violinos II", nivel=-2, pan=0.4, reverb=0.25)
    violas = a.faixa("HARMONY", "viola", "Violas", nivel=4, pan=0.25, reverb=0.25)
    cravo = a.faixa("HARMONY", "harpsichord", "Cravo", nivel=-1, pan=-0.2, reverb=0.2)
    baixo = a.faixa("BASS", "cello", "Violoncelos", nivel=-1, pan=0.1, reverb=0.2)
    fundo = a.faixa("SUB", "double-bass", "Contrabaixo", nivel=-7, reverb=0.2)
    trovao = a.faixa("EFFECTS", "timpani", "Tímpano", nivel=2, reverb=0.4)

    # c. 74-78: o solo toca uma nota presa e o arpejo por baixo dela; aqui o violino fica com o arpejo e o naipe com a nota presa
    a.melodia(c(1), c(74), c(1))
    a.melodia(c(74), c(79), c(74), qual="todas")
    a.melodia(c(79), a.fim, c(79))
    natural = "falta o bequadro na fonte: o Mi é natural na mesma escala dos compassos 42 e 50 e na segunda fonte"
    for t, altura in [(c(44), 88), (c(49) - S, 88), (c(49), 88), (c(52) + F(1, 2), 64), (c(52) + 2, 64)]:
        a.corrige(t, altura, natural)
    # c. 51-54: a linha alterna com a corda solta Ré, em semicolcheias. A fonte a abrevia isso como um Ré preso de quatro
    # compassos, e o Ré se perde; a segunda fonte escreve cada um deles
    escritas = {s.inicio for s in mel.sons}
    for t in [c(51) + S * k for k in range(48)]:
        if t not in escritas:
            mel.sons.append(Som(t, S, 62, -3))
            a.excecao("melodia", "corda solta Ré que alterna com a linha: a segunda fonte a escreve, e a fonte só traz um Ré preso",
                      de=round(t * 480), ate=round(t * 480) + 1)
    mel.sons = [replace(s, duracao=S) if c(51) <= s.inicio < c(55) else s for s in mel.sons]

    vozes = [f.le(F(0), a.fim, p) for p in range(5)]
    # a segunda fonte e as outras três vozes têm Dó no começo do c. 85; o Lá dos primeiros violinos é erro da fonte
    primeiro.poe([replace(s, altura=60) if c(85) <= s.inicio < c(86) and s.altura == 57 else s for s in vozes[1]])
    presas = [s for s in vozes[0] if s.duracao >= 3 and c(74) <= s.inicio < c(79)]
    primeiro.poe(presas, forca=-4)
    # as escadas passam de um naipe ao outro: a resposta dos segundos violinos vem para a frente
    respostas = [11, 13, 15, 17, 19, 102, 104, 106, 108]
    responde = lambda s: any(c(k) + S <= s.inicio < c(k + 1) for k in respostas)
    segundo.poe([s for s in vozes[2] if not responde(s)])
    segundo.poe([s for s in vozes[2] if responde(s)], forca=9)
    violas.poe(vozes[3])
    baixo.poe(vozes[4])
    tutti = [(1, 10), (11, 41), (55, 74), (85, 101), (102, 117), (120, 131)]
    for x, y in tutti:
        fundo.poe(toca([s for s in corta(vozes[4], c(x), c(y)) if s.altura >= 40], 0.9), transpoe=-12)

    # cravo: acordes onde há baixo contínuo, o baixo em oitavas onde a orquestra inteira toca a mesma nota
    harmonia = a.acordes(progressao(HARMONIA, F(3)))
    tres = [(F(k), F(1, 2), 2 if k == 0 else -2) for k in range(3)]
    um = [(F(0), F(1), 0)]
    for x, y, ritmo in [(11, 20, tres), (21, 29, [(F(0), F(1), 0), (F(2), F(1, 2), -2)]), (29, 38, tres), (38, 39, um), (40, 41, um), (55, 64, tres),
                        (64, 67, um), (67, 70, tres), (74, 85, um), (113, 114, um), (121, 129, tres), (129, 130, tres), (130, 131, [(F(0), F(3), 2)])]:
        cravo.poe(acordes("valsa", harmonia, c(x), c(y), (52, 70), None, ritmo=ritmo))
    for x, y in [(1, 10), (20, 21), (70, 74), (85, 97), (115, 116)]:
        no_pulso = [s for s in corta(vozes[4], c(x), c(y)) if s.inicio % 1 == 0]
        cravo.poe([replace(s, duracao=F(1, 2)) for s in no_pulso] + [replace(s, duracao=F(1, 2), altura=s.altura + 12) for s in no_pulso])

    # tímpano: relâmpago no primeiro tempo e rufo para empurrar as entradas
    def golpes(compassos: range, altura: int, tempos: tuple = (0,), forca: int = 0) -> None:
        trovao.poe([Som(c(k) + t, F(3, 4), altura, forca) for k in compassos for t in tempos])

    def rufo(de: F, ate: F, altura: int, comeca: int, acaba: int) -> None:
        n = int((ate - de) / S)
        trovao.poe([Som(de + k * S, S, altura, comeca + (acaba - comeca) * k // n) for k in range(n)])
    golpes(range(1, 5), SOL)
    golpes(range(6, 10), RE)
    rufo(c(10) + 1, c(11), RE, -26, 0)
    golpes([11, 12, 17, 18, 19], SOL)
    golpes([20], SOL, (0, 1, 2), 2)
    golpes(range(21, 25), RE, (0, 2))
    golpes(range(29, 32), SOL, (0, 1, 2))
    golpes([38, 40], RE)
    golpes([55], RE)
    golpes([56, 63], SOL)
    golpes([69], SOL, (0, 2))
    rufo(c(99), c(101), RE, -30, 0)
    golpes([101], RE)
    golpes([102, 103, 108], SOL)
    golpes(range(109, 114), SOL, (0,), 2)
    golpes([116], RE, (0,), 2)
    rufo(c(118), c(120), RE, -34, -6)
    golpes([120, 123, 126], RE, (0, 2), 2)
    golpes([121, 124], SOL, (0,), 2)
    golpes([127, 128, 129], SOL, (0, 1, 2), 4)
    rufo(c(130), c(130) + 2, SOL, 4, -20)
    a.fermata(F(3))

    for k, tipo, rotulo in [(1, "INTRO", "Trovões"), (11, "A", "Escadas de chuva"), (21, "B", "Rajadas"), (41, "C", "Raios do violino"),
                            (55, "A", "A orquestra desaba"), (74, "C", "O violino corre"), (85, "BREAK", "Tudo treme"), (97, "BUILD", "A nuvem cresce"),
                            (102, "A", "A chuva volta"), (109, "BRIDGE", "Último solo"), (121, "OUTRO", "Granizo final")]:
        a.secao(c(k), tipo, rotulo)
    a.dinamica((0, 84), (c(4), 88), (c(6), 88), (c(10), 80), (c(11), 86), (c(17), 92), (c(20), 98), (c(21), 90), (c(25), 90), (c(25), 66), (c(28), 72),
               (c(29), 94), (c(32), 74), (c(38), 88), (c(41), 82), (c(44), 90), (c(45), 78), (c(48), 88), (c(51), 64), (c(53), 54), (c(55), 58),
               (c(55), 92), (c(60), 86), (c(63), 92), (c(64), 92), (c(65), 92), (c(65), 74), (c(66), 74), (c(66), 62), (c(67), 66), (c(70), 90), (c(74), 86),
               (c(74), 68), (c(79), 74), (c(85), 92), (c(85), 98), (c(96), 84), (c(97), 58), (c(101), 92), (c(102), 90), (c(108), 98), (c(109), 86),
               (c(113), 96), (c(114), 92), (c(115), 92), (c(116), 62), (c(118), 74), (c(120), 92), (c(121), 98), (c(127), 96), (c(128), 106), (a.fim, 100))
    for x, y in [(1, 5), (6, 10), (10, 20), (21, 25), (25, 29), (29, 32), (32, 38), (38, 41), (41, 45), (45, 51), (51, 55), (55, 59), (59, 64), (64, 67),
                 (67, 70), (70, 74), (74, 79), (79, 85), (85, 91), (91, 97), (101, 109), (109, 113), (113, 116), (116, 121), (121, 127), (127, 131)]:
        a.frase(c(x), c(y), 6)
    for k in (11, 55, 74, 121):
        a.respira(c(k), 0.92, F(1))
    a.andamento(c(41), 146)
    a.andamento(c(51), 140)
    a.andamento(c(55), 151)
    a.andamento(c(74), 146)
    a.andamento(c(85), 151)
    a.andamento(c(97), 144)
    a.desliza(c(97), c(101), 152)
    a.desliza(c(129), c(130), 112)
    a.andamento(c(130), 96)
    a.acorde_final(2.4)
    return a
