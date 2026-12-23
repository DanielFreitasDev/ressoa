"""O Voo do Besouro. O violino nunca para; flauta e clarinete se revezam com ele, sempre na barra de compasso.

A fonte escreve a repetição por extenso (c. 30 a 55, iguais aos c. 4 a 29). Aqui ela fica de fora: o voo passa uma vez só.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, ataques, menos, monta_trechos
from levadas import BUMBO, CAIXA, PRATO, TRIANGULO_MUDO

BARRA = F(4)
FORMA = [(1, 30, 0), (56, 78, 29)]  # (do compasso, até o compasso, compasso na música)


def c(k: int) -> F:
    """Começo do compasso k na partitura."""
    return BARRA * (k - 1)


def n(k: int) -> F:
    """Começo do compasso k da partitura na música."""
    return next(BARRA * em + c(k) - c(de) for de, ate, em in FORMA if de <= k < ate)


# quem voa junto com o violino: (do compasso, ao compasso, instrumento, oitava)
VOO = [(1, 1, "flauta", 0), (2, 3, "clarinete", 0), (6, 7, "flauta", 12), (8, 9, "clarinete", 0), (10, 11, "flauta", 12), (12, 12, "clarinete", 0), (13, 14, "flauta", 0),
       (15, 15, "clarinete", 0), (16, 16, "clarinete", 0), (17, 18, "flauta", 0), (19, 19, "clarinete", 0), (19, 19, "flauta", 12), (20, 21, "flauta", 0), (22, 22, "clarinete", 0),
       (23, 24, "clarinete", 0), (25, 28, "clarinete", 0), (29, 29, "flauta", 0), (56, 57, "flauta", 12), (58, 59, "clarinete", 0), (60, 61, "flauta", 0),
       (62, 63, "clarinete", -12), (64, 65, "flauta", 0), (64, 65, "clarinete", -12), (66, 67, "flauta", 0), (68, 69, "clarinete", 0), (70, 70, "flauta", 0),
       (71, 72, "clarinete", 0), (73, 73, "flauta", 0), (74, 74, "clarinete", 0), (75, 77, "clarinete", 0), (75, 77, "flauta", 12)]


def monta() -> Arranjo:
    f = Fonte("050-voo-do-besouro")
    a = Arranjo(50, "voo-do-besouro", "O Voo do Besouro", "Flight of the Bumblebee", "classicos", tom=(2, True), formula=(4, 4), bpm=150, fonte=f,
                compositor="Nikolai Rimsky-Korsakov", ano="1900",
                curiosidade="Na ópera O Conto do Czar Saltan, esta música toca quando o príncipe vira inseto para visitar o pai.",
                curiosidade_en="In the opera The Tale of Tsar Saltan, this music plays when the prince is turned into an insect to visit "
                               "his father.")
    a.fim = BARRA * 51
    a.faixa("MELODY", "violin", "Violino", nivel=1, reverb=0.18)
    flauta = a.faixa("COUNTER", "flute", "Flauta", nivel=8, pan=0.35, reverb=0.22)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinete", nivel=7, pan=-0.35, reverb=0.22)
    pizz = a.faixa("HARMONY", "pizzicato", "Cordas em pizzicato", nivel=6, pan=-0.1, reverb=0.2)
    trompas = a.faixa("HARMONY", "horn", "Trompas", nivel=2, pan=0.25, reverb=0.3)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-1, reverb=0.18)
    percussao = a.faixa("DRUMS", "kit-orchestra", "Triângulo, caixa, bumbo e pratos", nivel=-6, reverb=0.25)

    # a linha é a de cima, menos onde o voo desce para baixo dos acentos
    voo: list[Som] = []
    q = F(1, 4)
    for de, ate, qual, oitava in [(c(1), c(27) + q, "superior", 0), (c(27) + q, c(29), "inferior", 0), (c(29), c(30), "superior", 0), (c(56), c(68), "superior", 0),
                                  (c(68), c(68) + q, "superior", -12), (c(68) + q, c(69) + 2, "inferior", 0), (c(69) + 2, c(75) + 2 + q, "superior", 0),
                                  (c(75) + 2 + q, c(78), "superior", 0)]:
        inicio = n(int(de // BARRA) + 1) + de % BARRA
        voo += a.melodia(de, ate, inicio, transpoe=oitava, qual=qual)
    cruza = n(75) + 2
    a.corrige(cruza, 77, "c. 75: a escada passa pelo Fá do acorde; a nota de cima, Lá, é do acompanhamento", duracao=q)
    voo = [replace(s, altura=77, duracao=q) if s.inicio == cruza else s for s in voo]

    todas = monta_trechos(f, [(c(x), c(y), BARRA * em) for x, y, em in FORMA])
    resto = menos(todas, voo)
    for de, ate, quem, oitava in VOO:
        trecho = [replace(s, altura=s.altura + oitava) for s in voo if n(de) <= s.inicio < n(ate) + BARRA]
        baixo_, alto = (60, 96) if quem == "flauta" else (50, 91)
        (flauta if quem == "flauta" else clarinete).poe([s for s in trecho if baixo_ <= s.altura <= alto])

    # acordes curtos em pizzicato, notas longas nas trompas, a nota mais grave de cada ataque no contrabaixo
    longas = [s for s in resto if s.duracao > 1 and s.altura <= 77]
    curtas = menos(resto, longas)
    pizz.poe([s for s in curtas if 36 <= s.altura <= 91])
    trompas.poe(longas)
    graves = [s for s in ataques(resto) if s.altura <= 60]
    baixo.poe([replace(s, altura=s.altura - 12 if s.altura >= 45 else s.altura, duracao=max(s.duracao, F(1, 2))) for s in graves if s.altura >= 28])
    # os acentos que caem por cima do voo
    acentos = [s for s in resto if n(68) <= s.inicio < n(70) and s.altura >= 76]
    flauta.poe(acentos, transpoe=-12, forca=2)

    # percussão: quase nada, para não cobrir o zumbido
    for k in (4, 6, 8, 10, 56, 58, 60, 62):
        percussao.poe([Som(n(k), F(1, 2), TRIANGULO_MUDO, -10)])
    for k in (12, 13, 16, 17):
        percussao.poe([Som(n(k) + 2 + F(3, 4), q, TRIANGULO_MUDO, -6), Som(n(k) + 3 + F(3, 4), q, TRIANGULO_MUDO, -4)])

    def rufo(x: F, y: F, de: int, ate: int) -> None:
        passos = int((y - x) * 4)
        percussao.poe([Som(x + F(j, 4), F(1, 8), CAIXA, de + (ate - de) * j // passos) for j in range(passos)])

    rufo(n(15), n(16), -30, -14)
    rufo(n(19), n(20), -26, -8)
    rufo(n(29), n(56), -26, -4)
    for k in (64, 65, 66, 68):
        percussao.poe([Som(n(k), F(1), BUMBO, 0)] + ([Som(n(k), F(2), PRATO, -4)] if k != 65 else []))
    rufo(n(75), n(76), -26, 4)
    for t in (n(76), n(76) + 2, n(77)):
        percussao.poe([Som(t, F(2), peca, 6) for peca in (BUMBO, PRATO)])
    a.fermata(F(3))
    for faixa in (flauta, clarinete, pizz, baixo):
        faixa.sons = [replace(s, duracao=F(3)) if s.inicio == n(77) else s for s in faixa.sons]
    baixo.poe([Som(n(76), F(1), 38), Som(n(76) + 2, F(1), 38)])

    a.acordes(acordes_das_notas(resto, F(0), a.fim, F(1)))
    for k, tipo, rotulo in [(1, "INTRO", "Mergulho"), (4, "A", "O zumbido"), (12, "B", "Parado no ar"), (15, "BUILD", "Sobe"), (20, "A", "Volta a descer"), (23, "BREAK", "Em círculos"),
                            (56, "A", "Uma oitava acima"), (64, "DROP", "Bem no alto"), (70, "B", "Queda"), (74, "OUTRO", "Some no céu")]:
        a.secao(n(k), tipo, rotulo)
    a.dinamica((0, 94), (n(3), 74), (n(4), 64), (n(8), 72), (n(11), 78), (n(12), 74), (n(14), 80), (n(15), 66), (n(16), 84), (n(18), 86), (n(19), 70), (n(20), 92),
               (n(22), 84), (n(23), 64), (n(26), 56), (n(27), 60), (n(28), 64), (n(56), 88), (n(58), 80), (n(62), 88), (n(64), 100), (n(67), 98), (n(68), 104),
               (n(70), 92), (n(71), 76), (n(72), 66), (n(73), 78), (n(74), 72), (n(75), 84), (n(76), 108), (a.fim, 108))
    for x, y in [(4, 6), (6, 8), (8, 10), (10, 12), (12, 14), (16, 18), (20, 22), (23, 25), (25, 27), (56, 58), (58, 60), (60, 62), (62, 64), (64, 66), (66, 68), (68, 70),
                 (70, 72), (72, 74)]:
        a.frase(n(x), n(y), 6)
    a.andamento(n(56), 154)
    a.desliza(n(76), n(76) + 3, 126)
    a.acorde_final(2.2)
    return a
