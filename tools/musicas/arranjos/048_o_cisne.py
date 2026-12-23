"""O Cisne, para violoncelo, harpa e piano (os dois pianos do original), com cordas, celesta e contrabaixo. Peça inteira.

A água nunca para: a harpa faz as semicolcheias e o piano as colcheias da partitura. O resto do conjunto só chega aos
poucos, e nunca com uma melodia própria, para o cisne passar sozinho.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, corta, pedal, progressao
from levadas import camada, sem_choques

HARMONIA = """
G | G | Am/G | Am/G D7/G | G | G | A#dim/G F#7 | Bm/F# F#7 | Bm | G/B A#dim | D7sus4/A D7 | F/A Abdim | C7sus4/G C7 |
F7M Am/E | D Am/E | Bm7b5/F A/E | Dm D7/C | G | Am/G | Am/G D7/G | G7 E7 | Am D7/A | G/B Am7/E | G/D | Em/D D7 | G | G | G
""".replace("\n", " ")

# onde a transcrição repete o desenho do arpejo e a edição Durand (1890, p. 2 e 3) muda uma nota: (compasso, tempo): altura
DURAND = {
    **{(11, F(4 * t + 3, 4)): 66 for t in (3, 4, 5)},
    **{(13, F(4 * t + 3, 4)): 64 for t in (3, 4, 5)},
    (14, F(9, 4)): 59, (14, F(11, 4)): 62, **{(14, F(4 * t + 1, 4)): 60 for t in (3, 4, 5)},
    **{(20, F(4 * t + 1, 4)): 66 for t in (3, 4, 5)},
}


def c(k: int) -> F:
    return F(6 * (k - 1))


def monta() -> Arranjo:
    f = Fonte("048-o-cisne")
    a = Arranjo(48, "o-cisne", "O Cisne (O Carnaval dos Animais)", "The Swan (The Carnival of the Animals)", "classicos", tom=(7, False),
                formula=(6, 4), bpm=70, fonte=f,
                compositor="Camille Saint-Saëns", ano="1886",
                curiosidade="Foi o único número do Carnaval dos Animais que Saint-Saëns deixou tocar em público enquanto viveu.",
                curiosidade_en="It was the only movement of The Carnival of the Animals that Saint-Saëns allowed to be played in public "
                               "in his lifetime.")
    a.fim = c(29)
    mel = a.faixa("MELODY", "cello", "Violoncelo", pan=-0.05, reverb=0.35)
    harpa = a.faixa("ARPEGGIO", "harp", "Harpa", nivel=2, pan=0.3, reverb=0.4)
    piano = a.faixa("HARMONY", "piano", "Piano", nivel=-1, pan=-0.3, reverb=0.35)
    cordas = a.faixa("PAD", "string-ensemble", "Cordas em surdina", nivel=0, reverb=0.5)
    celesta = a.faixa("ARPEGGIO", "celesta", "Celesta", nivel=-2, pan=0.45, reverb=0.55)
    baixo = a.faixa("BASS", "double-bass", "Contrabaixo", nivel=-3, pan=0.1, reverb=0.3)

    # a última nota atravessa o c. 26 e boa parte do 27: na edição impressa são três notas ligadas
    a.melodia(F(0), c(26) + 1, F(0))
    a.fermata(F(19, 2))
    tema = list(mel.sons)

    troca = {c(k) + t: altura for (k, t), altura in DURAND.items()}
    direita = [replace(s, altura=troca.get(s.inicio, s.altura)) for s in f.le(F(0), a.fim, 1)]
    esquerda = f.le(F(0), a.fim, 2)
    trocas = [c(1) + 3 * k for k in range(57) if c(1) + 3 * k != c(24) + 3]
    harpa.poe(pedal(direita, trocas))
    anda = lambda s: c(17) + 3 <= s.inicio < c(18)  # aqui o baixo caminha em oitavas; com pedal viraria borrão
    piano.poe(pedal([s for s in esquerda if not anda(s)], trocas) + [s for s in esquerda if anda(s)])
    piano.poe([Som(c(24), F(3), 38)])  # o Ré grave em nota pequena da edição Durand, que a transcrição perde na leitura

    # o contrabaixo segura a primeira nota de cada meio compasso e acompanha onde o baixo anda
    passos = {c(k) + t for k in range(6, 24) for t in (0, 3)} | {c(17) + 4, c(17) + 5, c(21) + 2, c(25), c(28)}
    graves = sorted([s for s in esquerda if s.inicio in passos and s.altura <= 48] + [Som(c(24), F(3), 38)], key=lambda s: (s.inicio, s.altura))
    unicos = {s.inicio: s for s in reversed(graves)}
    linha = [unicos[t] for t in sorted(unicos)]
    fins = [s.inicio for s in linha[1:]] + [a.fim]
    baixo.poe([replace(s, duracao=min(fim - s.inicio, F(3))) for s, fim in zip(linha, fins)])

    harmonia = a.acordes(progressao(HARMONIA, F(6)))
    for x, y in [(c(9), c(18)), (c(20), c(24)), (c(26), a.fim)]:
        cordas.poe(sem_choques(camada(harmonia, x, y, (52, 67)), tema))

    # celesta: o reflexo da nota mais alta do arpejo quando o tema volta, e as ondulações agudas do fim
    celesta.poe([s for s in direita if c(18) <= s.inicio < c(23) and s.inicio % 3 == F(1, 2)], transpoe=12)
    celesta.poe([replace(s, duracao=F(1)) for s in corta(direita, c(26), c(27) + 3)], forca=4)

    for k, tipo, rotulo in [(1, "INTRO", "A água"), (2, "A", "O cisne aparece"), (9, "B", "O lago escurece"), (14, "BUILD", "A luz vem e vai"),
                            (18, "A", "O tema volta, com reflexos"), (21, "B", "O voo que não acontece"), (24, "BREAK", "Quase parado"),
                            (26, "OUTRO", "Some na água")]:
        a.secao(c(k), tipo, rotulo)
    a.dinamica((0, 54), (c(2), 64), (c(3), 66), (c(4), 66), (c(5), 76), (c(6), 66), (c(7), 70), (c(8), 72), (c(9), 84), (c(10), 80), (c(11), 74),
               (c(12), 78), (c(13), 70), (c(14), 66), (c(15), 82), (c(16), 70), (c(17), 86), (c(18), 64), (c(19), 66), (c(20), 70), (c(21), 82),
               (c(22), 98), (c(23), 82), (c(23) + 3, 74), (c(24), 82), (c(25), 66), (c(26), 56), (c(27), 52), (a.fim, 40))
    for x, y in [(2, 4), (4, 6), (6, 8), (8, 10), (10, 12), (12, 14), (14, 16), (16, 18), (18, 20), (20, 22), (22, 24), (24, 26)]:
        a.frase(c(x), c(y), 7)
    # o arco pede tempo: cada frase chega cedendo e a seguinte retoma
    for k in (6, 9, 14):
        a.respira(c(k), 0.88, F(1))
    a.respira(c(18), 0.78, F(2))
    a.andamento(c(9), 73)
    a.andamento(c(18), 69)
    a.desliza(c(20) + 3, c(22), 75)
    a.desliza(c(22) + 3, c(24), 62)
    a.desliza(c(25), c(25) + 3, 52)  # Rit. e Lento na partitura
    a.andamento(c(25) + 3, 48)
    a.andamento(c(26), 68)
    a.desliza(c(27) + 3, c(28), 46)
    a.andamento(c(28), 62)
    a.acorde_final(4.8)
    return a
