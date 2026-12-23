"""Noturno Op. 9 nº 2, para piano, com um halo de cordas e clarinete.

O piano é o da partitura: compassos 1 a 15 e, dali, a última frase e a coda (24 a 34), com a cadência inteira. Saem as
repetições do meio, que trazem as mesmas notas. As cordas só entram na segunda volta e nunca tocam a melodia.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, ataques, corta, inferior, menos, monta_trechos, progressao
from levadas import camada, contracanto, sem_choques

PULSO = F(3, 2)
CORTE, VOLTA = F(181, 2), F(277, 2)  # começo dos compassos 16 e 24 no tempo da fonte
TRECHOS = [(F(0), CORTE, F(0)), (VOLTA, F(445, 2), CORTE)]

HARMONIA = """
Eb Ddim/Eb Eb Eb/D | C7 C7 Edim/F Fm | Bb7 G7/B Cm Adim | Bb7sus4 Bb7 Eb Eb |
Eb Ddim/Eb Eb Eb/D | C7 C7 Edim/F Fm | Bb7 G7/B Cm Adim | Bb7sus4 Bb7 Eb Eb |
Bb Bb F/A F/A | Ab Abm Eb Eb | Edim C7/E F7 Gm | Cm Cm Cm F7 F7 F7 Bb B7/A E/G# C7/G F7 Bb7 |
Eb Ddim/Eb Eb Eb/D | C7 C7 Edim/F Fm | Bb7 G7/B Cm Adim | Bb7sus4 Bb7 Eb Eb |
Abm/Eb Abm/Eb Eb Eb | Abm/Eb Abm/Eb Eb Eb | Bb7/Eb Bb7/Eb Eb F7/A | Bb7sus4 Bb7 Eb Eb |
Abm Abm Eb Eb | Abm Abm Eb F7/A | Bb7sus4 G7/B Cm F7/A | Bb7 | % | % | % | Eb | %
""".replace("\n", " ")


def c(k: int) -> F:
    """Começo do compasso k da partitura, já no tempo da música. Do 33 em diante contam os três compassos da cadência."""
    t = F(1, 2) + 6 * (k - 1)
    return t if k < 16 else t - (VOLTA - CORTE)


def monta() -> Arranjo:
    f = Fonte("026-noturno-op9-n2")
    a = Arranjo(26, "noturno-op9-n2", "Noturno Op. 9 nº 2", "Nocturne Op. 9 No. 2", "classicos", tom=(3, False), formula=(1, 8), bpm=70, fonte=f,
                compositor="Frédéric Chopin", ano="1832",
                curiosidade="Chopin tinha pouco mais de 20 anos quando escreveu os três noturnos do Op. 9, os primeiros que publicou.",
                curiosidade_en="Chopin was in his early twenties when he wrote the three nocturnes of Op. 9, the first ones he published.")
    a.formula(F(1, 2), 12, 8)
    a.fim = c(38)
    sala = dict(reverb=0.3)
    mel = a.faixa("MELODY", "piano", "Melodia", **sala)
    acordes = a.faixa("HARMONY", "piano", "Mão esquerda", nivel=-1, **sala)
    baixo = a.faixa("BASS", "piano", "Baixo", nivel=-4, **sala)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas ao fundo", nivel=-3, pan=-0.2, reverb=0.45)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinete", nivel=-6, pan=0.25, reverb=0.4)
    celesta = a.faixa("ARPEGGIO", "celesta", "Celesta", nivel=-6, pan=0.3, reverb=0.5)
    fundo = a.faixa("SUB", "double-bass", "Contrabaixo", nivel=-8, reverb=0.3)

    for de, ate, em in TRECHOS:
        a.melodia(de, ate, em)
    tema = list(mel.sons)

    direita, esquerda = monta_trechos(f, TRECHOS, 0), monta_trechos(f, TRECHOS, 1)
    # pedal: troca a cada pulso, e a cada dois onde o baixo fica preso; na cadência segura até o fim
    presos = [(c(29), c(29) + 3), (c(30), c(30) + 3), (c(32), c(36))]
    trocas = [F(1, 2) + PULSO * k for k in range(int((a.fim - F(1, 2)) / PULSO) + 1)]
    trocas = [t for t in trocas if not any(x < t < y for x, y in presos)]
    solta = lambda t: min((x for x in trocas if x > t), default=a.fim)
    andante = corta(esquerda, c(12) + 3, c(13))  # aqui a esquerda caminha, sem o desenho de baixo e acordes
    graves = [s for s in ataques(menos(esquerda, andante)) if (s.inicio in trocas or c(32) <= s.inicio < c(32) + 1) and s.altura <= 52] + inferior(andante)
    baixo.poe([replace(s, duracao=solta(s.inicio) - s.inicio) if s not in andante else s for s in graves])
    resto = menos(esquerda, graves)
    acordes.poe([replace(s, duracao=max(s.duracao, solta(s.inicio) - s.inicio)) if s not in andante else s for s in resto])
    acordes.poe(menos(direita, tema), forca=3)

    # enfeites da edição: o grupeto do c. 2 e os trinados dos c. 7 e 15, com a terminação
    do_grupeto = c(2) + 1
    doze = F(1, 12)
    k = next(i for i, s in enumerate(mel.sons) if s.inicio == do_grupeto)
    mel.sons[k] = replace(mel.sons[k], duracao=2 * doze)
    for i, altura in enumerate([74, 72, 71, 72]):
        a._enfeita(mel, Som(do_grupeto + doze * (i + 2), doze, altura, -5), do_grupeto)
    for t in (c(7), c(15)):
        a.trinado(t, 2, ate=t + F(5, 4))
        a.apojatura(t + F(11, 8), [76])
    a.apojatura(c(24) + F(23, 8), [77], F(1, 16))  # a fonte junta o Fá e o Sol desta escada no mesmo instante
    a.fermata(F(3))

    # o halo: as cordas na segunda volta, e o clarinete na parte do meio e na coda
    harmonia = a.acordes(progressao(HARMONIA, F(6), F(1, 2)))
    # na descida cromática do fim do c. 12 o acorde muda a cada colcheia: o piano fica só, e o halo volta com o tema
    descida = c(12) + 3
    for x, y in [(c(5), c(9)), (c(9), descida), (c(13), c(24) + 6), (c(25), c(32) + 3), (c(36), a.fim)]:
        cordas.poe(sem_choques(camada(harmonia, x, y, (53, 68)), tema))
    for x, y in [(c(9), descida), (c(25), c(29))]:
        clarinete.poe(contracanto(harmonia, x, y, (58, 70), tema, PULSO))
    for x, y in [(c(9), c(13)), (c(29), c(32) + 3), (c(36), a.fim)]:
        fundo.poe([s for s in corta(baixo.sons, x, y) if 28 <= s.altura <= 48 and s.inicio in trocas])
    celesta.poe([s for s in corta(tema, c(33) + 1, c(35) + 3)])

    for k, tipo, rotulo in [(1, "A", "O tema"), (5, "A", "O tema enfeitado"), (9, "B", "Resposta do clarinete"), (13, "A", "O tema volta"),
                            (25, "C", "Despedida"), (29, "BUILD", "Com força"), (32, "BREAK", "Cadência"), (36, "OUTRO", "Último acorde")]:
        a.secao(c(k), tipo, rotulo)
    a.secoes[0] = (F(0), "A", "O tema")
    a.dinamica((0, 62), (c(2) + 3, 70), (c(4), 64), (c(5), 58), (c(6) + 3, 70), (c(8), 62), (c(9), 58), (c(10), 62), (c(11) + 3, 78), (c(12) + 2, 82),
               (c(13), 62), (c(14) + 3, 76), (c(24), 74), (c(24) + 6, 58), (c(25), 58), (c(26), 54), (c(27) + 4, 74), (c(28), 72), (c(28) + 4, 56),
               (c(29), 62), (c(30), 72), (c(30) + 3, 88), (c(31) + 3, 102), (c(32), 104), (c(32) + 4, 88), (c(33) + 1, 64), (c(34), 78), (c(35), 72),
               (c(35) + 5, 50), (c(36), 50), (c(37), 46), (a.fim, 38))
    for x, y in [(F(0), c(2)), (c(2), c(4) + F(11, 2)), (c(4) + F(11, 2), c(6)), (c(6), c(9)), (c(9), c(11)), (c(11), c(13)), (c(13), c(14)), (c(14), c(25)),
                 (c(25), c(27)), (c(27), c(29)), (c(29), c(31) + F(9, 2)), (c(36), a.fim)]:
        a.frase(x, y, 6)
    # rubato: cada frase segura o fim; a cadência começa parada, corre e pousa
    a.respira(c(3), 0.92, PULSO)
    for t in (c(4) + 3, c(8) + 3, c(24) + 3, c(28) + 3):
        a.respira(t, 0.82, PULSO)
    for t in (c(5) - F(1, 2), c(9), c(25)):
        a.respira(t, 0.85, F(1))
    a.andamento(c(9), 73)
    a.desliza(c(12), c(13), 58)
    a.andamento(c(13), 69)
    a.andamento(c(25), 66)
    a.andamento(c(29), 70)
    a.desliza(c(30), c(31) + 3, 80)
    a.desliza(c(31) + 3, c(32), 62)
    a.andamento(c(32), 74)
    a.andamento(c(33) + 1, 66)
    a.desliza(c(33) + 1, c(34) + 3, 128)
    a.desliza(c(35), c(35) + 4, 84)
    a.desliza(c(35) + 4, c(36), 50)
    a.andamento(c(36), 62)
    a.desliza(c(36) + 3, c(37) + 3, 46)
    return a
