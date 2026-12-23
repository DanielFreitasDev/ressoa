"""Validador das músicas do app. Confere o JSON final, relendo a partitura por conta própria.

Uso: tools/.venv/bin/python tools/musicas/valida.py [id ...]     (sem id, confere todas)
Saída: código 0 se nenhuma música tem erro. Avisos não reprovam, mas pedem um olhar.
"""

from __future__ import annotations

import json
import pathlib
import re
import statistics
import sys
from bisect import bisect_right
from collections import Counter
from dataclasses import dataclass, field
from fractions import Fraction as F

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from compara_tema import MINIMO, compara, lado, passos, semelhanca  # noqa: E402
from partitura import FONTES, Nota, carrega, linha, notas  # noqa: E402

RAIZ = pathlib.Path(__file__).resolve().parents[2]
MUSICAS = RAIZ / "songs/src/main/assets/songs"
CONFERENCIAS = pathlib.Path(__file__).resolve().parent / "conferencias"
TEORIA = RAIZ / "theory/src/main/kotlin/app/ressoa/theory"
PPQ = 480
NOMES = ["Dó", "Dó#", "Ré", "Ré#", "Mi", "Fá", "Fá#", "Sol", "Sol#", "Lá", "Lá#", "Si"]
INFANTIS = {*range(63, 86), 111, 112}  # cantigas: 30 a 60 s
ACOMPANHA = {"HARMONY", "PAD", "ARPEGGIO"}
MAIOR = (6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)  # os mesmos perfis de Key.detect
MENOR = (6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)


@dataclass
class N:
    inicio: int
    duracao: int
    altura: int
    forca: int

    @property
    def fim(self) -> int:
        return self.inicio + self.duracao


@dataclass
class Laudo:
    id: str
    erros: list[str] = field(default_factory=list)
    avisos: list[str] = field(default_factory=list)
    medidas: dict = field(default_factory=dict)

    def exige(self, certo: bool, mensagem: str) -> None:
        if not certo:
            self.erros.append(mensagem)

    def estranha(self, certo: bool, mensagem: str) -> None:
        if not certo:
            self.avisos.append(mensagem)


def nome(altura: int) -> str:
    return f"{NOMES[altura % 12]}{altura // 12 - 1}"


def timbres() -> dict[str, tuple[int, int]]:
    """Lê a faixa de cada timbre direto do código do app, para as duas listas nunca divergirem."""
    texto = (TEORIA / "Timbres.kt").read_text(encoding="utf-8")
    achados = re.findall(r'(?:synth|real)\("([\w-]+)", "[^"]*", "[^"]*", TimbreFamily\.\w+, (\d+), (\d+)', texto)
    return {i: (int(a), int(b)) for i, a, b in achados}


def tipos_de_secao() -> set[str]:
    texto = (TEORIA / "Song.kt").read_text(encoding="utf-8")
    return set(re.search(r"enum class SectionKind \{ ([A-Z, ]+) \}", texto)[1].split(", "))


def conjuntos() -> tuple[set[str], set[int]]:
    texto = (TEORIA / "Timbres.kt").read_text(encoding="utf-8")
    pecas = texto[texto.index("enum class Drum"):]
    return set(re.findall(r'\("(kit-[\w-]+)"', texto)), {int(x) for x in re.findall(r"^    [A-Z_]+\((\d+),", pecas, re.M)}


class Musica:
    def __init__(self, dados: dict):
        self.d = dados
        self.faixas = [(t, [N(*t["notes"][i:i + 4]) for i in range(0, len(t["notes"]), 4)]) for t in dados["tracks"]]
        self.fim = dados["lengthTicks"]
        self.tempos = sorted((t["tick"], t["bpm"]) for t in dados["tempos"])
        self.formulas = [(m["tick"], PPQ * 4 * m["beats"] // m["unit"]) for m in dados.get("meters", [{"tick": 0, "beats": 4, "unit": 4}])]

    def de(self, *papeis: str) -> list[N]:
        return sorted((n for t, ns in self.faixas if t["role"] in papeis for n in ns), key=lambda n: (n.inicio, n.altura))

    def segundos(self, tique: int) -> float:
        total, (t0, bpm0) = 0.0, self.tempos[0]
        for t, bpm in self.tempos[1:]:
            if t >= tique:
                break
            total += (t - t0) * 60 / bpm0 / PPQ
            t0, bpm0 = t, bpm
        return total + (tique - t0) * 60 / bpm0 / PPQ

    def barras(self) -> set[int]:
        saida = set()
        for k, (t, tamanho) in enumerate(self.formulas):
            ate = self.formulas[k + 1][0] if k + 1 < len(self.formulas) else self.fim + 1
            saida |= set(range(t, ate, tamanho))
        return saida


def detecta_tom(ns: list[N]) -> tuple[int, bool]:
    peso = [0.0] * 12
    for n in ns:
        peso[n.altura % 12] += n.duracao

    def correlacao(perfil, tonica):
        x = [peso[(i + tonica) % 12] for i in range(12)]
        return statistics.correlation(x, perfil) if len(set(x)) > 1 else 0
    return max(((t, m) for t in range(12) for m in (False, True)), key=lambda k: correlacao(MENOR if k[1] else MAIOR, k[0]))


def confere_estrutura(m: Musica, laudo: Laudo) -> None:
    for (t, tamanho), prox in zip(m.formulas, [*[f[0] for f in m.formulas[1:]], m.fim]):
        laudo.exige((prox - t) % tamanho == 0, f"o compasso não fecha: o trecho {t}-{prox} não tem número inteiro de compassos")
    for t, ns in m.faixas:
        laudo.exige(all(n.fim <= m.fim and n.duracao > 0 and 1 <= n.forca <= 127 for n in ns), f"nota passa do fim ou tem valor inválido em {t['name']}")
    secoes = [(s["tick"], s["kind"]) for s in m.d.get("sections", [])]
    laudo.exige(len(secoes) >= 3 and secoes[0][0] == 0, "faltam seções (3 ou mais, a primeira no tique 0)")
    barras = m.barras()
    laudo.exige(all(t in barras for t, _ in secoes), f"seção fora da barra de compasso: {[t for t, _ in secoes if t not in barras]}")
    laudo.exige(bool(secoes) and secoes[-1][1] == "OUTRO", "a última seção precisa ser OUTRO (o final)")
    laudo.exige({k for _, k in secoes} <= tipos_de_secao(), f"tipo de seção que o app não tem: {sorted({k for _, k in secoes} - tipos_de_secao())}")
    laudo.exige(len(m.d.get("chords", [])) >= 4, "faltam os acordes da música")
    ultimo = max(n.fim for _, ns in m.faixas for n in ns)
    laudo.exige(m.segundos(m.fim) - m.segundos(ultimo) <= 2, "sobra mais de 2 s de silêncio no fim")


def confere_faixas(m: Musica, laudo: Laudo) -> None:
    faixa_de, (kits, pecas) = timbres(), conjuntos()
    papeis = [t["role"] for t, _ in m.faixas]
    laudo.exige(len(m.faixas) <= 8, f"{len(m.faixas)} faixas; o máximo é 8")
    laudo.exige(papeis.count("MELODY") == 1, f"precisa de exatamente uma faixa MELODY; há {papeis.count('MELODY')}")
    laudo.exige("BASS" in papeis, "falta a faixa BASS")
    laudo.exige(bool(ACOMPANHA & set(papeis)), "falta harmonia (HARMONY, PAD ou ARPEGGIO)")
    for t, ns in m.faixas:
        if t["role"] == "DRUMS":
            laudo.exige(t["timbre"] in kits, f"conjunto de bateria desconhecido: {t['timbre']}")
            laudo.exige(all(n.altura in pecas for n in ns), f"peça de bateria desconhecida: {sorted({n.altura for n in ns} - pecas)}")
        elif t["timbre"] not in faixa_de:
            laudo.erros.append(f"timbre desconhecido: {t['timbre']}")
        else:
            baixo, alto = faixa_de[t["timbre"]]
            fora = sorted({n.altura for n in ns if not baixo <= n.altura <= alto})
            laudo.exige(not fora, f"{t['name']} ({t['timbre']}) sai da faixa {nome(baixo)}-{nome(alto)}: {[nome(x) for x in fora]}")
    mel = m.de("MELODY")
    laudo.exige(all(a.fim <= b.inicio for a, b in zip(mel, mel[1:])), "a melodia tem duas notas ao mesmo tempo")


def confere_tom(m: Musica, laudo: Laudo, excecoes: list[dict]) -> None:
    livres = {e["em"] for e in excecoes if e["tipo"] == "tom"}
    tons = [(k["tick"], k["key"]["tonic"], k["key"]["minor"]) for k in m.d["keys"]]
    ns = [n for t, x in m.faixas if t["role"] != "DRUMS" for n in x]
    achados = []
    for k, (t, tonica, menor) in enumerate(tons):
        ate = tons[k + 1][0] if k + 1 < len(tons) else m.fim
        achado = detecta_tom([n for n in ns if t <= n.inicio < ate])
        rotulo = lambda x: f"{NOMES[x[0]]} {'menor' if x[1] else 'maior'}"
        achados.append(rotulo(achado))
        if t not in livres:
            laudo.exige(achado == (tonica, menor), f"tom declarado {rotulo((tonica, menor))}, detectado {rotulo(achado)} (a partir do tique {t})")
    laudo.medidas["tom"] = ", ".join(achados)


def confere_som(m: Musica, laudo: Laudo, numero: int) -> None:
    dura = m.segundos(m.fim)
    laudo.medidas["segundos"] = round(dura, 1)
    minimo, maximo = (30, 60) if numero in INFANTIS else (60, 180)
    laudo.exige(minimo <= dura <= maximo, f"duração de {dura:.0f} s fora de {minimo}-{maximo} s")
    todas = sorted((n for _, ns in m.faixas for n in ns), key=lambda n: n.inicio)
    fim, maior, onde = 0, 0.0, 0
    for n in todas:
        if n.inicio > fim and m.segundos(n.inicio) - m.segundos(fim) > maior:
            maior, onde = m.segundos(n.inicio) - m.segundos(fim), fim
        fim = max(fim, n.fim)
    laudo.medidas["maior_silencio"] = round(maior, 2)
    laudo.exige(maior <= 2, f"silêncio de {maior:.1f} s no tique {onde}")
    eventos = sorted([(n.inicio, 1) for n in todas] + [(n.fim, -1) for n in todas])
    juntas = pico = 0
    for _, passo in eventos:
        juntas += passo
        pico = max(pico, juntas)
    laudo.medidas["vozes"] = pico
    laudo.exige(pico <= 40, f"{pico} notas ao mesmo tempo; o máximo é 40")


def _medias(m: Musica, ns: list[N]) -> list[float]:
    marcas = [s["tick"] for s in m.d.get("sections", [])] + [m.fim]
    grupos = [[n.forca for n in ns if a <= n.inicio < b] for a, b in zip(marcas, marcas[1:])]
    return [statistics.mean(g) for g in grupos if len(g) >= 4]


def confere_dinamica(m: Musica, laudo: Laudo) -> None:
    mel = m.de("MELODY")
    forcas = sorted(n.forca for n in mel)
    p10, p90 = forcas[len(forcas) // 10], forcas[-1 - len(forcas) // 10]
    laudo.medidas["forca_melodia"] = f"{p10}-{p90}"
    laudo.exige(p90 - p10 >= 12, f"dinâmica chapada: 80% da melodia cabe entre {p10} e {p90}")
    medias = _medias(m, [n for _, ns in m.faixas for n in ns])
    laudo.exige(len(medias) < 2 or max(medias) - min(medias) >= 5, "todas as seções têm a mesma força")
    # compara com a melodia do mesmo instante: um naipe que só entra no trecho forte não está errado
    inicios = [n.inicio for n in mel]
    for t, ns in m.faixas:
        if t["role"] not in ("MELODY", "DRUMS"):
            sobra = statistics.mean(n.forca - mel[max(0, bisect_right(inicios, n.inicio) - 1)].forca for n in ns)
            laudo.exige(sobra < 0, f"{t['name']} toca {sobra:.0f} mais forte que a melodia")


def confere_mistura(m: Musica, laudo: Laudo, excecoes: list[dict]) -> None:
    mel = m.de("MELODY")

    def junto(ns: list[N], ruim) -> float:
        """Parte do tempo da melodia em que alguma nota de `ns` está em situação `ruim` com ela."""
        total = sum(n.duracao for n in mel)
        soma, i = 0, 0
        for x in mel:
            while i < len(ns) and ns[i].inicio < x.inicio - 16 * PPQ:
                i += 1
            pedacos = [min(n.fim, x.fim) - max(n.inicio, x.inicio) for n in ns[i:] if n.inicio < x.fim and n.fim > x.inicio and ruim(n, x)]
            soma += min(x.duracao, max(pedacos, default=0))
        return soma / total
    cruza = junto(m.de("BASS"), lambda n, x: n.altura >= x.altura)
    livre = any(e["tipo"] == "cruzamento" for e in excecoes)
    laudo.exige(cruza <= 0.02 or livre, f"o baixo passa por cima da melodia em {cruza:.0%} do tempo")
    acima = junto(m.de(*ACOMPANHA), lambda n, x: n.altura > x.altura)
    laudo.estranha(acima <= 0.15, f"o acompanhamento fica acima da melodia em {acima:.0%} do tempo")
    choque = junto([n for n in m.de(*ACOMPANHA, "COUNTER") if n.duracao >= PPQ // 2], lambda n, x: x.duracao >= PPQ // 2 and (n.altura - x.altura) % 12 in (1, 11))
    laudo.medidas["choques"] = f"{choque:.1%}"
    laudo.estranha(choque <= 0.06, f"semitom contra a melodia em {choque:.0%} do tempo (confira se está na obra)")
    graves = [n for n in m.de(*ACOMPANHA, "BASS", "COUNTER") if n.altura < 50]
    embolo = sum(1 for a, b in zip(graves, graves[1:]) if a.inicio == b.inicio and 0 < b.altura - a.altura < 5)
    laudo.estranha(embolo <= 0.05 * max(1, len(graves)), f"{embolo} intervalos fechados no grave (abaixo de Ré2)")


def sem_enfeites(m: Musica, prova: dict) -> list[N]:
    """A melodia escrita, sem as notinhas de apojatura e trinado que o arranjo anotou à parte."""
    fora = {e["em"] for e in prova.get("enfeites", [])}
    return [n for n in m.de("MELODY") if n.inicio not in fora]


def confere_enfeites(m: Musica, laudo: Laudo, prova: dict) -> None:
    """Enfeite é nota rápida e vizinha da nota que enfeita. Sem isso, uma nota errada poderia passar por enfeite."""
    tocadas, escritas = {n.inicio: n for n in m.de("MELODY")}, {n.inicio for n in sem_enfeites(m, prova)}
    ruins = []
    for e in prova.get("enfeites", []):
        n, dona = tocadas.get(e["em"]), tocadas.get(e["de"])
        volta = bool(n and dona and n.altura == dona.altura)  # a última nota do trinado pode ser longa
        if not n or e["de"] not in escritas or abs(n.altura - dona.altura) > 12 or not (volta or n.duracao <= PPQ // 4) or n.inicio < dona.inicio - PPQ:
            ruins.append(e["em"])
    laudo.exige(not ruins, f"enfeite longo, distante ou sem dona nos tiques {ruins[:6]}")
    laudo.medidas["enfeites"] = len(prova.get("enfeites", []))


def confere_melodia(m: Musica, laudo: Laudo, prova: dict) -> None:
    pasta = FONTES / "musicas" / prova["fonte"]
    placares, lidas_de, esperadas, donos = {}, {}, {}, []  # guardar as leituras poupa minutos em uma grade de orquestra
    for t in prova["trechos"]:
        if t["arquivo"] not in placares:
            placares[t["arquivo"]] = carrega(pasta / t["arquivo"])
        for p in t["partes"]:
            if (t["arquivo"], p, t["voz"]) not in lidas_de:
                lidas_de[t["arquivo"], p, t["voz"]] = notas(placares[t["arquivo"]], p, None, t["voz"], absoluto=True)
        de, ate = F(t["de"]), F(t["ate"])
        lidas = [n for p in t["partes"] for n in lidas_de[t["arquivo"], p, t["voz"]] if de <= n.inicio < ate]
        for n in linha(lidas, t["linha"]):
            esperadas[t["em"] + round((n.inicio - de) * PPQ)] = (n.altura + t["transpoe"], n)
        donos.append((t["em"], t["em"] + round((ate - de) * PPQ)))
    livres = [(e["de"], e["ate"]) for e in prova["excecoes"] if e["tipo"] == "melodia"]
    solta = lambda t: any(a <= t < b for a, b in livres)
    tocadas = {n.inicio: n for n in sem_enfeites(m, prova)}
    certas, erradas = 0, []
    for t, (altura, origem) in sorted(esperadas.items()):
        n = tocadas.get(t)
        ultima = t == max(tocadas)  # só o último som pode ficar preso além do escrito (fermata)
        if n and n.altura == altura and (ultima or n.duracao <= round(origem.duracao * PPQ) * 1.02 + 2):
            certas += 1
        elif not solta(t):
            erradas.append(f"tique {t} (c.{origem.compasso} da fonte): esperava {nome(altura)}, " + (f"toca {nome(n.altura)}" if n else "não toca nada"))
    proprias = [n for t, n in tocadas.items() if t not in esperadas and not solta(t)]
    laudo.medidas["melodia_igual_a_fonte_a"] = f"{certas}/{len(esperadas)}"
    laudo.exige(bool(esperadas) and not erradas, f"{len(erradas)} notas da melodia diferentes da fonte: {erradas[:4]}")
    laudo.exige(not proprias, f"{len(proprias)} notas na melodia que não estão na fonte, a partir do tique {proprias[0].inicio if proprias else 0}")
    laudo.medidas["excecoes"] = [f"{n}x {x}" for x, n in Counter(f"{e['tipo']}: {e['motivo']}" for e in prova["excecoes"]).items()]


def confere_tema(m: Musica, laudo: Laudo, prova: dict) -> None:
    """Acha no JSON o tema conferido na pesquisa e o compara com a segunda fonte."""
    pasta = FONTES / "musicas" / prova["fonte"]
    tema = json.loads((pasta / "fonte.json").read_text(encoding="utf-8"))["tema"]
    la, lb = lado(pasta, tema["a"]), lado(pasta, tema["b"])
    mel = [Nota(F(n.inicio, PPQ), F(n.duracao, PPQ), n.altura, 0) for n in sem_enfeites(m, prova)]
    alvo, tocado = passos(la), passos(mel)
    # as janelas mais parecidas nota a nota passam pela comparação completa
    pontos = sorted(range(max(1, len(mel) - len(la) + 1)), key=lambda k: -sum(x == y for x, y in zip(alvo, tocado[k:k + len(alvo)])))[:3]
    k = max(pontos, key=lambda p: semelhanca(alvo, tocado[p:p + len(alvo)]))
    r = compara(mel[k:k + len(la)], lb)
    laudo.medidas["tema_contra_fonte_b"] = f"{r['intervalos']:.1%} intervalos, {r['duracoes']:.1%} durações ({r['notas'][0]} notas)"
    laudo.exige(r["intervalos"] >= MINIMO and r["duracoes"] >= MINIMO, f"o tema não bate com a segunda fonte: {laudo.medidas['tema_contra_fonte_b']}; {r['diferencas'][:3]}")


def confere_final(m: Musica, laudo: Laudo, excecoes: list[dict]) -> None:
    if any(e["tipo"] == "final" for e in excecoes):
        return
    tom = m.d["keys"][-1]["key"]
    triade = {tom["tonic"], (tom["tonic"] + (3 if tom["minor"] else 4)) % 12, (tom["tonic"] + 7) % 12}
    ultima, grave = m.de("MELODY")[-1], m.de("BASS")[-1]
    laudo.exige(ultima.altura % 12 in triade, f"a melodia termina em {nome(ultima.altura)}, fora do acorde do tom")
    laudo.exige(grave.altura % 12 == tom["tonic"], f"o baixo termina em {nome(grave.altura)}, e não na tônica")
    if not any(e["tipo"] == "andamento" for e in excecoes):
        antes = [b for t, b in m.tempos if t <= m.fim * 0.8][-1]
        laudo.exige(min(b for t, b in m.tempos if t >= m.fim * 0.8 or (t, b) == m.tempos[-1]) < antes * 0.93, "falta o ritardando do final")


def confere(id: str, numero: int) -> Laudo:
    laudo = Laudo(id)
    m = Musica(json.loads((MUSICAS / f"{id}.json").read_text(encoding="utf-8")))
    prova = json.loads((CONFERENCIAS / f"{id}.json").read_text(encoding="utf-8"))
    confere_estrutura(m, laudo)
    confere_faixas(m, laudo)
    if not m.de("MELODY") or not m.de("BASS"):
        return laudo  # sem as duas linhas não há o que comparar
    confere_tom(m, laudo, prova["excecoes"])
    confere_som(m, laudo, numero)
    confere_dinamica(m, laudo)
    confere_mistura(m, laudo, prova["excecoes"])
    confere_enfeites(m, laudo, prova)
    confere_melodia(m, laudo, prova)
    confere_tema(m, laudo, prova)
    confere_final(m, laudo, prova["excecoes"])
    return laudo


def mostra(laudo: Laudo) -> None:
    print(f"{'REPROVADA' if laudo.erros else 'ok':9} {laudo.id}")
    for k, v in laudo.medidas.items():
        if v:
            print(f"    {k}: {v}")
    for e in laudo.erros:
        print(f"    ERRO  {e}")
    for a in laudo.avisos:
        print(f"    aviso {a}")


def main(ids: list[str]) -> int:
    catalogo = {x["id"]: x["numero"] for x in json.loads((MUSICAS / "catalogo.json").read_text(encoding="utf-8"))}
    laudos = [confere(i, catalogo[i]) for i in ids or catalogo]
    for laudo in laudos:
        mostra(laudo)
    print(f"{sum(not x.erros for x in laudos)} de {len(laudos)} aprovadas")
    return 1 if any(x.erros for x in laudos) else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
