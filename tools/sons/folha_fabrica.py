#!/usr/bin/env python3
"""Desenha folhas com o que a bancada da Fábrica gravou: espectrograma, começo da onda, volume no tempo e números de cada som.

Uso: tools/.venv/bin/python tools/sons/folha_fabrica.py PASTA [POR_FOLHA] [COLUNAS]
A pasta é a que FactoryLab escreveu, com os WAV e medidas.tsv. As folhas saem nela, como folha-1.png, folha-2.png...
"""
import csv
import sys
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np
import soundfile as sf
from scipy.signal import stft

LOWEST, HIGHEST = 40, 20_000


def spectrogram(ax, sound, rate):
    f, t, z = stft(sound.mean(1), rate, nperseg=4096, noverlap=4096 - 512, nfft=8192)
    power = 20 * np.log10(np.abs(z) + 1e-9)
    # Eixo de frequência em oitavas: é assim que o ouvido as separa.
    rows = np.geomspace(LOWEST, HIGHEST, 220)
    image = np.array([np.interp(rows, f, power[:, i]) for i in range(power.shape[1])]).T
    ax.imshow(image, origin="lower", aspect="auto", cmap="magma", vmin=-95, vmax=-25, extent=[0, t[-1], 0, 1])
    marks = [100, 1000, 10_000]
    ax.set_yticks([np.log(m / LOWEST) / np.log(HIGHEST / LOWEST) for m in marks], ["100", "1k", "10k"], fontsize=6)
    ax.tick_params(axis="x", labelsize=6)


def draw(rows, folder, name, columns):
    lines = -(-len(rows) // columns)
    fig = plt.figure(figsize=(3.6 * columns, 3.0 * lines))
    outer = fig.add_gridspec(lines, columns, hspace=0.5, wspace=0.16)
    for i, row in enumerate(rows):
        sound, rate = sf.read(folder / row["arquivo"], always_2d=True)
        cell = outer[i // columns, i % columns].subgridspec(2, 2, height_ratios=[2.2, 1], hspace=0.28, wspace=0.12)
        ax = fig.add_subplot(cell[0, :])
        spectrogram(ax, sound, rate)
        ax.set_title(f"{row['arquivo'][:3]} {row['nome']}\n"
                     f"nota {float(row['nota']):.0f}  {float(row['lufs']):.1f} LUFS  pico {float(row['pico']):.0f}  "
                     f"{float(row['cents']):+.1f} c\ncentro {float(row['centro']):.0f} Hz  "
                     f"2-5k {float(row['presenca']):.0f}  >8k {float(row['ar']):.0f}",
                     fontsize=6)
        start = fig.add_subplot(cell[1, 0])
        n = int(0.03 * rate)
        start.plot(np.arange(n) / rate * 1000, sound[:n, 0], lw=0.6)
        start.set_title("30 ms", fontsize=5, pad=1)
        whole = fig.add_subplot(cell[1, 1])
        whole.fill_between(np.arange(0, len(sound), 60) / rate, sound[::60, 0], lw=0.2)
        whole.set_ylim(-0.6, 0.6)
        for ax in (start, whole):
            ax.tick_params(labelsize=5)
            ax.set_yticks([])
    fig.savefig(folder / name, dpi=100, bbox_inches="tight")
    plt.close(fig)
    print(folder / name)


def main():
    folder = Path(sys.argv[1])
    each = int(sys.argv[2]) if len(sys.argv) > 2 else 20
    columns = int(sys.argv[3]) if len(sys.argv) > 3 else 5
    with open(folder / "medidas.tsv", encoding="utf-8") as f:
        rows = list(csv.DictReader(f, delimiter="\t"))
    for page in range(0, len(rows), each):
        draw(rows[page:page + each], folder, f"folha-{page // each + 1}.png", columns)


if __name__ == "__main__":
    main()
