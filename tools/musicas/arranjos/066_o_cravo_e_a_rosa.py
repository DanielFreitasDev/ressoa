"""O Cravo e a Rosa, valsa em quatro estrofes: a rosa é o violino, e o cravo é o violoncelo, com um cravo de teclas por perto.

Melodia e cifras vêm da fonte. As falas do violoncelo contam a história: briga, doença, serenata e casamento.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, move, progressao
from levadas import TRIANGULO, acordes, baixo, camada, dedilhado, segunda_voz, sem_choques

BARRA = F(3)
ESTROFE = 8 * BARRA
TOM = 9  # a fonte está em Dó; em Lá o violino canta na região das cordas soltas
LA_MAIOR = [9, 11, 1, 2, 4, 6, 8]
SIMPLES = "C | G7 | G7 | C | C7 | F | G7 | C"
DOENTE = "C/E | Dm7 | G7 | Em7 | Am7 | Dm7 | G7 | Am"
FESTA = "C | G7/D | G7 | C | C7/E | F | G7 | C"
# falas do violoncelo, em Dó: (altura ou None para pausa, duração)
BRIGA = [(None, 9), (60, 0.5), (59, 0.5), (57, 0.5), (55, 0.5), (52, 1), (None, 6), (None, 1), (55, 0.5), (57, 0.5), (59, 0.5), (55, 0.5),
         (48, 0.5), (52, 0.5), (55, 0.5), (52, 0.5), (48, 1)]
DOENCA = [(60, 2), (59, 1), (57, 2), (53, 1), (55, 1.5), (57, 0.5), (59, 1), (64, 2), (62, 1), (60, 1), (64, 1), (57, 1), (62, 2), (60, 1),
          (59, 1), (55, 1), (53, 1), (52, 1.5), (57, 1.5)]


def em_fila(t: F, notas: list[tuple], transpoe: int) -> list[Som]:
    """Notas uma depois da outra, a partir de `t`."""
    saida = []
    for altura, dura in notas:
        if altura is not None:
            saida.append(Som(t, F(dura), altura + transpoe))
        t += F(dura)
    return saida


def monta() -> Arranjo:
    f = Fonte("066-o-cravo-e-a-rosa")
    a = Arranjo(66, "o-cravo-e-a-rosa", "O Cravo e a Rosa", "O Cravo e a Rosa (The Carnation and the Rose)", "brasil-infantil",
                tom=(9, False), formula=(3, 4), bpm=128, fonte=f,
                pais=("Brasil", "Brazil"),
                curiosidade="Por volta de 1911, a cantiga já estava num livro de Alexina de Magalhães Pinto, com a melodia um pouco "
                            "diferente da de hoje.",
                curiosidade_en="Around 1911 the song was already in a book by Alexina de Magalhães Pinto, with a tune slightly different "
                               "from today's.")
    um = 4 * BARRA
    dois, tres, quatro = um + ESTROFE, um + 2 * ESTROFE, um + 3 * ESTROFE
    casados = um + 4 * ESTROFE
    ultimo = casados + BARRA
    a.fim = casados + 3 * BARRA
    a.faixa("MELODY", "violin", "Violino, a rosa", reverb=0.28)
    cello = a.faixa("COUNTER", "cello", "Violoncelo, o cravo", nivel=2, pan=0.25, reverb=0.28)
    cravo = a.faixa("ARPEGGIO", "harpsichord", "Cravo", nivel=-1, pan=-0.3, reverb=0.22)
    violao = a.faixa("ARPEGGIO", "guitar", "Violão da serenata", nivel=3, pan=-0.15, reverb=0.2)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas", nivel=2, reverb=0.35)
    grave = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-3, reverb=0.2)
    sinos = a.faixa("EFFECTS", "tubular-bells", "Sinos do casamento", nivel=-2, pan=0.4, reverb=0.4)
    triangulo = a.faixa("DRUMS", "kit-orchestra", "Triângulo", nivel=-12)

    # a anacruse "O" cai no terceiro tempo do compasso anterior
    canto_1 = a.melodia(0, 24, um - 1, transpoe=TOM)
    canto_2 = a.melodia(24, 48, dois - 1, transpoe=TOM)
    canto_3 = a.melodia(48, 72, tres - 1, transpoe=TOM)
    canto_4 = a.melodia(48, 72, quatro - 1, transpoe=TOM)
    final = a.melodia(66, 72, casados - 1, transpoe=TOM)
    a.fermata(F(5))
    tudo = canto_1 + canto_2 + canto_3 + canto_4 + final

    def em_la(texto: str) -> list:
        return [(t, c.transpoe(TOM)) for t, c in progressao(texto, BARRA)]

    harmonia = a.acordes(em_la("C | F | G7 | G7"))
    harmonia += a.acordes(em_la(SIMPLES), um) + a.acordes(em_la(DOENTE), dois)
    harmonia += a.acordes(em_la(SIMPLES), tres) + a.acordes(em_la(FESTA), quatro)
    harmonia += a.acordes(em_la("G7 | C | C"), casados)

    # cravo: colcheias quebradas; o violão assume na serenata e os dois se juntam na festa
    roda = [(F(k, 2), F(1, 2), i, x) for k, (i, x) in enumerate([(0, 3), (2, -4), (3, 0), (2, -4), (1, -1), (2, -5)])]
    cravo.poe(sem_choques(dedilhado("valsa", harmonia, F(0), dois, (55, 74), tudo, roda), tudo))
    solto = [(0, F(3), 0, 0), (1, F(2), 1, -4), (2, F(1), 2, -2)]
    cravo.poe(sem_choques(dedilhado("valsa", harmonia, dois, tres, (55, 72), tudo, solto), tudo))
    cravo.poe(sem_choques(dedilhado("valsa", harmonia, quatro, ultimo, (55, 74), tudo, roda), tudo))
    violao.poe(sem_choques(dedilhado("valsa", harmonia, tres, quatro, (50, 69), tudo), tudo))
    violao.poe(sem_choques(acordes("valsa", harmonia, quatro, ultimo, (52, 69), tudo), tudo))

    grave.poe(baixo("valsa", harmonia, um, ultimo, (33, 47)))
    cello.poe(em_fila(um, BRIGA, TOM - 12), forca=6)
    cello.poe(sem_choques(em_fila(dois, DOENCA, TOM - 12), tudo))
    cello.poe(segunda_voz([s for s in canto_3 + canto_4 + final if s.inicio < ultimo], harmonia, LA_MAIOR, 16))
    cordas.poe(sem_choques(camada(harmonia, dois, tres, (52, 67)), tudo), forca=-2)
    cordas.poe(sem_choques(camada(harmonia, quatro, ultimo, (55, 71)), tudo))
    sinos.poe([Som(quatro + BARRA * k, F(3), n) for k, n in enumerate((73, 71, 68, 69, 73, 74, 71, 69))])
    triangulo.poe([Som(quatro + BARRA * k, F(1), TRIANGULO) for k in range(8)])

    # sim: acorde largo e os sinos repicando
    grave.poe([Som(ultimo, F(6), 33)])
    cello.poe([Som(ultimo, F(6), 57)])
    cordas.poe([Som(ultimo, F(6), n) for n in (52, 61, 64)])
    arpejo = [Som(F(k, 4), F(6) - F(k, 4), n, -k) for k, n in enumerate((45, 52, 57, 61, 64, 69, 73, 76))]
    cravo.poe(move(arpejo, ultimo))
    violao.poe([Som(ultimo + F(k, 12), F(6), n) for k, n in enumerate((45, 52, 57, 61, 64))])
    sinos.poe([Som(ultimo + t, F(3), n, x) for t, n, x in ((0, 69, 0), (1, 76, -2), (2, 73, -4), (3, 69, -6))])

    a.secao(0, "INTRO", "O cravo abre o salão")
    a.secao(um, "A", "O cravo brigou com a rosa")
    a.secao(dois, "B", "O cravo ficou doente")
    a.secao(tres, "A", "A rosa fez serenata")
    a.secao(quatro, "C", "As flores fizeram festa")
    a.secao(casados, "OUTRO", "Eles vão se casar")
    a.dinamica((0, 62), (um, 74), (um + 14, 82), (dois - 2, 74), (dois, 56), (dois + 14, 66), (tres - 2, 54), (tres, 66), (tres + 14, 74),
               (quatro - 1, 80), (quatro, 86), (quatro + 14, 96), (casados - 1, 88), (casados - 1, 76), (ultimo, 66), (a.fim, 46))
    for t in (um, dois, tres, quatro):
        a.frase(t - 1, t + 11, 7)
        a.frase(t + 11, t + 23, 8)
    for t in (dois, tres, casados):
        a.respira(t - 1, 0.86, F(2))
    a.andamento(dois - 1, 114)
    a.andamento(tres - 1, 126)
    a.andamento(quatro - 1, 134)
    a.andamento(casados - 1, 112)
    a.desliza(casados - 1, ultimo, 80)
    return a
