"""Confere os instrumentos e os conjuntos de bateria prontos. Sai com código 1 se algo reprovar.

Uso: tools/.venv/bin/python tools/sons/valida.py [id ...] [--detalhes]

A afinação é medida por um método diferente do usado para montar. As medidas do loop comparam a emenda com
o que já acontece dentro da própria volta: uma emenda é inaudível quando muda menos do que a nota muda sozinha.
"""

from __future__ import annotations

import argparse
import concurrent.futures
import json
import pathlib
import re
import sys

from caminhos import CACHE, REPO, SAIDA  # antes do numpy: limita as threads de cada processo

import numpy as np
import soundfile as sf

import comum
import laco
from comum import ALVO_LUFS, TAXA, db
from conjuntos import CONJUNTOS
from instrumentos import POR_ID

TIMBRES = REPO / "theory/src/main/kotlin/app/ressoa/theory/Timbres.kt"
SEM_FONTE = {"music-box": "nenhuma gravação de licença aberta pôde ser baixada sem cadastro ou captcha"}

CENTS = 5.0            # menor diferença que um ouvido treinado nota em notas isoladas
VOLUME = 1.0           # LU
PICO = -1.0            # dBTP
SILENCIO_MS = 3.0
CONTINUA = -80.0       # dBFS
LOOP_MINIMO = 1.0      # segundos
CAUDA_DB = -60.0       # nível do fim de uma nota que morre sozinha
RUIDO_DB = -40.0       # ruído da sala em relação à nota, depois do ganho
MEGA = {"piano": 55.0}
MEGA_COMUM, MEGA_KIT, MEGA_TOTAL, MEGA_ARQUIVO = 8.0, 12.0, 230.0, 100.0


def esperados() -> dict[str, tuple[int, int, str]]:
    texto = TIMBRES.read_text()
    achados = re.findall(r'real\("([\w-]+)",.*?TimbreFamily\.\w+, (\d+), (\d+)(, sustains = false)?\)', texto)
    return {i: (int(a), int(b), "decay" if s else "sustain") for i, a, b, s in achados}


def pecas_validas() -> set[int]:
    return {int(n) for n in re.findall(r'^    [A-Z_]+\((\d+), "', TIMBRES.read_text(), re.M)}


def le(pasta: pathlib.Path, item: dict, problemas: list[str]) -> np.ndarray:
    arquivo = pasta / item["file"]
    info = sf.info(arquivo)
    if (info.samplerate, info.subtype, info.format) != (TAXA, "PCM_24", "FLAC"):
        problemas.append(f"{item['file']}: formato {info.samplerate}/{info.subtype}")
    if (info.frames, info.channels) != (item["frames"], item["channels"]):
        problemas.append(f"{item['file']}: quadros ou canais diferentes do mapa")
    x, _ = sf.read(arquivo, dtype="float64", always_2d=True)
    return x


def silencio_inicial(x: np.ndarray) -> float:
    """Milissegundos até o som passar de 45 dB abaixo do pico."""
    m = np.abs(x).max(axis=1)
    return float(np.argmax(m > m.max() * 10 ** (-45 / 20)) / TAXA * 1000)


def cobertura(zonas: list[dict], baixa: int, alta: int) -> list[str]:
    conta = np.zeros((128, 128), int)
    for z in zonas:
        conta[z["low"]:z["high"] + 1, z["velLow"]:z["velHigh"] + 1] += 1
    parte = conta[baixa:alta + 1, 1:128]
    erros = []
    if (parte == 0).any():
        erros.append(f"{int((parte == 0).any(axis=1).sum())} notas com buraco")
    if (conta > 1).any():
        erros.append("zonas sobrepostas")
    return erros


def desvio(x: np.ndarray, z: dict, altura: tuple[str, float]) -> float:
    if "loopStart" in z:
        t = laco.desenrola(x, z["loopStart"], z["loopEnd"], 2)[z["loopStart"]:, 0]
    else:
        t = comum.trecho_da_altura(x, altura[0])
    modo, razao = altura
    nota = z["root"]
    medido = {"harmonico": lambda: comum.desvio_nsdf(t, nota), "dupla": lambda: comum.desvio_palheta(t, nota),
              "corda": lambda: comum.desvio_corda(t, nota), "pizzicato": lambda: comum.desvio_dedilhado(t, nota),
              "tambor": lambda: comum.desvio_tambor(t, nota),
              "parcial": lambda: comum.desvio_fase(t, nota, razao)}[modo]()
    return medido - z["cents"]


def confere_instrumento(id_: str) -> tuple[dict, list[str]]:
    pasta = SAIDA / id_
    mapa = json.loads((pasta / "map.json").read_text())
    ins = POR_ID[id_]
    baixa, alta, tipo = esperados()[id_]
    zonas, erros = mapa["zones"], []
    if mapa["id"] != id_ or mapa["kind"] != tipo or ins.faixa != (baixa, alta):
        erros.append("id, tipo ou faixa diferente de Timbres.kt")
    erros += cobertura(zonas, baixa, alta)
    sobra = {a.name for a in pasta.iterdir()} - {z["file"] for z in zonas} - {"map.json"}
    if sobra:
        erros.append(f"arquivos sem uso: {sorted(sobra)}")
    ficha = CACHE / "medidas" / f"{id_}.json"
    ruidos = json.loads(ficha.read_text()) if ficha.exists() else {}
    linhas = []
    raizes = {k: sorted(z["root"] for z in zonas if z["velLow"] <= k <= z["velHigh"]) for k in {z["velLow"] for z in zonas}}
    for z in zonas:
        x = le(pasta, z, erros)
        nome = z["file"]
        ponta = z["root"] in (raizes[z["velLow"]][0], raizes[z["velLow"]][-1])
        estica = max(z["root"] - z["low"], z["high"] - z["root"])
        limite = ins.alcance_ponta if ponta else 3
        if estica > limite and not ins.excecao:
            erros.append(f"{nome}: estica {estica} semitons")
        volume = comum.lufs_janela(x, ins.janela) + z["gainDb"] + mapa["gainDb"]
        if abs(volume - ALVO_LUFS) > VOLUME:
            erros.append(f"{nome}: volume {volume:.1f} LUFS")
        pico = comum.pico_verdadeiro(x)
        if pico > PICO:
            erros.append(f"{nome}: pico {pico:.1f}")
        calado = silencio_inicial(x)
        if calado > SILENCIO_MS:
            erros.append(f"{nome}: {calado:.1f} ms de silêncio no começo")
        # a janela evita que uma nota grave cortada no meio do ciclo pareça corrente contínua
        if db(np.abs((x * np.hanning(len(x))[:, None]).mean(axis=0)).max() * 2) > CONTINUA:
            erros.append(f"{nome}: corrente contínua")
        cents = 0.0
        if ins.altura:
            try:
                cents = desvio(x, z, ins.altura)
            except ValueError as erro:
                erros.append(f"{nome}: {erro}")
            if abs(cents) > CENTS:
                erros.append(f"{nome}: afinação {cents:+.1f} cents")
        linha = {"file": nome, "cents": cents, "volume": volume, "pico": pico, "silencio": calado, "estica": estica, "seg": len(x) / TAXA,
                 "ruido": ruidos.get(nome, float("nan"))}
        if linha["ruido"] > RUIDO_DB:
            erros.append(f"{nome}: ruído da sala {linha['ruido']:.0f} dB")
        if tipo == "sustain":
            a, b = z.get("loopStart", 0), z.get("loopEnd", 0)
            if not 0 < a < b <= len(x) or b - a < LOOP_MINIMO * TAXA:
                erros.append(f"{nome}: loop ausente ou curto")
                continue
            m = laco.mede(x, a, b)
            linha |= {"degrau": m.nivel_db, "brilho": m.brilho_db, "timbre": m.timbre_db, "estalo": m.estalo, "respira": m.respiracao_db,
                      "solavanco": m.solavanco_db, "volta": (b - a) / TAXA,
                      "degrau_nat": m.nivel_natural, "brilho_nat": m.brilho_natural}
            erros += [f"{nome}: {item} na emenda {v:.1f}, limite {maximo:.1f}" for item, (v, maximo) in m.limites().items() if v > maximo]
        else:
            e = db(comum.envelope(x, 0.02, 0.005))
            linha["cauda"] = float(e[-4:].mean() - e.max())
            if linha["cauda"] > CAUDA_DB:
                erros.append(f"{nome}: termina a {linha['cauda']:.0f} dB")
        linhas.append(linha)
    # a mesma tecla tocada mais forte deveria soar mais brilhante. É aviso, e não erro: duas formas razoáveis de medir
    # o centro do espectro diferem em até 2 semitons, então perto de zero o sinal não prova nada
    brilhos = {}
    for z in zonas:
        x, _ = sf.read(pasta / z["file"], always_2d=True)
        for tecla in range(max(baixa, z["low"]), min(alta, z["high"]) + 1):
            brilhos.setdefault(tecla, []).append((z["velLow"], 12 * np.log2(comum.centroide(x) * 2 ** ((tecla - z["root"]) / 12))))
    ganho = [max(b)[1] - min(b)[1] for b in brilhos.values()]
    mega = sum(a.stat().st_size for a in pasta.iterdir()) / 1e6
    if mega > MEGA.get(id_, MEGA_COMUM):
        erros.append(f"tamanho {mega:.1f} MB")
    camadas = len(raizes)

    def pior(chave: str) -> float:
        v = [l[chave] for l in linhas if chave in l]
        return max(v, key=abs) if v else float("nan")

    resumo = {"id": id_, "faixa": f"{baixa}-{alta}", "raizes": max(len(set(r)) for r in raizes.values()), "camadas": camadas,
              "zonas": len(zonas),
              "canais": zonas[0]["channels"], "forca": float(np.median(ganho)) if len(raizes) > 1 else float("nan"), "mb": mega,
              "segundos": sum(l["seg"] * z["channels"] for l, z in zip(linhas, zonas)),
              "estica": pior("estica"), "cents": pior("cents") if ins.altura else None,
              "volume": max((l["volume"] - ALVO_LUFS for l in linhas), key=abs), "pico": max(l["pico"] for l in linhas),
              "silencio": pior("silencio"), "ruido": max([l["ruido"] for l in linhas if l["ruido"] == l["ruido"]], default=float("nan")),
              "degrau": pior("degrau"), "brilho": pior("brilho"), "timbre": pior("timbre"), "estalo": pior("estalo"),
              "respira": pior("respira"), "solavanco": pior("solavanco"),
              "volta": min((l["volta"] for l in linhas if "volta" in l), default=float("nan")), "linhas": linhas}
    return resumo, erros


def confere_conjunto(id_: str) -> tuple[dict, list[str]]:
    pasta = SAIDA / id_
    mapa = json.loads((pasta / "map.json").read_text())
    erros: list[str] = []
    pecas = [p["drum"] for p in mapa["pieces"]]
    if len(pecas) != len(set(pecas)) or set(pecas) - pecas_validas():
        erros.append("peça repetida ou desconhecida")
    usados, arquivos, niveis, pico, calado = {"map.json"}, 0, {}, -99.0, 0.0
    for p in mapa["pieces"]:
        if [c["velLow"] for c in p["layers"]] != [1] + [c["velHigh"] + 1 for c in p["layers"][:-1]] or p["layers"][-1]["velHigh"] != 127:
            erros.append(f"peça {p['drum']}: intensidades com buraco ou sobreposição")
        for c in p["layers"]:
            medidas = []
            for a in c["files"]:
                x = le(pasta, a, erros)
                usados.add(a["file"])
                arquivos += 1
                medidas.append(comum.lufs_janela(x, 0.1) + p["gainDb"] + mapa["gainDb"])
                pico = max(pico, comum.pico_verdadeiro(x))
                s = silencio_inicial(x)
                calado = max(calado, s)
                if s > SILENCIO_MS:
                    erros.append(f"{a['file']}: {s:.1f} ms de silêncio")
                if db(np.abs(x.mean(axis=0)).max()) > CONTINUA + 15:
                    erros.append(f"{a['file']}: corrente contínua")
                if db(np.abs(x[-48:]).max()) - db(np.abs(x).max()) > CAUDA_DB:
                    erros.append(f"{a['file']}: termina de repente")
            if np.ptp(medidas) > 2 * VOLUME:
                erros.append(f"peça {p['drum']}: repetições com volumes diferentes ({np.ptp(medidas):.1f} LU)")
            niveis[p["drum"]] = float(np.mean(medidas))
    alvo = CONJUNTOS[id_].niveis
    for d, v in niveis.items():
        if abs(v - alvo[d]) > VOLUME:
            erros.append(f"peça {d}: volume {v:.1f}, esperado {alvo[d]:.1f} LUFS")
    if pico > PICO:
        erros.append(f"pico {pico:.1f}")
    sobra = {a.name for a in pasta.iterdir()} - usados
    if sobra:
        erros.append(f"arquivos sem uso: {sorted(sobra)}")
    mega = sum(a.stat().st_size for a in pasta.iterdir()) / 1e6
    if mega > MEGA_KIT:
        erros.append(f"tamanho {mega:.1f} MB")
    return {"id": id_, "pecas": len(pecas), "arquivos": arquivos, "mb": mega, "pico": pico, "silencio": calado}, erros


def confere_creditos(prontos: list[str]) -> list[str]:
    lista = json.loads((SAIDA / "creditos.json").read_text())
    campos = {"id", "instrumento", "biblioteca", "autor", "licenca", "url", "alteracoes"}
    erros = [f"crédito incompleto: {c.get('id')}" for c in lista if set(c) != campos or not all(c.values())]
    falta = set(prontos) - {c["id"] for c in lista}
    return erros + ([f"sem crédito: {sorted(falta)}"] if falta else [])


def main() -> int:
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument("ids", nargs="*")
    args.add_argument("--detalhes", action="store_true", help="mostra as medidas de cada zona")
    a = args.parse_args()
    prontos = sorted(p.parent.name for p in SAIDA.glob("*/map.json"))
    ids = a.ids or prontos
    reprovados = 0
    with concurrent.futures.ProcessPoolExecutor(4) as fila:
        resultados = list(fila.map(confere_conjunto_ou_instrumento, ids))
    print(f"{'timbre':16}{'faixa':>8}{'raízes×int.':>12}{'can.':>5}{'MB':>6}{'estica':>7}{'cents':>7}{'LU':>6}{'pico':>7}"
          f"{'início':>7}{'ruído':>7}{'volta':>7}{'degrau':>7}{'brilho':>7}{'timbre':>7}{'estalo':>7}{'respira':>8}"
          f"{'solavanco':>10}{'forte':>7}")
    for r, erros in resultados:
        if "pecas" in r:
            continue
        cents = "    --" if r["cents"] is None else f"{r['cents']:+6.1f}"
        texto = (f"{r['id']:16}{r['faixa']:>8}{r['raizes']:>9}×{r['camadas']}{r['canais']:>6}{r['mb']:6.1f}{r['estica']:7}"
                 f"{cents:>7}{r['volume']:+6.2f}{r['pico']:7.1f}{r['silencio']:7.1f}{r['ruido']:7.0f}"
                 f"{r['volta']:7.2f}{r['degrau']:7.2f}{r['brilho']:7.2f}{r['timbre']:7.2f}{r['estalo']:7.2f}"
                 f"{r['respira']:8.2f}{r['solavanco']:10.2f}{r['forca']:+7.1f}")
        print(texto.replace("nan", " --") + ("" if not erros else "   REPROVADO"))
        if a.detalhes:
            for l in r["linhas"]:
                print("   ", " ".join(f"{k}={v:.2f}" if isinstance(v, float) else f"{k}={v}" for k, v in l.items()))
    for r, erros in resultados:
        if "pecas" in r:
            print(f"{r['id']:16} {r['pecas']} peças, {r['arquivos']} arquivos, {r['mb']:.1f} MB, pico {r['pico']:.1f} dBTP, "
                  f"início {r['silencio']:.1f} ms" + ("" if not erros else "   REPROVADO"))
    for r, erros in resultados:
        reprovados += bool(erros)
        for e in erros:
            print(f"  ERRO {r['id']}: {e}")
        if r.get("forca", 1) <= 0:
            print(f"  aviso {r['id']}: a camada forte não mede mais brilhante que a fraca ({r['forca']:+.1f} semitons)")
    if not a.ids:
        gerais = confere_creditos(prontos)
        total = sum(f.stat().st_size for f in SAIDA.rglob("*") if f.is_file()) / 1e6
        maior = max(f.stat().st_size for f in SAIDA.rglob("*") if f.is_file()) / 1e6
        faltam = set(esperados()) | set(CONJUNTOS)
        faltam -= set(prontos)
        for f in sorted(faltam):
            print(f"  fora: {f} ({SEM_FONTE.get(f, 'ainda não montado')})")
            if f not in SEM_FONTE:
                gerais.append(f"falta {f}")
        if total > MEGA_TOTAL or maior > MEGA_ARQUIVO:
            gerais.append("tamanho total ou de um arquivo acima do limite")
        for e in gerais:
            print("  ERRO", e)
        reprovados += bool(gerais)
        print(f"total {total:.1f} MB em {len(prontos)} itens; {'tudo certo' if not reprovados else f'{reprovados} com erro'}")
    return 1 if reprovados else 0


def confere_conjunto_ou_instrumento(id_: str) -> tuple[dict, list[str]]:
    return confere_conjunto(id_) if id_ in CONJUNTOS else confere_instrumento(id_)


if __name__ == "__main__":
    sys.exit(main())
