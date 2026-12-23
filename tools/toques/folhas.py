#!/usr/bin/env python3
"""Desenha os toques gravados pelo teste RecordTones, para conferir de olho o que não dá para ouvir.

Uso: tools/.venv/bin/python tools/toques/folhas.py <pasta do som> <pasta das partituras> <pasta das folhas> [ids...]

Cada linha é um toque: a partitura (melodia em laranja), o espectrograma do que sai de um alto-falante de celular (sem o que está
abaixo de 400 Hz) e a onda. Nos que repetem, a quarta coluna mostra 6 ms de cada lado da emenda; nos avisos, a cauda em decibéis.
"""
import json
import sys
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np
from scipy.signal import butter, sosfiltfilt, stft

RATE = 48_000
LOOPS, ALERTS = 4, 5
NAMES = ["Dó", "Dó♯", "Ré", "Ré♯", "Mi", "Fá", "Fá♯", "Sol", "Sol♯", "Lá", "Lá♯", "Si"]
MARKS = [250, 500, 1000, 2000, 4000, 8000, 16000]


def score(axis, song):
    second = 60 / song["tempos"][0]["bpm"] / 480 if "tempos" in song else 60 / 120 / 480
    colors = iter(["#5b8bb0", "#6fa287", "#9c86b5", "#a89a6a", "#7d8a96", "#b07f8f", "#5fa3a3", "#8c8c5a"])
    drums, low, high = [], 127, 0
    for track in song["tracks"]:
        notes = np.array(track["notes"]).reshape(-1, 4)
        if track["role"] == "DRUMS":
            drums.append(notes)
            continue
        main = track["role"] == "MELODY"
        color = "#e07b39" if main else next(colors, "#999999")
        for start, length, pitch, force in notes:
            axis.plot([start * second, (start + length) * second], [pitch] * 2, color=color, lw=3 if main else 1.8,
                      alpha=0.25 + 0.75 * force / 127, solid_capstyle="butt", zorder=3 if main else 2)
        low, high = min(low, notes[:, 2].min()), max(high, notes[:, 2].max())
    row = low - 3
    for notes in drums:
        for drum in np.unique(notes[:, 2]):
            hits = notes[notes[:, 2] == drum]
            axis.scatter(hits[:, 0] * second, [row] * len(hits), s=hits[:, 3] / 14, color="#666666", marker="|")
            row -= 1.5
    axis.axhspan(71.2, 107.2, color="#fff3e6", zorder=0)
    ticks = [p for p in range(int(low), int(high) + 1) if p % 12 in (0, 7)]
    axis.set_yticks(ticks, [f"{NAMES[p % 12]}{p // 12 - 1}" for p in ticks], fontsize=6)
    axis.set_ylim(row - 1, high + 3)
    axis.set_xlim(0, song["lengthTicks"] * second)
    if song["lengthTicks"] % 480 == 0:
        meter = song.get("meters", [{"beats": 4, "unit": 4}])[0]
        bar = 1920 * meter["beats"] // meter["unit"]
        for at in range(0, song["lengthTicks"], bar):
            axis.axvline(at * second, color="#cccccc", lw=0.5, zorder=1)


def spectrum(axis, mono):
    window = 2048 if len(mono) > RATE * 4 else 768
    f, t, z = stft(mono, RATE, nperseg=window, noverlap=window - max(32, len(mono) // 1100), nfft=4096)
    scale = np.geomspace(200, 16_000, 240)
    db = 20 * np.log10(np.abs(z) + 1e-9)
    db = np.stack([np.interp(scale, f, column) for column in db.T], axis=1)
    axis.imshow(db, origin="lower", aspect="auto", extent=[0, len(mono) / RATE, 0, 1], cmap="magma", vmin=db.max() - 60, vmax=db.max())
    axis.set_yticks([np.log(m / 200) / np.log(80) for m in MARKS], [str(m) for m in MARKS], fontsize=6)


def draw(axes, folder, scores, data):
    sound = np.fromfile(folder / f"{data['id']}.f32", "<f4").reshape(-1, 2)
    score(axes[0], json.loads((scores / f"{data['id']}.json").read_text()))
    axes[0].set_title(f"{data['id']}: {data['diz']}", fontsize=8, loc="left")
    phone = sosfiltfilt(butter(2, 400, "high", fs=RATE, output="sos"), sound.mean(axis=1))
    spectrum(axes[1], phone)
    axes[1].set_title("{LUFS} LUFS (celular {celular})  pico {dBTP}  limitador {limitador}  nitidez {nitidez}".format(**data), fontsize=7)
    time = np.arange(len(sound)) / RATE
    step = max(1, len(sound) // 60_000)
    axes[2].plot(time[::step], sound[::step, 0], lw=0.25, color="#33566b")
    axes[2].set_ylim(-1, 1)
    axes[2].set_xlim(0, time[-1])
    if data["tipo"] == "ALERT":
        level = 20 * np.log10(np.maximum(np.abs(sound).max(axis=1), 1e-6))
        axes[3].plot(time, np.maximum.accumulate(level[::-1])[::-1], lw=0.8, color="#33566b")
        axes[3].axhline(-60, color="#e07b39", lw=0.6)
        axes[3].set_ylim(-100, 0)
        axes[3].set_title(f"cauda: fim em {data['fim']} dBFS", fontsize=7)
    else:
        near = RATE * 6 // 1000
        seam = np.concatenate([sound[-near:], sound[:near]])
        axes[3].plot(np.arange(-near, near) / RATE * 1000, seam, lw=0.8)
        axes[3].axvline(0, color="#e07b39", lw=0.6)
        axes[3].set_title(f"emenda: salto {data['salto']} dBFS, degrau {data['degrau']} dB, cresce {data['cresce']}", fontsize=7)
    for axis in axes:
        axis.tick_params(axis="both", labelsize=6)


def main():
    folder, scores, out = (Path(p) for p in sys.argv[1:4])
    out.mkdir(parents=True, exist_ok=True)
    head, *lines = (folder / "medidas.tsv").read_text().splitlines()
    rows = [dict(zip(head.split("\t"), line.split("\t"))) for line in lines]
    rows = [r for r in rows if not sys.argv[4:] or r["id"] in sys.argv[4:]]
    for kind, size in [("CALL", LOOPS), ("ALARM", LOOPS), ("ALERT", ALERTS)]:
        group = [r for r in rows if r["tipo"] == kind]
        for n in range(0, len(group), size):
            part = group[n : n + size]
            figure, axes = plt.subplots(len(part), 4, figsize=(19, 2.7 * len(part)), width_ratios=[5, 5, 3, 2.2], squeeze=False)
            for line, data in zip(axes, part):
                draw(line, folder, scores, data)
            figure.tight_layout(pad=0.5)
            figure.savefig(out / f"{kind.lower()}-{n // size + 1}.png", dpi=85)
            plt.close(figure)


main()
