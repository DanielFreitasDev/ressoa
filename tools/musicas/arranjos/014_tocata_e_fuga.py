"""Tocata e Fuga em Ré menor, só com registros de órgão. A tocata inteira, a entrada da fuga e o final da obra.

Todas as notas são da partitura; as faixas são os registros que o organista puxaria: dois teclados, os acordes, o jogo de
4 pés (uma oitava acima, nos momentos cheios), a pedaleira e o seu jogo de 16 pés (uma oitava abaixo).
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, acordes_das_notas, corta, menos, move

DIREITA, ESQUERDA, PEDAL = 0, 1, 2
JUNTAS = [DIREITA, ESQUERDA]
# Depois da exposição do sujeito a música salta do compasso 32 para o 123, no mesmo Ré menor e no mesmo ponto do compasso.
SALTO, CHEGADA = F(126), F(490)
DESLOCA = SALTO - CHEGADA
FIM = F(208)


def c(n: int) -> F:
    """Onde o compasso n da partitura cai na música."""
    return F(4 * (n - 1)) + (DESLOCA if n > 32 else 0)


# de, até (no tempo da partitura) e as mãos que levam a linha principal, que passa de uma para a outra
LINHA = [(F(12), F(60), DIREITA), (F(60), F(68), JUNTAS), (F(68), F(72), DIREITA), (F(147, 2), F(118), DIREITA), (F(118), SALTO, ESQUERDA),
         (CHEGADA, F(506), DIREITA), (F(506), F(516), JUNTAS), (F(516), F(536), DIREITA), (F(536), F(560), JUNTAS), (F(560), F(572), DIREITA)]


def monta() -> Arranjo:
    f = Fonte("014-tocata-e-fuga")
    # O leitor junta as fusas mais rápidas do MIDI; nestes dois lugares a linha vem da outra edição, que as escreve por extenso.
    exata = Fonte("014-tocata-e-fuga", "b.krn")
    a = Arranjo(14, "tocata-e-fuga", "Tocata e Fuga em Ré menor", "Toccata and Fugue in D minor", "classicos", tom=(2, True), formula=(4, 4),
                bpm=24, fonte=f, compositor="Johann Sebastian Bach", ano="c. 1704",
                curiosidade="Em 1981, o musicólogo Peter Williams pôs em dúvida se a obra é mesmo de Bach. O debate continua até hoje.",
                curiosidade_en="In 1981, the musicologist Peter Williams questioned whether Bach really wrote this piece. The debate is "
                               "still open.")
    a.fim = FIM
    a.mestre = {"reverbSize": 0.9, "reverbDamp": 0.35}
    a.faixa("MELODY", "pipe-organ", "Órgão, primeiro teclado", reverb=0.4)
    segundo = a.faixa("COUNTER", "pipe-organ", "Órgão, segundo teclado", nivel=3, pan=-0.2, reverb=0.4)
    agudo = a.faixa("COUNTER", "pipe-organ", "Órgão, 4 pés", nivel=-4, pan=0.2, reverb=0.45)
    acordes = a.faixa("HARMONY", "pipe-organ", "Órgão, acordes", nivel=8, reverb=0.4)
    pedaleira = a.faixa("BASS", "pipe-organ", "Órgão, pedaleira", nivel=4, reverb=0.35)
    fundo = a.faixa("SUB", "sub", "Pedaleira, 16 pés", nivel=-2, reverb=0.1, mono=True)

    linha = a.melodia(F(0), F(12), F(0), DIREITA, fonte=exata) + a.melodia(F(72), F(147, 2), F(72), DIREITA, fonte=exata)
    for de, ate, maos in LINHA:
        linha += a.melodia(de, ate, de + (DESLOCA if de >= CHEGADA else 0), maos)
    linha = sorted(linha, key=lambda s: s.inicio)
    linha = [replace(s, duracao=min(s.duracao, p.inicio - s.inicio)) for s, p in zip(linha, linha[1:])] + linha[-1:]
    a.corrige(c(23) + F(23, 6), 64, "a fonte a escreve Si bemol; a figura do compasso, a mão esquerda e a fonte b pedem Mi")

    def escrita(parte: int) -> list[Som]:
        inteira = f.le(F(0), f.fim, parte)
        return corta(inteira, F(12), SALTO) + move(corta(inteira, CHEGADA, F(572)), DESLOCA)

    direita, esquerda, pedal = (escrita(p) for p in (DIREITA, ESQUERDA, PEDAL))

    # abertura: três vezes o mesmo gesto em oitavas, com o mordente, e o acorde que nasce do pedal
    for t in (0, 2, 4):
        a.mordente(F(t), -2, F(1, 32))
    for s in exata.le(F(0), F(6), ESQUERDA):
        if s.inicio in (0, 2, 4):
            segundo.poe([Som(s.inicio, F(1, 32), s.altura), Som(s.inicio + F(1, 32), F(1, 32), s.altura - 2),
                         Som(s.inicio + F(1, 16), s.duracao - F(1, 16), s.altura)])
        else:
            segundo.poe([s])
    pedaleira.poe([Som(F(6), F(9, 2), 38)])
    acordes.poe([Som(6 + F(k, 6), F(9) - 6 - F(k, 6), n) for k, n in enumerate((49, 52, 55, 58, 61), 1)])
    acordes.poe([Som(F(9), F(1, 4), 55), Som(F(9), F(3, 2), 50), Som(F(37, 4), F(1, 4), 52), Som(F(19, 2), F(1), 54), Som(F(9), F(3, 2), 57)])
    segundo.poe([Som(F(47, 4), F(1, 4), 49)])

    # a subida do compasso 19 já está na linha principal, tirada da outra edição
    direita = [s for s in direita if not 72 <= s.inicio < F(147, 2)]

    # o acorde do compasso 10 também sobe do pedal; a melodia é a última nota a entrar
    segundo_acorde = sorted(s.altura for s in direita + esquerda if s.inicio == 39)
    acordes.poe([Som(38 + F(k, 8), F(41) - 38 - F(k, 8), n) for k, n in enumerate(segundo_acorde[:-1], 1)])
    direita, esquerda = ([s for s in mao if s.inicio != 39] for mao in (direita, esquerda))

    em_bloco = [(F(106), F(118)), (c(127), c(127) + 2), (c(130), c(133) + 2), (c(136) + 3, FIM)]
    blocos = [s for s in esquerda if any(de <= s.inicio < ate for de, ate in em_bloco)]
    acordes.poe(menos(direita + blocos, linha))
    segundo.poe(menos(menos(esquerda, blocos), linha))
    pedaleira.poe(pedal)
    fundo.poe([replace(s, altura=s.altura - 12) for s in pedaleira.sons])
    agudo.poe([s for de, ate in [(c(19), c(22)), (F(106), F(114)), (c(125), c(127) + 2), (c(137), FIM)] for s in corta(linha, de, ate)], transpoe=12)

    a.acordes(acordes_das_notas([s for x in a.faixas for s in x.sons], F(0), FIM, F(2)))

    for t, tipo, rotulo in [(F(0), "INTRO", "O gesto que todos conhecem"), (c(4), "A", "Tercinas em oitavas"), (c(12), "B", "Pergunta sobre um Lá"),
                            (c(16), "B", "Teclado e pedal"), (c(22), "BUILD", "Voltas que descem e sobem"), (c(27), "C", "Acordes cheios"),
                            (c(30), "A", "Cadência e entrada da fuga"), (c(127), "B", "Escalas livres"), (c(130), "BUILD", "O pedal sozinho"),
                            (c(133), "B", "Presto"), (c(137), "C", "Os acordes mais fortes"), (c(141), "OUTRO", "Molto adagio")]:
        a.secao(t, tipo, rotulo)
    a.dinamica((0, 92), (4, 96), (7, 102), (11, 94), (12, 76), (20, 82), (27, 92), (28, 84), (36, 78), (39, 102), (41, 90), (44, 80), (46, 66),
               (50, 76), (58, 62), (60, 84), (63, 86), (F(129, 2), 72), (67, 74), (68, 84), (74, 90), (80, 86), (84, 92), (88, 78), (99, 64),
               (104, 84), (106, 106), (112, 100), (117, 90), (118, 74), (126, 82), (136, 94), (140, 98), (142, 80), (151, 88), (152, 98),
               (162, 90), (164, 80), (172, 90), (179, 98), (180, 104), (195, 108), (199, 106), (FIM, 98))
    for t in (12, 20, 28, 44, 52, 60, 64, 68, 72, 76, 80, 84, 92, 100, 118, 126, 132, 142, 146, 164, 168, 172, 176):
        a.frase(F(t), F(t + 4), 5)

    # o tempo é livre como no original: cada parte tem o seu
    for t, bpm in [(F(1, 2), 44), (2, 24), (F(5, 2), 44), (4, 24), (F(9, 2), 44), (6, 42), (10, 62), (c(4), 98), (c(10) + 2, 44), (41, 62),
                   (c(12) + 1, 88), (c(16), 74), (c(22), 60), (86, 112), (106, 60), (118, 84), (c(127), 66), (c(130), 62), (c(133), 88),
                   (c(136) + 3, 80), (c(137), 88), (c(141), 58)]:
        a.andamento(F(t), bpm)
    a.desliza(196, 202, 44)
    a.respira(c(12) + 1, 0.8)
    a.respira(c(28), 0.9)
    a.respira(c(127), 0.8, F(2))
    a.respira(c(141), 0.75, F(2))
    a.acorde_final(4.8)
    return a
