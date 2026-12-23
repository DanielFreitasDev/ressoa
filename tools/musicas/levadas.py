"""Acompanhamento a partir de cifra: levadas por gênero, condução de vozes e contracanto.

Uma levada descreve um compasso: quando o baixo, o acorde, o dedilhado e a percussão tocam.
O tempo está em semínimas desde o começo do compasso.
"""

from __future__ import annotations

from dataclasses import dataclass, field, replace
from fractions import Fraction as F
from itertools import product

from arranjo import QUALIDADES, Acorde, Som

S = F(1, 4)  # semicolcheia

# Peças do General MIDI usadas pelos conjuntos kit-brazil, kit-acoustic e kit-orchestra (enum Drum do app)
BUMBO, ARO, CAIXA, CHIMBAL, CHIMBAL_ABERTO, PRATO, PANDEIRO = 36, 37, 38, 42, 46, 49, 54
AGOGO_AGUDO, AGOGO_GRAVE, GANZA, RECO, BLOCO, TRIANGULO_MUDO, TRIANGULO = 67, 68, 70, 73, 76, 80, 81
SURDO_MUDO, SURDO, TAMBORIM = 86, 87, 88


@dataclass(frozen=True)
class Levada:
    compasso: F
    # (quando, duração, grau, força); grau: "1" baixo da cifra, "5" quinta, "8" oitava, "3" terça, "v" passagem para o próximo
    baixo: list[tuple] = field(default_factory=list)
    acorde: list[tuple] = field(default_factory=list)  # (quando, duração, força)
    dedilhado: list[tuple] = field(default_factory=list)  # (quando, duração, nota do acorde contada do grave, força)
    percussao: list[tuple] = field(default_factory=list)  # (quando, peça, força)
    virada: list[tuple] = field(default_factory=list)  # percussão do último compasso de cada frase


def _passos(texto: str, peca: int, forte: int = 6, fraco: int = -8, passo: F = S) -> list[tuple]:
    """"X.x." vira toques: X forte, x fraco, ponto é silêncio."""
    return [(k * passo, peca, forte if c == "X" else fraco) for k, c in enumerate(texto) if c in "Xx"]


LEVADAS = {
    "ciranda": Levada(F(2), baixo=[(0, F(3, 4), "1", 4), (F(1), F(3, 4), "5", 0)],
                      acorde=[(S * 2, S, -2), (S * 3, S, -6), (S * 6, S, -2), (S * 7, S, -6)],
                      dedilhado=[(0, 1, 0, 2), (S * 2, 1, 2, -2), (F(1), 1, 1, 0), (S * 6, 1, 3, -2)],
                      percussao=_passos("X...x.x.", SURDO, 8, -4) + _passos("x.xxx.xx", GANZA, 0, -10) + _passos("..x...X.", CAIXA, 0, -12),
                      virada=_passos("X...x.xx", SURDO, 8, 0) + _passos("x.xxxxxx", CAIXA, 0, -8) + _passos("x.xxx.xx", GANZA, 0, -10)),
    "marcha": Levada(F(2), baixo=[(0, F(1, 2), "1", 4), (F(1), F(1, 2), "5", 0)],
                     acorde=[(F(1, 2), F(1, 4), 0), (F(3, 2), F(1, 4), 0)],
                     dedilhado=[(0, F(1, 2), 0, 0), (F(1, 2), F(1, 2), 2, 0), (1, F(1, 2), 1, 0), (F(3, 2), F(1, 2), 3, 0)],
                     percussao=_passos("X...X...", BUMBO, 6) + _passos("..X...Xx", CAIXA, 0, -10) + _passos("x.x.x.x.", CHIMBAL, 0, -10),
                     virada=_passos("X...X...", BUMBO, 6) + _passos("..x.Xxxx", CAIXA, 4, -6)),
    "valsa": Levada(F(3), baixo=[(0, F(5, 2), "1", 4)], acorde=[(1, F(3, 4), 0), (2, F(3, 4), -4)],
                    dedilhado=[(0, 3, 0, 2), (F(1, 2), F(5, 2), 1, -4), (1, 2, 2, 0), (F(3, 2), F(3, 2), 3, -4), (2, 1, 2, -2), (F(5, 2), F(1, 2), 1, -6)],
                    percussao=[(0, BUMBO, 2), (1, CHIMBAL, -10), (2, CHIMBAL, -12)], virada=[(0, BUMBO, 2), (1, CHIMBAL, -10), (2, CHIMBAL_ABERTO, -12)]),
    "samba": Levada(F(2), baixo=[(0, F(3, 4), "1", 0), (F(3, 4), F(1, 4), "1", -6), (1, F(3, 4), "5", 6), (F(7, 4), F(1, 4), "5", -6)],
                    acorde=[(0, S, 0), (S * 2, S, 2), (S * 3, S, -4), (S * 5, S, 2), (S * 7, S, 0)],
                    dedilhado=[(0, F(1, 2), 0, 0), (S * 1, F(1, 2), 2, 0), (S * 3, F(1, 2), 1, 0), (S * 5, F(1, 2), 3, 0), (S * 6, F(1, 2), 2, 0)],
                    percussao=_passos("x...X...", SURDO, 8, -8) + _passos("XxxXxxXx", PANDEIRO, 0, -12) + _passos("x.xx.x.x", TAMBORIM, 0, -6),
                    virada=_passos("x...X.X.", SURDO, 8, -8) + _passos("XxxXxxXx", PANDEIRO, 0, -12) + _passos("X.X.XxXX", TAMBORIM, 2, -6)),
    "choro": Levada(F(2), baixo=[(0, F(3, 4), "1", 4), (F(1), F(1, 2), "5", 0), (F(3, 2), F(1, 2), "v", 0)],
                    # centro do cavaquinho: o ritmo da mão esquerda de Nazareth em "Apanhei-te, Cavaquinho"
                    acorde=[(0, S, 4), (S * 2, S, -4), (S * 3, S, 0), (S * 4, S, 0), (S * 6, S, -2)],
                    dedilhado=[(0, 1, 0, 0), (S * 2, F(1, 2), 1, -2), (S * 3, F(1, 2), 2, 0), (1, F(1, 2), 3, 0), (S * 6, F(1, 2), 2, -2)],
                    percussao=_passos("XxxxXxxx", PANDEIRO, -2, -14) + _passos("x...X...", SURDO_MUDO, 0, -10),
                    virada=_passos("XxxXxxXx", PANDEIRO, 0, -12) + _passos("x...X.x.", SURDO_MUDO, 0, -8)),
    "maxixe": Levada(F(2), baixo=[(0, F(3, 4), "1", 4), (F(3, 4), F(1, 4), "5", -2), (F(1), F(1, 2), "8", 0), (F(3, 2), F(1, 2), "5", 0)],
                     acorde=[(S, S * 2, 2), (S * 3, S, -2), (S * 4, S, 0), (S * 6, S, 0)],
                     dedilhado=[(S, F(1, 2), 1, 0), (S * 3, F(1, 4), 2, 0), (1, F(1, 2), 3, 0), (S * 6, F(1, 2), 2, 0)],
                     percussao=_passos("X..xX.x.", SURDO_MUDO, 2, -6) + _passos("xXxxxXxx", PANDEIRO, -2, -12) + _passos("X.x.xx.x", RECO, -8, -14),
                     virada=_passos("X..xX.X.", SURDO_MUDO, 2, -6) + _passos("xXxXxXxX", PANDEIRO, 0, -10)),
    "toada": Levada(F(4), baixo=[(0, F(3, 2), "1", 4), (F(3, 2), F(1, 2), "5", -6), (2, F(2), "5", 0)],
                    acorde=[(1, F(1, 2), -2), (F(5, 2), F(1, 2), -4), (3, F(1, 2), 0)],
                    dedilhado=[(0, 4, 0, 2), (F(1, 2), 2, 2, -4), (1, 2, 3, 0), (F(3, 2), 1, 2, -4), (2, 2, 1, 0), (F(5, 2), 1, 3, -2), (3, 1, 2, 0), (F(7, 2), F(1, 2), 1, -6)],
                    percussao=[(0, SURDO_MUDO, -4), (2, SURDO_MUDO, -8)] + _passos("x.x.x.x.", GANZA, -8, -16, F(1, 2)),
                    virada=[(0, SURDO_MUDO, -4), (2, SURDO_MUDO, -8), (3, SURDO_MUDO, -10)] + _passos("x.x.x.xx", GANZA, -8, -16, F(1, 2))),
    "baiao": Levada(F(2), baixo=[(0, F(3, 4), "1", 4), (F(3, 4), F(5, 4), "5", 0)],
                    acorde=[(S * 2, S, 2), (S * 3, S, -4), (S * 6, S, 2), (S * 7, S, -4)],
                    dedilhado=[(0, F(1, 2), 0, 0), (S * 2, F(1, 2), 2, 0), (S * 3, F(1, 2), 1, 0), (1, F(1, 2), 3, 0), (S * 6, F(1, 2), 2, 0)],
                    percussao=_passos("X..X....", BUMBO, 6, 0) + _passos("....X...", CAIXA, -4) + _passos("xxXxxxXx", TRIANGULO_MUDO, 0, -10),
                    virada=_passos("X..X..X.", BUMBO, 6, 0) + _passos("....X.xx", CAIXA, -2, -8) + _passos("xxXxxxXx", TRIANGULO_MUDO, 0, -10)),
    "hino": Levada(F(4), baixo=[(0, F(2), "1", 4), (2, F(2), "5", 0)], acorde=[(0, F(2), 0), (2, F(2), -2)],
                   dedilhado=[(k * F(1, 2), F(4) - k * F(1, 2), i, 0 if k % 2 == 0 else -4) for k, i in enumerate([0, 1, 2, 3, 2, 1, 2, 3])]),
    "balada": Levada(F(4), baixo=[(0, F(5, 2), "1", 4), (F(5, 2), F(1, 2), "1", -6), (3, 1, "5", -2)], acorde=[(0, F(2), 0), (2, F(2), -2)],
                     dedilhado=[(k * F(1, 2), F(4) - k * F(1, 2), i, 0 if k % 2 == 0 else -4) for k, i in enumerate([0, 2, 3, 2, 1, 2, 3, 2])],
                     percussao=[(0, BUMBO, 0), (2, ARO, -4), (F(5, 2), BUMBO, -8)] + _passos("x.x.x.x.", CHIMBAL, -8, -16, F(1, 2)),
                     virada=[(0, BUMBO, 0), (2, ARO, -4), (3, ARO, -10), (F(7, 2), ARO, -8)] + _passos("x.x.x...", CHIMBAL, -8, -16, F(1, 2))),
}


def _acorde_em(harmonia: list[tuple[F, Acorde]], t: F) -> Acorde:
    vale = [a for quando, a in harmonia if quando <= t]
    return vale[-1] if vale else harmonia[0][1]


def _mais_perto(classe: int, alvo: int, baixo: int, alto: int) -> int:
    return min((n for n in range(baixo, alto + 1) if n % 12 == classe % 12), key=lambda n: (abs(n - alvo), n))


def abre_acorde(a: Acorde, baixo: int, alto: int, anterior: list[int] | None = None, vozes: int = 3) -> list[int]:
    """Escolhe a posição do acorde que menos anda desde a anterior: cada voz caminha pouco, como num coro."""
    classes = a.classes
    if len(classes) > vozes:  # terça e sétima dizem o acorde; a quinta é a primeira a sair, depois a raiz (que está no baixo)
        ordem = [classes[1], classes[-1], *[c for c in classes[3:-1]], classes[0], classes[2]]
        classes = ordem[:vozes]
    # dobra a raiz ou a quinta, a que couber duas vezes no espaço; a terça dobrada pesa
    dobras = [c for c in (classes[0], classes[-1], classes[1]) if sum(n % 12 == c for n in range(baixo, alto + 1)) > classes.count(c)]
    while len(classes) < vozes and dobras:
        classes = classes + [dobras.pop(0)]
    centro = (baixo + alto) / 2
    melhor, custo_melhor = None, None
    for notas in product(*[[n for n in range(baixo, alto + 1) if n % 12 == c] for c in classes]):
        notas = sorted(notas)
        if len(set(notas)) < len(notas):
            continue
        # terça ou segunda no grave embola o som
        grave = sum(4 for x, y in zip(notas, notas[1:]) if x < 52 and y - x < 5)
        aperto = 20 * sum(y - x < 2 for x, y in zip(notas, notas[1:])) + 3 * max(0, notas[-1] - notas[0] - 16)
        custo = grave + aperto + abs(sum(notas) / len(notas) - centro) * 0.35
        if anterior:
            custo += sum(min(abs(n - o) for o in anterior) for n in notas) + abs(notas[-1] - anterior[-1]) * 0.6
        if custo_melhor is None or custo < custo_melhor:
            melhor, custo_melhor = notas, custo
    if melhor is None:
        raise ValueError(f"não cabe acorde de {vozes} vozes entre {baixo} e {alto}")
    return melhor


def _teto(melodia: list[Som], de: F, ate: F, alto: int, folga: int = 2) -> int:
    """O acompanhamento fica abaixo da melodia que soa no trecho."""
    soam = [s.altura for s in melodia if s.inicio < ate and s.fim > de]
    return min([alto] + [n - folga for n in soam])


def baixo(genero: str, harmonia: list, de: F, ate: F, faixa: tuple[int, int] = (33, 52), so_tonica: bool = False) -> list[Som]:
    """Linha de baixo da levada entre `de` e `ate` (tempo da música)."""
    lev, saida, atual = LEVADAS[genero], [], sum(faixa) // 2 - 2
    t = F(de)
    while t < ate:
        for quando, dur, grau, forca in lev.baixo:
            inicio = t + quando
            if inicio >= ate:
                continue
            a = _acorde_em(harmonia, inicio)
            classes = a.classes
            troca = any(quando_ == inicio for quando_, _ in harmonia)
            if grau == "1" or so_tonica or troca:
                atual = _mais_perto(a.grave, atual if quando else (atual + sum(faixa) // 2 - 3) // 2, *faixa)
            elif grau == "5":
                quinta = classes[2] if a.grave == a.raiz else a.raiz
                atual = _mais_perto(quinta, atual - 5 if atual - 5 >= faixa[0] else atual + 7, *faixa)
            elif grau == "3":
                atual = _mais_perto(classes[1], atual, *faixa)
            elif grau == "8":
                atual = _mais_perto(a.grave, atual + 12 if atual + 12 <= faixa[1] else atual, *faixa)
            elif grau == "v":  # chega ao próximo baixo por grau conjunto
                seguinte = _mais_perto(_acorde_em(harmonia, t + lev.compasso).grave, atual, *faixa)
                atual = _passagem(atual, seguinte, a, _acorde_em(harmonia, t + lev.compasso), faixa)
            saida.append(Som(inicio, min(F(dur), ate - inicio), atual, forca))
        t += lev.compasso
    return saida


def _passagem(atual: int, seguinte: int, a: Acorde, b: Acorde, faixa: tuple[int, int]) -> int:
    """Nota vizinha da próxima: de preferência de um dos dois acordes; senão, o semitom, que soa como sensível."""
    lado = 1 if atual > seguinte or (atual == seguinte and seguinte + 2 <= faixa[1]) else -1
    opcoes = [seguinte + lado * 2, seguinte + lado, seguinte - lado * 2, seguinte - lado]
    dentro = [n for n in opcoes if faixa[0] <= n <= faixa[1]]
    return next((n for n in dentro if n % 12 in a.classes + b.classes), next(n for n in dentro if abs(n - seguinte) == 1))


def acordes(genero: str, harmonia: list, de: F, ate: F, faixa: tuple[int, int] = (55, 74), melodia: list[Som] | None = None,
            vozes: int = 3, ritmo: list[tuple] | None = None) -> list[Som]:
    """Acordes tocados no ritmo da levada, sempre abaixo da melodia. `ritmo` troca os ataques: (quando, duração, força)."""
    lev, saida, anterior, aberto_para = LEVADAS[genero], [], None, None
    if ritmo:
        lev = Levada(lev.compasso, acorde=ritmo)
    t = F(de)
    while t < ate:
        teto = _teto(melodia or [], t, t + lev.compasso, faixa[1])
        for quando, dur, forca in lev.acorde:
            inicio = t + quando
            if inicio >= ate:
                continue
            a = _acorde_em(harmonia, inicio)
            if (a, teto) != aberto_para:
                anterior = abre_acorde(a, faixa[0], max(teto, faixa[0] + 11), anterior, vozes)
                aberto_para = (a, teto)
            proxima = min([q for q, _ in harmonia if q > inicio], default=ate)
            saida += [Som(inicio, min(F(dur), ate - inicio, proxima - inicio), n, forca) for n in anterior]
        t += lev.compasso
    return saida


def dedilhado(genero: str, harmonia: list, de: F, ate: F, faixa: tuple[int, int] = (52, 76), melodia: list[Som] | None = None,
              padrao: list[tuple] | None = None, compasso: F | None = None) -> list[Som]:
    """Acorde quebrado, nota a nota (violão, harpa, piano). `padrao` troca o desenho da levada."""
    lev = LEVADAS[genero]
    desenho, compasso = padrao or lev.dedilhado, compasso or lev.compasso
    saida, anterior = [], None
    t = F(de)
    while t < ate:
        teto = max(_teto(melodia or [], t, t + compasso, faixa[1]), faixa[0] + 14)
        for quando, dur, i, forca in desenho:
            inicio = t + quando
            if inicio >= ate:
                continue
            a = _acorde_em(harmonia, inicio)
            proxima = min([q for q, _ in harmonia if q > inicio], default=ate)
            posicao = anterior[1] if anterior and anterior[0] == (a, teto) else abre_acorde(a, faixa[0], teto, anterior[1] if anterior else None, 4 if teto - faixa[0] >= 14 else 3)
            anterior = ((a, teto), posicao)
            saida.append(Som(inicio, min(F(dur), proxima - inicio, ate - inicio), posicao[i % len(posicao)], forca))
        t += compasso
    return saida


def sem_choques(sons: list[Som], melodia: list[Som]) -> list[Som]:
    """Tira do acompanhamento o semitom contra a melodia: encurta a nota que já soava, cala a que entraria junto."""
    saida = []
    for s in sons:
        batem = [m.inicio for m in melodia if m.inicio < s.fim and m.fim > s.inicio and (s.altura - m.altura) % 12 in (1, 11)
                 and min(m.fim, s.fim) - max(m.inicio, s.inicio) >= S]
        if not batem:
            saida.append(s)
        elif min(batem) > s.inicio:
            saida.append(Som(s.inicio, min(batem) - s.inicio, s.altura, s.forca))
    return saida


def sem_borrao(sons: list[Som]) -> list[Som]:
    """Na harpa e no piano com pedal: solta a nota que ainda soa quando entra outra a um semitom dela."""
    saida = []
    for s in sons:
        fim = min([o.inicio for o in sons if s.inicio < o.inicio < s.fim and abs(o.altura - s.altura) == 1], default=s.fim)
        saida.append(Som(s.inicio, fim - s.inicio, s.altura, s.forca))
    return saida


def camada(harmonia: list, de: F, ate: F, faixa: tuple[int, int] = (52, 72), vozes: int = 3) -> list[Som]:
    """Acordes longos, ligados: cordas, coro ou camada de fundo. Nota comum entre dois acordes continua presa."""
    trocas = sorted({F(de), *[q for q, _ in harmonia if de < q < ate]})
    saida: list[Som] = []
    anterior = None
    for k, t in enumerate(trocas):
        fim = trocas[k + 1] if k + 1 < len(trocas) else F(ate)
        posicao = abre_acorde(_acorde_em(harmonia, t), *faixa, anterior, vozes)
        for n in posicao:
            presa = next((j for j, s in enumerate(saida) if s.altura == n and s.fim == t and t % 4 != 0), None)
            if presa is None:
                saida.append(Som(t, fim - t, n))
            else:
                saida[presa] = Som(saida[presa].inicio, fim - saida[presa].inicio, n)
        anterior = posicao
    return saida


def percussao(genero: str, de: F, ate: F, frase: int = 4, pecas: set[int] | None = None, forca: int = 0) -> list[Som]:
    """Percussão da levada, com virada no último compasso de cada `frase`. `pecas` escolhe só alguns instrumentos."""
    lev, saida, k = LEVADAS[genero], [], 0
    t = F(de)
    while t < ate:
        toques = lev.virada if frase and k % frase == frase - 1 and lev.virada else lev.percussao
        saida += [Som(t + q, S, p, f + forca) for q, p, f in toques if t + q < ate and (pecas is None or p in pecas)]
        t, k = t + lev.compasso, k + 1
    return saida


def segunda_voz(melodia: list[Som], harmonia: list, escala: list[int], distancia: int = 3) -> list[Som]:
    """Segunda voz em terças ou sextas abaixo da melodia, ajustada para não brigar com o acorde."""
    saida = []
    for s in melodia:
        classes = _acorde_em(harmonia, s.inicio).classes
        da_escala = [n for n in range(s.altura - distancia - 2, s.altura - distancia + 2) if n % 12 in escala]
        do_acorde = [n for n in range(s.altura - distancia - 3, s.altura - distancia + 3) if n % 12 in classes and s.altura - n >= 3]
        alvo = s.altura - distancia
        longa = s.duracao >= F(1, 2) or s.inicio % 1 == 0
        opcoes = do_acorde if longa and do_acorde else da_escala or do_acorde
        saida.append(Som(s.inicio, s.duracao, min(opcoes, key=lambda n: abs(n - alvo)), s.forca))
    return saida


def contracanto(harmonia: list, de: F, ate: F, faixa: tuple[int, int], melodia: list[Som], passo: F = F(2)) -> list[Som]:
    """Linha de notas longas que canta por baixo: terças e sétimas ligadas por graus próximos, sem chocar com a melodia."""
    saida: list[Som] = []
    atual = sum(faixa) // 2
    t = F(de)
    while t < ate:
        a = _acorde_em(harmonia, t)
        soam = [(s.altura, float(min(s.fim, t + passo) - max(s.inicio, t))) for s in melodia if s.inicio < t + passo and s.fim > t]
        def custo(n: int) -> float:
            guia = 0 if n % 12 in (a.classes[1], a.classes[-1] if len(a.classes) > 3 else -1) else 1.5
            choque = sum(d * (6 if (n - m) % 12 in (1, 11) else 2 if n % 12 == m % 12 else 0) for m, d in soam)
            return abs(n - atual) + guia + choque + (3 if n == atual else 0) + abs(n - sum(faixa) / 2) * 0.15
        atual = min((n for n in range(faixa[0], faixa[1] + 1) if n % 12 in a.classes), key=custo)
        if saida and saida[-1].altura == atual and saida[-1].fim == t:
            saida[-1] = Som(saida[-1].inicio, saida[-1].duracao + min(passo, ate - t), atual)
        else:
            saida.append(Som(t, min(passo, ate - t), atual))
        t += passo
    return saida


__all__ = ["LEVADAS", "QUALIDADES", "abre_acorde", "acordes", "baixo", "camada", "contracanto", "dedilhado", "percussao", "segunda_voz", "sem_choques"]


def segue_acorde(sons: list[Som], harmonia: list, firmes: tuple = ()) -> list[Som]:
    """O baixo que ainda soa quando o acorde troca vai para a fundamental do novo, se a nota não for dele.

    Em `firmes` vão as trocas em que ele muda mesmo que a nota caiba no acorde, para a cadência ficar clara.
    """
    saida = []
    for s in sons:
        for t, acorde in harmonia:
            if s.inicio < t < s.fim and (t in firmes or s.altura % 12 not in (acorde.grave, *acorde.classes)):
                perto = min((n for n in range(s.altura - 6, s.altura + 6) if n % 12 == acorde.grave), key=lambda n: abs(n - s.altura))
                saida.append(replace(s, duracao=t - s.inicio))
                s = Som(t, s.fim - t, perto)
        saida.append(s)
    return saida
