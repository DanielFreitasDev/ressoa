"""Marcha Turca, para banda de janízaros: a tropa vem de longe, passa com bumbo e pratos e some na estrada.

Tema e Variação I vêm do Op. 76, levado de Ré para o Si bemol da marcha de "As Ruínas de Atenas". As apojaturas, que o
Op. 76 não traz, são as da segunda fonte, que segue a marcha.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, ataques, inferior, menos, move, progressao, toca, uma_voz
from levadas import BUMBO, CAIXA, PANDEIRO, PRATO, TRIANGULO, TRIANGULO_MUDO, acordes, baixo

ALTO, MEIO = 8, -4  # de Ré para Si bemol, acima ou abaixo
OITO = 16  # oito compassos, em semínimas
COMPASSO = F(2)

# A harmonia vai à mão, já em Si bemol: lida de semínima em semínima, ela adiantava o acorde que só entra na última colcheia
# (c. 7, 16 e 33 da fonte) e tomava por fundamental as bordaduras do baixo (c. 27-30).
TEMA = "Bb | Bb | Bb | Bb | Bb | Bb | Bb % % D7"
PRIMEIRA, SEGUNDA = f"{TEMA} | Gm F/A", f"{TEMA} | Gm"  # a casa 1 volta ao começo; a casa 2 repousa
RESPOSTA = "Gm | F7 | F7 | Bb | Bb | Bb | Bb % % F7 | Bb"
CORRIDA = """Bb | Bb | Bb/F Eb Bb/D F7/C | Bb F7/C % % | Bb | Bb | Bb/F Eb Bb/D % | Gm
             | Gm | F | F | Bb | Bb | Bb | Bb/F Eb Bb/D F7 | Bb"""
# compassos da Variação I em que a voz grave da mão esquerda anda em colcheias -> oitavas que ela desce até o contrabaixo
BAIXO_CAMINHA = {20: 2, 21: 2, 24: 2, 27: 1, 28: 1, 29: 1, 30: 1, 33: 2}


def monta() -> Arranjo:
    f = Fonte("006-marcha-turca")
    a = Arranjo(6, "marcha-turca", "Marcha Turca de As Ruínas de Atenas", "Turkish March from The Ruins of Athens", "classicos",
                tom=(10, False), formula=(2, 4), bpm=120, fonte=f,
                compositor="Ludwig van Beethoven", ano="1811",
                curiosidade="Uma versão eletrônica desta marcha, \"The Elephant Never Forgets\", de 1970, virou o tema de abertura do "
                            "seriado Chaves.",
                curiosidade_en="An electronic version of this march, \"The Elephant Never Forgets\", from 1970, became the theme of the "
                               "Mexican TV sitcom El Chavo del Ocho.")
    longe = F(4)
    variacao = longe + 4 * OITO
    todos = variacao + 2 * OITO
    adeus = todos + 4 * OITO
    fecho = adeus + 2 * OITO
    a.fim = fecho + 4

    mel = a.faixa("MELODY", "flute", "Flautas", reverb=0.25)
    oboe = a.faixa("COUNTER", "oboe", "Oboés", nivel=2, pan=-0.25, reverb=0.25)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinetes, segunda voz", nivel=2, pan=0.25, reverb=0.25)
    trompete = a.faixa("COUNTER", "trumpet", "Trompetes", nivel=4, pan=0.35, reverb=0.3)
    trompas = a.faixa("HARMONY", "horn", "Trompas", nivel=2, pan=-0.35, reverb=0.3)
    fagote = a.faixa("HARMONY", "bassoon", "Fagotes", nivel=2, pan=-0.1, reverb=0.25)
    fundo = a.faixa("BASS", "double-bass", "Contrabaixos", reverb=0.2)
    banda = a.faixa("DRUMS", "kit-orchestra", "Bumbo, pratos, caixa e triângulo", reverb=0.3)

    # cada parte do tema: (começo na fonte, onde entra na volta); a repetição troca a casa 1 pela 2
    primeira = [(f.compasso(1), f.compasso(9))]
    segunda = [(f.compasso(1), f.compasso(8)), (f.compasso(9), f.compasso(10))]
    resposta = [(f.compasso(10), f.compasso(18))]
    batidas = {f.compasso(k) - f.compasso(1): (68,) for k in (1, 2, 5, 6)}  # nota da fonte -> apojatura
    da_resposta = {F(0): (71, 73), F(2): (73, 74), F(4): (73, 74), F(5): (73, 74), F(6): (74, 76), F(7): (74, 76), F(8): (68,), F(10): (68,)}

    def parte(trechos: list, em: F, enfeites: dict) -> tuple[list[Som], list[Som], list[Som]]:
        """Põe o tema e as apojaturas; devolve a melodia tocada, a segunda voz e a mão esquerda, já no lugar."""
        antes = len(mel.sons)
        vozes, graves, t = [], [], em
        for de, ate in trechos:
            linha = a.melodia(de, ate, t, transpoe=ALTO)
            vozes += menos(move(f.le(de, ate, 0), t, ALTO), linha)
            graves += move(f.le(de, ate, 1), t, MEIO)
            t += ate - de
        for quando, alturas in enfeites.items():
            a.apojatura(em + quando, [n + ALTO for n in alturas])
        return uma_voz(mel.sons[antes:]), vozes, graves

    def bate(de: F, ate: F, toques: str, peca: int, forte: int, fraco: int) -> None:
        """Um compasso de semicolcheias, repetido: X forte, x fraco."""
        t = F(de)
        while t < ate:
            banda.poe([Som(t + F(k, 4), F(1, 4), peca, forte if c == "X" else fraco) for k, c in enumerate(toques) if c != "." and t + F(k, 4) < ate])
            t += 2

    harmonia = []
    contratempo = [(F(1, 2), F(1, 4), 0), (F(1), F(1, 4), 0), (F(3, 2), F(1, 4), -2)]
    tema = [(primeira, batidas, PRIMEIRA), (segunda, batidas, SEGUNDA), (resposta, da_resposta, RESPOSTA), (resposta, da_resposta, RESPOSTA)]
    voltas = [(longe + k * OITO, *x, "longe", k) for k, x in enumerate(tema)]
    voltas += [(todos + k * OITO, *x, "todos", k) for k, x in enumerate(tema)]
    voltas += [(adeus + k * OITO, *x, "adeus", k) for k, x in enumerate(tema[1:3])]
    for em, trechos, enfeites, cifras, onde, k in voltas:
        ate = em + OITO
        linha, vozes, graves = parte(trechos, em, enfeites)
        harmonia += a.acordes(progressao(cifras, COMPASSO), em)
        fagote.poe(toca(ataques(graves, "agudo"), 0.6))
        no_grave = [s for s in ataques(graves) if s.altura <= 40]
        fundo.poe(toca(no_grave, 0.9))
        if onde == "todos" or (onde == "longe" and k >= 1) or onde == "adeus":
            clarinete.poe(vozes)
        if onde == "todos" or (onde == "longe" and k >= 2) or (onde == "adeus" and k == 0):
            oboe.poe(linha)
        if onde == "todos" or (onde == "longe" and k == 3) or (onde == "adeus" and k == 0):
            trompas.poe(acordes("marcha", harmonia, em, ate, (53, 70), linha, ritmo=contratempo))
        if onde == "todos":
            trompete.poe(toca(linha, 0.8), transpoe=-12)

    # Variação I: a flauta corre em semicolcheias sobre os clarinetes da mão esquerda
    corrida = [(f.compasso(18), f.compasso(25)), (f.compasso(26), f.compasso(34)), (f.compasso(35), f.compasso(35) + F(3, 2))]
    t, caminham, caminhado = variacao, [], []
    for de, ate in corrida:
        a.melodia(de, ate, t, transpoe=MEIO)
        esquerda = [s for s in move(f.le(de, ate, 1), t, MEIO) if s.altura >= 50 and s.duracao == F(1, 4)]
        clarinete.poe(toca(esquerda, 0.7), forca=-4)
        for n, oitavas in BAIXO_CAMINHA.items():
            if de <= f.compasso(n) < ate:
                em = t + f.compasso(n) - de
                caminham.append(em)
                voz = [s for s in inferior(f.le(f.compasso(n), f.compasso(n + 1), 1)) if s.inicio % F(1, 2) == 0]
                caminhado += move([Som(s.inicio, max(s.duracao, F(1, 2)), s.altura) for s in voz], em, MEIO - 12 * oitavas)
        t += ate - de
    harmonia += a.acordes(progressao(CORRIDA, COMPASSO), variacao)
    # nos outros compassos o contrabaixo marca fundamental e quinta
    marcado = [s for s in baixo("marcha", harmonia, variacao, todos, (30, 46)) if not any(de <= s.inicio < de + COMPASSO for de in caminham)]
    fundo.poe(toca(marcado + caminhado, 0.8))
    trompas.poe(acordes("marcha", harmonia, variacao + OITO, todos - 1, (53, 68), mel.sons, ritmo=contratempo), forca=-4)

    # a banda chega aos poucos; o bumbo marca o primeiro tempo e os pratos só entram no forte
    bate(F(0), longe + 2 * OITO, "X.......", BUMBO, 0, 0)
    bate(F(0), longe + 4 * OITO, "..x.x.x.", TRIANGULO_MUDO, 0, -6)
    bate(longe + 2 * OITO, longe + 4 * OITO, "X...x...", BUMBO, 2, -8)
    bate(longe + 2 * OITO, longe + 4 * OITO, "x.xxx.x.", CAIXA, 0, -18)
    bate(variacao, todos - 2, "X...x.x.", PANDEIRO, -4, -12)
    bate(variacao + OITO, todos - 2, "X...x...", BUMBO, 0, -10)
    banda.poe([Som(todos - 2 + F(k, 4), F(1, 4), CAIXA, -18 + 3 * k) for k in range(8)])
    bate(todos, adeus, "X...X...", BUMBO, 6, 0)
    bate(todos, adeus, "X.......", PRATO, -2, 0)
    bate(todos, adeus, "x.xxX.x.", CAIXA, -4, -12)
    bate(todos, adeus, "..X.X.X.", TRIANGULO, -8, 0)
    bate(adeus, adeus + OITO, "X...x...", BUMBO, 2, -8)
    bate(adeus, adeus + OITO, "x.xxx.x.", CAIXA, 0, -18)
    bate(adeus + OITO, fecho, "X.......", BUMBO, 0, 0)
    bate(adeus, fecho, "..x.x.x.", TRIANGULO_MUDO, 0, -6)
    banda.poe([Som(fecho, F(1, 2), BUMBO, -4), Som(fecho + 2, F(1, 2), BUMBO, -8), Som(fecho + 2, F(2), TRIANGULO, -8)])
    fundo.poe([Som(fecho, F(1, 2), 34), Som(fecho + 2, F(3, 2), 34)])
    fagote.poe([Som(F(k, 2), F(1, 4), 46) for k in range(8)] + [Som(fecho, F(1, 2), 46), Som(fecho + 2, F(3, 2), 46)])
    fundo.poe([Som(F(0), F(1, 2), 34), Som(F(2), F(1, 2), 34)])
    clarinete.poe([Som(fecho + 2, F(3, 2), n) for n in (62, 65, 70)])
    a.acordes([(F(0), harmonia[0][1])])
    a.acordes([(F(0), harmonia[0][1])], fecho)

    a.secao(0, "INTRO", "Tambores ao longe")
    a.secao(longe, "A", "A tropa vem vindo")
    a.secao(longe + 2 * OITO, "B", "Mais perto")
    a.secao(variacao, "C", "A flauta corre")
    a.secao(todos, "DROP", "Passa a banda inteira")
    a.secao(todos + 2 * OITO, "B", "Bumbo e pratos")
    a.secao(adeus, "OUTRO", "Some na estrada")
    a.dinamica((0, 48), (longe, 54), (longe + OITO, 58), (longe + 2 * OITO, 66), (variacao, 76), (variacao, 66), (variacao + OITO, 72), (todos - 2, 82),
               (todos, 96), (todos + 2 * OITO, 98), (adeus - 4, 102), (adeus, 86), (adeus + OITO, 66), (fecho, 46), (a.fim, 40))
    # os acentos da partitura: a primeira nota de cada ligadura
    acentos = {em + t for em, _, enfeites, _, _, _ in voltas for t in enfeites}
    mel.sons = [Som(s.inicio, s.duracao, s.altura, s.forca + 7) if s.inicio in acentos else s for s in mel.sons]
    for em, *_ in voltas:
        a.frase(em, em + OITO, 4)
    for k in range(4):
        a.frase(variacao + 8 * k, variacao + 8 * k + 8, 5)
    a.andamento(todos, 122)
    a.excecao("andamento", "a marcha se afasta no mesmo passo, sem ritardando")
    a.acorde_final(2.4)
    return a
