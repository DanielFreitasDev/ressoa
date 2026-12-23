"""Leitura de partituras em formato aberto e extração de melodias.

Usado pela importação das músicas e pela conferência entre duas fontes.
Aceita MusicXML (.musicxml, .xml, .mxl), Humdrum (.krn), ABC (.abc), MIDI (.mid),
MuseScore (.mscx, .mscz, convertido pelo MuseScore) e LilyPond (.ly, convertido para MIDI).
"""

from __future__ import annotations

import hashlib
import os
import pathlib
import subprocess
import xml.etree.ElementTree as ET
from dataclasses import dataclass
from fractions import Fraction

from music21 import chord, converter, harmony, stream

from abc_leitor import le_abc


def _acha_fontes() -> pathlib.Path:
    """`fontes/` fica fora do git e é uma só: uma worktree dentro do projeto usa a da pasta principal."""
    for pasta in pathlib.Path(__file__).resolve().parents:
        if (pasta / "fontes/musicas").is_dir():
            return pasta / "fontes"
    return pathlib.Path(__file__).resolve().parents[2] / "fontes"


FONTES = _acha_fontes()
MUSESCORE = FONTES / "ferramentas/musescore/AppRun"
CONVERTIDOS = FONTES / "convertidos"
SEM_ENFEITES = pathlib.Path(__file__).resolve().parent / "sem_enfeites.ily"


@dataclass(frozen=True)
class Nota:
    inicio: Fraction  # em semínimas, a partir do começo do trecho
    duracao: Fraction
    altura: int  # número MIDI (60 = Dó central, Dó3 na contagem brasileira)
    compasso: int


def _convertido(origem: pathlib.Path, sufixo: str) -> pathlib.Path:
    """Nome estável por conteúdo: a mesma partitura não é convertida duas vezes."""
    CONVERTIDOS.mkdir(parents=True, exist_ok=True)
    marca = hashlib.sha256(origem.read_bytes()).hexdigest()[:16]
    return CONVERTIDOS / f"{origem.stem}-{marca}{sufixo}"


def _roda(comando: list[str], ambiente: dict[str, str] | None = None) -> None:
    r = subprocess.run(comando, capture_output=True, text=True, timeout=120, env={**os.environ, **(ambiente or {})})
    if r.returncode != 0:
        raise RuntimeError(f"{comando[0]} falhou ({r.returncode}): {r.stderr[-600:]}")


def _sem_andamento_vazio(xml: pathlib.Path) -> None:
    """O MuseScore pode exportar <metronome> sem figura, e o music21 recusa o arquivo inteiro por isso."""
    arvore = ET.parse(xml)
    for compasso in arvore.iter("measure"):
        for direcao in compasso.findall("direction"):
            vazios = [m for m in direcao.iter("metronome")
                      if any(not (u.text or "").strip() for u in m.iter("beat-unit")) or m.find("beat-unit") is None]
            if vazios:
                compasso.remove(direcao)
    arvore.write(xml, encoding="utf-8", xml_declaration=True)


def _musescore_para_xml(origem: pathlib.Path) -> pathlib.Path:
    destino = _convertido(origem, ".musicxml")
    if not destino.exists():
        rascunho = destino.with_suffix(".parcial.musicxml")
        _roda([str(MUSESCORE), "-o", str(rascunho), str(origem)], {"QT_QPA_PLATFORM": "offscreen"})
        _sem_andamento_vazio(rascunho)
        rascunho.rename(destino)  # só vira definitivo depois de limpo
    return destino


def _lilypond_para_midi(origem: pathlib.Path, enfeites: bool) -> pathlib.Path:
    destino = _convertido(origem, ".mid" if enfeites else "-sem-enfeites.mid")
    if not destino.exists():
        prologo = [] if enfeites else [f"-dinclude-settings={SEM_ENFEITES}"]
        _roda(["lilypond", "-dno-print-pages", "-dmidi-extension=mid", *prologo, "-o", str(destino.with_suffix("")), str(origem)])
        if not destino.exists():
            raise RuntimeError(f"{origem.name} não tem bloco \\midi; acrescente um para converter")
    return destino


def _numera_a_partir_de_um(s: stream.Score) -> None:
    """Há arquivo que começa a contagem em 0. O 0 só é correto quando o primeiro compasso é anacruse."""
    for p in partes(s):
        compassos = list(p.getElementsByClass(stream.Measure))
        if not compassos or compassos[0].number != 0:
            continue
        primeiro = compassos[0]
        if primeiro.paddingLeft == 0 and primeiro.duration.quarterLength >= primeiro.barDuration.quarterLength:
            for c in compassos:
                c.number += 1


def carrega(caminho: str | pathlib.Path, enfeites: bool = False) -> stream.Score:
    """`enfeites` só vale para LilyPond: mantém as apojaturas como notas, para comparar com um MIDI que as escreve assim."""
    p = pathlib.Path(caminho)
    if not p.is_file():
        raise FileNotFoundError(p)
    ext = p.suffix.lower()
    if ext == ".abc":
        return le_abc(p.read_text(encoding="utf-8", errors="replace"))
    if ext in (".mscx", ".mscz"):
        p = _musescore_para_xml(p)
    elif ext == ".ly":
        p = _lilypond_para_midi(p, enfeites)
    if p.suffix.lower() in (".mid", ".midi"):
        s = converter.parse(str(p), forceSource=True, quarterLengthDivisors=(8, 6))
    else:
        s = converter.parse(str(p), forceSource=True)
    _numera_a_partir_de_um(s)
    return s


def partes(score: stream.Score) -> list[stream.Part]:
    lista = list(score.parts)
    return lista if lista else [score]


def escolhe_parte(score: stream.Score, parte: int | str) -> stream.Part:
    lista = partes(score)
    if isinstance(parte, int):
        if not 0 <= parte < len(lista):
            raise IndexError(f"parte {parte} não existe; há {len(lista)}")
        return lista[parte]
    alvo = parte.casefold()
    achadas = [p for p in lista if alvo in (p.partName or str(p.id)).casefold()]
    if len(achadas) != 1:
        nomes = [p.partName or str(p.id) for p in lista]
        raise ValueError(f"'{parte}' casa com {len(achadas)} partes; as disponíveis são {nomes}")
    return achadas[0]


def _duracao(valor) -> Fraction:
    return Fraction(valor).limit_denominator(5040)


def notas(
    score: stream.Score,
    parte: int | str = 0,
    compassos: str | None = None,
    voz: str | None = None,
    absoluto: bool = False,
) -> list[Nota]:
    """Todas as notas da parte no trecho, com ligaduras somadas e sem enfeites de duração zero.

    O tempo conta a partir da primeira nota do trecho ou, com `absoluto`, do começo da partitura.

    As ligaduras são somadas aqui, e não com stripTies(): ele copia a partitura inteira, e essa cópia
    entra em recursão infinita quando há muitas ligaduras de expressão.
    """
    p = escolhe_parte(score, parte)
    medidas = list(p.getElementsByClass(stream.Measure)) or [p]
    if compassos:
        ini, _, fim = compassos.partition("-")
        faixa = range(int(ini), int(fim or ini) + 1)
        medidas = [m for m in medidas if m.number in faixa]
    soltas = []  # (início, duração, altura, compasso, tipo de ligadura)
    for m in medidas:
        base = _duracao(m.getOffsetBySite(p)) if m is not p else Fraction(0)
        for el in m.recurse().notes:
            if isinstance(el, harmony.ChordSymbol) or el.duration.isGrace or el.quarterLength == 0:
                continue
            if voz is not None:
                v = el.getContextByClass(stream.Voice)
                if v is not None and str(v.id) != str(voz):
                    continue
            inicio = base + _duracao(el.getOffsetInHierarchy(m))
            for n in el.notes if isinstance(el, chord.Chord) else [el]:
                if hasattr(n, "pitch"):  # percussão sem altura não entra
                    laco = n.tie or el.tie
                    numero = m.number if m is not p else 0
                    soltas.append((inicio, _duracao(el.quarterLength), n.pitch.midi, numero, laco.type if laco else None))
    if not soltas:
        raise ValueError(f"nenhuma nota na parte {parte}, compassos {compassos or 'todos'}, voz {voz or 'todas'}")
    soltas.sort(key=lambda s: (s[0], s[2]))
    base = Fraction(0) if absoluto else soltas[0][0]
    saida: list[Nota] = []
    abertas: dict[int, int] = {}  # altura -> posição em `saida` da nota que continua ligada
    for inicio, duracao, altura, compasso, laco in soltas:
        k = abertas.pop(altura, None) if laco in ("stop", "continue") else None
        if k is not None and base + saida[k].inicio + saida[k].duracao == inicio:
            anterior = saida[k]
            saida[k] = Nota(anterior.inicio, anterior.duracao + duracao, altura, anterior.compasso)
        else:
            k = len(saida)
            saida.append(Nota(inicio - base, duracao, altura, compasso))
        if laco in ("start", "continue"):
            abertas[altura] = k
    return saida


def linha(todas: list[Nota], qual: str = "superior") -> list[Nota]:
    """A linha mais aguda ("superior") ou mais grave ("inferior").

    Uma nota que começa enquanto outra mais extrema da linha ainda soa é acompanhamento, e fica de fora.
    "todas" guarda a mais aguda de cada ataque sem essa regra: serve para melodia passada de uma mão à outra.
    """
    if qual not in ("superior", "inferior", "todas"):
        raise ValueError("a linha é 'superior', 'inferior' ou 'todas'")
    sinal = -1 if qual == "inferior" else 1
    por_inicio: dict[Fraction, Nota] = {}
    for n in todas:
        atual = por_inicio.get(n.inicio)
        if atual is None or sinal * n.altura > sinal * atual.altura:
            por_inicio[n.inicio] = n
    saida: list[Nota] = []
    for inicio in sorted(por_inicio):
        n = por_inicio[inicio]
        if saida and qual != "todas":
            ultima = saida[-1]
            if ultima.inicio + ultima.duracao > inicio and sinal * ultima.altura > sinal * n.altura:
                continue
        saida.append(n)
    return saida


def melodia(
    score: stream.Score,
    parte: int | str = 0,
    compassos: str | None = None,
    qual: str = "superior",
    voz: str | None = None,
) -> list[Nota]:
    return linha(notas(score, parte, compassos, voz), qual)
