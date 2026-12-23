"""Pompa e Circunstância nº 1, o trio, para orquestra e coro. Cordas graves primeiro; na volta, em Ré maior, entra todo mundo.

A fonte é uma redução para piano com o coro escrito à parte. O arranjo toca o trio uma vez em Sol (c. 76-117), usa a escada
cromática que o próprio Elgar pôs antes da volta (c. 219-222) e fecha com o Maestoso em Ré e a coda da marcha (c. 223-275).
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, ataques, cifra, corta, menos, move, superior, toca
from levadas import BUMBO, CAIXA, PRATO


def monta() -> Arranjo:
    f = Fonte("104-pompa-e-circunstancia")
    a = Arranjo(104, "pompa-e-circunstancia", "Pompa e Circunstância nº 1 (trio)", "Pomp and Circumstance March No. 1 (trio)", "classicos",
                tom=(7, False), formula=(2, 4), bpm=84, fonte=f,
                compositor="Edward Elgar", ano="1901",
                curiosidade="Nos Estados Unidos, este trecho é a música tradicional de entrada nas formaturas.",
                curiosidade_en="In the United States, this section is the traditional entrance music at graduation ceremonies.")
    c = f.compasso
    escada = c(118) - c(76)  # onde a escada cromática entra na música
    salto = escada - c(219)
    t = lambda n: c(n) - c(76) if n < 200 else c(n) + salto  # do compasso da partitura para o tempo da música
    ultima = f.fim + salto - 2  # o Ré final, com fermata: dura dois compassos em vez de um
    a.fim = ultima + 4

    mel = a.faixa("MELODY", "string-ensemble", "Violinos e violas", reverb=0.35)
    trompete = a.faixa("COUNTER", "trumpet", "Trompetes", nivel=2, pan=0.25, reverb=0.35)
    trompas = a.faixa("HARMONY", "horn", "Trompas", nivel=4, pan=-0.3, reverb=0.35)
    celos = a.faixa("HARMONY", "cello", "Violoncelos", nivel=2, pan=0.2, reverb=0.3)
    coro = a.faixa("PAD", "synth-choir", "Coro", nivel=8, reverb=0.45)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixos", nivel=2, reverb=0.25)
    timpano = a.faixa("SUB", "timpani", "Tímpanos", nivel=-4, reverb=0.35)
    percussao = a.faixa("DRUMS", "kit-orchestra", "Bumbo, caixa e pratos", nivel=-2, reverb=0.35)

    a.melodia(c(78), c(118), t(78), partes_=2)
    a.melodia(c(219), c(222), t(219), partes_=3)
    a.melodia(c(222), f.fim, t(222), partes_=2)
    tema = list(mel.sons)
    a.fermata(F(4))

    def direita(de: int, ate: int) -> list[Som]:
        return f.le(c(de), c(ate), 2)

    def esquerda(de: int, ate: int) -> list[Som]:
        """A mão esquerda sem o tremolo de oitavas, que vira nota presa no contrabaixo e rufo no tímpano."""
        return [s for s in f.le(c(de), c(ate), 3) if s.duracao > F(1, 8)]

    # baixo: a nota mais grave de cada tempo; o resto do acorde fica nos violoncelos
    acompanha = move(esquerda(76, 118), t(76)) + move(esquerda(223, 276), t(223))
    for quando in sorted({s.inicio for s in acompanha}):
        junto = sorted((s for s in acompanha if s.inicio == quando), key=lambda s: s.altura)
        no_tempo_forte = quando % 2 == 0
        if junto[0].altura <= 50 and (no_tempo_forte or junto[0].altura - baixo.sons[-1].altura <= 5):
            # a redução larga o baixo para a mão tocar o acorde; o contrabaixo o segura até o fim do compasso
            sozinho = no_tempo_forte and quando < t(263) and not any(s.inicio == quando + 1 and s.altura - junto[0].altura <= 5 for s in acompanha)
            baixo.poe([replace(junto[0], duracao=F(2) if sozinho else junto[0].duracao)])
            junto = junto[1:]
        canto = min([s.altura for s in tema if s.inicio <= quando < s.fim], default=127)
        for s in junto:
            # terça apertada no grave embola: sobe uma oitava se ainda couber debaixo do canto
            altura = s.altura if s.altura >= 50 or s.altura % 12 == baixo.sons[-1].altura % 12 else s.altura + 12
            if altura < canto and altura <= 79:
                celos.poe([Som(s.inicio, s.duracao, altura, s.forca)])
    baixo.poe([Som(t(116), F(4), 31), Som(t(237), F(4), 33)])
    # cadência: o Mi do c. 259 vale para os dois compassos da melodia presa, e o Lá do c. 261 é uma notinha, que o leitor deixa muda
    baixo.sons = [replace(s, duracao=F(4)) if s.inicio == t(259) else s for s in baixo.sons]
    baixo.poe([Som(t(261), F(4), 33)])
    celos.poe([Som(t(261), F(4), 45)])
    subida = ataques(move(esquerda(219, 223), t(219)))
    baixo.poe([s for s in subida if s.inicio >= t(220)])
    celos.poe(move(ataques(esquerda(219, 223), "agudo"), t(219)))

    # primeira vez: a trompa dobra o canto a partir da segunda frase
    trompas.poe(corta(tema, t(94), t(118)), forca=6)
    # volta: vozes de dentro da mão direita nas trompas, a voz de cima do coro nos trompetes
    dentro = menos(move(direita(223, 263), t(223)), tema)
    trompas.poe([s for s in dentro if s.altura <= 74], forca=2)
    trompas.poe([s for s in dentro if s.altura > 74], transpoe=-12, forca=2)
    vozes = [s for p in (0, 1) for s in f.le(c(223), f.fim, p) if s.duracao > F(1, 3)]  # sem as tercinas repetidas do c. 237
    vozes = move(vozes, t(223))
    coro.poe([s for s in vozes if 43 <= s.altura <= 84])
    trompete.poe(superior(move([s for s in f.le(c(223), f.fim, 0) if s.duracao > F(1, 3)], t(223))))
    # coda: trompetes e trompas marcam os acordes secos
    final = move(direita(273, 276), t(273))
    trompete.poe([s for s in final if s.altura >= 62 and s.altura != 78], forca=4)
    trompas.poe([Som(s.inicio, s.duracao, s.altura - 12) for s in final if 62 <= s.altura <= 74], forca=4)
    for faixa in (baixo, celos, coro, trompete, trompas):
        faixa.sons = [replace(s, duracao=F(4)) if s.inicio == ultima else s for s in faixa.sons]
    for k in (263, 264, 265):
        trompete.poe(toca(move([s for s in direita(k, k + 1) if s.duracao >= F(1, 2)], t(k)), 0.7))

    # tímpanos: rufo onde a redução escreve tremolo, e o baixo dos tempos fortes quando é Ré, Lá, Sol ou Mi
    def rufo(de: F, ate: F, altura: int, forca: int, cresce: int) -> None:
        n = int((ate - de) * 8)
        timpano.poe([Som(de + F(k, 8), F(1, 8), altura, forca + cresce * k // n) for k in range(n)])

    rufo(t(116), t(219), 43, -14, 10)
    rufo(t(221), t(223), 45, -14, 22)
    rufo(t(237), t(239), 45, -14, 20)
    rufo(t(261), t(263), 45, -14, 18)
    rufo(ultima, a.fim, 38, 10, -14)
    for n in [*range(94, 116, 2), *range(223, 261)]:
        nota = next((s for s in baixo.sons if s.inicio == t(n)), None)
        if n != 237 and n != 238 and nota and nota.altura % 12 in (2, 4, 7, 9):
            altura = next(x for x in range(38, 50) if x % 12 == nota.altura % 12)
            timpano.poe([Som(t(n), F(1), altura, -10 if n < 118 else 4)])
    timpano.poe([Som(t(273), F(1), 38, 6), Som(t(274), F(1), 45, 6)])

    percussao.poe([Som(t(221) + F(k, 4), F(1, 4), CAIXA, -26 + 2 * k) for k in range(16)])
    for n in range(223, 263):
        if n not in (237, 238, 260, 262):
            percussao.poe([Som(t(n), F(1, 2), BUMBO, 0)])
    for n in (223, 227, 231, 235, 239, 243, 247, 251, 255):
        percussao.poe([Som(t(n), F(2), PRATO, 4 if n in (223, 239, 251) else -8)])
    percussao.poe([Som(t(237) + F(k, 4), F(1, 4), CAIXA, -24 + k) for k in range(16)])
    percussao.poe([Som(t(263) + F(k, 2), F(1, 4), CAIXA, -4 if k % 2 == 0 else -12) for k in range(20)])
    for n in (263, 267, 273, 274, 275):
        percussao.poe([Som(t(n), F(1, 2), BUMBO, 6), Som(t(n), F(4) if n == 275 else F(2), PRATO, 4)])

    a.acordes(acordes_das_notas(move(direita(76, 118) + f.le(c(76), c(118), 3), F(0)), F(0), t(219), F(1)))
    volta = move(f.le(c(219), f.fim, 2) + f.le(c(219), f.fim, 3), t(219))
    a.acordes([(t(221), cifra("A7"))])
    a.acordes(acordes_das_notas(volta, t(223), t(259), F(1)) + acordes_das_notas(volta, t(263), a.fim, F(1)))
    a.acordes([(t(259), cifra("Em7")), (t(261), cifra("A7"))])  # com o baixo preso da cadência

    for n, tipo, rotulo in [(76, "INTRO", "Passo da marcha"), (78, "A", "Cordas graves"), (94, "A", "Entram as trompas"), (110, "B", "A frase se abre"),
                            (219, "BUILD", "A escada"), (223, "DROP", "Orquestra e coro"), (239, "A", "Uma oitava acima"), (255, "B", "Ponto mais alto"),
                            (263, "OUTRO", "Coda da marcha")]:
        a.secao(t(n), tipo, rotulo)
    a.tom(t(223), 2, False)

    a.dinamica((0, 56), (t(78), 62), (t(87), 68), (t(91), 64), (t(94), 66), (t(103), 72), (t(106), 80), (t(109), 74), (t(110), 76), (t(114), 72),
               (t(116), 62), (t(219), 58), (t(223), 94), (t(223), 96), (t(233), 100), (t(237), 88), (t(238), 84), (t(239), 102), (t(251), 108),
               (t(259), 98), (t(261), 104), (t(263), 100), (t(266), 108), (t(272), 98), (t(273), 110), (a.fim, 112))
    for n in (78, 86, 94, 102, 110, 223, 231, 239, 247, 255):
        a.frase(t(n), t(n + 8) if n not in (110, 255) else t(n) + (12 if n == 110 else 15), 7)
    a.respira(t(94), 0.9)
    a.respira(t(110), 0.88)
    a.desliza(t(116), t(219), 76)
    a.andamento(t(219), 96)
    a.desliza(t(221), t(223), 74)
    a.andamento(t(223), 80)
    a.desliza(t(237), t(239), 70)
    a.andamento(t(239), 82)
    a.respira(t(255), 0.88)
    a.desliza(t(259), t(263), 58)
    a.andamento(t(263), 120)
    a.desliza(t(272), t(275), 84)
    return a
