"""When the Saints Go Marching In, para banda de rua de Nova Orleans: trompete, clarinete, trombone, saxofone, banjo, tuba e caixa.

A melodia vem da fonte e fica sempre com o trompete. Começa como cortejo, lento, com metade do refrão; o Ré com sétima fica
no ar, a caixa chama e a banda dispara. Seguem quatro refrões, o último em Si bemol, e o fecho repetido.
"""

from dataclasses import replace
from fractions import Fraction as F

from arranjo import Arranjo, Fonte, Som, move, progressao, toca, uma_voz
from levadas import BUMBO, CAIXA, CHIMBAL, PRATO, acordes, baixo, segunda_voz, sem_choques

BARRA = F(4)
VOLTA = 16 * BARRA
QUARTO = F(1, 4)
PANDEIROLA, SINO, CONDUCAO, TOM_GRAVE = 54, 56, 51, 41
SI_BEMOL = [10, 0, 2, 3, 5, 7, 9]


def frase(texto: str, em: F, forca: int = 0) -> list[Som]:
    """"60:1 -:1/2 62:1/2" vira notas em sequência (altura MIDI : duração); o traço é pausa."""
    sons, t = [], F(em)
    for peca in texto.split():
        altura, dura = peca.split(":")
        if altura != "-":
            sons.append(Som(t, F(dura), int(altura), forca))
        t += F(dura)
    return sons


def corrida(alturas: str, em: F, forca: int = 0) -> list[Som]:
    return [Som(em + F(k, 2), F(1, 2), int(n), forca + (0 if k % 2 == 0 else -4)) for k, n in enumerate(alturas.split())]


def balanca(sons: list[Som]) -> list[Som]:
    """Suingue: a segunda colcheia de cada tempo chega um pouco depois."""
    atraso = F(1, 10)
    saida = []
    for s in sons:
        no_meio, fim_no_meio = s.inicio % 1 == F(1, 2), s.fim % 1 == F(1, 2)
        saida.append(replace(s, inicio=s.inicio + atraso * no_meio, duracao=s.duracao + atraso * (fim_no_meio - no_meio)))
    return saida


# cortejo (compassos 1 a 8 do refrão)
C_TROMBONE = "55:4  55:2 54:2  55:4  59:3 57:1  55:2 59:2  59:2 55:2  57:2 55:2  54:2"
C_SAX = "62:4  62:2 62:2  62:4  62:4  59:2 62:2  64:4  61:4  60:2"
C_CLARINETE = "-:1 79:1 83:2  -:4  -:1 79:1 83:1 86:1  83:1 -:3  -:4  -:4  -:1 81:1 85:2  84:2"
# primeiro refrão: o clarinete fala nas notas longas e o trombone escorrega para o acorde seguinte
R1_CLARINETE = ("-:1 79:1/2 83:1/2 86:1/2 83:1/2 79:1/2 76:1/2  74:1 -:3  -:1 86:1/2 85:1/2 86:1/2 88:1/2 86:1/2 83:1/2  79:1 -:3  "
                "83:2 79:2  74:2 79:2  -:1 85:1/2 88:1/2 91:1/2 88:1/2 85:1/2 81:1/2  78:1 81:1/2 84:1/2 81:1 78:1  "
                "-:1 74:1/2 79:1/2 83:1/2 79:1/2 86:1  83:1 86:1 89:2  88:1 84:1/2 79:1/2 76:1/2 79:1/2 84:1/2 88:1/2  87:1 84:1/2 79:1/2 75:1 79:1  "
                "83:2 79:2  85:2 84:2  83:1 -:1/2 86:1/2 83:1/2 79:1/2 76:1/2 74:1/2  79:1 -:3")
R1_TROMBONE = ("55:2 59:1 62:1  59:2 -:1 51:1/4 52:1/4 53:1/4 54:1/4  55:2 59:1 62:1  59:2 55:1 53:1  55:2 50:2  55:2 52:2  57:3 55:1  54:2 57:1 60:1  "
               "59:2 55:2  53:2 55:1 59:1  60:3 55:1  51:3 55:1  50:2 55:2  57:2 54:2  55:1 59:1 62:1 59:1  55:1 -:3")
# com a harmonia cheia há um Mi com sétima no fim do compasso 13: o Sol brigaria com o Sol sustenido
CHEIO_TROMBONE = R1_TROMBONE.replace("50:2 55:2", "50:2 52:2")
# segundo refrão: a banda só marca, e o clarinete não para
R2_CLARINETE = ("79 83 86 83 88 86 83 79  74 76 79 81 83 81 79 76  74 79 83 86 85 86 83 79  77 79 83 86 89 86 83 79  "
                "83 86 88 86 83 79 76 74  79 83 86 88 86 83 80 76  85 88 91 88 85 81 79 76  78 81 84 86 84 81 78 74  "
                "79 83 86 91 88 86 83 79  77 79 83 86 89 88 86 83  84 88 91 88 84 79 76 79  84 87 91 87 84 79 75 79  "
                "83 86 83 79 80 83 86 88  85 81 79 81 84 81 78 81  79 83 86 83 79 76 74 71")
# terceiro refrão: um chama, o naipe responde
RESPOSTA = "-:1 83:1 81:1/2 79:1/2 76:1  79:1 -:3  -:1 83:1 86:1/2 83:1/2 81:1  79:1 -:3"
RESPOSTA_SAX = "-:1 67:1 66:1/2 62:1/2 59:1  62:1 -:3  -:1 67:1 71:1/2 67:1/2 66:1  62:1 -:3"
# último refrão, já escrito em Si bemol
R4_CLARINETE = ("89:3 86:1/2 82:1/2  86:1 82:1 84:1 87:1  89:3 91:1/2 89:1/2  86:1 82:1 79:1 82:1  "
                "86:1/2 89:1/2 86:1/2 82:1/2 86:1/2 82:1/2 79:1/2 77:1/2  82:1/2 86:1/2 89:1/2 91:1/2 89:1/2 86:1/2 83:1/2 79:1/2  88:3 84:1  87:1 84:1 81:1 77:1  "
                "82:1/2 86:1/2 89:1/2 86:1/2 91:1/2 89:1/2 86:1/2 82:1/2  80:1 82:1 86:1 89:1  91:3 87:1  90:3 87:1  "
                "89:2 86:1 83:1  88:2 87:2  86:1/2 89:1/2 86:1/2 82:1/2 79:1/2 82:1/2 86:1  82:1 -:3")
SIMPLES = "G | G | G | G | G | G | A7 | D7 | G | G7 | C | Cm | G | A7 D7 | G | G D7"
CHEIA = "G | G | G | G7 | G | G E7 | A7 | D7 | G | G7/B | C | Cm | G/D E7 | A7 D7 | G | G D7"


def monta() -> Arranjo:
    f = Fonte("097-when-the-saints")
    a = Arranjo(97, "when-the-saints", "When the Saints Go Marching In", "When the Saints Go Marching In", "mundo", tom=(7, False), formula=(4, 4),
                bpm=88, fonte=f, ano="1923", pais=("Estados Unidos", "United States"),
                curiosidade="Em Nova Orleans, é tradição tocá-la nos funerais com banda de jazz. A primeira gravação conhecida é de 1923.",
                curiosidade_en="In New Orleans, it is traditionally played at jazz funerals. The first known recording dates from 1923.")
    chamada = 9 * BARRA
    r = [chamada + BARRA + k * VOLTA for k in range(4)]
    fecho = r[3] + VOLTA
    lento = fecho + 3 * BARRA
    ultimo = lento + 2 * BARRA
    a.fim = ultimo + 2 * BARRA
    a.faixa("MELODY", "trumpet", "Trompete", nivel=2, reverb=0.2)
    clarinete = a.faixa("COUNTER", "clarinet", "Clarinete", nivel=0, pan=0.35, reverb=0.2)
    trombone = a.faixa("COUNTER", "trombone", "Trombone", nivel=0, pan=-0.35, reverb=0.2)
    sax = a.faixa("COUNTER", "saxophone", "Saxofone", nivel=-3, pan=0.15, reverb=0.2)
    banjo = a.faixa("HARMONY", "ukulele", "Banjo", nivel=3, pan=-0.2)
    tuba = a.faixa("BASS", "tuba", "Tuba", nivel=0, reverb=0.12)
    bateria = a.faixa("DRUMS", "kit-acoustic", "Bumbo, caixa, pratos e pandeirola", nivel=-3)

    # a fonte começa com três tempos de anacruse; o compasso 1 dela cai em cada r[k]
    canto = a.melodia(0, 33, 1)
    for k in range(4):
        canto += a.melodia(0, 64, r[k] - 3, transpoe=3 if k == 3 else 0)
    canto += a.melodia(49, 64, fecho - 2, transpoe=3) + a.melodia(49, 64, lento - 2, transpoe=3)
    a.fermata(F(6))

    harmonia = a.acordes(progressao("G | G | G D/F# | G | G/B | G | Em | A7 | D7 | D7", BARRA))
    for k, texto in enumerate((SIMPLES, CHEIA, SIMPLES.removesuffix("G D7") + "G F7")):
        harmonia += a.acordes(progressao(texto, BARRA), r[k])
    final = a.acordes([(t, c.transpoe(3)) for t, c in progressao(CHEIA, BARRA)], r[3])
    final += a.acordes([(t, c.transpoe(3)) for t, c in progressao("G/D E7 | A7 D7 | G D7 | G/D E7 | A7 D7 | G | G", BARRA)], fecho)
    harmonia += final

    # cortejo
    trombone.poe(frase(C_TROMBONE, BARRA), forca=-2)
    sax.poe(frase(C_SAX, BARRA))
    clarinete.poe(frase(C_CLARINETE, BARRA), forca=-6)
    tuba.poe(toca(baixo("hino", harmonia, F(0), chamada, (31, 47)), 0.8), forca=-2)
    # os refrões
    clarinete.poe(balanca(frase(R1_CLARINETE, r[0])))
    clarinete.poe(balanca(corrida(R2_CLARINETE, r[1]) + [Som(r[1] + 15 * BARRA, F(1), 79)]), forca=2)
    clarinete.poe(balanca(frase(RESPOSTA, r[2])) + move(balanca(frase(R1_CLARINETE, F(0)))[21:], r[2]))
    clarinete.poe(balanca(frase(R4_CLARINETE, r[3])))
    trombone.poe(balanca(frase(R1_TROMBONE, r[0])))
    trombone.poe(toca([Som(r[1] + k * BARRA, F(1), n, 0) for k, n in enumerate((55, 59, 55, 53, 55, 55, 55, 54))], 0.5))
    trombone.poe([s for s in balanca(frase(CHEIO_TROMBONE, r[1])) if s.inicio >= r[1] + 8 * BARRA], forca=-4)
    trombone.poe([s for s in balanca(frase(RESPOSTA, r[2]))], transpoe=-24, forca=2)
    trombone.poe([s for s in balanca(frase(R1_TROMBONE, r[2])) if s.inicio >= r[2] + 4 * BARRA])
    trombone.poe(balanca(frase(CHEIO_TROMBONE, r[3])), transpoe=3, forca=2)
    sax.poe(balanca(frase(RESPOSTA_SAX, r[2])), forca=2)
    ultima_volta = [s for s in canto if s.inicio >= r[3] - 3]
    # a anacruse ainda está no Fá com sétima do refrão anterior; e o sax, uma voz só, larga a nota longa quando a frase seguinte entra
    da_anacruse = [x for x in harmonia if x[0] >= r[3] - BARRA]
    sax.poe(uma_voz(segunda_voz([s for s in ultima_volta if s.inicio < ultimo], da_anacruse, SI_BEMOL, 4)))

    # tuba em dois; no fim do terceiro refrão e no último ela anda em quatro
    anda = ("34 38 41 43 46 43 41 38 34 38 41 43 46 44 43 41 34 36 38 41 46 41 43 47 48 43 40 36 41 45 48 45 "
            "46 41 38 34 38 41 44 46 39 43 46 43 39 42 46 42 41 46 43 47 48 43 41 45 46 41 38 36 34").split()
    tuba.poe(toca(baixo("hino", harmonia, r[0], r[1], (31, 47)), 0.5))
    tuba.poe([Som(r[1] + k * BARRA, F(1, 2), n, 4) for k, n in enumerate((43, 47, 43, 41, 43, 43, 45, 38))])
    # no sexto compasso a melodia toca Sol e depois Si: o Mi com sétima só cabe na segunda metade, e um golpe a mais o anuncia
    trombone.poe([Som(r[1] + 5 * BARRA + 2, F(1, 2), 56)])
    tuba.poe([Som(r[1] + 5 * BARRA + 2, F(1, 2), 40, 2)])
    tuba.poe(toca(baixo("hino", harmonia, r[1] + 8 * BARRA, r[3], (31, 47)), 0.5))
    tuba.poe([Som(r[3] + k, F(4, 5), int(n), 0 if k % 2 == 0 else -3) for k, n in enumerate(anda)])
    tuba.poe(toca(baixo("hino", final, fecho, lento, (31, 47)), 0.6))

    dois_e_quatro = [(1, F(1, 3), 0), (3, F(1, 3), 0)]
    quatro = [(k, F(1, 3), 2 if k % 2 else -4) for k in range(4)]
    for de, ate, ritmo, h in ((r[0], r[1], dois_e_quatro, harmonia), (r[1], r[1] + 8 * BARRA, [(0, F(1, 2), 4)], harmonia), (r[1] + 8 * BARRA, r[2], quatro, harmonia),
                              (r[2] + 8 * BARRA, r[3], quatro, harmonia), (r[3], lento, quatro, final)):
        banjo.poe(sem_choques(acordes("hino", h, de, ate, (57, 67), canto, ritmo=ritmo), canto))

    # caixa abafada no cortejo; depois a "segunda linha", a dança de quem vai atrás da banda
    def batida(de: F, ate: F, pecas: list[tuple]) -> None:
        for k in range(int((ate - de) / BARRA)):
            bateria.poe(balanca([Som(de + k * BARRA + q, QUARTO, p, x) for q, p, x in pecas]))
    meia = F(1, 2)
    batida(F(0), chamada - BARRA, [(F(0), BUMBO, -4), (F(2), BUMBO, -10), (F(3), CAIXA, -14), (F(7, 2), CAIXA, -18)])
    bateria.poe([Som(chamada - BARRA, F(1), BUMBO, 0)])
    bateria.poe([Som(chamada - 2 + F(k, 4), QUARTO, CAIXA, -16 + k) for k in range(8)])
    bateria.poe(balanca([Som(chamada + q, QUARTO, p, x) for q, p, x in ((F(0), BUMBO, 8), (F(0), CAIXA, 6), (F(1), CAIXA, 0), (F(3, 2), CAIXA, -4),
                                                                      (F(2), CAIXA, 4), (F(2), BUMBO, 2), (F(3), CAIXA, 2), (F(7, 2), CAIXA, 6))]))
    dois = [(F(0), BUMBO, 0), (F(2), BUMBO, -2)]
    chapa = [(F(0), CONDUCAO, -10), (F(1), CONDUCAO, -6), (F(3, 2), CONDUCAO, -14), (F(2), CONDUCAO, -10), (F(3), CONDUCAO, -6), (F(7, 2), CONDUCAO, -14)]
    contra = [(F(1), CAIXA, -2), (F(3), CAIXA, 0), (F(7, 2), CAIXA, -14)]
    linha = [(F(0), CAIXA, 0), (F(1, 2), CAIXA, -12), (F(1), CAIXA, -4), (F(3, 2), CAIXA, 0), (F(2), CAIXA, -12), (F(5, 2), CAIXA, -4), (F(3), CAIXA, 2), (F(7, 2), CAIXA, -10)]
    pandeirola = [(F(1), PANDEIROLA, 0), (F(3), PANDEIROLA, 0), (F(1, 2), PANDEIROLA, -10), (F(5, 2), PANDEIROLA, -10)]
    batida(r[0], r[1] - BARRA, dois + chapa + contra)
    batida(r[1] - BARRA, r[1], linha)
    batida(r[1], r[1] + 8 * BARRA, [(F(0), BUMBO, 4), (F(0), CAIXA, 0), (F(1), CHIMBAL, -10), (F(3), CHIMBAL, -10)])
    batida(r[1] + 8 * BARRA, r[2], dois + chapa + contra)
    batida(r[2], r[2] + 8 * BARRA, [(F(0), BUMBO, 4), (F(3, 2), BUMBO, -2), (F(3), BUMBO, 2)] + linha + pandeirola + [(F(k), SINO, -8) for k in (0, 2)])
    batida(r[2] + 8 * BARRA, r[3] - BARRA, dois + linha + pandeirola)
    bateria.poe([Som(r[3] - BARRA + F(k, 4), QUARTO, CAIXA if k < 12 else TOM_GRAVE, -12 + k) for k in range(16)])
    batida(r[3], lento, dois + linha + pandeirola + chapa)
    bateria.poe([Som(t, F(2), PRATO, x) for t, x in ((r[0], 0), (r[2], -2), (r[3], 6), (r[3] + 8 * BARRA, 2), (fecho, 0), (ultimo, 6))])

    # fecho largo, um rufo e o golpe seco
    for q in range(8):
        bateria.poe([Som(lento + q, QUARTO, CAIXA if q % 2 else BUMBO, 2)])
    clarinete.poe(balanca(frase("89:2 86:1 83:1  88:2 87:2  86:1/2 82:1/2 79:1/2 82:1/2 86:1 -:1", fecho)))
    clarinete.poe(frase("89:2 86:2  88:2 87:2  86:1/2 87:1/2 89:5", lento))
    trombone.poe(frase("53:2 55:2  58:2 57:2  58:2 57:2  53:2 55:2  58:2 57:2  58:6", fecho))
    tuba.poe(frase("41:2 43:2  36:2 41:2  34:6", lento))
    sax.poe([Som(ultimo, F(6), 62)])
    banjo.poe(acordes("hino", final, lento, ultimo, (57, 69), canto, ritmo=[(0, 2, 2), (2, 2, 2)]))
    banjo.poe([Som(ultimo + F(k, 4), QUARTO, n, 2 if k % 4 == 0 else -4) for k in range(24) for n in (58, 62, 65)])  # trêmulo
    bateria.poe([Som(ultimo + F(k, 4), QUARTO, CAIXA, -16 + k // 2) for k in range(1, 24)])
    golpe = ultimo + 6
    for quem, alturas in ((clarinete, (86,)), (trombone, (58,)), (sax, (65,)), (banjo, (58, 62, 65, 70)), (tuba, (34,)), (bateria, (BUMBO, CAIXA, PRATO))):
        quem.poe([Som(golpe, F(1), n, 8) for n in alturas])

    a.secao(0, "INTRO", "Cortejo")
    a.secao(chamada, "BUILD", "A caixa chama")
    a.secao(r[0], "A", "A banda dispara")
    a.secao(r[1], "A", "O clarinete não para")
    a.secao(r[2], "B", "Chamada e resposta")
    a.secao(r[3], "C", "Todos, em Si bemol")
    a.secao(fecho, "OUTRO", "Mais uma vez, e devagar")
    a.tom(r[3], 10, False)
    a.dinamica((0, 58), (BARRA, 62), (28, 72), (34, 60), (chamada, 84), (r[0], 86), (r[1] - 4, 90), (r[1], 82), (r[2] - 4, 88), (r[2], 86),
               (r[2] + 32, 90), (r[3] - 4, 98), (r[3], 100), (fecho, 104), (lento, 102), (a.fim, 104))
    a.frase(1, 9, 8)
    a.frase(9, 17, 8)
    a.frase(17, 34, 10)
    for t in r:
        for x, y in ((-3, 5), (5, 13), (13, 30), (30, 46), (46, 61)):
            a.frase(t + x, t + y, 6)
    a.desliza(28, 34, 66)
    a.andamento(chamada - 2, 66)
    a.andamento(chamada, 196)
    a.andamento(r[2], 200)
    a.andamento(r[3], 204)
    a.desliza(lento - 3, lento, 128)
    a.desliza(lento, ultimo, 104)
    a.andamento(ultimo, 132)
    a.acorde_final(2.2)
    return a
