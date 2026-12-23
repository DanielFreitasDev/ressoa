"""Escravos de Jó, para marimba, kalimba, xilofone, saxofone, contrabaixo e percussão de mão. O jogo acelera a cada rodada.

A melodia e a harmonia da primeira rodada vêm da fonte. O bloco de madeira é a pedrinha: bate no tempo, para no "tira" e responde no "bota".
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, progressao
from levadas import AGOGO_AGUDO, AGOGO_GRAVE, BLOCO, RECO, SURDO, acordes, contracanto, dedilhado, segunda_voz, sem_choques

BARRA = F(2)
RODADA = 18 * BARRA  # 17 compassos de canto e um de respiro, em que as pedrinhas voltam ao lugar
TOM = 10  # a fonte está em Dó; em Si bemol a marimba fica no registro mais redondo
SI_BEMOL_MAIOR = [10, 0, 2, 3, 5, 7, 9]
PALMA, CONGA_ABAFADA, CONGA, CONGA_GRAVE = 39, 62, 63, 64
GUERREIROS = "F C | F C | F G7 | C"
SIMPLES = f"C | C | G7 | C | C | C | C | C G7 | C | {GUERREIROS} | {GUERREIROS} | C"
SEGREDO = "Am | Em | Dm7 G7 | C | C | A7 | C7 | F7M G7 | C | F C/E | F C/E | F G7 | Am | F C/E | Dm7 C/E | F G7 | C | C"


def pedrinhas(t: F, compassos: range, forca: int = 0) -> list[Som]:
    """A pedra bate em cada tempo; no "tira, bota" só no "bota"; no "zigue, zigue, zá" em cada colcheia."""
    saida = []
    for c in compassos:
        if c in (4, 5):
            quando = [F(1)]
        elif c in (6, 8):
            quando = [F(0)]
        elif c in (11, 15):
            quando = [F(k, 2) for k in range(4)]
        else:
            quando = [F(0), F(1)]
        saida += [Som(t + c * BARRA + q, F(1, 4), BLOCO, forca + (4 if q == 0 or c in (4, 5) else -2)) for q in quando]
    return saida


def atabaques(de: F, compassos: int, forca: int = 0) -> list[Som]:
    toques = [(0, CONGA_GRAVE, 2), (F(1, 2), CONGA_ABAFADA, -10), (F(3, 4), CONGA, 0), (F(1), CONGA_ABAFADA, -8), (F(5, 4), CONGA_ABAFADA, -12),
              (F(3, 2), CONGA, 2), (F(7, 4), CONGA, -4)]
    return [Som(de + c * BARRA + q, F(1, 4), p, x + forca) for c in range(compassos) for q, p, x in toques]


def ziguezague(t: F, forca: int = 0) -> list[Som]:
    return [Som(t + F(k, 2), F(1, 2), RECO, forca - 2 * (k % 2)) for k in range(4)]


def monta() -> Arranjo:
    f = Fonte("069-escravos-de-jo")
    a = Arranjo(69, "escravos-de-jo", "Escravos de Jó", "Escravos de Jó (Job's Slaves, a stone-passing game)", "brasil-infantil",
                tom=(10, False), formula=(2, 4), bpm=101, fonte=f,
                pais=("Brasil", "Brazil"),
                curiosidade="Villa-Lobos harmonizou esta cantiga no seu Guia Prático, nos anos 1930.",
                curiosidade_en="Villa-Lobos harmonized this song in his Guia Prático (Practical Guide), in the 1930s.")
    um = 4 * BARRA
    dois = um + RODADA
    corrida = dois + RODADA
    zas = corrida + 8 * BARRA
    ultimo = zas + BARRA
    a.fim = zas + 4 * BARRA
    a.faixa("MELODY", "marimba", "Marimba", reverb=0.2)
    saxofone = a.faixa("COUNTER", "saxophone", "Saxofone", nivel=-3, pan=0.25, reverb=0.22)
    xilofone = a.faixa("COUNTER", "xylophone", "Xilofone", nivel=-4, pan=-0.35, reverb=0.2)
    kalimba = a.faixa("ARPEGGIO", "kalimba", "Kalimba", nivel=5, pan=0.35, reverb=0.25)
    violao = a.faixa("HARMONY", "guitar", "Violão", nivel=2, pan=-0.2)
    grave = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=0)
    maos = a.faixa("DRUMS", "kit-brazil", "Pedrinhas, atabaques, palmas e reco-reco", nivel=-2)

    inteira = (F(8), F(85, 2))  # da anacruse "Os es-" ao último "zá"
    rodada_1 = a.melodia(*inteira, um - 1, transpoe=TOM)
    rodada_2 = a.melodia(*inteira, dois - 1, transpoe=TOM)
    guerreiros = a.melodia(F(53, 2), F(85, 2), corrida - F(1, 2), transpoe=TOM)
    final = a.melodia(39, F(85, 2), zas, transpoe=TOM)
    a.fermata(F(4))
    tudo = rodada_1 + rodada_2 + guerreiros + final

    def em_si_bemol(texto: str) -> list:
        return [(t, c.transpoe(TOM)) for t, c in progressao(texto, BARRA)]

    harmonia = a.acordes(em_si_bemol("C | C | G7 | C"))
    harmonia += a.acordes(em_si_bemol(SIMPLES), um) + a.acordes(em_si_bemol(SEGREDO), dois)
    harmonia += a.acordes(em_si_bemol(f"{GUERREIROS} | {GUERREIROS}"), corrida) + a.acordes(em_si_bemol("F G7 | C | C | C"), zas)

    # roda da kalimba, em colcheias; na segunda rodada, semicolcheias de caixinha
    colcheias = [(F(k, 2), F(1), i, x) for k, (i, x) in enumerate([(0, 2), (2, -3), (1, 0), (3, -3)])]
    miudas = [(F(k, 4), F(1, 2), i, 2 if k % 4 == 0 else -4) for k, i in enumerate([0, 2, 3, 2, 1, 2, 3, 2])]
    guerra_1, guerra_2 = um + 9 * BARRA, dois + 9 * BARRA
    kalimba.poe(sem_choques(dedilhado("ciranda", harmonia, F(0), dois, (57, 74), tudo, colcheias), tudo))
    kalimba.poe(sem_choques(dedilhado("ciranda", harmonia, dois, corrida, (57, 74), tudo, miudas), tudo))
    kalimba.poe(sem_choques(dedilhado("ciranda", harmonia, corrida, ultimo, (57, 74), tudo, miudas), tudo))

    def pisa(de: F, ate: F) -> list[Som]:
        """Contrabaixo: fundamental e quinta, com um empurrão antes da barra."""
        saida, t = [], de
        while t < ate:
            for q, dura in ((F(0), F(3, 4)), (F(1), F(3, 4))):
                acorde = [c for quando, c in harmonia if quando <= t + q][-1]
                troca = any(quando == t + q for quando, _ in harmonia)
                raiz = 34 + (acorde.grave - 10) % 12  # de Si bemol a Lá
                saida.append(Som(t + q, dura, raiz if q == 0 or troca else raiz + 7 if raiz + 7 <= 46 else raiz - 5, 0 if q == 0 else -4))
            t += BARRA
        return saida

    grave.poe(pisa(um, dois) + pisa(dois, corrida) + pisa(corrida, ultimo))
    batida = [(F(1, 2), F(1, 4), 0), (F(3, 4), F(1, 4), -6), (F(3, 2), F(1, 4), 0)]

    def raspa(de: F, ate: F, forca: int = 0) -> None:
        violao.poe(sem_choques(acordes("ciranda", harmonia, de, ate, (53, 70), tudo, 3, batida), tudo), forca=forca)

    # primeira rodada: aprende o jogo
    maos.poe(pedrinhas(F(0), range(0, 4)))
    maos.poe(pedrinhas(um, range(17)))
    maos.poe(atabaques(guerra_1, 8))
    raspa(guerra_1, dois)
    for c in (11, 15):
        maos.poe(ziguezague(um + c * BARRA))
    # respiro: as pedras voltam ao lugar
    maos.poe([Som(dois - BARRA + F(k, 2), F(1, 4), AGOGO_AGUDO if k in (0, 1) else AGOGO_GRAVE, -2) for k in range(3)])

    # segunda rodada: em segredo, e vai crescendo
    maos.poe(pedrinhas(dois, range(17), -6))
    maos.poe([Som(dois + c * BARRA + 1, F(1, 4), PALMA, 0) for c in (4, 5)])
    saxofone.poe(contracanto(harmonia, dois, dois + 9 * BARRA, (55, 69), rodada_2))
    maos.poe(atabaques(guerra_2, 9, 2))
    maos.poe([Som(guerra_2 + c * BARRA + q, F(1, 4), PALMA, -4) for c in range(8) for q in (F(1, 2), F(3, 2))])
    saxofone.poe(segunda_voz([s for s in rodada_2 if s.inicio >= guerra_2 - F(1, 2)], harmonia, SI_BEMOL_MAIOR, 4))
    raspa(guerra_2, corrida)
    for c in (11, 15):
        maos.poe(ziguezague(dois + c * BARRA))

    # corrida: só os guerreiros, cada vez mais depressa
    xilofone.poe(guerreiros, transpoe=12)
    saxofone.poe(segunda_voz(guerreiros, harmonia, SI_BEMOL_MAIOR, 4), forca=2)
    raspa(corrida, zas, 2)
    maos.poe(atabaques(corrida, 8, 4))
    maos.poe(pedrinhas(corrida - 9 * BARRA, range(9, 17), 2))
    maos.poe([Som(corrida + c * BARRA + q, F(1, 4), PALMA, 0) for c in range(8) for q in (F(1, 2), F(3, 2))])
    maos.poe([Som(corrida + c * BARRA, F(1, 4), SURDO, 4) for c in range(8)])
    for c in (2, 6):
        maos.poe(ziguezague(corrida + c * BARRA, 4))

    # "zigue, zigue, zá" bem devagar, e a última pedra
    xilofone.poe(final[:4], transpoe=12)
    maos.poe(ziguezague(zas, 2) + [Som(ultimo, F(1, 4), SURDO, 6), Som(ultimo, F(1, 4), PALMA, 4)])
    for faixa, ns in ((violao, (46, 53, 58, 62, 65)), (kalimba, (62, 65, 70, 74)), (grave, (34,)), (saxofone, (62,))):
        faixa.poe([Som(ultimo + (F(k, 12) if faixa in (violao, kalimba) else 0), F(4), n) for k, n in enumerate(ns)])
    xilofone.poe([Som(ultimo + 1 + F(k, 4), F(1, 2), n, -2 * k) for k, n in enumerate((82, 86, 89, 94))])
    fecho = ultimo + 2 * BARRA + 1
    maos.poe([Som(fecho - 1, F(1, 4), BLOCO, 0), Som(fecho - F(1, 2), F(1, 4), BLOCO, -4), Som(fecho, F(1, 4), BLOCO, 6)])
    for faixa, ns in ((violao, (46, 58, 62, 65)), (kalimba, (70, 74)), (grave, (34,)), (xilofone, (82,))):
        faixa.poe([Som(fecho, F(3, 4), n, 4) for n in ns])

    a.secao(0, "INTRO", "As pedrinhas na roda")
    a.secao(um, "A", "Jogavam caxangá")
    a.secao(guerra_1, "B", "Guerreiros com guerreiros")
    a.secao(dois, "A", "Segunda rodada, em segredo")
    a.secao(guerra_2, "B", "Todos batem palma")
    a.secao(corrida, "C", "Mais depressa")
    a.secao(zas, "OUTRO", "Zigue, zigue, zá")
    a.dinamica((0, 62), (um, 72), (guerra_1, 80), (dois - 2, 82), (dois - 1, 60), (dois + 16, 66), (guerra_2, 80), (corrida, 90), (zas, 100),
               (zas, 84), (ultimo, 78), (ultimo + 4, 64), (fecho, 76), (a.fim, 76))
    for t in (um, dois):
        for x, y in ((-1, 8), (8, F(35, 2)), (F(35, 2), F(51, 2)), (F(51, 2), 34)):
            a.frase(t + x, t + y, 7)
    a.frase(corrida - F(1, 2), corrida + F(15, 2), 6)
    a.frase(corrida + F(15, 2), zas, 6)
    a.andamento(dois - 1, 104)
    a.desliza(guerra_2, corrida, 126)
    a.desliza(corrida, zas, 134)
    a.andamento(zas, 112)
    a.desliza(zas, ultimo, 72)
    a.andamento(ultimo + 1, 104)
    a.andamento(a.fim - 1, 29)  # segura o golpe final
    a.acorde_final(2)
    return a
