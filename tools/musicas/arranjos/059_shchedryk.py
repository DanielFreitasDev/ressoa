"""Shchedryk (Carol of the Bells), para quarteto de cordas, celesta e sinos. A peça inteira, com a repetição.

As quatro vozes do coro vão para o quarteto como estão escritas: soprano no violino, contralto e tenor nas violas, baixo no
violoncelo. A primeira passagem é quase só o quarteto; na repetição entram a celesta, os sinos e as dobras do ponto alto.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Acorde, Arranjo, Fonte, Som, acordes_das_notas, corta


def c(k: int) -> F:
    """Começo do compasso k, contado de 1 como na partitura."""
    return F(3 * (k - 1))


def monta() -> Arranjo:
    f = Fonte("059-shchedryk")
    a = Arranjo(59, "shchedryk", "Shchedryk (Carol of the Bells)", "Shchedryk (Carol of the Bells)", "natal", tom=(7, True), formula=(3, 4),
                bpm=158, fonte=f, compositor="Mykola Leontovych", ano="1916",
                curiosidade="Leontovych construiu toda a peça sobre um motivo de apenas quatro notas.",
                curiosidade_en="Leontovych built the whole piece on a motif of just four notes.")
    a.fim = c(70)

    a.faixa("MELODY", "violin", "Violino", reverb=0.35)
    viola1 = a.faixa("COUNTER", "viola", "Viola, contralto", nivel=1, pan=-0.25, reverb=0.35)
    viola2 = a.faixa("HARMONY", "viola", "Viola, tenor", nivel=10, pan=0.2, reverb=0.35)
    celo = a.faixa("BASS", "cello", "Violoncelo", nivel=2, pan=0.1, reverb=0.3)
    contrabaixo = a.faixa("BASS", "double-bass", "Contrabaixo, oitava abaixo", nivel=-1, reverb=0.25)
    cordas = a.faixa("COUNTER", "string-ensemble", "Naipe de cordas", nivel=5, pan=-0.1, reverb=0.4)
    celesta = a.faixa("COUNTER", "celesta", "Celesta", nivel=0, pan=0.35, reverb=0.4)
    sinos = a.faixa("COUNTER", "tubular-bells", "Sinos", nivel=-3, pan=-0.35, reverb=0.5)

    contralto, tenor, grave = (f.le(F(0), c(69), p) for p in (1, 2, 3))
    # na repetição, o violino sobe uma oitava no ponto alto e o naipe fica com o registro escrito
    m = a.melodia(c(1), c(49), c(1)) + a.melodia(c(49), c(61), c(49), transpoe=12) + a.melodia(c(61), c(69), c(61))
    a.fermata(F(4))
    viola1.poe(contralto)
    viola2.poe(tenor)
    celo.poe(grave)
    a.acordes(acordes_das_notas(f.le(F(0), c(68), [0, 1, 2, 3]), F(0), c(68), F(3)))

    # o contrabaixo dobra os dois pontos altos, e o naipe reforça a melodia
    for de, ate in ((21, 33), (45, 61)):
        contrabaixo.poe([s for s in corta(grave, c(de), c(ate)) if s.altura >= 40], transpoe=-12)
    cordas.poe(corta(m, c(21), c(29)), forca=-4)
    cordas.poe(corta(m, c(49), c(61)), transpoe=-12)
    cordas.poe(corta(tenor, c(53), c(61)), forca=-6)

    # celesta: responde uma oitava acima, de leve na primeira vez e do começo ao fim na repetição
    celesta.poe(corta(m, c(9), c(17)), transpoe=12, forca=-4)
    celesta.poe(corta(m, c(34), c(49)), transpoe=12)
    celesta.poe(corta(m, c(49), c(61)), forca=-2)
    celesta.poe(corta(m, c(61), c(65)), transpoe=12, forca=-4)
    # nos compassos 65 a 67 só o tenor guarda as quatro notas; a celesta as repete como sino ao longe
    celesta.poe(corta(tenor, c(65), c(68)), transpoe=24, forca=-6)

    # sinos: um toque por compasso, com a nota do baixo ou a quinta, sempre entre Dó4 e Sol5
    toque = lambda k, altura, forca=0: Som(c(k), F(3), altura, forca)
    sinos.poe([replace(toque(1, 67, 8), duracao=F(9))])
    sinos.poe([toque(k, 67, 2 if k % 2 else -4) for k in range(17, 21)])
    sinos.poe([toque(k, n) for k, n in zip(range(21, 25), (67, 74, 72, 67))])
    sinos.poe([toque(k, 62) for k in range(25, 29)])
    sinos.poe([replace(toque(33, 67), duracao=F(9))])
    sinos.poe([toque(k, n, -2) for k, n in zip(range(41, 49), (75, 70, 72, 67, 72, 67, 72, 67))])
    sinos.poe([toque(k, 67 if k % 2 else 74, 2) for k in range(49, 53)])
    sinos.poe([toque(k, n, 4) for k, n in zip(range(53, 57), (67, 74, 72, 67))])
    sinos.poe([toque(k, 62, 4) for k in range(57, 61)])
    sinos.poe([toque(k, 67, 2 * (65 - k)) for k in (65, 66, 67)])

    # o motivo aparece uma última vez, em terças, e cai no Sol: violino e viola sozinhos, e um toque de sino para fechar
    a.acordes([(c(68), Acorde(7, "MINOR"))])
    fim = c(68) + 2
    viola1.sons = [replace(s, duracao=F(4)) if s.inicio == fim else s for s in viola1.sons]
    sinos.poe([Som(fim, F(4), 67, 0)])
    celesta.poe([Som(fim, F(4), 79, -4), Som(fim, F(4), 91, -8)])
    celo.poe([Som(fim, F(4), 43)])
    contrabaixo.poe([Som(fim, F(4), 31)])

    for k, tipo, rotulo in ((1, "INTRO", "Quatro notas"), (5, "A", "O quarteto se junta"), (17, "BUILD", "Subindo"), (21, "B", "Todos os sinos"),
                            (25, "BRIDGE", "Escada"), (34, "A", "De novo, com celesta"), (49, "BUILD", "Subindo"), (53, "C", "O ponto alto"),
                            (61, "OUTRO", "Os sinos se afastam")):
        a.secao(c(k), tipo, rotulo)
    a.dinamica((c(1), 48), (c(5), 50), (c(9), 56), (c(13), 64), (c(17), 72), (c(21), 88), (c(24), 84), (c(25), 74), (c(28), 82), (c(29), 74),
               (c(33), 56), (c(34), 50), (c(37), 54), (c(41), 62), (c(45), 74), (c(49), 84), (c(53), 104), (c(56), 98), (c(57), 94), (c(60), 104),
               (c(61), 84), (c(65), 60), (c(68), 50), (fim, 54))
    for k in (*range(1, 33, 4), *range(37, 65, 4)):
        a.frase(c(k), c(k + 4), 5)
    a.desliza(c(13), c(21), 166)
    a.desliza(c(29), c(34), 156)
    a.desliza(c(41), c(53), 172)
    a.respira(c(53), 0.9, F(3, 2))
    a.desliza(c(61), c(65), 156)
    a.desliza(c(65), c(68), 112)
    a.desliza(c(68), fim, 76)  # a fonte pede a metade do andamento aqui
    return a
