"""Baixa as gravações que faltam em `fontes/bibliotecas/`. Pode ser repetido: pula o que já existe.

Uso: tools/.venv/bin/python tools/sons/preparar.py

As demais gravações vêm da pesquisa de fontes (`fontes/sons/<instrumento>/fonte.json`).
"""

from __future__ import annotations

import concurrent.futures
import pathlib
import re
import subprocess
import sys
import urllib.parse
import urllib.request
import zipfile

from caminhos import BIBLIOTECAS, CELESTA, IOWA, VCSL_EXTRA

CABECALHO = {"User-Agent": "Mozilla/5.0"}
SITE_IOWA = "https://theremin.music.uiowa.edu/"
CELESTA_URL = "https://gitlab.com/echoparallax/a-sampled-celesta/-/raw/main/"

# Mono 24 bits/96 kHz é o microfone central, sem a diferença de fase do par afastado. O mono do violino, apesar
# do nome, traz 16 bits; por isso dele vem o par estéreo, e só um lado é usado.
IOWA_ZIPS = {
    "MISviolin2012.html": ["Violin.arco.stereo.2496.zip", "Violin.pizz.stereo.2496.zip"],
    "MISviola2012.html": ["Viola.arco.mono.2496.zip", "Viola.pizz.mono.2496.zip"],
    "MIScello2012.html": ["Cello.arco.mono.2496.zip", "Cello.pizz.mono.2496.zip"],
    "MISdoublebass2012.html": ["Bass.arco.mono.2496.zip"],
}
IOWA_AVULSOS = {
    "MISbells.html": r"bells\.plastic\.(pp|mf|ff)\.C[5-8].*aif$",
    "Misvibraphone.html": r"Vibraphone\.sustain.*aif$",
    "MISxylophone.html": r"xylophone\.hardrubber\.(pp|mf|ff).*aif$",
    "Mismarimba.html": r"Marimba\.yarn.*aif$",
    "MISFrenchhorn.html": r"Horn.*aiff$",
    "MIShandpercussion.html": r"(wb|triangle|clave\d|castanet\d|guiro).*aif$",
    "MIStambourines.html": r"aif$",
    "MIScymbals.html": r"(18orchcrash\.(germanic|viennese)|21ride\.stick\.normal)\.(pp|mf|ff)\.aif$",
}
VCSL_COMMIT = "c1ea7bcc3c7309650ab0da9d15c9cd1fbc4a4c7e"
VCSL = [
    r"Renaissance Organ/4'/RenOrgan_4foot_Room_(C4|G#4|C5|E5)_", r"Timpani 1/Hit/", r"Agogo Bells/Agogo_", r"Tambourine [12]/",
    r"Triangles/Triangle[136]_",
    r"Claves/Claves", r"Cowbells/", r"Clash Cymbals [12]/", r"Suspended Cymbal 1/susCymb1_hit", r"Bass Drum 1/",
    r"Bass Drum 2/bassdrum_hit",
    r"Snare Drum, Modern 1/Snare2_(HitSN|stick)", r"Woodblock/", r"Guiro", r"Suspended Cymbal 2/susCymb2_hit",
    r"Concert Toms|Tom [12]/Mallet",
]


def baixa(url: str, destino: pathlib.Path) -> None:
    if destino.exists():
        return
    destino.parent.mkdir(parents=True, exist_ok=True)
    parcial = destino.with_name(destino.name + ".part")
    pedido = urllib.request.Request(urllib.parse.quote(url, safe=":/%"), headers=CABECALHO)
    with urllib.request.urlopen(pedido, timeout=120) as resposta, open(parcial, "wb") as saida:
        while bloco := resposta.read(1 << 20):
            saida.write(bloco)
    parcial.rename(destino)
    print("baixou", destino.name, flush=True)


def links_iowa(pagina: str) -> list[str]:
    guardada = IOWA / "paginas" / pagina
    baixa(SITE_IOWA + pagina, guardada)
    return sorted(set(re.findall(r'href="([^"]+\.(?:aiff?|zip))"', guardada.read_text(errors="replace"), re.I)))


def extrai(pacote: pathlib.Path) -> None:
    """Põe os .aif do pacote em uma pasta só, sem confiar nos caminhos escritos dentro do zip."""
    pasta = IOWA / "cordas"
    pasta.mkdir(exist_ok=True)
    with zipfile.ZipFile(pacote) as z:
        for item in z.infolist():
            nome = pathlib.PurePosixPath(item.filename).name
            if not re.search(r"\.aiff?$", nome, re.I) or nome.startswith("._") or (pasta / nome).exists():
                continue
            (pasta / nome).write_bytes(z.read(item))


def lista_vcsl() -> list[str]:
    """Nomes na árvore do clone parcial que a pesquisa deixou: ele tem a lista toda, mas só parte dos arquivos."""
    arvore = subprocess.run(["git", "-C", str(BIBLIOTECAS / "VCSL"), "ls-tree", "-r", "-z", "--name-only", VCSL_COMMIT],
                            capture_output=True, text=True, check=True).stdout.split("\0")
    return [n for n in arvore if n.endswith(".wav") and any(re.search(p, n) for p in VCSL)]


def main() -> int:
    tarefas: list[tuple[str, pathlib.Path]] = []
    for pagina, padrao in IOWA_AVULSOS.items():
        tarefas += [(SITE_IOWA + l, IOWA / "avulsos" / l.split("/")[-1]) for l in links_iowa(pagina) if re.search(padrao, l)]
    for pagina, nomes in IOWA_ZIPS.items():
        tarefas += [(SITE_IOWA + l, IOWA / "zips" / l.split("/")[-1]) for l in links_iowa(pagina) if l.split("/")[-1] in nomes]
    tarefas += [(f"https://raw.githubusercontent.com/sgossner/VCSL/{VCSL_COMMIT}/{n}", VCSL_EXTRA / n.split("/")[-1]) for n in lista_vcsl()]
    tarefas += [(CELESTA_URL + n, CELESTA / n) for n in ("Celeste Samples Source - H4n Pro.wav", "LICENSE", "README.md")]
    falhas = 0
    with concurrent.futures.ThreadPoolExecutor(3) as fila:
        futuros = {fila.submit(baixa, *t): t for t in tarefas}
        for feito in concurrent.futures.as_completed(futuros):
            if erro := feito.exception():
                falhas += 1
                print("FALHOU", futuros[feito][0], erro, file=sys.stderr)
    for nomes in IOWA_ZIPS.values():
        for nome in nomes:
            if (IOWA / "zips" / nome).exists():
                extrai(IOWA / "zips" / nome)
    print(f"{len(tarefas)} arquivos, {falhas} falhas")
    return 1 if falhas else 0


if __name__ == "__main__":
    sys.exit(main())
