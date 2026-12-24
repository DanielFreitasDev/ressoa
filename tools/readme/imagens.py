#!/usr/bin/env python3
"""Refaz as imagens do README com o próprio app: a capa, a animação da placa, os 12 efeitos e a galeria.

Uso: tools/.venv/bin/python tools/readme/imagens.py capa | placa | efeitos [id ...] | galeria <pasta do passeio> | blocos

A capa, a placa e os efeitos saem do laboratório, que toca o motor de som de verdade. A galeria usa as fotos que `tools/passeio.py` tira do
app no emulador. `blocos` reescreve a galeria e a tabela de efeitos nos dois README. Com `SEM_BUILD=1`, o laboratório não compila de novo.
"""
import os
import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "docs/imagens"
TOOLS = ROOT / "tools/readme"
THEMES = {"dark": "escuro", "light": "claro"}
SIDE = 640

# De cada efeito: os nomes, o que ele desenha e, para o escuro e para o claro, a música, de onde ela parte e o segundo do quadro. Os
# instantes foram escolhidos olhando o efeito andar. Os de Notas e os Fogos foram compostos para o palco em pé, e a imagem é um recorte.
EFFECTS = [
    ("plate", "Placa", "Plate", "Grãos que correm para as linhas paradas da figura do som",
     "Grains that run to the still lines of the sound's figure", False, ("zaratustra", 44, 9), ("zaratustra", 44, 9)),
    ("scope", "Osciloscópio", "Oscilloscope", "A onda real, com um rastro que some aos poucos",
     "The real wave, with a trail that slowly fades", False, ("zaratustra", 44, 5.5), ("ea17-cidade-acesa", 51.7, 3.8)),
    ("water", "Água", "Water", "Anéis que se cruzam, mais juntos no agudo",
     "Rings that cross each other, closer together in the treble", False, ("ea17-cidade-acesa", 51.7, 4.5), ("zaratustra", 44, 5.5)),
    ("speaker", "Alto-falante", "Speaker", "O cone em câmera lenta, com a poeira pulando no grave",
     "The cone in slow motion, with dust jumping on the bass", False, ("ea09-olho-da-mata", 61, 5.3), ("ea17-cidade-acesa", 51.7, 3.6)),
    ("lissajous", "Lissajous", "Lissajous", "A figura que duas notas formam juntas",
     "The figure two notes draw together", True, ("ea17-cidade-acesa", 50, 9), ("quinta-sinfonia", 30, 9)),
    ("strings", "Cordas", "Strings", "Cordas vibrando com os harmônicos de cada nota",
     "Strings vibrating with the harmonics of each note", True, ("samba-lele", 28, 7.5), ("samba-lele", 28, 7.5)),
    ("shapes", "Formas", "Shapes", "Cada nota nasce, sustenta e se dissolve como um sólido",
     "Each note is born, holds and dissolves as a solid", True, ("ea12-estadio-vazio", 43, 7), ("ea12-estadio-vazio", 43, 7)),
    ("river", "Rio de notas", "Note river", "As notas chegam até a linha do agora",
     "The notes arrive at the line of now", False, ("valquirias", 40, 10), ("ea12-estadio-vazio", 40, 10)),
    ("aurora", "Aurora", "Aurora", "Cortinas de luz com a cor do acorde",
     "Curtains of light in the colour of the chord", False, ("valquirias", 40, 7), ("valquirias", 40, 7)),
    ("dunes", "Dunas", "Dunes", "O espectro vira areia soprada pelo ritmo",
     "The spectrum becomes sand blown by the rhythm", False, ("valquirias", 40, 10), ("ea12-estadio-vazio", 40, 10)),
    ("constellation", "Constelação", "Constellation", "A melodia liga estrelas e deixa um retrato da música",
     "The melody links stars and leaves a portrait of the song", False, ("ea12-estadio-vazio", 40, 5.15), ("ea12-estadio-vazio", 40, 6)),
    ("fireworks", "Fogos", "Fireworks", "Um fogo de artifício para cada nota",
     "A firework for each note", True, ("ea12-estadio-vazio", 43, 7), ("ea12-estadio-vazio", 43, 7)),
]
SQUARE = ["--size", "1440x1440", "--focus", "0,0,1440,1440", "--covered", "0,0,0,0"]
STANDING = ["--size", "1440x3120", "--focus", "0,140,1440,1580", "--covered", "0,1580,1440,3120"]

# Cada fileira da galeria: o nome do arquivo, o título e as fotos do passeio.
GALLERY = [
    ("frequencia", "Frequência", "Frequency",
     ["frequencia-escuro", "frequencia-claro", "frequencia-misturar-escuro", "frequencia-brincadeiras-claro"]),
    ("notas", "Notas", "Notes", ["notas-teclado-claro", "notas-grade-escuro", "notas-teremim-claro", "notas-bateria-escuro"]),
    ("criar", "Criar", "Create", ["criar-compor-escuro", "criar-camadas-claro", "editor-escuro", "fabrica-claro"]),
    ("musicas", "Músicas", "Songs", ["musicas-claro", "musicas-tocador-escuro", "musicas-junto-claro", "musicas-eletronica-escuro"]),
    ("resto", "Brincar, efeitos e compartilhar", "Play, effects and sharing",
     ["brincar-fogos-escuro", "brincar-bichos-claro", "efeitos-escuro", "compartilhar-claro"]),
]

# A escala que a placa toca na animação: cada figura fica o bastante para a areia se arrumar.
MELODY = [98, 147, 220, 330, 98]
HOLD = 1.7


def lab(folder, *arguments):
    """Desenha no laboratório. A primeira vez compila; as outras aproveitam."""
    subprocess.run(["bash", str(ROOT / "tools/lab.sh"), *map(str, arguments), "--out", str(folder)], check=True, stdout=subprocess.DEVNULL)
    os.environ["SEM_BUILD"] = "1"


def run(tool, *arguments):
    subprocess.run([sys.executable, str(TOOLS / tool), *map(str, arguments)], check=True)


def frame(folder, theme):
    """O único quadro que o laboratório guardou para o tema."""
    found = sorted(Path(folder).glob(f"*{theme}*.png"))
    if len(found) != 1:
        raise SystemExit(f"esperava um quadro no tema {theme}, e achei {len(found)}")
    return found[0]


def cover(folder):
    lab(folder, "--effect", "plate", "--theme", "dark,light", "--size", "2400x960", "--density", 3.2,
        "--script", "0 hz 110; 0.2 play", "--covered", "480,230,1920,730", "--at", 7, "--png", 1)
    for theme, name in THEMES.items():
        light = ["--claro"] if theme == "light" else []
        run("capa.py", frame(folder, theme), OUT / f"capa-{name}.webp", *light)


def plate(folder):
    script = "; ".join([f"0 hz {MELODY[0]}", "0.2 play", *(f"{(i + 1) * HOLD:.1f} hz {hz}" for i, hz in enumerate(MELODY[1:]))])
    end = len(MELODY) * HOLD
    lab(folder, "--effect", "plate", "--theme", "dark", "--size", "1080x1080", "--density", 2.6, "--script", script,
        "--at", end, "--png", 0, "--video", 1)
    video = next(Path(folder).glob("*.mp4"))
    run("animacao.py", video, OUT / "placa.webp", "--de", 0.6, "--ate", end, "--largura", 360, "--fps", 15, "--limite", 4.5)


def effects(folder, wanted):
    for id_, *_, standing, dark, light in EFFECTS:
        if wanted and id_ not in wanted:
            continue
        for theme, (song, start, at) in {"dark": dark, "light": light}.items():
            name = THEMES[theme]
            place = Path(folder) / f"{id_}-{theme}"
            place.mkdir()
            lab(place, "--effect", id_, "--theme", theme, *(STANDING if standing else SQUARE), "--song", song, "--from", start, "--at", at,
                "--png", 1)
            image = Image.open(frame(place, theme)).convert("RGB")
            if standing:
                image = image.crop((0, 140, 1440, 1580))
            image = image.resize((SIDE, SIDE), Image.LANCZOS)
            target = OUT / f"efeitos/{id_}-{name}.webp"
            target.parent.mkdir(parents=True, exist_ok=True)
            image.save(target, "WEBP", quality=86, method=6)
            print(f"{target}: {target.stat().st_size // 1024} KB")


def gallery(photos):
    for name, _, _, shots in GALLERY:
        files = [photos / f"{shot}.png" for shot in shots]
        lost = [f.name for f in files if not f.is_file()]
        if lost:
            raise SystemExit(f"faltam fotos do passeio: {', '.join(lost)}")
        run("moldura.py", OUT / f"galeria/{name}.webp", *files)
        # Quem lê no celular vê duas por fileira: com quatro, cada tela teria um centímetro.
        run("moldura.py", OUT / f"galeria/{name}-celular.webp", *files, "--colunas", 2, "--altura", 900)


def effects_block(language):
    """Três por fileira, com letra pequena, para as três caberem na tela do celular. Cada leitor vê a imagem no tema em que está lendo."""
    pt = language == "pt"
    cells = []
    for id_, name_pt, name_en, text_pt, text_en, *_ in EFFECTS:
        name, text = (name_pt, text_pt) if pt else (name_en, text_en)
        cells.append(
            f'<td align="center" valign="top" width="33%"><picture><source media="(prefers-color-scheme: dark)" '
            f'srcset="docs/imagens/efeitos/{id_}-escuro.webp"><img src="docs/imagens/efeitos/{id_}-claro.webp" alt="{name}"></picture><br>'
            f"<b><sub>{name}</sub></b><br><sub>{text}</sub></td>",
        )
    rows = [["<tr>", *cells[i:i + 3], "</tr>"] for i in range(0, len(cells), 3)]
    return "\n".join(["<table>", *(line for row in rows for line in row), "</table>"]) + "\n"


def gallery_block(language):
    pt = language == "pt"
    lines = []
    for name, title_pt, title_en, _ in GALLERY:
        title = title_pt if pt else title_en
        alt = f"Quatro telas do app: {title}" if pt else f"Four screens of the app: {title}"
        image = (f'<picture><source media="(max-width: 767px)" srcset="docs/imagens/galeria/{name}-celular.webp">'
                 f'<img src="docs/imagens/galeria/{name}.webp" alt="{alt}" width="100%"></picture>')
        lines += [f"**{title}**", "", f'<p align="center">{image}</p>', ""]
    return "\n".join(lines).rstrip() + "\n"


def blocks():
    for file, language in (("README.md", "pt"), ("README.en.md", "en")):
        path = ROOT / file
        text = path.read_text(encoding="utf-8")
        for mark, block in (("galeria", gallery_block(language)), ("efeitos", effects_block(language))):
            text, count = re.subn(rf"(?s)(<!-- {mark} -->\n).*?(<!-- /{mark} -->)", lambda m, b=block: m[1] + b + m[2], text)
            if count != 1:
                raise SystemExit(f"{file}: faltam as marcas de {mark}")
        path.write_text(text, encoding="utf-8")
        print(f"{file}: galeria e efeitos atualizados")


def main():
    wanted = sys.argv[1:]
    if not wanted:
        raise SystemExit(__doc__)
    what, rest = wanted[0], wanted[1:]
    # No disco, e não em /tmp: um vídeo do laboratório tem centenas de MB.
    base = ROOT / "build/readme"
    base.mkdir(parents=True, exist_ok=True)
    folder = tempfile.mkdtemp(dir=base)
    try:
        if what == "capa":
            cover(folder)
        elif what == "placa":
            plate(folder)
        elif what == "efeitos":
            effects(folder, rest)
        elif what == "galeria" and rest:
            gallery(Path(rest[0]))
        elif what == "blocos":
            blocks()
        else:
            raise SystemExit(__doc__)
    finally:
        shutil.rmtree(folder)


if __name__ == "__main__":
    main()
