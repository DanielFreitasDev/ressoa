"""Joy to the World, à maneira de um concerto barroco: metais e tímpanos contra um grupo pequeno de cravo e cordas.

As quatro vozes são as do hinário, com a pergunta e resposta de "And heaven and nature sing" que já está na partitura.
O cravo, os tímpanos e as dobras dos violinos são deste arranjo.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Acorde, Arranjo, Fonte, Som, acordes_das_notas, corta, toca
from levadas import acordes, dedilhado, sem_choques

BARRA = F(2)
VOLTA = 19 * BARRA
RESPOSTA = F(61, 2)  # onde começa, na partitura, o último "And heaven and heaven and nature sing"
TIMPANO = {2: 50, 9: 45}


def monta() -> Arranjo:
    f = Fonte("057-joy-to-the-world")
    a = Arranjo(57, "joy-to-the-world", "Joy to the World", "Joy to the World", "natal", tom=(2, False), formula=(2, 4), bpm=76, fonte=f,
                compositor="Lowell Mason", ano="1836",
                curiosidade="A letra é de Isaac Watts, de 1719. Mason publicou a melodia como sendo de Händel, mas os estudiosos não "
                            "confirmam.",
                curiosidade_en="The words are by Isaac Watts, from 1719. Mason published the tune as \"from Handel\", but scholars doubt "
                               "it.")
    um = 2 * BARRA
    dois, tres = um + VOLTA, um + 2 * VOLTA
    fim_das_voltas = um + 3 * VOLTA
    coda = fim_das_voltas - 30  # quanto somar ao tempo da partitura na repetição final
    final = coda + 36
    a.fim = final + 6

    a.faixa("MELODY", "trumpet", "Trompete", reverb=0.35)
    trompa = a.faixa("COUNTER", "horn", "Trompa", nivel=1, pan=-0.25, reverb=0.35)
    trombone = a.faixa("HARMONY", "trombone", "Trombone", nivel=6, pan=0.25, reverb=0.35)
    violinos = a.faixa("COUNTER", "violin", "Violinos", nivel=2, pan=-0.35, reverb=0.35)
    cordas = a.faixa("PAD", "string-ensemble", "Violas e violoncelos", nivel=6, pan=0.1, reverb=0.35)
    cravo = a.faixa("ARPEGGIO", "harpsichord", "Cravo", nivel=3, pan=0.3, reverb=0.25)
    tuba = a.faixa("BASS", "tuba", "Tuba", nivel=-1, reverb=0.3)
    timpanos = a.faixa("BASS", "timpani", "Tímpanos", nivel=0, pan=-0.1, reverb=0.35)

    soprano, contralto, tenor, grave = (f.le(F(0), VOLTA, p) for p in range(4))
    # a sétima maior que o leitor vê é só nota de passagem do soprano
    lida = [(t, replace(c, qualidade="MAJOR") if c.qualidade == "MAJOR7" else c)
            for t, c in acordes_das_notas(soprano + contralto + tenor + grave, F(0), VOLTA, F(1))]
    harmonia = a.acordes([(F(0), Acorde(2))])
    melodias = []
    for t in (um, dois, tres):
        melodias += a.melodia(0, VOLTA, t)
        harmonia += a.acordes(lida, t)
    melodias += a.melodia(RESPOSTA, VOLTA, coda + RESPOSTA)
    a.fermata(F(5))
    harmonia += a.acordes([(t, c) for t, c in lida if t >= 30], coda)

    # introdução: tímpanos e cravo dão o tom
    timpanos.poe([Som(F(q), F(1, 2), n, g) for q, n, g in ((0, 50, 6), (1, 45, -4), (F(3, 2), 45, -2), (2, 50, 4), (3, 45, -4))])
    timpanos.poe([Som(F(7, 2) + F(k, 8), F(1, 8), 45, -8 + 2 * k) for k in range(4)])
    cravo.poe([Som(F(k, 4), F(1, 2), n, 4) for k, n in enumerate((50, 57, 62, 66, 69, 66, 62, 57, 50, 57, 62, 66, 74, 69, 66, 62))])

    # grupo cheio (voltas 1 e 3): metais a quatro vozes. O baixo da partitura desce uma oitava para a tuba.
    for t in (um, tres):
        trompa.poe(contralto, t)
        trombone.poe(tenor, t)
        tuba.poe(grave, t, transpoe=-12)
    # grupo pequeno (volta 2): cordas e cravo, e os violinos ecoam a segunda metade do verso uma oitava acima
    cordas.poe(contralto + tenor, dois)
    cordas.poe(grave, dois)
    tuba.poe(toca(corta(grave, F(24), VOLTA), 0.8), dois, transpoe=-12, forca=-6)
    violinos.poe(corta(soprano, F(35, 2), F(43, 2)), dois, transpoe=12, forca=-4)
    violinos.poe(corta(contralto, F(43, 2), F(61, 2)), dois, transpoe=12, forca=-2)
    violinos.poe(corta(soprano, F(61, 2), VOLTA), dois, transpoe=12)
    trombone.poe(corta(tenor, F(43, 2), VOLTA), dois, forca=-6)

    ondas = [(F(k, 4), F(1, 2), i, 2 if k % 4 == 0 else -4) for k, i in enumerate((0, 2, 1, 3, 2, 3, 1, 2))]
    cravo.poe(dedilhado("marcha", harmonia, dois, tres, (52, 72), melodias, ondas))
    golpes = [(F(0), F(1, 2), 2), (F(1), F(1, 2), -2), (F(3, 2), F(1, 2), -6)]
    cravo.poe(acordes("marcha", harmonia, um, um + 24, (54, 72), melodias, ritmo=golpes))

    # todos: violinos uma oitava acima do trompete, cordas por dentro e o cravo em semicolcheias
    cravo.poe(dedilhado("marcha", harmonia, tres, final, (52, 72), melodias, ondas))
    violinos.poe(soprano, tres, transpoe=12)
    cordas.poe(contralto + tenor, tres)

    # a última frase volta mais larga
    presa = lambda sons: [replace(s, duracao=F(5)) if s.inicio == 36 else s for s in corta(sons, F(30), VOLTA)]
    trompa.poe([s for s in presa(contralto) if s.inicio >= RESPOSTA], coda)
    trombone.poe([s for s in presa(tenor) if s.inicio >= RESPOSTA], coda)
    cordas.poe([s for s in presa(contralto + tenor) if s.inicio >= RESPOSTA], coda)
    violinos.poe([s for s in presa(soprano) if s.inicio >= RESPOSTA], coda, transpoe=12)
    tuba.poe(presa(grave), coda, transpoe=-12)

    # tímpanos: Ré e Lá, só onde o baixo pede uma das duas
    def bate(de: F, ate: F, em: F, forca: int) -> None:
        for s in corta(grave, F(de), F(ate)):
            if s.altura % 12 in TIMPANO and (s.inicio % 1 == 0 or 24 <= s.inicio < 30):
                timpanos.poe([Som(em + s.inicio, F(1, 2), TIMPANO[s.altura % 12], forca - (0 if s.inicio % 2 == 0 else 6))])
    rufo = lambda t, tempos, altura, de, ate: [Som(t + F(k, 8), F(1, 8), altura, round(de + (ate - de) * k / (8 * tempos))) for k in range(8 * tempos)]
    bate(F(0), F(8), um, 0)
    bate(F(24), VOLTA, um, 0)
    bate(F(35), VOLTA, dois, -8)
    timpanos.poe(rufo(tres - 1, 1, 45, -16, 0))
    bate(F(0), F(26), tres, 4)
    timpanos.poe(rufo(tres + 26, 2, 45, -10, 4) + rufo(tres + 28, 2, 45, -10, 6))
    bate(F(30), F(36), tres, 4)
    bate(F(30), F(35), coda, 4)
    timpanos.poe(rufo(coda + 35, 1, 45, -10, 4) + rufo(final, 3, 50, 2, -14) + [Som(final + 3, F(2), 50, 6)])
    cravo.poe([Som(final + F(k, 8), F(5) - F(k, 8), n, 4) for k, n in enumerate((38, 45, 50, 54, 57, 62, 66, 69))])
    cravo.sons = sem_choques(cravo.sons, melodias)

    a.secao(0, "INTRO", "Tímpanos e cravo")
    a.secao(um, "A", "Metais")
    a.secao(um + 24, "B", "Pergunta e resposta")
    a.secao(dois, "A", "Cravo e cordas")
    a.secao(dois + 24, "B", "Os metais respondem")
    a.secao(tres, "C", "Todos")
    a.secao(fim_das_voltas, "OUTRO", "Mais largo")
    a.dinamica((0, 74), (um, 76), (um + 16, 70), (um + 22, 72), (um + 30, 84), (dois, 76), (dois, 58), (dois + 16, 60), (dois + 22, 64), (dois + 30, 74),
               (tres, 78), (tres, 90), (tres + 16, 86), (tres + 22, 90), (tres + 30, 100), (fim_das_voltas, 96), (final, 106))
    for t in (um, dois, tres):
        for x, y in ((0, F(15, 2)), (F(15, 2), F(27, 2)), (F(27, 2), F(43, 2)), (F(43, 2), F(61, 2)), (F(61, 2), 38)):
            a.frase(t + x, t + y, 6)
    a.frase(coda + RESPOSTA, final, 5)
    for t in (dois, tres):
        a.respira(t, 0.88)
    a.respira(coda + RESPOSTA, 0.85, F(1, 2))
    a.andamento(tres, 80)
    a.andamento(coda + RESPOSTA, 72)
    a.desliza(coda + 33, final, 50)
    a.acorde_final(4.7, de=final)
    return a
