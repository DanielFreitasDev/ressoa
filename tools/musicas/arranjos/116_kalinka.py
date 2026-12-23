"""Kalinka, para violino e coro de homens, com bayan, balalaicas, flauta, violoncelo, contrabaixo e pandeirola.

Melodia e cifras são as da fonte, com o "Ech!" preso que ela escreve para outra voz. O refrão começa arrastado e acelera a
cada volta; a estrofe para o tempo. As terças, o contracanto do violoncelo e a percussão são deste arranjo.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, corta, progressao
from levadas import BUMBO, CAIXA, LEVADAS, PRATO, Levada, acordes, baixo, camada, contracanto, dedilhado, segunda_voz, sem_choques

BARRA = F(2)
VOLTA = 8 * BARRA  # uma volta do refrão
PALMA, PANDEIROLA = 39, 54
SOL_MENOR, SI_BEMOL = [7, 9, 10, 0, 2, 3, 6], [10, 0, 2, 3, 5, 7, 9]
REFRAO = "D7 | D7 | D7 | Gm | D7 | D7 | D7 | Gm"
ESTROFE = "Bb F | Bb | Bb F | Bb | Eb | C | F | F | Bb F | Bb | Bb F | Bb | Eb | Eb | Cm | D | D"
LEVADAS["russa"] = Levada(F(2), baixo=[(F(0), F(3, 4), "1", 4), (F(1), F(3, 4), "5", 0)], acorde=[(F(1, 2), F(1, 4), 0), (F(3, 2), F(1, 4), -3)])
LEVADAS["romanza"] = Levada(F(2), baixo=[(F(0), F(1), "1", 2), (F(1), F(1), "5", -2)], acorde=[(F(0), F(1), 0), (F(1), F(1), -3)])


def tremulo(sons: list[Som], figura: F = F(1, 8)) -> list[Som]:
    """A balalaica sustenta ferindo a mesma corda muitas vezes."""
    return [Som(s.inicio + k * figura, figura, s.altura, s.forca - (0 if k % 2 == 0 else 5)) for s in sons for k in range(int(s.duracao / figura))]


def monta() -> Arranjo:
    f = Fonte("116-kalinka")
    a = Arranjo(116, "kalinka", "Kalinka", "Kalinka", "mundo", tom=(7, True), formula=(2, 4), bpm=58, fonte=f,
                compositor="Ivan Larionov", ano="1860",
                curiosidade="Larionov a escreveu para um espetáculo de teatro, em Saratov, na Rússia.",
                curiosidade_en="Larionov wrote it for a theatrical show in Saratov, Russia.")
    # na fonte: chamada 0, quatro voltas do refrão 2, "Ech!" 64, estrofe 68 a 102
    r1, ech1, v1, r2 = F(2), F(64), F(68), F(102)
    ech2, v2 = r2 + 30, r2 + 34
    r3 = v2 + 18
    fim_r3 = r3 + 62
    a.fim = fim_r3 + 6
    a.faixa("MELODY", "violin", "Violino", gainDb=1, reverb=0.28)
    bayan = a.faixa("COUNTER", "accordion", "Bayan", nivel=1, pan=0.3, reverb=0.2)
    flauta = a.faixa("COUNTER", "flute", "Flauta", nivel=0, pan=-0.35, reverb=0.3)
    cello = a.faixa("COUNTER", "cello", "Violoncelo", nivel=1, pan=0.2, reverb=0.3)
    coro = a.faixa("PAD", "synth-choir", "Coro de homens", nivel=8, reverb=0.4)
    balalaica = a.faixa("HARMONY", "ukulele", "Balalaicas", nivel=3, pan=-0.2, reverb=0.2)
    grave = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=1, reverb=0.15)
    bateria = a.faixa("DRUMS", "kit-acoustic", "Pandeirola, palmas e bateria", nivel=-6, reverb=0.2)

    def refrao(volta: int, de: F, voltas: int, sobe: int = 0) -> list[Som]:
        """`voltas` voltas do refrão a partir da volta `volta` da fonte; `sobe` põe as duas últimas uma oitava acima."""
        origem = 2 + VOLTA * volta
        partes = []
        for k in range(voltas):
            fim = origem + VOLTA * (k + 1)
            acaba = k == voltas - 1 and volta + voltas == 4
            partes += a.melodia(origem + VOLTA * k, F(64) if acaba else fim, de + VOLTA * k, 1, transpoe=sobe if k >= voltas - 2 else 0)
        return partes + a.melodia(64, F(129, 2), de + VOLTA * voltas - 2, 1, transpoe=sobe, qual="inferior")

    chamada = a.melodia(0, 2, 0, 1)
    primeiro = refrao(0, r1, 4)
    estrofe1 = a.melodia(68, F(203, 2), v1, 1, qual="inferior")
    puxa = a.melodia(F(3, 2), 2, r2 - F(1, 2), 1)
    segundo = refrao(2, r2, 2)
    estrofe2 = a.melodia(84, F(203, 2), v2, 1, qual="inferior")
    puxa += a.melodia(F(3, 2), 2, r3 - F(1, 2), 1)
    terceiro = refrao(0, r3, 4, 12)
    a.fermata(F(4))
    canto = sorted(chamada + primeiro + estrofe1 + segundo + estrofe2 + puxa + terceiro, key=lambda s: s.inicio)

    voltas = " | ".join([REFRAO] * 4)
    harmonia = a.acordes(progressao("D7 | " + voltas + " | F", BARRA))
    harmonia += a.acordes(progressao(ESTROFE, BARRA), v1)
    harmonia += a.acordes(progressao(REFRAO + " | " + REFRAO + " | F", BARRA), r2)
    harmonia += a.acordes(progressao(ESTROFE.split(" | ", 8)[8], BARRA), v2)
    harmonia += a.acordes(progressao(voltas + " | Gm | Gm", BARRA), r3)

    # o "Ech!" preso da outra voz da fonte, em oitavas, e depois como um fio por cima da estrofe
    coro.poe([Som(F(1, 2), F(1), n, 4) for n in (50, 57, 62)] + [Som(F(3, 2), F(1, 2), n) for n in (55, 58, 62)])
    for t in (ech1, ech2):
        coro.poe([Som(t, F(4), n, 6) for n in (65, 77)])
        grave.poe([Som(t, F(2), 43, 2), Som(t + 2, F(2), 41, -4)])
        bayan.poe(sem_choques([Som(t, F(2), n) for n in (55, 58, 62)] + [Som(t + 2, F(2), n, -6) for n in (53, 57, 60)], canto))
        balalaica.poe(tremulo([Som(t, F(2), n, -2) for n in (67, 70)] + [Som(t + 2, F(2), n, -8) for n in (65, 69)]))
        bateria.poe([Som(t, F(2), PRATO, -2), Som(t, F(1, 4), BUMBO, 4)])
    flauta.poe([Som(v1 + 15, F(9), 89, -8), Som(v2, F(8), 89, -8)])

    # refrões: o coro dobra o canto na oitava dos homens; os outros entram uma volta de cada vez
    meia = F(1, 2)
    for inicio, voltas_, partes, cheio in ((r1, 4, primeiro, 1), (r2, 2, segundo, 0), (r3, 4, terceiro, 1)):
        fim = inicio + VOLTA * voltas_ - 2
        for k in range(voltas_):
            de, ate = inicio + VOLTA * k, min(inicio + VOLTA * (k + 1), fim)
            trecho = [s for s in canto if de - (meia if k or inicio > r1 else 0) <= s.inicio < ate - (meia if ate < fim else 0)]
            nivel_ = k if cheio else k + 2
            no_grave = [Som(s.inicio, s.duracao, s.altura - (24 if inicio == r3 and k >= 2 and s.altura > 77 else 12), s.forca) for s in trecho]
            coro.poe(no_grave)
            coro.poe(sem_choques(segunda_voz(no_grave, harmonia, SOL_MENOR), canto), forca=-3)
            grave.poe(baixo("russa", harmonia, de, ate, (33, 50)), forca=-6 if nivel_ == 0 else 0)
            if nivel_ >= 1:
                balalaica.poe(acordes("russa", harmonia, de, ate, (60, 76), canto))
                bateria.poe([Som(de + q, F(1, 4), PANDEIROLA, x) for q, x in ((i * meia, -2 if i % 2 else -8) for i in range(int((ate - de) * 2)))])
            if nivel_ >= 2:
                if inicio == r3:
                    bayan.poe([Som(s.inicio, s.duracao, s.altura - 12, s.forca) for s in trecho])
                    bayan.poe(segunda_voz([Som(s.inicio, s.duracao, s.altura - 12, s.forca) for s in trecho], harmonia, SOL_MENOR), forca=-4)
                else:
                    bayan.poe(segunda_voz(trecho, harmonia, SOL_MENOR))
                bateria.poe([Som(de + i, F(1, 4), BUMBO, 4 if i % 2 == 0 else 0) for i in range(int(ate - de))])
                bateria.poe([Som(de + i + meia, F(1, 4), CAIXA, -4) for i in range(int(ate - de))])
            if nivel_ == 3:
                bateria.poe([Som(de + i + meia, F(1, 4), PALMA, 0) for i in range(int(ate - de))])
                flauta.poe([Som(s.inicio, s.duracao, s.altura + (0 if inicio == r3 else 12), s.forca) for s in trecho if s.altura + 12 <= 98])
    # a terceira vez começa sussurrada, só com coro, contrabaixo e palmas
    bateria.poe([Som(r3 + i, F(1, 4), PALMA, -10) for i in range(1, 16, 2)])

    # estrofe: primeiro violoncelo e balalaicas em trêmulo; na volta, flauta em sextas e bayan
    for em, partes, dura in ((v1, estrofe1, F(34)), (v2, estrofe2, F(18))):
        fim = em + dura - 1
        grave.poe(baixo("romanza", harmonia, em, fim, (34, 50)), forca=-4)
        coro.poe(sem_choques(camada(harmonia, em, fim, (50, 64)), canto), forca=-10)
        cello.poe(contracanto(harmonia, em, fim, (48, 62), canto, F(1)))
    balalaica.poe(tremulo(sem_choques(acordes("romanza", harmonia, v1, r2 - 1, (57, 72), canto, 2), canto)), forca=-5)
    onda = [(F(k, 4), F(1, 2), i, 0 if k % 4 == 0 else -4) for k, i in enumerate((0, 1, 2, 3, 2, 1, 2, 1))]
    balalaica.poe(sem_choques(dedilhado("romanza", harmonia, v2, r3 - 2, (57, 72), canto, onda, BARRA), canto))
    # o canto para no Fá; o bayan enche o vão
    bayan.poe([Som(v1 + 12 + F(k + 1, 2), F(1, 2), n, 2) for k, n in enumerate((53, 57, 60, 63, 62, 60, 57))])
    flauta.poe(sem_choques([s for s in segunda_voz(estrofe2, harmonia, SI_BEMOL, 4) if s.inicio >= v2 + 8], canto), transpoe=12)
    bayan.poe(sem_choques(segunda_voz([s for s in estrofe2 if s.inicio < v2 + 16], harmonia, SI_BEMOL, 4), canto), forca=-2)

    # o último Sol fica preso, com rufo, e a banda fecha num golpe
    ultimo, golpe = fim_r3, fim_r3 + 4
    for t, dura, x in ((ultimo, F(4), 4), (golpe, F(1), 10)):
        coro.poe([Som(t, dura, n, x) for n in (55, 58, 62, 67)])
        bayan.poe([Som(t, dura, n, x) for n in (58, 62, 67)])
        flauta.poe([Som(t, dura, 91, x - 4)])
        cello.poe([Som(t, dura, 55, x)])
        grave.poe([Som(t, dura, 43, x)])
        balalaica.poe(tremulo([Som(t, F(4), n, 2) for n in (62, 67, 70)], F(1, 4)) if t == ultimo else [Som(t, dura, n, x) for n in (62, 67, 70)])
        bateria.poe([Som(t, F(2), PRATO, x), Som(t, F(1, 4), BUMBO, x)])
    bateria.poe([Som(ultimo + F(k, 4), F(1, 4), CAIXA, -14 + k) for k in range(16)] + [Som(golpe, F(1, 4), CAIXA, 10)])

    a.secao(0, "INTRO", "Ech!")
    a.secao(r1, "B", "Refrão, arrastado")
    a.secao(r1 + 2 * VOLTA, "B", "O refrão corre")
    a.secao(ech1, "BRIDGE", "Ech!")
    a.secao(v1, "A", "Estrofe, sem pressa")
    a.secao(r2, "B", "Refrão, já embalado")
    a.secao(ech2, "BRIDGE", "Ech!")
    a.secao(v2, "A", "Oi, luli, luli")
    a.secao(r3, "B", "Sussurro que vira correria")
    a.secao(r3 + 2 * VOLTA, "C", "Todos, uma oitava acima")
    a.secao(fim_r3, "OUTRO", "Último grito")
    a.dinamica((0, 84), (r1, 70), (r1 + VOLTA, 76), (r1 + 2 * VOLTA, 84), (ech1, 94), (v1 - 1, 74), (v1, 64), (v1 + 14, 68), (v1 + 24, 74), (v1 + 29, 82),
               (r2 - 1, 68), (r2, 82), (ech2, 96), (v2 - 1, 74), (v2, 62), (v2 + 13, 78), (r3 - 1, 62), (r3, 60), (r3 + VOLTA, 72), (r3 + 2 * VOLTA, 90),
               (fim_r3, 104), (a.fim, 106))
    for inicio, n in ((r1, 4), (r2, 2), (r3, 4)):
        for k in range(2 * n):
            a.frase(inicio + 8 * k - 1, inicio + 8 * k + 7, 6)
    for em, frases in ((v1, (0, 8, 16, 24, 33)), (v2, (0, 8, 17))):
        for x, y in zip(frases, frases[1:]):
            a.frase(em + x, em + y, 9)
    a.andamento(r1, 78)
    a.desliza(r1, ech1, 150)
    a.andamento(ech1, 72)
    a.andamento(v1, 66)
    a.respira(v1 + 8, 0.86)
    a.respira(v1 + 16, 0.8, F(3, 2))
    a.respira(r2, 0.72, F(3))
    a.andamento(r2, 104)
    a.desliza(r2, ech2, 156)
    a.andamento(ech2, 72)
    a.andamento(v2, 66)
    a.respira(v2 + 8, 0.86)
    a.respira(r3, 0.72, F(3))
    a.andamento(r3, 84)
    a.desliza(r3, fim_r3, 184)
    a.andamento(fim_r3, 150)
    a.excecao("tom", "a armadura da fonte é a de Sol menor; o refrão fica 6 de cada 8 compassos na dominante, e o detector ouve Ré", em=0)
    a.excecao("andamento", "Kalinka acelera sem parar no último refrão e acaba no ponto mais rápido, com um golpe seco")
    a.acorde_final(2.2)
    return a
