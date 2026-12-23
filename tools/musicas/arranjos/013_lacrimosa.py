"""Lacrimosa, do Réquiem: coro a quatro vozes, cordas que soluçam, clarinetes, trombones e tímpano.

O coro vem de uma partitura (a.ly) e as cordas de outra (b.ly), que tem também os dois compassos de introdução. A primeira
deixa em silêncio os dois compassos de orquestra antes da volta do tema; aqui a volta chega sem eles, como na segunda.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, corta


def c(k: int) -> F:
    return F(6 * (k - 1))


def monta() -> Arranjo:
    coro, cordas = Fonte("013-lacrimosa"), Fonte("013-lacrimosa", "b.ly")
    a = Arranjo(13, "lacrimosa", "Lacrimosa (Réquiem)", "Lacrimosa (Requiem)", "classicos", tom=(2, True), formula=(12, 8), bpm=61, fonte=coro,
                compositor="Wolfgang Amadeus Mozart", ano="1791",
                curiosidade="Mozart só escreveu os oito primeiros compassos do Lacrimosa. O resto foi completado depois da sua morte.",
                curiosidade_en="Mozart left only the first eight bars of the Lacrimosa; the movement was completed after his death.")
    a.fim = c(29)
    a.faixa("MELODY", "synth-choir", "Sopranos", reverb=0.45, gainDb=1.5)
    vozes = a.faixa("HARMONY", "synth-choir", "Contraltos, tenores e baixos", nivel=6, pan=0.15, reverb=0.45)
    violinos = a.faixa("COUNTER", "string-ensemble", "Violinos", nivel=3, pan=-0.3, reverb=0.35)
    violas = a.faixa("HARMONY", "viola", "Violas", nivel=1, pan=0.3, reverb=0.3)
    clarinetes = a.faixa("COUNTER", "clarinet", "Clarinetes", nivel=1, pan=-0.1, reverb=0.35)
    trombones = a.faixa("HARMONY", "trombone", "Trombones", nivel=5, pan=0.25, reverb=0.4)
    baixo = a.faixa("BASS", "cello", "Violoncelos", nivel=1, pan=0.1, reverb=0.3)
    timpano = a.faixa("EFFECTS", "timpani", "Tímpano", nivel=9, reverb=0.35)

    # os compassos 1 a 17 do coro entram depois da introdução; os dois de pausa ficam de fora
    trechos = [(F(0), F(102), c(3)), (F(114), F(168), c(20))]
    canto = [s for de, ate, em in trechos for s in a.melodia(de, ate, em)]
    a.corrige(c(11) + 2, 79, "Fá na primeira fonte; a segunda traz Sol, que é do acorde e segue o desenho dos dois compassos seguintes")
    canto = [Som(s.inicio, s.duracao, 79) if s.inicio == c(11) + 2 else s for s in canto]
    contralto, tenor, grave = ([Som(s.inicio + em, s.duracao, s.altura) for de, ate, em in trechos for s in coro.le(de, ate, p)] for p in (1, 2, 3))
    vozes.poe([s for s in contralto + tenor + grave if s.altura >= 43])

    violinos.poe(corta(cordas.le(F(0), a.fim, 3), F(0), c(3)))  # a introdução na oitava em que o tema volta depois
    violinos.poe([s for s in cordas.le(F(0), a.fim, 1) if s.inicio >= c(3)])
    violas.poe(cordas.le(F(0), a.fim, 2))
    linha = [s for s in cordas.le(F(0), a.fim, 4) if s.inicio < c(28)]
    baixo.poe(linha)
    baixo.poe([Som(c(28), F(6), 38)])  # a segunda fonte põe a quinta no baixo do último acorde; o coro, a tônica

    # os sopros dobram as vozes nos trechos fortes, como era costume na igreja
    fortes = [(c(7), c(9)), (c(11), c(15)), (c(20), a.fim)]
    for de, ate in fortes:
        clarinetes.poe(corta(canto, de, ate))
        trombones.poe(corta(tenor + grave, de, ate))
    for t, altura in [(c(7), 48), (c(8), 45), (c(8) + 3, 45), (c(11), 43), (c(12), 45), (c(13), 47), (c(14), 49), (c(14) + 3, 50),
                      (c(20), 50), (c(20) + F(9, 2), 45), (c(21), 50), (c(21) + F(9, 2), 45), (c(24) + 3, 45), (c(26), 50)]:
        timpano.poe([Som(t, F(3, 2), altura)])
    for de, ate, altura in [(c(25), c(25) + 6, 45), (c(27), c(28), 43)]:
        n = int((ate - de) * 4)
        timpano.poe([Som(de + F(k, 4), F(1, 4), altura, -16 + round(14 * k / n)) for k in range(n)])
    timpano.poe([Som(c(28), F(4), 50, 2)])

    tudo = canto + contralto + tenor + grave + cordas.le(F(0), a.fim, [2, 4])
    a.acordes(acordes_das_notas(tudo, F(0), a.fim, F(3, 2)))
    for k, tipo, rotulo in [(1, "INTRO", "As cordas soluçam"), (3, "A", "Lacrimosa"), (5, "BUILD", "Degrau por degrau"), (9, "B", "A meia voz"),
                            (11, "C", "Huic ergo"), (15, "BRIDGE", "Pie Jesu"), (20, "A", "O tema volta inteiro"), (22, "B", "Dona eis requiem"),
                            (26, "OUTRO", "Amém")]:
        a.secao(c(k), tipo, rotulo)
    a.dinamica((0, 54), (c(3), 58), (c(5), 58), (c(6), 70), (c(7), 82), (c(8), 98), (c(8) + 5, 94), (c(9), 66), (c(9), 58), (c(10), 64), (c(11), 72), (c(11), 92),
               (c(14), 96), (c(15), 78), (c(15), 58), (c(16), 60), (c(17), 70), (c(18), 74), (c(19), 70), (c(20), 92), (c(20), 98), (c(22), 100),
               (c(23), 92), (c(25), 90), (c(26), 86), (c(27), 88), (c(27), 100), (a.fim, 92))
    for x, y in [(c(1), c(3)), (c(3), c(4)), (c(4), c(5)), (c(9), c(10)), (c(10), c(11)), (c(11), c(12)), (c(12), c(13)), (c(13), c(15)), (c(15), c(17)),
                 (c(17), c(19)), (c(20), c(21)), (c(21), c(22)), (c(22) + 3, c(24)), (c(24), c(26))]:
        a.frase(x, y, 6)
    for k in (9, 11, 15, 20):
        a.respira(c(k), 0.9, F(3, 2))
    a.desliza(c(25), c(26), 54)
    a.andamento(c(26), 58)
    a.desliza(c(27), c(28), 51)
    a.andamento(a.fim - 6, 74)  # o acorde final enche o compasso: no andamento do fim ele duraria mais de 7 s
    return a
