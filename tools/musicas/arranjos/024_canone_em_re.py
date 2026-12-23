"""Cânone em Ré, para três violinos, violoncelo e violão. Compassos 1 a 30 e a cadência final (53 a 57).

As três vozes e o baixo são os da partitura. O violão realiza o baixo contínuo, que Pachelbel deixava ao músico, e as
cordas de fundo só aparecem quando os violinos sobem.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, monta_trechos, progressao
from levadas import acordes, camada, dedilhado, sem_choques


def c(k: int) -> F:
    return F(4 * (k - 1))


# Depois do compasso 30 a música salta para as últimas cinco barras, que caem no mesmo ponto do baixo.
TRECHOS = [(c(1), c(31), c(1)), (c(53), c(58), c(31))]
FINAL = c(35)


def prende(sons: list[Som]) -> list[Som]:
    """O último acorde tem uma semínima na partitura; aqui ele soa três."""
    return [replace(s, duracao=F(3)) if s.inicio >= FINAL else s for s in sons]


def monta() -> Arranjo:
    f = Fonte("024-canone-em-re")
    a = Arranjo(24, "canone-em-re", "Cânone em Ré", "Canon in D", "classicos", tom=(2, False), formula=(4, 4), bpm=60, fonte=f,
                compositor="Johann Pachelbel", ano="1680–1706",
                curiosidade="O Cânone ficou esquecido por séculos. A fama veio com uma gravação de 1968, da orquestra de Jean-François "
                            "Paillard.",
                curiosidade_en="The Canon was forgotten for centuries. Fame came with a 1968 recording by Jean-François Paillard's "
                               "chamber orchestra.")
    a.fim = c(36)
    a.faixa("MELODY", "violin", "Violino I", pan=-0.35, reverb=0.3)
    segundo = a.faixa("COUNTER", "violin", "Violino II", nivel=7, pan=0.35, reverb=0.3)
    terceiro = a.faixa("COUNTER", "violin", "Violino III", nivel=5, reverb=0.35)
    violao = a.faixa("ARPEGGIO", "guitar", "Violão, baixo contínuo", pan=0.15, reverb=0.2)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas ao fundo", nivel=-2, reverb=0.4)
    baixo = a.faixa("BASS", "cello", "Violoncelo", pan=0.1, reverb=0.25)
    fundo = a.faixa("SUB", "double-bass", "Contrabaixo", nivel=-6, reverb=0.2)

    violino = []
    for de, ate, em in TRECHOS:
        violino += a.melodia(de, ate, em)
    a.fermata(F(3))
    outras = [prende(monta_trechos(f, TRECHOS, p)) for p in (1, 2)]
    segundo.poe(outras[0])
    terceiro.poe(outras[1])
    ground = prende(monta_trechos(f, TRECHOS, 3))
    baixo.poe(ground)
    for s in ground:
        if s.inicio >= c(7):  # uma oitava abaixo, menos o Ré mais grave, que o contrabaixo não tem
            fundo.poe([s], transpoe=-12 if s.altura >= 40 else 0)

    harmonia = a.acordes([(em + t, x) for em in range(0, 136, 8) for t, x in progressao("D A Bm F#m | G D G A", F(4))] + progressao("D", F(4), FINAL))
    cantam = violino + outras[0] + outras[1]
    batida = [(F(k), F(1), 0 if k % 2 == 0 else -3) for k in range(4)]
    quebrado = [(F(k, 2), F(1), i, 0 if k % 2 == 0 else -5) for k, i in enumerate((0, 2, 1, 2, 0, 2, 1, 2))]
    violao.poe(dedilhado("hino", harmonia, c(3), c(11), (50, 66), padrao=quebrado))
    violao.poe(acordes("hino", harmonia, c(11), c(19), (50, 66), ritmo=batida))
    violao.poe(dedilhado("hino", harmonia, c(19), FINAL, (50, 66), padrao=quebrado))
    violao.poe([Som(FINAL + F(k, 6), F(3) - F(k, 6), n, -k) for k, n in enumerate((50, 57, 62, 66))])
    cordas.poe(sem_choques(camada(harmonia, c(15), c(23), (50, 66)), cantam))
    cordas.poe(sem_choques(camada(harmonia, c(27), FINAL, (50, 66)), cantam))
    cordas.poe([Som(FINAL, F(3), n) for n in (50, 57, 62, 66)])

    for k, tipo, rotulo in [(1, "INTRO", "Oito notas"), (3, "A", "Primeiro violino"), (5, "A", "Entra o segundo"), (7, "A", "Entra o terceiro"),
                            (11, "B", "As notas dobram"), (15, "C", "O canto sobe"), (19, "DROP", "Fusas"), (23, "BREAK", "Conversa aos saltos"),
                            (27, "BUILD", "Tudo de novo a girar"), (31, "OUTRO", "Cadência")]:
        a.secao(c(k), tipo, rotulo)
    a.dinamica((0, 60), (c(3), 62), (c(5), 64), (c(7), 66), (c(11), 72), (c(15), 80), (c(18), 88), (c(19), 92), (c(23), 88), (c(23), 72),
               (c(27), 76), (c(30), 88), (c(31), 92), (c(34), 96), (FINAL, 84), (a.fim, 76))
    for k in range(3, 34, 2):
        a.frase(c(k), c(k + 2), 6)
    a.andamento(c(11), 61)
    a.andamento(c(23), 59)
    a.andamento(c(27), 62)
    for k in (11, 19, 27, 31):
        a.respira(c(k), 0.93)
    a.desliza(c(34), FINAL, 44)
    return a
