"""Seu Lobato tinha um sítio, para uma bandinha de fazenda: clarinete, cavaquinho, tuba e os bichos.

A melodia vem da fonte. Cada bicho é um instrumento: a vaca é o trombone, o pato é o oboé, o pintinho é o xilofone.
Na primeira volta só há a vaca; na segunda, um tom acima, os bichos vão se somando, como na brincadeira.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, corta, move, progressao, toca
from levadas import ARO, BLOCO, BUMBO, CAIXA, CHIMBAL, PRATO, acordes, baixo, camada, dedilhado, segunda_voz, sem_choques

BARRA = F(4)
MEIA, QUARTO = F(1, 2), F(1, 4)
LA_MAIOR = [9, 11, 1, 2, 4, 6, 8]
SOL_MAIOR = [7, 9, 11, 0, 2, 4, 6]
CONTRATEMPO = [(1, MEIA, 0), (3, MEIA, -2)]
ROLO = [(F(k, 2), MEIA, i, 0 if k % 4 == 0 else -4) for k, i in enumerate([0, 2, 3, 1, 2, 3, 0, 2])]


def bicho(texto: str, em: F, alturas: tuple[int, ...], duracao: F, forca: int = 0) -> list[Som]:
    """O bicho canta onde a letra o chama: `texto` marca colcheias com X. Ele chega à nota por baixo, rápido."""
    entrada = duracao / 5
    sons = []
    for k, c in enumerate(texto.replace(" ", "")):
        if c == "X":
            t = em + F(k, 2)
            for n in alturas:
                sons += [Som(t, entrada, n - 1, forca - 6), Som(t + entrada, duracao - entrada, n, forca)]
    return sons


# "um muu-muu aqui, um muu-muu lá, muu aqui, muu lá, por todo lado muu-muu"
AQUI, LA, SO_RESPOSTA, POR_TODO_LADO = "X.X.....", "X.X..X.X", "..X...X.", "....X.X."


def monta() -> Arranjo:
    f = Fonte("081-seu-lobato")
    a = Arranjo(81, "seu-lobato", "Seu Lobato tinha um sítio", "Old MacDonald Had a Farm", "mundo-infantil", tom=(7, False), formula=(4, 4),
                bpm=150, fonte=f, ano="1917", pais=("Inglaterra", "England"),
                curiosidade="A versão mais antiga que se conhece é de uma ópera inglesa de 1706, de Thomas d'Urfey.",
                curiosidade_en="The oldest known version comes from a 1706 English opera by Thomas d'Urfey.")
    c = f.compasso
    um, dois = 2 * BARRA, 18 * BARRA
    pato, todos, volta, coda = dois + 4 * BARRA, dois + 8 * BARRA, dois + 12 * BARRA, dois + 16 * BARRA
    a.fim = coda + 2 * BARRA
    a.faixa("MELODY", "clarinet", "Clarinete", reverb=0.18)
    oboe = a.faixa("COUNTER", "oboe", "Oboé, o pato", nivel=1, pan=0.35, reverb=0.18)
    vaca = a.faixa("COUNTER", "trombone", "Trombone, a vaca", nivel=2, pan=-0.35, reverb=0.2)
    pintinho = a.faixa("COUNTER", "xylophone", "Xilofone, o pintinho", nivel=-3, pan=0.15, reverb=0.18)
    cavaco = a.faixa("HARMONY", "ukulele", "Cavaquinho", nivel=1, pan=-0.2)
    sanfona = a.faixa("PAD", "accordion", "Sanfona", nivel=1, pan=0.2, reverb=0.2)
    tuba = a.faixa("BASS", "tuba", "Tuba", nivel=-2)
    bateria = a.faixa("DRUMS", "kit-acoustic", "Bateria e bloco de madeira", nivel=-4)

    primeira = a.melodia(0, f.fim, um, transpoe=12)
    a.melodia(c(4) + 3, c(9), dois - 1, transpoe=14)
    a.melodia(c(9), c(13), pato, transpoe=14)
    a.melodia(c(9), c(13), todos, transpoe=14)
    a.melodia(c(13), f.fim, volta, transpoe=14)
    final = a.melodia(c(15), f.fim, coda, transpoe=14)
    a.fermata(F(4))
    canto = [Som(s.inicio, s.duracao, s.altura) for s in a.faixas[0].sons]

    harmonia = a.acordes(progressao("G | D7", BARRA))
    harmonia += a.acordes(f.cifras(F(0), c(16)), um)
    harmonia += a.acordes(progressao("G E7", BARRA), dois - BARRA)
    harmonia += a.acordes(progressao("A | D A | A E7 | A | A | A | A | A | A | D | F#m | E7sus4 | A | D A | F#m E7 | A", BARRA), dois)
    harmonia += a.acordes(progressao("Bm7 E7 | A", BARRA), coda)

    ultimo = coda + BARRA
    tuba.poe(toca(baixo("hino", harmonia, F(0), coda, (33, 50)), 0.45))
    tuba.poe(toca(baixo("hino", harmonia, coda, ultimo, (33, 50)), 0.8))
    cavaco.poe(sem_choques(acordes("hino", harmonia, F(0), dois, (60, 72), canto, ritmo=CONTRATEMPO), canto))
    cavaco.poe(sem_choques(dedilhado("hino", harmonia, dois, coda, (60, 76), canto, ROLO), canto))
    cavaco.poe(acordes("hino", harmonia, coda, ultimo, (60, 74), canto, ritmo=[(0, 2, 0), (2, 2, 0)]))
    sanfona.poe(camada(harmonia, dois, pato, (57, 71)) + camada(harmonia, todos, ultimo, (57, 71)))  # cala para o pato falar

    # a segunda frase da primeira volta ganha a segunda voz; na volta final, o oboé canta em terças do começo ao fim
    oboe.poe(segunda_voz(corta(primeira, um + 12 * BARRA, dois - 1), harmonia, SOL_MAIOR), forca=-4)
    oboe.poe(segunda_voz(corta(canto, dois, pato), harmonia, LA_MAIOR), forca=-4)
    oboe.poe(segunda_voz(corta(canto, volta, coda), harmonia, LA_MAIOR), forca=-2)
    oboe.poe(segunda_voz(final, harmonia, LA_MAIOR), forca=-2)

    vaca.poe(bicho(AQUI + LA + SO_RESPOSTA + POR_TODO_LADO, um + 8 * BARRA, (55,), F(9, 10)))
    oboe.poe(bicho(AQUI + LA + SO_RESPOSTA + POR_TODO_LADO, pato, (69,), F(2, 5), 6))
    oboe.poe(bicho(AQUI, todos, (69,), F(2, 5), 6))
    vaca.poe(bicho(LA, todos + BARRA, (57,), F(9, 10), 2))
    pintinho.poe(move(bicho(SO_RESPOSTA, todos + 2 * BARRA, (93,), QUARTO, 4) + bicho(SO_RESPOSTA, todos + 2 * BARRA + QUARTO, (93,), QUARTO, 0)))
    for quem, alturas, dura in ((oboe, (69,), F(2, 5)), (vaca, (52,), F(9, 10)), (pintinho, (88,), QUARTO)):
        quem.poe(bicho(POR_TODO_LADO, todos + 3 * BARRA, alturas, dura, 6))
    # na última estrofe o trombone passeia por baixo e o xilofone dobra a melodia
    for t, dura, n in [(0, 2, 57), (2, 1, 56), (3, 1, 55), (4, 2, 54), (6, 2, 52), (8, 2, 54), (10, 2, 56), (12, 2, 57), (14, 1, 52), (15, 1, 54)]:
        vaca.poe([Som(volta + t, F(dura) * F(9, 10), n, -2)])
    vaca.poe([Som(coda, F(2), 54), Som(coda + 2, F(2), 52), Som(ultimo, F(4), 57)])
    pintinho.poe(corta(canto, volta, coda), transpoe=12, forca=-2)

    # percussão: trote de cavalo na introdução, bandinha depois
    trote = "x..xx..x"
    bateria.poe([Som(k * BARRA + F(j, 2), QUARTO, BLOCO, -2 if j % 4 == 0 else -8) for k in range(2) for j, x in enumerate(trote) if x == "x"])
    for k in range(int(coda / BARRA)):
        t = k * BARRA
        if t < um + 4 * BARRA:
            toques = [(1, CHIMBAL, -4), (3, CHIMBAL, -6)] if t >= um else []
        else:
            toques = [(0, BUMBO, 2), (2, BUMBO, 0), (1, CAIXA, -4), (3, CAIXA, -2), *[(F(j, 2), CHIMBAL, -10) for j in range(8)]]
            if um + 8 * BARRA <= t < um + 12 * BARRA or pato <= t < todos:  # quando o bicho fala, a caixa vira aro
                toques = [(q, ARO if p == CAIXA else p, x) for q, p, x in toques]
            if t in (dois - BARRA, todos - BARRA, volta - BARRA, coda - BARRA):
                toques += [(F(5, 2), CAIXA, -8), (F(7, 2), CAIXA, 0), (F(15, 4), CAIXA, 2)]
        bateria.poe([Som(t + q, QUARTO, p, x) for q, p, x in toques])
    bateria.poe([Som(t, F(2), PRATO, x) for t, x in ((dois, -4), (volta, 0), (ultimo, 2))])
    bateria.poe([Som(coda + k, QUARTO, p, 0) for k, p in enumerate((BUMBO, CAIXA, BUMBO, CAIXA))] + [Som(ultimo, QUARTO, BUMBO, 4)])

    cavaco.poe([Som(ultimo + F(k, 12), BARRA - F(k, 12), n, 2) for k, n in enumerate((61, 64, 69, 73))])
    sanfona.poe([Som(ultimo, BARRA, n, 2) for n in (57, 64, 69)])
    pintinho.poe([Som(ultimo, F(2), 93, 0)])
    tuba.poe([Som(ultimo, BARRA, 33, 2)])

    a.secao(0, "INTRO", "O cavalo vem trotando")
    a.secao(um, "A", "Seu Lobato e o sítio")
    a.secao(um + 8 * BARRA, "B", "Muu: a vaca")
    a.secao(um + 12 * BARRA, "A", "Ia, ia, ô")
    a.secao(dois, "A", "Um tom acima")
    a.secao(pato, "B", "Quá: o pato")
    a.secao(todos, "C", "Todos os bichos")
    a.secao(volta, "A", "A fazenda inteira")
    a.secao(coda, "OUTRO", "Ia, ia, ô")
    a.tom(dois, 9, False)
    a.dinamica((0, 66), (um, 72), (um + 32, 76), (um + 48, 80), (dois - 2, 82), (dois, 82), (pato, 80), (todos, 84), (volta - 2, 90), (volta, 94), (coda, 98), (a.fim, 90))
    for x in range(8):
        a.frase(um + 8 * x, um + 8 * x + 8, 7)
        a.frase(dois + 8 * x, dois + 8 * x + 8, 7)
    a.andamento(dois, 154)
    a.andamento(volta, 157)
    a.desliza(coda, ultimo, 112)
    return a
