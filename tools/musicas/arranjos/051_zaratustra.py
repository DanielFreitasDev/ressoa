"""Assim Falou Zaratustra, abertura: pedal de órgão, três chamadas de trompete e o tutti. Peça inteira (21 compassos).

A fonte é a redução a quatro mãos de Otto Singer, que escreve os tremolos como notas presas; aqui eles voltam a tremer.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, corta, progressao
from levadas import BUMBO, PRATO


def c(k: int) -> F:
    return F(4 * (k - 1))


def tremolo(sons: list[Som], figura: F = F(1, 6)) -> list[Som]:
    """Repete cada nota bem depressa até o fim dela, com o arco indo e voltando."""
    return [Som(s.inicio + k * figura, min(figura, s.duracao - k * figura), s.altura, -3 * (k % 2)) for s in sons for k in range(int(s.duracao / figura))]


def rufo(de: F, ate: F, altura: int, forca: int, chega: int, figura: F = F(1, 6)) -> list[Som]:
    n = int((ate - de) / figura)
    return [Som(de + k * figura, figura, altura, forca + round((chega - forca) * k / n)) for k in range(n)]


def monta() -> Arranjo:
    f = Fonte("051-zaratustra")
    a = Arranjo(51, "zaratustra", "Assim Falou Zaratustra, abertura", "Also sprach Zarathustra, opening", "classicos", tom=(0, False), formula=(4, 4), bpm=69,
                fonte=f, compositor="Richard Strauss", ano="1896",
                curiosidade="A fanfarra ficou mundialmente conhecida pelo filme 2001: Uma Odisseia no Espaço, de 1968.",
                curiosidade_en="The fanfare became famous worldwide through the 1968 film 2001: A Space Odyssey.")
    a.fim = c(22)
    cordas = a.faixa("MELODY", "string-ensemble", "Violinos e madeiras", pan=-0.15, reverb=0.4)
    trompetes = a.faixa("COUNTER", "trumpet", "Trompetes", nivel=10, pan=0.1, reverb=0.4)
    trombones = a.faixa("HARMONY", "trombone", "Trombones", nivel=12, pan=0.25, reverb=0.4)
    tremor = a.faixa("HARMONY", "string-ensemble", "Cordas em tremolo", nivel=8, pan=-0.3, reverb=0.4)
    orgao = a.faixa("BASS", "pipe-organ", "Órgão, pedal e acorde", nivel=2, reverb=0.45)
    fundo = a.faixa("SUB", "sub", "Pedal mais grave", nivel=0, reverb=0.0, mono=True)
    timpano = a.faixa("EFFECTS", "timpani", "Tímpano", nivel=15, pan=0.05, reverb=0.35)
    percussao = a.faixa("DRUMS", "kit-orchestra", "Bumbo e pratos", nivel=2, reverb=0.4)

    # a melodia chega ao Dó mais agudo dos violinos; o trompete a dobra e, no tutti, fica uma oitava abaixo, como na orquestra
    tema = a.melodia(c(5), c(21), c(5))
    a.fermata(F(17, 2))
    trompetes.poe(corta(tema, c(5), c(15)))
    trompetes.poe(corta(tema, c(15), c(21)), transpoe=-12)
    # nas chamadas quem canta é o trompete: as cordas só dão corpo
    cordas.automatiza("vol", [(F(0), -9.0), (c(6) + 3, -9.0), (c(6) + F(15, 4), 0.0), (c(8), 0.0), (c(9), -9.0), (c(10) + 3, -9.0), (c(10) + F(15, 4), 0.0),
                              (c(12), 0.0), (c(13), -8.0), (c(14) + 3, -8.0), (c(14) + F(15, 4), 0.0)])

    direita, esquerda = f.le(F(0), a.fim, 0), f.le(F(0), a.fim, 1)
    linha = {(s.inicio, s.altura) for s in tema}
    recheio = [s for s in direita if (s.inicio, s.altura) not in linha and s.inicio >= c(6) + 3]
    trompetes.poe([s for s in recheio if 64 <= s.altura <= 72], forca=-8)
    longos = [s for s in recheio if s.duracao >= 1 and s.altura >= 63]
    tremor.poe(tremolo(longos))
    tremor.poe([s for s in recheio if s.duracao < 1 and s.altura >= 63])

    chamadas_do_timpano = [s for s in esquerda if c(8) <= s.inicio < c(10) or c(12) <= s.inicio < c(14)]
    trombones.poe([s for s in esquerda if s not in chamadas_do_timpano])
    # as batidas do tímpano estão na partitura: Dó e Sol em tercinas, da batida forte para a espera
    timpano.poe([Som(s.inicio, F(1, 2), s.altura, 6 if s.inicio % 1 == 0 else 0) for s in chamadas_do_timpano])

    pedal = f.le(F(0), a.fim, 2)
    orgao.poe([s for s in pedal if s.altura >= 36])
    orgao.poe([Som(s.inicio, s.duracao, s.altura + 12) for s in pedal if 29 <= s.altura < 36 and s.inicio < c(18)])
    orgao.poe([Som(c(19), a.fim - c(19), n) for n in (55, 60, 64)])  # o órgão segura o acorde quando a orquestra para
    # sub: a oitava de baixo do pedal; no último compasso só resta o órgão
    fundo.poe([s for s in pedal if s.altura < 36])
    fundo.poe([Som(c(21), F(4), 24)])

    # c. 15 a 21: os toques e os rufos são os da partitura de orquestra
    for t, ate in ((c(15) + 2, c(16)), (c(16) + 2, c(17))):
        timpano.poe(rufo(t, ate, 48, -12, -2) + [Som(ate, F(1, 2), 48, 4)])
    timpano.poe([Som(c(17) + 3, F(1, 2), 52), Som(c(17) + F(7, 2), F(1, 2), 48), Som(c(18), F(1), 43, 2), Som(c(18) + 2, F(1), 48, 2), Som(c(18) + 3, F(1), 43, 4)])
    timpano.poe(rufo(c(19), c(21), 48, -12, 4) + [Som(c(21), F(1), 48, 8)])
    percussao.poe(rufo(c(1) + 2, c(5), BUMBO, -14, -6, F(1, 4)))
    percussao.poe(rufo(c(15), c(17), BUMBO, -14, -4) + rufo(c(19), c(21), BUMBO, -14, 2))
    for t in (c(7), c(11), c(15), c(17) + 1, c(19), c(21)):
        percussao.poe([Som(t, F(1), BUMBO, 6), Som(t, F(4), PRATO, 0 if t != c(19) else 8)])

    a.acordes(progressao("C | C | C | C | C | C", F(4)))
    a.acordes(progressao("Cm | Cm | C | C | C | C | C | C | F | F F F Dm7b5/F", F(4)), c(7))
    a.acordes(progressao("C/G | C/G C/G Am G | C | C | C", F(4)), c(17))

    for k, tipo, rotulo in [(1, "INTRO", "Antes do sol"), (5, "A", "Primeira chamada"), (9, "B", "Segunda chamada"), (13, "BUILD", "Terceira chamada"),
                            (15, "C", "O sol nasce"), (19, "OUTRO", "Luz inteira")]:
        a.secao(c(k), tipo, rotulo)
    a.dinamica((0, 62), (c(5), 70), (c(6) + 3, 76), (c(6) + F(15, 4), 96), (c(8), 90), (c(9), 82), (c(9), 72), (c(10) + 3, 80), (c(10) + F(15, 4), 100),
               (c(12), 94), (c(13), 86), (c(13), 76), (c(14) + 3, 86), (c(14) + F(15, 4), 98), (c(16), 90), (c(17), 102), (c(18), 104), (c(19), 114), (a.fim, 112))
    a.respira(c(7), 0.92)
    a.respira(c(11), 0.92)
    a.desliza(c(18), c(19), 56)
    a.desliza(c(20), c(21), 48)
    return a
