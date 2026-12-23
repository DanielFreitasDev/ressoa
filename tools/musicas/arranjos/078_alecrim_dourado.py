"""Alecrim Dourado, para violino, viola, flauta, violão, cavaquinho, contrabaixo, zabumba e triângulo. Um xote no campo.

A melodia inteira e a cifra vêm da fonte b, a única com as duas partes. Na segunda volta a primeira parte passa uma vez só,
com viola em segunda voz e outra harmonia.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, progressao
from levadas import CAIXA, GANZA, TRIANGULO, TRIANGULO_MUDO, _passos, acordes, baixo, dedilhado, segue_acorde, segunda_voz, sem_choques

BARRA = F(2)
TOM = 2  # de Dó para Ré, o tom das cordas soltas do violino
RE_MAIOR = [2, 4, 6, 7, 9, 11, 1]
ZABUMBA = 36
FERRINHO = _passos("x.x.x.x.", TRIANGULO_MUDO, 0, -10) + _passos("..x...x.", TRIANGULO, 0, -9)
XOTE = _passos("X..x....", ZABUMBA, 4, -4) + _passos("....x...", CAIXA, 0, -12) + FERRINHO
XOTE_CHEIO = _passos("X..x..x.", ZABUMBA, 6, -2) + _passos("....X..x", CAIXA, -4, -12) + _passos("x.xxx.xx", GANZA, 0, -10) + FERRINHO


def monta() -> Arranjo:
    f = Fonte("078-alecrim-dourado", "b.abc")
    a = Arranjo(78, "alecrim-dourado", "Alecrim Dourado", "Alecrim Dourado (Golden Rosemary)", "brasil-infantil",
                tom=(TOM, False), formula=(2, 4), bpm=102, fonte=f,
                pais=("Brasil", "Brazil"),
                curiosidade="A cantiga virou gíria: “alecrim dourado” é quem se acha melhor do que todo mundo.",
                curiosidade_en="The song became slang: in Brazil, a “golden rosemary” is someone who thinks they are better than "
                               "everyone else.")
    um = 2 * BARRA
    flor = um + 22  # "Foi meu amor que me disse assim"
    dois = um + 44
    flor2 = dois + 12
    eco = dois + 34
    ultimo = eco + 2 * BARRA
    a.fim = ultimo + 3 * BARRA

    a.faixa("MELODY", "violin", "Violino", reverb=0.22)
    viola = a.faixa("COUNTER", "viola", "Viola, segunda voz", nivel=0, pan=0.25, reverb=0.22)
    flauta = a.faixa("COUNTER", "flute", "Flauta, o passarinho", nivel=-4, pan=-0.35, reverb=0.35)
    violao = a.faixa("ARPEGGIO", "guitar", "Violão", nivel=4, pan=-0.15)
    cavaco = a.faixa("HARMONY", "ukulele", "Cavaquinho", nivel=1, pan=0.35)
    grave = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=0)
    xote = a.faixa("DRUMS", "kit-brazil", "Zabumba, triângulo, ganzá e caixa", nivel=-3)

    # no 4/4 da fonte a segunda metade de "Alecrim" cai em outro tempo; em 2/4 tudo volta a cair na barra
    primeira = a.melodia(0, 44, um, transpoe=TOM)
    segunda = a.melodia(10, 44, dois, transpoe=TOM)
    canto = primeira + segunda + a.melodia(38, 44, eco, transpoe=TOM)
    a.fermata(F(5))

    # a cifra é a da fonte, com Ré também na volta de "dourado", onde ela deixa o Lá com sétima
    alecrim = "A7 | D | A7 | A7 | D"
    amor = "D7 | G | G | D | A7 | D"
    harmonia = a.acordes(progressao("D | D", BARRA))
    harmonia += a.acordes(progressao(f"{alecrim} | {alecrim} | {amor} | {amor}", BARRA), um)
    harmonia += a.acordes(progressao("A7 | Bm | Em7 | A7 | D | D7 | G | Em7 | F#m7 | Em7 A7 | Bm | D7 | G | Em7 | D | A7 | D", BARRA), dois)
    harmonia += a.acordes(progressao("D | A7 | D | D | D", BARRA), eco)

    violao.poe(sem_choques(dedilhado("ciranda", harmonia, F(0), ultimo, (50, 69), canto), canto))
    grave.poe(baixo("ciranda", harmonia, um + 10, flor, (33, 50)))
    grave.poe(segue_acorde(baixo("baiao", harmonia, flor, ultimo, (33, 50)), harmonia))
    chique = [(F(1, 2), F(1, 4), 2), (F(3, 4), F(1, 4), -6), (F(3, 2), F(1, 4), 0)]
    cavaco.poe(sem_choques(acordes("baiao", harmonia, flor, dois, (62, 77), canto, ritmo=chique), canto))
    cavaco.poe(sem_choques(acordes("baiao", harmonia, flor2 - 2, ultimo, (62, 77), canto, ritmo=chique), canto))
    viola.poe(segunda_voz([s for s in canto if dois <= s.inicio < ultimo], harmonia, RE_MAIOR))
    viola.poe([Som(ultimo, F(5), 74, -4)])

    def canta_passarinho(t: F, notas: tuple[int, ...]) -> None:
        for k, n in enumerate(notas):
            flauta.poe([Som(t + F(k, 4), F(1, 4) if k < len(notas) - 1 else F(1, 2), n, 2 if k % 2 == 0 else -3)])
    meia = F(1, 2)
    canta_passarinho(meia, (86, 90, 86, 93))
    canta_passarinho(BARRA + meia, (93, 90, 86, 90))
    for t, notas in ((um + 8, (86, 90, 93)), (flor, (83, 86, 91, 86, 83)), (flor + 8, (81, 86, 90, 86)), (flor + 12, (91, 86, 91, 95)),
                     (flor + 20, (90, 93, 90, 86)), (dois + 8, (86, 90, 93)), (flor2, (83, 86, 91, 86, 83)), (flor2 + 8, (83, 86, 90, 86)),
                     (flor2 + 12, (91, 86, 91, 95)), (flor2 + 20, (90, 93, 95, 93))):
        canta_passarinho(t + meia, notas)

    def bate(desenho: list, de: F, ate: F, forca: int = 0) -> None:
        t = de
        while t < ate:
            xote.poe([Som(t + q, F(1, 4), p, x + forca) for q, p, x in desenho])
            t += BARRA
    bate(_passos("x...x...", TRIANGULO, 0, -14), F(0), um + 10)
    bate(FERRINHO, um + 10, flor - 2)
    bate(XOTE, flor - 2, dois)
    bate(FERRINHO, dois, flor2 - 2)
    bate(XOTE_CHEIO, flor2 - 2, eco)
    bate(FERRINHO, eco, ultimo)

    violao.poe([Som(ultimo + F(k, 8), a.fim - ultimo - F(k, 8), n, 2 - k) for k, n in enumerate((50, 57, 62, 66, 69))])
    cavaco.poe([Som(ultimo + 1 + F(k, 24), F(4), n, -2) for k, n in enumerate((66, 69, 74))])
    grave.poe([Som(ultimo, a.fim - ultimo, 38)])
    canta_passarinho(ultimo + 1, (86, 90, 93, 90, 86))
    xote.poe([Som(ultimo, F(1), TRIANGULO, -4), Som(ultimo, F(1, 4), ZABUMBA, 0)])

    a.secao(0, "INTRO", "O campo acorda")
    a.secao(um, "A", "Alecrim, alecrim dourado")
    a.secao(flor, "B", "Entra o xote")
    a.secao(dois, "A", "Segunda volta, a duas cordas")
    a.secao(flor2, "B", "A flor do campo")
    a.secao(eco, "OUTRO", "É o alecrim")
    a.dinamica((0, 58), (um, 66), (um + 10, 70), (flor - 2, 76), (dois - 2, 80), (dois, 72), (flor2 - 2, 82), (flor2 + 14, 94), (eco - 2, 90),
               (eco, 72), (a.fim, 58))
    for de, ate in ((um, um + 10), (um + 10, um + 20), (flor - 2, flor + 10), (flor + 10, flor + 22), (dois, dois + 10), (flor2 - 2, flor2 + 10),
                    (flor2 + 10, flor2 + 22)):
        a.frase(de, ate, 8)
    a.respira(dois, 0.88)
    a.andamento(flor2 - 2, 106)
    a.respira(eco, 0.85, F(3, 2))
    a.andamento(eco, 88)
    a.desliza(eco, ultimo, 64)
    a.acorde_final(4.7)
    return a
