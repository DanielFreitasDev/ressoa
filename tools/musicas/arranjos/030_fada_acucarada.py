"""Dança da Fada Açucarada: celesta sobre cordas em pizzicato, com o clarone respondendo no grave. Peça inteira.

O app não tem clarone; quem desce as escadinhas é o fagote. A celesta fica sozinha na cadência, como no balé.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, corta, menos, move, superior, toca
from levadas import TRIANGULO


def c(k: int, tempo=0) -> F:
    return F(2 * (k - 1)) + F(tempo)


def monta() -> Arranjo:
    f = Fonte("030-fada-acucarada")
    a = Arranjo(30, "fada-acucarada", "Dança da Fada Açucarada", "Dance of the Sugar Plum Fairy", "classicos", tom=(4, True), formula=(2, 4),
                bpm=78, fonte=f, compositor=("Piotr Ilitch Tchaikovsky", "Pyotr Ilyich Tchaikovsky"), ano="1892",
                curiosidade="Tchaikovsky conheceu a celesta em Paris, em 1891, e quis guardar segredo para ser o primeiro a usá-la na "
                            "Rússia.",
                curiosidade_en="Tchaikovsky discovered the celesta in Paris in 1891 and tried to keep it secret, so he could be the "
                               "first to use it in Russia.")
    a.fim = c(55)  # um compasso a mais para o acorde final soar
    a.faixa("MELODY", "celesta", "Celesta", reverb=0.35)
    acorde = a.faixa("HARMONY", "celesta", "Celesta, notas de dentro", nivel=1, reverb=0.35)
    clarone = a.faixa("COUNTER", "bassoon", "Fagote no lugar do clarone", nivel=6, pan=0.3, reverb=0.3)
    flauta = a.faixa("COUNTER", "flute", "Flautas", nivel=-3, pan=-0.3, reverb=0.35)
    clarinetes = a.faixa("HARMONY", "clarinet", "Clarinetes", nivel=4, pan=0.2, reverb=0.3)
    pizz = a.faixa("HARMONY", "pizzicato", "Violinos e violas em pizzicato", nivel=6, pan=-0.2, reverb=0.25)
    baixo = a.faixa("BASS", "pizzicato", "Violoncelos em pizzicato", nivel=2, pan=0.1, reverb=0.25)
    brilho = a.faixa("DRUMS", "kit-orchestra", "Triângulo", nivel=-12, reverb=0.4)

    # a parte do meio está grave demais para a celesta: sobe uma oitava. Na cadência, as duas mãos fazem uma linha só
    a.melodia(c(5), c(20, F(3, 2)), c(5))
    a.melodia(c(20, F(3, 2)), c(32, F(3, 2)), c(20, F(3, 2)), transpoe=12)
    a.melodia(c(32, F(3, 2)), c(37, F(3, 2)), c(32, F(3, 2)), partes_=[0, 1], qual="todas")
    a.melodia(c(38), c(54), c(38))
    a.fermata(F(2))

    direita, esquerda = f.le(F(0), c(54), 0), f.le(F(0), c(54), 1)
    dentro = menos(direita, superior(direita))
    acorde.poe(corta(dentro, c(5), c(21)) + corta(dentro, c(38), c(54)))
    acorde.poe(corta(dentro, c(21), c(32, F(3, 2))), transpoe=12)
    acorde.poe([Som(c(53, F(3, 2)), F(2), n) for n in (79, 83)])

    # as escadinhas do clarone, em fusas, com a nota em que elas chegam
    escadas = [k for k in (8, 12, 16, 17, 18, 37, 41, 45, 49, 50, 51)]
    ligeiras = [s for s in esquerda if s.duracao == F(1, 8)]
    for k in (*escadas, 19, 52):
        chegada = [Som(c(k + 1), F(1, 2), min(s.altura for s in esquerda if s.inicio == c(k + 1)))]
        clarone.poe(corta(ligeiras, c(k), c(k + 1)) + chegada, transpoe=-12 if k >= 45 else 0)

    # pizzicato: a nota do tempo é dos violoncelos, o contratempo é dos violinos e violas
    resto = menos(esquerda, ligeiras + corta(esquerda, c(32, F(3, 2)), c(37, F(3, 2))))
    graves = [s for s in resto if s.inicio % 1 == 0 and s.altura == min(x.altura for x in resto if x.inicio == s.inicio)
              and not (s.altura >= 64 and s.inicio < c(46)) or s.inicio >= c(21) and s.altura < 48 and s.inicio < c(31)]
    for s in graves:
        oitava = 0 if s.inicio < c(42) else -12 if s.inicio < c(50) else -24
        while s.altura + oitava > 57:
            oitava -= 12
        baixo.poe([s], transpoe=oitava if s.altura + oitava >= 36 else 12)
    baixo.poe([Som(c(53, F(3, 2)), F(2), 40)])
    pizz.poe([s for s in corta(direita, F(0), c(5))])
    pizz.poe([s for s in menos(resto, graves) if s.altura >= 36])  # o Si mais grave do piano não existe no pizzicato
    pizz.poe([s for s in corta(direita, c(20, F(3, 2)), c(21))])

    # meio: clarinetes tocam os acordes e o murmúrio em tercinas no registro escrito
    clarinetes.poe(toca(corta(direita, c(21), c(32, F(3, 2))), 0.9))
    # volta do tema: as flautas dobram a celesta uma oitava abaixo e os clarinetes seguram a harmonia
    flauta.poe(toca(corta(superior(direita), c(38), c(50)), 0.7), transpoe=-12)
    flauta.poe(toca(corta(superior(direita), c(50), c(53)), 0.7), transpoe=-12)
    for k in range(38, 53):
        for meio in (F(1, 2), F(3, 2)):
            clarinetes.poe([Som(s.inicio, F(1, 2), s.altura) for s in resto if s.inicio == c(k, meio) and 50 <= s.altura <= 79], forca=-6)

    brilho.poe([Som(c(k), F(1), TRIANGULO, 0) for k in (13, 38, 46)] + [Som(c(53, F(3, 2)), F(2), TRIANGULO, 0)])

    a.acordes(acordes_das_notas(direita + esquerda, F(0), c(54), F(1)))
    for k, tipo, rotulo in [(1, "INTRO", "Passos em pizzicato"), (5, "A", "A celesta entra"), (13, "A", "De novo, mais perto"), (21, "B", "Segredos no grave"),
                            (33, "BREAK", "Cadência"), (38, "A", "O tema uma oitava acima"), (50, "OUTRO", "Ela some")]:
        a.secao(c(k), tipo, rotulo)
    a.dinamica((0, 54), (c(5), 66), (c(13), 66), (c(13), 72), (c(17), 74), (c(20), 62), (c(21), 60), (c(25), 66), (c(29), 64), (c(32, 1), 94),
               (c(33), 70), (c(34), 64), (c(36), 82), (c(37, 1), 92), (c(38), 84), (c(42), 88), (c(46), 92), (c(49), 84), (c(50), 74), (c(52), 58),
               (c(53), 62), (c(53, F(3, 2)), 74), (a.fim, 70))
    for k in (5, 9, 13, 17, 21, 25, 38, 42, 46, 50):
        a.frase(c(k), c(min(k + 4, 54)), 6)
    for t, fator in [(c(21), 0.85), (c(33), 0.85), (c(38), 0.7), (c(50), 0.92)]:
        a.respira(t, fator)
    a.andamento(c(33), 72)
    a.desliza(c(34), c(37), 84)
    a.andamento(c(38), 80)
    a.desliza(c(51), c(53, 1), 60)
    return a
