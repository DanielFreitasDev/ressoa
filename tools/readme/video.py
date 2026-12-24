#!/usr/bin/env python3
"""Monta o vídeo da Release: os 12 efeitos, cada um com uma música, com o som do próprio motor.

Uso: tools/.venv/bin/python tools/readme/video.py saida.mp4 [--previa] [--so plate,river]

Cada trecho sai do laboratório em 1080 x 1920 a 60 quadros por segundo, com a imagem e o som calculados juntos. Aqui eles só são cortados,
legendados e emendados. `--previa` faz tudo pequeno e a 15 quadros por segundo, para escolher os trechos. Com `SEM_BUILD=1`, o laboratório
não compila de novo.
"""
import argparse
import json
import subprocess
import sys
import tempfile
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont, ImageStat

ROOT = Path(__file__).resolve().parents[2]
FONT = ROOT / "design/src/main/res/font/roboto_flex.ttf"
SONGS = ROOT / "songs/src/main/assets/songs"

# O efeito, o nome dele, o tema, o som, de onde a música parte e de que segundo a que segundo do que foi desenhado o trecho vai. Sem música,
# o som é uma onda que sobe em degraus, e o tempo de cada degrau deixa a areia se arrumar.
SCENES = [
    ("plate", "Placa", "dark", None, 0, 0.4, 10.4),
    ("scope", "Osciloscópio", "light", "ea17-cidade-acesa", 51.7, 0.6, 8.6),
    ("speaker", "Alto-falante", "dark", "ea09-olho-da-mata", 61, 1.0, 9.0),
    ("water", "Água", "light", "zaratustra", 44, 1.5, 10.5),
    ("strings", "Cordas", "dark", "samba-lele", 28, 2.0, 10.0),
    ("lissajous", "Lissajous", "light", "quinta-sinfonia", 30, 4.0, 12.0),
    ("river", "Rio de notas", "dark", "rondo-alla-turca", 20, 4.0, 12.5),
    ("shapes", "Formas", "light", "ea01-piano-na-janela", 62, 3.0, 11.0),
    ("aurora", "Aurora", "dark", "valquirias", 40, 3.0, 12.0),
    ("dunes", "Dunas", "light", "ea30-janela-de-aviao", 62, 4.0, 12.5),
    ("constellation", "Constelação", "dark", "canone-em-re", 60, 4.0, 13.0),
    ("fireworks", "Fogos", "dark", "ea12-estadio-vazio", 43, 1.5, 11.5),
]
STEPS = [98, 147, 220, 330, 494, 98]
HOLD = 1.7
# Uma onda sozinha soa bem mais forte que uma música: assim as duas chegam ao ouvido com volume parecido.
TONE_GAIN = 0.28
OPENING = 2.6
FADE = 0.5


def quiet(*command):
    subprocess.run([*map(str, command)], check=True, stdout=subprocess.DEVNULL)


def title_of(song):
    """O título e o autor como o app os escreve."""
    if song is None:
        return f"Uma onda de {STEPS[0]} a {max(STEPS)} Hz"
    for name in ("catalogo.json", "eletronica.json"):
        found = json.loads((SONGS / name).read_text(encoding="utf-8"))
        for entry in found if isinstance(found, list) else next(v for v in found.values() if isinstance(v, list)):
            if entry["id"] == song:
                composer = entry["composer"]
                return f"{entry['title']['pt']}, {composer if isinstance(composer, str) else composer['pt']}"
    raise SystemExit(f"música desconhecida: {song}")


def letter(size, weight, width):
    font = ImageFont.truetype(str(FONT), round(size))
    axes = font.get_variation_axes()
    values = {b"Weight": weight, b"Width": width, b"Optical Size": min(144, max(8, size * 0.75))}
    font.set_variation_by_axes([values.get(a["name"], a["default"]) for a in axes])
    return font


def caption(path, video, at, size, name, song):
    """A legenda com a letra e as cores do app, no canto de baixo. A tinta depende do que está atrás: as Dunas são escuras no tema claro."""
    w, h = size
    sample = path.with_suffix(".fundo.png")
    quiet("ffmpeg", "-y", "-loglevel", "error", "-ss", at, "-i", video, "-frames:v", 1, sample)
    behind = Image.open(sample).convert("L").crop((round(w * 0.06), round(h * 0.875), round(w * 0.6), round(h * 0.945)))
    dark = ImageStat.Stat(behind).mean[0] < 128
    image = Image.new("RGBA", size, (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)
    strong, soft = ((238, 232, 220), (178, 173, 164)) if dark else ((24, 27, 32), (80, 87, 96))
    draw.text((w * 0.065, h * 0.915), name, strong, letter(w * 0.062, 750, 130), anchor="ls")
    draw.text((w * 0.067, h * 0.943), song, soft, letter(w * 0.031, 430, 100), anchor="ls")
    image.save(path)


def scene(folder, size, fps, item):
    """Um trecho pronto: desenhado, cortado e com a legenda, que entra e sai com ele."""
    effect, name, theme, song, start, first, last = item
    w, h = size
    place = Path(folder) / effect
    place.mkdir()
    steps = [f"{(i + 1) * HOLD:.1f} hz {hz}" for i, hz in enumerate(STEPS[1:])]
    climb = "; ".join([f"0 hz {STEPS[0]}", f"0 gain {TONE_GAIN}", "0.2 play", *steps])
    sound = ["--script", climb] if song is None else ["--song", song, "--from", start]
    quiet("bash", ROOT / "tools/lab.sh", "--effect", effect, "--theme", theme, "--size", f"{w}x{h}", "--covered", "0,0,0,0",
          "--focus", f"0,{h // 24},{w},{h * 7 // 8}", *sound, "--fps", fps, "--longest", h, "--at", last, "--png", 0, "--video", 1,
          "--out", place)
    video = next(place.glob("*.mp4"))
    words = place / "legenda.png"
    ready = Path(folder) / f"{effect}.mkv"
    length = last - first
    caption(words, video, first + length / 2, size, name, title_of(song))
    show = f"[1]format=rgba,fade=in:st=0.5:d=0.5:alpha=1,fade=out:st={length - 1.1}:d=0.5:alpha=1[l];[0][l]overlay=shortest=1[v]"
    quiet("ffmpeg", "-y", "-loglevel", "error", "-ss", first, "-t", length, "-i", video, "-loop", 1, "-t", length, "-i", words,
          "-filter_complex", show, "-map", "[v]", "-map", "0:a", "-c:v", "libx264", "-preset", "veryfast", "-crf", 14,
          "-pix_fmt", "yuv420p", "-c:a", "flac", ready)
    print(f"{name}: {length:.1f} s", flush=True)
    return ready, length


def opening(folder, size, fps):
    """O nome do app em areia, no meio da placa parada, chegando devagar para perto."""
    w, h = size
    place = Path(folder) / "abertura"
    place.mkdir()
    quiet("bash", ROOT / "tools/lab.sh", "--effect", "plate", "--theme", "dark", "--size", f"{w * 2}x{h * 2}", "--density", w * 2 / 411,
          "--script", "0 hz 110; 0.2 play", "--covered", f"{w // 8},{h * 41 // 50},{w * 15 // 8},{h * 59 // 50}", "--at", 7, "--out", place)
    name = place / "nome.webp"
    quiet(sys.executable, ROOT / "tools/readme/capa.py", next(place.glob("*.png")), name, "--largura", w * 2, "--letra", 0.125)
    ready = Path(folder) / "abertura.mkv"
    frames = round(OPENING * fps)
    near = f"zoompan=z='1+0.05*on/{frames}':x='iw/2-iw/zoom/2':y='ih/2-ih/zoom/2':d={frames}:s={w}x{h}:fps={fps}"
    quiet("ffmpeg", "-y", "-loglevel", "error", "-i", name, "-f", "lavfi", "-t", OPENING, "-i", "anullsrc=r=48000:cl=stereo", "-vf", near,
          "-t", OPENING, "-c:v", "libx264", "-preset", "veryfast", "-crf", 14, "-pix_fmt", "yuv420p", "-c:a", "flac", ready)
    return ready, OPENING


def join(parts, out, crf):
    """Emenda os trechos com uma passagem curta de imagem e de som."""
    inputs, chain, at = [], [], 0.0
    for ready, _ in parts:
        inputs += ["-i", ready]
    video, audio = "0:v", "0:a"
    for i, (_, length) in enumerate(parts[1:], 1):
        at += parts[i - 1][1] - FADE
        chain.append(f"[{video}][{i}:v]xfade=transition=fade:duration={FADE}:offset={at:.3f}[v{i}]")
        chain.append(f"[{audio}][{i}:a]acrossfade=d={FADE}:c1=tri:c2=tri[a{i}]")
        video, audio = f"v{i}", f"a{i}"
    end = at + parts[-1][1]
    chain.append(f"[{video}]fade=in:st=0:d=0.4,fade=out:st={end - 0.9:.3f}:d=0.9[v]")
    chain.append(f"[{audio}]afade=out:st={end - 1.4:.3f}:d=1.4[a]")
    quiet("ffmpeg", "-y", "-loglevel", "error", *inputs, "-filter_complex", ";".join(chain), "-map", "[v]", "-map", "[a]",
          "-c:v", "libx264", "-preset", "slow", "-crf", crf, "-pix_fmt", "yuv420p", "-c:a", "aac", "-b:a", "256k",
          "-movflags", "+faststart", out)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("saida", type=Path)
    parser.add_argument("--previa", action="store_true")
    parser.add_argument("--so", default="")
    parser.add_argument("--crf", type=int, default=23)
    options = parser.parse_args()
    size, fps = ((360, 640), 15) if options.previa else ((1080, 1920), 60)
    wanted = [s for s in SCENES if not options.so or s[0] in options.so.split(",")]
    # No disco, e não em /tmp: os trechos somam alguns GB.
    base = ROOT / "build/readme"
    base.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=base) as folder:
        first = [] if options.so else [opening(folder, size, fps)]
        join(first + [scene(folder, size, fps, item) for item in wanted], options.saida, options.crf)
    print(f"{options.saida}: {options.saida.stat().st_size / 1e6:.0f} MB")


if __name__ == "__main__":
    main()
