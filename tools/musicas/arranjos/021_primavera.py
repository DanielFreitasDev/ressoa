"""A Primavera, 1º movimento, para violino solo, cordas e cravo. Movimento inteiro.

As cordas são as da partitura; o cravo é a realização do baixo contínuo, que Vivaldi deixava ao músico.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, acordes_das_notas, move, toca
from levadas import acordes


def barra(k: int) -> F:
    return F(1, 2) + 4 * k  # a anacruse ocupa a primeira colcheia


def monta() -> Arranjo:
    f = Fonte("021-primavera")
    a = Arranjo(21, "primavera", "Primavera, 1º movimento", "Spring, 1st movement", "classicos", tom=(4, False), formula=(1, 8), bpm=115,
                fonte=f, compositor="Antonio Vivaldi", ano="1725",
                curiosidade="Vivaldi publicou As Quatro Estações com quatro sonetos, que contam em versos o que a música mostra.",
                curiosidade_en="Vivaldi published The Four Seasons with four sonnets, which tell in verse what the music portrays.")
    a.formula(F(1, 2), 4, 4)
    a.fim = barra(82)
    a.faixa("MELODY", "violin", "Violino solo", pan=-0.1, reverb=0.25)
    primeiro = a.faixa("COUNTER", "string-ensemble", "Violinos I", nivel=-2, pan=-0.35, reverb=0.25)
    segundo = a.faixa("HARMONY", "string-ensemble", "Violinos II", nivel=3, pan=0.15, reverb=0.25)
    violas = a.faixa("HARMONY", "viola", "Violas", nivel=2, pan=0.35, reverb=0.25)
    cravo = a.faixa("HARMONY", "harpsichord", "Cravo", nivel=-3, pan=0.2, reverb=0.2)
    baixo = a.faixa("BASS", "cello", "Violoncelos", nivel=-2, pan=0.1, reverb=0.2)
    fundo = a.faixa("SUB", "double-bass", "Contrabaixo", nivel=-9, reverb=0.2)

    a.melodia(0, a.fim, 0)
    vozes = [f.le(F(0), a.fim, p) for p in range(5)]
    primeiro.poe(vozes[1])
    segundo.poe(vozes[2])
    violas.poe(vozes[3])
    baixo.poe(vozes[4])
    tutti = [(0, 13), (27, 30), (40, 43), (55, 58), (65, 70), (75, 82)]
    for x, y in tutti:
        de, ate = barra(x) if x else F(0), barra(y)
        fundo.poe(toca([s for s in vozes[4] if de <= s.inicio < ate and s.altura >= 40], 0.9), transpoe=-12)

    # o cravo toca onde há baixo contínuo; nos passarinhos (c. 14-27) Vivaldi deixa só os três violinos
    harmonia = a.acordes(acordes_das_notas([s for v in vozes for s in v], F(1, 2), a.fim, F(1)))
    batidas = [(k, F(3, 4), 0 if k % 2 == 0 else -4) for k in range(4)]
    cheio = [(F(0), F(1, 2), 4), (F(1), F(1, 2), -2), (F(2), F(1, 2), 2), (F(3), F(1, 2), -2)]
    for x, y in tutti:
        cravo.poe(acordes("hino", harmonia, barra(x), barra(y), (52, 71), vozes[0], ritmo=batidas))
    cravo.poe(acordes("hino", harmonia, barra(30), barra(40), (52, 68), vozes[0], ritmo=[(F(0), F(3, 2), -2), (F(2), F(3, 2), -4)]))
    cravo.poe(acordes("hino", harmonia, barra(43), barra(55), (52, 71), vozes[0], ritmo=cheio))
    cravo.poe(acordes("hino", harmonia, barra(70), barra(75), (52, 71), vozes[0], ritmo=batidas))

    for k, tipo, rotulo in [(13, "B", "Canto dos pássaros"), (27, "A", "O tema volta"), (30, "C", "Fontes e brisa"),
                            (40, "A", "Tema em Si maior"), (43, "BREAK", "Tempestade"), (55, "A", "Tema em Dó sustenido menor"),
                            (58, "BRIDGE", "Os pássaros voltam"), (65, "B", "Todos juntos"), (75, "A", "Último tema"), (79, "OUTRO", "Eco final")]:
        a.secao(barra(k), tipo, rotulo)
    a.secao(0, "A", "Chegou a primavera")

    eco = F(5, 2)  # as frases começam no meio do compasso
    # terraços de f e p, como na edição da época; dentro deles, a frase respira
    a.dinamica((0, 86), (barra(3) - F(1, 2), 84), (barra(3) - F(1, 2), 62), (24, 62), (24, 86), (36 + F(3, 2), 86), (36 + F(3, 2), 62), (50, 60),
               (50, 66), (barra(20), 74), (barra(24), 76), (107, 68), (108, 86), (barra(30), 84), (barra(30), 54), (barra(35), 62), (barra(36), 58),
               (159, 64), (160, 86), (barra(43), 86), (barra(43), 74), (barra(44), 94), (barra(48), 88), (barra(52), 98), (218, 88), (220, 80),
               (barra(58), 78), (barra(58), 56), (barra(60), 66), (barra(64), 62), (barra(65), 72), (barra(69), 82), (barra(70), 74), (barra(74), 88),
               (barra(75), 86), (barra(78), 88), (312 + eco + 4, 88), (312 + eco + 4, 64), (barra(80), 66), (barra(81), 84), (a.fim, 84))
    for x, y in [(0, 12), (12, 24), (24, 28), (28, 32), (32, F(75, 2)), (F(75, 2), F(101, 2)), (108, 112), (112, 116), (116, 120), (160, 164), (164, 168),
                 (168, 174), (220, 224), (224, 228), (228, 234), (barra(65), barra(67)), (barra(67), barra(69)), (304, 308), (308, F(627, 2)), (F(627, 2), a.fim)]:
        a.frase(x, y, 6)
    for t in (24, 50, 108, 160, 220, 304):
        a.respira(t, 0.9, F(1))
    a.andamento(barra(43), 119)
    a.andamento(barra(55), 115)
    a.andamento(barra(58), 108)
    a.andamento(barra(62), 112)
    a.andamento(barra(65), 115)
    a.desliza(barra(81), barra(81) + 3, 72)
    a.andamento(a.fim - 2, 45)  # segura o último acorde
    return a
