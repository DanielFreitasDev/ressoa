"""Sinfonia do Novo Mundo, 4º movimento: a abertura que acelera, o tema dos metais e, ligada pela nota Mi, a coda em Mi maior.

Vêm da partitura os compassos 1-65 (até a música quase sumir) e 321-348 (a trompa sozinha lembra o tema, a orquestra inteira responde).
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, corta


def c(k: int) -> F:
    return F(4 * (k - 1))


SALTO = 255  # o compasso 321 da partitura é o 66 da música
FL, OB, CL, FG, TBN, V1, V2, VLA, VC, CB, TPA_A, TPA_B, TPT, TIMP = range(14)
# um Ré que sobra nos trombones, no acorde de Mi menor do c.55; os c.45 e 48, iguais, só têm Mi e Sol. (parte, semínima, altura)
SOBRA = {(TBN, 216, 50)}


def aqui(k: int) -> int:
    """Compasso da partitura para o compasso da música."""
    return k - SALTO if k > 300 else k


def monta() -> Arranjo:
    f = Fonte("049-novo-mundo")
    a = Arranjo(49, "novo-mundo", "Sinfonia do Novo Mundo, 4º movimento", "New World Symphony, 4th movement", "classicos", tom=(4, True), formula=(4, 4), bpm=152, fonte=f,
                compositor="Antonín Dvořák", ano="1893",
                curiosidade="O astronauta Neil Armstrong levou uma gravação desta sinfonia na missão Apollo 11, a primeira a pousar na "
                            "Lua.",
                curiosidade_en="Neil Armstrong took a recording of this symphony on Apollo 11, the first mission to land on the Moon.")
    a.fim = c(aqui(349))
    tema = a.faixa("MELODY", "string-ensemble", "Violinos I e o tema", pan=-0.1, reverb=0.3, gainDb=1.0)
    trompetes = a.faixa("COUNTER", "trumpet", "Trompetes", nivel=4, pan=0.05, reverb=0.35)
    trompas = a.faixa("HARMONY", "horn", "Trompas", nivel=7, pan=-0.3, reverb=0.4)
    trombones = a.faixa("HARMONY", "trombone", "Trombones", nivel=4, pan=0.3, reverb=0.35)
    cordas = a.faixa("HARMONY", "string-ensemble", "Violinos II e violas", nivel=6, pan=0.25, reverb=0.3)
    madeiras = a.faixa("HARMONY", "flute", "Flautas e oboés", nivel=4, pan=-0.15, reverb=0.35)
    baixo = a.faixa("BASS", "double-bass", "Violoncelos e contrabaixos", nivel=3, reverb=0.2)
    timpano = a.faixa("EFFECTS", "timpani", "Tímpano", nivel=12, reverb=0.35)

    # quem canta em cada trecho: (início, o que já não entra, parte, transposição)
    # os trompetes estão uma oitava abaixo do som no arquivo: a segunda fonte, em Mi, põe a primeira nota na altura das trompas
    caminho = [(1, 10, V1, 0), (10, 26, TPT, 12), (26, 50, V1, 0), (50, 54, FL, 0), (54, 66, V1, 0),
               (321, 325, TPA_A, 0), (325, 333, V1, 0), (333, 340, TPT, 12), (340, 345, VLA, 12), (345, 348, V1, 0), (348, 349, FL, 0)]
    for de, ate, parte, oitava in caminho:
        a.melodia(c(de), c(ate), c(aqui(de)), parte, transpoe=oitava)

    def le(*partes: int) -> list[Som]:
        """As notas das partes, já nos compassos da música. Nenhuma atravessa a emenda."""
        return [replace(s, inicio=s.inicio + c(aqui(de)), duracao=min(s.duracao, c(ate) - c(de) - s.inicio))
                for de, ate in [(1, 66), (321, 349)] for p in partes for s in f.le(c(de), c(ate), p)
                if (p, s.inicio + c(de), s.altura) not in SOBRA]

    # quando o tema é dos metais, as cordas que o dobram recuam
    tema.automatiza("vol", [(F(0), 0.0), (c(10), 0.0), (c(10), -5.0), (c(26), -5.0), (c(26), 0.0), (c(aqui(321)), 0.0), (c(aqui(321)), -7.0), (c(aqui(325)), -7.0),
                            (c(aqui(325)), 0.0), (c(aqui(333)), 0.0), (c(aqui(333)), -4.0), (c(aqui(337)), -4.0), (c(aqui(337)), 0.0)])
    trompetes.poe(le(TPT), transpoe=12)
    trompetes.sons = [replace(s, forca=5) if c(10) <= s.inicio < c(26) or c(aqui(333)) <= s.inicio < c(aqui(337)) else s for s in trompetes.sons]
    trompas.poe(le(TPA_A, TPA_B))
    trompas.sons = [replace(s, forca=8) if c(aqui(321)) <= s.inicio < c(aqui(325)) else s for s in trompas.sons]  # o solo
    trombones.poe(le(TBN))
    cordas.poe(le(V2, VLA))
    # enquanto a melodia está com os metais ou com as flautas, os violinos I seguem com a sua parte
    violinos = le(V1)
    for de, ate in [(10, 26), (50, 54), (333, 345), (348, 349)]:
        cordas.poe(corta(violinos, c(aqui(de)), c(aqui(ate))))
    madeiras.poe(le(FL, OB))
    fagotes = le(FG)
    trompas.poe(corta(fagotes, c(50), c(54)) + corta(fagotes, c(61), c(66)))
    graves = le(VC)
    baixo.poe([s for s in graves if s.altura <= 60] + le(CB))
    cordas.poe([s for s in graves if s.altura > 60])
    timpano.poe(le(TIMP))

    a.acordes(acordes_das_notas(le(*range(TIMP)), F(0), a.fim, F(2)))
    a.tom(c(aqui(331)), 4, False)
    for k, tipo, rotulo in [(1, "INTRO", "Duas notas que aceleram"), (10, "A", "O tema nos metais"), (18, "A", "O tema mais alto"), (26, "B", "As cordas respondem"),
                            (34, "A", "O tema nos violinos"), (44, "C", "Tercinas"), (50, "BRIDGE", "Flautas em voz baixa"), (54, "C", "Tercinas outra vez"),
                            (61, "BREAK", "A música se apaga"), (321, "BRIDGE", "Uma trompa ao longe"), (327, "DROP", "A orquestra inteira"),
                            (333, "OUTRO", "O tema em Mi maior")]:
        a.secao(c(aqui(k)), tipo, rotulo)
    nivel = [(1, 74), (3, 82), (4, 78), (6, 98), (8, 104), (9, 108), (10, 106), (18, 108), (26, 104), (26, 90), (30, 90), (33, 98), (34, 108), (40, 110), (44, 112), (44, 92),
             (50, 94), (50, 66), (54, 70), (54, 90), (58, 98), (60, 104), (61, 92), (62, 74), (64, 62), (66, 50), (321, 50), (321, 58), (325, 60), (327, 104), (329, 110),
             (333, 108), (337, 110), (340, 108), (344, 112), (348, 108), (349, 90)]
    a.dinamica(*[(c(aqui(k)) if k != 66 else c(66), v) for k, v in nivel])
    for x, y in [(1, 3), (4, 6), (6, 8), (10, 12), (12, 14), (14, 16), (16, 18), (18, 20), (20, 22), (22, 24), (24, 26), (26, 30), (30, 34), (34, 36), (36, 38), (38, 40),
                 (44, 47), (47, 50), (50, 52), (52, 54), (54, 57), (57, 60), (321, 323), (323, 325), (327, 329), (333, 335), (335, 337), (340, 342), (342, 344)]:
        a.frase(c(aqui(x)), c(aqui(y)), 5)

    a.respira(c(50), 0.95)
    a.desliza(c(62), c(65), 126)
    a.andamento(c(aqui(321)), 112)
    a.desliza(c(aqui(325)), c(aqui(327)), 140)
    a.andamento(c(aqui(327)), 126)  # a orquestra responde larga, e só depois retoma o passo
    a.andamento(c(aqui(333)), 144)
    a.andamento(c(aqui(337)), 152)
    a.desliza(c(aqui(345)), c(aqui(348)), 112)
    a.andamento(c(aqui(348)), 72)
    return a
