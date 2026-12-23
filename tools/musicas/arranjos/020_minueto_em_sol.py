"""Minueto em Sol, para cravo, fagote e um pequeno conjunto. Peça inteira, com as duas repetições.

Melodia e baixo são os da partitura. A primeira vez é como no caderno de Anna Magdalena, só cravo e baixo; a cada
repetição chega mais gente. Os acordes do acompanhamento são deste arranjo, tirados das duas linhas.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, inferior, menos, progressao, toca
from levadas import acordes, segunda_voz, sem_choques

BARRA = F(3)
PRIMEIRA, SEGUNDA = (F(0), F(48)), (F(48), F(96))
#              de, até, onde começa na música
VOLTAS = [(*PRIMEIRA, F(0)), (*PRIMEIRA, F(48)), (*SEGUNDA, F(96)), (*SEGUNDA, F(144))]
ULTIMO = F(189)
HARMONIA = ("G | G | C | G | Am | G | D G G | D D D7 | G | G | C | G | Am Am D7/F# | G | Am/C G/D D7 | G |"
            "G | D/F# | Em | A | A7 | G/B D A7/C# | D D/F# A7 | D D D7 | G/B | C | G/B Am G | D | D7 | C/E G D7/F# | G G/B D7 | G")
ESCALA = [7, 9, 11, 0, 2, 4, 6]


def monta() -> Arranjo:
    f = Fonte("020-minueto-em-sol")
    a = Arranjo(20, "minueto-em-sol", "Minueto em Sol", "Minuet in G", "classicos", tom=(7, False), formula=(3, 4), bpm=132, fonte=f,
                compositor="Christian Petzold", ano="c. 1725",
                curiosidade="Por muito tempo foi atribuído a Bach, mas é de Christian Petzold.",
                curiosidade_en="It was long attributed to Bach, but the composer is Christian Petzold.")
    a.fim = F(195)
    a.faixa("MELODY", "harpsichord", "Cravo", reverb=0.2)
    oboe = a.faixa("COUNTER", "oboe", "Oboé, segunda voz", nivel=-4, pan=0.3, reverb=0.25)
    violino = a.faixa("COUNTER", "violin", "Violino", nivel=-3, pan=-0.3, reverb=0.25)
    esquerda = a.faixa("HARMONY", "harpsichord", "Cravo, acordes escritos", reverb=0.2)
    violao = a.faixa("HARMONY", "guitar", "Violão", nivel=2, pan=0.2, reverb=0.2)
    belisca = a.faixa("HARMONY", "pizzicato", "Cordas em pizzicato", nivel=3, pan=-0.2, reverb=0.25)
    baixo = a.faixa("BASS", "bassoon", "Fagote", nivel=-1, pan=0.05, reverb=0.2)
    fundo = a.faixa("SUB", "double-bass", "Contrabaixo", nivel=-6, reverb=0.2)

    cravo, harmonia = [], []
    cifras = progressao(HARMONIA, BARRA)
    for volta, (de, ate, em) in enumerate(VOLTAS):
        canto = a.melodia(de, ate, em)
        cravo += canto
        harmonia += a.acordes([(t - de, c) for t, c in cifras if de <= t < ate], em)
        if de == 0:  # os dois mordentes que a fonte b escreve
            a.mordente(em + 7, -1)
            a.mordente(em + 13, -2)
        graves = f.le(de, ate, 1)
        linha = inferior(graves)
        baixo.poe(toca(linha, 0.85), em)
        esquerda.poe(menos(graves, linha) + menos(f.le(de, ate, 0), [replace(s, inicio=s.inicio - em) for s in canto]), em)
        if volta in (1, 3):
            acompanha = segunda_voz([s for s in canto if s.duracao >= F(1, 2)], harmonia, ESCALA, 3 if volta == 1 else 5)
            oboe.poe([s for s in acompanha if s.altura >= 60])  # cala onde o cravo desce até o grave do oboé
        if volta == 3:
            violino.poe(canto)
            fundo.poe(toca(linha, 0.8), em, transpoe=-12)

    a.fermata(F(5))
    harmonia += a.acordes(progressao("G", BARRA), a.fim - BARRA)
    dois_e_tres = [(F(1), F(1, 2), 0), (F(2), F(1, 2), -3)]
    violao.poe(sem_choques(acordes("valsa", harmonia, F(48), F(96), (55, 67), cravo, ritmo=dois_e_tres), cravo))
    belisca.poe(sem_choques(acordes("valsa", harmonia, F(96), ULTIMO, (55, 69), cravo, ritmo=dois_e_tres), cravo))
    violao.poe(sem_choques(acordes("valsa", harmonia, F(144), ULTIMO, (52, 64), cravo, ritmo=[(F(0), F(1), 2), (F(2), F(1, 2), -4)]), cravo))

    # a última barra tem no baixo Sol, Ré, Sol; o Sol mais grave e o acorde ficam presos junto com a melodia
    for faixa in (baixo, fundo):
        faixa.sons = [replace(s, duracao=a.fim - 1 - s.inicio) if s.inicio == ULTIMO + 2 else s for s in faixa.sons]
    for faixa in (oboe, violino, esquerda):
        faixa.sons = [replace(s, duracao=F(5)) if s.inicio == ULTIMO else s for s in faixa.sons]
    violao.poe([Som(ULTIMO + 2 + F(k, 4), F(3) - F(k, 4), n, -2 * k) for k, n in enumerate((55, 59, 62, 67))])

    for t, tipo, rotulo in [(0, "A", "Cravo e fagote"), (24, "A", "A mesma frase, outro fim"), (48, "A", "O oboé acompanha"),
                            (72, "A", "Outro fim, com violão"), (96, "B", "Vai para Ré maior"), (120, "B", "E volta para Sol"),
                            (144, "B", "O violino se junta"), (168, "C", "Todos de volta para casa"), (186, "OUTRO", "Reverência")]:
        a.secao(t, tipo, rotulo)
    a.dinamica((0, 66), (9, 74), (24, 66), (33, 76), (47, 68), (48, 72), (60, 78), (72, 72), (84, 82), (95, 74), (96, 80), (108, 78),
               (116, 84), (120, 70), (132, 72), (138, 80), (143, 74), (144, 86), (164, 92), (168, 82), (180, 94), (186, 90), (a.fim, 76))
    for t in range(0, 192, 12):
        a.frase(F(t), F(t + 12), 7)
    for t in (24, 48, 72, 120, 168):
        a.respira(t, 0.94)
    for t in (96, 144):
        a.respira(t, 0.88, F(2))
    a.desliza(183, 191, 84)
    return a
