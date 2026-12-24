#!/usr/bin/env python3
"""Põe gravações de tela lado a lado, cada uma na moldura neutra das capturas, em uma animação WebP para o README.

Uso: tools/.venv/bin/python tools/readme/em_movimento.py saida.webp video.mp4[@segundo] [video.mp4[@segundo] ...]
     [--segundos 6] [--altura 520] [--fps 15] [--limite 8]

As gravações saem do emulador, com `adb shell screenrecord --size 720x1560`, e cada uma começa no segundo escrito depois do `@`. O fundo é
transparente, para servir aos dois temas do GitHub. A qualidade desce de degrau em degrau até o arquivo caber no limite, em MB.
"""
import argparse
import tempfile
from pathlib import Path

from animacao import frames
from moldura import SCALE, framed, row
from PIL import Image


def stage(images, height):
    """A fileira de molduras com o primeiro quadro de cada gravação, e o lugar de cada tela dentro dela."""
    with tempfile.TemporaryDirectory() as folder:
        shots = []
        for i, image in enumerate(images):
            path = Path(folder) / f"{i}.png"
            image.save(path)
            shots.append(framed(path, height))
    gap = 24 * SCALE
    # Sem sombra: o WebP pinta um quadro por cima do outro, e o que é meio transparente escurece a cada quadro.
    sheet = row(shots, gap, shadow=False)
    places, x = [], gap
    for shot, image in zip(shots, images):
        wide = round(image.width * height * SCALE / image.height)
        places.append((round((x + (shot.width - wide) / 2) / SCALE), round((sheet.height - height * SCALE) / 2 / SCALE)))
        x += shot.width + gap
    return sheet.resize((sheet.width // SCALE, sheet.height // SCALE), Image.LANCZOS), places


def corners(size):
    """O recorte da tela, com os mesmos cantos redondos da moldura."""
    from moldura import rounded

    big = rounded((size[0] * SCALE, size[1] * SCALE), round(min(size) * SCALE * 0.085))
    return big.resize(size, Image.LANCZOS)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("saida", type=Path)
    parser.add_argument("videos", nargs="+")
    parser.add_argument("--segundos", type=float, default=6)
    parser.add_argument("--altura", type=int, default=520)
    parser.add_argument("--fps", type=int, default=15)
    parser.add_argument("--limite", type=float, default=8)
    options = parser.parse_args()

    clips = []
    for text in options.videos:
        path, _, start = text.partition("@")
        begin = float(start or 0)
        # A largura sai da altura pedida: toda gravação aqui é de celular em pé, com 1440 x 3120.
        wide = round(options.altura * 1440 / 3120 / 2) * 2
        clips.append(frames(Path(path), begin, begin + options.segundos, wide, options.fps))
    count = min(len(clip) for clip in clips)
    base, places = stage([clip[0] for clip in clips], options.altura)
    mask = corners(clips[0][0].size)
    images = []
    for n in range(count):
        image = base.copy()
        for clip, place in zip(clips, places):
            image.paste(clip[n], place, mask)
        images.append(image)
    options.saida.parent.mkdir(parents=True, exist_ok=True)
    for quality in range(75, 25, -10):
        images[0].save(
            options.saida, "WEBP", save_all=True, append_images=images[1:], duration=round(1000 / options.fps), loop=0,
            quality=quality, method=4,
        )
        size = options.saida.stat().st_size / 1e6
        print(f"{options.saida}: {count} quadros de {base.width} x {base.height}, qualidade {quality}, {size:.1f} MB")
        if size <= options.limite:
            return
    raise SystemExit("não coube no limite: diminua a altura, os quadros por segundo ou o tempo")


if __name__ == "__main__":
    main()
