"""Compara o tema de uma música em duas fontes independentes.

Uso:
    tools/.venv/bin/python tools/musicas/compara_tema.py fontes/musicas/<pasta>/fonte.json

O `fonte.json` traz um bloco "tema" com os lados "a" e "b":

    "tema": {
      "a": {"arquivo": "a.mxl", "parte": 0, "compassos": "1-8", "linha": "superior"},
      "b": {"arquivo": "b.krn", "parte": 1, "compassos": "1-8", "linha": "superior", "voz": "1"}
    }

"enfeites": true mantém as apojaturas de um .ly como notas; use só quando a outra fonte é um MIDI que também
as escreve assim.

A comparação ignora o tom (usa intervalos) e a escala de tempo da notação (um tema escrito em
colcheias em uma edição e em semínimas em outra é o mesmo tema). A duração de cada nota é medida
do seu começo até o começo da seguinte, porque edições diferem em staccatos e pausas curtas.
Saída: código 0 se intervalos e durações batem em 98% ou mais; código 1 se não batem.
"""

from __future__ import annotations

import json
import pathlib
import sys
from fractions import Fraction

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from partitura import Nota, carrega, melodia  # noqa: E402

MINIMO = 0.98
ESCALAS = [Fraction(1), Fraction(2), Fraction(1, 2), Fraction(4), Fraction(1, 4),
           Fraction(3), Fraction(1, 3), Fraction(3, 2), Fraction(2, 3)]
NOMES = ["Dó", "Dó#", "Ré", "Ré#", "Mi", "Fá", "Fá#", "Sol", "Sol#", "Lá", "Lá#", "Si"]


def passos(linha: list[Nota]) -> list[tuple[int, Fraction]]:
    """Cada passo é (intervalo até a próxima nota, tempo até a próxima nota)."""
    return [(b.altura - a.altura, b.inicio - a.inicio) for a, b in zip(linha, linha[1:])]


def alinha(a: list, b: list) -> tuple[int, list[tuple[int | None, int | None]]]:
    """Distância de edição e o alinhamento, para apontar onde as fontes discordam."""
    n, m = len(a), len(b)
    d = [[0] * (m + 1) for _ in range(n + 1)]
    for i in range(n + 1):
        d[i][0] = i
    for j in range(m + 1):
        d[0][j] = j
    for i in range(1, n + 1):
        for j in range(1, m + 1):
            d[i][j] = min(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + (a[i - 1] != b[j - 1]))
    pares, i, j = [], n, m
    while i or j:
        if i and j and d[i][j] == d[i - 1][j - 1] + (a[i - 1] != b[j - 1]):
            i, j = i - 1, j - 1
            pares.append((i, j))
        elif i and d[i][j] == d[i - 1][j] + 1:
            i -= 1
            pares.append((i, None))
        else:
            j -= 1
            pares.append((None, j))
    return d[n][m], pares[::-1]


def semelhanca(a: list, b: list) -> float:
    return 1.0 - alinha(a, b)[0] / max(len(a), len(b), 1)


def compara(la: list[Nota], lb: list[Nota]) -> dict:
    if len(la) < 8 or len(lb) < 8:
        raise ValueError(f"tema curto demais para comparar ({len(la)} e {len(lb)} notas; o mínimo é 8)")
    pa, pb = passos(la), passos(lb)
    escala = max(ESCALAS, key=lambda e: semelhanca([t for _, t in pa], [t * e for _, t in pb]))
    pb = [(i, t * escala) for i, t in pb]
    diferencas = []
    for i, j in alinha(pa, pb)[1]:
        x, y = (pa[i] if i is not None else None), (pb[j] if j is not None else None)
        if x == y:
            continue
        onde = lambda l, k: None if k is None else f"c.{l[k].compasso} {NOMES[l[k].altura % 12]}{l[k].altura // 12 - 2}"
        texto = lambda p: None if p is None else f"{p[0]:+d} semitons em {p[1]} tempo(s)"
        diferencas.append({"a": onde(la, i), "b": onde(lb, j), "passo_a": texto(x), "passo_b": texto(y)})
    return {
        "notas": [len(la), len(lb)],
        "intervalos": round(semelhanca([i for i, _ in pa], [i for i, _ in pb]), 4),
        "duracoes": round(semelhanca([t for _, t in pa], [t for _, t in pb]), 4),
        "escala_de_tempo": str(escala),
        "transposicao": lb[0].altura - la[0].altura,
        "diferencas": diferencas,
    }


def lado(pasta: pathlib.Path, d: dict) -> list[Nota]:
    return melodia(carrega(pasta / d["arquivo"], d.get("enfeites", False)), d.get("parte", 0), d.get("compassos"), d.get("linha", "superior"), d.get("voz"))


def confere(caminho: str | pathlib.Path) -> dict:
    p = pathlib.Path(caminho)
    tema = json.loads(p.read_text(encoding="utf-8"))["tema"]
    r = compara(lado(p.parent, tema["a"]), lado(p.parent, tema["b"]))
    r["aprovado"] = r["intervalos"] >= MINIMO and r["duracoes"] >= MINIMO
    return r


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    resultado = confere(sys.argv[1])
    print(json.dumps(resultado, ensure_ascii=False, indent=1))
    sys.exit(0 if resultado["aprovado"] else 1)
