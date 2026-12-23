"""Pequena Serenata Noturna, 1º movimento: a exposição inteira pelas cordas; na volta do tema entram oboés, trompas e tímpano.

Vêm da partitura os compassos 1-55 (exposição), 76-89 (volta do tema) e 116-137 (último tema e coda). Os sopros só dobram as cordas.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, corta, superior


def c(k: int) -> F:
    return F(4 * (k - 1))


# (primeiro compasso da partitura, o que já não entra, compasso da música)
TRECHOS = [(1, 56, 1), (76, 90, 56), (116, 138, 70)]
VOLTA, ULTIMO, CODA, FIM = 56, 70, 86, 92
SOL, RE = 7, 2


def sem_notinhas(sons: list[Som]) -> list[Som]:
    """A fonte empilha a apojatura na nota que ela enfeita; o acompanhamento fica só com a nota principal."""
    longas = {s.inicio for s in sons if s.duracao >= F(1, 2)}
    return [s for s in sons if s.duracao != F(1, 8) or s.inicio not in longas]


def monta() -> Arranjo:
    f, g = Fonte("009-pequena-serenata-noturna"), Fonte("009-pequena-serenata-noturna", "b.mid")
    a = Arranjo(9, "pequena-serenata-noturna", "Pequena Serenata Noturna", "Eine kleine Nachtmusik", "classicos", tom=(SOL, False), formula=(4, 4), bpm=138, fonte=f,
                compositor="Wolfgang Amadeus Mozart", ano="1787",
                curiosidade="O título é só uma descrição: Mozart anotou a obra no seu catálogo, em 10 de agosto de 1787, como uma "
                            "pequena serenata.",
                curiosidade_en="The title is just a description: Mozart entered the piece in his catalogue on 10 August 1787 as “a "
                               "little serenade”.")
    a.fim = c(FIM)
    a.faixa("MELODY", "violin", "Violinos I", pan=-0.2, reverb=0.25, gainDb=1.5)
    segundos = a.faixa("COUNTER", "string-ensemble", "Violinos II", nivel=1, pan=-0.4, reverb=0.25)
    violas = a.faixa("HARMONY", "viola", "Violas", nivel=4, pan=0.3, reverb=0.25)
    oboes = a.faixa("HARMONY", "oboe", "Oboés", nivel=2, pan=0.1, reverb=0.35)
    trompas = a.faixa("HARMONY", "horn", "Trompas", nivel=2, pan=-0.1, reverb=0.4)
    celos = a.faixa("BASS", "cello", "Violoncelos", nivel=0, pan=0.2, reverb=0.2)
    fundo = a.faixa("SUB", "double-bass", "Contrabaixos", nivel=-4, reverb=0.2)
    timpano = a.faixa("EFFECTS", "timpani", "Tímpano", nivel=9, reverb=0.35)

    def le(parte: int, fonte: Fonte = f) -> list[Som]:
        """As notas da parte, já nos compassos da música."""
        return [replace(s, inicio=s.inicio + c(em)) for de, ate, em in TRECHOS for s in sem_notinhas(fonte.le(c(de), c(ate), parte))]

    # a melodia, sem as apojaturas que a fonte empilha: nesses tempos, a nota principal é a de baixo
    apoios = [(9, 1, 79), (9, 3, 83), (10, 1, 86), (12, 0, 74), (12, 2, 72), (13, 0, 71)]
    apoios += [(k + 75, t, altura) for k, t, altura in apoios]
    for de, ate, em in TRECHOS:
        x = c(de)
        for k, t, _ in [p for p in apoios if de <= p[0] < ate] + [(ate, 0, 0)]:
            y = c(k) + t
            if y > x:
                a.melodia(x, y, c(em) + x - c(de))
            if y < c(ate):
                a.melodia(y, y + F(1, 2), c(em) + y - c(de), qual="inferior")
            x = y + F(1, 2)

    def em(k: int, t: F | int = 0) -> F:
        """Compasso da partitura para o tempo da música."""
        return next(c(e + k - x) + t for x, y, e in TRECHOS if x <= k < y)

    for k, t, altura in apoios:
        a.apojatura(em(k, t), [altura])
    trinados = [(k, 0, 2) for k in (36, 37, 38, 39, 44, 45, 46, 47, 117, 118, 119, 120)]
    trinados += [(51, 3, 2), (52, 3, 2), (53, 1, 1), (124, 3, 2), (125, 3, 2), (126, 1, 1)]
    for k, t, intervalo in trinados:
        a.mordente(em(k, t), intervalo, F(1, 6))

    # nos crescendos a segunda fonte escreve por extenso o tremido das cordas
    tremido = (c(20), c(24))
    v2, viola, celo = le(1), le(2), le(3)
    segundos.poe([s for s in v2 if not tremido[0] <= s.inicio < tremido[1]])
    segundos.poe(g.le(*tremido, 1), c(20))
    segundos.poe(g.le(c(20), c(22), 0), c(20), forca=-6)
    violas.poe([s for s in viola if not c(22) <= s.inicio < c(24)])
    violas.poe(g.le(c(22), c(24), 2), c(22), forca=-4)
    celos.poe(celo)
    fundo.poe([s for s in celo if s.altura >= 40 and not c(28) <= s.inicio < c(35)], transpoe=-12)

    # na volta do tema a serenata vira orquestra: cada sopro dobra uma voz das cordas
    oboes.poe(corta(superior(v2), c(VOLTA), c(VOLTA + 4)))
    oboes.poe([s for s in corta(superior(v2), c(VOLTA + 9), c(ULTIMO)) if s.altura >= 60])
    oboes.poe(corta(v2, c(ULTIMO + 2), c(CODA)))
    trompas.poe(corta(viola, c(VOLTA), c(VOLTA + 4)))
    trompas.poe(corta(v2, c(VOLTA + 4), c(VOLTA + 8)))
    trompas.poe(corta(viola, c(VOLTA + 9), c(ULTIMO)))
    trompas.poe(corta(viola, em(124), em(130)))
    trompas.poe([s for s in corta(v2, em(130), c(FIM)) if s.altura <= 72])
    oboes.poe(corta([s for s in superior(le(0)) if s.duracao >= 1], c(CODA), c(FIM)))
    tutti = [(VOLTA, VOLTA + 4), (ULTIMO + 7, ULTIMO + 9), (ULTIMO + 14, FIM)]
    toques = [s for x, y in tutti for s in corta(celo, c(x), c(y)) if s.altura % 12 in (SOL, RE)]
    timpano.poe([replace(s, altura=43 if s.altura % 12 == SOL else 50) for s in toques])
    for faixa in a.faixas:  # o último acorde ganha o tempo que falta no compasso
        faixa.sons = [replace(s, duracao=F(2)) if s.inicio == c(FIM) - 2 else s for s in faixa.sons]

    a.acordes(acordes_das_notas([s for p in range(4) for s in le(p)], F(0), a.fim, F(2)))
    a.tom(c(28), RE, False)
    a.tom(c(VOLTA), SOL, False)
    for k, tipo, rotulo in [(1, "INTRO", "O chamado"), (5, "A", "O tema"), (11, "B", "Conversa em voz baixa"), (18, "BUILD", "O grande crescendo"),
                            (28, "C", "Segundo tema"), (35, "B", "Passos leves"), (51, "BRIDGE", "Todos em uníssono"), (VOLTA, "DROP", "O chamado volta com sopros"),
                            (VOLTA + 4, "A", "O tema outra vez"), (ULTIMO, "B", "Passos leves, agora em Sol"), (CODA, "OUTRO", "A última subida")]:
        a.secao(c(k), tipo, rotulo)
    a.dinamica((0, 96), (c(5), 94), (c(5), 84), (c(9), 90), (c(11) - 1, 94), (c(11), 64), (c(15), 60), (c(18), 58), (c(20), 74), (c(22), 98), (c(28) - 1, 102),
               (c(28), 66), (c(32), 70), (c(35), 62), (c(39), 66), (c(41), 82), (c(43), 58), (c(47), 68), (c(49), 84), (c(51), 90), (c(54), 94), (c(55), 90),
               (c(VOLTA), 106), (c(60), 102), (c(60), 88), (c(64), 94), (c(66) - 1, 96), (c(66), 68), (c(ULTIMO), 70), (c(72), 74), (c(74), 90), (c(76), 96),
               (c(78), 98), (c(81), 88), (c(82), 74), (c(84), 92), (c(CODA), 106), (c(FIM) - 4, 114), (c(FIM), 112))
    for x, y in [(1, 3), (3, 5), (5, 7), (7, 9), (9, 11), (11, 15), (15, 18), (28, 30), (30, 32), (35, 39), (39, 43), (43, 47), (47, 51), (51, 54), (54, 56),
                 (56, 58), (58, 60), (60, 62), (62, 64), (64, 66), (66, 70), (70, 74), (74, 78), (78, 81), (81, 83), (83, 85), (86, 88), (88, 90)]:
        a.frase(c(x), c(y), 6)
    a.respira(c(28), 0.93)
    a.respira(c(VOLTA), 0.9)
    a.respira(c(CODA), 0.95)
    a.desliza(c(FIM) - 6, c(FIM) - 2, 104)
    a.acorde_final(2)
    return a
