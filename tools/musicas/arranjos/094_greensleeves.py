"""Greensleeves, para um conjunto renascentista: oboé, flauta doce, alaúde, harpa, violas da gamba e tamboril.

Melodia, baixo e harmonia vêm da partitura. O alaúde (violão), a harpa, as linhas da flauta e da viola são deste arranjo.
Estrofe e refrão duas vezes, a segunda com todos, e a última frase da estrofe como despedida.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, corta, inferior, progressao, toca
from levadas import contracanto, dedilhado, sem_choques

BARRA = F(3)
PARTE = 16 * BARRA
TAMBOR, ARO, PANDEIROLA = 41, 37, 54
# a flauta doce por cima da segunda estrofe: notas longas em movimento contrário ao do canto
DESCANTE = ("81:3  84:2 83:1  83:3  86:2 83:1  81:3  84:2 81:1  88:2 86:1  83:2 -:1  "
            "84:2 83:1  81:3/2 83:1/2 84:1  86:2 83:1  83:3  81:3  83:3/2 81:1/2 83:1  84:2 83:1  81:3")


def frase(texto: str, em: F, forca: int = 0) -> list[Som]:
    """"60:1 -:1/2 62:1/2" vira notas em sequência (altura MIDI : duração); o traço é pausa."""
    sons, t = [], F(em)
    for peca in texto.split():
        altura, dura = peca.split(":")
        if altura != "-":
            sons.append(Som(t, F(dura), int(altura), forca))
        t += F(dura)
    return sons


def monta() -> Arranjo:
    f = Fonte("094-greensleeves")
    a = Arranjo(94, "greensleeves", "Greensleeves", "Greensleeves", "mundo", tom=(9, True), formula=(3, 4), bpm=120, fonte=f,
                ano="1580", pais=("Inglaterra", "England"),
                curiosidade="Diz a lenda que o autor foi o rei Henrique VIII, mas o estilo da música só chegou à Inglaterra depois da "
                            "morte dele.",
                curiosidade_en="Legend says King Henry VIII wrote it, but the style of the music only reached England after his death.")
    v1 = 4 * BARRA
    r1, v2, r2, adeus = (v1 + k * PARTE for k in (1, 2, 3, 4))
    ultimo = adeus + 8 * BARRA - BARRA  # o último Lá do canto
    a.fim = ultimo + 2 * BARRA
    a.faixa("MELODY", "oboe", "Oboé", reverb=0.3)
    flauta = a.faixa("COUNTER", "flute", "Flauta doce", nivel=-1, pan=-0.3, reverb=0.35)
    viola = a.faixa("COUNTER", "viola", "Viola da gamba", nivel=0, pan=0.3, reverb=0.3)
    alaude = a.faixa("ARPEGGIO", "guitar", "Alaúde", nivel=5, pan=-0.15, reverb=0.25)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa", nivel=1, pan=0.25, reverb=0.35)
    baixo = a.faixa("BASS", "cello", "Gamba baixo", nivel=-3, pan=0.1, reverb=0.3)
    tamboril = a.faixa("DRUMS", "kit-orchestra", "Tamboril e pandeirola", nivel=-4, reverb=0.3)

    # na fonte a anacruse ocupa a primeira semínima; estrofe e refrão são seguidos
    canto = a.melodia(0, 1 + 2 * PARTE, v1 - 1)
    canto += a.melodia(0, 1 + 2 * PARTE, v2 - 1)
    canto += a.melodia(24, 49, adeus - 1)
    a.fermata(F(5))

    esquerda = f.le(F(1), 1 + 2 * PARTE, 1)
    lida = acordes_das_notas(esquerda, F(0), 2 * PARTE, BARRA)
    baixos = [Som(s.inicio, BARRA, s.altura) for s in inferior(esquerda) if s.inicio % BARRA == 0]
    harmonia = a.acordes(progressao("Am | G | F | E7", BARRA))
    harmonia += a.acordes(lida, v1) + a.acordes(lida, v2)
    harmonia += a.acordes([(t - 24, c) for t, c in lida if 24 <= t < 48], adeus)

    preludio = [Som(F(3 * k), BARRA, n) for k, n in enumerate((45, 43, 41, 40))]
    baixo.poe(preludio, forca=-6)
    baixo.poe(toca(corta(baixos, F(24), 2 * PARTE), 0.95), v1)
    baixo.poe(toca(baixos, 0.95), v2)
    baixo.poe([Som(s.inicio - 24, s.duracao, s.altura, -4) for s in corta(baixos, F(24), F(45))], adeus)

    # o polegar do alaúde toca o baixo da partitura; os outros dedos, o acorde
    calmo = [(F(1, 2), F(5, 2), 1, -4), (F(1), F(2), 2, 0), (F(3, 2), F(3, 2), 1, -4), (F(2), F(1), 0, -2), (F(5, 2), F(1, 2), 1, -5)]
    danca = [(F(1), F(1), 1, -3), (F(1), F(1), 2, -3), (F(3, 2), F(1, 2), 0, -8), (F(2), F(1), 1, 0), (F(2), F(1), 2, 0)]
    polegar = preludio + [Som(v1 + s.inicio, s.duracao, s.altura) for s in baixos] + [Som(v2 + s.inicio, s.duracao, s.altura) for s in baixos]
    polegar += [Som(adeus - 24 + s.inicio, s.duracao, s.altura) for s in corta(baixos, F(24), F(45))]
    for de, ate, desenho in ((F(0), r1, calmo), (r1, v2, danca), (r2, adeus, danca), (adeus, ultimo, calmo)):
        alaude.poe(dedilhado("valsa", harmonia, de, ate, (51, 66), canto, desenho, BARRA))
        alaude.poe(corta(polegar, de, ate), forca=4)
    # na segunda estrofe a harpa toma o lugar do alaúde; no último refrão os dois tocam juntos
    onda = [(F(k, 2), F(3) - F(k, 2), i, 2 if k == 0 else -3) for k, i in enumerate((0, 1, 2, 3, 2, 1))]
    harpa.poe(dedilhado("valsa", harmonia, v2, r2, (48, 67), canto, onda, BARRA))
    cheia = [(F(k, 2), F(3) - F(k, 2), i, 2 if k == 0 else -3) for k, i in enumerate((0, 2, 3, 1, 3, 2))]
    harpa.poe(dedilhado("valsa", harmonia, r2, adeus, (52, 71), canto, cheia, BARRA))

    viola.poe(contracanto(harmonia, r1, v2, (52, 65), canto, BARRA))
    viola.poe(contracanto(harmonia, v2 + 24, r2, (52, 65), canto, BARRA))
    viola.poe(contracanto(harmonia, r2, adeus, (55, 69), canto, F(3, 2)), forca=2)
    flauta.poe(sem_choques(frase(DESCANTE, v2), canto))
    flauta.poe([Som(s.inicio, s.duracao, s.altura + 12) for s in corta(canto, r2, adeus - 1)])

    def batida(de: F, ate: F, pecas: list[tuple]) -> None:
        for k in range(int((ate - de) / (2 * BARRA))):
            tamboril.poe([Som(de + 2 * BARRA * k + q, F(1, 2), p, x) for q, p, x in pecas])
    # o balanço do 6/8 da dança: longa e breve
    pulso = [(F(0), TAMBOR, 0), (F(2), TAMBOR, -10), (F(3), TAMBOR, -4), (F(5), TAMBOR, -10)]
    batida(r1, v2, pulso)
    batida(v2 + 24, r2, [(F(0), TAMBOR, -6), (F(3), TAMBOR, -10)])
    batida(r2, adeus, pulso + [(F(q), PANDEIROLA, x) for q, x in ((0, -8), (2, -12), (3, -2), (5, -12))] + [(F(9, 2), ARO, -14)])
    tamboril.poe([Som(r2 - 1 + F(k, 3), F(1, 3), TAMBOR, -10 + 4 * k) for k in range(3)])

    # o último acorde: harpa do grave ao agudo, com o alaúde e o baixo
    for k, n in enumerate((45, 52, 57, 60, 64, 69, 72, 76, 81)):
        harpa.poe([Som(ultimo + F(k, 5), a.fim - ultimo - F(k, 5), n, 2 - k)])
    alaude.poe([Som(ultimo, a.fim - ultimo, n) for n in (45, 52, 57, 60)])
    baixo.poe([Som(ultimo, a.fim - ultimo, 45, -4)])

    a.secao(0, "INTRO", "O alaúde")
    a.secao(v1, "A", "Estrofe, só oboé e alaúde")
    a.secao(r1, "B", "Refrão, entra o tamboril")
    a.secao(v2, "A", "Estrofe com harpa e flauta doce")
    a.secao(r2, "B", "Refrão com todos")
    a.secao(adeus, "OUTRO", "Despedida")
    a.dinamica((0, 58), (v1, 62), (v1 + 24, 66), (r1, 72), (r1, 78), (r1 + 24, 78), (v2 - 3, 70), (v2, 66), (v2 + 24, 74), (r2 - 6, 80), (r2, 88),
               (r2 + 24, 95), (r2 + 39, 92), (adeus - 1, 72), (adeus - 1, 62), (a.fim, 44))
    for t in (v1, r1, v2, r2):
        for k in range(4):
            comeco = t + 12 * k - (0 if t in (r1, r2) and k % 2 == 0 else 1)
            a.frase(comeco, t + 12 * k + 11 + (1 if t in (v1, v2) and k == 3 else 0), 7)
    a.frase(adeus - 1, adeus + 11, 6)
    a.frase(adeus + 11, a.fim, 6)
    a.andamento(r1, 126)
    a.andamento(v2 - 1, 122)
    a.andamento(r2, 130)
    a.andamento(adeus - 1, 112)
    for t in (v1 - 1, r1, v2 - 1, r2, adeus - 1):
        a.respira(t, 0.84, F(3, 2))
    a.desliza(ultimo - 9, ultimo, 68)
    a.andamento(ultimo, 88)  # o acorde preso não se arrasta
    return a
