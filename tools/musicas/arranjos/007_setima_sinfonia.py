"""7ª Sinfonia, 2º movimento: o tema entra grave e cada volta soma uma voz, até a orquestra inteira. Depois a coda se desfaz.

Vêm da partitura os compassos 1-18 e 27-98 (a primeira volta sem a repetição escrita por extenso) e a coda, 263-278.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, corta, menos, superior


def c(k: int) -> F:
    return F(2 * (k - 1))


# (primeiro compasso da partitura, o que já não entra, compasso da música)
TRECHOS = [(1, 19, 1), (27, 99, 19), (263, 278, 91)]
VOLTA2, VOLTA3, TUTTI, CODA, FIM = 19, 43, 67, 91, 106
# notas do acompanhamento erradas no arquivo da fonte. Em acordes de Lá menor, outra edição em MIDI, do mfiles, e as outras vozes do
# mesmo tempo trazem Lá; no compasso 8, a segunda fonte (b.ly) e os compassos iguais 24, 48 e 72 trazem Sol no baixo.
# (parte, semínima da partitura, altura): a certa
ERRATA = {(10, 175, 44): 45, (10, 191, 44): 45, (9, 194, 59): 57, (11, F(255, 2), 56): 45, (11, F(287, 2), 56): 45, (11, 14, 45): 43, (11, 15, 45): 43}


def uma_por_vez(sons: list[Som]) -> list[Som]:
    """As apojaturas da fonte se sobrepõem à nota seguinte; aqui cada som termina quando o próximo começa."""
    return [replace(s, duracao=min(s.duracao, p.inicio - s.inicio)) for s, p in zip(sons, sons[1:])] + sons[-1:]


def monta() -> Arranjo:
    f = Fonte("007-setima-sinfonia")
    a = Arranjo(7, "setima-sinfonia", "7ª Sinfonia, 2º movimento", "Symphony No. 7, 2nd movement", "classicos", tom=(9, True), formula=(2, 4), bpm=76, fonte=f,
                compositor="Ludwig van Beethoven", ano="1812",
                curiosidade="Na estreia, o público gostou tanto deste movimento que pediu bis.",
                curiosidade_en="At the premiere, the audience liked this movement so much that they demanded an encore.")
    a.fim = c(FIM)

    def le(*partes: int) -> list[Som]:
        """As notas das partes, já nos compassos da música."""
        return [replace(s, inicio=s.inicio + c(em), altura=ERRATA.get((p, s.inicio + c(de), s.altura), s.altura))
                for de, ate, em in TRECHOS for p in partes for s in f.le(c(de), c(ate), p)]

    def entre(sons: list[Som], x: int, y: int) -> list[Som]:
        return corta(sons, c(x), c(y))

    tema = a.faixa("MELODY", "string-ensemble", "O tema nas cordas", pan=-0.1, reverb=0.35, gainDb=1.0)
    canto = a.faixa("COUNTER", "cello", "Violoncelos, segundo canto", nivel=7, pan=0.25, reverb=0.35)
    violinos = a.faixa("COUNTER", "violin", "Violinos, segundo canto", nivel=6, pan=-0.35, reverb=0.35)
    cordas = a.faixa("HARMONY", "string-ensemble", "Cordas de apoio", nivel=5, pan=0.2, reverb=0.3)
    oboes = a.faixa("HARMONY", "oboe", "Oboés e clarinetes", nivel=6, pan=0.1, reverb=0.4)
    trompas = a.faixa("HARMONY", "horn", "Trompas e fagotes", nivel=6, pan=-0.2, reverb=0.4)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixos", nivel=3, reverb=0.25)
    timpano = a.faixa("EFFECTS", "timpani", "Tímpano", nivel=12, reverb=0.35)

    # o tema sobe de naipe a cada volta: violas, violinos II, violinos I e, no tutti, a linha que oboés e trompas tocam juntos
    notas = []
    for de, ate, parte, oitava in [(3, 19, 9, 0), (27, 51, 8, 0), (51, 75, 7, 0), (75, 99, 1, 0), (263, 265, 1, 0), (265, 267, 2, -12), (267, 269, 4, 0),
                                   (269, 271, 7, 0), (271, 273, 1, 0), (273, 277, 7, 0)]:
        em = next(e + de - x for x, y, e in TRECHOS if x <= de < y)
        notas += a.melodia(c(de), c(ate), c(em), parte, transpoe=oitava, qual="superior")
    a.fermata(F(3))
    # o passo do tema: longa, duas curtas secas, duas longas apoiadas
    for k, s in enumerate(tema.sons[:-1]):
        tema.sons[k] = replace(s, duracao=s.duracao * (F(3, 5) if s.duracao <= F(1, 2) else F(9, 10)))
    # na coda, os sopros falam e as cordas respondem: a dobra das cordas quase some quando a frase é dos sopros
    tema.automatiza("vol", [(F(0), 0.0), (c(CODA), 0.0), (c(CODA), -7.0), (c(97), -7.0), (c(97), 0.0), (c(99), 0.0), (c(99), -7.0), (c(101), -7.0), (c(101), 0.0)])

    # volta 1: violas, violoncelos e contrabaixos, bem no grave
    viola = le(9)
    cordas.poe(menos(entre(viola, 3, 19), [s for s in notas if s.inicio < c(19)]))
    cordas.poe(entre(le(10), 3, 19))
    # volta 2: o segundo canto nasce nos violoncelos
    canto.poe(uma_por_vez(superior(entre(le(10), VOLTA2, VOLTA3))))
    # volta 3: ele passa aos violinos, e os violoncelos andam em colcheias
    violinos.poe(uma_por_vez(entre(le(8), VOLTA3, TUTTI)))
    canto.poe(entre(le(10), VOLTA3, CODA))
    cordas.poe(entre(viola, VOLTA3, CODA))
    # volta 4: o segundo canto no alto e os violinos II por dentro
    violinos.poe(uma_por_vez(superior(entre(le(7), TUTTI, CODA - 1))))
    cordas.poe(entre(le(8), TUTTI, CODA))

    madeiras, clarinetes = le(1), [replace(s, altura=s.altura - 12) for s in le(2)]  # clarinetes no arquivo: oitava acima do som
    metais = [replace(s, altura=s.altura - 12) for s in le(4)]
    oboes.poe(entre(madeiras, 1, 3) + entre([s for s in clarinetes if s.altura >= 58], 1, 3))
    oboes.poe(entre(madeiras, VOLTA3, FIM))
    flautas = entre(le(0), CODA, CODA + 2)  # no resto elas só dobram; aqui têm notas só delas, a passagem de maior para menor
    oboes.poe(flautas)
    oboes.poe(entre([s for s in clarinetes if s.altura >= 58], CODA, FIM))
    trompas.poe(entre(le(3), 1, FIM))
    trompas.poe(entre(metais, 1, 3) + entre(metais, VOLTA3, FIM))
    for p in (7, 8, 9, 10):  # os toques das cordas na coda
        cordas.poe([s for s in entre(le(p), CODA, FIM) if (s.inicio, s.altura) not in {(n.inicio, n.altura) for n in notas}])

    linha = le(11)
    baixo.poe([replace(s, altura=s.altura - 12) if s.altura > 57 else s for s in linha])  # na coda o baixo sobe junto com os violinos
    baixo.poe([s for s in entre(linha, VOLTA3, CODA) if s.altura >= 40], transpoe=-12, forca=-3)
    baixo.poe([s for s in entre(linha, 104, FIM)], transpoe=-12, forca=-3)
    timpano.poe(entre(le(6), VOLTA3, CODA))

    a.acordes(acordes_das_notas(le(1, 3, 7, 8, 9, 10, 11) + flautas, F(0), a.fim, F(1)))
    for k, tipo, rotulo in [(1, "INTRO", "Um acorde ao longe"), (3, "A", "O passo no escuro"), (VOLTA2, "B", "Nasce um segundo canto"), (VOLTA3, "C", "Os violinos assumem"),
                            (TUTTI, "DROP", "A orquestra inteira"), (CODA, "OUTRO", "O tema se desfaz")]:
        a.secao(c(k), tipo, rotulo)
    a.dinamica((0, 78), (c(2), 54), (c(3), 54), (c(11), 58), (c(18), 52), (c(VOLTA2), 58), (c(27), 63), (c(41), 58), (c(VOLTA3), 64), (c(51), 70), (c(59), 78),
               (c(66), 92), (c(TUTTI), 104), (c(75), 100), (c(83), 106), (c(90), 108), (c(CODA), 90), (c(CODA), 78), (c(95), 70), (c(97), 58), (c(99), 72), (c(101), 54),
               (c(103), 58), (a.fim, 50))
    for x in [3, 11, 19, 27, 35, 43, 51, 59, 67, 75, 83]:
        a.frase(c(x), c(x + 8), 6)
    a.respira(c(VOLTA2), 0.93)
    a.respira(c(CODA), 0.85, F(2))
    a.desliza(c(100), c(104), 60)
    a.desliza(c(104), c(105), 52)
    return a
