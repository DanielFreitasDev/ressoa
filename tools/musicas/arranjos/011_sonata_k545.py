"""Sonata K. 545, primeiro movimento, para clarinete, fagote e cordas. O movimento inteiro, sem as repetições.

O clarinete canta a mão direita. A mão esquerda se reparte: o baixo de Alberti do tema vai para o pizzicato, as figuras que
correm e as respostas do desenvolvimento para a viola, as escalas para o fagote e o baixo para o violoncelo.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, menos, toca

NO_PIZZICATO = (1, 2, 3, 4, 22, 23, 42, 43, 44, 45, 67, 68)
NA_VIOLA = (13, 14, 15, 16, 17, 24, 25, 58, 59, 60, 61, 62, 69, 70)
RESPOSTAS = (18, 19, 20, 21, 35, 36, 37, 38, 39, 40, 63, 64, 65, 66)
ESCALAS = (11, 31, 32, 50, 51, 52, 53, 56)


def monta() -> Arranjo:
    f = Fonte("011-sonata-k545")
    c = lambda compasso, t=0: f.compasso(compasso) + F(t)
    a = Arranjo(11, "sonata-k545", "Sonata em Dó maior, K. 545", "Sonata in C major, K. 545", "classicos", tom=(0, False), formula=(4, 4), bpm=132, fonte=f,
                compositor="Wolfgang Amadeus Mozart", ano="1788",
                curiosidade="Mozart a anotou no seu catálogo como \"uma pequena sonata para principiantes\". Ela só foi publicada em 1805, "
                            "depois da morte dele.",
                curiosidade_en="Mozart entered it in his own catalogue as \"a little sonata for beginners\"; it was only published in "
                               "1805, after his death.")
    a.fim = f.fim
    mel = a.faixa("MELODY", "clarinet", "Clarinete", reverb=0.2)
    violino = a.faixa("COUNTER", "violin", "Violino, dobra e segunda voz", nivel=-2, pan=-0.3, reverb=0.2)
    respostas = a.faixa("COUNTER", "viola", "Viola, respostas", nivel=8, pan=0.3, reverb=0.2)
    fagote = a.faixa("COUNTER", "bassoon", "Fagote, escalas", nivel=6, pan=-0.15, reverb=0.2)
    viola = a.faixa("HARMONY", "viola", "Viola, figuras e acordes", nivel=1, pan=0.3, reverb=0.2)
    pizzicato = a.faixa("ARPEGGIO", "pizzicato", "Pizzicato", nivel=8, pan=0.1, reverb=0.2)
    cello = a.faixa("BASS", "cello", "Violoncelo", nivel=-3, pan=0.15, reverb=0.2)

    a.melodia(F(0), f.fim, F(0))
    escrita = list(mel.sons)
    direita, esquerda = f.le(F(0), f.fim, 0), f.le(F(0), f.fim, 1)
    violino.poe(menos(direita, escrita))

    def linha_do_baixo(sons: list[Som], passo: F) -> list[Som]:
        """A nota mais grave de cada `passo`, segura até mudar, uma oitava abaixo do que a mão esquerda toca."""
        grupos: dict[F, Som] = {}
        for s in sons:
            em = s.inicio // passo * passo
            if em not in grupos or s.altura < grupos[em].altura:
                grupos[em] = s
        saida: list[Som] = []
        for em, s in sorted(grupos.items()):
            if saida and saida[-1].altura == s.altura - 12 and em % 2:
                saida[-1] = Som(saida[-1].inicio, em + passo - saida[-1].inicio, s.altura - 12)
            else:
                # a resposta em arpejo começa depois de uma pausa, e o baixo entra junto com ela
                saida.append(Som(max(em, min(x.inicio for x in sons if x.inicio >= em)), passo, s.altura - 12))
        return saida

    for n in range(1, 74):
        fim = f.fim if n == 73 else c(n + 1)
        sons = [s for s in esquerda if c(n) <= s.inicio < fim]
        if n in NO_PIZZICATO:
            pizzicato.poe(sons)
            cello.poe(toca(linha_do_baixo(sons, F(2)), 0.9))
        elif n in NA_VIOLA:
            viola.poe(toca(sons, 0.85))
            if n not in (13, 58):  # a figura abre sozinha, como na partitura
                cello.poe(toca(linha_do_baixo(sons, F(1, 2) if n in (15, 17, 60, 62) else F(1)), 0.9))
        elif n in RESPOSTAS:
            ligeiras = [s for s in sons if s.inicio % 2 != 0 or s.duracao < 1]
            respostas.poe(ligeiras)
            firmes = menos(sons, ligeiras)
            cello.poe([s for s in firmes if s.altura == min(x.altura for x in firmes if x.inicio == s.inicio)])
            viola.poe([s for s in firmes if s.altura != min(x.altura for x in firmes if x.inicio == s.inicio)])
            if n < 30 or n > 60:
                cello.poe(toca(linha_do_baixo([s for s in sons if s.duracao < 1], F(2)), 0.85))
        elif n in ESCALAS:
            fagote.poe(sons)
            passo = F(1) if n in (11, 56) else F(2)
            graves = [min((s for s in sons if c(n) + k * passo <= s.inicio < c(n) + (k + 1) * passo), key=lambda s: s.inicio) for k in range(int(4 / passo))]
            cello.poe([Som(s.inicio, F(1), s.altura) for s in graves])
        else:
            for s in sons:
                baixo = s.altura == min(x.altura for x in sons if x.inicio == s.inicio)
                (cello if baixo else viola).poe([s])
                if baixo and n in (26, 27, 28, 29, 30, 71, 72, 73):
                    fagote.poe([s], forca=-6)

    # na segunda vez de cada ideia o violino dobra o clarinete, uma oitava abaixo
    for de, ate in ((c(16), c(18)), (c(26), c(26, 1)), (c(42), c(50)), (c(61), c(63)), (c(67), c(71))):
        violino.poe([s for s in escrita if de <= s.inicio < ate and s.altura >= 67], transpoe=-12)

    for t in (c(4, 1), c(15), c(17), c(45, 1), c(60), c(62)):
        a.trinado(t, 2)
    for t, saida in ((c(25), [79, 81]), (c(70), [72, 74])):
        a.trinado(t, 2, figura=F(1, 6), ate=t + F(23, 6))
        a.apojatura(t + 4, saida)
    for t, altura in ((c(22, 2), 71), (c(22, 3), 75), (c(23), 80), (c(67, 2), 73), (c(67, 3), 73), (c(68, 2), 80), (c(68, 3), 80)):
        a.apojatura(t, [altura])

    a.acordes(acordes_das_notas(direita + esquerda, F(0), a.fim, F(2)))

    a.secao(F(0), "A", "Tema")
    a.secao(c(5), "B", "Escalas")
    a.secao(c(13), "C", "Segundo tema")
    a.secao(c(18), "C", "Pergunta e resposta")
    a.secao(c(29), "BRIDGE", "Desenvolvimento em menor")
    a.secao(c(42), "A", "Volta do tema, em Fá")
    a.secao(c(50), "B", "Escalas no baixo")
    a.secao(c(58), "C", "Segundo tema, em casa")
    a.secao(c(63), "C", "Pergunta e resposta, mais aguda")
    a.secao(c(71), "OUTRO", "Fecho")
    for compasso, tonica, menor in ((13, 7, False), (29, 7, True), (33, 2, True), (42, 5, False), (50, 0, False)):
        a.tom(c(compasso), tonica, menor)

    a.dinamica((0, 66), (c(4, 3), 70), (c(5), 60), (c(9), 68), (c(11), 80), (c(12, 2), 86), (c(13), 58), (c(14), 64), (c(16), 60), (c(18), 72), (c(21, 3), 66),
               (c(22), 68), (c(24), 82), (c(26), 90), (c(28, 2), 94), (c(29), 88), (c(30), 70), (c(31), 74), (c(33), 84), (c(35), 74), (c(37), 82),
               (c(40), 66), (c(41), 62), (c(41, 3), 72), (c(42), 74), (c(45, 3), 76), (c(46), 64), (c(50), 74), (c(54), 76), (c(56), 86), (c(57, 2), 90),
               (c(58), 58), (c(59), 66), (c(61), 60), (c(63), 72), (c(66), 84), (c(67), 72), (c(69), 90), (c(71), 96), (c(73), 102))
    for de, ate in ((1, 3), (3, 5), (5, 9), (9, 13), (14, 16), (16, 18), (18, 22), (22, 26), (26, 29), (29, 33), (33, 37), (37, 42), (42, 44), (44, 46), (46, 50),
                    (50, 54), (54, 58), (59, 61), (61, 63), (63, 67), (67, 71), (71, 73)):
        a.frase(c(de), c(ate), 6)
    a.respira(c(13), 0.93)
    a.respira(c(29), 0.93)
    a.respira(c(42), 0.85, F(2))
    a.respira(c(58), 0.93)
    a.desliza(c(72), c(73, 2), 108)
    a.acorde_final(2.1)
    return a
