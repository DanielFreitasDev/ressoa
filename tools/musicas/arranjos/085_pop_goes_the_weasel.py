"""Pop Goes the Weasel, para flauta, celesta, clarinete, sanfona, pizzicato, xilofone, tuba e percussão. Uma caixinha surpresa com manivela.

A melodia e o acompanhamento da primeira volta são da edição de Baltimore (1854). A segunda volta corre mais, com banda e outra harmonia;
na despedida a manivela quase para, estala, e o boneco pula. Em cada "Pop!" o acompanhamento some e só o susto toca.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, progressao, toca
from levadas import BLOCO, BUMBO, CAIXA, PRATO, TRIANGULO, acordes, contracanto, dedilhado, segunda_voz, sem_choques

BARRA = F(3)
COL = F(1, 2)  # colcheia; três delas fazem um pulso
SOL_MAIOR = [7, 9, 11, 0, 2, 4, 6]
OPACA = [(0, F(1, 2), 0), (F(3, 2), F(1, 2), -3)]  # os dois pulsos do compasso
CONTRA = [(F(1, 2), F(1, 3), -2), (F(1), F(1, 3), 0), (F(2), F(1, 3), -3), (F(5, 2), F(1, 3), 0)]
GIRO = [(k * COL, COL, i, 0 if k % 3 == 0 else -5) for k, i in enumerate([0, 1, 2, 3, 2, 1])]


def monta() -> Arranjo:
    f = Fonte("085-pop-goes-the-weasel")
    a = Arranjo(85, "pop-goes-the-weasel", "Pop Goes the Weasel", "Pop Goes the Weasel", "mundo-infantil", tom=(7, False), formula=(6, 8), bpm=162, fonte=f,
                ano="1852", pais=("Inglaterra", "England"),
                curiosidade="Era dança de salão. Ninguém cantava: só gritavam o título quando um par passava por baixo dos braços dos outros.",
                curiosidade_en="It began as a ballroom dance with no lyrics: people only shouted the title as a couple ducked under the others' arms.")
    um, dois = 2 * BARRA, 18 * BARRA
    fim = 34 * BARRA  # a despedida: dois compassos, um de suspense, o pulo e o acorde
    pulo = fim + 3 * BARRA
    ultimo = pulo + BARRA
    a.fim = ultimo + BARRA
    a.faixa("MELODY", "flute", "Flauta", nivel=2, reverb=0.2)
    caixinha = a.faixa("COUNTER", "celesta", "Caixinha de música", nivel=2, pan=-0.2, reverb=0.3)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinete", nivel=1, pan=0.25, reverb=0.2)
    pizz = a.faixa("ARPEGGIO", "pizzicato", "Pizzicato", nivel=4, pan=0.15, reverb=0.2)
    sanfona = a.faixa("HARMONY", "accordion", "Sanfona", nivel=1, pan=-0.3, reverb=0.18)
    xilofone = a.faixa("ARPEGGIO", "xylophone", "Xilofone", nivel=2, pan=0.35, reverb=0.2)
    grave = a.faixa("BASS", "tuba", "Tuba", nivel=-1, reverb=0.15)
    banda = a.faixa("DRUMS", "kit-orchestra", "Manivela, bumbo, caixa e prato", nivel=-3, reverb=0.2)

    parte_a, parte_b, inteira = f.compasso(1), f.compasso(9), f.fim
    # a primeira parte sobe uma oitava, como a própria edição faz ao repetir; a segunda já está no agudo
    volta1 = a.melodia(parte_a, parte_b, um, transpoe=12) + a.melodia(parte_b, inteira, um + 8 * BARRA)
    volta2 = a.melodia(parte_a, parte_b, dois, transpoe=12) + a.melodia(parte_b, inteira, dois + 8 * BARRA)
    final = a.melodia(f.compasso(5), f.compasso(7), fim, transpoe=12) + a.melodia(f.compasso(7), parte_b, pulo, transpoe=12)
    canto = volta1 + volta2 + final

    simples = "G D/F# | G | G D7 | G | G D/F# | G | Am/C D | G | A7/E | D | A7/E | D | D/F# | D/F# G | Am/C D | G"
    colorida = "G D7/F# | Em | G D7 | G | G D7/F# | Em G7 | C D7 | G | Em A7 | D | Em A7 | D7 | C | C G/B | Am7 D7 | G"
    harmonia = a.acordes(progressao("G | D7", BARRA))
    harmonia += a.acordes(progressao(simples, BARRA), um)
    harmonia += a.acordes(progressao(colorida, BARRA), dois)
    harmonia += a.acordes(progressao("G D7/F# | Em | D7 | C D7 | G", BARRA), fim)

    pops = [um + 6 * BARRA, um + 14 * BARRA, dois + 6 * BARRA, dois + 14 * BARRA, pulo]

    def sem_pop(sons: list[Som]) -> list[Som]:
        """No "Pop!" o acompanhamento toca só a cabeça do compasso e se cala até o meio dele."""
        return [s for s in sons if not any(p < s.inicio < p + F(3, 2) for p in pops)]

    # primeira volta: a mão esquerda escrita em 1854
    esquerda = f.le(parte_a, inteira, 1)
    pizz.poe(toca(esquerda, 0.8), um)
    pizz.poe([s for s in toca(esquerda, 0.8) if s.inicio < 2 * BARRA], F(0), forca=-2)
    # a tuba entra no meio dela, com as notas graves dessa mesma mão esquerda uma oitava abaixo
    cabecas = [s for s in esquerda if s.inicio % F(3, 2) == 0 and s.inicio >= 4 * BARRA]
    grave.poe(sem_pop([Som(um + s.inicio, F(3, 4), s.altura - 12) for s in cabecas]))
    # segunda volta e fim: a tuba anda
    linha = ((43, 42), (40, 47), (43, 38), (43, 47), (43, 42), (40, 41), (36, 38), (43, 38), (40, 45), (38, 42), (40, 45), (38, 42), (36, 40), (36, 47), (45, 38), (43, 38))
    grave.poe([Som(dois + k * BARRA + m * F(3, 2), F(1), n, 2 - 3 * m) for k, dupla in enumerate(linha) for m, n in enumerate(dupla)])
    grave.poe([Som(fim, F(1), 43, -4), Som(fim + F(3, 2), F(1), 42, -6), Som(fim + BARRA, F(2), 40, -6)])
    grave.poe([Som(pulo, F(1), 36, 6), Som(pulo + F(3, 2), F(1), 38, 2), Som(ultimo, BARRA, 31, 4)])

    # a caixinha abre a música, dobra o fim da primeira parte e fica sozinha com a flauta na despedida
    caixinha.poe([Som(k * COL, COL, n, -2 if k % 3 else 2) for k, n in enumerate((79, 83, 86, 91, 86, 83, 78, 81, 84, 90, 84, 81))])
    caixinha.poe([s for s in volta1 if um + 4 * BARRA <= s.inicio < um + 8 * BARRA], transpoe=12, forca=-4)
    caixinha.poe([s for s in final if s.inicio < pulo], transpoe=12, forca=2)

    sanfona.poe(sem_pop(sem_choques(acordes("valsa", harmonia, um + 8 * BARRA, dois, (59, 72), canto, ritmo=OPACA), canto)))
    sanfona.poe(sem_pop(sem_choques(acordes("valsa", harmonia, dois, fim, (59, 72), canto, ritmo=CONTRA), canto)))
    clarinete.poe(sem_pop(segunda_voz([s for s in volta2 if s.inicio < dois + 8 * BARRA], harmonia, SOL_MAIOR)))
    # na última parte o clarinete canta por baixo, em notas longas, enquanto o xilofone corre
    clarinete.poe(sem_pop(contracanto(harmonia, dois + 8 * BARRA, fim, (62, 74), canto, F(3, 2))), forca=2)
    xilofone.poe(sem_pop(sem_choques(dedilhado("valsa", harmonia, dois + 8 * BARRA, fim, (67, 84), canto, GIRO), canto)))

    # o susto: a escada do xilofone, o prato e a nota alta
    for p in pops:
        xilofone.poe([Som(p - F(1, 2) + F(k, 12), F(1, 6), n, 2 + k) for k, n in enumerate((74, 76, 78, 79, 81, 83))])
        xilofone.poe([Som(p, F(1, 2), 88, 10)])
        banda.poe([Som(p, F(1), PRATO, 0 if p in pops[2:] else -8), Som(p, F(1, 2), BUMBO, 6)])

    # manivela: os estalos do bloco; depois a banda
    banda.poe([Som(k * COL, F(1, 4), BLOCO, -4 if k % 3 == 0 else -12) for k in range(12)])
    for k in range(16):
        t = um + k * BARRA
        banda.poe([Som(t + x, F(1, 4), BLOCO, y) for x, y in ((F(0), -6), (F(3, 2), -9)) if t not in pops])
        banda.poe([Som(t + F(3, 2), F(1), TRIANGULO, -8)] if k % 2 else [])
        if k >= 8:
            banda.poe([Som(t, F(1, 2), BUMBO, -4)] if t not in pops else [])
    for k in range(16):
        t = dois + k * BARRA
        if t in pops:
            banda.poe([Som(t + x, F(1, 4), CAIXA, y) for x, y in ((F(3, 2), 2), (F(2), -4), (F(5, 2), 0))])
            continue
        banda.poe([Som(t, F(1, 2), BUMBO, 2), Som(t + F(3, 2), F(1, 2), BUMBO, -4)])
        banda.poe([Som(t + x, F(1, 4), CAIXA, y) for x, y in ((F(1), -6), (F(5, 2), -4), *(((F(2), -8),) if k % 2 else ()))])
        banda.poe([Som(t, F(2), PRATO, -8)] if k % 8 == 0 else [])
    # suspense: a manivela range devagar, para e volta aos trancos
    banda.poe([Som(fim + x, F(1, 4), BLOCO, y) for x, y in ((F(0), -4), (F(3, 2), -6), (F(3), -4), (F(9, 2), -6), (F(6), -2), (F(7), 0), (F(15, 2), 2), (F(8), 4))])
    banda.poe([Som(pulo - F(3, 4) + F(k, 8), F(1, 8), CAIXA, -14 + 3 * k) for k in range(6)])

    # acorde final
    a.fermata(F(2))
    sanfona.poe([Som(pulo + F(3, 2), F(1), n, 2) for n in (60, 66, 69)] + [Som(ultimo, F(2), n, 4) for n in (59, 62, 67)])
    clarinete.poe([Som(ultimo, F(2), 74, 2)])
    pizz.poe([Som(ultimo + F(k, 12), F(1), n, 4) for k, n in enumerate((55, 59, 62, 67))])
    caixinha.poe([Som(ultimo + F(3, 2) + F(k, 6), F(3, 2) - F(k, 6), n, -k) for k, n in enumerate((79, 83, 86, 91))])
    banda.poe([Som(ultimo, F(2), PRATO, 2), Som(ultimo, F(1), BUMBO, 6)])

    a.secao(0, "INTRO", "Girando a manivela")
    a.secao(um, "A", "A caixinha toca")
    a.secao(um + 8 * BARRA, "B", "A dança do salão")
    a.secao(dois, "A", "Mais depressa, com a banda")
    a.secao(dois + 8 * BARRA, "B", "Todo mundo gira")
    a.secao(fim, "OUTRO", "Devagar... e Pop!")
    a.dinamica((0, 58), (um, 66), (um + 6 * BARRA, 70), (um + 8 * BARRA, 76), (dois - 1, 80), (dois, 84), (dois + 8 * BARRA, 90), (fim - 1, 98), (fim, 60), (pulo - 1, 54), (pulo, 54), (pulo, 106),
               (a.fim, 100))
    for t in (um, um + 8 * BARRA, dois, dois + 8 * BARRA):
        for k in range(2):
            a.frase(t + 4 * k * BARRA, t + 4 * (k + 1) * BARRA, 7)
    for p in pops[:-1]:
        a.respira(p, 0.86)
    a.andamento(um + 8 * BARRA, 168)
    a.andamento(dois, 180)
    a.desliza(dois + 8 * BARRA, fim - BARRA, 192)
    a.andamento(fim, 138)
    a.desliza(fim, fim + 2 * BARRA, 104)
    a.andamento(pulo, 168)
    a.desliza(pulo + F(3, 2), ultimo, 126)
    return a
