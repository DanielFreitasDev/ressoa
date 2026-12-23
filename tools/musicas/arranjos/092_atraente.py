"""Atraente, para flauta e piano, como nas rodas de Chiquinha e Callado; depois chegam cavaquinho, violão, oficleide e clarinete.

Melodia e cifra vêm da edição para piano do Acervo Digital Chiquinha Gonzaga, e a mão esquerda foi copiada do mesmo PDF
(ref-acervo-piano-cifra.pdf). Forma: introdução, polca duas vezes, gracioso, polca, trio duas vezes e polca. A passagem
do trio para a última polca é a da edição para flauta de 1932.
"""

from fractions import Fraction as F

from abc_leitor import le_abc
from arranjo import Arranjo, Fonte, Som, cifra, corta, move, toca
from levadas import PANDEIRO, TRIANGULO, acordes, contracanto, percussao, sem_choques
from partitura import notas

BARRA = F(2)
BPM = 94


def p(baixo: str, *acorde: str) -> str:
    """Polca: baixo, e o acorde em três toques. Um segundo acorde troca o último toque."""
    a, b = acorde[0], acorde[-1]
    return f"{baixo}2z{a} {a}2{b}2 |"


def g(baixo: str, *acorde: str) -> str:
    """O mesmo com o segundo tempo vazio, como na parte graciosa."""
    a, b = acorde[0], acorde[-1]
    return f"{baixo}2z{a} z2{b}2 |"


DO7, FA, SOL7, LA7, RE = "[G,B,CE]", "[A,CF]", "[G,=B,F]", "[A,^CG]", "[A,DF]"
INTRO = "[CE]2A2B2[^FA]2 | [GB]2A2B2[^FA]2 | [GB]2[^FA]2[GB]2[^FA]2 | [GB]2[^FA]2[GB]2[^FA]2 |"
POLCA = " ".join((p("C,", DO7), p("C,", "[B,CE]"), p("C,", FA), p("C,", FA, "[_A,CF]"), p("G,", "[G,CE]"), p("G,,", SOL7), p("C,", DO7), "[B,CEG]4 z4 |",
                  p("C,", DO7), p("C,", DO7), p("C,", FA), p("B,,", "[B,DG]", "[B,_DG]"), p("C,", FA), "D,2[G,=B,F]2 E,2[_B,CG]2 |", p("F,", FA)))
GRACIOSO = " ".join((g("[A,,,A,,]", LA7), g("[A,,,A,,]", LA7), g("[D,,D,]", RE), g("[F,,F,]", RE, "[_A,DF]"), g("G,", "[CE]"), g("[G,,,G,,]", SOL7),
                     g("[C,,C,]", "[G,CE]"), "[C,E,G,C]4 z4 |", g("A,,", LA7), g("A,,", LA7), g("D,", RE), g("F,", RE, "[_A,DF]"), g("G,", "[CE]"),
                     g("G,", "[=B,F]"), INTRO, "[GB]4 z4 |"))
SIB = "[F,B,D]"
TRIO_8 = (f"B,,2{SIB}2 D,2{SIB}2 | E,2z[G,C] z2=E,2 | F,2[A,C]2 F,2[A,C]2 | B,,2z{SIB} z2{SIB}2 | D,2[F,B,F]2 _D,2[F,B,F]2 | "
          "C,2[A,CF]2 [A,CF]2[A,CF]2 | C,2[B,C=E]2 [B,CE]2[B,CE]2 | F,2[A,CF]2 F,2[A,C_E]2 |")
TRIO = (f"{TRIO_8} B,,2{SIB}2 D,2{SIB}2 | E,2z[G,C] z2=E,2 | F,2[A,C]2 F,2[A,C]2 | B,,2{SIB}2 {SIB}2{SIB}2 | B,2[DF]2 _A,2[=B,DF]2 | "
        "G,2[CE]2 E,2[_G,CE]2 | F,2[B,D]2 F,2[A,CE]2 | [B,D]4 [B,,B,]4 |")
# notas de dentro da mão direita
GRACIOSO_DIREITA = "[^ce]2[ce]2 [ce]2[ce]2 | [^ce]2[ce]2 [ce]2^c2 | [df]2[df]2 [df]2[df]2 | [df]2[df]2 [df]2[df]2 | e2e2 z4 |"
TRIO_DIREITA = "z2F2 z2F2 | z8 | z2E2 z2E2 | z8 | z2f2 z2f2 | z8 | z8 | z8 | z2F2 z2F2 | z8 | z2E2 z2E2 | z8 | z2f2 z4 | z8 | z8 | z4 [df]4 |"


def le(texto: str, tom: str = "F") -> list[Som]:
    return [Som(n.inicio, n.duracao, n.altura) for n in notas(le_abc(f"X:1\nT:Atraente\nM:2/4\nL:1/16\nK:{tom}\n{texto}]"), 0, absoluto=True)]


def baixos(sons: list[Som]) -> list[Som]:
    """A nota mais grave no começo de cada compasso e, no resto dele, só o que a mão esquerda toca sem acorde."""
    por_ataque: dict[F, list[int]] = {}
    for s in sons:
        por_ataque.setdefault(s.inicio, []).append(s.altura)
    sozinho = lambda t: t % BARRA == 0 or len({n % 12 for n in por_ataque[t]}) == 1
    grave = {t: min(n for n in ns if n >= 40) for t, ns in por_ataque.items() if sozinho(t)}
    return [s for s in sons if grave.get(s.inicio) == s.altura and s.altura <= 58]


def monta() -> Arranjo:
    f = Fonte("092-atraente")
    a = Arranjo(92, "atraente", "Atraente", "Atraente (Attractive)", "brasil", tom=(5, False), formula=(2, 4), bpm=BPM, fonte=f,
                compositor="Chiquinha Gonzaga", ano="1877",
                curiosidade="Nasceu numa roda de choro, na casa do compositor Henrique Alves de Mesquita, e foi publicada em fevereiro "
                            "de 1877.",
                curiosidade_en="It was born at a choro gathering in the home of the composer Henrique Alves de Mesquita, and published "
                               "in February 1877.")
    c = f.compasso
    em = lambda k: BARRA * k
    A1, A2, B, A3, T1, T2, A4, FIM = (em(k) for k in (5, 21, 37, 56, 72, 88, 104, 119))
    a.fim = em(121)
    a.faixa("MELODY", "flute", "Flauta", reverb=0.2)
    piano = a.faixa("HARMONY", "piano", "Piano", nivel=4, pan=-0.1, reverb=0.2)
    cavaco = a.faixa("HARMONY", "ukulele", "Cavaquinho", nivel=0, pan=0.35)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinete", nivel=-1, pan=-0.35, reverb=0.2)
    oficleide = a.faixa("COUNTER", "bassoon", "Fagote, no lugar do oficleide", nivel=1, pan=0.2, reverb=0.2)
    violao = a.faixa("BASS", "guitar", "Violão, baixos", nivel=3, pan=0.1)
    ritmo = a.faixa("DRUMS", "kit-brazil", "Pandeiro e triângulo", nivel=-7)

    trechos = [(c(1), c(22), F(0)), (c(6), c(21), A2), (c(22), c(42), em(36)), (c(6), c(21), A3), (c(42), c(59), em(71)), (c(43), c(58), T2),
               (c(58), c(58) + F(1, 4), em(103)), (c(5) + F(1, 4), c(21), em(103) + F(1, 4)), (c(22), c(22) + F(1, 2), FIM), (c(22), c(22) + F(1, 2), FIM + 1)]
    canto = [s for de, ate, onde in trechos for s in a.melodia(de, ate, onde)]
    lido = "a transcrição trocou esta nota; o PDF da mesma edição e a edição para flauta de 1932 (compasso de mesmo número) escrevem outra"
    a.corrige(B + c(29) - c(23) + F(5, 4), 76, lido)
    a.corrige(B + c(29) - c(23) + F(7, 4), 72, lido)
    a.corrige(B + c(32) - c(23) + F(3, 2), 76, lido)
    for t in (T1, T2):
        a.corrige(t + c(49) - c(43) + F(7, 4), 76, "o bequadro do compasso 49 vale para os dois Mi, na mesma linha da pauta; a edição para flauta de 1932 "
                                                   "(compasso 48) escreve o bequadro nas duas vezes")
    a.fermata(F(3))
    canto = next(x for x in a.faixas if x.papel == "MELODY").sons[:]
    # apojaturas da introdução e da volta dela (compassos 37 a 40), sempre meio tom abaixo da nota
    for t in (F(0), B + c(37) - c(23)):
        for s in canto:
            if t < s.inicio < t + 4 * BARRA:
                a.apojatura(s.inicio, [s.altura - 1])
    # os pontos de staccato dos compassos 27 a 29
    solta = (B + c(27) - c(23), B + c(30) - c(23))
    melodia = next(x for x in a.faixas if x.papel == "MELODY")
    melodia.sons = [Som(s.inicio, s.duracao * F(3, 5), s.altura, s.forca) if solta[0] <= s.inicio < solta[1] else s for s in melodia.sons]

    harmonia = a.acordes([(F(0), x) for _, x in f.cifras(c(6), c(7))[:1]])
    harmonia += a.acordes(sorted(f.cifras_dos_trechos(trechos[:8]), key=lambda x: x[0]))
    harmonia += a.acordes([(FIM, f.cifras(c(20), c(21))[0][1])])
    # o compasso 44 tem cifra de Mi bemol nas duas edições do Acervo; faltou em a.abc
    harmonia += a.acordes([(t + BARRA, cifra("Eb")) for t in (T1, T2)])
    harmonia.sort(key=lambda x: x[0])

    # a mão esquerda inteira, em cada parte: (texto, tom, onde)
    polca, casa, solto = le(POLCA), le("[F,A,CF]4 z4 |"), le("[F,A,CF]2z2 z4 |")
    maos = [(le(INTRO + "[GB]4 z4 |"), F(0)), (polca, A1), (casa, em(20)), (polca, A2), (solto, em(36)), (le(GRACIOSO), B), (polca, A3), (casa, em(71)),
            (le(TRIO, "Bb"), T1), (le(TRIO, "Bb")[:-3], T2), (polca, A4)]
    for sons, t in maos:
        # com o violão presente, o piano larga os baixos em oitava e fica com o acorde
        piano.poe([s for s in toca(sons, 0.8) if s.altura >= (43 if t < A2 else 52)], t)
        if t >= A2:
            violao.poe([Som(s.inicio, max(s.duracao, F(1, 2)), s.altura) for s in baixos(corta(sons, F(0), em(20)))], t)
    piano.poe(toca(le(GRACIOSO_DIREITA), 0.8), B + 8 * BARRA)
    for t in (T1, T2):
        piano.poe(toca(le(TRIO_DIREITA, "Bb"), 0.8), t, forca=-3)
    piano.sons = [s for s in piano.sons if not em(103) <= s.inicio < em(104)]
    piano.poe([Som(em(103), F(1), n) for n in (58, 62, 65)])
    violao.poe([Som(em(103), F(1), 46)])

    polca_curta = [(F(1, 2), F(1, 4), 2), (F(3, 4), F(1, 4), -4), (F(3, 2), F(1, 4), 0), (F(7, 4), F(1, 4), -4)]
    for de, ate, chao in ((A2, em(36), 60), (B + 8 * BARRA, B + 14 * BARRA, 62), (A3, em(71), 60), (T1, T2, 59), (T2, em(103), 59), (A4, FIM, 60)):
        cavaco.poe(sem_choques(acordes("choro", harmonia, de, ate, (chao, chao + 14), canto, ritmo=polca_curta), canto))
    # oficleide: entra no gracioso e conversa com a flauta até o fim
    oficleide.poe(contracanto(harmonia, B, B + 14 * BARRA, (50, 64), canto, F(2)))
    oficleide.poe(contracanto(harmonia, A3, em(71), (50, 64), canto, F(1)), forca=-1)
    oficleide.poe(contracanto(harmonia, T2, em(103), (50, 63), canto, F(1)))
    oficleide.poe(contracanto(harmonia, A4, FIM, (50, 64), canto, F(1)), forca=2)
    # no fim dos compassos 44 e 52 a mão esquerda passa sozinha por Mi natural: quem toca Mi bemol se cala
    for passa in (t + BARRA * k + F(3, 2) for t in (T1, T2) for k in (1, 9)):
        cavaco.sons = [s for s in cavaco.sons if not passa <= s.inicio < passa + F(1, 2)]
        presas = [s for s in oficleide.sons if s.inicio < passa < s.fim]
        oficleide.sons = [s for s in oficleide.sons if s not in presas]
        for s in presas:
            oficleide.sons += [Som(ini, fim - ini, s.altura, s.forca) for ini, fim in ((s.inicio, passa), (passa + F(1, 2), s.fim)) if fim > ini]
    # clarinete: dobra os staccatos uma oitava abaixo, puxa o trio repetido e fecha a última polca
    dobra = lambda de, ate: [Som(s.inicio, s.duracao, s.altura - 12) for s in canto if de <= s.inicio < ate and s.altura - 12 >= 50]
    clarinete.poe(toca(dobra(*solta), 0.6))
    clarinete.poe(dobra(T2, em(103)), forca=-2)
    clarinete.poe(dobra(A4 + 4 * BARRA, A4 + 7 * BARRA))
    clarinete.poe(dobra(A4 + 8 * BARRA, FIM))

    ritmo.poe(percussao("choro", T1, T2, 8, {PANDEIRO}))
    ritmo.poe([Som(T2 + BARRA * k + q, F(1, 4), TRIANGULO, -6) for k in range(0, 15) for q in (F(1, 2), F(3, 2))])
    ritmo.poe(percussao("choro", T2, em(103), 8, {PANDEIRO}))
    ritmo.poe(percussao("choro", A4, FIM, 8, {PANDEIRO}, forca=3))

    # "para terminar": dois acordes de Fá, o último preso
    for t, dur in ((FIM, F(1, 2)), (FIM + 1, F(3))):
        piano.poe([Som(t, dur, n, 3) for n in (53, 57, 60, 65, 69)])
        violao.poe([Som(t, dur, 41, 4)])
        cavaco.poe([Som(t + F(j, 24), dur - F(j, 24), n, 2) for j, n in enumerate((65, 69, 72))])
        oficleide.poe([Som(t, dur, 53)])
        clarinete.poe([Som(t, dur, 81, -4)])
        ritmo.poe([Som(t, F(1, 4), PANDEIRO, 6)])

    for t, tipo, rotulo in ((F(0), "INTRO", "Brilhante"), (A1, "A", "Polca, flauta e piano"), (A2, "A", "Polca, com cavaquinho e violão"), (B, "B", "Gracioso"),
                            (A3, "A", "Volta da polca"), (T1, "C", "Trio em Si bemol"), (T2, "C", "Trio, com clarinete"), (A4, "A", "Última polca"),
                            (FIM, "OUTRO", "Para terminar")):
        a.secao(t, tipo, rotulo)
    a.tom(T1, 10, False)
    a.tom(A4, 5, False)
    a.excecao("tom", "a armadura é de Fá maior, mas o tema mora na dominante, Dó com sétima, e só resolve no fim de cada parte", em=0)
    a.dinamica((0, 86), (em(2), 84), (em(4) - 1, 66), (em(4), 76), (A1, 70), (A1 + 12, 80), (A1 + 16, 72), (A1 + 24, 78), (A2 - 1, 82), (A2, 76), (A2 + 12, 86),
               (A2 + 16, 78), (B - 2, 86), (B, 72), (B + 8, 82), (B + 16, 70), (B + 16, 84), (B + 26, 92), (B + 34, 78), (A3 - 2, 72), (A3, 74), (A3 + 12, 84),
               (T1 - 2, 80), (T1, 86), (T1 + 16, 84), (T2 - 2, 88), (T2, 80), (T2 + 12, 88), (A4 - 2, 90), (A4, 84), (A4 + 12, 94), (A4 + 16, 86), (FIM, 98), (a.fim, 98))
    for t in (A1, A2, A3, A4):
        for k in range(4):
            a.frase(t + 8 * k, min(t + 8 * k + 8, FIM), 6)
    for t in (B, B + 16):
        for k in range(2):
            a.frase(t - F(3, 2) + 8 * k, t + F(13, 2) + 8 * k, 6)
    for t in (T1, T2):
        for k in range(4):
            a.frase(t + 8 * k, t + 8 * k + 8, 6)
    # fermatas da partitura: a flauta segura o Lá antes de cada volta do tema
    for t, bpm in ((em(4) + 1, 44), (A1 + 15, 58), (em(20) + 1, 52), (A2 + 15, 62), (B + 37, 48), (A3 + 15, 62), (em(103) + 1, 44), (A4 + 15, 66)):
        a.andamento(t, bpm)
        a.andamento(t + F(1, 2), BPM)
    a.respira(B, 0.9)
    a.respira(T1, 0.85)
    a.desliza(FIM - 2, FIM + 1, 66)
    return a
