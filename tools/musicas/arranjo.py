"""Oficina de arranjos: transforma uma partitura conferida em uma música do app (JSON de `Song`).

O arranjo pensa em semínimas (Fraction) e só vira tique (480 por semínima) ao salvar.
As notas da obra vêm sempre de `Fonte`; a melodia entra por `Arranjo.melodia`, que anota de que compassos
ela saiu para o validador reler a partitura e conferir nota por nota. Veja GUIA.md.
"""

from __future__ import annotations

import json
import math
import pathlib
import re
import zlib
from bisect import bisect_right
from dataclasses import dataclass, field, replace
from fractions import Fraction as F

from lista import licenca
from partitura import FONTES, Nota, carrega, linha, notas, partes

PPQ = 480
RAIZ = pathlib.Path(__file__).resolve().parents[2]
SAIDA = RAIZ / "songs/src/main/assets/songs"
CONFERENCIAS = pathlib.Path(__file__).resolve().parent / "conferencias"
MISTURA = pathlib.Path(__file__).resolve().parent / "mistura.json"
# Por música e faixa: o volume escrito no script e quanto a mistura soma a ele, em dB.
MISTURAS: dict[str, dict[str, list[float]]] = json.loads(MISTURA.read_text(encoding="utf-8")) if MISTURA.exists() else {}

# ---------------------------------------------------------------- acordes

QUALIDADES = {
    "MAJOR": (0, 4, 7), "MINOR": (0, 3, 7), "DIMINISHED": (0, 3, 6), "AUGMENTED": (0, 4, 8), "SUS2": (0, 2, 7),
    "SUS4": (0, 5, 7), "POWER": (0, 7), "MAJOR6": (0, 4, 7, 9), "MINOR6": (0, 3, 7, 9), "DOMINANT7": (0, 4, 7, 10),
    "MAJOR7": (0, 4, 7, 11), "MINOR7": (0, 3, 7, 10), "HALF_DIMINISHED": (0, 3, 6, 10), "DIMINISHED7": (0, 3, 6, 9),
    "DOMINANT9": (0, 4, 7, 10, 14), "MAJOR9": (0, 4, 7, 11, 14), "MINOR9": (0, 3, 7, 10, 14),
    "MINOR_MAJOR7": (0, 3, 7, 11), "DOMINANT7_SUS4": (0, 5, 7, 10), "DOMINANT7_FLAT9": (0, 4, 7, 10, 13),
}
SUFIXOS = {
    "": "MAJOR", "M": "MAJOR", "m": "MINOR", "min": "MINOR", "dim": "DIMINISHED7", "°": "DIMINISHED7", "º": "DIMINISHED7",
    "dim7": "DIMINISHED7", "o": "DIMINISHED7", "+": "AUGMENTED", "aug": "AUGMENTED", "5": "POWER", "sus2": "SUS2", "sus4": "SUS4",
    "sus": "SUS4", "6": "MAJOR6", "m6": "MINOR6", "7": "DOMINANT7", "7M": "MAJOR7", "maj7": "MAJOR7", "M7": "MAJOR7",
    "m7": "MINOR7", "m7b5": "HALF_DIMINISHED", "m7(b5)": "HALF_DIMINISHED", "9": "DOMINANT9", "7(9)": "DOMINANT9",
    "m9": "MINOR9", "m7(9)": "MINOR9", "maj9": "MAJOR9", "7M(9)": "MAJOR9", "m(7M)": "MINOR_MAJOR7", "7sus4": "DOMINANT7_SUS4",
    "7(4)": "DOMINANT7_SUS4", "7(b9)": "DOMINANT7_FLAT9", "7b9": "DOMINANT7_FLAT9", "tr": "DIMINISHED",
}
CLASSES = {"C": 0, "D": 2, "E": 4, "F": 5, "G": 7, "A": 9, "B": 11}


@dataclass(frozen=True)
class Acorde:
    raiz: int
    qualidade: str = "MAJOR"
    baixo: int | None = None  # classe da nota mais grave, quando não é a raiz

    @property
    def classes(self) -> list[int]:
        return [(self.raiz + i) % 12 for i in QUALIDADES[self.qualidade]]

    @property
    def grave(self) -> int:
        return self.raiz if self.baixo is None else self.baixo

    def transpoe(self, n: int) -> Acorde:
        return Acorde((self.raiz + n) % 12, self.qualidade, None if self.baixo is None else (self.baixo + n) % 12)

    def json(self) -> dict:
        d = {"root": self.raiz, "quality": self.qualidade}
        return d if self.baixo is None or self.baixo == self.raiz else {**d, "bass": self.baixo}


def cifra(texto: str) -> Acorde:
    """"F#m7(b5)", "Bbm/Db", "C7" viram Acorde. Cifra desconhecida é erro."""
    m = re.fullmatch(r"([A-G])([#b♭♯]?)(.*?)(?:/([A-G])([#b♭♯]?))?", texto.strip().replace(" ", ""))
    if not m or m[3] not in SUFIXOS:
        raise ValueError(f"cifra não reconhecida: {texto!r}")
    altera = {"": 0, "#": 1, "♯": 1, "b": -1, "♭": -1}
    baixo = (CLASSES[m[4]] + altera[m[5]]) % 12 if m[4] else None
    return Acorde((CLASSES[m[1]] + altera[m[2]]) % 12, SUFIXOS[m[3]], baixo)


def progressao(texto: str, compasso: F, em: F = F(0)) -> list[tuple[F, Acorde]]:
    """"G | Am D7 | G" com barras de compasso; vários acordes dividem o compasso em partes iguais."""
    saida = []
    for k, c in enumerate(texto.strip().strip("|").split("|")):
        nomes = c.split()
        for j, nome in enumerate(nomes):
            if nome != "%":
                saida.append((em + k * compasso + j * compasso / len(nomes), cifra(nome)))
    return saida


def acordes_das_notas(sons: list[Som], de: F, ate: F, passo: F) -> list[tuple[F, Acorde]]:
    """Harmonia que soa em cada passo, lida das notas escritas. Junta os passos em que o acorde não muda."""
    saida: list[tuple[F, Acorde]] = []
    t = de
    while t < ate:
        peso = [0.0] * 12
        grave = None
        for s in sons:
            junto = min(s.fim, t + passo) - max(s.inicio, t)
            if junto > 0:
                peso[s.altura % 12] += float(junto)
                if grave is None or s.altura < grave:
                    grave = s.altura
        if grave is not None:
            total = sum(peso)
            melhor = None
            for q in ("MAJOR", "MINOR", "DOMINANT7", "MINOR7", "DIMINISHED", "HALF_DIMINISHED", "DIMINISHED7", "MAJOR7"):
                for raiz in range(12):
                    classes = [(raiz + i) % 12 for i in QUALIDADES[q]]
                    dentro = sum(peso[c] for c in classes) / total
                    faltam = sum(peso[c] == 0 for c in classes)
                    nota = dentro - 0.22 * faltam - 0.04 * (len(classes) - 3) + 0.12 * (grave % 12 == raiz)
                    if melhor is None or nota > melhor[0]:
                        melhor = (nota, Acorde(raiz, q, None if grave % 12 == raiz or grave % 12 not in classes else grave % 12))
            if melhor[0] > 0.45 and (not saida or saida[-1][1] != melhor[1]):
                saida.append((t, melhor[1]))
        t += passo
    return saida


# ---------------------------------------------------------------- notas

@dataclass(frozen=True)
class Som:
    """Uma nota do arranjo. `forca` é a diferença em relação ao nível da faixa naquele momento."""
    inicio: F
    duracao: F
    altura: int
    forca: int = 0

    @property
    def fim(self) -> F:
        return self.inicio + self.duracao


def move(sons: list[Som], em: F = F(0), transpoe: int = 0, forca: int = 0) -> list[Som]:
    return [replace(s, inicio=s.inicio + em, altura=s.altura + transpoe, forca=s.forca + forca) for s in sons]


def corta(sons: list[Som], de: F, ate: F) -> list[Som]:
    """As notas que começam em [de, ate), sem passar do fim."""
    return [replace(s, duracao=min(s.duracao, ate - s.inicio)) for s in sons if de <= s.inicio < ate]


def toca(sons: list[Som], fator: float = 0.5, minimo: F = F(1, 12)) -> list[Som]:
    """Muda a articulação: 0,5 é staccato, 1 é ligado."""
    return [replace(s, duracao=max(F(fator).limit_denominator(24) * s.duracao, min(minimo, s.duracao))) for s in sons]


def pedal(sons: list[Som], trocas: list[F]) -> list[Som]:
    """Pedal do piano: a nota soa até a próxima troca, ou até a mesma tecla ser tocada de novo."""
    trocas = sorted(trocas)
    saida = []
    for s in sons:
        k = bisect_right(trocas, s.inicio)
        fim = max(s.fim, trocas[k]) if k < len(trocas) else s.fim
        repetida = min((o.inicio for o in sons if o.altura == s.altura and o.inicio > s.inicio), default=fim)
        saida.append(replace(s, duracao=min(fim, max(repetida, s.inicio + F(1, 24))) - s.inicio))
    return saida


def superior(sons: list[Som]) -> list[Som]:
    return _linha(sons, "superior")


def inferior(sons: list[Som]) -> list[Som]:
    return _linha(sons, "inferior")


def _linha(sons: list[Som], qual: str) -> list[Som]:
    return [Som(n.inicio, n.duracao, n.altura) for n in linha([Nota(s.inicio, s.duracao, s.altura, 0) for s in sons], qual)]


def uma_voz(sons: list[Som]) -> list[Som]:
    """Uma nota por vez, para copiar a melodia já enfeitada: a nota acaba onde a próxima começa."""
    sons = sorted(sons, key=lambda s: s.inicio)
    return [replace(s, duracao=min(s.duracao, p.inicio - s.inicio)) for s, p in zip(sons, sons[1:])] + sons[-1:]


def menos(sons: list[Som], tirar: list[Som]) -> list[Som]:
    fora = {(s.inicio, s.altura) for s in tirar}
    return [s for s in sons if (s.inicio, s.altura) not in fora]


def separa_blocos(sons: list[Som]) -> tuple[list[Som], list[Som]]:
    """Divide em acordes (duas ou mais notas no mesmo ataque) e notas soltas."""
    vezes: dict[F, int] = {}
    for s in sons:
        vezes[s.inicio] = vezes.get(s.inicio, 0) + 1
    return [s for s in sons if vezes[s.inicio] > 1], [s for s in sons if vezes[s.inicio] == 1]


def ataques(sons: list[Som], qual: str = "grave") -> list[Som]:
    """A nota mais grave (ou mais aguda) de cada ataque."""
    por_tempo: dict[F, list[Som]] = {}
    for s in sons:
        por_tempo.setdefault(s.inicio, []).append(s)
    return [(min if qual == "grave" else max)(v, key=lambda s: s.altura) for _, v in sorted(por_tempo.items())]


def monta_trechos(fonte: Fonte, trechos: list[tuple], partes_: int | list[int] = 0, voz: str | None = None) -> list[Som]:
    """Desdobra repetições: cada trecho é (de, ate, em), os dois primeiros no tempo da fonte e o último no da música."""
    return [s for de, ate, em in trechos for s in move(fonte.le(F(de), F(ate), partes_, voz), F(em))]


def separa_baixo(sons: list[Som], compasso: F, teto: int = 57) -> tuple[list[Som], list[Som]]:
    """Divide a mão esquerda em baixo (a nota mais grave de cada compasso, até `teto`) e o resto."""
    graves: dict[int, int] = {}
    for s in sons:
        k = int(s.inicio // compasso)
        graves[k] = min(graves.get(k, 127), s.altura)
    baixo = [s for s in sons if s.altura == graves[int(s.inicio // compasso)] and s.altura <= teto]
    return baixo, menos(sons, baixo)


class Fonte:
    """Uma partitura conferida. O tempo é absoluto, em semínimas desde o começo do arquivo."""

    def __init__(self, pasta: str, arquivo: str | None = None):
        self.pasta = pasta
        self.ficha = json.loads((FONTES / "musicas" / pasta / "fonte.json").read_text(encoding="utf-8"))
        self.arquivo = arquivo or self.ficha["a"]["arquivo"]
        self.placar = carrega(FONTES / "musicas" / pasta / self.arquivo)
        self._partes = partes(self.placar)
        self._lidas: dict = {}
        medidas = self._partes[0].getElementsByClass("Measure")
        self._comeco = {m.number: F(m.getOffsetBySite(self._partes[0])).limit_denominator(5040) for m in medidas}
        self.fim = F(self._partes[0].duration.quarterLength).limit_denominator(5040)

    def compasso(self, n: int) -> F:
        """Quando começa o compasso n (o seguinte ao último é o fim)."""
        return self._comeco[n] if n in self._comeco else self.fim

    def le(self, de: F, ate: F, partes_: int | list[int] = 0, voz: str | None = None) -> list[Som]:
        """As notas que começam em [de, ate), com o tempo contado a partir de `de`."""
        saida = []
        for p in [partes_] if isinstance(partes_, int) else partes_:
            chave = (p, voz)
            if chave not in self._lidas:
                self._lidas[chave] = notas(self.placar, p, None, voz, absoluto=True)
            saida += [Som(n.inicio - de, n.duracao, n.altura) for n in self._lidas[chave] if de <= n.inicio < ate]
        return sorted(saida, key=lambda s: (s.inicio, s.altura))

    def cifras_dos_trechos(self, trechos: list[tuple], parte: int = 0) -> list[tuple[F, Acorde]]:
        """Os acordes de vários trechos (de, ate, em), já no tempo da música."""
        return [(F(em) + t, c) for de, ate, em in trechos for t, c in self.cifras(F(de), F(ate), parte)]

    def cifras(self, de: F, ate: F, parte: int = 0) -> list[tuple[F, Acorde]]:
        """Os acordes escritos sobre a pauta (só ABC), a partir de `de`; traz o que já valia antes do trecho."""
        todas = [(F(t), cifra(c)) for t, c in self._partes[parte].editorial.cifras]
        antes = [c for t, c in todas if t < de]
        dentro = [(t - de, c) for t, c in todas if de <= t < ate]
        return ([(F(0), antes[-1])] if antes and (not dentro or dentro[0][0] > 0) else []) + dentro


# ---------------------------------------------------------------- o arranjo

# Quanto cada papel fica abaixo da melodia, em força MIDI.
NIVEIS = {"MELODY": 0, "COUNTER": -13, "HARMONY": -20, "PAD": -24, "ARPEGGIO": -20, "BASS": -10, "SUB": -10, "DRUMS": -14, "EFFECTS": -18}


@dataclass
class Faixa:
    papel: str
    timbre: str
    nome: str
    nivel: int
    acento: float = 1.0
    som: dict = field(default_factory=dict)
    sons: list[Som] = field(default_factory=list)
    automacao: list[dict] = field(default_factory=list)

    def poe(self, sons: list[Som], em: F = F(0), transpoe: int = 0, forca: int = 0) -> None:
        self.sons += move(sons, em, transpoe, forca)

    def automatiza(self, alvo: str, pontos: list[tuple[F, float]]) -> None:
        """Curva de um controle ("vol", "lp", "rev"...), com pontos (semínima, valor)."""
        self.automacao.append({"target": alvo, "points": [{"t": _tique(t), "v": round(v, 3)} for t, v in pontos]})


def _tique(t: F) -> int:
    return round(F(t) * PPQ)


class Arranjo:
    def __init__(self, numero: int, id: str, titulo: str, titulo_en: str, categoria: str, tom: tuple[int, bool],
                 formula: tuple[int, int], bpm: float, curiosidade: str, curiosidade_en: str, fonte: Fonte,
                 compositor: str | tuple[str, str] = ("Tradicional", "Traditional"), ano: str | tuple[str, str] = "",
                 pais: tuple[str, str] | None = None):
        """`compositor` é só quem fez a música; `ano`, o da obra ou do registro mais antigo, vazio se ninguém sabe; `pais`, só sem autor.

        O que muda de uma língua para a outra vem como par (português, inglês). A fonte de cada curiosidade está em `curiosidades.json`.
        """
        self.numero, self.id, self.titulo, self.titulo_en, self.categoria = numero, id, titulo, titulo_en, categoria
        self.compositor = (compositor, compositor) if isinstance(compositor, str) else compositor
        self.ano = (ano, ano) if isinstance(ano, str) else ano
        self.pais, self.fonte = pais, fonte
        self.curiosidade, self.curiosidade_en = curiosidade, curiosidade_en
        self.tons = [(F(0), tom)]
        self.formulas = [(F(0), formula)]
        self.faixas: list[Faixa] = []
        self.secoes: list[tuple[F, str, str]] = []
        self.harmonia: list[tuple[F, Acorde]] = []
        self.fim = F(0)
        self._bpm: list[tuple[F, float]] = [(F(0), bpm)]
        self._respiros: list[tuple[F, float, F]] = []
        self._nivel: list[tuple[F, float]] = []
        self._frases: list[tuple[F, F, float]] = []
        self.trechos: list[dict] = []
        self.excecoes: list[dict] = []
        self.enfeites: list[dict] = []
        self.ajustes: dict = {}
        self.mestre: dict = {}

    # estrutura
    def secao(self, t: F, tipo: str, rotulo: str = "") -> None:
        self.secoes.append((F(t), tipo, rotulo))

    def formula(self, t: F, tempos: int, figura: int) -> None:
        self.formulas = [x for x in self.formulas if x[0] != t] + [(F(t), (tempos, figura))]

    def tom(self, t: F, tonica: int, menor: bool) -> None:
        self.tons.append((F(t), (tonica, menor)))

    def acordes(self, lista: list[tuple[F, Acorde]], em: F = F(0)) -> list[tuple[F, Acorde]]:
        """Registra a harmonia (a partir de `em`) e a devolve no tempo da música, para usar nas levadas."""
        no_lugar = [(em + t, a) for t, a in lista]
        self.harmonia += no_lugar
        return no_lugar

    # andamento
    def andamento(self, t: F, bpm: float) -> None:
        """Muda de uma vez."""
        self._bpm += [(F(t), self._base(F(t))), (F(t), bpm)]

    def desliza(self, de: F, ate: F, bpm: float) -> None:
        """Acelera ou retarda em linha reta até `bpm`."""
        self._bpm += [(F(de), self._base(F(de))), (F(ate), bpm)]

    def respira(self, t: F, fator: float = 0.88, antes: F = F(1)) -> None:
        """Segura um pouco o tempo antes de `t` (fim de frase) e volta ao andamento."""
        self._respiros.append((F(t), fator, F(antes)))

    def _base(self, t: F) -> float:
        return _interpola(self._bpm, t)

    # expressão
    def dinamica(self, *pontos: tuple[F, float]) -> None:
        """Nível geral, em força MIDI da melodia, em linha reta entre os pontos (p = 50, mf = 72, f = 92)."""
        self._nivel += [(F(t), v) for t, v in pontos]

    def frase(self, de: F, ate: F, arco: float = 7) -> None:
        """A frase cresce até dois terços e descansa no fim; o último som dela é encurtado, como quem respira."""
        self._frases.append((F(de), F(ate), arco))

    # faixas
    def faixa(self, papel: str, timbre: str, nome: str, nivel: int = 0, acento: float = 1.0, **som) -> Faixa:
        """`nivel` soma ao do papel (NIVEIS). Em `som` vão os campos de TrackSound: gainDb, pan, reverb..."""
        f = Faixa(papel, timbre, nome, NIVEIS[papel] + nivel, acento, som)
        self.faixas.append(f)
        return f

    def melodia(self, de: F, ate: F, em: F, partes_: int | list[int] = 0, transpoe: int = 0, voz: str | None = None,
                qual: str = "superior", forca: int = 0, fonte: Fonte | None = None) -> list[Som]:
        """Põe na faixa MELODY a linha escrita em [de, ate) da partitura e anota a origem para o validador."""
        fonte = fonte or self.fonte
        sons = _linha(fonte.le(F(de), F(ate), partes_, voz), qual)
        # uma nota por vez, também para quem copiar daqui as dobras
        sons = uma_voz(sons)
        faixa = next(f for f in self.faixas if f.papel == "MELODY")
        faixa.poe(sons, em, transpoe, forca)
        self.trechos.append({"arquivo": fonte.arquivo, "partes": [partes_] if isinstance(partes_, int) else partes_,
                             "voz": voz, "linha": qual, "de": str(F(de)), "ate": str(F(ate)), "em": _tique(em), "transpoe": transpoe})
        return move(sons, em, transpoe)

    def fermata(self, duracao: F) -> None:
        """Segura a última nota da melodia; é a única que pode durar mais do que está escrito."""
        faixa = next(f for f in self.faixas if f.papel == "MELODY")
        k = max(range(len(faixa.sons)), key=lambda i: faixa.sons[i].inicio)
        faixa.sons[k] = replace(faixa.sons[k], duracao=F(duracao))

    def acorde_final(self, segundos: float = 2.4, de: F | None = None) -> None:
        """Faz o último acorde soar `segundos` em todas as faixas, contados de `de` (sem ele, do último ataque do baixo).

        Prende o que é curto, corta o que se arrasta e fecha a música na barra seguinte. Chame no fim de `monta()`: a conta usa
        o andamento já pronto. A percussão não muda, só perde o que viria depois.
        """
        de = max(s.inicio for f in self.faixas if f.papel == "BASS" for s in f.sons if s.inicio < self.fim) if de is None else F(de)
        ultimo = max(min(s.fim, self.fim) for f in self.faixas if f.papel != "DRUMS" for s in f.sons if s.inicio < self.fim)
        passo, ate, soma = F(1, 8), de, 0.0
        while soma < segundos:
            soma += float(passo) * 60 / self._base(ate)
            ate += passo
        for f in self.faixas:
            f.sons = [s for s in f.sons if s.inicio < min(ate, self.fim)]
            if f.papel == "DRUMS":
                continue
            ataque = max(s.inicio for s in f.sons)
            f.sons = [replace(s, duracao=ate - s.inicio) if s.fim > ate or s.fim >= ultimo or (s.inicio == ataque and s.fim > de) else s
                      for s in f.sons]
        inicio, (tempos, figura) = max(self.formulas, key=lambda x: x[0])
        compasso = F(4 * tempos, figura)
        self.fim = inicio + math.ceil((ate - inicio) / compasso) * compasso

    def corrige(self, t: F, altura: int, motivo: str, inicio: F | None = None, duracao: F | None = None) -> None:
        """Conserta uma nota errada da fonte (altura ou lugar) e declara a exceção ao validador."""
        faixa, k = self._escrita_em(F(t))
        velha = faixa.sons[k]
        nova = replace(velha, altura=altura, inicio=velha.inicio if inicio is None else F(inicio), duracao=F(duracao or velha.duracao))
        faixa.sons[k] = nova
        de, ate = sorted((velha.inicio, nova.inicio))
        self.excecao("melodia", motivo, de=_tique(de), ate=_tique(ate) + 1)

    # enfeites: as notinhas que a partitura pede por sinal. A nota principal fica onde está escrita; as outras são anotadas à parte.
    def apojatura(self, t: F, alturas: list[int], figura: F = F(1, 8)) -> None:
        """Notas rápidas logo antes da nota escrita em `t`. Quem cede o tempo é a nota anterior."""
        faixa, _ = self._escrita_em(F(t))
        for k, altura in enumerate(alturas):
            self._enfeita(faixa, Som(F(t) - figura * (len(alturas) - k), figura, altura, -8), F(t))

    def trinado(self, t: F, intervalo: int = 2, figura: F = F(1, 8), ate: F | None = None) -> None:
        """A nota escrita em `t` alterna com a vizinha (`intervalo` em semitons) até o fim dela ou até `ate`, e termina nela mesma."""
        faixa, k = self._escrita_em(F(t))
        nota = faixa.sons[k]
        vezes = int((nota.duracao if ate is None else F(ate) - nota.inicio) / figura)
        vezes -= 1 - vezes % 2
        if vezes < 3:
            raise ValueError(f"{self.id}: a nota da semínima {float(t)} é curta demais para um trinado de figura {figura}")
        faixa.sons[k] = replace(nota, duracao=figura)
        for i in range(1, vezes):
            inicio = nota.inicio + figura * i
            dura = nota.fim - inicio if i == vezes - 1 else figura
            self._enfeita(faixa, Som(inicio, dura, nota.altura + (intervalo if i % 2 else 0), nota.forca - 4), F(t))

    def mordente(self, t: F, intervalo: int = 2, figura: F = F(1, 8)) -> None:
        """Um trinado de uma volta só: a nota, a vizinha e a nota de novo."""
        self.trinado(t, intervalo, figura, ate=F(t) + figura * 3)

    def _enfeita(self, faixa: Faixa, som: Som, dona: F) -> None:
        faixa.sons.append(som)
        self.enfeites.append({"em": _tique(som.inicio), "de": _tique(dona)})

    def _escrita_em(self, t: F) -> tuple[Faixa, int]:
        faixa = next(f for f in self.faixas if f.papel == "MELODY")
        k = next((i for i, s in enumerate(faixa.sons) if s.inicio == t), None)
        if k is None:
            raise ValueError(f"{self.id}: não há nota da melodia na semínima {float(t)}")
        return faixa, k

    def excecao(self, tipo: str, motivo: str, **dados) -> None:
        """Declara ao validador uma diferença de propósito (veja GUIA.md). Sem declaração, é erro."""
        self.excecoes.append({"tipo": tipo, "motivo": motivo, **dados})

    # saída
    def _forca(self, f: Faixa, s: Som, media: float) -> int:
        v = (_interpola(self._nivel, s.inicio) if self._nivel else 72) + f.nivel + s.forca
        v += f.acento * self._peso_metrico(s.inicio)
        for de, ate, arco in self._frases:
            if de <= s.inicio < ate:
                x = float((s.inicio - de) / (ate - de))
                v += (1 if f.papel == "MELODY" else 0.5) * arco * (math.sin(math.pi * min(x / 1.3, 1) ** 0.9) - 0.5)
        if f.papel in ("MELODY", "COUNTER"):
            v += max(-6, min(6, (s.altura - media) * 0.45))
        v += zlib.crc32(f"{f.nome}{s.inicio}{s.altura}".encode()) % 5 - 2  # variação de mão humana, sempre a mesma
        return max(14, min(122, round(v)))

    def _peso_metrico(self, t: F) -> float:
        inicio, (tempos, figura) = max((x for x in self.formulas if x[0] <= t), key=lambda x: x[0])
        batida = F(4, figura)
        pos = (t - inicio) % (batida * tempos)
        if pos == 0:
            return 5
        pulso = batida * 3 if figura == 8 and tempos % 3 == 0 and tempos > 3 else batida
        if pos % pulso == 0:
            return 2 if (pos / pulso) % 2 == 0 else 0
        return -2 if pos % (pulso / 2) == 0 else -4

    def _tempos(self) -> list[dict]:
        marcas, ultimo = [], None
        for k in range(int(self.fim * 2)):
            t = F(k, 2)
            bpm = self._base(t)
            for quando, fator, antes in self._respiros:
                if quando - antes <= t < quando:
                    bpm *= 1 - (1 - fator) * float((t - (quando - antes)) + F(1, 2)) / float(antes)
            bpm = round(bpm, 1)
            if ultimo is None or abs(bpm - ultimo) >= 0.5:  # diferença menor ninguém ouve
                marcas.append({"tick": _tique(t), "bpm": bpm})
                ultimo = bpm
        return marcas

    def _acaba_frases(self, sons: list[Som]) -> list[Som]:
        fins = {ate for _, ate, _ in self._frases}
        return [replace(s, duracao=s.duracao - min(F(1, 4), s.duracao / 5)) if s.fim in fins and s.duracao >= F(1, 2) else s for s in sons]

    def _notas(self, f: Faixa) -> list[int]:
        sons = sorted((s for s in f.sons if s.inicio < self.fim), key=lambda s: (s.inicio, s.altura))
        if f.papel in ("MELODY", "COUNTER"):
            sons = self._acaba_frases(sons)
        media = sum(s.altura for s in sons) / len(sons)
        saida, proxima = [], {}
        for k in range(len(sons) - 1, -1, -1):
            s = sons[k]
            limite = proxima.get("*" if f.papel == "MELODY" else s.altura, self.fim)  # a melodia nunca se sobrepõe
            if limite <= s.inicio:
                if f.papel == "MELODY":
                    raise ValueError(f"{self.id}: duas notas juntas na melodia, na semínima {float(s.inicio)}")
                continue  # duas vozes na mesma tecla são uma nota só
            fim = min(s.fim, limite, self.fim)
            saida.append((_tique(s.inicio), max(1, _tique(fim) - _tique(s.inicio)), s.altura, self._forca(f, s, media)))
            proxima["*"] = proxima[s.altura] = s.inicio
        return [x for n in reversed(saida) for x in n]

    def song(self) -> dict:
        if not self.fim:
            raise ValueError(f"{self.id}: diga onde a música termina (arranjo.fim)")
        faixas = []
        for f in self.faixas:
            if not f.sons:
                raise ValueError(f"{self.id}: a faixa {f.nome} está vazia")
            som, automacao = self._mistura(f)
            faixas.append({"role": f.papel, "timbre": f.timbre, "notes": self._notas(f), "name": f.nome}
                          | ({"sound": som} if som else {}) | ({"automation": automacao} if automacao else {}))
        harmonia = []
        for t, a in sorted(self.harmonia, key=lambda x: x[0]):
            if t < self.fim and (not harmonia or harmonia[-1][1] != a):
                harmonia = [x for x in harmonia if x[0] != t] + [(t, a)]
        d = {
            "id": self.id, "title": self.titulo, "tracks": faixas, "lengthTicks": _tique(self.fim), "tempos": self._tempos(),
            "meters": [{"tick": _tique(t), "beats": b, "unit": u} for t, (b, u) in sorted(self.formulas)],
            "keys": [{"tick": _tique(t), "key": {"tonic": k, "minor": m}} for t, (k, m) in sorted(self.tons)],
            "sections": [{"tick": _tique(t), "kind": k} | ({"label": r} if r else {}) for t, k, r in sorted(self.secoes)],
            "chords": [{"tick": _tique(t), "chord": a.json()} for t, a in harmonia],
            "composer": self.compositor[0], "year": self.ano[0],
        }
        return d | ({"master": self.mestre} if self.mestre else {})

    def _mistura(self, f: Faixa) -> tuple[dict, list[dict]]:
        """Soma ao volume do script a mudança que `tools/estudio.sh misturar` achou para a faixa."""
        antes = f.som.get("gainDb", 0.0)
        _, mudanca = MISTURAS.get(self.id, {}).get(f.nome, (antes, 0.0))
        if not mudanca:
            return f.som, f.automacao
        curvas = [c | {"points": [p | {"v": round(p["v"] + mudanca, 1)} for p in c["points"]]} if c["target"] == "vol" else c for c in f.automacao]
        return f.som | {"gainDb": round(antes + mudanca, 1)}, curvas

    def anota_volumes(self) -> None:
        """Guarda o volume escrito no script, de onde a próxima mistura parte: assim ela dá sempre o mesmo resultado."""
        antigas = MISTURAS.get(self.id, {})
        MISTURAS[self.id] = {f.nome: [float(f.som.get("gainDb", 0.0)), antigas.get(f.nome, (0, 0.0))[1]] for f in self.faixas}

    def salva(self) -> pathlib.Path:
        self.anota_volumes()
        SAIDA.mkdir(parents=True, exist_ok=True)
        CONFERENCIAS.mkdir(exist_ok=True)
        destino = SAIDA / f"{self.id}.json"
        destino.write_text(json.dumps(self.song(), ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")
        prova = {"fonte": self.fonte.pasta, "trechos": self.trechos, "excecoes": self.excecoes}
        prova |= {"enfeites": self.enfeites} if self.enfeites else {}
        (CONFERENCIAS / f"{self.id}.json").write_text(json.dumps(prova, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
        return destino

    def ficha(self) -> dict:
        """A linha da música no catálogo; `seconds` e `key` são preenchidos por gera.py a partir do JSON."""
        a, b = self.fonte.ficha["a"], self.fonte.ficha["b"]
        return {"numero": self.numero, "id": self.id, "title": {"pt": self.titulo, "en": self.titulo_en}, "composer": _palavras(self.compositor),
                "year": _palavras(self.ano)} | ({"country": _palavras(self.pais)} if self.pais else {}) | {
                "category": self.categoria, "curiosity": {"pt": self.curiosidade, "en": self.curiosidade_en},
                "source": "; conferida com ".join(f"{nome_da_fonte(x['site'])} ({x['url']})" for x in (a, b)),
                "sourceLicense": licenca(a.get("licenca") or "não informada")}


def _palavras(par: tuple[str, str]) -> str | dict[str, str]:
    """Texto simples quando as duas línguas dizem o mesmo; senão, um texto para cada uma."""
    return par[0] if par[0] == par[1] else {"pt": par[0], "en": par[1]}


NOMES_DE_FONTE = {"GitHub, coleção de John Chambers": "John Chambers ABC", "coleção ABC de Henrik Norbeck": "Henrik Norbeck ABC",
                  "corpus do music21": "music21 corpus", "Mutopia Project": "Mutopia"}


def nome_da_fonte(site: str) -> str:
    """O nome da fonte como a ficha do app mostra nas duas línguas: sem a observação em português que acompanha o endereço."""
    nome = re.sub(r"\s*\([^)]*\)", "", site).strip()
    if nome.startswith(("Wikipédia", "Wikipedia")):
        return "Wikipedia"
    return NOMES_DE_FONTE.get(nome, f"GitHub {nome}" if "(GitHub)" in site else nome)


def _interpola(pontos: list[tuple[F, float]], t: F) -> float:
    """Linha reta entre os pontos; dois pontos no mesmo instante fazem um degrau."""
    pontos = sorted(pontos, key=lambda p: p[0])
    k = bisect_right([p[0] for p in pontos], t)
    if k == 0:
        return pontos[0][1]
    if k == len(pontos):
        return pontos[-1][1]
    (t0, v0), (t1, v1) = pontos[k - 1], pontos[k]
    return v0 + (v1 - v0) * float((t - t0) / (t1 - t0))
