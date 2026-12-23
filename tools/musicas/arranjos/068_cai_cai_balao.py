"""Cai, Cai, Balão em baião de festa junina: sanfona, rabeca, pife, violão, triângulo e zabumba. Quatro voltas e o balão que cai.

A melodia vem da fonte; a harmonia da primeira volta é a de costume. O refrão da rabeca, a harmonia da terceira volta e a queda são deste arranjo.
"""

from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, progressao
from levadas import TRIANGULO, TRIANGULO_MUDO, acordes, baixo, contracanto, dedilhado, segue_acorde, segunda_voz, sem_choques

BARRA = F(2)
VOLTA = 8 * BARRA
TOM = 2  # a fonte está em Dó; em Ré a sanfona e a rabeca brilham
RE_MAIOR = [2, 4, 6, 7, 9, 11, 1]
ZABUMBA, BACALHAU, PALMA = 36, 41, 39
SIMPLES = "C | C | C | G7 | G7 | G7 | G7 | C"
CHEIA = "C | C7 | F | G7 | Dm7 | G7 | G7 | C"
NO_CEU = "Am7 | Em7 | F7M | G7 | Dm7 | Dm7 | G7 | Am7"
# refrão da rabeca, com a sétima abaixada dos cantadores: (altura, duração)
REFRAO = [(81, 0.5), (81, 0.25), (79, 0.25), (78, 0.5), (74, 0.5), (72, 0.5), (74, 0.25), (76, 0.25), (74, 1),
          (79, 0.5), (79, 0.25), (78, 0.25), (76, 0.5), (73, 0.5), (74, 0.75), (76, 0.25), (74, 0.75)]


def em_fila(t: F, notas: list[tuple], transpoe: int = 0) -> list[Som]:
    """Notas uma depois da outra, a partir de `t`."""
    saida = []
    for altura, dura in notas:
        saida.append(Som(t, F(dura), altura + transpoe))
        t += F(dura)
    return saida


def baiao(de: F, compassos: int, zabumba: bool = True, forca: int = 0) -> list[Som]:
    toques = [(F(k, 4), TRIANGULO if k % 4 == 2 else TRIANGULO_MUDO, -2 if k % 4 == 2 else -12) for k in range(8)]
    if zabumba:
        toques += [(F(0), ZABUMBA, 6), (F(3, 4), ZABUMBA, 2), (F(1), BACALHAU, -2), (F(7, 4), BACALHAU, -10)]
    return [Som(de + c * BARRA + q, F(1, 4), p, x + forca) for c in range(compassos) for q, p, x in toques]


def monta() -> Arranjo:
    f = Fonte("068-cai-cai-balao")
    a = Arranjo(68, "cai-cai-balao", "Cai, Cai, Balão", "Cai, Cai, Balão (Fall, Fall, Balloon)", "brasil-infantil",
                tom=(2, False), formula=(2, 4), bpm=98, fonte=f,
                pais=("Brasil", "Brazil"),
                curiosidade="Hoje, soltar balão que possa causar incêndio, como os das festas juninas, é crime no Brasil, por uma lei de "
                            "1998.",
                curiosidade_en="Today, releasing balloons that can start fires, like those of the June festivals, is a crime in Brazil "
                               "under a 1998 law.")
    um = 4 * BARRA
    dois = um + VOLTA
    refrao = dois + VOLTA
    tres = refrao + 4 * BARRA
    quatro, cai = tres + VOLTA, tres + 2 * VOLTA
    a.fim = cai + 4 * BARRA
    a.faixa("MELODY", "accordion", "Sanfona", reverb=0.18)
    rabeca = a.faixa("COUNTER", "violin", "Rabeca", nivel=0, pan=0.3, reverb=0.18)
    pife = a.faixa("COUNTER", "flute", "Pife", nivel=-2, pan=-0.3, reverb=0.22)
    estrelas = a.faixa("COUNTER", "glockenspiel", "Estrelas", nivel=-8, pan=0.4, reverb=0.35)
    violao = a.faixa("HARMONY", "guitar", "Violão", nivel=4, pan=-0.2)
    grave = a.faixa("BASS", "pizzicato", "Baixo dedilhado", nivel=4)
    festa = a.faixa("DRUMS", "kit-brazil", "Zabumba, triângulo e palmas", nivel=-2)

    alto = 12 + TOM
    meia = F(1, 2)  # a anacruse: "Cai"
    volta = (F(3, 2), F(18))
    canto = [a.melodia(*volta, t - meia, transpoe=alto) for t in (um, dois, tres, quatro)]
    final = a.melodia(13, 18, cai + 1, transpoe=alto)  # "cai na rua do sabão"
    a.fermata(F(5, 2))
    tudo = [s for c in canto for s in c] + final

    def em_re(texto: str) -> list:
        return [(t, c.transpoe(TOM)) for t, c in progressao(texto, BARRA)]

    harmonia = a.acordes(em_re("C7 | C7 | F G7 | C"))
    harmonia += a.acordes(em_re(SIMPLES), um) + a.acordes(em_re(CHEIA), dois) + a.acordes(em_re("C7 | C7 | F G7 | C"), refrao)
    harmonia += a.acordes(em_re(NO_CEU), tres) + a.acordes(em_re(CHEIA), quatro) + a.acordes(em_re("C | G7 | C | C"), cai)

    def cadencia(de: F, ate: F) -> list[Som]:
        """O baixo do refrão, que no compasso de dois acordes vai para o Lá do segundo."""
        sons = segue_acorde(baixo("baiao", harmonia, de, ate, (38, 52)), harmonia)
        return [Som(s.inicio, s.duracao, s.altura + 12 if s.altura < 38 else s.altura, s.forca) for s in sons]

    # abertura: a rabeca puxa o refrão e a zabumba entra atrás
    rabeca.poe(em_fila(F(0), REFRAO), forca=-2)
    festa.poe(baiao(F(0), 2, zabumba=False) + baiao(2 * BARRA, 2))
    grave.poe(cadencia(2 * BARRA, um))

    for t in (um, dois):
        festa.poe(baiao(t, 8))
        grave.poe(baixo("baiao", harmonia, t, t + VOLTA, (38, 52)))
    violao.poe(sem_choques(acordes("baiao", harmonia, um + 4 * BARRA, refrao, (54, 72), tudo), tudo))
    rabeca.poe(segunda_voz(canto[1], harmonia, RE_MAIOR))

    # refrão: rabeca e pife em oitavas, com palmas
    rabeca.poe(em_fila(refrao, REFRAO), forca=4)
    pife.poe(em_fila(refrao, REFRAO, 12))
    violao.poe(acordes("baiao", harmonia, refrao, tres, (54, 71)))
    grave.poe(cadencia(refrao, tres))
    festa.poe(baiao(refrao, 4, forca=2) + [Som(refrao + k * BARRA + q, F(1, 4), PALMA, -2) for k in range(4) for q in (F(3, 4), F(3, 2))])

    # terceira volta: o balão lá no alto, só o triângulo por baixo
    desenho = [(F(0), F(1), 0, 2), (F(1, 2), F(1), 1, -4), (F(3, 4), F(1), 2, -4), (F(1), F(1), 3, 0), (F(3, 2), F(1, 2), 2, -4)]
    violao.poe(sem_choques(dedilhado("baiao", harmonia, tres, quatro, (50, 69), tudo, desenho), tudo))
    grave.poe(baixo("baiao", harmonia, tres, quatro, (38, 52), so_tonica=True), forca=-4)
    pife.poe(contracanto(harmonia, tres, quatro, (62, 73), canto[2]), forca=-2)
    festa.poe(baiao(tres, 7, zabumba=False, forca=-4))
    estrelas.poe([Som(tres + t, F(1), n) for t, n in ((1.5, 97), (3.5, 93), (5.5, 95), (6.75, 98), (7.25, 90), (9.5, 95), (11.5, 98), (13, 93))])
    festa.poe([Som(quatro - BARRA + F(k, 4), F(1, 4), BACALHAU if k % 2 else ZABUMBA, -10 + 2 * k) for k in range(8)])

    # quarta volta: arraial inteiro
    festa.poe(baiao(quatro, 8, forca=3) + [Som(quatro + k * BARRA + q, F(1, 4), PALMA, 0) for k in range(8) for q in (F(3, 4), F(3, 2))])
    violao.poe(sem_choques(acordes("baiao", harmonia, quatro, cai, (54, 72), tudo), tudo))
    grave.poe(baixo("baiao", harmonia, quatro, cai, (38, 52)))
    rabeca.poe(segunda_voz(canto[3], harmonia, RE_MAIOR))
    pife.poe(canto[3], transpoe=12)

    # o balão cai: escala que escorrega, e a zabumba dá o tombo
    for faixa, ns in ((violao, (57, 62, 66, 69)), (grave, (38,))):
        faixa.poe([Som(cai, F(1), n) for n in ns])
    festa.poe([Som(cai, F(1, 4), ZABUMBA, 4), Som(cai, F(1, 4), TRIANGULO, 0)])
    violao.poe([Som(cai + 2 + F(k, 2), F(2) - F(k, 2), n, -2) for k, n in enumerate((57, 61, 64, 67))])
    grave.poe([Som(cai + 2, F(2), 45), Som(cai + 4, F(2), 38)])
    violao.poe([Som(cai + 4 + F(k, 12), F(2), n) for k, n in enumerate((50, 57, 62, 66))])
    escorrega = [93, 91, 90, 88, 86, 85, 83, 81]
    pife.poe([Som(cai + 4 + F(1, 2) + F(k, 4), F(1, 4), n, -k) for k, n in enumerate(escorrega)])
    tombo = cai + 3 * BARRA + 1
    for faixa, ns in ((violao, (50, 57, 62, 66, 69)), (grave, (38,)), (rabeca, (74, 78)), (estrelas, (86,))):
        faixa.poe([Som(tombo, F(1), n, 6) for n in ns])
    festa.poe([Som(tombo, F(1, 2), ZABUMBA, 8), Som(tombo, F(1, 2), TRIANGULO, 4)])

    a.secao(0, "INTRO", "A rabeca chama")
    a.secao(um, "A", "Cai, cai, balão")
    a.secao(dois, "A", "Rabeca em terças")
    a.secao(refrao, "BRIDGE", "Volta no arraial")
    a.secao(tres, "B", "O balão lá no alto")
    a.secao(quatro, "C", "Arraial inteiro")
    a.secao(cai, "OUTRO", "Cai na rua do sabão")
    a.dinamica((0, 74), (um, 74), (dois, 78), (refrao, 86), (tres - 1, 84), (tres - 1, 58), (tres + 12, 66), (quatro - 1, 84), (quatro, 90), (cai, 96),
               (cai + 1, 78), (cai + 4, 68), (tombo - 1, 66), (tombo, 82), (a.fim, 82))
    for t in (um, dois, tres, quatro):
        a.frase(t - meia, t + 7, 7)
        a.frase(t + F(15, 2), t + VOLTA, 8)
    a.andamento(refrao, 102)
    a.andamento(tres, 92)
    a.desliza(tres + 12, quatro, 104)
    a.andamento(cai + 1, 90)
    a.desliza(cai + 1, cai + 4, 66)
    a.andamento(tombo, 96)
    a.acorde_final(2.2)
    return a
