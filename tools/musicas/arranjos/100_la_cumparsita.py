"""La Cumparsita, para orquestra típica: dois bandoneões (sanfonas), violino, violoncelo, cordas, piano e contrabaixo.

Melodia, baixo e a voz do meio são os da partitura. O marcato do piano, o contracanto do violino e a segunda sanfona são deste
arranjo. Forma: a corrida do baixo, tema duas vezes, segunda parte, trio, tema com todos e os dois acordes do fim.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, corta, move, progressao, toca
from levadas import acordes, camada, dedilhado, segunda_voz, sem_choques

BARRA = F(2)
PARTE = 16 * BARRA
SOL_MENOR = [7, 9, 10, 0, 2, 3, 6]
TEMA = "D7 | D7 | Gm | Gm | D7 | D7 | Gm | Gm | Cm | Cm | Gm | Gm | D7 | D7 | Gm | Gm"
SEGUNDA = "Gm | Gm | Gm7 | D7 | D7 | Gm/D D7 | D7 | Gm | Gm | Gm | Gm7 | Cm | Cm | Gm | D7 | Gm"
TRIO = "Gm | Gm | Cm | Gm | Gm | Gm | Cm | Gm | Gm | D7 | D7 | Gm | Gm | Dm | D7 | Gm"
# o violino canta por cima do tema picado, em notas longas (uma linha para cada compasso de 2/4)
CONTRACANTO = ("78:2  81:3/2 79:1/2  79:2  82:3/2 81:1/2  81:2  78:1 84:1  82:2  79:3/2 -:1/2  "
               "75:2  84:2  82:3/2 81:1/2  82:2  81:2  78:1 84:1  82:1 79:1  79:1 -:1")


def frase(texto: str, em: F, forca: int = 0) -> list[Som]:
    """"60:1 -:1/2 62:1/2" vira notas em sequência (altura MIDI : duração); o traço é pausa."""
    sons, t = [], F(em)
    for peca in texto.split():
        altura, dura = peca.split(":")
        if altura != "-":
            sons.append(Som(t, F(dura), int(altura), forca))
        t += F(dura)
    return sons


def monta() -> Arranjo:
    f = Fonte("100-la-cumparsita")
    a = Arranjo(100, "la-cumparsita", "La Cumparsita", "La Cumparsita", "mundo", tom=(7, True), formula=(2, 4), bpm=63, fonte=f,
                compositor="Gerardo Matos Rodríguez", ano="1916",
                curiosidade="Nasceu como marcha de carnaval, composta por um estudante de arquitetura de 18 anos, em Montevidéu.",
                curiosidade_en="It began as a carnival march, written by an 18-year-old architecture student in Montevideo.")
    a1, a2, b, c, a3 = (2 * BARRA + k * PARTE for k in range(5))
    a.fim = a3 + PARTE
    fecho = a.fim - BARRA  # os dois acordes secos
    a.faixa("MELODY", "accordion", "Bandoneão", reverb=0.2)
    segundo = a.faixa("COUNTER", "accordion", "Segundo bandoneão", nivel=-1, pan=0.35, reverb=0.2)
    violino = a.faixa("COUNTER", "violin", "Violino", nivel=2, pan=-0.35, reverb=0.3)
    cello = a.faixa("COUNTER", "cello", "Violoncelo", nivel=-1, pan=0.2, reverb=0.25)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas", nivel=2, pan=-0.15, reverb=0.3)
    piano = a.faixa("HARMONY", "piano", "Piano", nivel=5, pan=0.1, reverb=0.18)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=2, reverb=0.15)

    # na fonte, com as repetições desdobradas: introdução 0, tema 4 e 36, segunda parte 68 e 100, trio 132 e 164
    onde = [(F(4), a1), (F(36), a2), (F(68), b), (F(132), c), (F(4), a3)]
    partes = [a.melodia(de, de + PARTE, em) for de, em in onde]
    a.fermata(F(1))
    canto = [s for x in partes for s in x]
    graves = [move(f.le(de, de + PARTE, 1), em) for de, em in onde]
    meios = [f.le(de, de + PARTE, 2) for de, _ in onde]

    harmonia = a.acordes(progressao("Gm | Gm", BARRA))
    for texto, em in ((TEMA, a1), (TEMA, a2), (SEGUNDA, b), (TRIO, c), (TEMA.rsplit("|", 1)[0] + "| D7 Gm", a3)):
        harmonia += a.acordes(progressao(texto, BARRA), em)

    # contrabaixo: a linha da partitura; a nota de cima dos acordes fica para o piano
    corrida = f.le(F(0), F(4), 1)
    baixo.poe(corrida)
    piano.poe(corrida, transpoe=12, forca=-2)
    piano.poe(corrida)
    for k, (linha, (_, em)) in enumerate(zip(graves, onde)):
        dentro = [s for s in linha if s.altura < 52 and s.inicio < (fecho if em == a3 else em + PARTE)]
        baixo.poe([s for s in dentro if not any(o.inicio == s.inicio and o.altura < s.altura for o in linha)])

    # piano: no tema, a voz do meio da partitura em staccato; depois o marcato nos quatro e a síncopa
    quatro = [(F(0), F(1, 4), 4), (F(1, 2), F(1, 4), -6), (F(1), F(1, 4), 2), (F(3, 2), F(1, 4), -6)]
    sincopa = [(F(0), F(1, 4), 4), (F(1, 4), F(1, 2), 6), (F(3, 4), F(1, 4), -4), (F(1), F(1, 4), 2), (F(3, 2), F(1, 4), 0)]
    piano.poe(toca(meios[0], 0.5), a1)
    piano.poe(acordes("marcha", harmonia, a1, a2 - BARRA, (53, 62), canto, 3, [(F(1), F(1, 4), -8)]))
    piano.poe(sem_choques(acordes("marcha", harmonia, a2, b, (53, 66), canto, 3, quatro), canto))
    piano.poe(sem_choques(acordes("marcha", harmonia, b, c - BARRA, (53, 67), canto, 4, sincopa), canto), forca=3)
    onda = [(F(k, 4), F(2) - F(k, 4), i, 0 if k == 0 else -5) for k, i in enumerate((0, 1, 2, 3, 2, 1, 2, 1))]
    piano.poe(sem_choques(dedilhado("marcha", harmonia, c, c + PARTE - BARRA, (50, 66), canto, onda, BARRA), canto), forca=-4)
    piano.poe(sem_choques(acordes("marcha", harmonia, a3, fecho, (53, 67), canto, 4, quatro), canto), forca=4)
    piano.poe([s for s in graves[4] if s.inicio < fecho and s.altura < 52], transpoe=12, forca=-2)

    # violoncelo: a voz do meio, que nos trechos cantados faz par com o bandoneão
    cello.poe(meios[2], b)
    cello.poe(meios[3], c, forca=2)
    cello.poe(toca(corta(meios[4], F(0), PARTE - BARRA), 0.6), a3, forca=-2)

    violino.poe(sem_choques(frase(CONTRACANTO, a2), canto), forca=2)
    violino.poe([Som(s.inicio, s.duracao, s.altura + 12) for s in corta(partes[2], b, c - 1)], forca=1)
    violino.poe([Som(s.inicio, s.duracao, s.altura + 12) for s in corta(partes[3], c + 16, a3 - 1)], forca=3)
    # no último tema o violino faz a variação em semicolcheias
    corre = [(F(k, 4), F(1, 5), i, x) for k, (i, x) in enumerate(((0, 2), (1, -4), (2, -2), (3, -4), (2, 0), (3, -4), (2, -2), (1, -4)))]
    violino.poe(sem_choques(dedilhado("marcha", harmonia, a3, a3 + 28, (74, 90), None, corre, BARRA), canto), forca=-3)
    violino.poe([Som(a3 + 28, F(1), 79)])

    segundo.poe(segunda_voz(corta(partes[2], b, c - 1), harmonia, SOL_MENOR))
    # nas pontas das frases a sexta de baixo cai fora do acorde: Ré no lugar de Mi bemol e, no c. 79, Lá no lugar de Si bemol
    ajusta = {(a3 + BARRA * k + F(3, 2), 63): 62 for k in (0, 2, 4, 6)} | {(a3 + 12 * BARRA + q, 70): 69 for q in (F(1, 2), F(3, 2))}
    tema = segunda_voz(corta(partes[4], a3, fecho), harmonia, SOL_MENOR)
    segundo.poe([replace(s, altura=ajusta.get((s.inicio, s.altura), s.altura)) for s in tema], forca=2)

    # cordas: colchão no trio e golpes de arco no último tema
    cordas.poe(sem_choques(camada(harmonia, b, c, (50, 65)), canto), forca=-4)
    cordas.poe(sem_choques(camada(harmonia, c, a3, (50, 64)), canto), forca=-2)
    cordas.poe(sem_choques(acordes("marcha", harmonia, a3, fecho, (55, 69), canto, 3, [(F(0), F(1, 3), 4), (F(1), F(1, 3), 0)]), canto))

    # tchan... tchan: dominante forte, tônica quase nada
    for t, dura, grave, notas, x in ((fecho, F(1, 2), 38, (54, 60, 62, 66), 8), (fecho + 1, F(1), 43, (55, 58, 62, 67), -10)):
        piano.poe([Som(t, dura, n, x) for n in (grave, *notas)])
        cordas.poe([Som(t, dura, n, x) for n in notas])
        baixo.poe([Som(t, dura, grave, x)])
        cello.poe([Som(t, dura, 50 if t == fecho else 55, x)])
        segundo.poe([Som(t, dura, 66 if t == fecho else 67, x)])
        violino.poe([Som(t, dura, 78 if t == fecho else 79, x)])

    a.secao(0, "INTRO", "A corrida do baixo")
    a.secao(a1, "A", "Tema, bandoneão e piano")
    a.secao(a2, "A", "O violino canta por cima")
    a.secao(b, "B", "Segunda parte, em síncopa")
    a.secao(c, "C", "Trio")
    a.secao(a3, "A", "Tema com todos")
    a.secao(fecho, "OUTRO", "Tchan, tchan")
    a.dinamica((0, 84), (4, 76), (a1, 62), (a1 + 15, 66), (a1 + 16, 82), (a1 + 24, 78), (a1 + 24, 62), (a2, 66), (a2 + 15, 72), (a2 + 16, 86), (a2 + 24, 80),
               (a2 + 24, 68), (b - 2, 74), (b, 88), (b + 8, 78), (b + 16, 86), (b + 23, 72), (b + 28, 86), (c - 1, 80), (c, 62), (c + 7, 54), (c + 8, 64),
               (c + 15, 58), (c + 16, 70), (c + 28, 84), (a3 - 1, 74), (a3, 84), (a3 + 16, 97), (a3 + 24, 92), (fecho, 98), (a.fim, 84))
    for em in (a1, a2, b, c, a3):
        for k in range(4):
            a.frase(em + 8 * k, em + 8 * k + 8, 7)
    a.andamento(a1, 64)
    a.andamento(a2, 65)
    a.andamento(b, 67)
    a.andamento(c, 58)
    a.desliza(c + 16, c + 28, 63)
    a.andamento(a3, 67)
    a.respira(a1, 0.88)
    for t in (a2, b, a3):
        a.respira(t, 0.84, F(3, 2))
    a.respira(c, 0.78, F(2))
    for t in (c + 8, c + 16, b + 16):
        a.respira(t, 0.88)
    a.desliza(fecho - 4, fecho + 1, 46)
    a.acorde_final(2.2)
    return a
