"""Aleluia, de O Messias, para coro, cordas, trompetes, órgão e tímpanos.

Todas as partes são as da partitura. Sai só a fuga do meio (do c. 41 à metade do c. 51): o corte cai entre o acorde de Ré
e a subida de "King of Kings", que começa no Lá, a dominante. Sem ele a música passaria dos três minutos.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, menos, move, progressao, toca
from levadas import acordes

CORTE, VOLTA = F(162), F(202)  # no tempo da fonte
SOPRANO, CONTRALTO = 5, 6


def b(k: int) -> F:
    """Onde começa, na música, o compasso k da partitura."""
    return F(4 * (k - 1)) - (VOLTA - CORTE if k > 41 else 0)


def monta() -> Arranjo:
    f = Fonte("025-aleluia")
    a = Arranjo(25, "aleluia", "Aleluia (O Messias)", "Hallelujah Chorus (Messiah)", "classicos", tom=(2, False), formula=(4, 4), bpm=118, fonte=f,
                compositor=("Georg Friedrich Händel", "George Frideric Handel"), ano="1741",
                curiosidade="Händel compôs a música de O Messias inteiro em 24 dias, e a estreia foi em Dublin, em 1742.",
                curiosidade_en="Handel wrote the music for the whole of Messiah in 24 days, and it was first performed in Dublin in 1742.")
    a.fim = b(95)
    mel = a.faixa("MELODY", "synth-choir", "Sopranos", pan=-0.1, reverb=0.4)
    coro = a.faixa("HARMONY", "synth-choir", "Contraltos, tenores e baixos", nivel=8, pan=0.1, reverb=0.4)
    trompetes = a.faixa("COUNTER", "trumpet", "Trompetes", nivel=2, pan=0.35, reverb=0.35)
    cordas = a.faixa("COUNTER", "string-ensemble", "Violinos e violas", nivel=1, pan=-0.35, reverb=0.3)
    orgao = a.faixa("PAD", "pipe-organ", "Órgão", nivel=2, reverb=0.4)
    baixo = a.faixa("BASS", "cello", "Violoncelos", nivel=0, pan=0.15, reverb=0.25)
    fundo = a.faixa("SUB", "double-bass", "Contrabaixos", nivel=-4, reverb=0.25)
    timpanos = a.faixa("EFFECTS", "timpani", "Tímpanos", nivel=5, reverb=0.4)

    def le(partes: int | list[int], de: F = F(0), ate: F = f.fim) -> list[Som]:
        """As notas da fonte já no tempo da música, sem o trecho cortado."""
        antes, depois = f.le(de, min(ate, CORTE), partes), f.le(max(de, VOLTA), ate, partes) if ate > VOLTA else []
        sons = move(antes, de) + move(depois, max(de, VOLTA) - (VOLTA - CORTE))
        # c. 21, tempo 3: o segundo trompete tem Fá sustenido contra o acorde de Sol. É erro da fonte a; a segunda fonte tem Ré
        return [replace(s, altura=62) if s.inicio == b(21) + 2 and s.altura == 66 else s for s in sons]

    # a melodia é o soprano; onde ele descansa e a frase continua, quem canta é o contralto. Nos c. 17 a 19 o soprano cala,
    # como na partitura, e a frase fica com as outras três vozes em uníssono
    trocas = [(0, SOPRANO), (202, SOPRANO), (277, CONTRALTO), (283, SOPRANO), (294, CONTRALTO), (F(595, 2), SOPRANO),
              (301, CONTRALTO), (F(611, 2), SOPRANO), (376, None)]
    for (de, parte), (ate, _) in zip(trocas, trocas[1:]):
        ate = min(ate, CORTE) if de < CORTE else ate
        a.melodia(F(de), F(ate), F(de) if de < CORTE else F(de) - (VOLTA - CORTE), partes_=parte)

    vozes = le([5, 6, 7])
    baixos = [s for s in le(8) if s.inicio != F(323, 2)]  # o Lá que já era o começo da fuga cortada
    unissono = lambda s: b(17) <= s.inicio < b(19) + 3
    resto = menos(vozes, mel.sons) + baixos
    coro.poe([replace(s, forca=12) if unissono(s) else s for s in resto])
    orgao.poe(toca(vozes + baixos, 0.9))
    trompetes.poe(le(0))
    # nota longa de tímpano se toca rufando
    figura = F(1, 12)
    for s in le(1):
        rufa = s.inicio >= b(93)
        timpanos.poe([Som(s.inicio + k * figura, figura, s.altura, 0 if k == 0 else -14) for k in range(int(s.duracao / figura))] if rufa else [s])
    cordas.poe(le([3, 4]) + le(2, b(4)))
    cordas.poe(le(2, F(0), b(4)), forca=6)  # na abertura os primeiros violinos cantam
    continuo = [s for s in le(9) if s.inicio != F(323, 2)]
    baixo.poe(continuo)
    fundo.poe(toca([s for s in continuo if 40 <= s.altura <= 57], 0.9), transpoe=-12)
    fundo.poe([s for s in continuo if s.altura < 40])

    tudo = [s for p in range(10) if p != 1 for s in le(p)]  # o tímpano só tem Ré e Lá, e não diz qual é o baixo do acorde
    # nas frases em uníssono não há acorde para ler das notas; ali vale a harmonia que elas sugerem
    escrita = progressao("A | D D D A/C# | G A", F(4), b(12)) + progressao("D D A7 D/F# | G G G D/F# | A7 D", F(4), b(17))
    escrita += progressao("D", F(1), b(21) + 3)  # Fá sustenido e Lá dos trompetes, com o Ré que é do tímpano
    lida = [x for x in acordes_das_notas(tudo, F(0), a.fim, F(1, 2)) if not (b(12) <= x[0] < b(14) + 3 or b(17) <= x[0] < b(19) + 3 or b(21) + 3 <= x[0] < b(22))]
    harmonia = a.acordes(sorted(lida + escrita, key=lambda x: x[0]))
    orgao.poe(acordes("hino", harmonia, F(0), b(4), (54, 71), ritmo=[(F(0), F(3, 2), 0), (F(2), F(3, 2), -2)]))

    for k, tipo, rotulo in [(1, "INTRO", "Abertura das cordas"), (4, "A", "Aleluia!"), (12, "B", "Todos em uma só voz"), (22, "C", "As vozes se cruzam"),
                            (33, "BREAK", "Quase um sussurro"), (37, "A", "A resposta em coro cheio"), (52, "BUILD", "Subindo degrau por degrau"),
                            (69, "BRIDGE", "Para todo o sempre"), (75, "B", "Trompetes e tímpanos"), (88, "A", "Últimos aleluias"), (92, "OUTRO", "O grande final")]:
        a.secao(b(k), tipo, rotulo)
    a.dinamica((0, 78), (b(3), 84), (b(4), 88), (b(8), 90), (b(11), 92), (b(12), 80), (b(14), 84), (b(14) + 3, 96), (b(17), 96), (b(17), 80), (b(19), 84),
               (b(19) + 3, 98), (b(22), 96), (b(22), 78), (b(26), 84), (b(30), 90), (b(33), 96), (b(33) + 3, 94), (b(33) + 3, 58), (b(35), 56), (b(37), 54),
               (b(37) + 3, 54), (b(37) + 3, 100), (b(41), 98), (F(162), 76), (b(57), 78), (b(57), 82), (b(60), 84), (b(60), 88), (b(63), 90),
               (b(63), 93), (b(66), 96), (b(66), 100), (b(68), 104), (b(69), 96), (b(69) + 2, 84), (b(72), 92), (b(74), 92), (b(74) + 2, 86), (b(78), 94),
               (b(82), 98), (b(86), 102), (b(88), 98), (b(90), 104), (b(92), 112), (a.fim, 110))
    for x, y in [(b(4), b(6)), (b(6), b(8)), (b(8), b(10)), (b(10), b(12)), (b(12), b(14) + 3), (b(17), b(19) + 3), (b(22), b(25)), (b(25), b(28)),
                 (b(29), b(33)), (b(33) + 3, b(36)), (b(37) + 3, F(162)), (b(69), b(72)), (b(72), b(74) + 2), (b(78), b(81)), (b(86), b(88)), (b(88), b(92))]:
        a.frase(x, y, 5)
    a.respira(b(33) + 3, 0.86, F(2))
    a.respira(b(37) + 3, 0.86, F(2))
    a.respira(b(69), 0.92, F(1))
    a.andamento(b(33) + 3, 110)
    a.andamento(b(37) + 3, 118)
    a.desliza(b(91), b(92), 108)
    a.andamento(b(93), 66)  # Adagio: o acorde de Sol antes do último Ré
    a.desliza(b(93) + 2, b(94), 58)
    a.fermata(F(4))
    return a
