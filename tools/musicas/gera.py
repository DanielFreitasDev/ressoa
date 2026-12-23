"""Gera as músicas a partir dos scripts em arranjos/ e atualiza o catálogo.

Uso: tools/.venv/bin/python tools/musicas/gera.py [número ou id ...] [--valida]
Cada script arranjos/<nnn>_<id>.py tem uma função monta() que devolve um Arranjo.
"""

from __future__ import annotations

import importlib.util
import json
import pathlib
import sys

AQUI = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
import contorno  # noqa: E402
import valida  # noqa: E402
from arranjo import MISTURA, MISTURAS, SAIDA  # noqa: E402

CATALOGO = SAIDA / "catalogo.json"


def scripts(pedidos: list[str]) -> list[pathlib.Path]:
    todos = sorted((AQUI / "arranjos").glob("[0-9][0-9][0-9]_*.py"))
    if not pedidos:
        return todos
    achados = [p for p in todos if any(x.zfill(3) == p.stem[:3] or x.replace("-", "_") == p.stem[4:] for x in pedidos)]
    if len(achados) < len(pedidos):
        sys.exit(f"não achei script para todos os pedidos {pedidos}; achei {[p.stem for p in achados]}")
    return achados


def monta(script: pathlib.Path):
    espec = importlib.util.spec_from_file_location(f"arranjo_{script.stem}", script)
    modulo = importlib.util.module_from_spec(espec)
    espec.loader.exec_module(modulo)
    return modulo.monta()


def grava_misturas() -> None:
    """Uma faixa por linha, como o estúdio escreve."""
    musicas = [
        f"  {json.dumps(id_)}: {{\n" + ",\n".join(f"    {json.dumps(n, ensure_ascii=False)}: {json.dumps(v)}" for n, v in faixas.items()) + "\n  }"
        for id_, faixas in sorted(MISTURAS.items())
    ]
    MISTURA.write_text("{\n" + ",\n".join(musicas) + "\n}\n", encoding="utf-8")


def main(argumentos: list[str]) -> int:
    pedidos = [a for a in argumentos if not a.startswith("--")]
    linhas = {x["id"]: x for x in json.loads(CATALOGO.read_text(encoding="utf-8"))} if CATALOGO.exists() else {}
    feitas = []
    for script in scripts(pedidos):
        a = monta(script)
        destino = a.salva()
        m = valida.Musica(json.loads(destino.read_text(encoding="utf-8")))
        tonica, menor = a.tons[0][1]
        linhas[a.id] = a.ficha() | {"seconds": round(m.segundos(m.fim)), "key": {"tonic": tonica, "minor": menor}}
        feitas.append(a.id)
        print(f"{destino.name}: {destino.stat().st_size / 1024:.0f} KB, {m.segundos(m.fim):.0f} s")
    contorno.grava(CATALOGO, sorted(linhas.values(), key=lambda x: x["numero"]))
    grava_misturas()
    return valida.main(feitas) if "--valida" in argumentos else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
