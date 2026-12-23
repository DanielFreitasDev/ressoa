"""Jingle Bells, para uma bandinha de trenó: guizos, clarinete, trompete, cavaquinho no lugar do banjo e tuba.

O refrão, que todo mundo conhece, abre a música; a estrofe entra entre um refrão e outro, e o último sobe um tom.
A fonte traz melodia e cifra. A levada, a segunda voz e o contracanto são deste arranjo.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, corta, move, progressao
from levadas import BLOCO, CAIXA, PRATO, acordes, baixo, dedilhado, segunda_voz

BARRA = F(2)
PARTE = 16 * BARRA
CLAVE, GUIZO = 75, 54
SOL = [7, 9, 11, 0, 2, 4, 6]
LA = [9, 11, 1, 2, 4, 6, 8]

# as cifras da fonte, compasso a compasso
CIFRA_ESTROFE = "G | G | G | C | Am | D7 | D7 | G | G | G | G | C C C E7/B | Am | G | Am D7 | G"
CIFRA_REFRAO = "G | G | G C | G | Am D7 | G Em | A7 | Am7 D7 | G | G | G C | G | C | G | Am D7 | G"


def _guizos(de: F, ate: F, trote: bool, forca: int = 0) -> list[Som]:
    """Guizos em colcheias e, no trote, os cascos do cavalo: clave no tempo e bloco no contratempo."""
    saida, t = [], F(de)
    while t < ate:
        saida += [Som(t + F(k, 2), F(1, 4), GUIZO, forca + f) for k, f in enumerate((4, -10, 0, -8))]
        if trote:
            saida += [Som(t + F(k, 2), F(1, 4), CLAVE if k % 2 == 0 else BLOCO, forca + f) for k, f in enumerate((-4, -8, -6, -10))]
        t += BARRA
    return saida


# contracanto da trompa na segunda estrofe, um compasso por item: (altura, duração)
TROMPA = [[(67, 2)], [(66, 1), (64, 1)], [(62, 2)], [(67, 1), (64, 1)], [(64, 1), (60, 1)], [(62, 1), (66, 1)], [(69, 1), (66, 1)], [(67, 2)],
          [(62, 2)], [(62, 1), (64, 1)], [(67, 1), (65, 1)], [(64, F(3, 2)), (62, F(1, 2))], [(60, 1), (64, 1)], [(67, 1), (62, 1)],
          [(64, 1), (66, 1)], [(67, 1), (68, 1)]]


def _canto_da_trompa(em: F) -> list[Som]:
    saida, t = [], F(em)
    for altura, dura in (nota for compasso in TROMPA for nota in compasso):
        saida.append(Som(t, F(dura), altura))
        t += dura
    return saida


def monta() -> Arranjo:
    f = Fonte("054-jingle-bells")
    a = Arranjo(54, "jingle-bells", "Jingle Bells", "Jingle Bells", "natal", tom=(7, False), formula=(2, 4), bpm=106, fonte=f,
                compositor="James Lord Pierpont", ano="1857",
                curiosidade="Em 16 de dezembro de 1965, astronautas da Gemini 6 tocaram Jingle Bells com gaita e guizos no espaço.",
                curiosidade_en="On 16 December 1965, the Gemini 6 astronauts played Jingle Bells in space on harmonica and sleigh bells.")
    refrao1 = 4 * BARRA
    estrofe1, refrao2, estrofe2, refrao3, coda = (refrao1 + k * PARTE for k in range(1, 6))
    acorde_final = coda + 3 * BARRA
    a.fim = coda + 6 * BARRA
    a.tom(refrao3, 9, False)

    a.faixa("MELODY", "clarinet", "Clarinete", reverb=0.25)
    trompete = a.faixa("COUNTER", "trumpet", "Trompete", nivel=1, pan=0.25, reverb=0.25)
    trompa = a.faixa("COUNTER", "horn", "Trompa", nivel=-2, pan=-0.25, reverb=0.3)
    sininhos = a.faixa("COUNTER", "glockenspiel", "Glockenspiel", nivel=-6, pan=-0.35, reverb=0.3)
    cavaquinho = a.faixa("ARPEGGIO", "ukulele", "Cavaquinho, como um banjo", nivel=-1, pan=0.35, reverb=0.15)
    pizzicato = a.faixa("HARMONY", "pizzicato", "Pizzicato", nivel=3, pan=-0.1, reverb=0.25)
    tuba = a.faixa("BASS", "tuba", "Tuba", reverb=0.2)
    trote = a.faixa("DRUMS", "kit-orchestra", "Guizos e cascos", nivel=-2, reverb=0.2)

    # melodia: o refrão canta uma oitava acima; a primeira estrofe desce para o registro escrito
    m_r1 = a.melodia(32, 64, refrao1, transpoe=12)
    m_e1 = a.melodia(0, 32, estrofe1)
    m_r2 = a.melodia(32, 64, refrao2, transpoe=12)
    m_e2 = a.melodia(0, 32, estrofe2, transpoe=12)
    m_r3 = a.melodia(32, 64, refrao3, transpoe=14)
    m_coda = a.melodia(56, 64, coda, transpoe=14)
    a.fermata(F(4))
    melodias = m_r1 + m_e1 + m_r2 + m_e2 + m_r3 + m_coda

    estrofe, refrao = progressao(CIFRA_ESTROFE, BARRA), progressao(CIFRA_REFRAO, BARRA)
    um_tom = [(t, c.transpoe(2)) for t, c in refrao]
    harmonia = a.acordes(progressao("G | G | G | D7", BARRA))
    harmonia += a.acordes(refrao, refrao1) + a.acordes(estrofe, estrofe1) + a.acordes(refrao, refrao2) + a.acordes(estrofe, estrofe2)
    harmonia += a.acordes(progressao("E7", BARRA), refrao3 - 1)  # a dominante que leva o refrão para Lá
    harmonia += a.acordes(um_tom, refrao3) + a.acordes([(t - 24, c) for t, c in um_tom if t >= 24], coda)

    tuba.poe(baixo("marcha", harmonia, F(0), acorde_final, (31, 47)))
    pizzicato.poe(acordes("marcha", harmonia, F(0), acorde_final, (55, 74), melodias))
    rolo = [(F(k, 4), F(1, 4), i, 3 if k in (0, 3, 6) else -4) for k, i in enumerate((0, 2, 3, 1, 2, 3, 0, 2))]
    for t in (refrao2, refrao3):
        cavaquinho.poe(dedilhado("marcha", harmonia, t, t + PARTE, (57, 76), melodias, rolo))
    cavaquinho.poe(dedilhado("marcha", harmonia, coda, acorde_final, (57, 76), melodias, rolo))
    batida = [(F(0), F(1, 4), -6), (F(1, 2), F(1, 4), 2), (F(3, 4), F(1, 4), -6), (F(3, 2), F(1, 4), 2)]
    cavaquinho.poe(acordes("marcha", harmonia, estrofe2, refrao3, (60, 76), melodias, ritmo=batida))

    # metais: segunda voz no segundo refrão, contracanto na estrofe e a melodia dobrada no último
    trompete.poe(segunda_voz(m_r2, harmonia, SOL, 8))
    trompa.poe(_canto_da_trompa(estrofe2))
    ultimos = m_r3 + m_coda[:-1] + [replace(m_coda[-1], duracao=F(4))]
    trompete.poe(move(ultimos, transpoe=-12), forca=4)
    trompa.poe(segunda_voz(move(ultimos, transpoe=-12), harmonia, LA, 4))
    trompete.poe([Som(refrao3 - 1 + F(k, 4), F(1, 4), n, k * 2) for k, n in enumerate((64, 68, 71, 74))])  # Mi com sétima, para subir

    # glockenspiel: responde na introdução, marca o primeiro refrão e brilha por cima dos outros
    sininhos.poe([Som(F(4) + F(k, 2), F(1, 2), n) for k, n in enumerate((91, 95, 98, 95, 90, 93, 96, 93))])
    sininhos.poe([s for s in m_r1 if s.inicio % 2 == 0], transpoe=12)
    sininhos.poe(corta(m_r2, refrao2 + 16, estrofe2), transpoe=12)
    sininhos.poe(ultimos, transpoe=12)

    # guizos do começo ao fim; os cascos ficam na introdução e nas estrofes
    trote.poe(_guizos(F(0), refrao1, True) + _guizos(refrao1, estrofe1, False) + _guizos(estrofe1, refrao2, True, -2))
    trote.poe(_guizos(refrao2, estrofe2, False, 2) + _guizos(estrofe2, refrao3, True) + _guizos(refrao3, acorde_final, False, 4))
    for t in (refrao2, refrao3):
        trote.poe([Som(t - 1 + F(k, 4), F(1, 4), CAIXA, -8 + 3 * k) for k in range(4)] + [Som(t, F(2), PRATO, -2)])
    for k in range(int(refrao3), int(acorde_final), 2):
        trote.poe([Som(F(k) + 1, F(1, 4), CAIXA, -10)])

    # acorde final: todos juntos, e os guizos sacudindo até parar
    trote.poe([Som(acorde_final, F(4), PRATO, 4)] + [Som(acorde_final + F(k, 4), F(1, 4), GUIZO, 2 - k) for k in range(16)])
    tuba.poe([Som(acorde_final, F(4), 33, 4)])
    pizzicato.poe([Som(acorde_final, F(4), n) for n in (57, 61, 64, 69)])
    cavaquinho.poe([Som(acorde_final + F(k, 12), F(4) - F(k, 12), n) for k, n in enumerate((61, 64, 69, 73))])

    a.secao(0, "INTRO", "O trenó se aproxima")
    a.secao(refrao1, "A", "Clarinete")
    a.secao(estrofe1, "B", "Pela neve")
    a.secao(refrao2, "A", "Entra a banda")
    a.secao(estrofe2, "B", "Trompa ao fundo")
    a.secao(refrao3, "A", "Um tom acima")
    a.secao(coda, "OUTRO", "Chegada")
    a.dinamica((0, 50), (refrao1, 62), (refrao1 + 24, 68), (estrofe1, 64), (estrofe1 + 24, 74), (refrao2, 76), (refrao2 + 24, 82), (estrofe2, 74),
               (estrofe2, 66), (estrofe2 + 24, 78), (refrao3, 88), (refrao3 + 24, 96), (coda, 88), (acorde_final, 100))
    for t in (refrao1, estrofe1, refrao2, estrofe2, refrao3):
        for k in range(4):
            a.frase(t + 8 * k, t + 8 * k + 8, 6)
    a.frase(coda, coda + 6, 6)
    for t in (refrao2, refrao3):
        a.respira(t, 0.9)
    a.andamento(refrao3, 110)
    a.desliza(coda, acorde_final, 84)
    return a
