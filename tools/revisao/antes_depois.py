#!/usr/bin/env python3
"""Monta o antes e depois de uma revisão visual: em cima como estava, embaixo como ficou.

Uso: tools/.venv/bin/python tools/revisao/antes_depois.py saida.webp antes.png depois.png [antes.png depois.png ...] [--largura 1600]
     [--recorte 0.52] [--lado]

Cada par vira duas linhas da mesma imagem. Com `--lado`, feito para capturas em pé, todos ficam em uma linha só. As folhas do laboratório
trazem a área coberta pelos controles embaixo: `--recorte` guarda só a fração de cima, que é o palco. Uma folha com vários instantes continua
inteira na largura, para os dois lados mostrarem os mesmos segundos.
"""
import argparse
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

FUNDO = (42, 46, 51)
LETRA = (236, 231, 220)
MARGEM = 10
FAIXA = 26


def letra(tamanho: int) -> ImageFont.ImageFont:
    for nome in ("Roboto-Regular.ttf", "DejaVuSans.ttf"):
        try:
            return ImageFont.truetype(nome, tamanho)
        except OSError:
            continue
    return ImageFont.load_default(tamanho)


def folha(caminho: Path, largura: int, recorte: float) -> Image.Image:
    imagem = Image.open(caminho).convert("RGB")
    imagem = imagem.crop((0, 0, imagem.width, max(1, round(imagem.height * recorte))))
    return imagem.resize((largura, max(1, round(imagem.height * largura / imagem.width))), Image.LANCZOS)


def monta(pares: list[tuple[Path, Path]], largura: int, recorte: float) -> Image.Image:
    linhas = []
    for antes, depois in pares:
        linhas += [("antes", folha(antes, largura, recorte)), ("depois", folha(depois, largura, recorte))]
    altura = MARGEM + sum(FAIXA + imagem.height + MARGEM for _, imagem in linhas)
    tela = Image.new("RGB", (largura + 2 * MARGEM, altura), FUNDO)
    desenho, fonte, y = ImageDraw.Draw(tela), letra(16), MARGEM
    for nome, imagem in linhas:
        desenho.text((MARGEM, y + 2), nome, fill=LETRA, font=fonte)
        tela.paste(imagem, (MARGEM, y + FAIXA))
        y += FAIXA + imagem.height + MARGEM
    return tela


def monta_lado(pares: list[tuple[Path, Path]], largura: int, recorte: float) -> Image.Image:
    cada = (largura - MARGEM * (3 * len(pares) - 2)) // (2 * len(pares))
    colunas = [(nome, folha(caminho, cada, recorte)) for par in pares for nome, caminho in zip(("antes", "depois"), par)]
    altura = MARGEM + FAIXA + max(imagem.height for _, imagem in colunas) + MARGEM
    tela = Image.new("RGB", (largura + 2 * MARGEM, altura), FUNDO)
    desenho, fonte, x = ImageDraw.Draw(tela), letra(16), MARGEM
    for i, (nome, imagem) in enumerate(colunas):
        desenho.text((x, MARGEM + 2), nome, fill=LETRA, font=fonte)
        tela.paste(imagem, (x, MARGEM + FAIXA))
        # O vão maior separa um par do outro.
        x += cada + (MARGEM if i % 2 == 0 else 2 * MARGEM)
    return tela


def main() -> int:
    pedido = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    pedido.add_argument("saida", type=Path)
    pedido.add_argument("folhas", type=Path, nargs="+")
    pedido.add_argument("--largura", type=int, default=1600)
    pedido.add_argument("--recorte", type=float, default=1.0)
    pedido.add_argument("--lado", action="store_true")
    p = pedido.parse_args()
    if len(p.folhas) % 2:
        pedido.error("as folhas vêm em pares: antes e depois")
    tela = (monta_lado if p.lado else monta)(list(zip(p.folhas[::2], p.folhas[1::2])), p.largura, p.recorte)
    p.saida.parent.mkdir(parents=True, exist_ok=True)
    tela.save(p.saida, quality=82, method=6)
    print(f"{p.saida} {tela.width} x {tela.height}, {p.saida.stat().st_size / 1e3:.0f} KB")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
