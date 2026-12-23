"""Badinerie, para flauta, cordas e cravo. Peça inteira, com as duas repetições.

As cinco partes são as da partitura; o cravo é a realização do baixo contínuo. Na repetição da primeira parte as cordas
largam o arco e a flauta brinca em cima do pizzicato.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, toca
from levadas import acordes, sem_choques

A, B = (F(0), F(32)), (F(32), F(80))
#         de, até, onde começa na música
VOLTAS = [(*A, F(0)), (*A, F(32)), (*B, F(64)), (*B, F(112))]
FIM_DA_OBRA = F(160)
# mordentes da flauta: a fonte a os escreve por extenso no primeiro violino, em semicolcheias, e a flauta anda junto com ele
MORDENTES = [(12, -1), (13, -1), (16, -1), (17, -1), (56, -2), (57, -2), (60, -2), (61, -2)]


def monta() -> Arranjo:
    f = Fonte("018-badinerie")
    a = Arranjo(18, "badinerie", "Badinerie", "Badinerie", "classicos", tom=(11, True), formula=(2, 4), bpm=122, fonte=f,
                compositor="Johann Sebastian Bach", ano="c. 1738",
                curiosidade="\"Badinerie\" vem do francês e quer dizer brincadeira, gracejo.",
                curiosidade_en="\"Badinerie\" comes from French and means banter or playful teasing.")
    a.fim = FIM_DA_OBRA + 2
    a.faixa("MELODY", "flute", "Flauta", reverb=0.2)
    primeiro = a.faixa("COUNTER", "violin", "Violino I", nivel=-3, pan=-0.35, reverb=0.2)
    segundo = a.faixa("HARMONY", "string-ensemble", "Violinos II", nivel=3, pan=0.2, reverb=0.2)
    viola = a.faixa("HARMONY", "viola", "Violas", nivel=2, pan=0.35, reverb=0.2)
    belisca = a.faixa("HARMONY", "pizzicato", "Cordas em pizzicato", nivel=6, pan=-0.15, reverb=0.2)
    cravo = a.faixa("HARMONY", "harpsichord", "Cravo", nivel=-1, pan=0.15, reverb=0.15)
    baixo = a.faixa("BASS", "cello", "Violoncelo", pan=0.05, reverb=0.15)
    fundo = a.faixa("SUB", "double-bass", "Contrabaixo", nivel=-6, reverb=0.15)

    flauta, harmonia = [], []
    for volta, (de, ate, em) in enumerate(VOLTAS):
        flauta += a.melodia(de, ate, em)
        for t, intervalo in MORDENTES:
            if de <= t < ate:
                faixa, k = a._escrita_em(em + t - de)
                nota = faixa.sons[k]
                faixa.sons[k] = replace(nota, duracao=F(1, 4))
                a._enfeita(faixa, Som(nota.inicio + F(1, 4), F(1, 4), nota.altura + intervalo, -4), nota.inicio)
        vozes = [f.le(de, ate, p) for p in range(5)]
        curtas = [toca(v, 0.8) for v in vozes]
        if volta == 1:
            belisca.poe(vozes[1] + vozes[2] + vozes[3], em)
        else:
            primeiro.poe(curtas[1], em)
            segundo.poe(curtas[2], em)
            viola.poe(curtas[3], em)
        baixo.poe(toca(vozes[4], 0.55 if volta == 1 else 0.8), em)
        if volta != 1:
            fundo.poe([s for s in curtas[4] if s.altura >= 40], em, transpoe=-12)
        harmonia += a.acordes(acordes_das_notas([s for v in vozes for s in v], F(0), ate - de, F(1)), em)

    batidas = [(F(k), F(1, 2), 2 if k % 2 == 0 else -3) for k in range(4)]
    contratempo = [(F(k) + F(1, 2), F(1, 4), 0) for k in range(4)]
    for de, ate, ritmo in [(F(0), F(32), batidas), (F(32), F(64), contratempo), (F(64), FIM_DA_OBRA, batidas)]:
        cravo.poe(sem_choques(acordes("hino", harmonia, de, ate, (52, 69), flauta, ritmo=ritmo), flauta))

    # o último acorde, uma semínima na partitura, soa um compasso a mais
    a.fermata(F(5, 2))
    ultimo = FIM_DA_OBRA - 1
    for faixa in (primeiro, segundo, viola, baixo, fundo):
        faixa.sons = [replace(s, duracao=F(5, 2)) if s.inicio == ultimo else s for s in faixa.sons]
    cravo.sons = [s for s in cravo.sons if s.inicio < ultimo] + [Som(ultimo + F(k, 12), F(5, 2) - F(k, 12), n, 4) for k, n in enumerate((54, 59, 62, 66))]

    for t, tipo, rotulo in [(0, "A", "A brincadeira"), (32, "A", "De novo, em pizzicato"), (64, "B", "Resposta em Fá sustenido menor"),
                            (76, "B", "Passa por Ré maior"), (96, "C", "Volta para casa"), (112, "B", "Resposta, com tudo"),
                            (124, "B", "Ré maior, mais forte"), (144, "C", "Corrida final"), (156, "OUTRO", "Último gracejo")]:
        a.secao(t, tipo, rotulo)
    a.dinamica((0, 82), (12, 80), (12, 74), (16, 74), (16, 82), (20, 78), (32, 90), (32, 62), (44, 60), (48, 66), (52, 64), (63, 78),
               (64, 78), (76, 72), (88, 78), (92, 74), (96, 82), (104, 72), (111, 84), (112, 86), (124, 78), (136, 88), (140, 80),
               (144, 94), (152, 88), (156, 100), (a.fim, 96))
    for de, _, em in VOLTAS:
        cortes = [0, 8, 12, 16, 20, 32] if de == 0 else [0, 8, 12, 24, 28, 32, 40, 48]
        for x, y in zip(cortes, cortes[1:]):
            a.frase(em + x, em + y, 6)
        if em:
            a.respira(em, 0.9)
    a.desliza(FIM_DA_OBRA - 4, FIM_DA_OBRA - 1, 86)
    a.acorde_final(2.2)
    return a
