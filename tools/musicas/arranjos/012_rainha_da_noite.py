"""Ária da Rainha da Noite, inteira: a flauta canta a linha da soprano, com a orquestra da partitura.

A coloratura sai destacada, nota por nota, como a voz faz. A fonte é a grade completa em MIDI.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas


def c(k: int) -> F:
    return F(4 * (k - 1))


def desfia(sons: list[Som]) -> list[Som]:
    """A fonte espreme as notinhas de passagem em um instante só; aqui cada uma ganha o seu lugar, logo antes da nota seguinte."""
    curtas = [s for s in sons if s.duracao == F(1, 8)]
    grupos: dict[F, list[Som]] = {}
    for s in curtas:
        grupos.setdefault(s.inicio, []).append(s)
    saida = [s for s in sons if s.duracao != F(1, 8)]
    for t, grupo in grupos.items():
        sobe = t < c(3)  # Lá, Si, Dó sustenido no contrabaixo da abertura; nos violinos é um grupeto, que desce
        for k, s in enumerate(sorted(grupo, key=lambda s: s.altura if sobe else -s.altura)):
            saida.append(Som(t - F(1, 8) * (len(grupo) - 1 - k), F(1, 8), s.altura, -6))
        primeira = t - F(1, 8) * (len(grupo) - 1)
        saida = [replace(s, duracao=primeira - s.inicio) if s.inicio < primeira < s.fim else s for s in saida]
    return sorted(saida, key=lambda s: s.inicio)


def monta() -> Arranjo:
    f = Fonte("012-rainha-da-noite")
    a = Arranjo(12, "rainha-da-noite", "Ária da Rainha da Noite", "Queen of the Night Aria (Der Hölle Rache)", "classicos", tom=(2, True), formula=(4, 4), bpm=144,
                fonte=f, compositor="Wolfgang Amadeus Mozart", ano="1791",
                curiosidade="Mozart escreveu a ária sob medida para a cunhada, Josepha Hofer, que alcançava notas agudíssimas, até o F6.",
                curiosidade_en="Mozart tailored the aria to his sister-in-law, Josepha Hofer, who could sing extremely high notes, up to "
                               "F6.")
    a.fim = c(100)
    voz = a.faixa("MELODY", "flute", "Flauta, a voz da rainha", reverb=0.25, gainDb=2.0)
    violinos = a.faixa("COUNTER", "string-ensemble", "Violinos I", nivel=-1, pan=-0.35, reverb=0.25)
    cordas = a.faixa("HARMONY", "string-ensemble", "Violinos II, violas e violoncelos", nivel=2, pan=0.25, reverb=0.25)
    oboes = a.faixa("HARMONY", "oboe", "Oboés", nivel=0, pan=0.15, reverb=0.3)
    fagotes = a.faixa("HARMONY", "bassoon", "Fagotes", nivel=0, pan=0.35, reverb=0.3)
    trompas = a.faixa("HARMONY", "horn", "Trompas e trompetes", nivel=0, pan=-0.2, reverb=0.35)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixos", nivel=1, reverb=0.2)
    timpano = a.faixa("EFFECTS", "timpani", "Tímpano", nivel=10, reverb=0.3)

    a.melodia(0, a.fim, 0, 8)
    a.corrige(c(31), 84, "Lá na primeira fonte; a segunda traz Dó, e a própria primeira traz Dó na repetição (compasso 42)")
    coloratura = [(24, 32), (36, 37), (38, 39), (40, 43), (74, 80)]
    for k, s in enumerate(voz.sons):
        if s.duracao == F(1, 2) and any(c(x) <= s.inicio < c(y) for x, y in coloratura):
            voz.sons[k] = replace(s, duracao=F(1, 4), forca=3 if s.inicio % 2 == 0 else 0)

    parte = [f.le(F(0), a.fim, p) for p in range(12)]
    violinos.poe(desfia(parte[3]))
    for p in (4, 5, 6):
        cordas.poe(desfia(parte[p]))
    oboes.poe(parte[1])
    # as flautas da orquestra descem uma oitava, para não cobrir a rainha; onde dobram os oboés, viram uma nota só
    juntas = {(s.inicio, s.altura) for s in parte[1]}
    oboes.poe([s for s in parte[0] if (s.inicio, s.altura - 12) not in juntas], transpoe=-12)
    fagotes.poe(parte[2])
    trompas.poe(parte[9], transpoe=-12)  # escritas uma oitava acima do som
    trompas.poe(parte[10])
    baixo.poe(desfia(parte[7]))
    timpano.poe(parte[11], transpoe=-5)  # o arquivo traz Sol e Ré onde soam Ré e Lá

    a.acordes(acordes_das_notas([s for p in (1, 2, 4, 5, 6, 7, 8) for s in parte[p]], F(0), a.fim, F(2)))
    a.tom(c(11), 5, False)
    a.tom(c(59), 2, True)
    for k, tipo, rotulo in [(1, "INTRO", "A orquestra treme"), (3, "A", "O inferno ferve"), (11, "B", "Em Fá maior"), (24, "C", "A coloratura"), (32, "BRIDGE", "Um respiro"),
                            (35, "C", "A coloratura de novo"), (44, "B", "Cadência"), (52, "BREAK", "Rejeitada para sempre"), (59, "B", "A ameaça cresce"),
                            (69, "BUILD", "Tercinas"), (80, "C", "Ouçam, deuses"), (93, "OUTRO", "O juramento")]:
        a.secao(c(k), tipo, rotulo)
    a.dinamica((0, 74), (c(2), 90), (c(3), 84), (c(7), 88), (c(8) + 2, 98), (c(10), 92), (c(11), 74), (c(13), 80), (c(17), 84), (c(18), 92), (c(20), 82), (c(20) + 2, 72),
               (c(23), 80), (c(24), 82), (c(28), 78), (c(30), 90), (c(32), 94), (c(33), 78), (c(35), 80), (c(39), 78), (c(41), 92), (c(43), 96), (c(44), 88),
               (c(47), 92), (c(48), 90), (c(51), 90), (c(52), 88), (c(52) + 2, 72), (c(58), 76), (c(59), 88), (c(62), 78), (c(65), 92), (c(67), 98), (c(68), 90), (c(69), 70),
               (c(73), 84), (c(77), 78), (c(79), 86), (c(80), 82), (c(82), 92), (c(85), 96), (c(88), 92), (c(90), 104), (c(92), 100), (c(93), 104), (c(94), 110),
               (c(95), 96), (c(97), 100), (c(98), 114), (a.fim, 112))
    for x, y in [(c(2) + 2, c(4) + 2), (c(5), c(6) + 2), (c(7), c(9)), (c(9) + 1, c(10) + 1), (c(11), c(12) + 2), (c(12) + 2, c(14) + 1), (c(14) + 1, c(16) + 1),
                 (c(16) + 1, c(18)), (c(18), c(20) + 2), (c(20) + 3, c(22) + 2), (c(22) + 3, c(24)), (c(24), c(28)), (c(28), c(32) + 1), (c(32) + 2, c(35)),
                 (c(35), c(39)), (c(39), c(43) + 1), (c(43) + 2, c(47) + 1), (c(59), c(61) + 1), (c(65), c(67) + 1), (c(69), c(73) + 1), (c(73), c(75) + 1),
                 (c(75), c(77)), (c(77), c(80)), (c(80), c(82) + 1), (c(85), c(87) + 1), (c(95), c(96) + 2)]:
        a.frase(x, y, 5)
    a.respira(c(24), 0.94)
    a.respira(c(69), 0.92)
    # "Ouçam, deuses da vingança": a voz fica sozinha, mais livre, e a orquestra fecha correndo
    a.andamento(c(93), 126)
    a.andamento(c(94), 96)
    a.andamento(c(95), 112)
    a.andamento(c(97), 144)
    a.desliza(c(98), c(99), 96)
    a.acorde_final(2.2)
    return a
