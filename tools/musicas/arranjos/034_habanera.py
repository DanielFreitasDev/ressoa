"""Habanera, para saxofone, violão, violoncelos, coro e percussão. As duas estrofes e o final da ária.

O canto vai para o saxofone, instrumento que Bizet usou na orquestra. A segunda estrofe repete as notas da primeira, como na
partitura; o fecho dela (p. 142 da mesma edição) não está na transcrição e entra aqui como exceção declarada.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, ataques, menos, progressao, toca
from levadas import BUMBO, PANDEIRO, TRIANGULO, acordes, camada, sem_choques

CLAVE = 75
BARRA = F(2)


def c(k: int) -> F:
    """Começo do compasso k da partitura."""
    return F(2 * (k - 1))


def monta() -> Arranjo:
    f = Fonte("034-habanera")
    a = Arranjo(34, "habanera", "Habanera (Carmen)", "Habanera (Carmen)", "classicos", tom=(2, True), formula=(2, 4), bpm=72, fonte=f,
                compositor="Georges Bizet", ano="1875",
                curiosidade="Bizet adaptou a melodia da canção El arreglito, do compositor espanhol Sebastián Iradier, achando que era "
                            "folclórica.",
                curiosidade_en="Bizet adapted the tune from El arreglito, a song by the Spanish composer Sebastián Iradier, thinking it "
                               "was a folk song.")
    volta = c(48) - c(4)  # a segunda estrofe entra depois de dois compassos só de acompanhamento
    refrao, estrofe2, refrao2 = c(28), c(4) + volta, c(28) + volta
    cadencia = c(43) + volta
    a.fim = cadencia + 3 * BARRA
    canto = a.faixa("MELODY", "saxophone", "Saxofone", reverb=0.25)
    flauta = a.faixa("COUNTER", "flute", "Flautas", pan=0.25, reverb=0.3)
    cordas = a.faixa("COUNTER", "string-ensemble", "Violinos", nivel=-3, pan=-0.3, reverb=0.3)
    violao = a.faixa("HARMONY", "guitar", "Violão", nivel=5, pan=0.3, reverb=0.2)
    coro = a.faixa("PAD", "synth-choir", "Coro", nivel=2, reverb=0.4)
    baixo = a.faixa("BASS", "cello", "Violoncelos", nivel=1, pan=-0.1, reverb=0.2)
    fundo = a.faixa("SUB", "double-bass", "Contrabaixo", nivel=-4, reverb=0.2)
    percussao = a.faixa("DRUMS", "kit-orchestra", "Pandeirola, clave e bumbo", nivel=-4, reverb=0.25)

    # o canto e os enfeites escritos
    estrofe = a.melodia(c(4), c(46), c(4))
    segunda = a.melodia(c(4), c(43), estrofe2)
    for t in (c(40), c(40) + volta):
        a.apojatura(t, [73])
    a.apojatura(c(43) + F(4, 3), [69, 67], F(1, 12))
    fecho = [Som(cadencia + F(k, 4), F(1, 4), n) for k, n in enumerate((73, 71, 68, 69))] + [Som(cadencia + 1, F(1, 2), 78)]
    fecho += [Som(cadencia + F(3, 2) + F(k, 6), F(1, 6), n) for k, n in enumerate((76, 78, 76))] + [Som(cadencia + 2, F(3, 2), 74)]
    canto.poe(fecho)
    a.excecao("melodia", "o fecho da segunda estrofe foi lido da p. 142 da mesma edição; a transcrição da fonte para no c. 45",
              de=int(cadencia * 480), ate=int((cadencia + 3) * 480))
    a.fermata(F(4))

    # o baixo de habanera, do começo ao fim
    esquerda = f.le(F(0), c(46), 2)
    baixo.poe(esquerda)
    for k in (46, 47):
        baixo.poe(f.le(c(45), c(46), 2), c(k))
    baixo.poe(f.le(c(4), c(43), 2), estrofe2)
    baixo.poe([Som(cadencia, F(3, 2), 38), Som(cadencia, F(3, 2), 45), Som(cadencia + 2, F(1, 2), 50), Som(cadencia + F(11, 4), F(1, 4), 45),
               Som(cadencia + 3, F(3), 38), Som(cadencia + 3, F(3), 50)])
    graves = [s for s in baixo.sons if s.altura == 38]
    fundo.poe([s for s in graves if c(20) <= s.inicio < refrao or c(44) <= s.inicio < c(46) or s.inicio >= c(20) + volta])

    menor = "Dm | Dm | Dm | Dm | Em7b5/D | Em7b5/D | Em7b5/D | A7/D"
    maior = "D | D | D | D | Em7/D | Em7/D | Em7/D | A7/D"
    refrao_ = "D | D | D | D | Em7/D | Em7/D | Em7/D | A7/D | D | D | D | D | Em7/D | Em7/D | Em7/D | A7/D"
    a.acordes(progressao("Dm | Dm | Dm", BARRA))
    harmonia = []
    for t in (c(4), estrofe2):
        harmonia += a.acordes(progressao(f"{menor} | {menor} | {maior} | {refrao_} | D", BARRA), t)

    # violão: os acordes escritos na primeira estrofe; no refrão, o ritmo da habanera
    direita = f.le(F(0), c(46), 1)
    dentro = lambda de, ate: [s for s in direita if de <= s.inicio < ate]
    violao.poe(menos(dentro(c(4), c(20)), ataques(dentro(c(4), c(20)), "agudo")))
    batida = [(F(0), F(1, 4), 2), (F(3, 4), F(1, 4), -6), (F(1), F(1, 4), 0), (F(3, 2), F(1, 4), -3)]
    melodia = estrofe + segunda
    violao.poe(acordes("ciranda", harmonia, refrao, c(43), (52, 66), melodia, ritmo=batida))
    violao.poe(acordes("ciranda", harmonia, c(44), c(48), (55, 69), None, ritmo=batida), forca=-4)
    violao.poe(acordes("ciranda", harmonia, estrofe2, cadencia, (52, 66), melodia, ritmo=batida))
    violao.poe([Som(cadencia, F(1, 2), n) for n in (52, 55, 61, 64)] + [Som(cadencia + 2, F(1, 2), n) for n in (54, 57, 62, 66)]
               + [Som(cadencia + 3, F(3), n) for n in (50, 57, 62, 66)], forca=4)

    # a orquestra canta o tema por cima de "L'amour!" e responde forte ao refrão
    respostas = [(c(20) + F(1, 2), c(28)), (c(36) + F(1, 2), c(37) + F(1, 2)), (c(40) + F(1, 2), c(41) + F(1, 2)), (c(44), c(46))]
    for passo in (F(0), volta):
        for de, ate in respostas:
            if de + passo >= cadencia:
                continue
            blocos = dentro(de, ate)
            cima = ataques(blocos, "agudo")
            flauta.poe(cima, passo)
            cordas.poe(toca([s for s in menos(blocos, cima)], 0.8), passo, forca=2)
            cordas.poe(toca(cima, 0.8), passo, transpoe=-12)
    flauta.poe([Som(cadencia + F(11, 4), F(1, 4), 81), Som(cadencia + 3, F(3), 86)], forca=6)
    cordas.poe([Som(cadencia, F(3, 2), n) for n in (64, 67)] + [Som(cadencia + 2, F(1, 2), n) for n in (62, 66, 69)]
               + [Som(cadencia + F(11, 4), F(1, 4), 69)] + [Som(cadencia + 3, F(3), n) for n in (62, 66, 69, 74)], forca=4)
    # na segunda estrofe a flauta dobra o canto uma oitava acima, só na segunda metade, e os violinos fazem o mesmo no último refrão
    flauta.poe([s for s in segunda if estrofe2 + 17 <= s.inicio < c(20) + volta], transpoe=12, forca=-4)
    cordas.poe([s for s in segunda if refrao2 + F(3, 4) <= s.inicio and not any(d + volta <= s.inicio < e + volta for d, e in respostas[1:3])], transpoe=12, forca=-3)

    # o coro responde na segunda estrofe, como em cena
    coro.poe(sem_choques(camada(harmonia, estrofe2, c(20) + volta, (50, 62)), segunda))
    coro.poe(sem_choques(camada(harmonia, c(20) + volta, cadencia, (50, 62)), segunda), forca=2)
    coro.poe([Som(cadencia + 2, F(4), n) for n in (57, 62, 66)], forca=4)

    desenho = [(F(0), 2), (F(3, 4), -8), (F(1), -2), (F(3, 2), -5)]
    def bate(de: F, ate: F, peca: int, forca: int = 0) -> None:
        t = de
        while t < ate:
            percussao.poe([Som(t + q, F(1, 4), peca, x + forca) for q, x in desenho])
            t += BARRA
    bate(c(20), c(28), PANDEIRO)
    bate(estrofe2 - 4, c(20) + volta, CLAVE, -4)
    bate(c(20) + volta, refrao2, PANDEIRO, 2)
    bate(refrao2, cadencia, CLAVE, -2)
    bate(refrao2, cadencia, PANDEIRO, -4)
    for de, ate in ((c(20), c(28)), (c(44), c(46)), (c(20) + volta, cadencia)):
        percussao.poe([Som(de + BARRA * k, F(1, 2), BUMBO, 0) for k in range(int((ate - de) / BARRA))])
    percussao.poe([Som(c(4) + 16 * k + 16, F(1), TRIANGULO, -6) for k in (0, 1)])
    percussao.poe([Som(cadencia + 2, F(1, 2), BUMBO, 4), Som(cadencia + 3, F(1), BUMBO, 10), Som(cadencia + 3, F(1), PANDEIRO, 8)])

    a.tom(c(20), 2, False)
    a.tom(estrofe2, 2, True)
    a.tom(c(20) + volta, 2, False)
    for t, tipo, rotulo in [(0, "INTRO", "O passo da habanera"), (c(4), "A", "O amor é um pássaro rebelde"), (c(20), "BUILD", "L'amour!"),
                            (refrao, "B", "Se eu te amo, cuidado"), (c(46), "BREAK", "Só o passo"), (estrofe2, "A", "Segunda estrofe, com o coro"),
                            (c(20) + volta, "BUILD", "L'amour! com todos"), (refrao2, "B", "Último aviso"), (cadencia, "OUTRO", "Prends garde à toi!")]:
        a.secao(t, tipo, rotulo)

    a.dinamica((0, 54), (c(4) + 1, 60), (c(12), 66), (c(19), 64), (c(20), 70), (c(26), 80), (c(28), 66), (c(28), 62), (c(35), 74), (c(36) + F(1, 2), 74),
               (c(36) + F(1, 2), 86), (c(37) + F(1, 2), 86), (c(37) + F(1, 2), 60), (c(40), 64), (c(40) + F(1, 2), 64), (c(40) + F(1, 2), 86),
               (c(41) + F(1, 2), 86), (c(41) + F(1, 2), 60), (c(43), 78), (c(44), 88), (c(46), 78), (c(46), 58), (estrofe2, 60))
    s = volta
    a.dinamica((estrofe2 + 1, 66), (c(12) + s, 74), (c(19) + s, 72), (c(20) + s, 80), (c(26) + s, 92), (c(28) + s, 80), (c(35) + s, 88),
               (c(36) + s, 96), (c(37) + s + F(1, 2), 96), (c(37) + s + F(1, 2), 76), (c(39) + s, 84), (c(40) + s + F(1, 2), 84), (c(40) + s + F(1, 2), 96),
               (c(41) + s + F(1, 2), 96), (c(41) + s + F(1, 2), 78), (cadencia, 92), (cadencia + 1, 100), (a.fim, 104))
    for passo in (F(0), volta):
        for x, y in [(7, 15), (15, 23), (23, 31), (31, 39), (41, 47), (47, 54), (F(219, 4), F(251, 4)), (F(251, 4), 72), (F(291, 4), 80), (F(323, 4), 86)]:
            a.frase(x + passo, y + passo, 7)
        for t in (15, 23, 31, 39):
            a.respira(t + passo, 0.94)
    # as duas fermatas da cadência
    a.andamento(c(43), 50)
    a.andamento(c(44), 72)
    a.desliza(c(28) + volta, c(41) + volta, 76)
    a.andamento(cadencia, 54)
    a.andamento(cadencia + 1, 34)
    a.andamento(cadencia + 2, 72)
    a.desliza(cadencia + 3, a.fim, 58)
    return a
