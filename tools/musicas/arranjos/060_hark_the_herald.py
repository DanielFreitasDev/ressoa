"""Hark! The Herald Angels Sing, para quinteto de sopros que vira orquestra.

As quatro vozes são as da partitura: soprano no oboé, contralto no clarinete, tenor na trompa e baixo no fagote. A flauta dobra
e enfeita por cima. Na segunda volta chegam as cordas, e as violas correm em colcheias, como Mendelssohn gostava de escrever.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, corta
from levadas import dedilhado, sem_choques

C = F(4)
VOLTA = 20 * C
REFRAO = 16 * C  # "Hark! the herald angels sing", a frase que fecha o hino
TIMPANO = {5: 41, 0: 48}


def monta() -> Arranjo:
    f = Fonte("060-hark-the-herald")
    a = Arranjo(60, "hark-the-herald", "Hark! The Herald Angels Sing", "Hark! The Herald Angels Sing", "natal", tom=(5, False), formula=(4, 4),
                bpm=108, fonte=f, compositor="Felix Mendelssohn", ano="1840",
                curiosidade="A melodia vem de uma cantata de 1840 que festejava os 400 anos da imprensa. William Cummings a juntou ao "
                            "hino em 1855.",
                curiosidade_en="The tune comes from an 1840 cantata celebrating 400 years of printing. William Cummings joined it to the "
                               "hymn in 1855.")
    um = 2 * C
    dois = um + VOLTA
    ultimo = dois + VOLTA
    final = ultimo + 14
    a.fim = ultimo + 5 * C

    a.faixa("MELODY", "oboe", "Oboé", reverb=0.3)
    flauta = a.faixa("COUNTER", "flute", "Flauta", nivel=2, pan=-0.3, reverb=0.35)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinete", nivel=2, pan=0.2, reverb=0.3)
    trompa = a.faixa("HARMONY", "horn", "Trompa", nivel=7, pan=0.35, reverb=0.35)
    fagote = a.faixa("BASS", "bassoon", "Fagote", nivel=0, pan=-0.15, reverb=0.3)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas", nivel=8, reverb=0.4)
    violas = a.faixa("ARPEGGIO", "viola", "Violas em colcheias", nivel=3, pan=-0.2, reverb=0.3)
    timpanos = a.faixa("BASS", "timpani", "Tímpanos", nivel=-2, reverb=0.35)

    soprano, contralto, tenor, grave = (f.le(F(0), VOLTA, p) for p in range(4))
    # nos compassos 15 e 19 o leitor lê Lá menor onde a passagem do soprano enfeita o Dó com sétima
    lida = [x for x in acordes_das_notas(soprano + contralto + tenor + grave, F(0), VOLTA, F(1)) if x[0] not in (F(57), F(73))]
    abertura = F(72)  # a introdução é a última frase do hino, como faz o organista antes de a igreja cantar
    melodias = a.melodia(abertura, VOLTA, 0) + a.melodia(0, VOLTA, um)
    melodias += a.melodia(0, REFRAO, dois) + a.melodia(REFRAO, VOLTA, dois + REFRAO, transpoe=12) + a.melodia(REFRAO, VOLTA, ultimo, transpoe=12)
    a.fermata(F(5))
    harmonia = a.acordes([(t - abertura, c) for t, c in lida if t >= abertura])
    harmonia += a.acordes(lida, um) + a.acordes(lida, dois) + a.acordes([(t - REFRAO, c) for t, c in lida if t >= REFRAO], ultimo)

    # quinteto
    preso = lambda sons: [replace(s, duracao=F(5)) if s.inicio == 78 else s for s in corta(sons, REFRAO, VOLTA)]
    for faixa, voz in ((clarinete, contralto), (trompa, tenor), (fagote, grave)):
        faixa.poe(corta(voz, abertura, VOLTA), -abertura)
        faixa.poe(voz, um)
        faixa.poe(voz, dois)
        faixa.poe(preso(voz), ultimo - REFRAO)
    flauta.poe(corta(soprano, F(48), VOLTA), um, transpoe=12)
    flauta.poe(corta(contralto, F(0), F(32)), dois, transpoe=12, forca=-6)
    flauta.poe(corta(soprano, F(32), REFRAO), dois, transpoe=12)
    for em in (dois, ultimo - REFRAO):  # no refrão o oboé sobe, e a flauta fica logo abaixo dele, com o contralto
        flauta.poe([replace(s, altura=s.altura + 12) for s in (corta(contralto, REFRAO, VOLTA) if em == dois else preso(contralto))], em)

    # cordas: as quatro vozes na segunda volta, com a oitava grave no refrão
    cordas.poe(corta(contralto + tenor + grave, F(0), F(32)), dois, forca=-4)
    cordas.poe(corta(soprano + contralto + tenor + grave, F(32), VOLTA), dois)
    cordas.poe(preso(soprano + contralto + tenor + grave), ultimo - REFRAO, forca=2)
    for em in (dois, ultimo - REFRAO):
        baixos = corta(grave, REFRAO, VOLTA) if em == dois else preso(grave)
        cordas.poe([replace(s, altura=s.altura - 12) for s in baixos if s.altura >= 48], em)
    corrida = [(F(k, 2), F(1, 2), i, 2 if k % 2 == 0 else -4) for k, i in enumerate((0, 2, 1, 2, 3, 2, 1, 2))]
    violas.poe(dedilhado("hino", harmonia, dois, dois + 32, (53, 70), melodias, corrida))
    violas.poe(dedilhado("hino", harmonia, dois + 48, final, (55, 74), melodias, corrida), forca=2)
    violas.poe([Som(final, F(5), 57), Som(final, F(5), 60)])
    violas.sons = sem_choques(violas.sons, melodias)

    # tímpanos: Fá e Dó, sob "Joyful, all ye nations rise" e nos refrãos
    def bate(de: F, ate: F, em: F, forca: int = 0) -> None:
        for s in corta(grave, F(de), F(ate)):
            if s.altura % 12 in TIMPANO and s.inicio % 1 == 0:
                timpanos.poe([Som(em + s.inicio, F(1), TIMPANO[s.altura % 12], forca - (0 if s.inicio % 2 == 0 else 5))])
    rufo = lambda t, tempos, altura, de, ate: [Som(t + F(k, 8), F(1, 8), altura, round(de + (ate - de) * k / (8 * tempos))) for k in range(8 * tempos)]
    bate(F(72), VOLTA, um, -4)
    bate(F(32), F(48), dois)
    bate(REFRAO, VOLTA, dois, 2)
    timpanos.poe(rufo(dois + REFRAO - 2, 2, 41, -14, 2))
    timpanos.poe(rufo(ultimo + 12, 2, 48, -10, 4) + rufo(final, 3, 41, 2, -14) + [Som(final + 3, F(2), 41, 4)])

    a.secao(0, "INTRO", "A última frase, como aviso")
    a.secao(um, "A", "Quinteto de sopros")
    a.secao(um + 32, "B", "Todas as nações")
    a.secao(um + REFRAO, "C", "Refrão")
    a.secao(dois, "A", "Chegam as cordas")
    a.secao(dois + 32, "B", "Tímpanos")
    a.secao(dois + REFRAO, "C", "Refrão com todos")
    a.secao(ultimo, "OUTRO", "Mais uma vez")
    a.dinamica((0, 66), (6, 64), (um, 62), (um + 24, 70), (um + 32, 66), (um + 40, 70), (um + 48, 80), (um + REFRAO, 84), (dois, 74), (dois, 66),
               (dois + 24, 76), (dois + 32, 80), (dois + 48, 90), (dois + REFRAO, 96), (ultimo, 92), (ultimo + 4, 100), (final, 106))
    a.frase(0, 8, 5)
    for t in (um, dois):
        for k in range(0, 80, 8):
            a.frase(t + k, t + k + 8, 6)
        a.respira(t, 0.88)
        a.respira(t + 32, 0.92)
    a.frase(ultimo, ultimo + 8, 5)
    a.respira(ultimo, 0.86)
    a.andamento(dois, 112)
    a.andamento(ultimo, 100)
    a.desliza(ultimo + 8, final, 64)
    return a
