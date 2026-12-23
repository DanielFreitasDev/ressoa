"""A Ponte de Londres, para xilofone, marimba, fagote, trompas, pizzicato e sinos. Uma ponte de brinquedo que cai e volta de ferro.

A melodia vem da fonte. Primeira volta com poucas peças; na segunda entram os martelos; a ponte desaba em um compasso;
na última ela é reconstruída um tom acima, com trompas e caixa. Os sinos tubulares marcam as horas.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, progressao, toca
from levadas import BLOCO, BUMBO, CAIXA, PRATO, TRIANGULO, acordes, baixo, camada, dedilhado, sem_choques

BARRA = F(4)
MEIA, QUARTO = F(1, 2), F(1, 4)
TOM_GRAVE = 41
ANDAIME = [(F(k, 2), MEIA, i, 0 if k % 2 == 0 else -5) for k, i in enumerate([0, 2, 1, 3, 2, 3, 1, 2])]


def frase(texto: str, em: F, forca: int = 0) -> list[Som]:
    """"60:1 -:1/2 62:1/2" vira notas em sequência (altura MIDI : duração); o traço é pausa."""
    sons, t = [], F(em)
    for peca in texto.split():
        altura, dura = peca.split(":")
        if altura != "-":
            sons.append(Som(t, F(dura), int(altura), forca))
        t += F(dura)
    return sons


# o fagote anda quando a melodia para, no fim de cada compasso par
FAGOTE = ("48:2 52:1 55:1  57:2 60:1 59:1  53:1 57:1 55:1 59:1  60:2 55:1/2 57:1/2 59:1/2 57:1/2 "
          "55:1 52:1 48:1 50:1  52:1 57:1 59:1/2 57:1/2 60:1  62:1 57:1 55:1 53:1")


def monta() -> Arranjo:
    f = Fonte("082-ponte-de-londres")
    a = Arranjo(82, "ponte-de-londres", "A Ponte de Londres", "London Bridge Is Falling Down", "mundo-infantil", tom=(0, False),
                formula=(4, 4), bpm=126, fonte=f,
                ano="1879", pais=("Inglaterra", "England"),
                curiosidade="A melodia de hoje só foi registrada em 1879, embora a brincadeira possa vir do fim da Idade Média.",
                curiosidade_en="Today's tune was first recorded in print only in 1879, though the game may go back to the late Middle "
                               "Ages.")
    um, dois = 2 * BARRA, 10 * BARRA
    queda, tres = 18 * BARRA, 20 * BARRA
    coda = tres + 8 * BARRA
    a.fim = coda + 2 * BARRA
    a.faixa("MELODY", "xylophone", "Xilofone", nivel=2, reverb=0.2)
    fagote = a.faixa("COUNTER", "bassoon", "Fagote", nivel=1, pan=0.25, reverb=0.2)
    sinos = a.faixa("COUNTER", "tubular-bells", "Sinos da torre", nivel=-2, pan=-0.4, reverb=0.45)
    marimba = a.faixa("ARPEGGIO", "marimba", "Marimba", nivel=2, pan=-0.2, reverb=0.18)
    pizz = a.faixa("HARMONY", "pizzicato", "Pizzicato", nivel=1, pan=0.2, reverb=0.2)
    trompas = a.faixa("PAD", "horn", "Trompas", nivel=5, pan=0.15, reverb=0.3)
    grave = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-1)
    obra = a.faixa("DRUMS", "kit-orchestra", "Martelos, caixa e bumbo", nivel=-3, reverb=0.2)

    canto = a.melodia(0, f.fim, um, transpoe=12) + a.melodia(0, f.fim, dois, transpoe=12) + a.melodia(0, f.fim, tres, transpoe=14)
    canto += a.melodia(f.compasso(7), f.fim, coda, transpoe=14)
    a.fermata(F(3))

    harmonia = a.acordes(progressao("C | G7", BARRA))
    harmonia += a.acordes(f.cifras(F(0), f.fim), um)
    harmonia += a.acordes(progressao("C | Am | Dm7 G7 | C | C | Am | Dm7 G7 | C", BARRA), dois)
    harmonia += a.acordes(progressao("C | A7", BARRA), queda)
    harmonia += a.acordes(progressao("D | D/F# | Em7 A7 | D | D | Bm | Em7 A7 | D", BARRA), tres)
    harmonia += a.acordes(progressao("Em7 A7 | D", BARRA), coda)
    ultimo = coda + BARRA

    grave.poe(toca(baixo("hino", harmonia, um, queda, (33, 48)), 0.6))
    grave.poe(toca(baixo("marcha", harmonia, tres, coda, (33, 48)), 1.0))
    grave.poe(baixo("hino", harmonia, coda, ultimo, (33, 48)) + [Som(ultimo, BARRA, 38)])
    contratempo = [(1, F(1, 3), 0), (3, F(1, 3), -2)]
    pizz.poe(sem_choques(acordes("hino", harmonia, F(0), dois, (60, 72), canto, ritmo=contratempo), canto))
    pizz.poe(sem_choques(acordes("hino", harmonia, dois, queda, (60, 72), canto, ritmo=contratempo), canto), forca=-2)
    pizz.poe(sem_choques(acordes("hino", harmonia, tres, coda, (60, 74), canto, ritmo=[(F(k) + MEIA, F(1, 3), -k % 2) for k in range(4)]), canto))
    marimba.poe(sem_choques(dedilhado("hino", harmonia, dois, queda, (55, 74), canto, ANDAIME), canto))
    marimba.poe(sem_choques(dedilhado("hino", harmonia, tres, coda, (57, 76), canto, ANDAIME), canto), forca=2)
    marimba.poe(dedilhado("hino", harmonia, coda, ultimo, (57, 74), canto, ANDAIME), forca=-4)

    fagote.poe(frase("60:1 55:1 52:1 48:1  50:1 53:1 55:1 59:1", F(0)))  # sobe até a nota em que a melodia entra
    fagote.poe(frase(f"{FAGOTE} 52:1 48:2", dois))
    # aqui o segundo compasso é Ré com Fá sustenido, e não Lá menor: o fagote entra pela quinta
    fagote.poe(frase(f"{FAGOTE.replace('57:2 60:1', '55:2 60:1')} 52:1 48:3", tres), transpoe=2)
    fagote.poe(frase("55:2 57:2 50:4", coda))
    trompas.poe(sem_choques(camada(harmonia, tres, ultimo, (54, 69)), canto) + [Som(ultimo, BARRA, n) for n in (57, 62, 66)])

    # a queda: escada de tábuas, do agudo ao grave, e a poeira baixando
    tabuas = [84, 83, 81, 79, 77, 76, 74, 72, 71, 69, 67, 65, 64, 62, 60, 55]
    marimba.poe([Som(queda + F(k, 4), F(3, 8), n, 4 - k // 3) for k, n in enumerate(tabuas)] + [Som(queda + BARRA, F(1), n, 0) for n in (45, 57)])
    fagote.poe(frase("60:1/2 59:1/2 57:1/2 55:1/2 53:1/2 52:1/2 50:1/2 47:1/2 45:2", queda, 2))
    grave.poe([Som(queda, F(1), 36, 4), Som(queda + BARRA, F(3), 33, 6)])
    obra.poe([Som(queda, F(1), PRATO, 0), Som(queda, F(1), BUMBO, 4), Som(queda + BARRA, F(1), BUMBO, 8), Som(queda + BARRA, F(1), PRATO, -8)])
    obra.poe([Som(queda + F(k, 2), QUARTO, TOM_GRAVE, -8 + k) for k in range(2, 8)])
    pizz.poe([Som(queda + BARRA + 2 + k, F(1, 3), n, 2 * k) for k in range(2) for n in (61, 64, 67)])

    # sinos: as horas na introdução, na poeira da queda, nos pilares da última volta e no fim
    sinos.poe([Som(F(0), BARRA, 72, 2), Som(BARRA, BARRA, 67, 0)])
    sinos.poe([Som(dois - BARRA, BARRA, 60, -4), Som(queda + BARRA + 1, F(3), 69, 4)])
    sinos.poe([Som(tres + 2 * k * BARRA, 2 * BARRA, n, 0) for k, n in enumerate((74, 69, 74, 69))])
    sinos.poe([Som(coda, BARRA, 76, 0), Som(ultimo, BARRA, 62, 4)])

    # a obra: martelos na segunda volta, desfile na terceira
    obra.poe([Som(um + k * BARRA + q, QUARTO, BLOCO, -8) for k in range(4, 8) for q in (F(1), F(3))])
    for k in range(8):
        t = dois + k * BARRA
        obra.poe([Som(t + q, QUARTO, BLOCO, x) for q, x in ((F(1), 2), (F(3, 2), -4), (F(3), 2), *([(F(7, 2), -4)] if k % 2 else []))])
        obra.poe([Som(t, MEIA, BUMBO, -6), *([Som(t + 2, F(1), TRIANGULO, -4)] if k % 2 else [])])
    obra.poe([Som(tres - 2 + F(k, 4), QUARTO, CAIXA, -14 + 2 * k) for k in range(8)])
    for k in range(8):
        t = tres + k * BARRA
        obra.poe([Som(t + q, MEIA, BUMBO, 2) for q in (0, 2)])
        obra.poe([Som(t + F(q, 4), QUARTO, CAIXA, x) for q, x in ((4, 0), (6, -10), (7, -8), (12, 0), *(((14, -6), (15, -4)) if k % 4 == 3 else ()))])
    obra.poe([Som(tres, F(2), PRATO, 0), Som(tres + 4 * BARRA, F(2), PRATO, -4), Som(ultimo, F(3), PRATO, 0), Som(ultimo, F(1), BUMBO, 4)])

    marimba.poe([Som(ultimo + F(k, 8), F(3), n, -k) for k, n in enumerate((50, 57, 62, 66, 69))])
    pizz.poe([Som(ultimo, F(1), n, 4) for n in (62, 66, 69)])

    a.secao(0, "INTRO", "O relógio da torre")
    a.secao(um, "A", "A ponte vai cair")
    a.secao(dois, "A", "Martelos e madeira")
    a.secao(queda, "BREAK", "Caiu!")
    a.secao(tres, "B", "Ponte de ferro, um tom acima")
    a.secao(coda, "OUTRO", "A torre dá a hora")
    a.tom(tres, 2, False)
    a.dinamica((0, 64), (um, 68), (dois - 1, 72), (dois, 76), (queda - 1, 82), (queda, 96), (queda + 4, 84), (queda + 5, 66), (tres, 92), (coda - 1, 98),
               (coda, 90), (a.fim, 80))
    for t in (um, dois, tres):
        for k in range(4):
            a.frase(t + 8 * k, t + 8 * k + 8, 7)
    a.respira(queda, 0.85)
    a.andamento(queda + BARRA, 112)
    a.andamento(tres, 128)
    a.desliza(coda, ultimo, 88)
    return a
