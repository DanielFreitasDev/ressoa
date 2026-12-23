"""Cantique de Noël, para violoncelo e piano, com cordas e coro que chegam em "Peuple à genoux". A canção inteira.

O violoncelo canta a parte da voz, no registro escrito, e o piano toca a parte dele, até os cinco compassos finais que quase
ninguém grava. As cordas, a trompa e o coro são deste arranjo e só sustentam a harmonia do piano.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, cifra, corta, menos, pedal, superior
from levadas import camada, sem_choques


def c(k: int) -> F:
    return F(4 * (k - 1))


NOITE, REFRAO, NOEL, POSLUDIO = c(12), c(16), c(23) + F(15, 4), F(106)


# canto da trompa, do compasso 12 ao 27: (altura, duração)
TROMPA = [(62, 2), (59, 2), (64, 2), (60, 2), (62, 1), (59, 3), (64, 2), (60, 2),
          (57, 1), (60, 1), (64, 2), (67, 2), (64, 1), (59, 1), (65, 2), (62, 1), (57, 1), (60, 2), (64, 2),
          (67, 2), (65, 2), (64, 2), (65, 2), (64, 2), (62, 2), (64, 2), (67, 2), (67, 2), (65, 2), (67, 2), (69, 2), (67, 2), (65, 2), (64, 2)]


def _linha(notas: list, em: F) -> list[Som]:
    saida, t = [], F(em)
    for altura, dura in notas:
        saida.append(Som(t, F(dura), altura))
        t += dura
    return saida


def monta() -> Arranjo:
    f = Fonte("061-cantique-de-noel")
    a = Arranjo(61, "cantique-de-noel", "Cantique de Noël (O Holy Night)", "O Holy Night (Cantique de Noël)", "natal", tom=(0, False),
                formula=(4, 4), bpm=70, fonte=f,
                compositor="Adolphe Adam", ano="1847",
                curiosidade="Placide Cappeau escreveu o poema em 3 de dezembro de 1847, numa viagem de diligência entre Mâcon e Dijon.",
                curiosidade_en="Placide Cappeau wrote the poem on 3 December 1847, on a stagecoach ride between Mâcon and Dijon.")
    a.fim = c(33)

    celo = a.faixa("MELODY", "cello", "Violoncelo", reverb=0.35)
    piano = a.faixa("ARPEGGIO", "piano", "Piano, tercinas", nivel=1, pan=0.15, reverb=0.3)
    grave = a.faixa("BASS", "piano", "Piano, mão esquerda", nivel=0, pan=0.1, reverb=0.3)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas", nivel=7, pan=-0.2, reverb=0.4)
    coro = a.faixa("PAD", "synth-choir", "Coro", nivel=5, reverb=0.5)
    violinos = a.faixa("COUNTER", "violin", "Violinos, oitava acima", nivel=1, pan=-0.3, reverb=0.4)
    trompa = a.faixa("COUNTER", "horn", "Trompa", nivel=0, pan=0.3, reverb=0.4)
    contrabaixo = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-2, reverb=0.3)

    # o canto. O MIDI toca as apojaturas dos compassos 10 e 22 como notas: a leitura pula as duas, que voltam depois como enfeite
    canto = a.melodia(0, F(311, 8), 0) + a.melodia(39, F(695, 8), 39) + a.melodia(87, POSLUDIO, 87)
    a.apojatura(F(39), [74])
    a.apojatura(F(87), [71])
    # o poslúdio é do piano, e o violoncelo fica com a voz de cima. O Dó do compasso 30 vem preso de uma nota à outra na leitura;
    # a partitura pede três notinhas (Lá, Si, Dó) e um trinado na segunda metade.
    canto += a.melodia(POSLUDIO, F(235, 2), POSLUDIO, partes_=1)
    a.melodia(120, 128, 120, partes_=1)
    preso = next(k for k, s in enumerate(celo.sons) if s.inicio == 116)
    celo.sons[preso] = replace(celo.sons[preso], duracao=F(7, 4))
    for k, altura in enumerate((69, 71, *(72, 74) * 8)):
        a._enfeita(celo, Som(F(471, 4) + F(k, 8), F(1, 8), altura, -4 if altura == 72 else -7), F(116))

    # piano, com pedal trocado a cada acorde
    direita, esquerda = f.le(F(0), a.fim, 1), f.le(F(0), a.fim, 2)
    lida = [x for x in acordes_das_notas(direita + esquerda, F(0), a.fim, F(2)) if x[0] not in (58, 62, 114)]
    lida = sorted(lida + [(F(114), cifra("C")), (F(115), cifra("Dm/F"))], key=lambda x: x[0])
    harmonia = a.acordes(lida)
    trocas = sorted({F(2 * k) for k in range(65)} | {t for t, _ in lida})
    acordes_finais = [s for s in corta(direita, POSLUDIO, a.fim) if s.inicio not in (F(707, 6), F(955, 8))]
    piano.poe(pedal([s for s in corta(direita, F(0), POSLUDIO) + corta(esquerda, F(0), a.fim) if s.altura >= 50], trocas))
    piano.poe(menos(acordes_finais, superior(acordes_finais)))
    grave.poe(pedal([s for s in esquerda if s.altura < 50], trocas))

    # as cordas entram baixinho em "cette nuit", e o coro em "Peuple à genoux"
    cordas.poe(sem_choques(camada(harmonia, NOITE, REFRAO, (53, 67)), canto), forca=-2)
    cordas.poe(sem_choques(camada(harmonia, REFRAO, a.fim, (55, 69), 4), canto))
    coro.poe(sem_choques(camada(harmonia, REFRAO, POSLUDIO, (57, 71)), canto))
    trompa.poe(_linha(TROMPA, NOITE))
    contrabaixo.poe([s for s in corta(esquerda, REFRAO, POSLUDIO) if s.inicio % 1 == 0 and 36 <= s.altura <= 48 and s.duracao >= 1])
    contrabaixo.poe([Som(F(124), F(4), 36)])
    violinos.poe([s for s in canto if NOEL <= s.inicio < 116], transpoe=12)
    violinos.poe([Som(F(116), F(4), 79), Som(F(120), F(8), 76, -6)])

    a.secao(0, "INTRO", "Piano")
    a.secao(c(2), "A", "Minuit, chrétiens")
    a.secao(NOITE, "BUILD", "Cette nuit")
    a.secao(REFRAO, "B", "Peuple à genoux")
    a.secao(c(20), "B", "Noël, Noël")
    a.secao(c(24), "C", "O ponto alto")
    a.secao(c(28), "OUTRO", "O piano se despede")
    a.dinamica((0, 52), (c(2), 60), (c(5), 64), (c(8), 66), (c(10), 76), (c(11), 62), (NOITE - F(1, 4), 54), (c(15), 66), (REFRAO, 84), (c(18), 94),
               (c(20), 98), (c(22), 84), (c(23), 86), (c(24), 102), (c(25), 110), (c(26), 104), (c(27), 96), (POSLUDIO, 84), (c(29), 92),
               (c(30), 78), (c(31), 62), (a.fim, 50))
    for x, y in ((F(23, 4), F(47, 4)), (F(47, 4), 22), (26, F(143, 4)), (F(143, 4), 42), (F(175, 4), F(207, 4)), (F(207, 4), F(119, 2)),
                 (60, 71), (71, F(303, 4)), (F(303, 4), 91), (NOEL, POSLUDIO), (POSLUDIO, 120)):
        a.frase(F(x), F(y), 6)
    a.respira(NOITE, 0.88)
    a.respira(REFRAO, 0.84)
    a.respira(NOEL, 0.86)
    a.respira(c(25), 0.9)
    a.andamento(NOITE, 72)
    a.andamento(REFRAO, 75)
    a.desliza(c(26), c(27), 56)
    a.andamento(POSLUDIO, 72)
    a.desliza(F(114), F(124), 54)
    return a
