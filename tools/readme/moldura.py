#!/usr/bin/env python3
"""Põe capturas de tela em uma moldura neutra, sem marca, para o README.

Uso: tools/.venv/bin/python tools/readme/moldura.py saida.webp captura.png [captura.png ...] [--altura 760] [--colunas 2]

Várias capturas viram uma fileira na mesma imagem, com o mesmo espaço entre elas, ou várias fileiras de `--colunas`. O fundo é transparente,
para servir aos dois temas do GitHub.
"""
import argparse
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter

# Tudo é desenhado neste tanto a mais e reduzido no fim: as curvas saem lisas.
SCALE = 3
BODY = (58, 61, 66, 255)
EDGE = (112, 116, 123, 255)


def rounded(size, radius):
    mask = Image.new("L", size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, size[0] - 1, size[1] - 1), radius, fill=255)
    return mask


def framed(path: Path, height: int) -> Image.Image:
    """A captura com [height] de altura, cantos redondos e um corpo fino em volta."""
    shot = Image.open(path).convert("RGB")
    tall = height * SCALE
    shot = shot.resize((round(shot.width * tall / shot.height), tall), Image.LANCZOS)
    side = min(shot.size)
    rim, line = round(side * 0.022), max(SCALE, round(side * 0.004))
    corner = round(side * 0.085)
    body = Image.new("RGBA", (shot.width + rim * 2, shot.height + rim * 2), (0, 0, 0, 0))
    draw = ImageDraw.Draw(body)
    draw.rounded_rectangle((0, 0, body.width - 1, body.height - 1), corner + rim, fill=EDGE)
    draw.rounded_rectangle((line, line, body.width - 1 - line, body.height - 1 - line), corner + rim - line, fill=BODY)
    body.paste(shot, (rim, rim), rounded(shot.size, corner))
    return body


def sheet(images, gap, columns=None, shadow=True):
    """As molduras lado a lado, alinhadas pelo meio, com uma sombra curta para a placa clara não sumir no fundo branco."""
    columns = columns or len(images)
    rows = [images[i:i + columns] for i in range(0, len(images), columns)]
    margin = gap
    width = max(sum(i.width for i in r) + gap * (len(r) - 1) for r in rows) + margin * 2
    height = sum(max(i.height for i in r) for r in rows) + gap * (len(rows) - 1) + margin * 2
    page = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    y = margin
    for r in rows:
        x, tall = margin, max(i.height for i in r)
        for image in r:
            page.alpha_composite(image, (x, y + (tall - image.height) // 2))
            x += image.width + gap
        y += tall + gap
    if not shadow:
        return page
    shade = Image.new("RGBA", page.size, (0, 0, 0, 0))
    shade.putalpha(ImageChops.offset(page.getchannel("A"), 0, gap // 5).filter(ImageFilter.GaussianBlur(gap / 4)).point(lambda a: a * 0.35))
    shade.alpha_composite(page)
    return shade


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("saida", type=Path)
    parser.add_argument("capturas", type=Path, nargs="+")
    parser.add_argument("--altura", type=int, default=760, help="altura de cada captura na imagem final, em pixels")
    parser.add_argument("--colunas", type=int, help="quantas capturas por fileira; sem isto, todas em uma só")
    options = parser.parse_args()
    images = [framed(path, options.altura) for path in options.capturas]
    page = sheet(images, 24 * SCALE, options.colunas)
    final = page.resize((page.width // SCALE, page.height // SCALE), Image.LANCZOS)
    options.saida.parent.mkdir(parents=True, exist_ok=True)
    final.save(options.saida, "WEBP", quality=88, method=6)
    print(f"{options.saida}: {final.width} x {final.height}, {options.saida.stat().st_size // 1024} KB")


if __name__ == "__main__":
    main()
