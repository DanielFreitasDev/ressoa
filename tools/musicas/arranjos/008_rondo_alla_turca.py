"""Rondo alla Turca, para piano com pedal de janízaros. Movimento inteiro, com a repetição do tema.

Alguns pianos da época de Mozart tinham um pedal que batia bumbo, pratos e sininhos. Aqui ele entra nos refrões em Lá
maior, junto dos rufos que Mozart escreveu na mão esquerda para imitar o tambor.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, menos, monta_trechos, toca
from levadas import BUMBO, CAIXA, PRATO, TRIANGULO, TRIANGULO_MUDO

VOLTA = 16  # o tema, da anacruse ao fim da casa 1, toca duas vezes


def monta() -> Arranjo:
    f = Fonte("008-rondo-alla-turca")
    a = Arranjo(8, "rondo-alla-turca", "Rondo alla Turca", "Rondo alla Turca", "classicos", tom=(9, True), formula=(1, 4), bpm=126, fonte=f,
                compositor="Wolfgang Amadeus Mozart", ano="c. 1783",
                curiosidade="O apelido vem do refrão, que imita as bandas militares turcas dos janízaros.",
                curiosidade_en="The nickname comes from the refrain, which imitates the Turkish military bands of the Janissaries.")
    trechos = [(0, VOLTA, 0), (0, f.fim, VOLTA)]
    c = lambda compasso, t=0: VOLTA + f.compasso(compasso) + F(t)  # compasso da obra, já no tempo da música
    a.fim = VOLTA + f.fim
    a.formula(F(1), 2, 4)
    a.formula(c(96), 1, 4)  # a coda começa na metade do compasso, e as barras andam uma semínima
    a.formula(c(97), 2, 4)

    piano = dict(reverb=0.18)
    mel = a.faixa("MELODY", "piano", "Mão direita", **piano)
    oitavas = a.faixa("COUNTER", "piano", "Oitavas e segunda voz", nivel=3, **piano)
    acordes = a.faixa("HARMONY", "piano", "Mão esquerda, acordes", nivel=1, **piano)
    rufos = a.faixa("ARPEGGIO", "piano", "Rufos da mão esquerda", nivel=6, **piano)
    grave = a.faixa("BASS", "piano", "Mão esquerda, baixo", nivel=-1, **piano)
    turco = a.faixa("DRUMS", "kit-orchestra", "Pedal de janízaros", nivel=-8, reverb=0.25)

    for de, ate, em in trechos:
        a.melodia(de, ate, em)
    direita, esquerda = monta_trechos(f, trechos, 0), monta_trechos(f, trechos, 1)
    oitavas.poe(menos(direita, mel.sons))

    por_ataque: dict[F, list[Som]] = {}
    for s in esquerda:
        por_ataque.setdefault(s.inicio, []).append(s)
    baixo = []
    for t, juntas in por_ataque.items():
        nota = min(juntas, key=lambda s: s.altura)
        no_tempo = t % 1 == 0
        if (len(juntas) == 1 and (nota.duracao >= F(1, 2) or no_tempo)) or (len(juntas) > 1 and no_tempo and nota.altura <= 52):
            baixo.append(nota)
    grave.poe(toca(baixo, 0.8))
    acordes.poe(toca(menos(esquerda, baixo), 0.65))

    # rufos: as três notinhas que sobem até o baixo, escritas como apojatura na mão esquerda
    ataques: dict[F, list[int]] = {}
    for compasso in f.placar.parts[1].getElementsByClass("Measure"):
        for el in compasso.recurse().notes:
            if el.duration.isGrace:
                t = F(compasso.offset + el.getOffsetInHierarchy(compasso)).limit_denominator(48)
                ataques.setdefault(t + VOLTA, []).append(el.pitch.midi)
    for t, alturas in ataques.items():
        for k, altura in enumerate(alturas):
            rufos.poe([Som(t - F(len(alturas) - k, 12), F(1, 12), altura, 2 * k)])

    # apojaturas e trinado da mão direita
    for em in (0, VOLTA):
        for compasso in (5, 6, 7):
            a.apojatura(em + f.compasso(compasso), [79, 81])
    for compasso in (69, 70, 71):
        a.apojatura(c(compasso), [79, 81])
    for compasso, altura, vezes in ((102, 86, 4), (108, 86, 1), (109, 85, 4), (115, 86, 4), (121, 86, 1), (122, 85, 4)):
        for k in range(vezes):
            a.apojatura(c(compasso, F(k, 2)), [altura])
    for t in (c(110, 1), c(111), c(112)):
        a.apojatura(t, [76, 81], F(1, 12))
    for compasso in (23, 87):
        a.trinado(c(compasso, 1), 1)

    # o pedal turco: no primeiro refrão só bumbo e triângulo, depois os pratos, e na coda também a caixa
    def bate(de: F, ate: F, pratos: bool, caixa: bool, forca: int = 0) -> None:
        t = F(de)
        while t < ate:
            turco.poe([Som(t, F(1, 2), BUMBO, 6 + forca)])
            turco.poe([Som(t + F(k, 2), F(1, 4), TRIANGULO if pratos and k == 3 else TRIANGULO_MUDO, forca - (0 if k == 2 else 5)) for k in (1, 2, 3) if t + F(k, 2) < ate])
            if pratos:
                turco.poe([Som(t, F(1), PRATO, forca - 6)])
            if caixa:
                turco.poe([Som(t + F(k, 4), F(1, 4), CAIXA, forca - (6 if k == 4 else 14)) for k in (2, 4, 6, 7) if t + F(k, 4) < ate])
            t += 2
    bate(c(25), c(32) + 1, False, False, -4)
    bate(c(57), c(64) + 1, True, False)
    bate(c(89), c(96) + 1, True, False)
    bate(c(97), c(110), True, True)
    bate(c(117), c(126), True, True, 3)
    for t in (c(126), c(126, 1), c(127), c(127, 1), c(128)):
        turco.poe([Som(t, F(1), BUMBO, 8), Som(t, F(1), PRATO, 0)])

    a.acordes(acordes_das_notas(direita + esquerda, F(1), c(96, 1), F(1)))
    a.acordes(acordes_das_notas(direita + esquerda, c(97), a.fim, F(2)))

    a.secao(0, "A", "Tema")
    a.secao(F(1) + VOLTA, "A", "Tema, de novo")
    a.secao(c(9), "B", "Resposta")
    a.secao(c(25), "C", "Refrão turco")
    a.secao(c(33), "B", "A mão que corre")
    a.secao(c(57), "C", "Refrão com pratos")
    a.secao(c(65), "A", "Volta do tema")
    a.secao(c(89), "C", "Refrão em oitavas quebradas")
    a.secao(c(97), "DROP", "Coda")
    a.secao(c(117), "OUTRO", "Chegada")
    for compasso, tonica, menor in ((25, 9, False), (33, 6, True), (57, 9, False), (65, 9, True), (89, 9, False)):
        a.tom(c(compasso), tonica, menor)
    a.excecao("tom", "o episódio está em Fá sustenido menor e passa por Dó sustenido menor (c. 38-40), que o detector prefere",
              em=int(c(33) * 480))

    a.dinamica((0, 62), (4, 66), (8, 74), (16, 70), (16, 56), (20, 60), (24, 70), (32, 64), (32, 66), (c(16), 72), (c(16, 1), 58), (c(20), 74), (c(24), 62),
               (c(24, 1), 86), (c(32), 90), (c(32, 1), 60), (c(36), 68), (c(40), 60), (c(40, 1), 64), (c(44), 76), (c(48), 62), (c(52), 70), (c(54), 78), (c(56), 62),
               (c(56, 1), 90), (c(64), 94), (c(64, 1), 58), (c(68), 72), (c(72), 62), (c(72, 1), 66), (c(80), 70), (c(80, 1), 56), (c(84), 74), (c(88), 60),
               (c(88, 1), 90), (c(97), 94), (c(107), 98), (c(110), 92), (c(110, 1), 62), (c(114), 66), (c(116), 84), (c(117), 98), (c(123), 102), (a.fim, 108))
    for de in (F(0), F(VOLTA), c(8, 1), c(16, 1), c(32, 1), c(40, 1), c(48, 1), c(64, 1), c(72, 1), c(80, 1)):
        a.frase(de, de + 8, 5)
        a.frase(de + 8, de + 16, 5)
    for de in (c(24, 1), c(56, 1), c(88, 1)):
        a.frase(de, de + 16, 4)
    for t in (c(8, 1), c(24, 1), c(56, 1), c(64, 1), c(88, 1)):
        a.respira(t, 0.92)
    a.andamento(c(25), 128)
    a.andamento(c(65), 126)
    a.andamento(c(89), 130)
    a.andamento(c(117), 132)
    a.desliza(c(126), a.fim - 1, 92)
    a.acorde_final(2)
    return a
