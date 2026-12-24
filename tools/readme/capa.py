#!/usr/bin/env python3
"""Escreve o nome do app com grãos de areia no meio de um quadro da Placa, para a capa do README.

Uso: tools/.venv/bin/python tools/readme/capa.py quadro.png saida.webp [--claro] [--largura 1600] [--letra 0.3]

O quadro sai do laboratório, com a área do nome coberta para a areia desviar dela (`tools/readme/imagens.py`). Os grãos do nome têm o
tamanho, a cor e a luz dos que a placa já tem: a cor é medida no próprio quadro.
"""
import argparse
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
FONT = ROOT / "design/src/main/res/font/roboto_flex.ttf"
WORD = "Ressoa"


def letters(size, height):
    """Onde há letra, de 0 a 1, com o nome no centro da imagem."""
    font = ImageFont.truetype(str(FONT), height)
    names = [a["name"] for a in font.get_variation_axes()]
    # Os mesmos números do nome no alto do app (`RessoaType.wordmark`).
    values = {b"Weight": 800, b"Width": 151, b"Optical Size": 24}
    font.set_variation_by_axes([values.get(n, a["default"]) for n, a in zip(names, font.get_variation_axes())])
    mask = Image.new("L", size, 0)
    ImageDraw.Draw(mask).text((size[0] / 2, size[1] / 2), WORD, 255, font, anchor="mm")
    return np.asarray(mask, np.float32) / 255


def scatter(mask, spacing, rng):
    """Um grão perto de cada ponto de uma malha dentro das letras, e uns poucos que escaparam da beira."""
    h, w = mask.shape
    y, x = np.mgrid[0:h:spacing, 0:w:spacing].astype(np.float32)
    x = (x + rng.uniform(-0.75, 0.75, x.shape) * spacing).ravel()
    y = (y + rng.uniform(-0.75, 0.75, y.shape) * spacing).ravel()
    inside = mask[y.astype(int).clip(0, h - 1), x.astype(int).clip(0, w - 1)] > 0.5
    x, y = x[inside], y[inside]
    loose = rng.random(x.size) < 0.035
    far = rng.exponential(spacing * 3.0, loose.sum())
    turn = rng.uniform(0, 2 * np.pi, loose.sum())
    return np.concatenate([x, x[loose] + np.cos(turn) * far]), np.concatenate([y, y[loose] + np.sin(turn) * far])


def pour(image, x, y, radius, length, color, dark, rng):
    """Desenha cada grão como a placa os desenha: um lado virado para a luz, o outro na sombra, e a sombra dele na chapa.

    Com [length], o grão é uma limalha: um risco curto, deitado em qualquer direção.
    """
    h, w, _ = image.shape
    order = np.argsort(y)
    turns = rng.uniform(0, np.pi, x.size)
    tones = rng.normal(1.0, 0.09, x.size)
    for px, py, r, turn, tone in zip(x[order], y[order], radius[order], turns, tones):
        reach = int(np.ceil(r * 2.2 + length * r))
        x0, y0 = int(px) - reach, int(py) - reach
        if x0 < 0 or y0 < 0 or x0 + 2 * reach >= w or y0 + 2 * reach >= h:
            continue
        gy, gx = np.mgrid[y0:y0 + 2 * reach + 1, x0:x0 + 2 * reach + 1].astype(np.float32)
        patch = image[y0:y0 + 2 * reach + 1, x0:x0 + 2 * reach + 1]
        cos, sin = np.cos(turn), np.sin(turn)

        def away(cx, cy):
            """O caminho do meio do grão, que é um risco, até cada ponto, em raios."""
            dx, dy = (gx - cx) / r, (gy - cy) / r
            along = np.clip(dx * cos + dy * sin, -length, length)
            return dx - along * cos, dy - along * sin

        sx, sy = away(px + r * 0.5, py + r * 0.8)
        patch *= 1 - np.clip(1.15 - np.hypot(sx, sy), 0, 1)[..., None] * (0.55 if dark else 0.26)
        dx, dy = away(px, py)
        cover = np.clip((1 - np.hypot(dx, dy)) * r + 0.5, 0, 1)[..., None]
        light = (0.80 - 0.34 * (dx * 0.5 + dy * 0.86)) * tone
        patch += (np.clip(color * light[..., None], 0, 1) - patch) * cover


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("quadro", type=Path)
    parser.add_argument("saida", type=Path)
    parser.add_argument("--claro", action="store_true")
    parser.add_argument("--largura", type=int, default=1600)
    parser.add_argument("--letra", type=float, default=0.3, help="a altura da letra, em partes da altura da imagem")
    options = parser.parse_args()
    image = np.asarray(Image.open(options.quadro).convert("RGB"), np.float32) / 255
    h, w, _ = image.shape
    rng = np.random.default_rng(60)
    # A cor média dos grãos amontoados é a dos pontos mais claros no escuro, e mais escuros no claro.
    bright = image.mean(axis=2)
    heap = bright < np.quantile(bright, 0.02) if options.claro else bright > np.quantile(bright, 0.98)
    color = image[heap].mean(axis=0) * (1.0 if options.claro else 1.22)
    # Os grãos crescem com a letra: 960 é a altura do quadro da capa, onde o tamanho deles foi escolhido.
    unit = h * options.letra / (960 * 0.36)
    x, y = scatter(letters((w, h), int(h * options.letra)), 2.5 * unit, rng)
    if options.claro:
        pour(image, x, y, rng.uniform(1.1, 1.8, x.size) * unit, 3.2, color * 1.55, False, rng)
    else:
        pour(image, x, y, rng.uniform(1.5, 2.8, x.size) * unit, 0, color, True, rng)
    size = (options.largura, round(h * options.largura / w))
    final = Image.fromarray((image.clip(0, 1) * 255).astype(np.uint8)).resize(size, Image.LANCZOS)
    options.saida.parent.mkdir(parents=True, exist_ok=True)
    final.save(options.saida, "WEBP", quality=88, method=6)
    print(f"{options.saida}: {final.width} x {final.height}, {options.saida.stat().st_size // 1024} KB, {x.size} grãos")


if __name__ == "__main__":
    main()
