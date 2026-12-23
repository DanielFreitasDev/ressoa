"""Valsa do Minuto (Op. 64 nº 1), orquestrada para flauta, clarinete, harpa, celesta e pizzicato. Peça inteira.

O piano some de propósito: a flauta corre como o cachorrinho do apelido, e cada volta do mesmo trecho troca de companhia.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, ataques, corta, menos, move, progressao, toca
from levadas import camada, contracanto, sem_choques

PRIMEIRA = """
Db | Db/F | Db | Db/F | Ab7 | Ab7/Eb | Ab7 | % | Db | Db/F | Db | Db/F | Ab7 | Ab7/Eb | Ab7 | % |
"""
SEGUNDA = "F7/A | Bbm | Ab7/C | Db | Ebm/Gb | Db/Ab | Ab7 | Db | F7/A | Bbm | Ab7/C | Db | Ebm7/Gb | Db/Ab | Ab7 | Db |"
TRIO = """
Ab7 | Ab7/Gb | Db | Db/Ab | Ab7/Eb | Ab7 | Db | Db/F | Ab7/C | Ab7 | Db | Db7/B | Fm/C | C7 | F7 | Bbm |
Ab7/C | Ab7 | Db | Db/Ab | Ab7/Eb | Ab7 | Db | Db/F | Ab7/C | Ab7 | Fm7b5/B | Bb7 | Eb7 | Ebm7 | Ab7 | % |
"""
HARMONIA = "Ab7 | % | % | % |" + PRIMEIRA + SEGUNDA * 2 + TRIO + "Ab7 | % | % | % | % | % | % | % |" + PRIMEIRA + SEGUNDA * 2


def c(k: int) -> F:
    return F(3 * (k - 1))


def monta() -> Arranjo:
    f = Fonte("027-valsa-do-minuto")
    a = Arranjo(27, "valsa-do-minuto", "Valsa do Minuto (Op. 64 nº 1)", "Minute Waltz (Op. 64 No. 1)", "classicos", tom=(1, False), formula=(3, 4),
                bpm=215, fonte=f, compositor="Frédéric Chopin", ano="1847",
                curiosidade="O \"minuto\" do apelido queria dizer pequeno, uma valsa em miniatura. Chopin não esperava que a tocassem em "
                            "um minuto.",
                curiosidade_en="The \"minute\" in the nickname meant small, a miniature waltz. Chopin never meant it to be played in one "
                               "minute.")
    a.fim = c(141)
    mel = a.faixa("MELODY", "flute", "Flauta", pan=-0.1, reverb=0.25)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinete", nivel=-1, pan=0.3, reverb=0.25)
    celesta = a.faixa("COUNTER", "celesta", "Celesta", nivel=-1, pan=-0.35, reverb=0.35)
    harpa = a.faixa("HARMONY", "harp", "Harpa", nivel=2, pan=0.2, reverb=0.25)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas", nivel=-1, pan=-0.2, reverb=0.35)
    baixo = a.faixa("BASS", "pizzicato", "Baixo em pizzicato", nivel=2, pan=0.05, reverb=0.25)
    fundo = a.faixa("SUB", "double-bass", "Contrabaixo", nivel=-6, reverb=0.2)

    # a corrida final sobe além da flauta: ela desce uma oitava, e a celesta fica com a altura escrita
    corrida = c(136) + F(5, 2)
    a.melodia(F(0), corrida, F(0))
    a.melodia(corrida, c(139), corrida, transpoe=-12)
    a.melodia(c(139), a.fim, c(139))
    a.corrige(c(100) + F(5, 2), 70, "falta o bemol na fonte: a mesma frase no c. 12 tem Si bemol, e a segunda fonte também")
    tema = list(mel.sons)
    a.trinado(c(85), 2, F(1, 4))

    direita, esquerda = f.le(F(0), a.fim, 0), f.le(F(0), a.fim, 1)
    graves = [s for s in ataques(esquerda) if s.inicio % 3 == 0]
    baixo.poe(toca([s for s in graves if s.altura < 55], 0.9))
    fundo.poe([replace(s, altura=s.altura - 12 if s.altura >= 40 else s.altura, duracao=F(2)) for s in graves if s.altura < 55])
    harpa.poe(menos(esquerda, graves))
    do_tema = {(m.inicio, m.altura) for m in tema} | {(c(100) + F(5, 2), 71)}  # o Si natural errado também não fica na harpa
    internas = [s for s in direita if (s.inicio, s.altura) not in do_tema and s.inicio < corrida]
    harpa.poe(internas)
    # a linha que anda sob a segunda parte (Lá, Si bemol, Dó, Ré bemol) é do clarinete
    clarinete.poe([s for s in graves if s.altura >= 55], forca=4)

    harmonia = a.acordes(progressao(HARMONIA, F(3)))
    oitava_abaixo = lambda x, y, forca=0: clarinete.poe([s for s in move(corta(tema, x, y), transpoe=-12) if s.altura >= 50], forca=forca)
    oitava_abaixo(c(37), c(45), -5)
    oitava_abaixo(c(48) + 1, c(52), -5)
    oitava_abaixo(c(109), c(117), -4)
    oitava_abaixo(c(125), c(133), -2)
    clarinete.poe(sem_choques(contracanto(harmonia, c(53), c(69), (55, 67), tema, F(3)), tema))
    clarinete.poe(sem_choques(contracanto(harmonia, c(77), c(85), (55, 67), tema, F(3)), tema))
    cordas.poe(sem_choques(camada(harmonia, c(37), c(52) + 1, (50, 62)), tema), forca=-5)
    cordas.poe(sem_choques(camada(harmonia, c(53), c(85), (53, 66)), tema))
    cordas.poe(sem_choques(camada(harmonia, c(125), c(137), (50, 62)), tema), forca=-2)
    cordas.poe(camada(harmonia, c(140), a.fim, (53, 68)), forca=4)
    # celesta: o tilintar que a mão direita dá antes de cada compasso do trio, a volta do tema e a corrida final
    celesta.poe([s for s in tema if c(69) <= s.inicio < c(79) and s.duracao == F(1, 8)], forca=8)
    celesta.poe(corta(tema, c(101), c(109)), transpoe=12, forca=-6)
    celesta.poe(corta(tema, c(125), corrida), transpoe=12, forca=-8)
    celesta.poe(move(f.le(corrida, c(139), 0), corrida), forca=2)
    a.fermata(F(3))
    celesta.poe(move(corta(mel.sons, c(140), a.fim), transpoe=24), forca=4)

    for k, tipo, rotulo in [(1, "A", "O cachorrinho corre"), (21, "B", "Atrás do próprio rabo"), (37, "B", "O clarinete corre junto"), (53, "C", "Pausa para respirar"),
                            (69, "C", "Sininhos na coleira"), (85, "BREAK", "O trinado prende o fôlego"), (89, "A", "Corre de novo"),
                            (109, "B", "Atrás do rabo, outra vez"), (125, "B", "Todos juntos"), (137, "OUTRO", "A última corrida")]:
        a.secao(c(k), tipo, rotulo)
    a.dinamica((0, 56), (c(5), 66), (c(9), 76), (c(13), 66), (c(17), 78), (c(20), 74), (c(21), 72), (c(25), 82), (c(28), 72), (c(29), 74), (c(33), 84),
               (c(36), 74), (c(37), 78), (c(41), 88), (c(44), 80), (c(49), 90), (c(52), 80), (c(52) + 2, 60), (c(57), 68), (c(64), 64), (c(66), 74),
               (c(69), 60), (c(69), 56), (c(75), 62), (c(80), 74), (c(84), 64), (c(85), 58), (c(88), 74), (c(89), 58), (c(93), 68), (c(97), 78), (c(101), 68),
               (c(105), 80), (c(109), 74), (c(113), 84), (c(117), 78), (c(121), 88), (c(124), 80), (c(125), 86), (c(129), 94), (c(133), 90), (c(136), 98),
               (c(137), 104), (c(139), 92), (c(140), 90), (a.fim, 84))
    for x, y in [(1, 5), (5, 9), (9, 13), (13, 17), (17, 21), (21, 25), (25, 29), (29, 33), (33, 37), (37, 41), (41, 45), (45, 49), (49, 53), (53, 57),
                 (57, 61), (61, 65), (65, 69), (69, 73), (73, 77), (77, 81), (81, 85), (89, 93), (93, 97), (97, 101), (101, 105), (105, 109), (109, 113),
                 (113, 117), (117, 121), (121, 125), (125, 129), (129, 133), (133, 137)]:
        a.frase(c(x), c(y), 6)
    a.desliza(F(0), c(5), 262)  # parte devagar e pega velocidade, como sempre se toca
    a.respira(c(37), 0.9, F(2))
    a.andamento(c(52) + 2, 226)  # sostenuto
    a.respira(c(69), 0.85, F(3))
    a.desliza(c(80), c(84), 200)
    a.andamento(c(85), 190)
    a.desliza(c(85), c(93), 264)
    a.andamento(c(125), 268)
    a.desliza(c(138), c(140), 170)
    a.andamento(c(140), 130)
    a.acorde_final(2.2)
    return a
