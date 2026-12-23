"""Acha cada nota nas gravações que trazem várias em sequência (Universidade de Iowa e celesta).

O nome do arquivo diz a faixa ("Viola.arco.sulC.pp.C3B3"); a nota de cada trecho é a medida no áudio.
"""

from __future__ import annotations

import hashlib
import json
import pathlib
import re
from dataclasses import asdict, dataclass

import numpy as np
import soundfile as sf
from scipy import signal

from caminhos import CACHE
from comum import hz, midi

VERSAO = 7
SEMITOM = {"C": 0, "D": 2, "E": 4, "F": 5, "G": 7, "A": 9, "B": 11}


@dataclass
class Recorte:
    nota: int
    inicio: int
    fim: int
    pico_db: float


def numero(nome: str) -> int:
    letra, acidente, oitava = re.fullmatch(r"([A-G])(b|#?)(\d)", nome).groups()
    return SEMITOM[letra] + {"b": -1, "#": 1, "": 0}[acidente] + 12 * (int(oitava) + 1)


def faixa(arquivo: str) -> tuple[int, int]:
    """Primeira e última nota escritas no nome do arquivo."""
    achado = re.findall(r"\.([A-G][b#]?\d)([A-G][b#]?\d)?\.", arquivo.replace(" ", "") + ".")
    primeira, ultima = achado[-1]
    a = numero(primeira)
    return a, numero(ultima) if ultima else a


def _periodo(x: np.ndarray, taxa: int, grave: float, agudo: float) -> tuple[float, float]:
    """Frequência com maior soma de harmônicos dentro da faixa e o quanto ela se destaca, em dB."""
    n = 1 << int(np.ceil(np.log2(len(x) * 2)))
    mag = np.abs(np.fft.rfft(x * np.hanning(len(x)), n))
    mag = np.sqrt(mag / (mag.max() + 1e-20))
    df = taxa / n
    grade = grave * 2 ** (np.arange(0, 1200 * np.log2(agudo / grave) + 1, 5) / 1200)
    soma = np.zeros(len(grade))
    for h in range(1, 9):
        k = np.minimum((grade * h / df).astype(int), len(mag) - 3)
        soma += np.maximum(np.maximum(mag[k], mag[k + 1]), mag[k + 2]) / h ** 0.5
    m = int(np.argmax(soma))
    return float(grade[m]), float(soma[m] / (np.median(soma) + 1e-9))


def _nivel(x: np.ndarray, taxa: int) -> np.ndarray:
    n = taxa // 100
    m = len(x) // n
    return 10 * np.log10((x[:m * n].reshape(m, n) ** 2).mean(axis=1) + 1e-14)


def _entre_silencios(x: np.ndarray, taxa: int, primeira: int, ultima: int) -> list[Recorte]:
    """Muitos arquivos de Iowa têm silêncio digital entre as notas: se há um trecho por nota, a ordem diz qual é qual."""
    n = taxa // 100
    m = len(x) // n
    mudo = np.abs(x[:m * n].reshape(m, n)).max(axis=1) < 2e-6
    trechos, inicio = [], None
    for i, calado in enumerate([*mudo, True]):
        if not calado and inicio is None:
            inicio = i
        elif calado and inicio is not None:
            if i - inicio > 25:
                trechos.append((inicio, i))
            inicio = None
    if len(trechos) != ultima - primeira + 1 or len(trechos) < 2:
        return []
    nivel = _nivel(x, taxa)
    return [Recorte(primeira + k, a * n, b * n, float(nivel[a:b].max())) for k, (a, b) in enumerate(trechos)]


def acha(arquivo: pathlib.Path, primeira: int, ultima: int, harmonico: bool) -> list[Recorte]:
    bruto, taxa = sf.read(arquivo, dtype="float32", always_2d=True)
    x = bruto[:, 0]
    if certos := _entre_silencios(x, taxa, primeira, ultima):
        return certos
    x = signal.sosfilt(signal.butter(4, 0.7 * hz(primeira), "highpass", fs=taxa, output="sos"), x).astype("float32")
    nivel = _nivel(x, taxa)
    piso = float(np.percentile(nivel, 5))
    teto = float(np.percentile(nivel, 99.5))
    limiar = max(piso + 10, teto - 45)
    # ataques: subida forte em 60 ms, ou saída do silêncio
    ativo = nivel > limiar
    sobe = np.zeros(len(nivel), bool)
    sobe[6:] = (nivel[6:] - nivel[:-6] > 10) & ativo[6:]
    pontos = []
    for i in np.flatnonzero(sobe | (ativo & ~np.roll(ativo, 1))):
        if not pontos or i - pontos[-1] > 35:
            pontos.append(int(i))
    melhores: dict[int, Recorte] = {}
    for k, i in enumerate(pontos):
        limite = pontos[k + 1] - 3 if k + 1 < len(pontos) else len(nivel)
        calado = np.flatnonzero(nivel[i + 10:limite] < max(piso + 3, teto - 75))
        fim = i + 10 + int(calado[0]) if len(calado) else limite
        if fim - i < 10:
            continue
        a, b = (i + 5) * taxa // 100, min(fim, i + 105) * taxa // 100
        trecho = x[a:b]
        pico = float(nivel[i:fim].max())
        if len(trecho) < taxa // 25 or pico < teto - 30:
            continue
        # uma oitava de folga para os lados evita aceitar um harmônico de nota fora da faixa
        f, _ = _periodo(trecho, taxa, hz(primeira - 1.5), hz(ultima + 1.5)) if harmonico else _modo(trecho, taxa, primeira, ultima)
        nota = int(round(midi(f)))
        if not primeira <= nota <= ultima:
            continue
        novo = Recorte(nota, max(0, i - 12) * taxa // 100, fim * taxa // 100, pico)
        velho = melhores.get(nota)
        if velho is None or (novo.fim - novo.inicio) * 10 ** (pico / 40) > (velho.fim - velho.inicio) * 10 ** (velho.pico_db / 40):
            melhores[nota] = novo
    return [melhores[n] for n in sorted(melhores)]


def _modo(x: np.ndarray, taxa: int, primeira: int, ultima: int) -> tuple[float, float]:
    """Barras percutidas: a nota é o modo mais forte dentro da faixa."""
    n = 1 << int(np.ceil(np.log2(len(x) * 4)))
    mag = np.abs(np.fft.rfft(x * np.hanning(len(x)), n))
    a, b = int(hz(primeira - 0.9) * n / taxa), int(hz(ultima + 0.9) * n / taxa) + 1
    k = a + int(np.argmax(mag[a:b]))
    return k * taxa / n, 1.0


def notas(arquivo: pathlib.Path, harmonico: bool = True, limites: tuple[int, int] | None = None) -> dict[int, Recorte]:
    """Recortes de um arquivo, guardados em disco porque achar as notas é lento."""
    primeira, ultima = limites or faixa(arquivo.name)
    chave = hashlib.sha1(f"{VERSAO}{arquivo}{arquivo.stat().st_size}{primeira}{ultima}{harmonico}".encode()).hexdigest()[:16]
    guardado = CACHE / "recortes" / f"{chave}.json"
    if guardado.exists():
        lista = [Recorte(**r) for r in json.loads(guardado.read_text())]
    else:
        lista = acha(arquivo, primeira, ultima, harmonico)
        guardado.parent.mkdir(parents=True, exist_ok=True)
        guardado.write_text(json.dumps([asdict(r) for r in lista]))
    return {r.nota: r for r in lista}
