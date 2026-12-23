"""Naipe de cordas feito das gravações solo de Iowa: quatro músicos por nota, cada um em outra corda ou instrumento.

Nenhuma gravação livre de naipe tem 24 bits. Somar solos diferentes dá o que faz um naipe soar como grupo:
cada arco com seu timbre, seu tempo de ataque e sua altura, espalhados da esquerda para a direita.
"""

from __future__ import annotations

import pathlib
import zlib

import numpy as np
import soundfile as sf
from scipy import signal

import comum
import recortes
from caminhos import CACHE, IOWA
from comum import TAXA, hz

VERSAO = 4
VOZES = 4
DESAFINA = (-5.0, 4.0, 7.0, -8.0)          # cents
ATRASO = (0.0, 0.012, 0.022, 0.007)        # segundos
LUGAR = (-0.7, 0.65, -0.25, 0.3)           # -1 = esquerda, 1 = direita
# Regiões em que cada instrumento toca num naipe, em notas MIDI.
QUEM = (("Bass.arco", 28, 47), ("Cello.arco", 36, 70), ("Viola.arco", 48, 84), ("Violin.arco", 55, 103))
DURA = 5.0          # segundos aproveitados de cada solo, no máximo
MINIMO = 2.0


def _voz(arquivo: pathlib.Path, r: recortes.Recorte, alvo: float) -> np.ndarray:
    """Um solo do ataque até o arco parar, levado à altura `alvo` (nota MIDI fracionária) por reamostragem."""
    x, taxa = sf.read(arquivo, start=r.inicio, stop=r.fim, dtype="float64", always_2d=True)
    x = comum.passa_altas(comum.reamostra(x[:, :1], taxa), 0.6 * hz(r.nota))
    e = comum.envelope(x, 0.01, 0.002)
    x = x[max(0, int(np.argmax(e > np.quantile(e, 0.9) * 0.06)) * 96 - 96):]
    _, fim = comum.sustentacao(x, 0.3, r.nota)
    if fim < MINIMO * TAXA:
        raise ValueError("solo curto demais")
    x = x[:fim, 0]
    desvio = comum.desvio_harmonico(x[int(0.4 * TAXA):int(2.4 * TAXA)], r.nota)
    passo = 2 ** ((alvo - r.nota - desvio / 100) / 12)
    n = int(min(len(x) / passo - 8, DURA * TAXA))
    fino = signal.resample_poly(x, 4, 1, window=("kaiser", 10.0))
    y = np.interp(np.arange(n) * passo * 4, np.arange(len(fino)), fino)
    return y / np.sqrt((y[int(0.3 * TAXA):] ** 2).mean())


def _solos(nota: int, dinamica: str) -> list[tuple[pathlib.Path, recortes.Recorte]]:
    """Solos da nota ou de uma vizinha, os mais variados na frente: antes outra corda, depois outra nota."""
    opcoes = []
    longe = 1 if nota < 86 else 2     # no agudo só o violino toca, em uma corda: varia-se a nota
    for prefixo, grave, agudo in QUEM:
        if not grave - 1 <= nota <= agudo + 1:
            continue
        for arquivo in sorted((IOWA / "cordas").glob(prefixo + "*.aif")):
            if f".{dinamica}." not in arquivo.name:
                continue
            baixa, alta = recortes.faixa(arquivo.name)
            if not baixa - longe <= nota <= alta + longe:
                continue
            corda = next(p for p in arquivo.name.split(".") if p.startswith("sul"))
            opcoes += [(abs(n - nota), prefixo, corda, arquivo, r) for n, r in recortes.notas(arquivo).items() if abs(n - nota) <= longe]
    opcoes.sort(key=lambda o: (o[0], zlib.crc32(o[3].name.encode())))
    ordem, vistas, quantos = [], set(), {}
    for rodada in range(3):
        for o in opcoes:
            repetida = (o[1], o[2]) in vistas
            if o in ordem or rodada == 0 and (repetida or quantos.get(o[1], 0) >= 2) or rodada == 1 and repetida:
                continue
            ordem.append(o)
            vistas.add((o[1], o[2]))
            quantos[o[1]] = quantos.get(o[1], 0) + 1
    return [(o[3], o[4]) for o in ordem]


def grava(nota: int, camada: int, dinamica: str) -> pathlib.Path:
    destino = CACHE / "naipe" / f"v{VERSAO}_{nota}_{camada}.wav"
    if destino.exists():
        return destino
    vozes: list[tuple[int, np.ndarray]] = []
    # onde faltam arcadas longas na força pedida, completa com a mais próxima
    for forca in dict.fromkeys((dinamica, "mf", "pp")):
        for arquivo, r in _solos(nota, forca):
            if len(vozes) == VOZES:
                break
            try:
                vozes.append((len(vozes), _voz(arquivo, r, nota + DESAFINA[len(vozes)] / 100)))
            except ValueError:
                continue
    if len(vozes) < 3:
        raise ValueError(f"só {len(vozes)} solos na nota {nota}")
    n = min(len(v) + int(ATRASO[k] * TAXA) for k, v in vozes)
    y = np.zeros((n, 2))
    for k, v in vozes:
        d = int(ATRASO[k] * TAXA)
        angulo = (LUGAR[k] + 1) * np.pi / 4
        y[d:, 0] += v[:n - d] * np.cos(angulo)
        y[d:, 1] += v[:n - d] * np.sin(angulo)
    destino.parent.mkdir(parents=True, exist_ok=True)
    sf.write(destino, y / np.abs(y).max() * 0.5, TAXA, subtype="PCM_24")
    return destino
