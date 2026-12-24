#!/usr/bin/env python3
"""Escreve nos dois README a lista de músicas, lida dos catálogos do próprio app.

Uso: tools/.venv/bin/python tools/readme/listas.py [--confere]

Troca o que está entre `<!-- musicas -->` e `<!-- /musicas -->`. Com `--confere`, só avisa se a lista escrita ficou velha.
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
CATALOGS = ROOT / "songs/src/main/assets/songs"
STYLES = ROOT / "theory/src/main/kotlin/app/ressoa/theory/compose"

GROUPS = [
    ("classicos", "Clássicos", "Classical"),
    ("natal", "Natal", "Christmas"),
    ("brasil-infantil", "Cantigas brasileiras", "Brazilian nursery songs"),
    ("brasil", "Clássicos do Brasil", "Brazilian classics"),
    ("mundo-infantil", "Infantis do mundo", "Nursery songs from around the world"),
    ("mundo", "Do mundo", "From around the world"),
]
WORDS = {
    "pt": {"original": "Eletrônicas originais", "version": "Clássicos em versão eletrônica", "track": "Música", "by": "Autoria",
           "year": "Ano", "style": "Estilo"},
    "en": {"original": "Electronic originals", "version": "Classics in electronic versions", "track": "Song", "by": "Composer", "year": "Year",
           "style": "Style"},
}


def words(value, language):
    return value if isinstance(value, str) else value[language]


def styles(language):
    """Os nomes que o app mostra. Um estilo que só existe em uma faixa já vem escrito por extenso no catálogo."""
    text = "\n".join(p.read_text(encoding="utf-8") for p in sorted(STYLES.glob("*Styles*.kt")))
    found = re.findall(r'"([a-z0-9-]+)",\s*"([A-Z0-9À-Ý][^"]*)",\s*"([A-Z0-9À-Ý][^"]*)"', text)
    return {id_: pt if language == "pt" else en for id_, pt, en in found}


def folded(title, count, header, rows):
    return ["<details>", f"<summary>{title} ({count})</summary>", "", *header, *rows, "", "</details>", ""]


def block(language):
    w = WORDS[language]
    songs = json.loads((CATALOGS / "catalogo.json").read_text(encoding="utf-8"))
    club = json.loads((CATALOGS / "eletronica.json").read_text(encoding="utf-8"))
    names = styles(language)
    out = []
    for category, pt, en in GROUPS:
        mine = [s for s in songs if s["category"] == category]
        rows = []
        for s in mine:
            by = words(s["composer"], language)
            if "country" in s:
                by += f", {words(s['country'], language)}"
            rows.append(f"| {words(s['title'], language)} | {by} | {words(s['year'], language)} |")
        header = [f"| {w['track']} | {w['by']} | {w['year']} |", "|---|---|---|"]
        out += folded(pt if language == "pt" else en, len(mine), header, rows)
    for title, mine in ((w["original"], [s for s in club if not s["source"]]), (w["version"], [s for s in club if s["source"]])):
        rows = [f"| {words(s['title'], language)} | {names.get(s['style'], s['style'])} | {s['bpm']} |" for s in mine]
        out += folded(title, len(mine), [f"| {w['track']} | {w['style']} | BPM |", "|---|---|---:|"], rows)
    missing = len(songs) - sum(s["category"] in {g[0] for g in GROUPS} for s in songs)
    if missing:
        raise SystemExit(f"{missing} músicas em uma categoria que o README não conhece")
    return "\n".join(out).rstrip() + "\n"


def main():
    old = False
    for name, language in (("README.md", "pt"), ("README.en.md", "en")):
        path = ROOT / name
        text = path.read_text(encoding="utf-8")
        fresh, count = re.subn(r"(?s)(<!-- musicas -->\n).*?(<!-- /musicas -->)", lambda m: m[1] + block(language) + m[2], text)
        if count != 1:
            raise SystemExit(f"{name}: faltam as marcas da lista de músicas")
        if fresh != text:
            old = True
            if "--confere" not in sys.argv:
                path.write_text(fresh, encoding="utf-8")
                print(f"{name}: lista atualizada")
    if old and "--confere" in sys.argv:
        raise SystemExit("a lista de músicas do README está velha: rode tools/readme/listas.py")


if __name__ == "__main__":
    main()
