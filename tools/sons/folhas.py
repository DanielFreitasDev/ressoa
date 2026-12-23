#!/usr/bin/env python3
"""Mede e desenha sons sem precisar ouvi-los.

Lê os WAV que um teste gravou em uma pasta e faz folhas de PNG com, para cada som: espectrograma em escala log, onda do ataque,
espectro fraco contra forte e uma tabela de números.

Uso: tools/.venv/bin/python tools/sons/folhas.py <pasta com WAV> <pasta das folhas> [filtro]

Se a pasta tiver um `distancias.csv` (som;som;dB), sai também a matriz.

Nome dos arquivos: <grupo>__<som>__n<nota>__v<força x 100>__h<ms com a tecla presa>.wav
"""
import re
import sys
from collections import defaultdict
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np
import soundfile
from scipy.signal import lfilter

RATE = 48_000
PER_SHEET = 5
# Filtro K da BS.1770-4 a 48 kHz: prateleira de agudos e corta-graves.
SHELF = ([1.53512485958697, -2.69169618940638, 1.19839281085285], [1.0, -1.69065929318241, 0.73248077421585])
LOW_CUT = ([1.0, -2.0, 1.0], [1.0, -1.99004745483398, 0.99007225036621])
SILENCE = 1e-10


def db(x):
    return 20 * np.log10(np.maximum(x, SILENCE))


def hz(note):
    return 440.0 * 2 ** ((note - 69) / 12)


def loudness(x):
    """Maior volume momentâneo (400 ms) e integrado com as portas da norma, em LUFS. `x` tem uma coluna por lado."""
    k = lfilter(*LOW_CUT, lfilter(*SHELF, x, axis=0), axis=0)
    hop = RATE // 10
    hops = [np.sum(np.mean(k[i : i + hop] ** 2, axis=0)) for i in range(0, len(k) - hop + 1, hop)]
    if len(hops) < 4:
        return -70.0, -70.0
    blocks = np.convolve(hops, np.ones(4) / 4, "valid")
    lufs = lambda e: -0.691 + 10 * np.log10(max(e, 1e-12))
    loud = blocks[blocks > 10 ** ((-70 + 0.691) / 10)]
    if len(loud) == 0:
        return -70.0, -70.0
    kept = loud[loud > np.mean(loud) / 10]
    return lufs(blocks.max()), lufs(np.mean(kept))


def cents_off(x, note, start, seconds, periods=4):
    """Quanto a fundamental foge da nota, em cents: centro de gravidade da frequência instantânea, pesado pela energia.

    Vale para um tom só, para um vibrato e para um uníssono. A janela apaga os outros harmônicos; um sino com
    parciais vizinhos da nota precisa de mais períodos.
    """
    f = hz(note)
    x = x[int(start * RATE) : int((start + seconds) * RATE)]
    width = int(round(periods * RATE / f))
    window = np.hanning(width + 1)[:-1]
    base = x * np.exp(-2j * np.pi * f * np.arange(len(x)) / RATE)
    size = 1 << int(np.ceil(np.log2(len(x) + width)))
    z = np.fft.ifft(np.fft.fft(base, size) * np.fft.fft(window, size))[width : len(x)]
    step = max(1, int(RATE / f))
    if len(z) <= step:
        return float("nan")
    turn = np.angle(np.sum(np.conj(z[:-step]) * z[step:]))
    return 1200 * np.log2(1 + turn * RATE / (2 * np.pi * step) / f)


def spectrum(x):
    window = np.hanning(len(x))
    return np.fft.rfftfreq(len(x), 1 / RATE), np.abs(np.fft.rfft(x * window)) * 2 / window.sum()


def bright(x):
    """Centro de gravidade do espectro, em Hz."""
    f, a = spectrum(x)
    return float(np.sum(f * a**2) / max(np.sum(a**2), SILENCE))


def share(x, low, high):
    """Energia de uma banda em relação ao som inteiro, em dB."""
    f, a = spectrum(x)
    return 10 * np.log10(max(np.sum(a[(f >= low) & (f < high)] ** 2), 1e-20) / max(np.sum(a**2), 1e-20))


def side_low(x):
    """Diferença entre os lados abaixo de 120 Hz em relação à soma, em dB."""
    f, middle = spectrum(x[:, 0] + x[:, 1])
    _, side = spectrum(x[:, 0] - x[:, 1])
    low = f < 120
    return 10 * np.log10(max(np.sum(side[low] ** 2), 1e-20) / max(np.sum(middle[low] ** 2), 1e-20))


def log_spectrogram(x, bands=180, low=25.0, high=20_000.0, hop=240):
    """Uma janela longa para os graves e uma curta para os agudos, juntas em bandas de altura igual em oitavas."""
    edges = np.geomspace(low, high, bands + 1)
    frames = max(1, len(x) // hop)
    out = np.zeros((bands, frames))
    for size, first, last in ((8192, 0.0, 300.0), (2048, 300.0, 2000.0), (768, 2000.0, 1e9)):
        window = np.hanning(size)
        padded = np.pad(x, (size // 2, size))
        grid = np.lib.stride_tricks.sliding_window_view(padded, size)[::hop][:frames]
        a = np.abs(np.fft.rfft(grid * window, 16384, axis=1)) * 2 / window.sum()
        f = np.fft.rfftfreq(16384, 1 / RATE)
        for b in range(bands):
            if first <= edges[b] < last:
                i, j = np.searchsorted(f, edges[b : b + 2])
                out[b] = a[:, i : max(j, i + 1)].max(axis=1)
    return edges, db(out)


def table(sounds, note):
    """Números de um som. `sounds[(nota, força)]` devolve o áudio e os segundos com a tecla presa."""
    x, held = sounds[(note, 80)]
    mono = x.mean(axis=1)
    moment, whole = loudness(x)
    body = mono[: int(held * RATE)]
    lines = [
        f"nota {note} ({hz(note):.0f} Hz)",
        f"LUFS mom. {moment:.1f}  int. {whole:.1f}",
        f"pico 0,8: {db(np.abs(x).max()):.1f} dBFS",
        f"contínua {db(abs(mono.mean())):.0f} dBFS",
        f"2-5 kHz {share(body, 2000, 5000):.0f} dB   >8 kHz {share(body, 8000, 24000):.0f} dB",
        f"centro {bright(body):.0f} Hz",
    ]
    if (note, 100) in sounds and (note, 30) in sounds:
        loud, soft = sounds[(note, 100)][0], sounds[(note, 30)][0]
        lines.append(f"pico 1,0: {db(np.abs(loud).max()):.1f} dBFS")
        lines.append(f"força 0,3 a 1,0: {loudness(loud)[0] - loudness(soft)[0]:.1f} dB")
        n = int(held * RATE)
        lines.append(f"brilho x{bright(loud[:n].mean(axis=1)) / bright(soft[:n].mean(axis=1)):.2f}")
    edge = [f"{n}: {loudness(sounds[(n, v)][0])[0]:.1f}" for n, v in sorted(sounds) if v == 80]
    lines.append("LUFS por nota  " + "  ".join(edge))
    if hz(note) < 130:
        lines.append(f"lados < 120 Hz {side_low(x):.0f} dB")
    return lines


def sheet(rows, path):
    """`rows` é uma lista de (nome, sons), um por linha."""
    figure, axes = plt.subplots(len(rows), 4, figsize=(22, 3.9 * len(rows)), squeeze=False,
                                gridspec_kw={"width_ratios": [3, 2, 2.4, 1.5]})
    for (name, sounds), (gram, wave, lines, text) in zip(rows, axes):
        middle = sorted(n for n, v in sounds if v == 80)
        note = middle[len(middle) // 2]
        x, held = sounds[(note, 80)]
        mono = x.mean(axis=1)
        edges, levels = log_spectrogram(mono)
        gram.pcolormesh(np.arange(levels.shape[1] + 1) * 240 / RATE, edges, levels, vmin=-110, vmax=-20, cmap="magma", rasterized=True)
        gram.set_yscale("log")
        gram.set_yticks([50, 100, 200, 500, 1000, 2000, 5000, 10000], ["50", "100", "200", "500", "1k", "2k", "5k", "10k"])
        gram.axvline(held, color="white", lw=0.6, ls=":")
        gram.set_title(f"{name}: nota {note}", loc="left", fontsize=11, fontweight="bold")
        span = int(max(0.04, 5 / hz(note)) * RATE)
        t = np.arange(span) * 1000 / RATE
        wave.plot(t, x[:span, 1], lw=0.7, color="tab:orange")
        wave.plot(t, x[:span, 0], lw=0.8, color="tab:blue")
        wave.set_title("ataque (ms); azul esquerda, laranja direita", fontsize=9)
        for force, color in ((30, "tab:blue"), (80, "tab:gray"), (100, "tab:red")):
            if (note, force) in sounds:
                y = sounds[(note, force)][0]
                f, a = spectrum(y[: int(max(held, 0.3) * RATE)].mean(axis=1))
                keep = f > 20
                lines.semilogx(f[keep], db(a[keep]), lw=0.6, color=color, label=f"força {force / 100}")
        lines.set_ylim(-120, 0)
        lines.set_xlim(20, 20_000)
        lines.grid(alpha=0.3)
        lines.legend(fontsize=7, loc="upper right")
        text.axis("off")
        text.text(0, 1, "\n".join(table(sounds, note)), va="top", fontsize=9, family="monospace")
    figure.tight_layout()
    figure.savefig(path, dpi=62)
    plt.close(figure)


def matrix(source, path):
    """Distância entre todos os pares, de um CSV `a;b;dB`. Branco é um par sem nota em comum."""
    pairs = [line.split(";") for line in source.read_text().splitlines()]
    names = list(dict.fromkeys(name for a, b, _ in pairs for name in (a, b)))
    grid = np.full((len(names), len(names)), np.nan)
    for a, b, d in pairs:
        i, j = names.index(a), names.index(b)
        grid[i, j] = grid[j, i] = float(d)
    figure, axis = plt.subplots(figsize=(17, 16))
    image = axis.imshow(grid, cmap="viridis", vmin=0, vmax=30)
    axis.set_xticks(range(len(names)), names, rotation=90, fontsize=8)
    axis.set_yticks(range(len(names)), names, fontsize=8)
    for i, j in np.argwhere(~np.isnan(grid)):
        axis.text(j, i, f"{grid[i, j]:.0f}", ha="center", va="center", fontsize=6, color="white" if grid[i, j] < 18 else "black")
    figure.colorbar(image, label="distância (dB)", shrink=0.7)
    axis.set_title(f"par mais parecido: {np.nanmin(grid):.1f} dB")
    figure.tight_layout()
    figure.savefig(path, dpi=75)
    plt.close(figure)


def main():
    source, target = Path(sys.argv[1]), Path(sys.argv[2])
    wanted = sys.argv[3] if len(sys.argv) > 3 else ""
    target.mkdir(parents=True, exist_ok=True)
    groups = defaultdict(lambda: defaultdict(dict))
    for path in sorted(source.glob("*.wav")):
        name = re.fullmatch(r"(.+)__(.+)__n(\d+)__v(\d+)__h(\d+)", path.stem)
        if name is None or wanted not in path.stem:
            continue
        x, _ = soundfile.read(path, always_2d=True)
        groups[name[1]][name[2]][(int(name[3]), int(name[4]))] = (x, int(name[5]) / 1000)
    for group, sounds in groups.items():
        rows = list(sounds.items())
        for i in range(0, len(rows), PER_SHEET):
            path = target / f"{group}-{i // PER_SHEET + 1}.png"
            sheet(rows[i : i + PER_SHEET], path)
            print(path)
    if (source / "distancias.csv").exists():
        matrix(source / "distancias.csv", target / "distancias.png")


if __name__ == "__main__":
    main()
