"""Maple Leaf Rag, para piano com orquestra de ragtime: xilofone, clarinete, trombone, banjo, tuba e bateria. A A B A C D D.

Todas as notas do piano vêm da fonte (edição de 1899), nas duas mãos. Os outros instrumentos dobram o que está escrito,
menos o trombone, que canta uma linha tirada dos acordes. No arpejo que sobe do grave a melodia passa pela mão esquerda.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, cifra, corta, menos, move, toca
from levadas import BLOCO, BUMBO, CAIXA, CHIMBAL, PRATO, contracanto, percussao

PARTE = F(32)
MEIA = F(1, 2)  # a obra começa com uma colcheia de anacruse


def por_ataque(sons: list[Som]) -> dict[F, list[Som]]:
    grupos: dict[F, list[Som]] = {}
    for s in sons:
        grupos.setdefault(s.inicio, []).append(s)
    return grupos


def monta() -> Arranjo:
    f = Fonte("101-maple-leaf-rag")
    a = Arranjo(101, "maple-leaf-rag", "Maple Leaf Rag", "Maple Leaf Rag", "mundo", tom=(8, False), formula=(1, 8), bpm=94, fonte=f,
                compositor="Scott Joplin", ano="1899",
                curiosidade="Joplin assinou um contrato raro para a época: ganhava um centavo de dólar por cópia vendida.",
                curiosidade_en="Joplin signed a contract that paid him a royalty of one cent on every copy sold.")
    a.formula(MEIA, 2, 4)
    A1, A2, B, A3, C, D1, D2 = (PARTE * k for k in range(7))
    a.fim = 7 * PARTE + F(5, 2)
    fim = D2 + 28  # os quatro últimos compassos
    a.faixa("MELODY", "piano", "Piano, melodia", reverb=0.16)
    piano = a.faixa("HARMONY", "piano", "Piano, acordes e baixo", nivel=4, reverb=0.16)
    xilofone = a.faixa("COUNTER", "xylophone", "Xilofone", nivel=-3, pan=0.35, reverb=0.15)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinete", nivel=-1, pan=-0.35, reverb=0.18)
    trombone = a.faixa("COUNTER", "trombone", "Trombone", nivel=-2, pan=0.25, reverb=0.2)
    banjo = a.faixa("HARMONY", "ukulele", "Banjo (cavaquinho)", nivel=2, pan=-0.25)
    tuba = a.faixa("BASS", "tuba", "Tuba", nivel=-2, pan=0.05)
    bateria = a.faixa("DRUMS", "kit-acoustic", "Caixa, bumbo e bloco de madeira", nivel=-6)

    # (de, até, onde): a parte B e o trio tocam uma vez, com a casa 2 de cada um
    trechos = [(F(0), F(64), A1), (F(64), F(94), B), (F(126), F(128), B + 30), (F(128), F(160), A3), (F(160), F(190), C), (F(222), F(224), C + 30),
               (F(224), F(288), D1)]
    # nas três partes A o arpejo nasce na mão esquerda, entre a semínima 12,75 e a 14,5
    for de, ate, em in trechos:
        cortes = [de]
        for t in (F(12), F(44), F(140)):
            if de <= t < ate:
                a.melodia(cortes[-1], t, em + cortes[-1] - de)
                a.melodia(t + F(3, 4), t + F(5, 2), em + t + F(3, 4) - de, partes_=1, qual="todas")
                cortes.append(t + F(5, 2))
        a.melodia(cortes[-1], ate, em + cortes[-1] - de)
    a.fermata(F(3))
    canto = next(x for x in a.faixas if x.papel == "MELODY").sons[:]

    direita = [s for de, ate, em in trechos for s in move(f.le(de, ate, 0), em)]
    esquerda = menos([s for de, ate, em in trechos for s in move(f.le(de, ate, 1), em)], canto)
    piano.poe(toca(menos(direita, canto), 0.9))
    piano.poe(toca(esquerda, 0.8))
    grupos = por_ataque(esquerda)
    baixos = [min(g, key=lambda s: s.altura) for g in grupos.values() if len({s.altura % 12 for s in g}) == 1]
    tuba.poe([Som(s.inicio, F(3, 8), s.altura) for s in baixos if s.inicio >= A2 and 28 <= s.altura <= 58])
    for t, g in grupos.items():
        if len(g) >= 3 and (A2 <= t < A3 or t >= C):
            sobe = 0 if min(s.altura for s in g) >= 60 else 12
            banjo.poe([Som(t, F(1, 4), s.altura + sobe) for s in g])

    lidos = dict(acordes_das_notas(direita + esquerda, MEIA, 7 * PARTE, F(1)))
    c = lambda n, tempo=0: MEIA + 2 * (n - 1) + F(tempo) - 2  # c. 1 é a anacruse
    lidos |= {c(n, 1): cifra("Eb7") for n in (87, 103)}  # o Lá bemol da última semicolcheia é do acorde seguinte
    lidos[c(45, 1)] = cifra("Ab")  # a descida em oitavas nuas não é acorde
    harmonia = a.acordes(sorted(lidos.items(), key=lambda x: x[0]))
    dobra = lambda de, ate, sobe=0: [Som(s.inicio, s.duracao, s.altura + sobe) for s in canto if de <= s.inicio < ate and s.altura >= 60]
    xilofone.poe(toca(dobra(A2, B, 12), 0.6))
    xilofone.poe(toca(dobra(D2, a.fim, 12), 0.6), forca=2)
    clarinete.poe(dobra(B, A3))
    clarinete.poe(contracanto(harmonia, C + MEIA, D1 - 1, (60, 75), canto, F(1)), forca=-2)
    clarinete.poe(dobra(D2, a.fim), forca=1)
    trombone.poe(contracanto(harmonia, B + MEIA, A3 - 1, (48, 62), canto, F(1)))
    # c. 45: Joplin escreve só oitavas; o trombone desce com elas
    trombone.sons = [s for s in trombone.sons if not c(45) <= s.inicio < c(46)]
    trombone.poe([Som(c(45) + F(k, 2), F(1, 2), n) for k, n in enumerate((56, 56, 55, 54))])
    trombone.poe(contracanto(harmonia, C + MEIA + 16, D1 - 1, (46, 60), canto, F(2)))
    trombone.poe(contracanto(harmonia, D1 + MEIA, fim, (46, 60), canto, F(1)))

    leve = {BUMBO, CHIMBAL}
    bateria.poe(percussao("marcha", A2 + MEIA, B - MEIA, 8, leve))
    bateria.poe(percussao("marcha", B + MEIA, A3 - F(3, 2), 8, forca=1))
    # a volta do tema é só piano e bloco de madeira, no ritmo da mão direita
    bateria.poe([Som(s.inicio, F(1, 4), BLOCO, -6) for s in canto if A3 <= s.inicio < C and s.altura >= 60])
    bateria.poe(percussao("marcha", C + MEIA, D1 - F(3, 2), 8, leve | {CAIXA}, forca=-3))
    bateria.poe(percussao("marcha", D1 + MEIA, fim + MEIA, 8, forca=2))
    bateria.poe([Som(t + MEIA, F(1), PRATO, -6) for t in (B, D1, D2)])
    ultimo = 7 * PARTE - MEIA
    bateria.poe([Som(s.inicio, F(1, 4), CAIXA if s.inicio % 1 else BUMBO, -2) for s in canto if fim + MEIA <= s.inicio < ultimo])
    bateria.poe([Som(ultimo, F(1, 4), n, 6) for n in (BUMBO, CAIXA, PRATO)])
    # o acorde final fica preso em todos
    for faixa in (piano, xilofone, clarinete, banjo, tuba):
        faixa.sons = [Som(s.inicio, F(3), s.altura, s.forca) if s.inicio == ultimo else s for s in faixa.sons]
    banjo.poe([Som(ultimo + F(j, 24), 3 - F(j, 24), n, 2) for j, n in enumerate((63, 68, 72, 75))])
    trombone.poe([Som(ultimo - MEIA, MEIA, 55), Som(ultimo, F(3), 56)])

    for t, tipo, rotulo in ((F(0), "A", "Piano sozinho"), (A2 + MEIA, "A", "Tema, com xilofone e tuba"), (B + MEIA, "B", "Clarinete e banjo"),
                            (A3 + MEIA, "A", "Piano e bloco de madeira"), (C + MEIA, "C", "Trio em Ré bemol"), (D1 + MEIA, "B", "A orquestra inteira"),
                            (D2 + MEIA, "DROP", "Última volta, com xilofone"), (fim + MEIA, "OUTRO", "Final")):
        a.secao(t, tipo, rotulo)
    a.tom(C + MEIA, 1, False)
    a.tom(D1 + MEIA, 8, False)
    a.excecao("tom", "a armadura muda para Ré bemol maior no trio, que começa e insiste na dominante, Lá bemol com sétima", em=int((C + MEIA) * 480))
    # como na edição: o começo forte, o Lá bemol menor cresce do grave até o fortíssimo agudo
    for t, soma in ((A1, 0), (A2, 4), (A3, -6)):
        a.dinamica((t, 76 + soma), (t + 8, 80 + soma), (t + 12, 66 + soma), (t + 16, 90 + soma), (t + 24, 86 + soma), (t + F(63, 2), 78 + soma))
    a.dinamica((B, 82), (B + 16, 86), (B + 24, 90), (A3 - 1, 80), (C, 82), (C + 12, 88), (C + 16, 84), (D1 - 2, 94), (D1, 88), (D1 + 16, 92), (D2 - 1, 90),
               (D2, 94), (D2 + 16, 98), (fim, 102), (a.fim, 104))
    for t in (A1, A2, B, A3, C, D1, D2):
        for k in range(4):
            a.frase(t + 8 * k, t + 8 * k + 8, 6)
    a.andamento(A2, 96)
    a.andamento(A3, 94)
    a.respira(C + MEIA, 0.85)
    a.andamento(C + MEIA, 91)
    a.respira(D1 + MEIA, 0.88)
    a.andamento(D1 + MEIA, 98)
    a.andamento(D2 + MEIA, 100)
    a.desliza(ultimo - 3, ultimo, 70)
    return a
