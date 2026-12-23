"""A Canoa Virou, para sanfona, violão, harpa, marimba, flauta e percussão. A estrofe rema, o refrão vira a canoa.

A melodia e a cifra vêm da fonte. Na segunda volta mudam a harmonia e a segunda voz; o refrão volta uma terceira vez, com todos.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, progressao
from levadas import CAIXA, GANZA, PANDEIRO, PRATO, SURDO, _passos, acordes, baixo, contracanto, dedilhado, segunda_voz, sem_choques

BARRA = F(2)
TOM = 7  # de Dó para Sol, onde a sanfona brilha
SOL_MAIOR = [7, 9, 11, 0, 2, 4, 6]
PALMA = 39
REMO = _passos("X...x...", GANZA, -2, -10) + _passos("....X...", SURDO, -4)
RODA = (_passos("X...x.x.", SURDO, 8, -4) + _passos("x.xxx.xx", GANZA, 0, -10) + _passos("..X..X..", PALMA, 0) + _passos("x.x.x.x.", PANDEIRO, 0, -10))
VIRADA = _passos("X...x.xx", SURDO, 8, 0) + _passos("x.xxxxxx", CAIXA, 0, -8) + _passos("..X..X..", PALMA, 0)


def monta() -> Arranjo:
    f = Fonte("072-a-canoa-virou")
    a = Arranjo(72, "a-canoa-virou", "A Canoa Virou", "A Canoa Virou (The Canoe Tipped Over)", "brasil-infantil",
                tom=(TOM, False), formula=(2, 4), bpm=102, fonte=f,
                pais=("Brasil", "Brazil"),
                curiosidade="Na brincadeira de roda, a criança que tem o nome cantado vira de costas para o centro, até a roda toda "
                            "virar.",
                curiosidade_en="In the ring game, the child whose name is sung turns to face outwards, until the whole circle has turned.")
    um = 2 * BARRA
    refrao = 7 * BARRA  # a estrofe tem sete compassos; no oitavo, "Siri pra cá"
    dois = um + 16 * BARRA
    tres = dois + 16 * BARRA
    eco = tres + 9 * BARRA
    ultimo = eco + 2 * BARRA
    a.fim = ultimo + 2 * BARRA

    a.faixa("MELODY", "accordion", "Sanfona", reverb=0.18)
    flauta = a.faixa("COUNTER", "flute", "Flauta", nivel=-3, pan=0.3, reverb=0.25)
    violao = a.faixa("ARPEGGIO", "guitar", "Violão", nivel=3, pan=-0.2)
    marimba = a.faixa("HARMONY", "marimba", "Marimba", nivel=3, pan=0.25, reverb=0.2)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa, a água", nivel=1, pan=-0.35, reverb=0.35)
    grave = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-1)
    roda = a.faixa("DRUMS", "kit-brazil", "Surdo, ganzá, pandeiro, caixa e palmas", nivel=-3)

    primeira = a.melodia(0, f.compasso(16) + 1, um - 1, transpoe=TOM)
    volta = a.melodia(0, f.compasso(16) + 1, dois - 1, transpoe=TOM)
    canto = primeira + volta
    canto += a.melodia(f.compasso(8) - 1, f.compasso(16) + 1, tres - 1, transpoe=TOM)
    canto += a.melodia(f.compasso(14), f.compasso(16) + 1, eco, transpoe=TOM)
    a.fermata(F(3))

    escrita = "D7 | G | G | C | C | D7 | D7 | G | G | D7 | D7 | G | G | D7 | D7 | G"
    colorida = "D7 | G | G G7 | C | Am7 | D7 | D7 | G | Em7 | Am7 D7 | D7 | G | Em7 | Am7 D7 | D7 | G"
    harmonia = a.acordes(progressao("G | D7", BARRA))
    harmonia += a.acordes(progressao(escrita, BARRA), um)
    harmonia += a.acordes(progressao(colorida, BARRA), dois)
    harmonia += a.acordes(progressao("G | Em7 | Am7 D7 | D7 | G | Em7 | Am7 D7 | D7 | G | D7 | D7 | G", BARRA), tres)

    violao.poe(sem_choques(dedilhado("ciranda", harmonia, F(0), ultimo, (50, 69), canto), canto))
    grave.poe(baixo("ciranda", harmonia, um, ultimo, (33, 50)))
    # no Mi menor com sétima a quinta da levada bate com o Dó da sanfona: ali o baixo repete o Mi
    mi_menor = [t + 1 for t, acorde in harmonia if acorde.grave == 4]
    grave.sons = [replace(s, altura=40) if s.inicio in mi_menor and s.altura % 12 == 11 else s for s in grave.sons]
    # a marimba só toca quando a canoa vira
    molejo = [(F(1, 4), F(1, 4), 0), (F(3, 4), F(1, 4), 2), (F(5, 4), F(1, 4), -2), (F(3, 2), F(1, 4), 2)]
    for de, ate in ((um + refrao, dois - BARRA), (dois + refrao, tres - BARRA), (tres, eco - BARRA)):
        marimba.poe(sem_choques(acordes("ciranda", harmonia, de, ate, (55, 74), canto, ritmo=molejo), canto))
    # ondas: a harpa sobe e desce devagar na estrofe
    onda = [(F(k, 4), F(1), i, -abs(k - 4)) for k, i in enumerate((0, 1, 2, 3, 3, 2, 1, 0))]
    for de in (F(0), dois):
        harpa.poe(sem_choques(dedilhado("ciranda", harmonia, de, um if de == 0 else de + refrao - BARRA, (55, 76), canto, onda, BARRA), canto))

    def tomba(t: F, sobe: bool = True) -> None:
        """A canoa vira: a harpa corre pela escala de Sol até `t`."""
        escala = [n for n in range(55, 85) if n % 12 in (7, 9, 11, 0, 2, 6)][:12]
        for k, n in enumerate(escala if sobe else reversed(escala)):
            harpa.poe([Som(t - 1 + F(k, 12), F(1, 4), n, 4 + k // 3)])
    for t in (um + refrao, dois + refrao, tres):
        tomba(t)
        roda.poe([Som(t, F(1), PRATO, -10)])

    flauta.poe(segunda_voz([s for s in volta if s.inicio < dois + refrao], harmonia, SOL_MAIOR), transpoe=12)
    flauta.poe(contracanto(harmonia, dois + refrao, tres - BARRA, (74, 86), volta))
    flauta.poe(segunda_voz([s for s in canto if tres - 1 <= s.inicio < eco], harmonia, SOL_MAIOR), transpoe=12)

    def bate(desenho: list, de: F, ate: F, forca: int = 0) -> None:
        t = de
        while t < ate:
            roda.poe([Som(t + q, F(1, 4), p, x + forca) for q, p, x in desenho])
            t += BARRA
    bate(REMO, F(0), um + refrao)
    bate(RODA, um + refrao, dois - 2 * BARRA, -4)
    bate(VIRADA, dois - 2 * BARRA, dois - BARRA, -4)
    bate(REMO, dois - BARRA, dois + refrao, 2)
    bate(RODA, dois + refrao, tres - 2 * BARRA)
    bate(VIRADA, tres - 2 * BARRA, tres - BARRA)
    bate(RODA, tres, eco - 2 * BARRA, 2)
    bate(VIRADA, eco - 2 * BARRA, eco - BARRA, 2)
    bate(REMO, eco - BARRA, ultimo)

    violao.poe([Som(ultimo + F(k, 16), a.fim - ultimo - F(k, 16), n, 2) for k, n in enumerate((55, 59, 62))])
    harpa.poe([Som(ultimo + F(k, 4), a.fim - ultimo - F(k, 4), n, -k) for k, n in enumerate((55, 62, 67, 71, 74, 79, 83))])
    grave.poe([Som(ultimo, a.fim - ultimo, 43)])
    roda.poe([Som(ultimo, F(1, 4), SURDO, 2)])

    a.secao(0, "INTRO", "A água")
    a.secao(um, "A", "Remando")
    a.secao(um + refrao, "B", "A canoa virou")
    a.secao(dois, "A", "Segunda volta, com a flauta")
    a.secao(dois + refrao, "B", "Virou de novo")
    a.secao(tres, "C", "Todo mundo na roda")
    a.secao(eco, "OUTRO", "De volta à margem")
    a.dinamica((0, 56), (um, 64), (um + refrao - 1, 70), (um + refrao, 78), (dois - 2, 80), (dois - 1, 70), (dois + refrao - 1, 76),
               (dois + refrao, 84), (tres - 2, 88), (tres, 92), (eco - 2, 96), (eco, 72), (a.fim, 56))
    for t in (um, dois):
        a.frase(t - 1, t + 6, 6)
        a.frase(t + 6, t + refrao - 1, 7)
        a.frase(t + refrao - 1, t + refrao + 8, 6)
        a.frase(t + refrao + 8, t + refrao + 17, 6)
    a.frase(tres - 1, tres + 8, 6)
    a.frase(tres + 8, eco - 1, 6)
    a.respira(um + refrao, 0.9)
    a.respira(dois + refrao, 0.88)
    a.andamento(dois + refrao, 105)
    a.respira(eco, 0.85, F(3, 2))
    a.andamento(eco, 92)
    a.desliza(eco, ultimo, 66)
    return a
