"""Fui no Tororó, para flauta, clarinete, marimba, violão, cavaquinho, contrabaixo e percussão de roda. Duas voltas de três cantigas emendadas.

A melodia vem da fonte; o acompanhamento é deste arranjo. A fonte pinga na marimba, a estrofe anda em ciranda e o "pezinho" corre em baião.
Na segunda volta mudam a harmonia e o andamento, e o clarinete canta a segunda voz.
A segunda estrofe do livro ficou de fora: em "gente" ele diverge das outras edições (veja o fonte.json).
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, progressao
from levadas import GANZA, PANDEIRO, SURDO, TRIANGULO_MUDO, acordes, baixo, contracanto, dedilhado, percussao, segunda_voz, sem_choques

BARRA = F(2)
DO_MAIOR = [0, 2, 4, 5, 7, 9, 11]
GOTAS = [(F(0), F(1), 0, 2), (F(3, 4), F(1), 2, -4), (F(3, 2), F(1, 2), 3, -2)]  # os pingos da fonte: 3 + 3 + 2


def monta() -> Arranjo:
    f = Fonte("076-fui-no-tororo")
    a = Arranjo(76, "fui-no-tororo", "Fui no Tororó", "Fui no Tororó (Brazilian ring song)", "brasil-infantil", tom=(0, False), formula=(2, 4), bpm=106,
                fonte=f, pais=("Brasil", "Brazil"),
                curiosidade="Villa-Lobos usou a cantiga em várias obras. Numa delas, de 1921, ela aparece na peça \"A Baratinha de Papel\".",
                curiosidade_en="Villa-Lobos used this song in several works. In one from 1921, it appears in \"A Baratinha de Papel\" (The Little Paper Cockroach).")
    um, dois = 2 * BARRA, 26 * BARRA
    eco = dois + 24 * BARRA
    ultimo = eco + 2 * BARRA
    a.fim = ultimo + BARRA
    a.faixa("MELODY", "flute", "Flauta", nivel=1, reverb=0.2)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinete", nivel=0, pan=0.25, reverb=0.2)
    marimba = a.faixa("ARPEGGIO", "marimba", "Marimba", nivel=1, pan=-0.2, reverb=0.25)
    violao = a.faixa("ARPEGGIO", "guitar", "Violão", nivel=1, pan=0.2, reverb=0.15)
    cavaco = a.faixa("HARMONY", "ukulele", "Cavaquinho", nivel=0, pan=-0.35, reverb=0.15)
    grave = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-2, reverb=0.1)
    roda = a.faixa("DRUMS", "kit-brazil", "Surdo, ganzá, pandeiro e triângulo", nivel=-3, reverb=0.15)

    def volta(t: F) -> list[Som]:
        """A estrofe até "deixei" e, na anacruse seguinte, o refrão e o "pezinho" de uma vez."""
        return (a.melodia(f.compasso(1), f.compasso(8) + 1, t, transpoe=12)
                + a.melodia(f.compasso(26), f.fim, t + 8 * BARRA - 1, transpoe=12))

    primeira, segunda = volta(um), volta(dois)
    final = a.melodia(f.compasso(41), f.fim, eco + BARRA, transpoe=12)
    a.fermata(F(2))
    canto = primeira + segunda + final

    simples = "C | Am | F | Dm | Dm | G7 | G7 | C | C | G7 | F G7 | C | C F | G7 | G7 | C | C F | G7 | G7 | C | C F | G7 | G7 | C"
    colorida = ("C | Am7 | F A7 | Dm | Dm7 | G7 | Em7 G7 | C C7 | C Am7 | Dm7 G7 | F G7 | Em7 Am7 | Am7 Dm7 | G7 | Dm7 G7 | C G7 | "
                "C F | Dm7 G7 | G7 | C | Am7 Dm7 | G7 | Dm7 G7 | C")
    harmonia = a.acordes(progressao("C | G7", BARRA))
    harmonia += a.acordes(progressao(simples, BARRA), um)
    harmonia += a.acordes(progressao(colorida, BARRA), dois)
    harmonia += a.acordes(progressao("F | G7 | C", BARRA), eco)

    refrao1, vivo1, refrao2, vivo2 = um + 8 * BARRA, um + 16 * BARRA, dois + 8 * BARRA, dois + 16 * BARRA

    # a fonte pinga na introdução, na primeira estrofe e no eco
    for de, ate in ((F(0), refrao1), (dois, refrao2), (eco, ultimo)):
        marimba.poe(sem_choques(dedilhado("ciranda", harmonia, de, ate, (55, 76), canto, GOTAS), canto))
    for de, ate, levada in ((um + 4 * BARRA, vivo1, "ciranda"), (vivo1, dois, "baiao"), (dois, vivo2, "ciranda"), (vivo2, eco, "baiao")):
        violao.poe(sem_choques(dedilhado(levada, harmonia, de, ate, (48, 67), canto), canto))
    for de, ate, levada in ((vivo1, dois, "baiao"), (refrao2, vivo2, "ciranda"), (vivo2, eco, "baiao")):
        cavaco.poe(sem_choques(acordes(levada, harmonia, de, ate, (60, 76), canto), canto))
    for de, ate, levada in ((um + 4 * BARRA, vivo1, "ciranda"), (vivo1, dois, "baiao"), (dois, vivo2, "ciranda"), (vivo2, eco, "baiao")):
        grave.poe(baixo(levada, harmonia, de, ate, (33, 50)))

    # clarinete: notas longas no primeiro refrão, segunda voz na volta inteira
    clarinete.poe(contracanto(harmonia, refrao1, vivo1, (57, 69), canto))
    clarinete.poe(segunda_voz([s for s in segunda if s.inicio < vivo2 - 1], harmonia, DO_MAIOR))
    clarinete.poe(sem_choques(segunda_voz([s for s in segunda if s.inicio >= vivo2 - 1], harmonia, DO_MAIOR, 8), canto))

    roda.poe(percussao("ciranda", um + 4 * BARRA, refrao1, pecas={GANZA}))
    roda.poe(percussao("ciranda", refrao1, vivo1, 8, pecas={SURDO, GANZA}))
    roda.poe(percussao("baiao", vivo1, dois, 8))
    roda.poe(percussao("ciranda", dois, refrao2, 8, pecas={SURDO, GANZA}))
    roda.poe(percussao("ciranda", refrao2, vivo2, 8))
    roda.poe(percussao("baiao", vivo2, eco, 8, forca=2))
    # pés da roda: "tire o seu pezinho"
    roda.poe([Som(t + k * BARRA + x, F(1, 4), PANDEIRO, y) for t in (vivo1, vivo2) for k in range(8) for x, y in ((F(1, 2), -8), (F(3, 2), -2))])
    roda.poe([Som(eco + k * F(1, 2), F(1, 4), TRIANGULO_MUDO, -6 - 2 * k) for k in range(4)])

    # acorde final, de baixo para cima, e a última gota
    grave.poe([Som(eco, F(2), 41), Som(eco + BARRA, F(2), 43), Som(ultimo, BARRA, 36, 2)])
    violao.poe([Som(ultimo + F(k, 16), BARRA - F(k, 16), n, 2) for k, n in enumerate((48, 55, 60, 64))])
    clarinete.poe([Som(ultimo, BARRA, 64)])
    marimba.poe([Som(ultimo + F(1, 2) + F(k, 4), F(1), n, -2 * k) for k, n in enumerate((67, 76, 84))])
    roda.poe([Som(ultimo, F(1, 2), SURDO, 2)])

    a.secao(0, "INTRO", "A fonte pinga")
    a.secao(um, "A", "Fui no Tororó")
    a.secao(refrao1, "B", "O refrão na roda")
    a.secao(vivo1, "C", "O pezinho, em baião")
    a.secao(dois, "A", "Segunda volta, a duas vozes")
    a.secao(refrao2, "B", "A roda inteira")
    a.secao(vivo2, "C", "O pezinho, mais depressa")
    a.secao(eco, "OUTRO", "A última gota")
    a.dinamica((0, 58), (um, 68), (refrao1, 74), (vivo1 - 1, 78), (vivo1, 84), (dois - 1, 86), (dois, 76), (refrao2, 84), (vivo2 - 1, 88), (vivo2, 92), (eco - 1, 98),
               (eco, 76), (a.fim, 58))
    for t in (um, dois):
        for de, ate in ((0, 7), (7, 15), (15, 23), (23, 31), (31, 39), (39, 48)):
            a.frase(t + de, t + ate, 7)
    a.andamento(vivo1 - 1, 126)
    a.respira(dois, 0.86)
    a.andamento(dois, 110)
    a.andamento(vivo2 - 1, 132)
    a.andamento(eco, 104)
    a.desliza(eco, ultimo, 76)
    return a
