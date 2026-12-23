#!/usr/bin/env python3
"""Transforma um vídeo do laboratório em uma animação WebP leve, para o README.

Uso: tools/.venv/bin/python tools/readme/animacao.py video.mp4 saida.webp [--de 0] [--ate 10] [--largura 480] [--fps 15] [--limite 10]

A qualidade desce de degrau em degrau até o arquivo caber no limite, em MB. O GitHub não toca `.mp4` do repositório no README.
"""
import argparse
import subprocess
from pathlib import Path

import numpy as np
from PIL import Image


def frames(video: Path, start: float, end: float, width: int, fps: int):
    probe = subprocess.run(
        ["ffprobe", "-v", "error", "-select_streams", "v", "-show_entries", "stream=width,height", "-of", "csv=p=0", str(video)],
        check=True, capture_output=True, text=True,
    ).stdout.strip().split(",")
    height = round(int(probe[1]) * width / int(probe[0]) / 2) * 2
    raw = subprocess.run(
        ["ffmpeg", "-v", "error", "-ss", str(start), "-to", str(end), "-i", str(video), "-an",
         "-vf", f"fps={fps},scale={width}:{height}:flags=area", "-f", "rawvideo", "-pix_fmt", "rgb24", "-"],
        check=True, capture_output=True,
    ).stdout
    return [Image.fromarray(f) for f in np.frombuffer(raw, np.uint8).reshape(-1, height, width, 3)]


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("video", type=Path)
    parser.add_argument("saida", type=Path)
    parser.add_argument("--de", type=float, default=0)
    parser.add_argument("--ate", type=float, default=10)
    parser.add_argument("--largura", type=int, default=480)
    parser.add_argument("--fps", type=int, default=15)
    parser.add_argument("--limite", type=float, default=10)
    options = parser.parse_args()
    images = frames(options.video, options.de, options.ate, options.largura, options.fps)
    options.saida.parent.mkdir(parents=True, exist_ok=True)
    for quality in range(80, 25, -10):
        images[0].save(
            options.saida, "WEBP", save_all=True, append_images=images[1:], duration=round(1000 / options.fps), loop=0,
            quality=quality, method=4,
        )
        size = options.saida.stat().st_size / 1e6
        print(f"{options.saida}: {len(images)} quadros de {images[0].width} x {images[0].height}, qualidade {quality}, {size:.1f} MB")
        if size <= options.limite:
            return
    raise SystemExit("não coube no limite: diminua a largura, os quadros por segundo ou o trecho")


if __name__ == "__main__":
    main()
