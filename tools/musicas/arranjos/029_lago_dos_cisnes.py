"""O Lago dos Cisnes, cena do segundo ato, para orquestra. O trecho inteiro da redução de Langer, 70 compassos.

O oboé canta o tema sobre cordas em trêmulo e harpa. Depois as trompas o tomam, o canto sobe em tercinas até o
tutti e some no lago. A redução escreve o trêmulo como duas notas que se alternam; aqui ele volta às cordas.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, corta, inferior, superior
from levadas import BUMBO, PRATO

SURDO_GRAVE = 35


def c(k: int, tempo=0) -> F:
    return F(4 * (k - 1)) + F(tempo)


# Onde o acorde do trêmulo não dura meio compasso: tempos em que ele troca. Com um só, ele vale o compasso inteiro.
TROCAS = {4: (0, 2, 3, F(7, 2)), 5: (0, 1, 2, 3), 6: (0, 2, 3), 7: (0, 1, 2, 3), 8: (0, 1, 2, 3, F(7, 2)), 13: (0, 1, 2, 3),
          16: (0, 2, 3), 21: (0, 2, 3), 25: (0, 2, 3), 30: (0, 2, 3),
          43: (0,), 45: (0,), 46: (0,), 47: (0,), 52: (0,), 53: (0, 1, 2, 3)}


def janelas(de: int, ate: int) -> list[tuple[F, F]]:
    cortes = [c(k, t) for k in range(de, ate) for t in TROCAS.get(k, (0, 2))] + [c(ate)]
    return list(zip(cortes, cortes[1:]))


def tremulo(sons: list[Som], trechos: list[tuple[F, F]], teto: int = 79) -> list[Som]:
    """Os sons de cada trecho divididos em dois grupos que se alternam em semicolcheias, sem deixar buraco."""
    saida = []
    for de, ate in trechos:
        alturas = sorted({s.altura for s in sons if de <= s.inicio < ate and s.altura <= teto})
        for i, altura in enumerate(alturas):
            t = de + F(i % 2, 4)
            while t < ate:
                saida.append(Som(t, min(F(1, 2), ate - t), altura, -3 if i % 2 else 0))
                t += F(1, 2)
    return saida


def harpejo(sons: list[Som], trechos: list[tuple[F, F]], base: int, teto: int) -> list[Som]:
    """A harpa sobe e volta pelas notas do acorde que a partitura traz no trecho."""
    saida = []
    for de, ate in trechos:
        classes = {s.altura % 12 for s in sons if de <= s.inicio < ate}
        escada = [n for n in range(base, teto + 1) if n % 12 in classes]
        volta = escada + escada[-2:0:-1]
        for i in range(int((ate - de) * 4)):
            saida.append(Som(de + F(i, 4), min(F(3, 2), ate - de - F(i, 4)), volta[i % len(volta)], 2 if i == 0 else -2))
    return saida


def monta() -> Arranjo:
    f = Fonte("029-lago-dos-cisnes")
    a = Arranjo(29, "lago-dos-cisnes", "O Lago dos Cisnes (Cena, Ato II)", "Swan Lake (Scene, Act II)", "classicos", tom=(11, True),
                formula=(4, 4), bpm=82, fonte=f, compositor=("Piotr Ilitch Tchaikovsky", "Pyotr Ilyich Tchaikovsky"), ano="1876",
                curiosidade="O balé estreou no Teatro Bolshoi, em Moscou, em 1877.",
                curiosidade_en="The ballet premiered at the Bolshoi Theatre in Moscow in 1877.")
    a.fim = c(71)
    a.faixa("MELODY", "oboe", "Oboé", pan=-0.05, reverb=0.35)
    violinos = a.faixa("COUNTER", "violin", "Violinos", nivel=4, pan=-0.35, reverb=0.35)
    trompas = a.faixa("COUNTER", "horn", "Trompas", nivel=5, pan=0.3, reverb=0.4)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas em trêmulo", nivel=5, reverb=0.35)
    madeiras = a.faixa("HARMONY", "clarinet", "Clarinetes", nivel=3, pan=0.2, reverb=0.35)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa", nivel=3, pan=-0.25, reverb=0.4)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixos", reverb=0.25)
    percussao = a.faixa("DRUMS", "kit-orchestra", "Bumbo e pratos", nivel=-2, reverb=0.4)

    # a melodia passa de uma pauta a outra; o oboé a mantém na própria oitava
    a.melodia(c(2), c(19), c(2))
    a.melodia(c(19), c(38), c(19), partes_=2, transpoe=12)
    a.melodia(c(38), c(48), c(38), transpoe=-12)
    a.melodia(c(48), c(50, 1), c(48), partes_=1)
    a.melodia(c(50, 1), c(51), c(50, 1), partes_=2)
    a.melodia(c(51), c(52), c(51), partes_=2, transpoe=12)
    a.melodia(c(52), c(53), c(52), transpoe=-12)
    a.melodia(c(53), c(64), c(53), partes_=1)
    a.melodia(c(64), c(68), c(64), partes_=3, transpoe=12)
    a.melodia(c(70), c(71), c(70), partes_=2)
    a.fermata(F(3))

    p = [f.le(F(0), a.fim, k) for k in range(4)]
    tudo = [s for parte in p for s in parte]

    # violinos: dobram o oboé quando o canto sobe, depois levam o tutti uma oitava acima
    violinos.poe(corta(superior(p[0]), c(14), c(19, 1)))
    violinos.poe(corta(superior(p[2]), c(26), c(38)), transpoe=12)
    violinos.poe(corta(superior(p[0]), c(38), c(48)))
    violinos.poe(corta(p[0], c(48), c(50)))
    violinos.poe(corta(p[0], c(52), c(53)))
    # tutti: a redução quebra o canto em oitavas (Si5, Si6); a de cima passa da extensão, então desce e o arco repete a nota
    violinos.poe([Som(s.inicio, s.duracao, s.altura - 12 * (i % 2)) for i, s in enumerate(corta(p[0], c(53), c(60)))])
    violinos.poe(corta(inferior(p[0]), c(60), c(64)))

    # trompas: o tema no registro em que está escrito, o canto das tercinas e o corpo do tutti
    trompas.poe(corta(superior(p[2]), c(19), c(38)))
    trompas.poe(corta(p[2], c(38), c(48)), forca=-6)
    trompas.poe(corta(p[2], c(48), c(52)) + corta(p[2], c(52), c(60)), forca=-4)
    trompas.poe(corta(superior(p[3]), c(64), c(68)), forca=-2)

    # clarinetes: as tercinas da redução, uma oitava abaixo para não cobrir o canto
    madeiras.poe(corta(p[0] + p[1], c(26), c(38)), transpoe=-12)
    madeiras.poe(corta(p[1], c(38), c(48)))
    madeiras.poe(corta(p[2], c(48), c(50, 1)) + corta(p[1], c(52), c(53)))

    # cordas: trêmulo do primeiro ao último compasso
    cordas.poe(tremulo(p[2], janelas(1, 9)))
    cordas.poe([Som(c(9), F(2), n) for n in (59, 62, 66)] + [Som(c(9, 2), F(2), n) for n in (59, 62, 66)])
    # nos c. 12 e 16 o Lá é só passagem do arpejo: fica na harpa, para o trêmulo não prendê-lo contra o acorde de Mi menor
    passagem = lambda s: s.altura == 69 and (c(12) <= s.inicio < c(12, 2) or c(16) <= s.inicio < c(16, 2))
    cordas.poe(tremulo([s for s in p[1] + p[2] if not passagem(s)], janelas(10, 19), 76))
    # do 19 em diante a segunda voz já traz o tema, que não entra no trêmulo
    cordas.poe(tremulo(p[1] + [Som(s.inicio, s.duracao, s.altura - 12) for s in p[0]], janelas(19, 26), 76))
    for de, ate in janelas(26, 38):
        cordas.poe([Som(de, ate - de, n) for n in sorted({s.altura - 24 for s in p[0] + p[1] if de <= s.inicio < ate}) if n >= 52])
    firmes = [s for s in p[1] if (s.inicio % 4) != F(10, 3)]  # sem a nota de passagem do fim do compasso
    cordas.poe(tremulo(firmes, janelas(38, 46), 76) + tremulo(p[2], janelas(46, 48)))
    cordas.poe(tremulo(p[2], janelas(52, 60) + [(c(k), c(k + 1)) for k in range(60, 70)]))
    cordas.poe([Som(c(70), F(3), n) for n in (54, 59, 62)])

    # harpa: desfaz os acordes do tema; nas tercinas do meio toca o que está escrito
    harpa.poe(harpejo(p[2] + p[3], janelas(2, 9), 47, 71) + harpejo(p[2], [(c(9), c(9, 2))], 47, 71))
    harpa.poe(corta(p[1] + p[2], c(10), c(18)))
    harpa.poe(harpejo(p[2], [(c(k), c(k + 1)) for k in range(60, 68)], 47, 78))
    harpa.poe([Som(c(70) + F(i, 8), F(3) - F(i, 8), n, -2) for i, n in enumerate((47, 54, 59, 62, 66, 71))])

    # contrabaixos: a pauta de baixo; o Si solto do tema fica preso, como pedal
    grave = [s for s in inferior(p[3]) + [s for s in p[3] if s.altura >= 36 and s not in inferior(p[3])] if s.altura >= 28]
    solta = lambda s: F(3) if s.inicio in (c(2), c(5)) else max(F(1), s.duracao) if c(10) <= s.inicio < c(17) else s.duracao
    baixo.poe([Som(s.inicio, solta(s), s.altura) for s in grave if s.inicio < c(70)])
    baixo.poe([Som(c(70), F(3), 35), Som(c(70), F(3), 47)])

    # percussão: rufo que empurra para o tutti, pratos nos pontos altos
    percussao.poe([Som(c(36) + F(k, 4), F(1, 4), SURDO_GRAVE, -26 + k) for k in range(32)])
    for k in (38, 40, 42):
        percussao.poe([Som(c(k), F(2), PRATO, 0), Som(c(k), F(1), BUMBO, 2), Som(c(k + 1), F(1), BUMBO, -4)])
    percussao.poe([Som(c(45) + F(k, 4), F(1, 4), SURDO_GRAVE, -18 + k // 3) for k in range(48)])
    percussao.poe([Som(c(48), F(2), PRATO, 0), Som(c(48), F(1), BUMBO, 2), Som(c(52), F(2), PRATO, 2), Som(c(52), F(1), BUMBO, 4)])
    percussao.poe([Som(c(k, 1), F(1), BUMBO, -8) for k in range(56, 60)])

    a.acordes(acordes_das_notas(tudo, c(1), a.fim, F(2)))
    for k, tipo, rotulo in [(1, "INTRO", "Névoa no lago"), (2, "A", "O tema no oboé"), (10, "B", "O canto sobe"), (19, "A", "As trompas respondem"),
                            (26, "BUILD", "O lago se agita"), (38, "DROP", "Orquestra inteira"), (48, "BREAK", "Queda"),
                            (52, "A", "O tema em pedaços"), (60, "OUTRO", "Os cisnes somem")]:
        a.secao(c(k), tipo, rotulo)
    a.dinamica((0, 48), (c(2), 60), (c(9), 58), (c(10), 58), (c(11), 72), (c(11, 3), 62), (c(12), 64), (c(13), 78), (c(14), 62), (c(15), 74),
               (c(16), 76), (c(18), 88), (c(19), 88), (c(20), 84), (c(26), 84), (c(26, 2), 78), (c(30), 90), (c(31), 82), (c(34), 94), (c(37), 98),
               (c(38), 108), (c(42), 106), (c(44), 112), (c(48), 108), (c(51), 90), (c(52), 108), (c(56), 102), (c(60), 88), (c(63), 74),
               (c(64), 70), (c(68), 56), (a.fim, 44))
    for x, y in [(c(2), c(4)), (c(4), c(6)), (c(6), c(8)), (c(8), c(10)), (c(10), c(12)), (c(12), c(14)), (c(14), c(16)), (c(16), c(19)),
                 (c(19), c(21)), (c(21), c(23)), (c(23), c(26)), (c(27), c(29)), (c(29), c(31)), (c(31), c(34)), (c(60), c(64)), (c(64), c(68))]:
        a.frase(x, y, 8)
    for t, fator in [(c(6), 0.9), (c(10), 0.86), (c(14), 0.92), (c(19), 0.85), (c(26), 0.94), (c(52), 0.85)]:
        a.respira(t, fator)
    a.andamento(c(10), 88)
    a.andamento(c(19), 96)
    a.desliza(c(26), c(38), 112)
    a.desliza(c(47), c(52), 100)
    a.andamento(c(52), 112)
    a.desliza(c(59), c(67), 96)
    a.desliza(c(67), c(70, 2), 56)
    return a
