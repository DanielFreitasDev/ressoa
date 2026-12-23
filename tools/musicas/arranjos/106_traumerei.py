"""Träumerei, para clarinete e quarteto de cordas, com harpa e celesta. Peça inteira, com a repetição do começo.

A escrita de Schumann já é a várias vozes: a mão direita vira clarinete e viola, a esquerda vira violoncelo e contrabaixo.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, inferior, menos, monta_trechos, superior

#          de  até onde começa na música
VOLTAS = [(0, 33, 0), (1, 33, 33), (33, 97, 65)]


def sem_repetidas(sons: list[Som]) -> list[Som]:
    """Duas vozes escritas na mesma tecla viram uma nota só, a mais longa."""
    longas: dict[tuple[F, int], Som] = {}
    for s in sons:
        velha = longas.get((s.inicio, s.altura))
        longas[s.inicio, s.altura] = s if velha is None or s.duracao > velha.duracao else velha
    return sorted(longas.values(), key=lambda s: (s.inicio, s.altura))


def monta() -> Arranjo:
    f = Fonte("106-traumerei")
    a = Arranjo(106, "traumerei", "Träumerei (Cenas Infantis, Op. 15 nº 7)", "Träumerei (Scenes from Childhood, Op. 15 No. 7)", "classicos",
                tom=(5, False), formula=(1, 4), bpm=56, fonte=f,
                compositor="Robert Schumann", ano="1838",
                curiosidade="Na Rússia, uma versão para coro toca todos os anos no minuto de silêncio do Dia da Vitória.",
                curiosidade_en="In Russia, a choral version is played every year during the minute of silence on Victory Day.")
    a.formula(1, 4, 4)  # a anacruse é um compasso de 1/4
    t = lambda n: f.compasso(n) + 32  # compasso 9 em diante; o começo se repete
    repete, meio, volta = F(33), t(9), t(17)
    a.fim = t(25)

    a.faixa("MELODY", "clarinet", "Clarinete", reverb=0.3)
    violino = a.faixa("COUNTER", "violin", "Violino", nivel=-2, pan=-0.3, reverb=0.35)
    celesta = a.faixa("COUNTER", "celesta", "Celesta", nivel=-8, pan=0.35, reverb=0.4)
    viola = a.faixa("HARMONY", "viola", "Viola", nivel=3, pan=0.2, reverb=0.3)
    celo = a.faixa("HARMONY", "cello", "Violoncelo", nivel=3, pan=-0.15, reverb=0.3)
    naipe = a.faixa("PAD", "string-ensemble", "Cordas", reverb=0.45)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa", nivel=1, pan=-0.35, reverb=0.35)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-2, reverb=0.25)

    canto = [s for de, ate, em in VOLTAS for s in a.melodia(de, ate, em)]
    dobra = lambda de, ate: [s for s in canto if de <= s.inicio < ate]
    direita, esquerda = (sem_repetidas(monta_trechos(f, VOLTAS, p)) for p in (0, 1))
    dentro = menos(direita, superior(direita))
    # o Si bemol e o Dó sustenido graves dos c. 2, 6 e 18 estão escritos como notinhas antes do acorde; o pedal do piano os segura
    fundos = [Som(f.compasso(n) + em + 1, F(3), altura) for n, em, altura in
              [(2, 0, 46), (6, 0, 49), (2, 32, 46), (6, 32, 49), (18, 32, 46)]]
    linha = inferior(esquerda)
    baixo.poe([s for s in linha if s.inicio not in {x.inicio for x in fundos}] + fundos)
    # o c. 22 é o acorde mais cheio: o Si do meio da mão esquerda fica com o violoncelo
    celo.poe([s for s in menos(esquerda, linha) + [s for s in linha if s.inicio in {x.inicio for x in fundos}]])
    viola.poe(dentro)

    # repetição: celesta e harpa; meio: o violino dobra o clarinete na frase que sobe; volta: todos
    celesta.poe(dobra(repete, meio), transpoe=12)
    celesta.poe(dobra(t(23), a.fim), transpoe=12)
    violino.poe(dobra(t(13), t(17)))
    violino.poe(dobra(t(20) + 3, t(23)))
    acompanha = sem_repetidas(dentro + esquerda)
    for barra in [repete + 4 * k for k in range(24)]:
        acorde = [s for s in acompanha if s.inicio == barra + 1 and s.duracao >= 1]
        for k, s in enumerate(acorde if len(acorde) > 2 else []):
            harpa.poe([Som(s.inicio + F(k, 12), s.duracao - F(k, 12), s.altura, -k)])
    for k, altura in enumerate((41, 48, 53, 57, 60)):  # o último acorde, aberto do grave ao agudo
        harpa.poe([Som(a.fim - 2 + F(k, 8), F(2) - F(k, 8), altura, -k)])
    naipe.poe([s for s in acompanha if s.inicio >= volta and s.duracao >= 1])

    for n, em in ((8, 0), (8, 32)):
        a.apojatura(f.compasso(n) + em + 2, [72])
    a.apojatura(volta, [60])

    a.acordes(acordes_das_notas(direita + esquerda, F(1), a.fim, F(1)))
    a.secao(0, "A", "O sonho começa")
    a.secao(repete, "A", "De novo, com celesta e harpa")
    a.secao(meio, "B", "O sonho muda de tom")
    a.secao(t(13), "B", "Uma quarta acima, com violino")
    a.secao(volta, "A", "Todas as cordas")
    a.secao(t(23), "OUTRO", "O sonho se apaga")
    a.dinamica((0, 58), (6, 64), (15, 56), (22, 68), (31, 56), (33, 52), (39, 60), (48, 52), (55, 64), (64, 52),
               (meio, 62), (t(10), 70), (t(12), 60), (t(13), 72), (t(14), 82), (t(16), 62), (volta, 58), (t(18), 70), (t(20), 62),
               (t(21), 66), (t(22), 86), (t(22) + 1, 90), (t(23), 66), (a.fim, 44))
    for base in (0, 32, 64, 96):
        a.frase(F(base), F(base + 16), 8)
        a.frase(F(base + 16), F(base + 32), 8)
    for fim_de_frase in (16, 32, 48, 80, 96, 112):
        a.respira(F(fim_de_frase), 0.9)
    a.respira(repete, 0.8, F(2))
    a.respira(meio, 0.8, F(2))
    a.andamento(meio, 59)
    a.respira(volta, 0.75, F(2))
    a.andamento(volta, 56)
    a.respira(t(22) + F(5, 2), 0.6, F(2))  # a fermata no Lá mais agudo
    a.desliza(t(23), t(24) + 2, 34)
    return a
