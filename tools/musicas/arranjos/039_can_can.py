"""Can-Can, para sanfona, xilofone e banda. Galope inteiro, com o tema famoso adiantado para a abertura.

A partitura só chega ao tema no c. 81. Aqui ele aparece leve logo depois da chamada (c. 1-4), e depois o galope segue
do c. 17 ao fim como está escrito. O c. 96 termina em Lá, que é onde o c. 17 começa.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, ataques, menos, monta_trechos, superior, toca
from levadas import BUMBO, CAIXA, PANDEIRO, PRATO, TRIANGULO_MUDO

BARRA = F(2)
CAIXA_LEVE = 40


def c(k: int) -> F:
    """Começo do compasso k da partitura."""
    return F(2 * (k - 1))


FORMA = [(1, 5, 0), (81, 97, 4), (17, 81, 20), (81, 130, 84)]  # (do compasso, até o compasso, compasso na música)
TRECHOS = [(c(x), c(y), BARRA * em) for x, y, em in FORMA]


def n(k: int, volta: int = 0) -> F:
    """Onde o compasso k da partitura toca na música; `volta` 1 é a segunda vez do tema."""
    return [em + c(k) - de for de, ate, em in TRECHOS if de <= c(k) < ate][volta]


def monta() -> Arranjo:
    f = Fonte("039-can-can")
    a = Arranjo(39, "can-can", "Can-Can (Orfeu no Inferno)", "Can-Can (Orpheus in the Underworld)", "classicos", tom=(2, False), formula=(2, 4), bpm=156,
                fonte=f, compositor="Jacques Offenbach", ano="1858",
                curiosidade="Saint-Saëns brincou com este galope no Carnaval dos Animais: tocado bem devagar, ele virou a dança das "
                            "tartarugas.",
                curiosidade_en="Saint-Saëns made fun of this galop in The Carnival of the Animals: played very slowly, it became the "
                               "dance of the tortoises.")
    a.fim = BARRA * 134
    a.faixa("MELODY", "accordion", "Sanfona", reverb=0.18)
    xilofone = a.faixa("COUNTER", "xylophone", "Xilofone", nivel=-3, pan=0.3, reverb=0.2)
    flautim = a.faixa("COUNTER", "flute", "Flautas", nivel=-3, pan=0.15, reverb=0.25)
    violinos = a.faixa("COUNTER", "string-ensemble", "Violinos", nivel=0, pan=-0.35, reverb=0.25)
    trompetes = a.faixa("HARMONY", "trumpet", "Trompetes", nivel=3, pan=-0.15, reverb=0.25)
    pizz = a.faixa("HARMONY", "pizzicato", "Cordas em pizzicato", nivel=6, pan=0.2, reverb=0.2)
    tuba = a.faixa("BASS", "tuba", "Tuba", reverb=0.18)
    percussao = a.faixa("DRUMS", "kit-orchestra", "Bumbo, caixa, pratos e triângulo", nivel=-2, reverb=0.22)

    # a sanfona fica na oitava que cabe nela; onde a redução dobra em cima, quem sobe são o xilofone e as flautas
    oitavas = [(17, 27, 0), (27, 29, -12), (29, 31, 0), (31, 33, -12), (33, 81, 0), (81, 99, -12), (99, 101, 0), (102, 103, -12), (103, 109, 0),
               (109, 121, -12), (121, 124, 0), (124, 125, -12), (125, 130, 0)]
    a.melodia(c(1), c(5), 0, transpoe=-12)
    a.melodia(c(81), c(97), n(81), transpoe=-12)
    a.melodia(c(101), c(101) + 1, n(101))
    a.melodia(c(101) + 1, c(102), n(101) + 1, transpoe=-12)
    for x, y, oitava in oitavas:
        a.melodia(c(x), c(y), n(x, 1 if 81 <= x < 97 else 0), transpoe=oitava)

    direita, esquerda = monta_trechos(f, TRECHOS, 0), monta_trechos(f, TRECHOS, 1)
    linha = superior(direita)
    dentro = menos(direita, linha)
    tema1, tema2 = (n(81), n(81) + 16 * BARRA), (n(81, 1), n(81, 1) + 16 * BARRA)
    entre = lambda sons, x, y: [s for s in sons if n(x, -1) <= s.inicio < n(y, -1) + BARRA]
    no = lambda sons, janela: [s for s in sons if janela[0] <= s.inicio < janela[1]]
    cabe = lambda sons, teto: [replace(s, altura=s.altura - 12) if s.altura > teto else s for s in sons]

    # baixo na tuba, acordes no pizzicato; as escadas em oitavas do final são da banda
    escada = entre(esquerda, 113, 120)
    oom = menos(esquerda, escada)
    graves = [s for s in ataques(oom) if s.altura < 60 and (s.inicio % 1 == 0 or s.altura <= 48 or sum(o.inicio == s.inicio for o in oom) == 1)]
    # onde o acorde se repete em colcheias, a tuba só marca os tempos
    tuba.poe(toca([replace(s, altura=s.altura - 12 if s.altura >= 45 else s.altura) for s in graves], 0.8))
    tuba.poe([replace(s, altura=s.altura if s.altura < 48 else s.altura - 12) for s in ataques(escada)])
    pizz.poe(menos(oom, graves))
    pizz.poe(escada)

    # quem dobra o tema em cada volta
    chamada = no(direita, (F(0), n(81)))
    violinos.poe(cabe(chamada, 88))
    trompetes.poe([s for s in no(esquerda, (F(0), n(81)))])
    xilofone.poe(no(linha, tema1))
    violinos.poe(entre(direita, 27, 28) + entre(direita, 31, 41))
    flautim.poe(entre(linha, 27, 34))
    trompetes.poe([s for s in entre(direita, 38, 40) if s.altura < 87])
    trompetes.poe([s for x in (41, 49, 79, 80) for s in entre(ataques(esquerda, "agudo"), x, x) if s.altura >= 54])
    # em Sol maior, flauta uma oitava acima; o xilofone entra na repetição
    flautim.poe(entre(linha, 42, 56), transpoe=12)
    xilofone.poe(entre(linha, 50, 57), transpoe=12, forca=-2)
    violinos.poe(entre(dentro, 42, 58) + entre(linha, 56, 58))
    violinos.poe(entre(direita, 59, 80), transpoe=0)
    flautim.poe(entre(linha, 67, 80))
    xilofone.poe(entre(linha, 71, 80))
    # segunda vez do tema: todos, com os trompetes na repetição
    metade = tema2[0] + 8 * BARRA
    xilofone.poe(no(linha, tema2))
    violinos.poe(cabe(no(direita, tema2), 88))
    flautim.poe(cabe(no(linha, tema2), 96))
    trompetes.poe([s for s in no(cabe(cabe(no(direita, tema2), 86), 86), (metade, tema2[1])) if s.altura >= 69])
    # daqui ao fim
    violinos.poe(cabe(entre(direita, 97, 120), 90) + entre(direita, 121, 129))
    trompetes.poe(entre(linha, 97, 104), transpoe=-12)
    flautim.poe(cabe(entre(linha, 97, 112), 96))
    xilofone.poe(entre(linha, 99, 100) + entre(linha, 103, 120))
    trompetes.poe([replace(s, altura=s.altura + 12) for s in ataques(escada, "agudo")])
    trompetes.poe([s for s in entre(direita, 121, 129) if 54 <= s.altura <= 86])
    flautim.poe([replace(s, altura=s.altura + 12) if s.altura < 84 else s for s in entre(linha, 121, 126)])
    xilofone.poe([s for s in entre(linha, 121, 127) if s.altura >= 65])

    # percussão: bumbo nos tempos e caixa nos contratempos
    def galope(x: F, y: F, bumbo: int, caixa: int, peca: int = CAIXA) -> None:
        t = x
        while t < y:
            percussao.poe([Som(t + j, F(1, 2), BUMBO, bumbo) for j in (0, 1)])
            percussao.poe([Som(t + j + F(1, 2), F(1, 4), peca, caixa) for j in (0, 1)])
            t += BARRA

    def rufo(x: F, y: F, de: int, ate: int) -> None:
        passos = int((y - x) * 4)
        percussao.poe([Som(x + F(j, 4), F(1, 8), CAIXA_LEVE, de + (ate - de) * j // passos + (2 if j % 4 == 0 else 0)) for j in range(passos)])

    percussao.poe([Som(t, F(1, 2), peca, 0) for t in (F(3, 2), F(2), F(4), F(5), F(6)) for peca in (BUMBO, CAIXA)])
    galope(*tema1, -14, -12, TRIANGULO_MUDO)
    galope(n(17), n(27), -8, -12, CAIXA_LEVE)
    galope(n(27), n(35), -4, -6)
    rufo(n(35), n(38), -20, -4)
    galope(n(38), n(42), 0, -2)
    galope(n(42), n(50), -14, -10, PANDEIRO)
    galope(n(50), n(57), -10, -6, PANDEIRO)
    galope(n(59), n(71), -4, -6)
    galope(n(71), n(79), -6, -8)
    rufo(n(75), n(81, 1), -24, 0)
    galope(*tema2, 2, 0)
    galope(n(97), n(105), 0, -2)
    rufo(n(105), n(113), -20, 0)
    galope(n(113), n(121), 4, 2)
    for t in [tema2[0], tema2[0] + 8, tema2[0] + 16, tema2[0] + 24, n(97), n(101), n(113), n(117), n(121), n(27), n(38), n(59), n(67)]:
        percussao.poe([Som(t, F(2), PRATO, -4 if t < tema2[0] else 2)])
    for k in range(121, 128):
        percussao.poe([Som(n(k), F(1, 2), peca, 4) for peca in (BUMBO, CAIXA)])
    rufo(n(128), n(129), -14, 0)
    percussao.poe([Som(n(129), F(2), peca, 8) for peca in (BUMBO, PRATO, CAIXA)])
    tuba.poe([Som(n(127) + 1, F(1), 38), Som(n(129), F(2), 38)])
    flautim.poe([Som(n(129), F(2), 90)])
    xilofone.poe([Som(n(129), F(2), 86)])
    # o último acorde fica soando
    a.fermata(F(3))
    for faixa in (xilofone, flautim, violinos, trompetes, pizz, tuba):
        faixa.sons = [replace(s, duracao=F(3)) if s.inicio == n(129) else s for s in faixa.sons]

    a.acordes(acordes_das_notas(direita + esquerda, F(0), a.fim, BARRA))
    a.tom(n(42), 7, False)
    a.tom(n(59), 2, False)
    for t, tipo, rotulo in [(0, "INTRO", "Chamada"), (n(81), "A", "O cancã, na ponta dos pés"), (n(17), "B", "Abre o galope"), (n(42), "C", "Em Sol maior"),
                            (n(59), "B", "O galope volta"), (n(71), "BUILD", "Prepara o salto"), (tema2[0], "DROP", "O cancã, com todos"),
                            (n(97), "B", "Saia rodando"), (n(105), "BUILD", "Rodopio"), (n(113), "OUTRO", "Final infernal")]:
        a.secao(t, tipo, rotulo)
    a.dinamica((0, 84), (n(81) - F(1, 2), 84), (n(81), 64), (n(89), 70), (n(17), 66), (n(26), 72), (n(27), 84), (n(33), 82), (n(35), 76), (n(38), 90), (n(41), 90),
               (n(42), 66), (n(50), 72), (n(57), 78), (n(59), 82), (n(70), 86), (n(71), 66), (n(79), 86), (tema2[0], 96), (tema2[1], 98), (n(97), 92), (n(104), 90),
               (n(105), 76), (n(113), 102), (n(121), 108), (n(126), 104), (a.fim, 110))
    for t in [n(81) + 8 * k for k in range(4)] + [n(17) + 8 * k for k in range(16)] + [tema2[0] + 8 * k for k in range(8)]:
        a.frase(t, t + 8, 5)
    a.andamento(n(27), 160)
    a.andamento(n(42), 156)
    a.andamento(n(59), 160)
    a.andamento(tema2[0], 164)
    a.andamento(n(113), 170)
    a.desliza(n(126), n(129), 112)
    a.acorde_final(2.2)
    return a
