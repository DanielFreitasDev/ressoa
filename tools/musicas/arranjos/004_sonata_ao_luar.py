"""Sonata ao Luar, 1º movimento, para piano: a exposição até o ponto mais alto (c. 1-28) e a despedida escrita por Beethoven (c. 60-69).

O corte liga a dominante do c. 28 à tônica do c. 60, o mesmo passo que a obra dá do c. 59 para o 60. "Tudo muito
delicado e sem abafadores": o pedal fica preso e só troca com a harmonia.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, ataques, acordes_das_notas, menos, monta_trechos, pedal

TERCINA = F(1, 3)
CORTE = 28 * 4  # onde a música salta do c. 29 para o 60


def monta() -> Arranjo:
    f = Fonte("004-sonata-ao-luar")
    a = Arranjo(4, "sonata-ao-luar", "Sonata ao Luar, 1º movimento", "Moonlight Sonata, 1st movement", "classicos", tom=(1, True),
                formula=(2, 2), bpm=54, fonte=f,
                compositor="Ludwig van Beethoven", ano="1801",
                curiosidade="O apelido \"ao Luar\" não é de Beethoven: vem de uma imagem usada pelo crítico e poeta Ludwig Rellstab.",
                curiosidade_en="The nickname isn't Beethoven's: it comes from an image used by the critic and poet Ludwig Rellstab.")
    trechos = [(f.compasso(1), f.compasso(29), 0), (f.compasso(60), f.fim, CORTE)]
    a.fim = F(CORTE) + f.fim - f.compasso(60)
    piano = dict(reverb=0.28)
    mel = a.faixa("MELODY", "piano", "Canto", **piano)
    motivo = a.faixa("COUNTER", "piano", "Eco do canto no grave", nivel=5, **piano)
    arpejo = a.faixa("ARPEGGIO", "piano", "Tercinas", nivel=4, **piano)
    oitavas = a.faixa("HARMONY", "piano", "Oitavas da mão esquerda", nivel=-2, **piano)
    grave = a.faixa("BASS", "piano", "Baixo", nivel=-4, **piano)

    a.melodia(f.compasso(1), f.compasso(29), F(0))
    a.melodia(f.compasso(60), f.compasso(66), F(CORTE))
    a.melodia(f.compasso(66), f.fim, CORTE + f.compasso(66) - f.compasso(60), partes_=[0, 1])
    # onde o canto cala, a linha de cima são as tercinas: elas ficam em segundo plano e o pedal soa na faixa delas
    # (o Dó do c. 28 dura uma tercina, mas é do canto)
    mel.sons = [replace(s, forca=-13 if s.inicio < CORTE + 8 else -8) if s.duracao == TERCINA and s.inicio != 108 else s for s in mel.sons]

    direita, esquerda = monta_trechos(f, trechos, 0), monta_trechos(f, trechos, 1)
    tercinas = [s for s in direita + esquerda if s.duracao == TERCINA]
    presas = menos([s for s in esquerda if s.duracao != TERCINA], [s for s in mel.sons if s.duracao != TERCINA])
    eco = [s for s in presas if CORTE <= s.inicio < CORTE + 24 and s.altura == 44 and s.duracao < 1]
    presas = menos(presas, eco)
    baixo = ataques(presas)
    trocas = sorted({s.inicio for s in baixo} | {F(4 * k) for k in range(int(a.fim / 4) + 1)}
                    | {F(4 * b + t) for b, t in ((3, 1), (3, 2), (3, 3), (11, 3), (21, 2), (21, 3), (5, 0))})
    trocas = [t for t in trocas if t != CORTE + 28]  # o último arpejo desce sobre o mesmo pedal
    motivo.poe(eco)
    # sem canto, a mesma tercina soa nas duas faixas: aqui fica quase só a ressonância do pedal, para o volume não cair quando ele entra
    no_canto = {(s.inicio, s.altura) for s in mel.sons if s.duracao == TERCINA}
    arpejo.poe([replace(s, forca=-20) if (s.inicio, s.altura) in no_canto else s for s in pedal(tercinas, trocas)])
    grave.poe(baixo)
    oitavas.poe(menos(presas, baixo))
    a.fermata(F(4))
    a.acordes(acordes_das_notas(direita + esquerda, F(0), a.fim, F(2)))

    a.secao(0, "INTRO", "Luar")
    a.secao(16, "A", "O canto entra")
    a.secao(36, "B", "Nuvens")
    a.secao(56, "C", "O Dó que dói")
    a.secao(88, "BUILD", "O canto sobe")
    a.secao(CORTE, "BREAK", "Ondas")
    a.secao(CORTE + 24, "OUTRO", "O canto fica no grave")

    a.dinamica((0, 56), (16, 56), (19, 60), (30, 65), (36, 56), (39, 59), (48, 62), (56, 56), (59, 64), (63, 72), (67, 64), (71, 74),
               (78, 64), (88, 56), (91, 64), (96, 72), (100, 80), (104, 88), (106, 80), (CORTE, 60), (CORTE + 8, 58), (CORTE + 11, 72), (CORTE + 15, 54),
               (CORTE + 16, 55), (CORTE + 19, 67), (CORTE + 23, 52), (CORTE + 24, 54), (a.fim - 8, 44), (a.fim, 38))
    for de, ate in ((0, 16), (19, 33), (39, 57), (59, 72), (72, 89), (91, 100), (99, CORTE)):
        a.frase(F(de), F(ate), 6)
    for t in (19, 36, 59, 91):
        a.respira(F(t), 0.92)
    a.respira(F(CORTE), 0.8, F(2))
    a.respira(F(CORTE + 16), 0.9)
    a.desliza(F(88), F(100), 58)
    a.desliza(F(104), F(CORTE), 54)
    a.desliza(F(CORTE + 24), F(a.fim - 8), 44)
    a.acorde_final(4.7)
    return a
