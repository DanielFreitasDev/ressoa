"""Marcha Turca, para banda de janízaros: a tropa vem de longe, passa com bumbo e pratos e some na estrada.

Tema e Variação I vêm do Op. 76, levado de Ré para o Si bemol da marcha de "As Ruínas de Atenas". As apojaturas, que o
Op. 76 não traz, são as da segunda fonte, que segue a marcha.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, ataques, corta, menos, move, toca
from levadas import BUMBO, CAIXA, PANDEIRO, PRATO, TRIANGULO, TRIANGULO_MUDO, acordes, baixo

ALTO, MEIO = 8, -4  # de Ré para Si bemol, acima ou abaixo
OITO = 16  # oito compassos, em semínimas


def monta() -> Arranjo:
    f = Fonte("006-marcha-turca")
    a = Arranjo(6, "marcha-turca", "Marcha Turca de As Ruínas de Atenas", "Turkish March from The Ruins of Athens", "classicos",
                tom=(10, False), formula=(2, 4), bpm=120, fonte=f,
                curiosidade_en="Its tune inspired \"The Elephant Never Forgets\", the opening theme of the Mexican TV sitcom El Chavo del Ocho.")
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
        return sorted(mel.sons[antes:], key=lambda s: s.inicio), vozes, graves

    def bate(de: F, ate: F, toques: str, peca: int, forte: int, fraco: int) -> None:
        """Um compasso de semicolcheias, repetido: X forte, x fraco."""
        t = F(de)
        while t < ate:
            banda.poe([Som(t + F(k, 4), F(1, 4), peca, forte if c == "X" else fraco) for k, c in enumerate(toques) if c != "." and t + F(k, 4) < ate])
            t += 2

    harmonia = []
    contratempo = [(F(1, 2), F(1, 4), 0), (F(1), F(1, 4), 0), (F(3, 2), F(1, 4), -2)]
    voltas = [(longe + k * OITO, x, e, "longe", k) for k, (x, e) in enumerate(((primeira, batidas), (segunda, batidas), (resposta, da_resposta), (resposta, da_resposta)))]
    voltas += [(todos + k * OITO, x, e, "todos", k) for k, (x, e) in enumerate(((primeira, batidas), (segunda, batidas), (resposta, da_resposta), (resposta, da_resposta)))]
    voltas += [(adeus, segunda, batidas, "adeus", 0), (adeus + OITO, resposta, da_resposta, "adeus", 1)]
    for em, trechos, enfeites, onde, k in voltas:
        ate = em + OITO
        linha, vozes, graves = parte(trechos, em, enfeites)
        harmonia += a.acordes(acordes_das_notas([*linha, *vozes, *graves], em, ate, F(1)))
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
    t, escrita = variacao, []
    for de, ate in corrida:
        escrita += a.melodia(de, ate, t, transpoe=MEIO)
        esquerda = [s for s in move(f.le(de, ate, 1), t, MEIO) if s.altura >= 50 and s.duracao == F(1, 4)]
        clarinete.poe(toca(esquerda, 0.7), forca=-4)
        escrita += move(f.le(de, ate, 1), t, MEIO)
        t += ate - de
    da_corrida = a.acordes(acordes_das_notas(escrita, variacao, todos, F(1)))
    harmonia += da_corrida
    fundo.poe(toca(baixo("marcha", harmonia, variacao, todos, (30, 46)), 0.8))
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
    acentos = {em + t for em, _, enfeites, _, _ in voltas for t in enfeites}
    mel.sons = [Som(s.inicio, s.duracao, s.altura, s.forca + 7) if s.inicio in acentos else s for s in mel.sons]
    for em, _, _, _, _ in voltas:
        a.frase(em, em + OITO, 4)
    for k in range(4):
        a.frase(variacao + 8 * k, variacao + 8 * k + 8, 5)
    a.andamento(todos, 122)
    a.excecao("andamento", "a marcha se afasta no mesmo passo, sem ritardando")
    return a
