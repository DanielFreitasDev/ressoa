"""Escreve nos catálogos o contorno do tema de cada música, que é o desenho dela na lista do app.

Uso: tools/.venv/bin/python tools/musicas/contorno.py
O gera.py chama sozinho; rode à mão depois de gerar as faixas eletrônicas, que vêm de outro gerador.
"""

from __future__ import annotations

import json
import pathlib

from arranjo import SAIDA

LISTAS = [SAIDA / "catalogo.json", SAIDA / "eletronica.json"]
SEMICOLCHEIA = 120
COMPASSOS = 8


def contorno(musica: dict) -> list[int]:
    """Início, duração e altura de cada nota dos primeiros compassos da melodia, em semicolcheias a partir da primeira nota."""
    faixas = musica["tracks"]
    faixa = next((f for f in faixas if f["role"] == "MELODY"), None) or next(f for f in faixas if f["role"] != "DRUMS")
    dados = faixa["notes"]
    notas = sorted((dados[i], -dados[i + 2], dados[i + 1]) for i in range(0, len(dados), 4))
    # O primeiro compasso pode ser só a anacruse; o segundo diz o tamanho de verdade.
    metro = (musica.get("meters") or [{"tick": 0, "beats": 4, "unit": 4}])[:2][-1]
    vista = metro["beats"] * 4 * 480 // metro["unit"] * COMPASSOS
    comeco = notas[0][0]
    linha: list[int] = []
    ultimo = None
    for tique, altura, duracao in notas:
        if tique >= comeco + vista:
            break
        inicio = round((tique - comeco) / SEMICOLCHEIA)
        # De um acorde na melodia, só a nota de cima; de um enfeite que cai na mesma casa, só a primeira.
        if inicio == ultimo:
            continue
        ultimo = inicio
        linha += [inicio, max(1, round(min(duracao, comeco + vista - tique) / SEMICOLCHEIA)), -altura]
    return linha


def grava(lista: pathlib.Path, linhas: list[dict]) -> None:
    # Um número por linha faria o arquivo ter milhares delas: cada contorno entra depois, em uma linha só, no lugar da marca.
    contornos = [contorno(json.loads((SAIDA / f"{linha['id']}.json").read_text(encoding="utf-8"))) for linha in linhas]
    texto = json.dumps([linha | {"outline": f"@{i}@"} for i, linha in enumerate(linhas)], ensure_ascii=False, indent=1)
    for i, valores in enumerate(contornos):
        texto = texto.replace(f'"@{i}@"', json.dumps(valores, separators=(",", ":")))
    lista.write_text(texto + "\n", encoding="utf-8")


if __name__ == "__main__":
    for arquivo in LISTAS:
        if arquivo.exists():
            grava(arquivo, json.loads(arquivo.read_text(encoding="utf-8")))
            print(arquivo.name)
