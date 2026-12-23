"""Sonho de Amor (Liebestraum nº 3) para viola solo, piano, harpa e cordas.

A peça nasceu canção, e aqui a voz é uma viola. Vão a primeira estrofe (c. 1 a 24), o auge em Lá bemol (48 a 59), a segunda
cadência (62 e 63), a volta do tema (64 a 79) e os últimos cinco compassos (84 a 88). Fica de fora a estrofe em Si maior e
em Dó maior. A numeração é a da leitura de a.abc, em que cada cadência conta como compasso.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, ataques, corta, menos, pedal, progressao
from levadas import camada, sem_choques

ESTROFE, AUGE, CADENCIA, VOLTA, FIM = F(0), F(145), F(217), F(229), F(325)
# (de, até, em): os dois primeiros no tempo da fonte
TRECHOS = [(F(0), F(145), ESTROFE), (F(283), F(355), AUGE), (F(373), F(385), CADENCIA), (F(385), F(481), VOLTA), (F(505), F(535), FIM)]
AGUDOS, MEIO, GRAVES, GRAVES_2 = 0, 1, 3, 4  # as vozes de a.abc: V:1, V:4, V:2 e V:3

HARMONIA = """
Ab | C7/G | F7 | Bb7 | Eb7 | Ab | Ab | C7/G C7/Gb | F7 | Bb7 | Eb7 | Ab |
Dbm/E Dbm | Ab | Fm/Ab Fm | C | Am | E | Dbm/E | Eb Dbm/E | Eb Dbm/E | Eb Dbm | Eb7 | % |
E Ab7/Eb | Ddim Db7 | Fm/C Db7/B | Bb7 | Bbm7/Eb | Bb7 | Bbm7/Eb | Bdim Bb7 | Bb7 | Bbm7/Eb | % | Eb7 |
Eb7 | % |
Ab | C7/G | F7 | Bb7 | Eb7 | Ab | Ab | C7/G | F7 Cdim/Eb | Dm7b5 Ddim | Dbm Dbdim | Cm7b5 Cdim | Abm7b5/B Bdim | Bbm7 Bbm7b5 | Eb7(b9) Eb7 | Ab |
A/Db | Eb7sus4 Eb7 | Ab Ab Ab Ab Ddim/Ab Ab | Ab7M Ab7M Ab7M Db/Ab Db/Ab Ab | Ab
""".replace("\n", " ")


def c(k: int) -> F:
    """Começo do compasso k de a.abc, já no tempo da música."""
    if k < 25:
        return F(1 + 6 * (k - 1))
    if k < 60:
        return AUGE + 6 * (k - 48)
    if k < 64:
        return CADENCIA + 6 * (k - 62)
    return VOLTA + 6 * (k - 64) if k < 84 else FIM + 6 * (k - 84)


def monta() -> Arranjo:
    f, canto = Fonte("045-sonho-de-amor", "a.abc"), Fonte("045-sonho-de-amor")
    a = Arranjo(45, "sonho-de-amor", "Sonho de Amor (Liebestraum nº 3)", "Liebestraum No. 3 (Dream of Love)", "classicos", tom=(8, False),
                formula=(1, 4), bpm=116, fonte=f,
                compositor="Franz Liszt", ano="1850",
                curiosidade="A peça nasceu de uma canção sobre o poema \"O lieb, so lang du lieben kannst\", de Ferdinand Freiligrath.",
                curiosidade_en="The piece grew out of a song on the poem \"O lieb, so lang du lieben kannst\" by Ferdinand Freiligrath.")
    a.formula(F(1), 6, 4)
    a.fim = c(89)
    mel = a.faixa("MELODY", "viola", "Viola solo", pan=-0.05, reverb=0.35)
    arpejo = a.faixa("ARPEGGIO", "piano", "Arpejos do piano", nivel=3, pan=0.15, reverb=0.3)
    acordes = a.faixa("HARMONY", "piano", "Baixos e acordes do piano", nivel=4, pan=-0.1, reverb=0.3)
    violinos = a.faixa("COUNTER", "string-ensemble", "Violinos", nivel=2, pan=-0.35, reverb=0.4)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas ao fundo", nivel=1, pan=0.35, reverb=0.45)
    harpa = a.faixa("COUNTER", "harp", "Harpa", nivel=0, pan=0.4, reverb=0.4)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=0, reverb=0.3)

    # a melodia pula de voz em voz na partitura; cada trecho diz de onde ela vem
    a.melodia(F(0), F(73), F(0), fonte=canto)
    for de, ate, partes in [(73, 79, [MEIO, GRAVES]), (79, 85, MEIO), (85, 91, [MEIO, GRAVES]), (91, 133, [MEIO, GRAVES_2]), (133, 140, GRAVES)]:
        a.melodia(F(de), F(ate), F(de), partes_=partes)
    # no auge o piano sobe até o Sol 7; a viola canta a mesma linha duas oitavas abaixo e os violinos uma
    a.melodia(F(283), F(355), AUGE, transpoe=-24)
    a.melodia(F(384), F(481), CADENCIA + 11)
    a.melodia(F(505), F(535), FIM)
    tema = list(mel.sons)

    # as vozes do ABC trazem tercinas que não fecham a conta exata; tudo volta para a grade
    grade = lambda t: F(round(t * 24), 24)

    def le(parte: int, trecho: int) -> list[Som]:
        de, ate, em = TRECHOS[trecho]
        return [replace(s, inicio=grade(s.inicio) + em, duracao=grade(s.duracao)) for s in f.le(de, ate, parte)]

    def do_canto(s: Som) -> bool:
        return any(t.inicio == s.inicio and (t.altura - s.altura) % 12 == 0 and abs(t.altura - s.altura) <= 24 for t in tema)

    trocas = [F(1) + 3 * k for k in range(int((a.fim - 1) / 3) + 1)]
    # estrofe
    esquerda = [s for p in (MEIO, GRAVES, GRAVES_2) for s in le(p, 0) if not (s.altura >= 48 and do_canto(s))]
    arpejo.poe(pedal(le(AGUDOS, 0), trocas))
    # auge: a mão direita inteira em acordes, a esquerda em ondas
    direita = le(AGUDOS, 1)
    ondas = [s for p in (MEIO, GRAVES, GRAVES_2) for s in le(p, 1)]
    # c. 49: a fonte a prende o Ré do baixo no compasso inteiro, mas o próprio arpejo dela já toca Ré bemol no quarto tempo.
    # O baixo desce em oitavas a cada meio compasso (Mi, Mi bemol, Ré, Ré bemol, Dó)
    ondas = [replace(s, duracao=F(3)) if c(49) <= s.inicio < c(49) + F(1, 4) and s.duracao == 6 else s for s in ondas] + [Som(c(49) + 3, F(3), 37)]
    baixos_do_auge = [s for s in ondas if s.duracao >= 3]
    acordes.poe(direita + baixos_do_auge, forca=2)
    arpejo.poe(pedal(menos(ondas, baixos_do_auge), trocas), forca=2)
    violinos.poe(corta(tema, AUGE, CADENCIA), transpoe=12, forca=3)
    # cadência: a harpa, sozinha
    harpa.poe([s for s in le(AGUDOS, 2) if s.inicio < CADENCIA + 11], forca=7)
    # volta: acordes agudos na harpa, eco do canto nos violinos
    # o Ré natural do c. 70 é passagem: fora do pedal, para não ficar preso contra o Mi bemol
    volta, passagem = le(MEIO, 3), lambda s: s.inicio == c(70) + F(1, 2) and s.altura == 62
    arpejo.poe(pedal([s for s in volta if not passagem(s)], trocas))
    arpejo.poe([s for s in volta if passagem(s)])
    alto, eco = [s for s in le(GRAVES, 3) if s.inicio >= c(64)], le(GRAVES_2, 3)
    graves_da_volta = [s for s in alto + eco if s.altura < 60 and s.inicio < c(79)]
    acordes.poe(pedal(graves_da_volta, trocas))
    harpa.poe(corta([s for s in alto if s.altura >= 60], c(64), c(79)))
    harpa.poe([replace(s, duracao=c(80) - s.inicio) for s in alto if s.inicio >= c(79)], forca=4)
    arpejo.poe([replace(s, duracao=F(3)) for s in le(AGUDOS, 3) if s.inicio >= c(79) and not do_canto(s)])
    violinos.poe([s for s in eco if s.altura >= 72], forca=-3)
    # fim
    ultimos = [s for p in (AGUDOS, MEIO, GRAVES, GRAVES_2) for s in le(p, 4)]
    acordes.poe([s for s in ultimos if not do_canto(s) or s.altura < 60])
    acordes.poe(esquerda)

    todos_graves = [s for s in esquerda + ondas + graves_da_volta + ultimos + alto if s.altura <= 47]
    primeiros: dict[F, Som] = {}
    for s in ataques(todos_graves):
        metade = 1 + 3 * ((s.inicio - 1) // 3)
        if s.inicio - metade <= F(1, 2):
            primeiros.setdefault(metade, s)
    linha_do_baixo = sorted(primeiros.values(), key=lambda s: s.inicio)
    seguinte = {s.inicio: p.inicio for s, p in zip(linha_do_baixo, linha_do_baixo[1:])}
    baixo.poe([replace(s, duracao=min(seguinte.get(s.inicio, a.fim) - s.inicio, 6 - (s.inicio - 1) % 6)) for s in linha_do_baixo if s.inicio >= c(7)])

    cifras = [(F(0), progressao("Eb7", F(1))[0][1])] + progressao(HARMONIA, F(6), F(1))
    # acorde repetido só serve para contar os tempos do compasso; sem isto as cordas atacariam de novo
    harmonia = a.acordes(cifras[:1] + [x for antes, x in zip(cifras, cifras[1:]) if x[1] != antes[1]])
    # na despedida (do quinto tempo do c. 86 ao fim do c. 87) as vozes de dentro são do piano, e as cordas só voltam no último acorde
    for x, y, faixa in [(c(13), c(23), (52, 67)), (c(48), c(59) + 6, (52, 67)), (c(70), c(79) + 3, (53, 67)), (c(84), c(86) + 4, (51, 63)),
                        (c(88), a.fim, (51, 63))]:
        cordas.poe(sem_choques(camada(harmonia, x, y, faixa), tema))
    # c. 78: o Mi bemol fica só no baixo, porque o arpejo passa por Fá bemol
    cordas.sons = [s for s in cordas.sons if not (c(78) <= s.inicio < c(78) + 3 and s.altura == 63)]

    for t, tipo, rotulo in [(F(0), "A", "A viola canta"), (c(7), "A", "O contrabaixo acompanha"), (c(13), "B", "As cordas chegam"),
                            (c(23), "BREAK", "A voz fica só"), (c(48), "BUILD", "Um passo antes"), (c(51), "DROP", "O auge, com os violinos"),
                            (c(62), "BRIDGE", "Cadência da harpa"), (c(64), "A", "O tema volta mais alto"), (c(70), "A", "Tudo mais macio"),
                            (c(84), "OUTRO", "Adormece")]:
        a.secao(t, tipo, rotulo)
    a.dinamica((0, 62), (c(4), 70), (c(6), 64), (c(7), 64), (c(9) + 3, 76), (c(11), 72), (c(12), 66), (c(13), 68), (c(16), 82), (c(18), 86), (c(20), 76),
               (c(22), 82), (c(23), 74), (c(24), 62), (c(24) + 5, 84), (c(48), 90), (c(50), 100), (c(51), 106), (c(52) + 3, 98), (c(53), 106),
               (c(55), 112), (c(56), 112), (c(57), 104), (c(58), 108), (c(59), 112), (c(62), 88), (c(63), 62), (c(64), 58), (c(66) + 3, 68), (c(68), 64),
               (c(70), 56), (c(73), 72), (c(75), 66), (c(77), 62), (c(79), 50), (c(84), 54), (c(86), 46), (a.fim, 38))
    for x, y in [(F(0), c(4) + 3), (c(4) + 3, c(6) + 5), (c(6) + 5, c(10) + 5), (c(10) + 5, c(13)), (c(13), c(16)), (c(16), c(20)), (c(20), c(23)),
                 (c(48), c(51)), (c(51), c(53)), (c(53), c(55)), (c(55), c(57)), (c(57), c(60)), (c(64), c(67) + 3), (c(67) + 3, c(69) + 5),
                 (c(69) + 5, c(73)), (c(73), c(76)), (c(76), c(79) + 3)]:
        a.frase(x, y, 6)
    # rubato: segue as indicações de andamento do transcritor, em faixa mais estreita
    a.andamento(c(1), 122)
    a.respira(c(6) + 5, 0.86, F(2))
    a.andamento(c(7), 126)
    a.desliza(c(13), c(20), 142)
    a.desliza(c(21), c(23), 118)
    a.andamento(c(23), 92)
    a.andamento(c(24), 96)
    a.desliza(c(24), c(24) + 5, 136)
    a.andamento(c(48), 142)
    a.respira(c(51), 0.8, F(2))
    a.andamento(c(51), 138)
    a.respira(c(53), 0.88, F(1))
    a.respira(c(55), 0.88, F(1))
    a.andamento(c(56), 150)
    a.desliza(c(57), c(59), 128)
    a.desliza(c(59), c(59) + 5, 100)
    a.andamento(c(62), 130)
    a.desliza(c(62) + 3, c(63) + 4, 76)
    a.andamento(c(63) + 5, 52)
    a.andamento(c(64), 122)
    a.respira(c(70), 0.85, F(2))
    a.andamento(c(70), 124)
    a.desliza(c(74), c(78), 106)
    a.desliza(c(78), c(79), 92)
    a.andamento(c(79), 100)
    a.andamento(c(84), 100)
    a.desliza(c(85), c(88), 78)
    return a
