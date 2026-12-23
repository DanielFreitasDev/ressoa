"""Amazing Grace, em jeito de gospel: saxofone sozinho, depois órgão, coro, piano, cordas e bateria.

As quatro vozes são as da harmonização de Excell, na fonte. Três voltas: o sax só, o hino a quatro vozes e, um tom acima,
todos juntos. A última frase volta baixinho e termina em amém (quarto grau e tônica).
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, cifra, corta, move
from levadas import BUMBO, CAIXA, PRATO, acordes, dedilhado, sem_choques

BARRA = F(3)
VOLTA = F(48)  # a anacruse e 15 compassos e dois tempos: a volta seguinte entra no último tempo
CONDUCAO, CHIMBAL_PE = 51, 44
# linha das cordas por cima da última volta, em Sol; o arranjo a toca um tom acima
CORDAS = ("-:1 83:3  86:2 84:1  83:2 84:1  83:3  79:2 81:1  83:2 84:1  86:3  86:2 83:1  86:1 84:1 83:1  91:3  88:3/2 86:1/2 84:1  "
          "83:3  79:1 83:1 86:1  86:2 84:1  83:3  83:2")


def frase(texto: str, em: F, forca: int = 0) -> list[Som]:
    """"60:1 -:1/2 62:1/2" vira notas em sequência (altura MIDI : duração); o traço é pausa."""
    sons, t = [], F(em)
    for peca in texto.split():
        altura, dura = peca.split(":")
        if altura != "-":
            sons.append(Som(t, F(dura), int(altura), forca))
        t += F(dura)
    return sons


def reataca(a: Arranjo, t: F, dura: F, altura: int) -> None:
    """Na volta cheia o sax toca de novo a nota longa de "like me" na barra, em vez de segurá-la por cinco tempos."""
    next(x for x in a.faixas if x.papel == "MELODY").poe([Som(t, dura, altura, 4)])
    a.excecao("melodia", "a nota longa ligada do c. 7 ao 8 é tocada de novo na barra; a segunda fonte só escreve a parte do c. 8",
              de=int(t * 480), ate=int(t * 480) + 1)


def monta() -> Arranjo:
    f = Fonte("095-amazing-grace")
    a = Arranjo(95, "amazing-grace", "Amazing Grace", "Amazing Grace", "mundo", tom=(7, False), formula=(1, 4), bpm=68, fonte=f,
                ano="1829", pais=("Estados Unidos", "United States"),
                curiosidade="John Newton, autor da letra, trabalhou no tráfico de escravizados antes de virar pastor e abolicionista.",
                curiosidade_en="John Newton, who wrote the words, worked in the slave trade before he became a clergyman and an "
                               "abolitionist.")
    a.formula(F(1), 3, 4)
    um, dois, tres, coda = F(0), VOLTA, 2 * VOLTA, 3 * VOLTA  # o tempo da anacruse de cada volta
    ultimo = coda + 7  # a última sílaba, na barra
    a.fim = ultimo + 2 * BARRA
    a.faixa("MELODY", "saxophone", "Saxofone", reverb=0.42)
    cordas = a.faixa("COUNTER", "string-ensemble", "Cordas", nivel=1, pan=-0.2, reverb=0.4)
    coro = a.faixa("PAD", "synth-choir", "Coro", nivel=5, reverb=0.45)
    orgao = a.faixa("PAD", "organ", "Órgão", nivel=1, pan=0.2, reverb=0.35)
    piano = a.faixa("ARPEGGIO", "piano", "Piano", nivel=2, pan=-0.1, reverb=0.25)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=0, reverb=0.2)
    bateria = a.faixa("DRUMS", "kit-acoustic", "Bateria com vassourinhas", nivel=-8, reverb=0.25)

    canto = a.melodia(0, VOLTA, um) + a.melodia(0, VOLTA, dois) + a.melodia(0, VOLTA, tres, transpoe=2)
    canto += a.melodia(36, VOLTA, coda, transpoe=2)
    a.fermata(F(11, 2))
    reataca(a, tres + 22, F(2), 76)
    soprano, contralto, tenor, grave = (f.le(F(0), VOLTA, p) for p in range(4))

    cifras = f.cifras(F(0), VOLTA)
    acima = [(t, c.transpoe(2)) for t, c in cifras]
    harmonia = a.acordes(cifras, um)
    harmonia += a.acordes([x for x in cifras if x[0] < 46] + [(F(46), cifra("Em7"))], dois)
    harmonia += a.acordes([(F(0), cifra("E7"))] + [x for x in acima if x[0] > 0], tres)  # a dominante do novo tom, na anacruse
    harmonia += a.acordes([(t - 36, c) for t, c in acima if t >= 36], coda)
    harmonia += a.acordes([(ultimo + 1, cifra("D/A")), (ultimo + BARRA, cifra("A"))])
    harmonia.sort(key=lambda x: x[0])

    # primeira volta: "I once was lost" já tem o órgão por baixo
    achado = F(24)
    orgao.poe(corta(contralto + tenor, achado, VOLTA))
    baixo.poe(corta(grave, achado, VOLTA), forca=-6)

    # segunda volta: o hino a quatro vozes, com o piano dedilhado
    coro.poe(corta(contralto + tenor, F(0), F(46)), dois)
    baixo.poe(corta(grave, F(0), F(46)), dois)
    onda = [(F(k, 2), F(3) - F(k, 2), i, 2 if k == 0 else -3) for k, i in enumerate((0, 1, 2, 3, 2, 1))]
    piano.poe(sem_choques(dedilhado("valsa", harmonia, dois + 1, tres, (50, 69), canto, onda, BARRA), canto))
    # o acorde que leva para Lá maior: Mi menor e, com a anacruse, Mi com sétima
    coro.poe([Som(dois + 46, F(2), n) for n in (52, 59, 62)] + [Som(tres, F(1), n, 3) for n in (52, 56, 62)])
    baixo.poe([Som(dois + 46, F(2), 40, 2), Som(tres, F(1), 40, 4)])
    orgao.poe([Som(dois + 46, F(2), n) for n in (55, 59, 62)] + [Som(tres, F(1), n, 3) for n in (56, 59, 62)])

    # terceira volta, um tom acima, com todos
    corpo = corta(soprano + contralto + tenor, F(1), VOLTA)
    coro.poe(corpo, tres, transpoe=2)
    orgao.poe(corta(contralto + tenor, F(1), VOLTA), tres, transpoe=2)
    baixo.poe(corta(grave, F(1), VOLTA), tres, transpoe=-10, forca=2)
    cordas.poe(sem_choques(frase(CORDAS, tres, 0), move(canto, F(0), -2)), transpoe=2)
    levada = [(F(0), F(1), 4), (F(1), F(1, 2), -4), (F(3, 2), F(1, 2), -6), (F(2), F(1), 0)]
    piano.poe(acordes("valsa", harmonia, tres + 1, coda + 1, (54, 71), canto, 4, levada))
    # oitavas graves do piano na entrada de cada linha, na nota do baixo escrito: Lá e, na última, Fá# (que dura dois tempos)
    for k, (nota, dura) in enumerate(((33, BARRA), (33, BARRA), (33, BARRA), (30, F(2)))):
        piano.poe([Som(tres + 1 + 12 * k, dura, n, 4) for n in (nota, nota + 12)])
    condu = [(F(k, 2), CONDUCAO, 0 if k % 2 == 0 else -10) for k in range(6)]
    pecas = [(F(0), BUMBO, 4), (F(3, 2), BUMBO, -8), (F(1), CHIMBAL_PE, -4), (F(2), CAIXA, 0), (F(2), CHIMBAL_PE, -6), *condu]
    for k in range(16):
        bateria.poe([Som(tres + 1 + k * BARRA + q, F(1, 4), p, x) for q, p, x in pecas if k < 15 or q < 1])
        if k % 4 == 3 and k < 15:
            bateria.poe([Som(tres + 1 + k * BARRA + F(5, 2) + F(i, 4), F(1, 4), CAIXA, -4 + 4 * i) for i in range(2)])
    for t, x in ((tres + 1, 4), (tres + 25, 8)):
        bateria.poe([Som(t, F(2), PRATO, x)])
    bateria.poe([Som(tres + F(k, 4), F(1, 4), CAIXA, -14 + 4 * k) for k in range(4)])

    # a última frase, de novo só com coro e órgão, e o amém
    coro.poe(move(corta(contralto + tenor, F(36), F(43)), F(-36)), coda, transpoe=2)
    baixo.poe(move(corta(grave, F(36), F(43)), F(-36)), coda, transpoe=-10, forca=-4)
    amem = [(ultimo, F(1), (57, 61, 64)), (ultimo + 1, F(2), (57, 62, 66)), (ultimo + BARRA, BARRA, (57, 61, 64))]
    for t, dura, notas in amem:
        coro.poe([Som(t, dura, n) for n in notas])
        orgao.poe([Som(t, dura, n, -2) for n in (45, *notas)])
        baixo.poe([Som(t, dura, 33, -4)])
    for k, n in enumerate((45, 52, 57, 61, 64, 69, 73)):
        piano.poe([Som(ultimo + BARRA + F(k, 4), BARRA - F(k, 4), n, -k)])

    a.secao(0, "A", "Saxofone sozinho")
    a.secao(um + 25, "A", "Entra o órgão")
    a.secao(dois + 1, "B", "O coro canta a quatro vozes")
    a.secao(tres + 1, "C", "Um tom acima, com todos")
    a.secao(coda + 1, "OUTRO", "Última frase e amém")
    a.tom(tres, 9, False)
    a.dinamica((0, 58), (19, 68), (24, 60), (31, 70), (47, 58), (dois, 64), (dois + 19, 74), (dois + 24, 68), (dois + 31, 80), (dois + 43, 74),
               (tres, 86), (tres + 7, 90), (tres + 24, 94), (tres + 31, 102), (tres + 40, 96), (tres + 46, 82), (coda, 64), (ultimo, 56), (a.fim, 42))
    for t in (um, dois, tres):
        for x, y in ((0, 12), (12, 24), (24, 36), (36, 48)):
            a.frase(t + x, t + y, 9)
        for x in (12, 24, 36):
            a.respira(t + x, 0.86 if t == um else 0.93, F(1))
    a.frase(coda, a.fim, 6)
    a.desliza(um + 24, um + 30, 72)
    a.andamento(dois, 78)
    a.respira(tres + 1, 0.8, F(2))
    a.andamento(tres + 1, 82)
    a.respira(coda, 0.8, F(2))
    a.andamento(coda, 68)
    a.desliza(coda + 4, ultimo + BARRA, 52)
    return a
