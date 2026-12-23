"""Canção do Toreador, para trompete e banda de ópera, a partir do prelúdio de Carmen.

O prelúdio guarda a canção no meio da marcha. Aqui ela vem primeiro e a marcha depois, sempre com emendas que a
partitura já tem: 51-100 (canção), 35-50 (marcha), 17-34 (episódio) e 101-119 (marcha e final).
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, ataques, menos, monta_trechos, superior
from levadas import BUMBO, CAIXA, PANDEIRO, PRATO, TRIANGULO_MUDO

BARRA = F(2)
CAIXA_LEVE = 40


def c(k: int) -> F:
    """Começo do compasso k da partitura."""
    return F(2 * (k - 1))


FORMA = [(51, 101, 0), (35, 51, 50), (17, 35, 66), (101, 120, 84)]  # (do compasso, até o compasso, compasso na música)
TRECHOS = [(c(x), c(y), BARRA * em) for x, y, em in FORMA]
TREMOLOS = [(31, F(15, 2)), (93, F(4)), (117, F(3))]  # compasso onde começa e quanto dura


def na_musica(k: int, t: F = F(0)) -> F:
    """Onde o compasso k da partitura toca na música."""
    return next(em + c(k) + t - de for de, ate, em in TRECHOS if de <= c(k) < ate)


def grave(s: Som) -> Som:
    """O baixo da redução, na oitava do contrabaixo."""
    return replace(s, altura=s.altura - 12 if s.altura >= 43 else s.altura)


def monta() -> Arranjo:
    f = Fonte("035-toreador")
    a = Arranjo(35, "toreador", "Canção do Toreador (Carmen)", "Toreador Song (Carmen)", "classicos", tom=(5, False), formula=(2, 4), bpm=114, fonte=f,
                compositor="Georges Bizet", ano="1875",
                curiosidade="A melodia do refrão aparece antes da ária: ela está no meio do prelúdio que abre a ópera.",
                curiosidade_en="The tune of the refrain is heard before the aria itself: it is in the middle of the prelude that opens "
                               "the opera.")
    a.fim = BARRA * 104
    a.faixa("MELODY", "trumpet", "Trompete", reverb=0.25)
    flautas = a.faixa("COUNTER", "flute", "Flautas e flautim", nivel=-2, pan=0.3, reverb=0.3)
    violinos = a.faixa("COUNTER", "string-ensemble", "Violinos", nivel=3, pan=-0.3, reverb=0.3)
    pizz = a.faixa("HARMONY", "pizzicato", "Cordas em pizzicato", nivel=4, pan=-0.15, reverb=0.25)
    trompas = a.faixa("HARMONY", "horn", "Trompas", nivel=2, pan=0.2, reverb=0.3)
    trombones = a.faixa("HARMONY", "trombone", "Trombones", nivel=-1, pan=0.35, reverb=0.3)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixos", nivel=1, reverb=0.2)
    percussao = a.faixa("DRUMS", "kit-orchestra", "Bumbo, caixa, pratos e pandeirola", nivel=-2, reverb=0.3)

    # O trompete canta na oitava da voz; onde a redução dobra a melodia em cima, ele fica embaixo e os violinos sobem.
    em_cima = [(51, 79, 0), (79, 101, -12), (35, 51, -12), (17, 27, 0), (27, 29, -12), (29, 35, 0), (101, 120, -12)]
    for x, y, oitava in em_cima:
        if x == 51:
            x = 55  # os quatro primeiros compassos são só acompanhamento
        a.melodia(c(x), c(y), na_musica(x), transpoe=oitava)
    for k, nota, oitava in [(57, 70, 0), (65, 70, 0), (81, 82, -12), (89, 82, -12)]:
        a.apojatura(na_musica(k), [nota + oitava])
    for k, intervalo in [(38, 2), (42, 1), (46, 2), (104, 2), (108, 1), (112, 2)]:
        a.trinado(na_musica(k), intervalo)

    direita, esquerda = monta_trechos(f, TRECHOS, 0), monta_trechos(f, TRECHOS, 1)
    tremolos = [(na_musica(k), na_musica(k) + dura) for k, dura in TREMOLOS]
    treme = lambda s: any(x <= s.inicio < y for x, y in tremolos)
    entre = lambda sons, x, y: [s for s in sons if na_musica(x) <= s.inicio < na_musica(y) + BARRA]

    # mão esquerda: nos tempos a nota de baixo, no resto os acordes; as respostas em tercinas são das cordas
    passagens = [s for x, de, dura in [(74, F(1, 2), F(1, 2)), (77, F(1, 2), F(7, 2)), (97, F(1, 2), F(2)), (99, F(1, 2), F(3, 2))]
                 for s in esquerda if na_musica(x, de) <= s.inicio < na_musica(x, de) + dura]
    acompanha = menos(esquerda, passagens)
    fundos = []
    for s in ataques(acompanha):
        sozinha = sum(o.inicio == s.inicio for o in acompanha) == 1
        if s.inicio % 1 == 0 or sozinha or s.altura < 45:
            fundos.append(s)
    baixo.poe([grave(s) for s in fundos])
    blocos = menos(acompanha, fundos)

    # primeira vez da canção: pizzicato e trompete; a flauta entra na segunda frase
    cancao = entre(direita, 51, 78)
    cantado = [s for s in superior(cancao) if s.inicio >= na_musica(55)]
    pizz.poe([s for s in entre(blocos, 51, 76)] + [s for s in menos(cancao, cantado) if s.altura >= 60 and s.inicio < na_musica(77)])
    flautas.poe([s for s in cantado if na_musica(63) <= s.inicio < na_musica(77)], transpoe=12, forca=-3)
    trompas.poe([s for s in passagens if s.inicio < na_musica(77)] + [s for s in entre(blocos, 73, 78)])
    subida = [s for s in cantado if s.inicio >= na_musica(77)]
    violinos.poe(subida + menos([s for s in cancao if s.inicio >= na_musica(77)], subida))
    violinos.poe([s for s in passagens if s.inicio >= na_musica(77)])

    # daí em diante a orquestra toda, na oitava em que a redução escreve
    tutti = [s for s in direita if s.inicio >= na_musica(79)]
    linha = superior(tutti)
    episodio = (na_musica(17), na_musica(35 - 1) + BARRA)
    fora = lambda s: not episodio[0] <= s.inicio < episodio[1]
    violinos.poe([s for s in tutti if fora(s) and not treme(s)])
    for x, y in tremolos:
        base = 68 if x == na_musica(31) else 76
        for k in range(int((y - x) * 8)):
            sobe = 1 if x == na_musica(93) and k >= 16 else 0  # o Mi vira Mi sustenido no segundo compasso
            violinos.poe([Som(x + F(k, 8), F(1, 8), base + sobe + 12 * (k % 2), -6)])
    violinos.poe([s for s in tutti if x <= s.inicio and s.inicio >= na_musica(117, F(3))])
    flautas.poe([s for s in linha if fora(s) and not treme(s) and s.inicio >= na_musica(101)], forca=2)
    flautas.poe([s for s in linha if na_musica(79) <= s.inicio < na_musica(93)], forca=2)
    trompas.poe([s for s in blocos if s.inicio >= na_musica(79) and fora(s)])
    trombones.poe([s for s in blocos if na_musica(79) <= s.inicio < na_musica(100) + BARRA and s.altura <= 72 and not treme(s)], forca=-2)
    trombones.poe([s for s in blocos if s.inicio >= na_musica(113) and s.altura <= 72])

    # episódio em Fá sustenido menor: cordas leves, flauta na repetição e golpes de todos no meio
    calmo = entre(direita, 17, 24) + entre(direita, 31, 34)
    golpes = entre(direita, 25, 30)
    pizz.poe(menos(calmo, superior(calmo)) + entre(blocos, 17, 24))
    flautas.poe([s for s in superior(calmo) if na_musica(21) <= s.inicio < na_musica(25)], transpoe=12)
    violinos.poe(golpes)
    violinos.poe([s for s in tutti if na_musica(34, F(3, 2)) <= s.inicio < episodio[1]])
    trompas.poe(entre(blocos, 25, 34))
    trombones.poe([s for s in entre(fundos, 25, 30) if s.altura >= 40] + [replace(s, altura=s.altura + 12) for s in entre(fundos, 25, 30) if s.altura < 40])

    # percussão
    def marcha(x: int, y: int, caixa: int, forca: int = 0) -> None:
        for k in range(x, y + 1):
            t = na_musica(k)
            percussao.poe([Som(t + j, F(1, 2), BUMBO, forca) for j in (0, 1)])
            percussao.poe([Som(t + F(j, 4), F(1, 8), caixa, forca + (-4 if j % 4 == 2 else -14)) for j in (2, 3, 6, 7)])

    for k in range(55, 77):
        percussao.poe([Som(na_musica(k) + 1, F(1, 4), PANDEIRO, -12)] + ([Som(na_musica(k), F(1, 2), BUMBO, -14)] if k >= 63 else []))
    percussao.poe([Som(na_musica(77) + F(j, 8), F(1, 8), CAIXA_LEVE, -26 + j // 2) for j in range(32)])
    marcha(79, 92, CAIXA, -2)
    marcha(35, 48, CAIXA)
    marcha(101, 116, CAIXA, 2)
    for k in (79, 83, 87, 35, 39, 43, 47, 101, 105, 109, 113):
        percussao.poe([Som(na_musica(k), F(2), PRATO, 0)])
    for k in (*range(17, 25), 29, 30):
        percussao.poe([Som(na_musica(k) + F(j, 2), F(1, 4), TRIANGULO_MUDO, -8 if j % 2 else -4) for j in range(4)])
    for k in (25, 26, 29, 30):
        percussao.poe([Som(na_musica(k) + F(j, 4), F(1, 8), CAIXA, 0 if j % 4 == 0 else -8) for j in (0, 1, 2, 4, 5, 6)])
    for x, y in tremolos:
        dura = int((y - x) * 8)
        percussao.poe([Som(x + F(j, 8), F(1, 8), CAIXA_LEVE, -24 + 18 * j // dura) for j in range(dura)])
    fim_da_marcha = na_musica(119)
    percussao.poe([Som(t, F(1), peca, 6) for t in (fim_da_marcha, fim_da_marcha + 1) for peca in (BUMBO, CAIXA, PRATO)])

    # o último acorde fica soando
    a.fermata(F(3))
    ultimo = fim_da_marcha + 1
    baixo.poe([Som(ultimo, F(3), 33)])
    trombones.poe([Som(ultimo, F(3), n) for n in (45, 52, 57)])
    trompas.poe([Som(ultimo, F(3), n) for n in (57, 61, 64)])
    violinos.poe([Som(ultimo, F(3), n) for n in (69, 73, 76, 81)])
    flautas.poe([Som(ultimo, F(3), 93)])

    harmonia = acordes_das_notas(direita + esquerda, F(0), a.fim, F(1))
    a.acordes(harmonia)
    a.tom(na_musica(93), 9, False)
    a.excecao("tom", "a canção está em Fá maior (acordes de Fá e Dó com sétima), mas o canto para tanto na terça, o Lá, que o detector ouve Lá menor", em=0)

    for k, tipo, rotulo in [(51, "INTRO", "A arena"), (55, "A", "Toreador, em guarda!"), (63, "B", "A resposta"), (71, "BUILD", "A multidão chega"),
                            (79, "DROP", "Todos cantam"), (87, "B", "A resposta, com tudo"), (93, "BRIDGE", "O desfile se arma"), (35, "C", "Entrada na praça"),
                            (17, "BREAK", "De olho no touro"), (31, "BUILD", "Crescendo"), (101, "C", "A praça inteira"), (113, "OUTRO", "Olé!")]:
        a.secao(na_musica(k), tipo, rotulo)
    n = na_musica
    a.dinamica((0, 58), (n(55), 62), (n(63), 66), (n(67), 70), (n(69), 64), (n(74), 70), (n(77), 76), (n(79), 94), (n(86), 90), (n(87), 86), (n(91), 90),
               (n(93), 82), (n(95), 96), (n(100), 90), (n(35), 94), (n(39), 92), (n(47), 96), (n(17), 84), (n(17), 62), (n(24), 66), (n(25), 66), (n(25), 88),
               (n(29), 84), (n(31), 74), (n(31), 58), (n(34, F(3, 2)), 88), (n(101), 98), (n(109), 96), (n(113), 102), (n(117), 88), (n(119), 106), (a.fim, 104))
    for x, y in [(55, 59), (59, 63), (63, 67), (67, 71), (71, 74), (79, 83), (83, 87), (87, 91), (91, 95), (35, 39), (39, 43), (43, 47), (47, 51), (17, 21), (21, 25),
                 (101, 105), (105, 109), (109, 113)]:
        a.frase(n(x), n(y - 1) + BARRA, 6)
    a.respira(n(55), 0.94)
    a.respira(n(79), 0.88, F(2))
    a.respira(n(35), 0.92)
    a.respira(n(101), 0.9)
    a.andamento(n(35), 118)
    a.andamento(n(17), 114)
    a.andamento(n(101), 120)
    a.desliza(n(116), n(119), 100)
    a.acorde_final(2.3)
    return a
