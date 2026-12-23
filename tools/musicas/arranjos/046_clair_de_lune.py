"""Clair de Lune, para piano: a primeira página (c. 1-14), as ondas e o clarão (c. 26-42), a volta do tema (c. 51-58) e a coda (c. 66-72).

A obra inteira passa de quatro minutos. Os saltos caem em passos que a harmonia já dá na partitura: o c. 26 é a dominante
que abre as ondas, o c. 42 para no acorde menor de que o c. 50 também sai para o tema, e o c. 58 cadencia na coda como o c. 65.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, menos, pedal

COMPASSO = F(9, 2)
CORTES = ((1, 14), (26, 42), (51, 58), (66, 72))


def monta() -> Arranjo:
    f = Fonte("046-clair-de-lune")
    a = Arranjo(46, "clair-de-lune", "Clair de Lune (Suite Bergamasque, nº 3)", "Clair de Lune (Suite bergamasque, No. 3)", "classicos",
                tom=(1, False), formula=(9, 8), bpm=68, fonte=f,
                compositor="Claude Debussy", ano="1905",
                curiosidade="O título, \"luar\" em francês, vem de um poema de Paul Verlaine.",
                curiosidade_en="The title, French for \"moonlight\", comes from a poem by Paul Verlaine.")
    lugar: dict[int, F] = {}  # compasso da obra -> quando toca aqui
    for de, ate in CORTES:
        for n in range(de, ate + 1):
            lugar[n] = len(lugar) * COMPASSO
    c = lambda n, t=0: lugar[n] + F(t)
    a.fim = len(lugar) * COMPASSO

    piano = dict(reverb=0.3)
    mel = a.faixa("MELODY", "piano", "Canto", **piano)
    segunda = a.faixa("COUNTER", "piano", "Terças e segunda voz", nivel=4, **piano)
    acordes = a.faixa("HARMONY", "piano", "Acordes da mão esquerda", nivel=4, **piano)
    ondas = a.faixa("ARPEGGIO", "piano", "Ondas", nivel=2, **piano)
    grave = a.faixa("BASS", "piano", "Baixo", nivel=-3, **piano)

    # no c. 33 o canto é a voz de cima; a de baixo, em semicolcheias, é acompanhamento
    for de, ate, voz in ((1, 14, None), (26, 32, None), (33, 33, "1"), (34, 42, None), (51, 58, None), (66, 72, None)):
        a.melodia(f.compasso(de), f.compasso(ate + 1), c(de), voz=voz)
    def mao(parte: int, n: int) -> list[Som]:
        """As notas do compasso n no lugar delas aqui; a fonte repete a mesma tecla em duas vozes, e fica a mais longa."""
        maiores: dict[tuple[F, int], Som] = {}
        for s in f.le(f.compasso(n), f.compasso(n + 1), parte):
            chave = (s.inicio, s.altura)
            if chave not in maiores or s.duracao > maiores[chave].duracao:
                maiores[chave] = s
        return [replace(s, inicio=s.inicio + c(n)) for s in maiores.values()]

    direita = [s for n in lugar for s in mao(0, n)]
    esquerda = [s for n in lugar for s in mao(1, n)]

    baixo = []
    for s in esquerda:
        coberta = any(o.inicio <= s.inicio < o.fim and o.altura < s.altura for o in esquerda)
        no_compasso = s.inicio % COMPASSO
        if s.inicio == c(9, 1):  # o Dó sustenido grave da abertura segue soando no pedal
            continue
        if not coberta and (s.duracao >= F(5, 4) or no_compasso == 0 or s.inicio in (c(30, 3), c(42, 3))):
            baixo.append(s)
    trocas = sorted({s.inicio for s in baixo} | set(lugar.values()) | {c(33, t) for t in (F(9, 4), F(3), F(15, 4))} | {a.fim})
    trocas.remove(c(72))  # o último acorde pousa sobre o arpejo que ainda soa
    grave.poe(pedal(baixo, trocas))

    resto = menos(esquerda, baixo)
    correm = [s for s in resto if s.duracao == F(1, 4) or (s.inicio >= c(71) and s.duracao == F(1, 2))]
    acordes.poe(pedal(menos(resto, correm), trocas))
    de_cima = menos(direita, mel.sons)
    correm_em_cima = [s for s in de_cima if s.duracao == F(1, 4)]
    segunda.poe([replace(s, duracao=COMPASSO) if s.inicio == c(72) else s for s in menos(de_cima, correm_em_cima)])
    a.fermata(COMPASSO)
    ondas.poe(pedal(sorted(correm + correm_em_cima, key=lambda s: s.inicio), trocas))

    a.acordes(acordes_das_notas(direita + esquerda, F(0), a.fim, F(3, 2)))

    a.secao(F(0), "A", "Luar")
    a.secao(c(9), "B", "O grave se abre")
    a.secao(c(26), "BREAK", "Nuvem")
    a.secao(c(27), "C", "Ondas")
    a.secao(c(35), "BUILD", "A luz sobe")
    a.secao(c(38), "DROP", "Clarão")
    a.secao(c(51), "A", "O tema, mais alto e mais longe")
    a.secao(c(66), "OUTRO", "O luar se apaga")

    a.dinamica((0, 54), (c(3), 58), (c(5), 58), (c(8, 3), 48), (c(9), 54), (c(11), 60), (c(13, F(3, 2)), 68), (c(14, 4), 56), (c(26), 50), (c(27), 56),
               (c(29), 62), (c(30, 3), 54), (c(31), 58), (c(33), 68), (c(34), 74), (c(35), 66), (c(36), 72), (c(37, 3), 90), (c(38), 96), (c(39, 3), 92),
               (c(40), 78), (c(41), 74), (c(42, 3), 54), (c(51), 54), (c(53, F(9, 4)), 58), (c(55), 52), (c(58), 46), (c(66), 50), (c(69), 50), (c(71), 44),
               (a.fim, 38))
    for de, ate in ((c(1), c(3)), (c(3), c(5)), (c(5), c(9)), (c(9), c(11)), (c(11), c(13)), (c(13), c(14) + COMPASSO), (c(27), c(29)), (c(29), c(31)), (c(31), c(33)),
                    (c(33), c(35)), (c(35), c(37)), (c(38), c(40)), (c(40), c(42) + COMPASSO), (c(51), c(53)), (c(53), c(55)), (c(55), c(58) + COMPASSO), (c(66), a.fim)):
        a.frase(de, ate, 5)
    a.andamento(c(9), 70)
    a.andamento(c(26), 66)
    a.andamento(c(27), 84)
    a.desliza(c(35), c(38), 94)
    a.desliza(c(40), c(42, 3), 74)
    a.andamento(c(51), 68)
    a.andamento(c(66), 72)
    for t, fator in ((c(5), 0.92), (c(9), 0.9), (c(11), 0.94), (c(26), 0.85), (c(27), 0.88), (c(31), 0.93), (c(51), 0.85), (c(66), 0.85)):
        a.respira(t, fator)
    a.desliza(c(70), c(72), 52)
    a.acorde_final(4.7)
    return a
