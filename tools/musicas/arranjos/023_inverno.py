"""O Inverno, 1º movimento, para violino solo, cordas, cravo e órgão. Movimento inteiro.

As cordas são as da partitura e entram uma a uma, tremendo de frio. O contínuo se divide: o cravo pica o gelo nos
trechos de notas repetidas e o órgão segura os acordes onde a harmonia anda em cadeia.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, corta, progressao, toca
from levadas import acordes, camada


def c(k: int) -> F:
    return F(4 * (k - 1))


HARMONIA = """
Fm | % | Gm7b5/F | % | Edim | Fm | Bbm/F | F7 | G7/F | F#dim | Gsus4 G |
Cm | % | % | % | % | % | % | Db7M C7 | Fm Gb7M/F | F7/Eb Bbm/Db | Db7 C |
Fm Bbm7 | Eb7 Ab7M | Db Gm7b5 | C7 C7 Fm C/E |
Fm Gm7b5 Fm/Ab Fm/Ab | Fm/Ab | Bbm Eb7/G Eb7/G Eb7/G | Eb7/G Eb7/G Ab Fm | Bbm/F Bbm/F Bbm/F Bbm/F C7/E Cm/Eb Dm7b5 Bbm/Db | C7 |
C7 | Fm F7 | Bb G7 | Cm Bb7 | Eb Fm7/Ab | Bb Eb |
Eb | Bb7sus4/Eb Bb7/D | Eb Eb7 | Ab F7 | Bb Bb7 | Eb | Ab F7/A | Bb G7/B |
Cm Dm7b5 | Gm | Ab7M Dm7b5 | Eb Cm | Db7M Gm7b5 Ab Ab | Bb7 Eb Fm Fm | G7 Cm Db Db | C Fm C Fm | C7 Fm C Fm |
C Fm | Bbm7 Eb7 | Ab7M Db | Gm7b5 C7 | Fm Gm7b5/Bb | C7 Fm | Gm7b5/Bb C7 | Fm
""".replace("\n", " ")


def monta() -> Arranjo:
    f = Fonte("023-inverno")
    a = Arranjo(23, "inverno", "Inverno, 1º movimento", "Winter, 1st movement", "classicos", tom=(5, True), formula=(4, 4), bpm=104, fonte=f,
                compositor="Antonio Vivaldi", ano="1725",
                curiosidade="O soneto deste concerto fala de vento terrível, de pés batendo no chão e de dentes que rangem de frio.",
                curiosidade_en="The sonnet for this concerto describes a terrible wind, stamping feet and teeth chattering from the cold.")
    a.fim = c(64)
    mel = a.faixa("MELODY", "violin", "Violino solo", pan=-0.1, reverb=0.3)
    primeiro = a.faixa("COUNTER", "string-ensemble", "Violinos I", nivel=-3, pan=-0.4, reverb=0.3)
    segundo = a.faixa("HARMONY", "string-ensemble", "Violinos II", nivel=3, pan=0.4, reverb=0.3)
    violas = a.faixa("HARMONY", "viola", "Violas", nivel=3, pan=0.25, reverb=0.3)
    cravo = a.faixa("HARMONY", "harpsichord", "Cravo", nivel=0, pan=-0.2, reverb=0.25)
    orgao = a.faixa("PAD", "pipe-organ", "Órgão", nivel=-2, reverb=0.4)
    baixo = a.faixa("BASS", "cello", "Violoncelos", nivel=-1, pan=0.1, reverb=0.25)
    fundo = a.faixa("SUB", "double-bass", "Contrabaixo", nivel=-7, reverb=0.25)

    a.melodia(F(0), a.fim, F(0))
    a.corrige(c(48), 86, "falta o bequadro na fonte: na cadeia de retardos (c. 47-50) a nota aguda atravessa a barra parada; "
                         "a segunda fonte tem Ré natural aqui e nos segundos violinos")
    # o tremor do gelo: as colcheias dos primeiros compassos têm trinado escrito; a vizinha é a da armadura
    for s in [x for x in mel.sons if c(4) <= x.inicio < c(12)]:
        a.trinado(s.inicio, 1 if s.altura == 74 else 2)
    # c. 48-55: a fonte a escreve as fusas só no c. 47 e abrevia o resto com notas longas; a segunda fonte as escreve todas
    fusa = F(1, 8)
    for k, s in [(k, x) for k, x in enumerate(mel.sons) if c(48) <= x.inicio < c(56)]:
        mel.sons[k] = replace(s, duracao=fusa)
        for i in range(1, int(s.duracao / fusa)):
            a._enfeita(mel, Som(s.inicio + i * fusa, fusa, s.altura, s.forca), s.inicio)

    vozes = [f.le(F(0), a.fim, p) for p in range(5)]
    vozes[2] = [replace(s, altura=74) if c(48) <= s.inicio < c(48) + 2 and s.altura == 73 else s for s in vozes[2]]
    curtas = lambda sons: [replace(s, duracao=s.duracao * F(2, 3)) if s.duracao == F(1, 2) else s for s in sons]
    primeiro.poe(curtas(vozes[1]))
    segundo.poe(curtas(vozes[2]))
    violas.poe(curtas(vozes[3]))
    baixo.poe(curtas(vozes[4]))
    for x, y in [(c(1), c(14) + 2), (c(16), c(17)), (c(20), c(26) + 2), (c(33) + 2, c(44)), (c(56), a.fim)]:
        fundo.poe(toca([s for s in corta(vozes[4], x, y) if s.altura >= 40], 0.7), transpoe=-12)

    harmonia = a.acordes(progressao(HARMONIA, F(4)))
    # nas notas repetidas o cravo dobra as cordas e a dissonância entra uma nota por vez, como está escrito
    for x, y in [(c(1), c(12)), (c(13), c(17)), (c(39), c(44))]:
        cravo.poe([replace(s, duracao=F(1, 4)) for p in (4, 3, 2) for s in corta(vozes[p], x, y) if s.inicio % F(1, 2) == 0])
    dois = [(F(0), F(3, 2), 2), (F(2), F(3, 2), 0)]
    batidas = [(F(k), F(1, 2), 2 if k % 2 == 0 else -4) for k in range(4)]
    for x, y, ritmo in [(12, 13, dois[:1]), (17, 18, dois[:1]), (20, 23, batidas), (23, 27, batidas), (27, 34, dois), (34, 39, dois), (44, 47, dois[:1]),
                        (56, 63, batidas), (63, 64, [(F(0), F(4), 2)])]:
        cravo.poe(acordes("hino", harmonia, c(x), c(y), (52, 70), vozes[0], ritmo=ritmo))
    for x, y in [(c(20), c(27)), (c(33) + 2, c(34)), (c(47), a.fim)]:
        orgao.poe(camada(harmonia, x, y, (50, 69)))

    for k, tipo, rotulo in [(1, "INTRO", "Tremendo de frio"), (12, "A", "O vento do violino"), (19, "BUILD", "Bater os pés"), (23, "B", "Dentes batendo"),
                            (27, "C", "Correr para se aquecer"), (33, "BRIDGE", "Rajadas"), (39, "A", "O frio volta"), (44, "BUILD", "O violino sobe"),
                            (47, "C", "Cadeia de gelo"), (56, "OUTRO", "Dentes batendo, mais forte")]:
        a.secao(c(k), tipo, rotulo)
    a.dinamica((0, 62), (c(3), 60), (c(4), 64), (c(8), 74), (c(11), 86), (c(12), 90), (c(13), 90), (c(14), 80), (c(15), 88), (c(16), 72), (c(17), 90),
               (c(18), 84), (c(19), 62), (c(20), 66), (c(22), 82), (c(22) + 2, 96), (c(26) + 2, 94), (c(26) + 2, 72), (c(28), 82), (c(30), 78),
               (c(32), 74), (c(33), 84), (c(33) + 2, 98), (c(35), 92), (c(37), 90), (c(38), 92), (c(39), 56), (c(40), 58), (c(42), 72), (c(43), 82),
               (c(44), 84), (c(46), 94), (c(47), 98), (c(48), 88), (c(50), 78), (c(53), 68), (c(54), 72), (c(56), 94), (c(56), 102), (c(59), 104),
               (c(61), 94), (c(62), 100), (a.fim, 94))
    for x, y in [(4, 8), (8, 12), (12, 14), (14, 16), (17, 19), (19, 23), (23, 25), (25, 27), (27, 30), (30, 32), (32, 34), (34, 36), (36, 39),
                 (40, 44), (44, 47), (47, 50), (50, 54), (54, 56), (56, 58), (58, 60), (60, 64)]:
        a.frase(c(x), c(y), 5)
    for k in (12, 23, 39, 56):
        a.respira(c(k), 0.9, F(1))
    a.andamento(c(12), 100)
    a.andamento(c(19), 106)
    a.andamento(c(26) + 2, 100)
    a.andamento(c(39), 104)
    a.andamento(c(47), 98)
    a.andamento(c(56), 108)
    a.desliza(c(62), c(63), 72)
    a.andamento(c(63), 60)
    return a
