#!/usr/bin/env python3
"""Desenha as peças gravadas pelo teste SoundSheets: uma folha por conjunto, com espectrograma, ataque e números.

Uso: tools/.venv/bin/python tools/sons/folhas_baterias.py [CONJUNTO ...]      (sem nada, todos)
Lê build/sons/<conjunto>/<peça>.f32 (estéreo, 48 kHz, 32 bits) e medidas.txt; grava build/sons/folhas/<conjunto>.png.
"""
import sys
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np
from scipy.signal import stft

RATE = 48_000
SOUNDS = Path(__file__).resolve().parents[2] / "build" / "sons"
COLUMNS = 6
BANDS = [("<120", 0, 120), ("120-300", 120, 300), ("300-2k", 300, 2_000), ("2-5k", 2_000, 5_000), ("5-8k", 5_000, 8_000),
         (">8k", 8_000, 24_000)]


def load(path: Path) -> np.ndarray:
    return np.fromfile(path, "<f4").reshape(-1, 2)


def shares(sound: np.ndarray) -> str:
    size = max(1 << 16, 1 << int(np.ceil(np.log2(len(sound)))))
    power = sum(np.abs(np.fft.rfft(sound[:, c], size)) ** 2 for c in (0, 1))
    hz = np.fft.rfftfreq(size, 1 / RATE)
    total = power.sum() + 1e-30
    return "  ".join(f"{name} {100 * power[(hz >= a) & (hz < b)].sum() / total:.0f}" for name, a, b in BANDS)


def spectrogram(ax, sound: np.ndarray, seconds: float) -> None:
    """Escala log de frequência: junta uma janela longa, que separa os graves, e uma curta, que mostra o ataque dos agudos."""
    mono = np.pad(sound.mean(1), (1_024, int(seconds * RATE)))[: int(seconds * RATE) + 1_024]
    rows = np.geomspace(30, 20_000, 180)
    image = np.zeros((len(rows), 240))
    when = np.linspace(-0.01, seconds, image.shape[1])
    for window, low, high in ((4_096, 0, 250), (1_024, 250, 2_000), (256, 2_000, 24_000)):
        hz, at, z = stft(mono, RATE, nperseg=window, noverlap=window * 7 // 8, nfft=8_192)
        level = np.abs(z)
        pick = (rows >= low) & (rows < high)
        lines = np.searchsorted(hz, rows[pick]).clip(0, len(hz) - 1)
        columns = np.searchsorted(at, when + 1_024 / RATE).clip(0, len(at) - 1)
        image[pick] = level[np.ix_(lines, columns)]
    db = 20 * np.log10(image + 1e-9)
    ax.pcolormesh(when * 1000, rows, db, vmin=-90, vmax=-15, cmap="magma", shading="nearest", rasterized=True)
    ax.set_yscale("log")
    ax.set_yticks([50, 100, 300, 1_000, 3_000, 10_000], ["50", "100", "300", "1k", "3k", "10k"], fontsize=6)
    ax.tick_params(axis="x", labelsize=6)


def sheet(kit: str) -> None:
    measured = {}
    for line in (SOUNDS / "medidas.txt").read_text().splitlines():
        group, name, *numbers = line.split()
        if group == kit:
            measured[name] = [float(n) for n in numbers]
    rows = -(-len(measured) // COLUMNS)
    figure, axes = plt.subplots(rows * 2, COLUMNS, figsize=(4 * COLUMNS, 3.1 * rows), height_ratios=[2.2, 1] * rows, squeeze=False,
                                layout="constrained")
    for ax in axes.flat[:]:
        ax.set_visible(False)
    for i, (name, (lufs, peak, loudest, dynamics)) in enumerate(measured.items()):
        sound = load(SOUNDS / kit / f"{name}.f32")
        top, wave = axes[i // COLUMNS * 2, i % COLUMNS], axes[i // COLUMNS * 2 + 1, i % COLUMNS]
        top.set_visible(True)
        wave.set_visible(True)
        spectrogram(top, sound, max(len(sound) / RATE, 0.1))
        db = 20 * np.log10(max(loudest, 1e-9))
        top.set_title(f"{name}  {lufs:.1f} LUFS  pico(1,0) {db:.1f} dB  força {dynamics:.0f} dB\n{shares(sound)} %", fontsize=7)
        attack = sound[: int((0.04 if kit != "FX" else len(sound) / RATE) * RATE)]
        at = np.arange(len(attack)) / RATE * 1000
        step = max(1, len(attack) // 6_000)
        wave.plot(at[::step], attack[::step, 0], lw=0.6)
        wave.plot(at[::step], attack[::step, 1], lw=0.6, alpha=0.6)
        wave.set_ylim(-0.9, 0.9)
        wave.tick_params(labelsize=6)
    figure.suptitle(f"{kit}: espectrograma (30 Hz a 20 kHz, ms) e os primeiros 40 ms", fontsize=11)
    out = SOUNDS / "folhas" / f"{kit}.png"
    out.parent.mkdir(exist_ok=True)
    figure.savefig(out, dpi=80)
    plt.close(figure)
    print(out)


if __name__ == "__main__":
    wanted = sys.argv[1:] or sorted({line.split()[0] for line in (SOUNDS / "medidas.txt").read_text().splitlines()})
    for name in wanted:
        sheet(name)
