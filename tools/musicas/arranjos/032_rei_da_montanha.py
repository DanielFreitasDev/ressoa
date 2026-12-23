"""Na Gruta do Rei da Montanha, para orquestra. Peça inteira: começa na ponta dos pés, acelera e explode.

A fonte é uma redução para piano. O tema fica no pizzicato do começo ao fim e a orquestra entra por camadas.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, ataques, corta, menos, move, separa_baixo, toca
from levadas import BUMBO, CAIXA, PRATO


def c(k: int) -> F:
    return F(4 * k)


def monta() -> Arranjo:
    f = Fonte("032-rei-da-montanha")
    a = Arranjo(32, "rei-da-montanha", "Na Gruta do Rei da Montanha", "In the Hall of the Mountain King", "classicos", tom=(11, True),
                formula=(4, 4), bpm=126, fonte=f, compositor="Edvard Grieg", ano="1875",
                curiosidade="Grieg dizia que não aguentava ouvir esta música, de tão exagerada. Esperava que o público percebesse a "
                            "ironia.",
                curiosidade_en="Grieg said he could not bear to hear this piece, it was so over the top. He hoped people would notice "
                               "the irony.")
    a.fim = c(88)
    mel = a.faixa("MELODY", "pizzicato", "Tema em pizzicato", reverb=0.25)
    fagote = a.faixa("COUNTER", "bassoon", "Fagotes", nivel=1, pan=0.25, reverb=0.3)
    cordas = a.faixa("COUNTER", "string-ensemble", "Cordas com arco", nivel=6, pan=-0.2, reverb=0.3)
    violinos = a.faixa("COUNTER", "violin", "Violinos, oitava acima", nivel=2, pan=-0.35, reverb=0.3)
    trompas = a.faixa("HARMONY", "horn", "Trompas", nivel=2, pan=0.3, reverb=0.35)
    celos = a.faixa("HARMONY", "cello", "Violoncelos", nivel=4, pan=0.15, reverb=0.25)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixos", reverb=0.2)
    percussao = a.faixa("DRUMS", "kit-orchestra", "Bumbo, caixa e pratos", nivel=2, reverb=0.35)

    # melodia: uma oitava acima no começo (o Si grave da redução não existe no pizzicato) e abaixo no tutti
    a.melodia(c(1), c(25), c(1), transpoe=12)
    a.melodia(c(25), c(49), c(25))
    a.melodia(c(49), a.fim, c(49), transpoe=-12, qual="todas")
    igual = "a redução troca uma nota do tema, que aparece certa nos compassos iguais e na segunda fonte"
    a.corrige(c(42) + 2, 64, igual)
    a.corrige(c(44) + 1, 62, igual)
    a.corrige(c(59) + F(1, 2), 80, igual)
    a.corrige(c(63) + F(1, 2), 80, igual)
    a.corrige(c(67) + F(5, 2), 74, igual)
    junto = "a apojatura foi escrita em cima do tempo e atrasou o acorde; ele volta para junto da mão esquerda"
    meia = F(1, 6)
    a.corrige(c(84) + F(15, 8), 82, junto, duracao=F(1, 8))
    a.corrige(c(84) + F(17, 8), 83, junto, inicio=c(84) + 2)
    a.corrige(c(84) + 3, 82, junto, inicio=c(84) + 3 - meia)
    a.corrige(c(84) + 3 + meia, 83, junto, inicio=c(84) + 3)
    a.corrige(c(87) + 1, 82, junto, inicio=c(87) + 1 - meia)
    a.corrige(c(87) + 1 + meia, 83, junto, inicio=c(87) + 1)
    tema = mel.sons

    # dobras do tema: fagotes respondem às cordas, depois o arco e a oitava aguda
    for x, y, oitava in [(5, 9, 0), (13, 17, -12), (21, 25, 0), (25, 29, 0), (29, 33, -12), (33, 37, -12), (37, 41, -12), (45, 49, -12), (49, 57, -12), (57, 65, -24), (65, 73, -12)]:
        fagote.poe(corta(tema, c(x), c(y)), transpoe=oitava if oitava or x >= 25 else -12)
    cordas.poe(corta(tema, c(33), c(41)), forca=-10)
    cordas.poe(corta(tema, c(41), a.fim))
    violinos.poe(corta(tema, c(49), c(57)), transpoe=12)
    violinos.poe(corta(tema, c(57), c(65)), transpoe=12)
    violinos.poe(corta(tema, c(65), a.fim), transpoe=12)

    # acompanhamento da redução
    direita, esquerda = f.le(F(0), a.fim, 0), f.le(F(0), a.fim, 1)
    original = [Som(s.inicio, s.duracao, s.altura - 12) for s in corta(tema, c(1), c(25))] + corta(tema, c(25), c(49))
    resto = menos(corta(direita, F(0), c(49)), original)
    trompas.poe([s for s in resto if s.inicio < c(33)])
    trompas.poe([s for s in resto if s.inicio >= c(33) and (s.inicio, s.altura) not in ((c(42) + 2, 65), (c(44) + 1, 64))], transpoe=-12)
    alto = corta(direita, c(49), c(73))
    trompas.poe(menos(alto, ataques(alto, "agudo")), transpoe=-24)
    baixo.poe(corta(esquerda, F(0), c(25)), transpoe=12)
    marcha = [replace(s, altura=max(s.altura, 35)) for s in corta(esquerda, c(25), c(47) + 1)]  # um Si da redução é grave demais para a orquestra
    graves, meio = separa_baixo(marcha, F(2))
    baixo.poe(graves)
    celos.poe(meio)
    escada = corta(esquerda, c(47) + 1, c(73))
    baixo.poe(ataques(escada))
    celos.poe(ataques(escada, "agudo"))
    golpes = [s for s in corta(esquerda, c(73), a.fim) if s.altura >= 28]  # o Si mais grave da redução só existe no piano
    fundos = [s for s in golpes if s.altura < 48]
    baixo.poe(ataques(fundos))
    celos.poe(menos(golpes, ataques(fundos)))
    trompas.poe([s for s in golpes if s.altura >= 50 and s.inicio >= c(73)], forca=4)

    # percussão: quase nada até o meio, e o rufo empurra para o tutti
    for k in range(25, 41):
        percussao.poe([Som(c(k), F(1, 2), BUMBO, -4)])
    for k in range(41, 49):
        percussao.poe([Som(c(k) + j, F(1, 2), BUMBO, 0) for j in (0, 2)] + [Som(c(k) + j, F(1, 4), CAIXA, -12) for j in (1, 3)])
    percussao.poe([Som(c(48) + F(j, 4), F(1, 4), CAIXA, -14 + j) for j in range(4, 16) if j not in (4, 12)])
    for k in range(49, 73):
        percussao.poe([Som(c(k) + j, F(1, 2), BUMBO, 4) for j in (0, 2)] + [Som(c(k) + j, F(1, 4), CAIXA, -4) for j in (1, 3)])
        if k % 4 == 1:
            percussao.poe([Som(c(k), F(2), PRATO, 2)])
    acordes_finais = [s.inicio for s in tema if s.inicio >= c(73) and s.altura == 83 and s.duracao >= F(1, 3)]
    for t in acordes_finais:
        percussao.poe([Som(t, F(1, 2), BUMBO, 6)] + ([Som(t, F(1), PRATO, 0)] if t >= c(81) else []))
    percussao.poe([Som(c(85) + 2 + F(j, 4), F(1, 4), CAIXA, -20 + j) for j in range(0, 24)])

    a.acordes(acordes_das_notas(direita + esquerda, F(0), a.fim, F(2)))
    for k, tipo, rotulo in [(0, "INTRO", "Trompa ao longe"), (1, "A", "Na ponta dos pés"), (9, "B", "Uma quinta acima"), (17, "A", "De novo, mais perto"),
                            (25, "A", "As cordas entram"), (33, "B", "O passo aperta"), (41, "BUILD", "Correria"), (49, "DROP", "Todos os trolls"),
                            (57, "B", "Gritaria"), (65, "A", "Última volta"), (73, "OUTRO", "A gruta desaba")]:
        a.secao(c(k), tipo, rotulo)
    a.dinamica((0, 50), (c(1), 46), (c(9), 50), (c(17), 52), (c(25), 60), (c(33), 68), (c(41), 74), (c(48), 88), (c(49), 98), (c(65), 102), (c(73), 106),
               (c(75), 94), (c(77), 106), (c(79), 96), (c(81), 108), (c(84), 112), (c(85), 90), (a.fim, 116))
    for k in range(1, 73, 4):
        a.frase(c(k), c(k + 4), 5)
    a.desliza(c(9), c(25), 134)
    a.desliza(c(25), c(41), 148)
    a.desliza(c(41), c(49), 164)
    a.desliza(c(49), c(73), 188)
    a.excecao("andamento", "a peça termina acelerando, sem ritardando")
    return a
