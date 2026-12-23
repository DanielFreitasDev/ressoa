"""Desenha as brincadeiras gravadas por ToySheet.kt, para conferir de olho o que não dá para ouvir.

Uso: tools/.venv/bin/python tools/brincadeiras/folha.py <pasta dos WAV> [ids...]
Cada linha da folha é uma brincadeira: 10 s de espectrograma (altura em escala musical), a forma de onda e um trecho
ampliado. As folhas saem na mesma pasta, em folha-N.png, e os retratos dos botões, em retratos.png.
"""
import sys
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np
import soundfile
from scipy.signal import stft

POR_FOLHA = 6
MARCAS = [30, 60, 125, 250, 500, 1000, 2000, 4000, 8000, 16000]


def espectro(eixo, som, taxa, janela, de, ate):
    f, t, z = stft(som, taxa, nperseg=janela, noverlap=janela - max(janela // 8, int(len(som) / 900)), nfft=max(janela, 4096))
    escala = np.geomspace(30, 16000, 260)
    db = 20 * np.log10(np.abs(z) + 1e-9)
    db = np.stack([np.interp(escala, f, coluna) for coluna in db.T], axis=1)
    eixo.imshow(db, origin="lower", aspect="auto", extent=[de, ate, 0, 1], cmap="magma", vmin=db.max() - 65, vmax=db.max())
    onde = [np.log(m / 30) / np.log(16000 / 30) for m in MARCAS]
    eixo.set_yticks(onde, [str(m) for m in MARCAS], fontsize=6)
    eixo.tick_params(axis="x", labelsize=6)


def linha(eixos, pasta, medida):
    nome, espalhado, media, momento, _, limitador, _, pt, trecho, celular = medida
    som, taxa = soundfile.read(pasta / f"{nome}.wav")
    mono = som.mean(axis=1)
    agudos = np.abs(np.fft.rfft(mono)) ** 2
    acima = 100 * agudos[int(8000 * len(mono) / taxa):].sum() / agudos.sum()
    espectro(eixos[0], mono, taxa, 2048, 0, len(mono) / taxa)
    eixos[0].set_title(f"{pt} ({nome})  {momento if espalhado == 'true' else media} LUFS (celular {celular})  lim {float(limitador):.2f}  >8k {acima:.1f}%", fontsize=8)
    eixos[1].plot(np.arange(len(mono)) / taxa, mono, lw=0.3)
    eixos[1].set_ylim(-1, 1)
    eixos[1].set_xlim(0, len(mono) / taxa)
    # O trecho ampliado começa onde a energia é maior.
    passo = taxa // 20
    energia = np.add.reduceat(mono**2, np.arange(0, len(mono), passo))
    largura = min(float(trecho), 1.6)
    colunas = int(largura * 20)
    inicio = int(np.argmax(np.convolve(energia[20:], np.ones(colunas), "valid"))) + 20 - 1
    a, b = inicio * passo, min(len(mono), (inicio + colunas) * passo)
    espectro(eixos[2], mono[a:b], taxa, 1024, a / taxa, b / taxa)


def retratos(pasta, medidas):
    """A figura que o app desenha em cada botão: instantes na horizontal, faixas de altura na vertical."""
    nomes = {m[0]: m[7] for m in medidas}
    linhas = [l.split("\t") for l in (pasta / "retratos.tsv").read_text().splitlines()]
    linhas = [l for l in linhas if l[0] in nomes]
    figura, eixos = plt.subplots(-(-len(linhas) // 10), 10, figsize=(17, 1.35 * -(-len(linhas) // 10)), squeeze=False)
    for eixo in eixos.flat:
        eixo.axis("off")
    for eixo, (nome, faixas, *valores) in zip(eixos.flat, linhas):
        eixo.imshow(np.array(valores, float).reshape(-1, int(faixas)).T, origin="lower", aspect="auto", cmap="magma", vmin=0, vmax=1)
        eixo.set_title(nomes[nome], fontsize=8)
    figura.tight_layout(pad=0.3)
    figura.savefig(pasta / "retratos.png", dpi=80)
    plt.close(figura)


def main():
    pasta = Path(sys.argv[1])
    medidas = [l.split("\t") for l in (pasta / "medidas.tsv").read_text().splitlines()]
    if len(sys.argv) > 2:
        medidas = [m for m in medidas if m[0] in sys.argv[2:]]
    retratos(pasta, medidas)
    for n in range(0, len(medidas), POR_FOLHA):
        parte = medidas[n : n + POR_FOLHA]
        figura, eixos = plt.subplots(len(parte), 3, figsize=(17, 2.5 * len(parte)), width_ratios=[5, 2.2, 4], squeeze=False)
        for eixo, medida in zip(eixos, parte):
            linha(eixo, pasta, medida)
        figura.tight_layout(pad=0.4)
        figura.savefig(pasta / f"folha-{n // POR_FOLHA + 1:02d}.png", dpi=80)
        plt.close(figura)


main()
