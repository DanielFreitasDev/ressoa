"""Sakura Sakura, com a harpa no papel do koto, flauta, kalimba, violoncelo e tímpano no papel do taiko.

A fonte só tem a melodia. O acompanhamento é deste arranjo e usa as cinco notas da escala (Mi, Fá, Lá, Si, Dó) e um bordão de
quintas vazias: Lá, Mi, Fá e, uma vez no fim de cada volta, Ré.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, corta, progressao

BARRA = F(4)
#          c. 1      2       3    4      5    6    7    8      9    10   11      12      13      14
BORDAO = "A5 E5 | A5 E5 | A5 | A5 F5 | A5 | E5 | A5 | A5 F5 | A5 | E5 | A5 E5 | A5 E5 | A5 D5 | D5 A5"
GRAVE = {9: 33, 4: 40, 5: 41, 2: 38}  # a raiz de cada bordão no contrabaixo
QUINTA = {9: (57, 64), 4: (52, 59), 5: (53, 60), 2: (50, 57)}  # e a quinta vazia das cordas
ONDA = {9: (57, 64, 69, 64), 4: (59, 64, 71, 64), 5: (60, 65, 69, 65), 2: (57, 62, 69, 62)}  # o balanço da kalimba


def monta() -> Arranjo:
    f = Fonte("120-sakura")
    a = Arranjo(120, "sakura", "Sakura Sakura", "Sakura Sakura (Cherry Blossoms)", "mundo", tom=(9, True), formula=(4, 4), bpm=66, fonte=f,
                ano="1888", pais=("Japão", "Japan"),
                curiosidade="Não é tão antiga quanto parece: era canção das cidades no período Edo e foi publicada em 1888 para alunos "
                            "de koto.",
                curiosidade_en="It is not as ancient as it seems: it was a city song of the Edo period, and it was published in 1888 for "
                               "koto students.")
    c = f.compasso
    petalas = 14 * BARRA
    segunda = petalas + 2 * BARRA  # volta sem os c. 1-2
    taiko = segunda + 12 * BARRA
    terceira = taiko + 2 * BARRA  # c. 1-10
    adeus = terceira + 10 * BARRA  # c. 11-14
    ultimo = adeus + 4 * BARRA
    a.fim = ultimo + BARRA

    a.faixa("MELODY", "harp", "Koto (harpa)", nivel=4, reverb=0.35)
    flauta = a.faixa("COUNTER", "flute", "Flauta", nivel=-1, pan=-0.2, reverb=0.45)
    celo = a.faixa("COUNTER", "cello", "Violoncelo", nivel=-1, pan=0.2, reverb=0.35)
    kalimba = a.faixa("ARPEGGIO", "kalimba", "Kalimba", nivel=3, pan=0.35, reverb=0.4)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas, bordão", nivel=2, reverb=0.5)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-3, reverb=0.3)
    tambor = a.faixa("SUB", "timpani", "Taiko (tímpano)", nivel=-4, reverb=0.4)

    um = a.melodia(c(1), f.fim, F(0))
    dois = a.melodia(c(3), f.fim, segunda, transpoe=12)
    tres = a.melodia(c(1), c(11), terceira, transpoe=12)
    quatro = a.melodia(c(11), f.fim, adeus)
    a.fermata(F(6))

    harmonia = a.acordes(progressao(BORDAO, BARRA))
    harmonia += a.acordes(progressao("A5 | A5", BARRA), petalas)
    volta = progressao(BORDAO, BARRA)
    harmonia += a.acordes([(t - 2 * BARRA + segunda, x) for t, x in volta if t >= 2 * BARRA])
    harmonia += a.acordes(progressao("E5 | E5", BARRA), taiko)
    harmonia += a.acordes([(t + terceira, x) for t, x in volta if t < 10 * BARRA])
    harmonia += a.acordes([(t - 10 * BARRA + adeus, x) for t, x in volta if t >= 10 * BARRA])
    harmonia += a.acordes(progressao("A5", BARRA), ultimo)
    trocas = [(t, x.raiz, (harmonia[k + 1][0] if k + 1 < len(harmonia) else a.fim) - t) for k, (t, x) in enumerate(harmonia)]

    # bordão: o contrabaixo entra no c. 3 e as cordas no c. 7; na despedida o koto fica só com o contrabaixo
    for t, raiz, dura in trocas:
        if t >= 2 * BARRA:
            baixo.poe([Som(t, dura, GRAVE[raiz])])
        if 6 * BARRA <= t < adeus:
            cordas.poe([Som(t, dura, n) for n in QUINTA[raiz]])
    cordas.poe([Som(ultimo, BARRA, n) for n in QUINTA[9]])

    # ecos: na pausa do canto, a kalimba repete uma oitava acima o que o koto acabou de tocar
    for canto, base in ((um, F(0)), (quatro, adeus)):
        for k in (1, 3, 5, 7, 9) if base == 0 else (1,):  # compassos que acabam em pausa, contados de zero
            fala = [s for s in canto if base + k * BARRA + 1 <= s.inicio < base + (k + 1) * BARRA][-3:]
            for j, s in enumerate(fala):
                kalimba.poe([Som(base + k * BARRA + 3 + F(j, 4), F(1, 4) if j < len(fala) - 1 else F(1), s.altura + 12, 6 - 2 * j)])
    # pétalas: a escala inteira caindo
    for j, n in enumerate((88, 84, 83, 81, 77, 76, 72, 71, 69, 72, 71, 69, 65, 64)):
        kalimba.poe([Som(petalas + F(j, 2), F(1, 2) if j < 13 else F(3, 2), n, 12 - j)])
    # balanço da segunda volta em colcheias; na terceira, em semicolcheias nos tempos em que o canto segura a nota
    for t, raiz, dura in trocas:
        if segunda <= t < taiko:
            kalimba.poe([Som(t + F(j, 2), F(1, 2), ONDA[raiz][j % 4], 0 if j % 4 == 0 else -5) for j in range(int(dura * 2))])
        if terceira <= t < adeus:
            kalimba.poe([Som(t + F(j, 4), F(1, 4), ONDA[raiz][j % 4], 2 if j % 4 == 0 else -6) for j in range(int(dura * 4))])

    # a flauta dobra a segunda volta uma frase sim, outra não, e canta a terceira inteira; o violoncelo vem uma oitava abaixo
    for de, ate in ((0, 2), (4, 6), (8, 12)):
        flauta.poe(corta(dois, segunda + de * BARRA, segunda + ate * BARRA))
    celo.poe(corta(dois, segunda + 2 * BARRA, segunda + 4 * BARRA), transpoe=-12)
    celo.poe(corta(dois, segunda + 6 * BARRA, segunda + 8 * BARRA), transpoe=-12)
    flauta.poe(tres, forca=4)
    celo.poe(tres, transpoe=-12, forca=4)
    flauta.poe([Som(ultimo - 2, F(5), 76, -8)])

    # taiko: batidas cada vez mais juntas, até o rufo que abre a terceira volta
    batidas = [F(x).limit_denominator(16) for x in (0, 1.5, 2.75, 3.75, 4.5, 5, 5.5, 5.875)] + [F(25 + k, 4) for k in range(7)]
    tambor.poe([Som(taiko + t, F(1, 4), 45, -18 + 2 * k) for k, t in enumerate(batidas)])
    for k in range(10):
        t = terceira + k * BARRA
        tambor.poe([Som(t, F(1), 45 if k not in (5, 9) else 40, 8), Som(t + F(5, 2), F(1, 2), 45 if k not in (5, 9) else 40, -8)])
        tambor.poe([Som(t + 3, F(1), 45 if k not in (5, 9) else 40, 0)])
    tambor.poe([Som(ultimo, F(2), 45, -10)])
    for j, n in enumerate((69, 76, 81, 83, 88)):
        kalimba.poe([Som(ultimo + 1 + F(j, 4), F(3) - F(j, 4), n, 4 - 2 * j)])

    a.secao(0, "A", "O koto sozinho")
    a.secao(6 * BARRA, "A", "Chega o bordão")
    a.secao(petalas, "BREAK", "Caem as pétalas")
    a.secao(segunda, "A", "A flauta responde")
    a.secao(taiko, "BUILD", "O taiko chama")
    a.secao(terceira, "DROP", "Cerejeiras em flor")
    a.secao(adeus, "OUTRO", "O koto se despede")
    a.dinamica((0, 66), (8, 70), (18, 76), (24, 66), (32, 72), (40, 64), (petalas, 58), (segunda, 72), (segunda + 8, 80), (segunda + 16, 74),
               (segunda + 32, 84), (taiko, 76), (terceira - F(1, 4), 100), (terceira, 100), (terceira + 16, 108), (terceira + 32, 104), (adeus, 74),
               (adeus, 72), (ultimo, 56), (a.fim, 52))
    for base, compassos in ((F(0), 14), (segunda, 12), (terceira, 10), (adeus, 4)):
        for k in range(0, compassos, 2):
            a.frase(base + k * BARRA, base + (k + 2) * BARRA, 8)
    for t in (8, 24, 40):
        a.respira(F(t), 0.88)
    a.respira(petalas, 0.8, F(2))
    a.andamento(segunda, 69)
    a.andamento(terceira, 72)
    a.respira(adeus, 0.7, F(3, 2))
    a.andamento(adeus, 63)
    a.desliza(adeus + 2 * BARRA, ultimo, 46)
    a.acorde_final(4.8)
    return a
