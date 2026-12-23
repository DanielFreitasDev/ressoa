"""Mostra uma música gerada: partitura (MuseScore), piano roll por papel e WAV de rascunho (fluidsynth).

Uso: tools/.venv/bin/python tools/musicas/ver.py <id ...> [--pasta DIR] [--sem-som] [--sem-partitura]
Saída padrão: fontes/visual/<id>/ (fora do git). O WAV serve para achar erro, não para julgar timbre.
"""

from __future__ import annotations

import argparse
import json
import os
import pathlib
import subprocess
import sys

import matplotlib
import mido

matplotlib.use("Agg")
import matplotlib.pyplot as plt  # noqa: E402
from matplotlib.collections import PatchCollection  # noqa: E402
from matplotlib.patches import Rectangle  # noqa: E402

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from partitura import FONTES  # noqa: E402
from valida import MUSICAS, PPQ, Musica  # noqa: E402

# Vários agentes desenham partituras ao mesmo tempo: a fila deixa passar um MuseScore por vez, que é o que pesa na memória.
FILA = [str(pathlib.Path(__file__).resolve().parents[1] / "exclusivo.sh"), "partitura", "nice", "-n", "10"]
MUSESCORE = FONTES / "ferramentas/musescore/AppRun"
SOUNDFONT = FONTES / "ferramentas/soundfont/gu.sf2"
CORES = {"MELODY": "#d1495b", "COUNTER": "#e08e2b", "HARMONY": "#3a7ca5", "PAD": "#8ab6d6", "ARPEGGIO": "#4f9d69",
         "BASS": "#5b4b8a", "SUB": "#2f2a4a", "DRUMS": "#6b6b6b", "EFFECTS": "#a0a0a0"}
# Programa General MIDI (a partir de 0) mais parecido com cada timbre do app; o que faltar usa piano.
PROGRAMAS = {"piano": 0, "harpsichord": 6, "celesta": 8, "glockenspiel": 9, "music-box": 10, "vibraphone": 11, "marimba": 12,
             "xylophone": 13, "tubular-bells": 14, "pipe-organ": 19, "accordion": 21, "guitar": 24, "violin": 40, "viola": 41,
             "cello": 42, "double-bass": 43, "pizzicato": 45, "harp": 46, "timpani": 47, "string-ensemble": 48, "synth-choir": 52,
             "trumpet": 56, "trombone": 57, "tuba": 58, "horn": 60, "saxophone": 65, "oboe": 68, "bassoon": 70, "clarinet": 71,
             "flute": 73, "pad-warm": 89, "ukulele": 24, "kalimba": 108, "bell": 14}

MAIORES = ["C", "Db", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B"]
MENORES = ["Cm", "C#m", "Dm", "Ebm", "Em", "Fm", "F#m", "Gm", "G#m", "Am", "Bbm", "Bm"]


def midi(m: Musica, destino: pathlib.Path) -> None:
    arquivo = mido.MidiFile(ticks_per_beat=PPQ)
    regencia = [(t["tick"], mido.MetaMessage("set_tempo", tempo=mido.bpm2tempo(t["bpm"]))) for t in m.d["tempos"]]
    regencia += [(x["tick"], mido.MetaMessage("time_signature", numerator=x["beats"], denominator=x["unit"])) for x in m.d["meters"]]
    regencia += [(k["tick"], mido.MetaMessage("key_signature", key=(MENORES if k["key"]["minor"] else MAIORES)[k["key"]["tonic"]])) for k in m.d["keys"]]
    faixas = [("regencia", regencia)]
    canais = iter(c for c in range(16) if c != 9)
    for t, ns in m.faixas:
        canal = 9 if t["role"] == "DRUMS" else next(canais)
        som = t.get("sound", {})
        eventos = [] if canal == 9 else [(0, mido.Message("program_change", channel=canal, program=PROGRAMAS.get(t["timbre"], 0)))]
        eventos.append((0, mido.Message("control_change", channel=canal, control=7, value=max(0, min(127, round(100 * 10 ** (som.get("gainDb", 0) / 40)))))))
        eventos.append((0, mido.Message("control_change", channel=canal, control=10, value=max(0, min(127, round(64 + 63 * som.get("pan", 0)))))))
        for n in ns:
            eventos.append((n.inicio, mido.Message("note_on", channel=canal, note=n.altura, velocity=n.forca)))
            eventos.append((n.fim, mido.Message("note_off", channel=canal, note=n.altura)))
        faixas.append((f"{t['role'].lower()} - {t['name']}", eventos))
    for nome, eventos in faixas:
        faixa = mido.MidiTrack([mido.MetaMessage("track_name", name=nome.encode("latin-1", "replace").decode("latin-1"))])
        agora = 0
        for t, msg in sorted(eventos, key=lambda e: (e[0], e[1].type == "note_on")):  # solta antes de tocar de novo
            faixa.append(msg.copy(time=t - agora))
            agora = t
        arquivo.tracks.append(faixa)
    arquivo.save(destino)


def piano_roll(m: Musica, destino: pathlib.Path) -> None:
    afinadas = [(t, ns) for t, ns in m.faixas if t["role"] != "DRUMS"]
    bateria = [n for t, ns in m.faixas if t["role"] == "DRUMS" for n in ns]
    dura = m.segundos(m.fim)
    linhas = max(1, round(dura / 40 + 0.4))
    corte = dura / linhas
    fig, eixos = plt.subplots(linhas + 1, 1, figsize=(22, 4.6 * linhas + 2.4), height_ratios=[4.6] * linhas + [2.4])
    alturas = [n.altura for _, ns in afinadas for n in ns]
    base, topo = min(alturas) - (6 if bateria else 2), max(alturas) + 3
    ordem = sorted(afinadas, key=lambda x: x[0]["role"] == "MELODY")  # a melodia por cima
    barras = sorted(m.barras())
    for k in range(linhas):
        eixo = eixos[k]
        a, b = k * corte, (k + 1) * corte
        for t, ns in ordem:
            retangulos, transparencia = [], []
            for n in ns:
                x0, x1 = m.segundos(n.inicio), m.segundos(n.fim)
                if x1 > a and x0 < b:
                    retangulos.append(Rectangle((x0, n.altura - 0.42), x1 - x0, 0.84))
                    transparencia.append(0.3 + 0.7 * n.forca / 127)
            eixo.add_collection(PatchCollection(retangulos, facecolor=CORES[t["role"]], alpha=transparencia or None, edgecolor="white", linewidth=0.3))
        eixo.scatter([m.segundos(n.inicio) for n in bateria], [base + 1 + n.altura % 4 for n in bateria], s=5, color=CORES["DRUMS"])
        for i, t in enumerate(barras):
            x = m.segundos(t)
            if a <= x <= b:
                eixo.axvline(x, color="#d8d8d8", linewidth=0.7, zorder=0)
                if i % 4 == 0:
                    eixo.text(x, base - 0.5, str(i + 1), fontsize=8, color="#777777", va="top")
        for s in m.d["sections"]:
            x = m.segundos(s["tick"])
            if a <= x < b:
                eixo.axvline(x, color="#222222", linewidth=1.2)
                eixo.text(x + 0.1, topo + 0.3, f"{s['kind']} {s.get('label', '')}", fontsize=10, va="bottom")
        eixo.set(xlim=(a, b), ylim=(base, topo), ylabel="altura MIDI")
        eixo.grid(axis="y", color="#eeeeee", zorder=0)
        eixo.set_yticks(range(-(-base // 12) * 12, topo, 12))
    forca = eixos[-1]
    for t, ns in ordem:
        forca.scatter([m.segundos(n.inicio) for n in ns], [n.forca for n in ns], s=4, color=CORES[t["role"]])
    forca.set(xlim=(0, dura), ylim=(0, 127), ylabel="força", xlabel="segundos")
    andamento = forca.twinx()
    andamento.step([m.segundos(t) for t, _ in m.tempos] + [dura], [b for _, b in m.tempos] + [m.tempos[-1][1]], where="post", color="#222222", linewidth=0.8)
    andamento.set_ylabel("bpm (linha)")
    marcas = [Rectangle((0, 0), 1, 1, color=CORES[t["role"]]) for t, _ in m.faixas]
    fig.legend(marcas, [f"{t['role']} · {t['name']} ({t['timbre']})" for t, _ in m.faixas], loc="upper center", ncol=4, fontsize=10)
    fig.suptitle(m.d["title"], x=0.02, ha="left", fontsize=14)
    fig.tight_layout(rect=(0, 0, 1, 0.96))
    fig.savefig(destino, dpi=70)
    plt.close(fig)


def mostra(id: str, pasta: pathlib.Path, som: bool, partitura: bool) -> None:
    pasta.mkdir(parents=True, exist_ok=True)
    m = Musica(json.loads((MUSICAS / f"{id}.json").read_text(encoding="utf-8")))
    midi(m, pasta / f"{id}.mid")
    piano_roll(m, pasta / "piano-roll.png")
    if partitura:
        for velha in pasta.glob("partitura-*.png"):
            velha.unlink()
        subprocess.run([*FILA, str(MUSESCORE), "-r", "75", "-o", str(pasta / "partitura.png"), str(pasta / f"{id}.mid")],
                       env=os.environ | {"QT_QPA_PLATFORM": "offscreen"}, check=True, capture_output=True, timeout=1800)
    if som:
        subprocess.run([*FILA, "fluidsynth", "-ni", "-q", "-g", "0.6", "-r", "44100", "-F", str(pasta / f"{id}.wav"),
                        str(SOUNDFONT), str(pasta / f"{id}.mid")], check=True, capture_output=True, timeout=1800)
    print(f"{pasta}: {', '.join(sorted(p.name for p in pasta.iterdir()))}")


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("ids", nargs="+")
    p.add_argument("--pasta", type=pathlib.Path, default=FONTES / "visual")
    p.add_argument("--sem-som", action="store_true")
    p.add_argument("--sem-partitura", action="store_true")
    o = p.parse_args()
    for i in o.ids:
        mostra(i, o.pasta / i, not o.sem_som, not o.sem_partitura)
