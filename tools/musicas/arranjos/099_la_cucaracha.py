"""La Cucaracha, para mariachi: dois trompetes, violinos, marimba, vihuela, violão, guitarrón e percussão de rumba.

Melodia e cifras são as da fonte, uma oitava acima, onde o trompete brilha. O refrão, que todos conhecem, vem primeiro; a
estrofe aparece duas vezes no meio. O segundo trompete, as respostas dos violinos e a levada são deste arranjo.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, cifra, progressao
from levadas import GANZA, LEVADAS, RECO, Levada, acordes, baixo, segunda_voz, sem_choques

BARRA = F(4)
PARTE = 8 * BARRA
MEIA = F(1, 2)
CLAVE, CONGA_MUDA, CONGA, CONGA_GRAVE, CAIXA, BUMBO = 75, 62, 63, 64, 38, 36
RE_MAIOR = [2, 4, 6, 7, 9, 11, 1]
# baixo em 3+3+2 e acorde nos contratempos, como o guitarrón e a vihuela
LEVADAS["rumba"] = Levada(F(4), baixo=[(F(0), F(5, 4), "1", 4), (F(3, 2), F(5, 4), "5", -2), (F(3), F(3, 4), "8", 0)],
                          acorde=[(MEIA, F(1, 4), -6), (F(1), F(1, 2), 2), (F(2), F(1, 4), -4), (F(5, 2), F(1, 2), 0), (F(7, 2), F(1, 4), -4)])
LEVADAS["corrido"] = Levada(F(4), baixo=[(F(0), F(3, 2), "1", 4), (F(2), F(3, 2), "5", 0)], acorde=[(F(1), F(1, 2), 0), (F(3), F(1, 2), 0), (F(7, 2), F(1, 4), -8)])
# respostas dos violinos nas pausas do refrão
RESPOSTA = ("-:4  -:2 74:1/2 76:1/2 78:1/2 81:1/2  78:1/2 -:7/2  -:1/2 81:1/2 79:1/2 76:1/2 73:1/2 -:3/2  "
            "-:4  -:2 73:1/2 76:1/2 79:1/2 81:1/2  79:1/2 -:7/2  -:1/2 78:1/2 76:1/2 74:1/2 -:2")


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
    f = Fonte("099-la-cucaracha")
    a = Arranjo(99, "la-cucaracha", "La Cucaracha", "La Cucaracha", "mundo", tom=(2, False), formula=(4, 4), bpm=150, fonte=f,
                ano=("século XIX", "19th century"), pais=("México", "Mexico"),
                curiosidade="A canção tem origem espanhola, mas ficou famosa na Revolução Mexicana, na década de 1910.",
                curiosidade_en="The song has Spanish origins, but it became famous during the Mexican Revolution, in the 1910s.")
    p = [2 * BARRA + k * PARTE for k in range(8)]
    ordem = "RRVRVRR"
    coda = p[7]
    a.fim = coda + 3 * BARRA
    a.faixa("MELODY", "trumpet", "Trompete", reverb=0.25)
    segundo = a.faixa("COUNTER", "trumpet", "Segundo trompete", nivel=1, pan=0.3, reverb=0.25)
    violinos = a.faixa("COUNTER", "violin", "Violinos", nivel=2, pan=-0.35, reverb=0.25)
    marimba = a.faixa("COUNTER", "marimba", "Marimba", nivel=4, pan=0.4, reverb=0.2)
    vihuela = a.faixa("HARMONY", "ukulele", "Vihuela", nivel=2, pan=-0.25)
    violao = a.faixa("HARMONY", "guitar", "Violão", nivel=1, pan=0.2)
    guitarron = a.faixa("BASS", "double-bass", "Guitarrón", nivel=1)
    percussao = a.faixa("DRUMS", "kit-brazil", "Clave, reco-reco, maracas e congas", nivel=-5, reverb=0.15)

    # na fonte a estrofe são os compassos 1 a 8 e o refrão, os 9 a 16; "la cu-ca-" vem antes da barra
    chamada = (F(61, 2), F(32))
    partes = []
    for k, tipo in enumerate(ordem):
        if tipo == "R":
            notas = a.melodia(*chamada, p[k] - F(3, 2), transpoe=12)
        else:
            notas = []
        de = F(32) if tipo == "R" else F(0)
        partes.append(notas + a.melodia(de, de + 30, p[k], transpoe=12))
    fecho = a.melodia(56, 60, coda, transpoe=12) + a.melodia(64, 66, coda + BARRA, transpoe=12)
    a.fermata(F(5, 2))
    canto = [s for x in partes for s in x] + fecho
    a.excecao("tom", "a fonte dá Ré maior; o canto repete o Lá e metade dos compassos é de Lá com sétima, o que confunde o detector", em=0)

    harmonia = a.acordes(progressao("D | A7", BARRA))
    for k, tipo in enumerate(ordem):
        harmonia += a.acordes(f.cifras(F(32) if tipo == "R" else F(0), F(64) if tipo == "R" else F(32)), p[k])
    harmonia += a.acordes([(F(0), cifra("A7")), (F(4), cifra("D")), (F(7), cifra("A7")), (F(8), cifra("D"))], coda)

    guitarron.poe(baixo("rumba", harmonia, F(0), p[0], (38, 52)))
    violao.poe(acordes("rumba", harmonia, F(0), p[0], (52, 67)))
    for k, tipo in enumerate(ordem):
        genero = "rumba" if tipo == "R" else "corrido"
        guitarron.poe(baixo(genero, harmonia, p[k], p[k + 1], (38, 52)))
        violao.poe(sem_choques(acordes("corrido" if k < 2 else genero, harmonia, p[k], p[k + 1], (52, 67), canto), canto))
        if k >= 1:
            vihuela.poe(sem_choques(acordes(genero, harmonia, p[k], p[k + 1], (59, 74), canto), canto))

    for k in (1, 3, 5, 6):
        segundo.poe(segunda_voz(partes[k], harmonia, RE_MAIOR))
    for k in (2, 4):  # na estrofe a marimba canta junto; na segunda vez, em terças, com os violinos
        marimba.poe(partes[k])
        marimba.poe(segunda_voz(partes[k], harmonia, RE_MAIOR), forca=-4)
    violinos.poe(segunda_voz(partes[4], harmonia, RE_MAIOR, 8), transpoe=12, forca=-2)
    for k in (3, 6):
        violinos.poe(sem_choques(frase(RESPOSTA, p[k]), canto))
    violinos.poe([Som(s.inicio, s.duracao, s.altura) for s in segunda_voz(partes[5], harmonia, RE_MAIOR, 8)], transpoe=12)
    marimba.poe(sem_choques(frase(RESPOSTA, p[6]), canto), transpoe=-12)

    # clave em dois compassos, reco-reco, maracas em colcheias e congas
    clave = [F(0), F(3, 2), F(3), F(5), F(6)]
    reco = [(F(0), 2), (F(1), -6), (F(3, 2), -10), (F(2), -2), (F(3), -6), (F(7, 2), -10)]
    congas = [(MEIA, CONGA_MUDA, -10), (F(1), CONGA_MUDA, -2), (F(2), CONGA_MUDA, -8), (F(3), CONGA, 0), (F(7, 2), CONGA, -4), (F(3, 2), CONGA_GRAVE, -6)]
    for t in range(0, int(coda), 8):
        percussao.poe([Som(t + q, F(1, 4), CLAVE, 0) for q in clave])
    for t in range(0, int(coda), 4):
        parte = (t - 8) // 32 if t >= 8 else -1
        estrofe = parte >= 0 and ordem[parte] == "V"
        percussao.poe([Som(t + F(k, 2), F(1, 4), GANZA, -6 if k % 2 == 0 else -14) for k in range(8)])
        if parte >= 1 and not estrofe:
            percussao.poe([Som(t + q, F(1, 4), RECO, x - 4) for q, x in reco])
        if parte >= 2:
            percussao.poe([Som(t + q, F(1, 4), peca, x) for q, peca, x in congas])
        if parte == 6:
            percussao.poe([Som(t + q, F(1, 4), peca, x) for q, peca, x in ((F(0), BUMBO, 2), (F(3, 2), BUMBO, -4), (F(1), CAIXA, -8), (F(3), CAIXA, -4))])
    for t in (p[3], p[5], p[6]):
        percussao.poe([Som(t - 1 + F(k, 4), F(1, 4), CAIXA, -10 + 3 * k) for k in range(4)])

    # fecho: a frase alarga, o Ré fica preso e a banda responde "tchan, tchan"
    segundo.poe(segunda_voz(fecho[:-1], harmonia, RE_MAIOR) + [Som(coda + 4, F(5, 2), 69)])
    marimba.poe([Som(coda + 4 + F(k, 4), F(1, 4), 74 if k % 2 == 0 else 78, -4) for k in range(10)])
    violinos.poe([Som(coda + 4, F(5, 2), 78, 0), Som(coda, F(4), 73, -4)])
    guitarron.poe([Som(coda, F(2), 45, 2), Som(coda + 2, F(2), 40, 0), Som(coda + 4, F(5, 2), 38, 4)])
    violao.poe([Som(coda + q, d, n, 0) for q, d, c in ((0, 2, (52, 55, 61)), (2, 2, (52, 57, 61)), (4, 2, (50, 57, 62, 66))) for n in c])
    percussao.poe([Som(coda + 4 + F(k, 4), F(1, 4), GANZA, -10) for k in range(10)])
    for t, c, g in ((coda + 7, (61, 64, 67), 45), (coda + 8, (62, 66, 69), 38)):
        dura = MEIA if t < coda + 8 else F(1)
        vihuela.poe([Som(t, dura, n, 10) for n in c])
        violao.poe([Som(t, dura, n, 10) for n in ((52, 57, 61) if g == 45 else (50, 57, 62))])
        guitarron.poe([Som(t, dura, g, 8)])
        segundo.poe([Som(t, dura, 73 if g == 45 else 78, 4)])
        violinos.poe([Som(t, dura, 79 if g == 45 else 81, 4)])
        marimba.poe([Som(t, dura, n, 6) for n in c])
        percussao.poe([Som(t, F(1, 4), n, 6) for n in (BUMBO, CAIXA)])

    a.secao(0, "INTRO", "Clave e violão")
    for k, (tipo, rotulo) in enumerate((("B", "Refrão"), ("B", "Refrão, a dois trompetes"), ("A", "Estrofe com marimba"), ("B", "Refrão com violinos"),
                                        ("A", "Estrofe a três vozes"), ("B", "Refrão, trompetes e violinos"), ("B", "Refrão, a festa toda"))):
        a.secao(p[k], tipo, rotulo)
    a.secao(coda, "OUTRO", "Tchan, tchan")
    a.dinamica((0, 66), (p[0], 74), (p[1], 80), (p[2] - 2, 84), (p[2], 70), (p[3] - 2, 76), (p[3] - 2, 84), (p[4] - 2, 86), (p[4], 74), (p[5] - 2, 80),
               (p[5] - 2, 88), (p[6] - 2, 92), (p[6], 97), (coda, 100), (coda + 6, 92), (a.fim, 98))
    for k, tipo in enumerate(ordem):
        antes = F(3, 2) if tipo == "R" else F(0)
        a.frase(p[k] - antes, p[k] + 16 - antes, 7)
        a.frase(p[k] + 16 - antes, p[k] + 30, 7)
    a.andamento(p[2], 146)
    a.andamento(p[3], 152)
    a.andamento(p[4], 148)
    a.andamento(p[5], 156)
    a.andamento(p[6], 160)
    a.desliza(coda, coda + 4, 96)
    a.andamento(coda + 7, 132)
    a.acorde_final(2.2)
    return a
