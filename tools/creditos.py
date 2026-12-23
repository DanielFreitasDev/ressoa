"""Escreve os créditos do Ressoa: docs/CREDITOS.md e o arquivo que a tela Créditos lê.

Uso, depois de trocar som, música, biblioteca ou fonte:

    tools/g.sh :app:listaBibliotecas --console=plain -q      # anota o que entra no APK em tools/creditos/bibliotecas.txt
    tools/.venv/bin/python tools/creditos.py

Os sons vêm de `samples/.../creditos.json`, as partituras de `fontes/musicas` (fora do Git) e as bibliotecas do cadastro de cada uma
(POM), que o Gradle já baixou. `tools/creditos/textos.json` guarda só o que nenhum arquivo diz: nomes, traduções e artigos lidos. Um som,
um acervo ou uma biblioteca que ele não conhece para o programa, para ninguém ficar sem crédito em silêncio.
"""

from __future__ import annotations

import json
import os
import pathlib
import re
import sys
import xml.etree.ElementTree as ET
from urllib.parse import unquote, urlparse

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent / "musicas"))
import lista  # noqa: E402

RAIZ = lista.RAIZ
PASTA = RAIZ / "tools/creditos"
GRAVACOES = RAIZ / "samples/src/main/assets/samples/creditos.json"
TOQUES = RAIZ / "songs/src/main/assets/tones"
APP = RAIZ / "feature/settings/src/main/assets/credits"
SAIDA_APP = APP / "credits.json"
SAIDA_TEXTO = RAIZ / "docs/CREDITOS.md"
DR_FLAC = RAIZ / "engine-android/src/main/cpp/third_party/dr_flac.h"
MOTOR = RAIZ / "app/build.gradle.kts"

LICENCAS = {
    "apache-2.0": ("Apache License 2.0", "https://www.apache.org/licenses/LICENSE-2.0"),
    "ofl-1.1": ("SIL Open Font License 1.1", "https://openfontlicense.org"),
    "dr-flac": ("Unlicense / MIT-0", "https://github.com/mackron/dr_libs"),
    "bsd-3-protobuf": ("BSD 3-Clause", "https://github.com/protocolbuffers/protobuf/blob/main/LICENSE"),
    "sqlite": ("Public domain", "https://sqlite.org/copyright.html"),
    "llvm": ("Apache License 2.0 with LLVM Exceptions", "https://llvm.org/LICENSE.txt"),
    "cc-by-3.0": ("CC BY 3.0", "https://creativecommons.org/licenses/by/3.0/"),
    "cc-by-4.0": ("CC BY 4.0", "https://creativecommons.org/licenses/by/4.0/"),
    "cc0-1.0": ("CC0 1.0", "https://creativecommons.org/publicdomain/zero/1.0/"),
}
# Como cada cadastro escreve o nome da mesma licença.
NOMES_DE_LICENCA = {
    "The Apache Software License, Version 2.0": "apache-2.0", "The Apache License, Version 2.0": "apache-2.0",
    "Apache License, Version 2.0": "apache-2.0", "Apache-2.0": "apache-2.0", "Apache 2.0": "apache-2.0",
    "The Oboe License": "apache-2.0", "BSD-3-Clause": "bsd-3-protobuf",
}


def textos() -> dict:
    return lista.le(PASTA / "textos.json")


def duas(texto) -> dict | str:
    """Texto nas duas línguas; o que é igual nas duas fica como texto simples, que é como o app lê."""
    return texto if isinstance(texto, str) or texto["pt"] != texto["en"] else texto["pt"]


# ---------- sons ----------

def gravacoes(t: dict) -> list[dict]:
    """Um crédito por acervo, na ordem de `textos.json`: primeiro as licenças que exigem o nome de quem gravou."""
    acervos: dict[str, list[dict]] = {}
    for c in lista.le(GRAVACOES):
        acervos.setdefault(c["biblioteca"], []).append(c)
    if set(acervos) != set(t["gravacoes"]):
        raise ValueError(f"acervos de som sem texto, ou texto sem acervo: {set(acervos) ^ set(t['gravacoes'])}")
    saida, ingles = [], t["instrumentos_em_ingles"]
    for nome, texto in t["gravacoes"].items():
        sons = acervos[nome]
        primeiro = sons[0]
        faltam = [n for n in texto["nomes"] if n not in primeiro["autor"]]
        if faltam or any((c["autor"], c["licenca"], c["url"]) != (primeiro["autor"], primeiro["licenca"], primeiro["url"]) for c in sons):
            raise ValueError(f"{nome}: autor, licença ou endereço não batem ({faltam})")
        licenca = t["licenca_das_gravacoes"][primeiro["licenca"]]
        saida.append({
            "names": texto["nomes"], **({"house": texto["casa"]} if "casa" in texto else {}), "library": nome, "url": primeiro["url"],
            **({"license": licenca} if isinstance(licenca, str) else {"terms": licenca}),
            "sounds": [{"id": c["id"], "name": duas({"pt": c["instrumento"], "en": ingles[c["instrumento"]]})} for c in sons],
        })
    return saida


def alteracoes() -> list[str]:
    """O que foi mudado nas gravações, que as licenças CC BY mandam dizer."""
    return list(dict.fromkeys(x for c in lista.le(GRAVACOES) for x in c["alteracoes"].split("; ")))


# ---------- partituras ----------

def endereco(url: str) -> str:
    u = urlparse(url)
    return u.netloc.replace("raw.githubusercontent.com", "github.com") + unquote(u.path)


def acervo(url: str, conhecidos: list[dict]) -> tuple[dict | str, str]:
    lugar = endereco(url)
    for a in conhecidos:
        if any(lugar == e or lugar.startswith(e + "/") for e in a["enderecos"]):
            return (duas({"pt": a["nome"], "en": a["ingles"]}) if "ingles" in a else a["nome"]), a["url"]
    if lugar.startswith("github.com/"):
        repositorio = "/".join(lugar.split("/")[1:3])
        return repositorio, f"https://github.com/{repositorio}"
    raise ValueError(f"acervo de partitura sem nome em textos.json: {url}")


def partituras(t: dict) -> list[dict]:
    """Os acervos usados, do que serviu a mais músicas ao que serviu a menos, com as licenças abertas que aparecem neles."""
    fichas, achados = lista.fichas(), {}
    for m in lista.catalogo("catalogo"):
        for f in (fichas[m["numero"]]["a"], fichas[m["numero"]]["b"]):
            nome, url = acervo(f["url"], t["acervos"])
            a = achados.setdefault(url, {"name": nome, "url": url, "songs": set(), "licenses": set()})
            a["songs"].add(m["numero"])
            a["licenses"].update(re.findall(r"CC BY(?:-NC)?(?:-SA)?(?: \d\.\d)?|CC0 1\.0", lista.licenca(f["licenca"])))
    ordem = sorted(achados.values(), key=lambda a: (-len(a["songs"]), lista.pt(a["name"]).casefold()))
    return [a | {"songs": sorted(a["songs"]), "licenses": sorted(a["licenses"])} for a in ordem]


# ---------- bibliotecas ----------

def pom(grupo: str, nome: str, versao: str) -> ET.Element:
    cache = pathlib.Path(os.environ.get("GRADLE_USER_HOME", pathlib.Path.home() / ".gradle")) / "caches/modules-2/files-2.1"
    achado = next((cache / grupo / nome / versao).glob("*/*.pom"), None)
    if not achado:
        sys.exit(f"o Gradle ainda não baixou {grupo}:{nome}:{versao}; rode tools/g.sh :app:listaBibliotecas")
    raiz = ET.fromstring(achado.read_text(encoding="utf-8"))
    for no in raiz.iter():
        no.tag = no.tag.rsplit("}", 1)[-1]
    return raiz


def cadastro(coordenada: str) -> dict:
    """Autores e licença de uma biblioteca; o que o cadastro dela não diz vem do cadastro de cima."""
    p = pom(*coordenada.split(":"))
    licencas = [x.findtext("name").strip() for x in p.findall("licenses/license")]
    autores = [x.strip() for d in p.findall("developers/developer") if (x := d.findtext("name") or d.findtext("organization"))]
    cima = p.find("parent")
    if cima is not None and not (licencas and autores):
        de_cima = cadastro(":".join(cima.findtext(k).strip() for k in ("groupId", "artifactId", "version")))
        licencas, autores = licencas or de_cima["licencas"], autores or de_cima["autores"]
    return {"licencas": licencas, "autores": autores}


def bibliotecas(t: dict) -> list[dict]:
    """Uma entrada por projeto e licença, com todas as peças dele que entram no APK."""
    saida = {}
    for coordenada in (PASTA / "bibliotecas.txt").read_text().split():
        projeto = next((p for p in t["projetos"] if any(coordenada.startswith((g + ":", g + ".")) for g in p["grupos"])), None)
        if not projeto:
            raise ValueError(f"biblioteca sem projeto em textos.json: {coordenada}")
        dados = cadastro(coordenada)
        licenca = [NOMES_DE_LICENCA[x] for x in dados["licencas"]]
        if len(licenca) != 1:
            raise ValueError(f"{coordenada}: esperava uma licença, achei {dados['licencas']}")
        autor = projeto.get("autor") or ", ".join(dict.fromkeys(dados["autores"]))
        if not autor:
            raise ValueError(f"{coordenada}: o cadastro não diz o autor")
        chave = (t["projetos"].index(projeto), licenca[0])
        b = saida.setdefault(chave, {"name": projeto["nome"], "author": autor, "license": licenca[0], "url": projeto["url"], "parts": []})
        b["parts"].append(coordenada)
    return [b for _, b in sorted(saida.items())] + nativas(t)


def nativas(t: dict) -> list[dict]:
    """O que entra em código nativo sem aparecer com nome próprio na lista do Gradle."""
    listadas = (PASTA / "bibliotecas.txt").read_text().split()
    versoes = {
        "dr_flac": re.search(r"dr_flac - (v[\d.]+)", DR_FLAC.read_text(encoding="utf-8"))[1],
        "libc++": "Android NDK " + re.search(r'ndkVersion = "([\d.]+)"', MOTOR.read_text(encoding="utf-8"))[1],
    }
    saida = []
    for n in t["nativas"]:
        # A versão anotada à mão vale só para a biblioteca de onde foi lida.
        if "dentro_de" in n and n["dentro_de"] not in listadas:
            raise ValueError(f"{n['name']}: confira a versão, porque {n['dentro_de']} saiu da lista do Gradle")
        versao = n.get("versao") or versoes[n["name"]]
        saida.append({k: n[k] for k in ("name", "author", "license", "url")} | {"parts": [f"{n['name']} {versao}"]})
    return saida


# ---------- saídas ----------

def app(t: dict) -> dict:
    partes = {"recordings": gravacoes(t), "scores": partituras(t),
              "references": [{"title": r["titulo"], "author": r["autor"], "place": r["onde"], "url": r["url"], "use": duas(r["para"])}
                             for r in t["referencias"]],
              "font": t["fonte"], "libraries": bibliotecas(t)}
    usadas = {x["license"] for x in (*partes["recordings"], *partes["libraries"], partes["font"]) if "license" in x}
    faltam = [i for i in usadas if not (APP / f"licenses/{i}.txt").is_file()]
    if faltam:
        raise ValueError(f"falta o texto das licenças {faltam} em {APP / 'licenses'}")
    return partes | {"licenses": [{"id": i, "name": n, "url": u} for i, (n, u) in LICENCAS.items() if i in usadas]}


def json_do_app(t: dict) -> str:
    dados = app(t)
    for s in dados["scores"]:
        s["songs"] = len(s["songs"])
    return json.dumps(dados, ensure_ascii=False, indent=1) + "\n"


def contagem(n: int, um: str, varios: str) -> str:
    return f"{n} {um if n == 1 else varios}"


def documento(t: dict) -> str:
    d, link = app(t), lista.link
    nomes = {x["id"]: link(x["name"], x["url"]) for x in d["licenses"]}
    versoes = sum(bool(m["source"]) for m in lista.catalogo("eletronica"))
    eletronicas = f"As {len(lista.catalogo('eletronica')) - versoes} eletrônicas originais"
    toques = len(list(TOQUES.glob("*.json"))) - 1    # menos o catálogo
    linhas = [
        "# Créditos", "", "<!-- Gerado por tools/creditos.py. Não edite à mão. -->", "",
        "Obrigado a quem gravou, transcreveu, estudou e programou o que o Ressoa usa. A mesma lista está no app, em Ajustes, Créditos.", "",
        "## Quem gravou os instrumentos", "",
        "O que foi feito nas gravações: " + "; ".join(alteracoes()) + ".", "",
    ]
    for g in d["recordings"]:
        licenca = nomes[g["license"]] if "license" in g else lista.pt(g["terms"]).lower()
        casa = f" {lista.pt(g['house'])}." if "house" in g else ""
        linhas += [f"### {', '.join(g['names'])}", "", f"{link(g['library'], g['url'])}.{casa} Licença: {licenca}.", "",
                   *(f"- {lista.pt(s['name'])} (`{s['id']}`)" for s in g["sounds"]), ""]
    linhas += [
        "Os outros timbres e baterias são sintetizados pelo próprio app.", "",
        "## Partituras", "",
        "As obras estão em domínio público. Destes acervos o app só aproveita as notas, em arranjo próprio, e não distribui nenhuma",
        "partitura. Quem fez cada edição, com o endereço e a licença dela, está em [MUSICAS.md](MUSICAS.md).", "",
        "| Acervo | Licenças abertas | Músicas |", "|---|---|---|",
        *(f"| {link(lista.pt(s['name']), s['url'])} | {', '.join(s['licenses']) or 'veja em MUSICAS.md'} | "
          f"{', '.join(map(str, s['songs']))} |" for s in d["scores"]), "",
        "Os números são os de MUSICAS.md, e cada música tem duas fontes.", "",
        "## Compostas para o app", "",
        f"{eletronicas} e os {toques} toques de celular nasceram no Ressoa e não usam nada de fora."
        + (f" Nas {versoes} versões\neletrônicas, o tema vem de músicas em domínio público do próprio catálogo, e o arranjo é do app."
           if versoes else ""), "",
        "## Baterias e levadas sintetizadas", "",
        "Nenhum som veio destes textos. Eles ensinaram como as máquinas e os ritmos funcionam.", "",
        *(f"- {lista.pt(r['use'])}: {link(r['title'], r['url'])}, {r['author']}. {r['place']}." for r in d["references"]), "",
        "## Letra", "", f"{link(d['font']['name'], d['font']['url'])}, {d['font']['author']}. Licença: {nomes[d['font']['license']]}.", "",
        "## Bibliotecas", "",
        "Tudo o que entra no APK. O texto completo das licenças está no app e em `feature/settings/src/main/assets/credits/licenses`.", "",
    ]
    for b in d["libraries"]:
        pagina = link(re.sub("^https?://", "", b["url"]).rstrip("/"), b["url"])
        linhas += [f"### {b['name']}", "", f"{b['author'].rstrip('.')}. {pagina}. Licença: {nomes[b['license']]}.", "",
                   *(f"- `{p}`" for p in b["parts"]), ""]
    return "\n".join(linhas).rstrip() + "\n"


if __name__ == "__main__":
    texto = textos()
    SAIDA_APP.write_text(json_do_app(texto), encoding="utf-8")
    SAIDA_TEXTO.write_text(documento(texto), encoding="utf-8")
    print(f"{SAIDA_TEXTO.relative_to(RAIZ)} e {SAIDA_APP.relative_to(RAIZ)}")
