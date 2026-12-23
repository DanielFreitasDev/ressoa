"""Ária na Corda Sol, para violino, cordas, órgão e oboé. Peça inteira, com a primeira parte repetida.

As quatro vozes são as da partitura. O baixo anda em pizzicato; o órgão, que realiza o baixo contínuo, só chega na
repetição, e o oboé dobra o violino na subida do fim.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, acordes_das_notas, cifra, monta_trechos, toca
from levadas import camada, sem_choques

# A fonte escreve as casas 1 (c. 6) e 2 (c. 7) em seguida: cada volta pula a que não é dela.
#             de, até, onde começa na música
TRECHOS = [(F(0), F(24), F(0)), (F(0), F(20), F(24)), (F(24), F(76), F(44))]
VOLTA, PARTE_2, CLIMAX, FIM = F(24), F(48), F(76), F(96)

# Onde a leitura automática, de tempo em tempo, tomou nota presa ou de passagem por nota do acorde. Conferido nas quatro vozes.
# Os da primeira parte valem nas duas voltas. No c. 3, o Mi preso das violas desce para Ré# no meio do primeiro tempo.
ACORDES_PARTE_1 = {F(1): "D/C#", F(4): "G", F(17, 2): "D#dim/F#", F(17): "D/C#", F(35, 2): "A/C#", F(20): "A", F(41, 2): "D"}
ACORDES_SUBIDA = {F(69): "Bm7/D", F(139, 2): "E7", F(73): "G", F(82): "D", F(87): "G/F#", F(91): "D", F(183, 2): "G", F(92): "D/A"}


def monta() -> Arranjo:
    f = Fonte("017-aria-na-corda-sol")
    a = Arranjo(17, "aria-na-corda-sol", "Ária na Corda Sol", "Air on the G String", "classicos", tom=(2, False), formula=(4, 4), bpm=37,
                fonte=f, compositor="Johann Sebastian Bach", ano="c. 1730",
                curiosidade="O apelido vem do arranjo de August Wilhelmj, de 1871, em que o violino toca a melodia inteira na corda mais "
                            "grave, a de Sol.",
                curiosidade_en="The nickname comes from August Wilhelmj's 1871 arrangement, in which the violin plays the whole melody "
                               "on its lowest string.")
    a.fim = FIM
    a.faixa("MELODY", "violin", "Violino I", pan=-0.1, reverb=0.35)
    oboe = a.faixa("COUNTER", "oboe", "Oboé", nivel=-3, pan=0.2, reverb=0.4)
    segundo = a.faixa("COUNTER", "string-ensemble", "Violinos II", nivel=-3, pan=-0.35, reverb=0.35)
    viola = a.faixa("HARMONY", "viola", "Violas", nivel=2, pan=0.35, reverb=0.35)
    orgao = a.faixa("PAD", "pipe-organ", "Órgão, baixo contínuo", nivel=-6, reverb=0.45)
    baixo = a.faixa("BASS", "pizzicato", "Violoncelos em pizzicato", nivel=2, pan=0.1, reverb=0.3)
    fundo = a.faixa("SUB", "double-bass", "Contrabaixo", nivel=-5, reverb=0.25)

    violino = []
    for de, ate, em in TRECHOS:
        violino += a.melodia(de, ate, em)
    vozes = [monta_trechos(f, TRECHOS, p) for p in range(4)]
    segundo.poe(vozes[1])
    viola.poe(vozes[2])
    baixo.poe(vozes[3])
    # o contrabaixo dobra só a primeira nota de cada par, uma oitava abaixo, quando ela cabe nele
    fundo.poe(toca([s for s in vozes[3] if s.inicio >= VOLTA and s.inicio % 1 == 0 and s.altura >= 40], 1.6), transpoe=-12)
    fundo.poe([s for s in vozes[3] if s.inicio == FIM - 2])  # o último Ré já é grave: aqui o contrabaixo toca em uníssono, com arco
    oboe.poe([s for s in violino if s.inicio >= CLIMAX])

    obra = [s for v in vozes for s in v]
    lidos = dict(acordes_das_notas(obra, F(0), FIM, F(1)))
    for t, nome in [*ACORDES_PARTE_1.items(), *((t + VOLTA, c) for t, c in ACORDES_PARTE_1.items()), *ACORDES_SUBIDA.items()]:
        lidos[t] = cifra(nome)
    harmonia = a.acordes(sorted(lidos.items(), key=lambda x: x[0]))
    # o órgão desvia das quatro vozes, não só dos violinos
    orgao.poe([s for s in sem_choques(camada(harmonia, VOLTA, PARTE_2, (50, 66)), obra) if s.inicio != F(39)])
    # no fim do c. 10 as violas calam: o Lá do órgão continua, para o acompanhamento não ficar só no pizzicato
    orgao.sons = [replace(s, duracao=F(2)) if s.inicio == F(38) and s.altura == 57 else s for s in orgao.sons]
    orgao.poe(sem_choques(camada(harmonia, F(64), FIM, (50, 66)), obra))

    a.excecao("tom", "a partitura está em Ré maior e termina em Ré, mas as quatro vozes de Bach passam tanto tempo na dominante "
                     "que, sozinhas, já dão Lá maior ao detector", em=0)
    for t, tipo, rotulo in [(0, "A", "Uma nota longa"), (VOLTA, "A", "De novo, com órgão"), (PARTE_2, "B", "O caminho escurece"),
                            (64, "BUILD", "Subida"), (CLIMAX, "C", "Violino e oboé"), (88, "OUTRO", "Descanso")]:
        a.secao(t, tipo, rotulo)
    a.dinamica((0, 62), (3, 70), (6, 66), (8, 72), (16, 70), (20, 66), (24, 58), (27, 66), (32, 76), (40, 74), (47, 64), (48, 66), (50, 76),
               (54, 82), (60, 72), (63, 62), (64, 68), (67, 78), (71, 72), (76, 80), (80, 86), (85, 94), (88, 84), (92, 72), (FIM, 60))
    cortes = [0, F(9, 2), 8, 12, 16, 20, 24, F(57, 2), 32, 36, 40, 44, 48, 52, 56, 60, 64, 68, 72, 76, 80, 84, 88, 92, 96]
    for x, y in zip(cortes, cortes[1:]):
        a.frase(F(x), F(y), 6)
    a.andamento(64, 38)
    a.andamento(80, 37)
    for t in (24, 48, 64):
        a.respira(t, 0.85)
    a.desliza(90, 94, 27)
    return a
