"""Mary Had a Little Lamb, para oboé, clarinete, harpa, cordas e sininho de escola. O oboé é Mary; o clarinete é o carneirinho.

A melodia vem da fonte, e o baixo segue o da segunda voz dela. Na primeira volta o carneiro só repete o fim das frases;
na segunda segue Mary meio compasso atrás, como diz a letra; na terceira, na escola, ele corre em volta dela.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, progressao, toca
from levadas import BLOCO, CAIXA, TRIANGULO, TRIANGULO_MUDO, acordes, baixo, camada, dedilhado, sem_choques

BARRA = F(4)
MEIA, QUARTO = F(1, 2), F(1, 4)
PANDEIROLA = 54


def frase(texto: str, em: F, forca: int = 0) -> list[Som]:
    """"60:1 -:1/2 62:1/2" vira notas em sequência (altura MIDI : duração); o traço é pausa."""
    sons, t = [], F(em)
    for peca in texto.split():
        altura, dura = peca.split(":")
        if altura != "-":
            sons.append(Som(t, F(dura), int(altura), forca))
        t += F(dura)
    return sons


def balido(em: F, altura: int, forca: int = 0) -> list[Som]:
    """"Mé-é-é": a mesma nota tremida, que vai sumindo."""
    return [Som(em + F(k, 6), F(1, 8), altura, forca - 2 * k) for k in range(6)]


# as quatro notas longas da melodia deixam espaço: o carneiro repete o que acabou de ouvir
ECO = ("-:4  -:5/2 64:1/2 64:1  -:5/2 62:1/2 62:1  -:5/2 64:1/2 67:1  "
       "-:4  -:4  -:4  -:3/2 60:1/2 64:1/2 67:1/2 72:1")
ATRAS = ("-:2 64:3/2 62:1/2  60:1 62:1 64:1 64:1  62:1 59:1 62:1 62:1  64:1 60:1 64:1 67:1  "
         "67:2 64:3/2 62:1/2  60:1 62:1 64:1 64:1  62:1 65:1 59:1 62:1  64:1 62:1 60:2")
CORRIDA = [60, 64, 67, 72, 71, 67, 64, 67, 69, 64, 60, 64, 69, 71, 72, 69, 65, 62, 65, 69, 67, 65, 62, 59, 60, 64, 67, 64, 67, 69, 71, 67,
           72, 67, 64, 67, 65, 64, 62, 59, 60, 64, 69, 64, 69, 71, 72, 71, 69, 65, 62, 65, 71, 67, 65, 62, 60, 64, 67, 64, 67, 64, 60, 55]


def monta() -> Arranjo:
    f = Fonte("083-mary-had-a-little-lamb")
    a = Arranjo(83, "mary-had-a-little-lamb", "Mary Had a Little Lamb", "Mary Had a Little Lamb", "mundo-infantil", tom=(0, False),
                formula=(4, 4), bpm=118, fonte=f, ano="1867", pais=("Estados Unidos", "United States"),
                curiosidade="Em 1877, Thomas Edison recitou estes versos para testar o fonógrafo, que tinha acabado de inventar.",
                curiosidade_en="In 1877, Thomas Edison recited these verses to test the phonograph, which he had just invented.")
    um, dois, tres = 2 * BARRA, 10 * BARRA, 18 * BARRA
    coda = tres + 8 * BARRA
    ultimo = coda + BARRA
    a.fim = coda + 2 * BARRA
    a.faixa("MELODY", "oboe", "Oboé, a Mary", reverb=0.25)
    carneiro = a.faixa("COUNTER", "clarinet", "Clarinete, o carneirinho", nivel=5, pan=0.3, reverb=0.22)
    sino = a.faixa("COUNTER", "glockenspiel", "Sininho da escola", nivel=-8, pan=-0.35, reverb=0.35)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa", nivel=3, pan=-0.2, reverb=0.28)
    pizz = a.faixa("HARMONY", "pizzicato", "Pizzicato", nivel=2, pan=0.15, reverb=0.2)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas", nivel=0, reverb=0.35)
    grave = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-3)
    toques = a.faixa("DRUMS", "kit-orchestra", "Triângulo, pandeirola, bloco e caixa", nivel=-6, reverb=0.2)

    canto = [s for t in (um, dois, tres) for s in a.melodia(0, f.fim, t, transpoe=12)]
    canto += a.melodia(f.compasso(7), f.fim, coda, transpoe=12)

    simples = "C | C | G7/B | C | C | C | G7/B | C"
    harmonia = a.acordes(progressao("C | G7", BARRA))
    harmonia += a.acordes(progressao(simples, BARRA), um)
    harmonia += a.acordes(progressao("C | C | G7/B | C | C | Am | Dm7 G7 | C", BARRA), dois)
    harmonia += a.acordes(progressao("C | Am | Dm7 G7 | C | C | Am | Dm7 G7 | C", BARRA), tres)
    harmonia += a.acordes(progressao("Dm7 G7 | C", BARRA), coda)

    onda = [(F(k, 2), F(4) - F(k, 2), i, 0 if k % 2 == 0 else -4) for k, i in enumerate([0, 1, 2, 3, 2, 1, 2, 1])]
    harpa.poe(dedilhado("hino", harmonia, F(0), dois, (48, 64), canto, onda))
    harpa.poe(sem_choques(dedilhado("hino", harmonia, dois, tres, (48, 64), canto, onda[:1] + onda[2:3] + onda[4:5] + onda[6:7]), canto))
    harpa.poe(dedilhado("hino", harmonia, coda, ultimo, (48, 64), canto, onda))
    grave.poe(baixo("hino", harmonia, um, dois, (36, 50), so_tonica=True), forca=-2)
    grave.poe(toca(baixo("hino", harmonia, dois, tres, (36, 50)), 0.6))
    # baixo que anda, um passo por tempo, só na última volta
    grave.poe(toca(frase("36:1 40:1 43:1 47:1  45:1 43:1 40:1 43:1  50:1 45:1 43:1 47:1  48:1 47:1 45:1 43:1  "
                         "36:1 40:1 43:1 47:1  45:1 43:1 40:1 45:1  38:1 41:1 43:1 47:1  48:1 43:1 40:1 43:1", tres), 0.8))
    grave.poe(frase("38:2 43:2 36:4", coda))
    salto = [(1, F(1, 3), 0), (2, F(1, 3), -4), (3, F(1, 3), -2)]
    pizz.poe(sem_choques(acordes("hino", harmonia, dois, tres, (55, 69), canto, ritmo=salto), canto))
    pizz.poe(sem_choques(acordes("hino", harmonia, tres, coda, (60, 72), canto, ritmo=[(F(k) + MEIA, F(1, 3), -k % 2) for k in range(4)]), canto))
    cordas.poe(sem_choques(camada(harmonia, dois + 4 * BARRA, ultimo, (52, 69)), canto) + [Som(ultimo, BARRA, n) for n in (52, 60, 67)])

    carneiro.poe(balido(BARRA + 2, 67))
    carneiro.poe(toca(frase(ECO, um), 0.7))
    carneiro.poe(toca(frase(ATRAS, dois), 0.85))
    carneiro.poe([Som(tres + F(k, 2), F(2, 5), n, 0 if k % 2 == 0 else -4) for k, n in enumerate(CORRIDA)])
    carneiro.poe(frase("65:1 62:1 59:1 62:1 64:1", coda) + balido(ultimo + 2, 64, -4))

    sino.poe([Som(q, F(2), n, 4) for q, n in ((F(0), 91), (F(1), 88), (F(2), 91), (F(4), 86))])
    sino.poe([Som(dois + 4 * BARRA + k * BARRA, F(2), n, 0) for k, n in enumerate((91, 88, 86, 84))])
    sino.poe([Som(tres - 2 + F(k, 2), MEIA, 91 if k % 2 == 0 else 88, 4 + k) for k in range(4)])  # a sineta chama para a aula
    sino.poe([Som(tres + 2 * k * BARRA, F(2), n, 4) for k, n in enumerate((84, 86, 84, 86))])
    sino.poe([Som(ultimo, F(3), 96, 2), Som(ultimo, F(3), 91, 0)])

    toques.poe([Som(dois + k * BARRA, F(1), TRIANGULO, -4) for k in range(0, 8, 2)])
    toques.poe([Som(dois + k * BARRA + q, QUARTO, BLOCO, x) for k in range(8) for q, x in ((F(1), -2), (F(3, 2), -8), (F(3), -4))])
    for k in range(8):
        t = tres + k * BARRA
        toques.poe([Som(t + q, QUARTO, PANDEIROLA, 0) for q in (1, 3)])
        toques.poe([Som(t + F(q, 2), QUARTO, TRIANGULO_MUDO, -6 if q % 2 else -2) for q in range(8)])
        toques.poe([Som(t + F(q, 4), QUARTO, CAIXA, x) for q, x in ((0, -8), (8, -8), (12, -14), (14, -10), (15, -8))])
    toques.poe([Som(ultimo, F(3), TRIANGULO, 0)])
    for k, n in enumerate((48, 55, 60, 64, 67, 72)):
        harpa.poe([Som(ultimo + F(k, 6), BARRA - F(k, 6), n, 2 - k)])
    pizz.poe([Som(ultimo, F(1), n) for n in (60, 64, 67)])

    a.secao(0, "INTRO", "A sineta e um balido")
    a.secao(um, "A", "Mary passeia")
    a.secao(dois, "A", "O carneirinho vai atrás")
    a.secao(tres, "B", "Correria na escola")
    a.secao(coda, "OUTRO", "De volta para casa")
    a.dinamica((0, 56), (um, 64), (dois - 1, 68), (dois, 72), (tres - 2, 80), (tres, 88), (coda - 2, 95), (coda, 80), (a.fim, 60))
    for t in (um, dois, tres):
        for k in range(4):
            a.frase(t + 8 * k, t + 8 * k + 8, 8)
    a.respira(dois, 0.92)
    a.andamento(tres, 124)
    a.andamento(coda, 112)
    a.desliza(coda, ultimo, 84)
    return a
