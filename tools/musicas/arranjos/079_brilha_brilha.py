"""Brilha, Brilha, Estrelinha, para celesta, harpa e cordas. A melodia nunca muda; quem varia é o acompanhamento.

Seis frases, seis desenhos, cada um mais ligeiro ou mais cheio que o anterior, no espírito das variações sobre "Ah! vous dirai-je".
A melodia e os acordes vêm da fonte.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, progressao, toca
from levadas import acordes, baixo, camada, contracanto, dedilhado, sem_choques

BARRA = F(4)
FRASE = 4 * BARRA
TOM = 3  # de Dó para Mi bemol


def monta() -> Arranjo:
    f = Fonte("079-brilha-brilha")
    a = Arranjo(79, "brilha-brilha", "Brilha, Brilha, Estrelinha", "Twinkle, Twinkle, Little Star (Ah! vous dirai-je, maman)", "mundo-infantil",
                tom=(TOM, False), formula=(4, 4), bpm=112, fonte=f,
                ano="1761", pais=("França", "France"),
                curiosidade="A melodia é de uma canção francesa, “Ah! vous dirai-je, maman”. Mozart escreveu doze variações sobre ela.",
                curiosidade_en="The tune is from a French song, “Ah! vous dirai-je, maman”. Mozart wrote twelve variations on it.")
    um = BARRA
    dois = um + 3 * FRASE
    ultimo = dois + 3 * FRASE - 2  # a última nota escrita, "és tu"
    a.fim = dois + 3 * FRASE + BARRA

    a.faixa("MELODY", "celesta", "Celesta", reverb=0.35)
    estrelas = a.faixa("COUNTER", "glockenspiel", "Glockenspiel, as estrelas", nivel=-8, pan=0.4, reverb=0.45)
    violino = a.faixa("COUNTER", "violin", "Violino", nivel=-3, pan=-0.3, reverb=0.3)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa", nivel=4, pan=0.15, reverb=0.3)
    pizz = a.faixa("HARMONY", "pizzicato", "Cordas beliscadas", nivel=4, pan=-0.2, reverb=0.25)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas", nivel=0, reverb=0.35)
    cello = a.faixa("BASS", "cello", "Violoncelo", nivel=-3, pan=0.1, reverb=0.25)

    canto = []
    for t in (um, dois):
        canto += a.melodia(0, f.fim, t, transpoe=12 + TOM)
    a.fermata(F(5))

    escrita = [(t, c.transpoe(TOM)) for t, c in f.cifras(F(0), f.fim)]
    harmonia = a.acordes(progressao("Eb", BARRA))
    harmonia += a.acordes(escrita, um)
    # segunda volta: o mesmo caminho, com paradas novas
    a1 = "Eb Cm7 | Ab Eb/G | Fm7 Eb/G | Bb7 Eb"
    b1 = "Eb/G Ab | Eb Bb | Cm Fm7 | Eb/G Bb7"
    a2 = "Eb Cm | Ab Eb | Fm7 Cm | Bb7 Eb"
    harmonia += a.acordes(progressao(f"{a1} | {b1} | {a2} | Eb", BARRA), dois)

    def desenho(texto: str, passo: F, dura: F) -> list[tuple]:
        """Ordem das notas do acorde, uma a cada `passo`."""
        return [(k * passo, dura, int(c), 2 if k * passo % 1 == 0 else -4) for k, c in enumerate(texto)]

    def quebra(de: F, ate: F, texto: str, passo: F, dura: F, faixa: tuple[int, int] = (55, 73)) -> None:
        harpa.poe(sem_choques(dedilhado("hino", harmonia, de, ate, faixa, canto, desenho(texto, passo, dura), BARRA), canto))
    # 1: um acorde aberto por compasso, como um céu parado
    quebra(F(0), um, "01233210", F(1, 2), F(2), (55, 76))
    quebra(um, um + FRASE, "0123", F(1), F(3))
    # 2: colcheias que sobem e descem, com as cordas por baixo
    quebra(um + FRASE, um + 2 * FRASE, "01232123", F(1, 2), F(1))
    cordas.poe(sem_choques(camada(harmonia, um + FRASE, um + 2 * FRASE, (51, 68)), canto))
    # 3: marcha miúda de pizzicato
    marcha = [(F(1, 2), F(1, 4), 0), (F(3, 2), F(1, 4), -4), (F(5, 2), F(1, 4), 0), (F(7, 2), F(1, 4), -4)]
    pizz.poe(sem_choques(acordes("hino", harmonia, um + 2 * FRASE, dois, (55, 73), canto, ritmo=marcha), canto))
    # 4: tercinas, e o violino canta por baixo
    quebra(dois, dois + FRASE, "012321012321", F(1, 3), F(2, 3))
    violino.poe(contracanto(harmonia, dois, dois + FRASE, (58, 72), canto))
    # 5: o grave da caixinha de Mozart, baixo e acorde alternados, com cordas e violino
    quebra(dois + FRASE, dois + 2 * FRASE, "0212021202120212", F(1, 4), F(1, 4), (53, 71))
    violino.poe(contracanto(harmonia, dois + FRASE, dois + 2 * FRASE, (60, 74), canto))
    cordas.poe(sem_choques(camada(harmonia, dois + FRASE, dois + 2 * FRASE, (51, 66)), canto))
    # 6: todos
    quebra(dois + 2 * FRASE, ultimo, "0123212301232123", F(1, 4), F(1, 2))
    pizz.poe(sem_choques(acordes("hino", harmonia, dois + 2 * FRASE, ultimo, (55, 73), canto, ritmo=marcha), canto))
    cordas.poe(sem_choques(camada(harmonia, dois + 2 * FRASE, ultimo, (51, 68), 4), canto))
    violino.poe(contracanto(harmonia, dois + 2 * FRASE, ultimo, (62, 74), canto))

    for de, ate, fator in ((um, um + 2 * FRASE, 1), (um + 2 * FRASE, dois, 0.375), (dois, ultimo, 1)):  # a marcha pede um grave curto
        cello.poe(toca(baixo("hino", harmonia, de, ate, (36, 53)), fator))

    # estrelas: piscam enquanto a celesta segura a última nota de cada verso
    brilhos = {um + FRASE: (91, 94, 99), um + 2 * FRASE: (94, 91, 87), dois: (91, 94, 99), dois + FRASE: (91, 94, 99), dois + 2 * FRASE: (94, 99, 103)}
    for t in (um + 4, dois + 4, dois + 2 * FRASE + 4):
        estrelas.poe([Som(t + F(5, 2) + F(k, 2), F(1), n, -3 * k) for k, n in enumerate((94, 99, 103))])
    for t, notas in brilhos.items():
        estrelas.poe([Som(t - 1 + F(k, 3), F(1), n, -2 * k) for k, n in enumerate(notas)])
    estrelas.poe([s for s in canto if s.inicio >= dois + 2 * FRASE and s.inicio < ultimo and s.inicio % 2 == 0], transpoe=12)

    for k, n in enumerate((39, 46, 51, 55, 58, 63, 67, 70, 75, 79, 82, 87)):
        harpa.poe([Som(ultimo + F(k, 4), a.fim - ultimo - F(k, 4), n, -k)])
    cordas.poe([Som(ultimo, a.fim - ultimo - 1, n, -2) for n in (51, 58, 63, 67)])
    violino.poe([Som(ultimo, a.fim - ultimo - 1, 70, -4)])
    cello.poe([Som(ultimo, a.fim - ultimo - 1, 39)])
    estrelas.poe([Som(ultimo + 3 + F(k, 2), F(2), n, -3 * k) for k, n in enumerate((94, 99, 103))])

    a.secao(0, "INTRO", "A primeira estrela")
    a.secao(um, "A", "Céu parado")
    a.secao(um + FRASE, "B", "Colcheias e cordas")
    a.secao(um + 2 * FRASE, "A", "Marcha miúda")
    a.secao(dois, "A", "Tercinas, com o violino")
    a.secao(dois + FRASE, "B", "À maneira de Mozart")
    a.secao(dois + 2 * FRASE, "C", "O céu inteiro")
    a.secao(dois + 3 * FRASE - BARRA, "OUTRO", "Boa noite, estrelinha")
    a.dinamica((0, 54), (um, 62), (um + FRASE, 70), (um + 2 * FRASE, 76), (dois, 68), (dois + FRASE, 78), (dois + 2 * FRASE, 90),
               (dois + 2 * FRASE + 10, 94), (ultimo - 2, 78), (a.fim, 56))
    for t in (um, dois):
        for k in range(6):
            a.frase(t + 8 * k, t + 8 * k + 8, 7)
        a.respira(t + FRASE, 0.94)
        a.respira(t + 2 * FRASE, 0.94)
    a.respira(dois, 0.88)
    a.desliza(ultimo - 6, ultimo, 78)
    return a
