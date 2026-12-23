"""Boi da Cara Preta, para vibrafone, violão, violoncelo, trompa, cordas e caixinha de música. Acalanto: tudo baixinho, balançando.

A melodia e a cifra vêm da fonte. Na segunda volta chegam as cordas e a caixinha, e a trompa é o boi, mugindo de longe.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, progressao
from levadas import baixo, camada, contracanto, dedilhado, sem_choques

BARRA = F(2)
VOLTA = 16 * BARRA
TOM = 5  # de Fá para Si bemol, o meio do vibrafone


def pousa(sons: list[Som], troca: F, altura: int) -> list[Som]:
    """Parte em duas a nota que atravessa `troca`: a segunda metade vai para `altura`."""
    k = next(i for i, s in enumerate(sons) if s.inicio < troca < s.fim)
    s = sons[k]
    return [*sons[:k], replace(s, duracao=troca - s.inicio), replace(s, inicio=troca, duracao=s.fim - troca, altura=altura), *sons[k + 1:]]


def monta() -> Arranjo:
    f = Fonte("077-boi-da-cara-preta")
    a = Arranjo(77, "boi-da-cara-preta", "Boi da Cara Preta", "Boi da Cara Preta (Brazilian lullaby)", "brasil-infantil",
                tom=(10, False), formula=(2, 4), bpm=80, fonte=f,
                pais=("Brasil", "Brazil"),
                curiosidade="Dorival Caymmi aproveitou o boi da cara preta em “Acalanto”, canção que fez para ninar a filha Nana.",
                curiosidade_en="The songwriter Dorival Caymmi borrowed the black-faced ox for “Acalanto”, the lullaby he wrote for his "
                               "daughter Nana.")
    um = 2 * BARRA
    dois = um + VOLTA
    eco = dois + VOLTA
    ultimo = eco + BARRA
    a.fim = eco + 3 * BARRA

    a.faixa("MELODY", "vibraphone", "Vibrafone", reverb=0.35)
    cello = a.faixa("COUNTER", "cello", "Violoncelo", nivel=-3, pan=0.25, reverb=0.3)
    trompa = a.faixa("COUNTER", "horn", "Trompa, o boi", nivel=-3, pan=-0.35, reverb=0.45)
    caixinha = a.faixa("COUNTER", "music-box", "Caixinha de música", nivel=-5, pan=0.3, reverb=0.35)
    violao = a.faixa("ARPEGGIO", "guitar", "Violão", nivel=5, pan=-0.15, reverb=0.25)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas", nivel=-1, reverb=0.4)
    grave = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-4, reverb=0.2)

    primeira = a.melodia(0, f.fim, um, transpoe=TOM)
    segunda = a.melodia(0, f.fim, dois, transpoe=TOM)
    canto = primeira + segunda + a.melodia(f.compasso(15), f.fim, eco, transpoe=TOM)
    a.fermata(F(4))

    escrita = [(t, c.transpoe(TOM)) for t, c in f.cifras(F(0), f.fim)]
    harmonia = a.acordes(progressao("Bb | F7", BARRA))
    harmonia += a.acordes(escrita, um)
    harmonia += a.acordes(escrita, dois)
    harmonia += a.acordes(progressao("F7 | Bb | Bb", BARRA), eco)

    # o balanço da rede: o polegar no tempo, os dedos indo e voltando
    balanco = [(F(0), F(2), 0, 2), (F(1, 2), F(3, 2), 2, -4), (F(1), F(1), 1, -1), (F(3, 2), F(1, 2), 2, -6)]
    violao.poe(sem_choques(dedilhado("toada", harmonia, F(0), ultimo, (48, 65), canto, balanco, BARRA), canto))
    # o fim da estrofe troca de acorde no meio do compasso (na fonte, c. 16: baixo Dó e depois Fá), e as levadas só olham a barra
    fim_1, fim_2 = dois - 1, eco - 1
    grave.poe(pousa(pousa(baixo("hino", harmonia, um, ultimo, (34, 50)), fim_1, 34), fim_2, 46))
    cello.poe(pousa(contracanto(harmonia, um + 8 * BARRA, dois, (50, 62), primeira), fim_1, 53))
    cello.poe(pousa(contracanto(harmonia, dois, ultimo, (50, 62), canto), fim_2, 53))
    cordas.poe(sem_choques(camada(harmonia, dois, ultimo, (53, 68)), canto))
    # a caixinha só acompanha as notas que caem no tempo, uma oitava acima
    caixinha.poe([s for s in segunda if s.inicio % 1 == 0], transpoe=12)

    def muge(t: F, de: int, para: int) -> None:
        """Um mugido comprido, que cai no fim, quando o canto segura a nota."""
        trompa.poe([Som(t, F(5, 4), de, 2), Som(t + F(5, 4), F(3, 4), para, -6)])
    muge(BARRA, 53, 48)
    muge(um + 7 * BARRA, 50, 46)
    for compasso in (1, 7, 11):
        muge(dois + compasso * BARRA, *((50, 46) if compasso != 11 else (53, 50)))

    violao.poe([Som(ultimo + F(k, 4), a.fim - ultimo - F(k, 4), n, -k) for k, n in enumerate((46, 53, 58, 62, 65))])
    cordas.poe([Som(ultimo, a.fim - ultimo, n, -4) for n in (53, 58, 62)])
    grave.poe([Som(ultimo, a.fim - ultimo, 34, -2)])
    cello.poe([Som(ultimo, a.fim - ultimo, 53, -4)])
    trompa.poe([Som(ultimo + 1, F(2), 50, -6), Som(ultimo + 3, F(1), 46, -10)])
    caixinha.poe([Som(ultimo + 1 + F(k, 2), F(2), n, -2 * k) for k, n in enumerate((82, 86, 89))])

    a.secao(0, "INTRO", "A rede balança")
    a.secao(um, "A", "Boi, boi, boi")
    a.secao(um + 8 * BARRA, "B", "Entra o violoncelo")
    a.secao(dois, "A", "Segunda volta, com cordas e caixinha")
    a.secao(dois + 8 * BARRA, "B", "Quase dormindo")
    a.secao(eco, "OUTRO", "Dormiu")
    a.dinamica((0, 50), (um, 56), (um + 16, 60), (um + 22, 66), (dois - 2, 56), (dois, 60), (dois + 16, 66), (dois + 20, 72), (dois + 24, 62),
               (eco, 48), (a.fim, 38))
    for t in (um, dois):
        for x, y in ((0, 8), (8, 16), (16, 24), (24, 32)):
            a.frase(t + x, t + y, 8)
        a.respira(t + 16, 0.92)
        a.respira(t + 24, 0.94)
    a.respira(dois, 0.86)
    a.desliza(dois + 24, eco, 72)
    a.desliza(eco, ultimo, 54)
    return a
