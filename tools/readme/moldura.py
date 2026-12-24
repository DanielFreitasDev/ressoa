#!/usr/bin/env python3
"""Põe capturas de tela em uma moldura neutra, sem marca, para o README.

Uso: tools/.venv/bin/python tools/readme/moldura.py saida.webp captura.png [captura.png ...] [--altura 760]

Várias capturas viram uma fileira na mesma imagem, com o mesmo espaço entre elas. O fundo é transparente, para servir aos dois temas do GitHub.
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


def row(images, gap, shadow=True):
    """As molduras lado a lado, alinhadas pelo meio, com uma sombra curta para a placa clara não sumir no fundo branco."""
    margin = gap
    width = sum(i.width for i in images) + gap * (len(images) - 1) + margin * 2
    height = max(i.height for i in images) + margin * 2
    sheet = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    x = margin
    for image in images:
        sheet.alpha_composite(image, (x, (height - image.height) // 2))
        x += image.width + gap
    if not shadow:
        return sheet
    shade = Image.new("RGBA", sheet.size, (0, 0, 0, 0))
    shade.putalpha(ImageChops.offset(sheet.getchannel("A"), 0, gap // 5).filter(ImageFilter.GaussianBlur(gap / 4)).point(lambda a: a * 0.35))
    shade.alpha_composite(sheet)
    return shade


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("saida", type=Path)
    parser.add_argument("capturas", type=Path, nargs="+")
    parser.add_argument("--altura", type=int, default=760, help="altura de cada captura na imagem final, em pixels")
    options = parser.parse_args()
    images = [framed(path, options.altura) for path in options.capturas]
    sheet = row(images, 24 * SCALE)
    final = sheet.resize((sheet.width // SCALE, sheet.height // SCALE), Image.LANCZOS)
    options.saida.parent.mkdir(parents=True, exist_ok=True)
    final.save(options.saida, "WEBP", quality=88, method=6)
    print(f"{options.saida}: {final.width} x {final.height}, {options.saida.stat().st_size // 1024} KB")


if __name__ == "__main__":
    main()
