"""Gymnopédie nº 1, para piano: a primeira volta inteira (c. 1-39) e a segunda, já com o tema (c. 13-31), até o fim em menor (c. 40-47).

Satie escreveu a volta completa, desde a introdução. Aqui ela entra direto na segunda vez do tema, que tem os mesmos baixos,
para caber em três minutos.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, acordes_das_notas, ataques, menos, move, pedal

COMPASSO = F(3)


def monta() -> Arranjo:
    f = Fonte("047-gymnopedie-1")
    a = Arranjo(47, "gymnopedie-1", "Gymnopédie nº 1", "Gymnopédie No. 1", "classicos", tom=(2, False), formula=(3, 4), bpm=74, fonte=f,
                curiosidade_en="In 1897 Debussy orchestrated the first and third Gymnopédies and swapped their numbers.")
    volta = f.compasso(40)  # a segunda volta começa onde acaba o c. 39
    um = lambda n, t=0: f.compasso(n) + F(t)
    dois = lambda n, t=0: volta + (f.compasso(n) - f.compasso(13) if n < 40 else f.compasso(n) - f.compasso(40) + 19 * COMPASSO) + F(t)
    a.fim = dois(47) + COMPASSO

    piano = dict(reverb=0.32)
    mel = a.faixa("MELODY", "piano", "Canto", **piano)
    dentro = a.faixa("COUNTER", "piano", "Vozes de dentro", nivel=0, **piano)
    acordes = a.faixa("HARMONY", "piano", "Acordes", nivel=3, acento=0.4, **piano)
    grave = a.faixa("BASS", "piano", "Baixo", nivel=-4, **piano)

    a.melodia(um(1), um(40), F(0))
    a.melodia(um(13), um(32), dois(13))
    a.melodia(um(40), um(42), dois(40))
    a.melodia(um(42), um(43), dois(42), partes_=[0, 1])  # o Dó do segundo tempo está escrito só no acorde da outra pauta
    a.melodia(um(43), f.fim, dois(43))

    trechos = [(um(1), um(40), F(0)), (um(13), um(32), dois(13)), (um(40), f.fim, dois(40))]
    direita = [s for de, ate, em in trechos for s in move(f.le(de, ate, 0), em)]
    esquerda = [s for de, ate, em in trechos for s in move(f.le(de, ate, 1), em)]
    barras = [COMPASSO * k for k in range(int(a.fim / COMPASSO) + 1)]
    baixo = [s for s in ataques(esquerda) if s.inicio % COMPASSO == 0]
    grave.poe(pedal(baixo, barras))
    acordes.poe(pedal(menos(menos(esquerda, baixo), mel.sons), barras))
    dentro.poe(menos(direita, mel.sons))

    a.acordes(acordes_das_notas(direita + esquerda, F(0), a.fim, COMPASSO))

    a.secao(F(0), "INTRO", "Balanço")
    a.secao(um(5), "A", "Tema")
    a.secao(um(22), "B", "Sombra em menor")
    a.secao(um(32), "C", "Luz")
    a.secao(dois(13), "A", "O tema volta, mais suave")
    a.secao(dois(22), "B", "Sombra de novo")
    a.secao(dois(40), "OUTRO", "O fim em menor")

    a.dinamica((0, 56), (um(5), 58), (um(7), 66), (um(9), 58), (um(13), 60), (um(15), 68), (um(18), 66), (um(19), 58), (um(22), 58), (um(24, 2), 68), (um(26), 60),
               (um(28), 74), (um(31), 60), (um(32), 68), (um(33), 74), (um(36), 72), (um(39), 54), (dois(13), 52), (dois(15), 60), (dois(16), 54), (dois(18), 60),
               (dois(19), 50), (dois(22), 54), (dois(24, 2), 66), (dois(26), 58), (dois(28), 80), (dois(31), 62), (dois(40), 70), (dois(41), 76),
               (dois(44), 68), (dois(45), 56), (a.fim, 44))
    for de, ate in ((um(5), um(13)), (um(13), um(22)), (um(22), um(26, 2)), (um(26, 2), um(31, 2)), (um(32), um(40)), (dois(13), dois(22)),
                    (dois(22), dois(26, 2)), (dois(26, 2), dois(31, 2)), (dois(40), a.fim)):
        a.frase(de, ate, 6)
    for t, fator in ((um(13), 0.95), (um(22), 0.93), (um(32), 0.95), (dois(13), 0.84), (dois(22), 0.93), (dois(40), 0.9)):
        a.respira(t, fator)
    a.desliza(dois(44), dois(47), 56)
    return a
