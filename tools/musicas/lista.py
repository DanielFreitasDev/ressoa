"""Escreve docs/MUSICAS.md: quem compôs cada música, de onde vieram as notas e o resultado da conferência.

Uso: tools/.venv/bin/python tools/musicas/lista.py

Lê os catálogos do app, `fontes/musicas/*/fonte.json` (fora do Git) e `tools/musicas/conferencias`. Rode de novo quando uma música
entrar, sair ou mudar de fonte; `teste_lista.py` acusa a lista velha.
"""

from __future__ import annotations

import json
import pathlib
import re
import sys
from collections import Counter

RAIZ = pathlib.Path(__file__).resolve().parents[2]
CATALOGOS = RAIZ / "songs/src/main/assets/songs"
FONTES = RAIZ / "fontes/musicas"
CONFERENCIAS = pathlib.Path(__file__).resolve().parent / "conferencias"
AUTORES = pathlib.Path(__file__).resolve().parent / "autores.json"
# Por número: qual versão da cantiga ficou no app, e por quê. Cantiga muda de região para região.
VERSOES = pathlib.Path(__file__).resolve().parent / "versoes.json"
# O que o leitor precisa saber sobre a autoria e que a conta de `protegidas` não vê.
RESSALVAS = {
    100: "Ressalva: a obra é livre pela autoria registrada, a de Matos Rodríguez, morto em 1948. Roberto Firpo, morto em 1969, dizia "
         "ter composto parte dela.",
}
ESTILOS = RAIZ / "theory/src/main/kotlin/app/ressoa/theory/compose"
SAIDA = RAIZ / "docs/MUSICAS.md"

GRUPOS = {"classicos": "Clássicos", "natal": "Natal", "brasil-infantil": "Cantigas brasileiras", "mundo-infantil": "Infantis do mundo",
          "brasil": "Clássicos do Brasil", "mundo": "Do mundo"}
EXCECOES = {
    "melodia": "{n} diferente{s} da partitura, de propósito",
    "tom": "o programa que confere o tom ouviu outro, e vale o da partitura",
    "andamento": "o fim não desacelera, de propósito",
    "final": "o fim foge da regra geral, de propósito",
    "cruzamento": "o acompanhamento passa por cima da melodia, de propósito",
}
# As fichas foram escritas por quem conferia; aqui viram texto para quem só lê.
TROCAS = [
    (r"\s*\(só o invólucro [^)]*\)", ""), (r"; só o (invólucro|envelope) .*$", ""), (r", envolvido em .*$", ""),
    (r"\bem <score>", "em partitura"), (r"<score[^>]*>", "de partitura"),
    (r"\bcc?\. ?(\d+)-(\d+)", r"compassos \1 a \2"), (r"\bcc?\. ?(\d+)", r"compasso \1"), (r"\bpp\. ?(\d+)-(\d+)", r"páginas \1 a \2"),
    (r"\bp\. ?(\d+)-(\d+)", r"páginas \1 a \2"), (r"\bp\. ?(\d+)", r"página \1"), (r"\ba fonte a\b", "a primeira fonte"),
    (r"\ba fonte b\b", "a segunda fonte"), (r"\bfonte b\b", "segunda fonte"), (r"\b(o|do|ao) detector\b", r"\1 programa"),
    (r"\bpor mim\b", "por este projeto"), (r"\bgerado aqui\b", "gerado por este projeto"), (r"\bperde 1/4\b", "perde um quarto de tempo"),
    (r"\s*;?\s*usar só (as notas da obra, que está em domínio público|para conferência|na conferência)", ""),
    (r"\s*;?\s*conferir antes de redistribuir o arquivo", ""), (r"\s*\(conferir\)", ""), (r"\s*\(ver repositório\)", ""),
]
LICENCAS = [
    (r"\bCC[- ]BY[- ]NC[- ]SA[- ](\d\.\d)", r"CC BY-NC-SA \1"), (r"\bCC[- ]BY[- ]SA[- ](\d\.\d)", r"CC BY-SA \1"),
    (r"\bCC-BY-SA\b", "CC BY-SA"), (r"\bCC-BY-(\d\.\d)", r"CC BY \1"), (r"\bCC0-1\.0\b", "CC0 1.0"),
    (r"^Public Domain$", "domínio público"),
]


def le(caminho: pathlib.Path):
    return json.loads(caminho.read_text(encoding="utf-8"))


def pt(texto) -> str:
    return texto["pt"] if isinstance(texto, dict) else texto


def claro(texto: str) -> str:
    for de, para in TROCAS:
        texto = re.sub(de, para, texto)
    return texto.strip()


def licenca(texto: str) -> str:
    for de, para in LICENCAS:
        texto = re.sub(de, para, texto)
    return claro(texto)


def catalogo(nome: str) -> list[dict]:
    return le(CATALOGOS / f"{nome}.json")


def fichas() -> dict[int, dict]:
    if not FONTES.is_dir():
        sys.exit(f"falta a pasta {FONTES}: ela guarda as partituras baixadas e fica fora do Git")
    return {f["numero"]: f for f in map(le, sorted(FONTES.glob("*/fonte.json")))}


def enderecos(fonte: str) -> list[str]:
    """Os endereços do campo `source` de uma música: identificam a obra mesmo quando o nome do acervo muda de grafia."""
    return [re.search(r" \((https?://.*)\)$", parte)[1] for parte in fonte.split("; conferida com ") if parte]


def ano(texto: str) -> int | None:
    numeros = re.findall(r"\d{4}", pt(texto))
    return int(numeros[-1]) if numeros else None


def protegidas(musicas: list[dict], hoje: int) -> list[str]:
    """Obras ainda protegidas no Brasil ou na União Europeia (70 anos depois da morte) ou nos Estados Unidos (95 da publicação)."""
    mortes, achadas = le(AUTORES), []
    for m in musicas:
        autor, publicada = pt(m["composer"]), ano(m["year"])
        if autor != "Tradicional":
            if autor not in mortes:
                achadas.append(f"{m['id']}: falta o ano da morte de {autor} em autores.json")
            elif mortes[autor] + 70 >= hoje:
                achadas.append(f"{m['id']}: {autor} morreu em {mortes[autor]}, livre a partir de {mortes[autor] + 71}")
        if publicada and publicada + 95 >= hoje:
            achadas.append(f"{m['id']}: publicada em {publicada}, livre nos Estados Unidos a partir de {publicada + 96}")
    return achadas


def link(texto: str, endereco: str) -> str:
    return f"[{texto}](<{endereco}>)"


def fonte(rotulo: str, f: dict) -> str:
    edicao = claro(f["edicao"]).rstrip(".")
    return f"- {rotulo}: {link(f['site'], f['url'])}. {edicao[0].upper()}{edicao[1:]}. Licença: {licenca(f['licenca'])}."


def porcento(x: float) -> str:
    return f"{100 * x:.1f}".rstrip("0").rstrip(".").replace(".", ",") + "%"


def resultado(r: dict) -> str:
    a, b = r["notas"]
    notas = f"{a} notas comparadas" if a == b else f"{a} notas em uma fonte e {b} na outra"
    if r["intervalos"] == r["duracoes"] == 1:
        igual = "melodia e ritmo iguais nas duas"
    else:
        igual = f"melodia {porcento(r['intervalos'])} e ritmo {porcento(r['duracoes'])} iguais"
    return f"- Tema: {notas}, {igual}. **{'Aprovada' if r['aprovado'] else 'PENDENTE'}.**"


def excecoes(id_: str) -> list[str]:
    linhas = []
    for (tipo, motivo), n in Counter((e["tipo"], e["motivo"]) for e in le(CONFERENCIAS / f"{id_}.json")["excecoes"]).items():
        nome = EXCECOES[tipo].format(n="1 nota" if n == 1 else f"{n} notas", s="" if n == 1 else "s")
        linhas.append(f"- Exceção: {nome}. Motivo: {claro(motivo)}.")
    return linhas


def bloco(m: dict, ficha: dict, versoes: dict[str, str]) -> list[str]:
    versao = versoes.get(str(m["numero"]))
    credito = ", ".join(x for x in (pt(m["composer"]), pt(m.get("country", "")), pt(m["year"])) if x)
    return [f"### {m['numero']}. {pt(m['title'])}", "", f"{credito}.", "", fonte("Partitura", ficha["a"]),
            fonte("Conferida com", ficha["b"]), resultado(ficha["resultado"]),
            *([f"- Versão: {versao}."] if versao else []), *excecoes(m["id"]),
            *([f"- {RESSALVAS[m['numero']]}"] if m["numero"] in RESSALVAS else []), ""]


def estilos() -> dict[str, str]:
    """Id e nome de cada estilo, lidos do próprio app."""
    texto = "\n".join(p.read_text(encoding="utf-8") for p in sorted(ESTILOS.glob("*Styles*.kt")))
    return dict(re.findall(r'"([a-z0-9-]+)",\s*"([A-Z0-9À-Ý][^"]*)",\s*"[A-Z0-9À-Ý][^"]*"', texto))


def tema_de(m: dict, musicas: list[dict]) -> dict | None:
    """A música do catálogo de onde veio o tema: as duas têm as mesmas fontes."""
    if not m["source"]:
        return None
    iguais = [c for c in musicas if enderecos(c["source"]) == enderecos(m["source"])]
    if len(iguais) != 1:
        raise ValueError(f"{m['id']}: {len(iguais)} músicas do catálogo com a mesma fonte")
    return iguais[0]


def eletronicas(lista: list[dict], musicas: list[dict]) -> list[str]:
    nomes = estilos()
    linhas = []
    for m in lista:
        tema = tema_de(m, musicas)
        origem = f"{pt(tema['title'])}, {pt(tema['composer'])} (nº {tema['numero']})" if tema else "original do app"
        linhas.append(f"| {m['numero']} | {pt(m['title'])} | {nomes.get(m['style'], m['style'])} | {m['bpm']} | {origem} |")
    originais = sum(not m["source"] for m in lista)
    texto = f"{originais} originais" + (f" e {len(lista) - originais} versões de músicas da lista acima" if originais < len(lista) else "")
    return ["## Eletrônicas", "", f"São {len(lista)}: {texto}. As originais foram compostas para o Ressoa em 2026; nas versões, o tema é o",
            "mesmo já conferido, e o arranjo é do app.", "",
            "| Nº | Música | Estilo | BPM | Tema |", "|---:|---|---|---:|---|", *linhas, ""]


def documento() -> str:
    musicas, prontas, versoes = catalogo("catalogo"), fichas(), le(VERSOES)
    aprovadas = sum(prontas[m["numero"]]["resultado"]["aprovado"] for m in musicas)
    linhas = [
        "# Músicas do Ressoa", "",
        "<!-- Gerado por tools/musicas/lista.py. Não edite à mão. -->", "",
        "As músicas desta lista são antigas ou populares e estão em domínio público. Das partituras o app só aproveita as notas, em um",
        "arranjo escrito para ele, e não distribui nenhuma delas.", "",
        "## Como cada uma foi conferida", "",
        "Um programa comparou o tema de duas fontes, nota por nota: a distância de uma nota à seguinte e o ritmo. O tom pode ser outro.",
        "Só entra no app a música em que as duas concordam em 98% ou mais. Uma exceção é um ponto em que o app foge da partitura ou de uma",
        "regra da conferência, sempre com o motivo. Cantiga muda de região para região: a linha “Versão” diz qual ficou no app e por quê.",
        "Os números que faltam são de músicas que não entraram.", "",
        f"**{aprovadas} de {len(musicas)} aprovadas.** Quem fez cada partitura e cada som está em [CREDITOS.md](CREDITOS.md).", "",
    ]
    for grupo, nome in GRUPOS.items():
        linhas += [f"## {nome}", ""]
        for m in musicas:
            if m["category"] == grupo:
                linhas += bloco(m, prontas[m["numero"]], versoes)
    return "\n".join(linhas + eletronicas(catalogo("eletronica"), musicas)).rstrip() + "\n"


if __name__ == "__main__":
    SAIDA.write_text(documento(), encoding="utf-8")
    print(f"{SAIDA.relative_to(RAIZ)}: {len(catalogo('catalogo'))} músicas e {len(catalogo('eletronica'))} eletrônicas")
