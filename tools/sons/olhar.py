"""Desenha a forma de onda e o espectrograma de uma nota com três voltas do loop, para conferir a emenda a olho.

Uso: tools/.venv/bin/python tools/sons/olhar.py saida.png violin:c5_2 violin:a3_1 ...
"""

from __future__ import annotations

import json
import sys

from caminhos import SAIDA  # antes do numpy: limita as threads de cada processo

import matplotlib
import numpy as np
import soundfile as sf
from scipy import signal

import comum
import laco

matplotlib.use("Agg")
import matplotlib.pyplot as plt  # noqa: E402

TAXA = comum.TAXA


def main() -> int:
    saida, pedidos = sys.argv[1], sys.argv[2:]
    figura, eixos = plt.subplots(len(pedidos), 3, figsize=(20, 2.6 * len(pedidos)), squeeze=False, width_ratios=(5, 9, 3))
    for (onda, espectro, zoom), pedido in zip(eixos, pedidos):
        id_, nome = pedido.split(":")
        mapa = json.loads((SAIDA / id_ / "map.json").read_text())
        z = next(z for z in mapa["zones"] if z["file"] == nome + ".flac")
        x, _ = sf.read(SAIDA / id_ / z["file"], always_2d=True)
        emendas = []
        if "loopStart" in z:
            a, b = z["loopStart"], z["loopEnd"]
            x = laco.desenrola(x, a, b, 3)
            emendas = [(b + k * (b - a)) / TAXA for k in range(2)]
        y = x.mean(axis=1)
        t = np.arange(len(y)) / TAXA
        onda.plot(t[::24], y[::24], lw=0.4)
        onda.plot(np.arange(len(e := comum.envelope(x, 0.05, 0.01))) * 0.01, e, lw=1)
        teto = min(20000, max(4000, comum.hz(z["root"]) * 14))
        f, q, s = signal.spectrogram(y, TAXA, nperseg=2048, noverlap=1536, window="hann")
        s = comum.db(np.sqrt(s))
        espectro.pcolormesh(q, f, s, vmin=s.max() - 85, vmax=s.max(), shading="auto", cmap="magma", rasterized=True)
        espectro.set_ylim(0, teto)
        for eixo in (onda, espectro):
            for e in emendas:
                eixo.axvline(e, color="cyan" if eixo is espectro else "red", lw=0.6, ls=":", ymax=0.12)
        if emendas:
            c, meia = int(emendas[0] * TAXA), int(max(0.012 * TAXA, 3 * TAXA / comum.hz(z["root"])))
            zoom.plot((np.arange(2 * meia) - meia) / 48, y[c - meia:c + meia], lw=0.8)
            zoom.axvline(0, color="red", lw=0.6, ls=":")
        onda.set_title(pedido, fontsize=9)
    figura.tight_layout()
    figura.savefig(saida, dpi=62)
    return 0


if __name__ == "__main__":
    sys.exit(main())
