"""Monta os instrumentos: corta, afina, iguala volumes, faz os loops e escreve FLAC e map.json.

Uso: tools/.venv/bin/python tools/sons/montar.py [id ...] [--processos 4]
"""

from __future__ import annotations

import argparse
import concurrent.futures
import dataclasses
import hashlib
import json
import shutil
import sys

from caminhos import CACHE, SAIDA  # antes do numpy: limita as threads de cada processo

import numpy as np
import soundfile as sf
from scipy import ndimage, signal

import comum
import laco
from comum import ALVO_LUFS, TAXA, db, hz
from conjuntos import CONJUNTOS
from instrumentos import LISTA, POR_ID, Instrumento, Tomada

# Os arquivos ficam 6 dB abaixo do alvo e o gainDb devolve: sobra folga de pico e o FLAC fica menor.
# Ainda restam mais de 20 bits acima do ruído de qualquer uma das salas de gravação.
NIVEL_ARQUIVO = -24.0
NIVEL_BATIDA = -20.0   # o mesmo, para as peças de bateria (janela de 100 ms)
PICO_MAXIMO = -1.2
CRISTA_MAXIMA = 16.5   # dB do pico acima do volume, em cada lado; além disso, um golpe forte faz o limitador do app baixar a música toda
ATAQUE_LENTO = 0.12     # segundos até 6 dB abaixo do volume pleno
RUIDO_ACEITO = -40.5   # golpes sem altura: acima disso, procura outra repetição
RUIDO_ALVO = -58.0     # dB em relação à nota
ALTURA_CLARA = -6.0    # cents de discordância entre harmônicos; acima disso procura outra tomada da nota
REDUCAO_MAXIMA = 22.0  # mais do que isso deixa restos de ruído soando como água
NOMES = ["c", "cs", "d", "ds", "e", "f", "fs", "g", "gs", "a", "as", "b"]
TOM_MEDIO = "tom médio feito do tom agudo, três semitons abaixo"
CORTES_FORCA = {1: [127], 2: [75, 127], 3: [50, 95, 127]}


def nome_nota(n: int) -> str:
    return f"{NOMES[n % 12]}{n // 12 - 1}"


@dataclasses.dataclass
class Zona:
    tomada: Tomada
    audio: np.ndarray
    cents: float
    loop: laco.Loop | None
    nota_final: float     # quanto maior, melhor a emenda
    ruido: float          # nível da sala em relação à nota, em dB
    baixa: int = 0
    alta: int = 0


def le(t: Tomada, ins: Instrumento, antes: float = 0.0) -> np.ndarray:
    """Trecho em 48 kHz, com `antes` segundos de folga, só com os canais usados."""
    info = sf.info(t.arquivo)
    folga = int(antes * info.samplerate)
    inicio = max(0, t.inicio - folga)
    fim = info.frames if t.fim < 0 else min(info.frames, t.fim)
    x, taxa = sf.read(t.arquivo, start=inicio, stop=fim, dtype="float64", always_2d=True)
    if ins.canais == 1 and x.shape[1] > 1:
        x = x[:, [ins.lado]]
    return comum.reamostra(x, taxa)


def silencio(t: Tomada, ins: Instrumento) -> np.ndarray | None:
    """O trecho mais calado ao redor da nota, para medir o ruído da sala. None se a gravação foi cortada rente."""
    info = sf.info(t.arquivo)
    folga = int(0.8 * info.samplerate)
    fim = info.frames if t.fim < 0 else min(info.frames, t.fim + folga)
    x, taxa = sf.read(t.arquivo, start=max(0, t.inicio - folga), stop=fim, dtype="float64", always_2d=True)
    x = comum.passa_altas(comum.reamostra(x[:, [ins.lado]] if ins.canais == 1 else x, taxa), max(18.0, ins.corte * hz(t.nota)))[2400:]
    e = db(comum.envelope(x, 0.12, 0.02))
    e[e < -130] = 0      # silêncio digital não é a sala
    k = int(np.argmin(e))
    if e[k] > e[e < 0].max() - 28:
        return None
    quieto = x[k * 960:k * 960 + int(0.12 * TAXA)]
    # a sala soa sempre igual; o que ainda está sumindo é cauda de nota ou corte de edição
    partes = db(comum.envelope(quieto, 0.03, 0.01))
    if np.ptp(partes) > 9:
        return None
    # se a energia do trecho calado está nos harmônicos da nota, ele é a cauda dela, e não o ruído da sala
    if ins.altura:
        y = signal.sosfilt(comum._K, quieto[:, 0])
        potencia = np.abs(np.fft.rfft(y * np.hanning(len(y)), 1 << 15)) ** 2
        f = np.fft.rfftfreq(1 << 15, 1 / TAXA)
        ordem = np.maximum(1, np.round(f / hz(t.nota)))
        na_nota = np.abs(f - ordem * hz(t.nota)) < np.maximum(14, 0.02 * f)
        if potencia[na_nota & (f < 6000)].sum() > 0.6 * potencia.sum():
            return None
    return quieto


def nivel_ruido(quieto: np.ndarray | None, nota: np.ndarray, ins: Instrumento) -> float:
    """Ruído em relação à nota, em dB com o peso do ouvido."""
    if quieto is None:
        return float("nan")
    y = signal.sosfilt(comum._K, np.vstack([quieto, quieto, quieto]), axis=0)[len(quieto):]
    return float(10 * np.log10((y ** 2).mean(axis=0).sum() + 1e-15) - 0.691 - comum.lufs_janela(nota, ins.janela))


def tira_ruido(x: np.ndarray, quieto: np.ndarray, reducao: float) -> np.ndarray:
    """Abaixa o ruído constante da sala, sem mexer no que está bem acima dele."""
    n, salto = 1024, 256
    chao = 10 ** (-reducao / 20)
    saida = np.empty_like(x)
    for c in range(x.shape[1]):
        _, _, r = signal.stft(quieto[:, c], TAXA, nperseg=n, noverlap=n - salto, boundary=None)
        perfil = ndimage.uniform_filter1d((np.abs(r) ** 2).mean(axis=1), 9)
        _, _, e = signal.stft(x[:, c], TAXA, nperseg=n, noverlap=n - salto)
        potencia = ndimage.uniform_filter(np.abs(e) ** 2, (3, 9))
        ganho = np.sqrt(np.maximum(1 - 3.0 * perfil[:, None] / (potencia + 1e-20), chao ** 2))
        saida[:, c] = signal.istft(e * ganho, TAXA, nperseg=n, noverlap=n - salto)[1][:len(x)]
    return saida


def acha_ataque(x: np.ndarray, sustentado: bool) -> int:
    """Primeiro quadro em que a nota sai do silêncio, andando para trás a partir da subida principal."""
    e = db(comum.envelope(x, 0.003, 0.0005))
    passo = int(0.0005 * TAXA)
    trecho = e[:int(1.2 / 0.0005)] if sustentado else e
    teto = np.quantile(trecho, 0.95) if sustentado else trecho.max()
    subida = int(np.argmax(e > teto - 10))
    piso = float(np.median(e[:max(4, int(0.03 / 0.0005))]))
    limiar = max(teto - (32 if sustentado else 40), min(piso + 8, teto - 22))
    i = subida
    while i > 0 and e[i - 1] > limiar:
        i -= 1
    return i * passo


def corta_inicio(x: np.ndarray, ataque: int) -> np.ndarray:
    inicio = max(0, ataque - int(0.0015 * TAXA))
    # a envoltória tem janela de 3 ms e pode apontar um pouco antes: aqui o começo é acertado pela própria onda
    m = np.abs(x[inicio:]).max(axis=1)
    inicio += max(0, int(np.argmax(m > m.max() * 10 ** (-42 / 20))) - int(0.0022 * TAXA))
    y = x[inicio:].copy()
    n = int(0.0012 * TAXA)
    y[:n] *= (0.5 - 0.5 * np.cos(np.pi * np.arange(n) / n))[:, None]
    return y


def apressa(x: np.ndarray) -> np.ndarray:
    """Encurta por ganho os ataques de arco muito lentos, sem cortar nada do começo.

    Várias arcadas de Iowa levam mais de 0,3 s para encher; em uma melodia, a nota acabaria antes de soar.
    """
    e = db(comum.envelope(x, 0.03, 0.005))
    n = len(e)
    firme = float(np.median(e[int(0.6 / 0.005):int(1.4 / 0.005)])) if n > 1.4 / 0.005 else float(np.median(e[n // 2:]))
    chega = int(np.argmax(e > firme - 6)) * 0.005
    if chega <= ATAQUE_LENTO:
        return x
    t = np.arange(n) * 0.005
    alvo = firme + np.interp(t, [0, 0.015, 0.05, ATAQUE_LENTO, 0.3], [-30, -20, -11, -4.5, -1])
    ate = int(np.argmax(e > firme - 1.5)) or n
    ganho = np.where(np.arange(n) < ate, np.clip(alvo - e, 0, 20), 0)
    ganho = np.convolve(np.pad(ganho, 6, mode="edge"), np.hanning(13) / np.hanning(13).sum(), mode="valid")
    return x * (10 ** (np.interp(np.arange(len(x)), np.arange(n) * 240 + 720, ganho) / 20))[:, None]


def decai(x: np.ndarray, duracao: float) -> np.ndarray:
    """Mantém a cauda natural e a acelera no fim, para chegar a -70 dB dentro da duração escolhida."""
    n = min(len(x), int(duracao * TAXA))
    y = x[:n].copy()
    e = db(comum.envelope(y, 0.05, 0.01))
    final = float(e[-6:].mean() - e.max())
    falta = max(0.0, final + 72)
    a = int(n * (0.35 if falta > 35 else 0.5))
    curva = np.zeros(n)
    t = np.linspace(0, 1, n - a)
    curva[a:] = -falta * t ** 1.6
    y *= (10 ** (curva / 20))[:, None]
    m = int(0.04 * TAXA)
    y[-m:] *= (0.5 + 0.5 * np.cos(np.pi * np.arange(m) / m))[:, None]
    # o que ficou abaixo de -78 dB não precisa ocupar memória
    e = db(comum.envelope(y, 0.02, 0.01))
    vivo = np.flatnonzero(e > e.max() - 78)
    return y[:min(n, int((vivo[-1] * 0.01 + 0.05) * TAXA))]


def mede_cents(x: np.ndarray, nota: int, ins: Instrumento, loop: laco.Loop | None) -> float:
    if ins.altura is None:
        return 0.0
    modo, razao = ins.altura
    trecho = laco.desenrola(x, loop.inicio, loop.fim, 2)[loop.inicio:, 0] if loop else comum.trecho_da_altura(x, modo)
    if modo in ("harmonico", "corda", "pizzicato"):
        return comum.desvio_harmonico(trecho, nota, **({"partes": 12, "busca": 110} if modo != "harmonico" else {}))
    if modo == "dupla":
        return comum.desvio_centro(trecho, nota)
    return comum.desvio_parcial(trecho, nota, razao)


def trata(t: Tomada, ins: Instrumento) -> Zona:
    x = le(t, ins, antes=0.0)
    x = x - x.mean(axis=0)
    x = comum.passa_altas(x, max(18.0, ins.corte * hz(t.nota)))
    sustentado = ins.tipo == "sustain"
    quieto = silencio(t, ins)
    ruido = nivel_ruido(quieto, x, ins)
    ataque = acha_ataque(x, sustentado)
    # só gravações baixas, que o ganho deixaria chiadas, passam pela redução; as outras ficam intactas
    reducao = min(REDUCAO_MAXIMA, ruido - RUIDO_ALVO)
    if quieto is not None and reducao > 1:
        x = tira_ruido(x, quieto, reducao)
        ruido = nivel_ruido(tira_ruido(np.vstack([quieto] * 3), quieto, reducao)[len(quieto):-len(quieto)], x, ins)
    x = corta_inicio(x, ataque)
    loop = None
    nota_final = 0.0
    if sustentado:
        x = apressa(x)
        de, ate = comum.sustentacao(x, ins.ataque, t.nota)
        loop = laco.monta(x, t.nota, de, ate, *ins.loop, ins.cruza)
        x = loop.audio
        nota_final = -5 * loop.medidas.defeito() - 0.1 * loop.medidas.timbre_db - 0.03 * max(0.0, np.nan_to_num(ruido, nan=-60) + 60)
    else:
        a, b = ins.dura
        grave, agudo = ins.faixa
        x = decai(x, a * (b / a) ** ((t.nota - grave) / max(1, agudo - grave)))
    cents = mede_cents(x, t.nota, ins, loop)
    if ins.altura and ins.altura[0] == "pizzicato":
        nota_final = -comum.dispersao(comum.trecho_da_altura(x, "pizzicato"), t.nota)
    if not ins.altura and not ruido <= RUIDO_ACEITO:
        # tenta outra repetição do golpe; ruído que não deu para medir ainda é melhor que ruído alto
        nota_final = ALTURA_CLARA - (0.1 if np.isnan(ruido) else ruido - RUIDO_ACEITO)
    # mais que isso não é desafinação: o corte pegou a nota vizinha
    if abs(cents) > (100 if ins.altura and ins.altura[0] == "corda" else 65):
        raise ValueError(f"altura {cents:+.0f} cents fora da nota")
    return Zona(t, x, cents, loop, nota_final, ruido)


def escolhe_notas(notas: list[int], faixa: tuple[int, int], alcance: int, ponta: int) -> list[int]:
    """Menor conjunto de gravações que cobre a faixa sem esticar além do alcance, quando a fonte permite."""
    grave, agudo = faixa
    notas = sorted(set(notas))
    escolhidas: list[int] = []
    proxima = grave
    while proxima <= agudo:
        servem = [n for n in notas if abs(n - proxima) <= alcance and n not in escolhidas and n >= (escolhidas[-1] if escolhidas else -1)]
        if servem:
            n = max(servem)
        else:
            restantes = [n for n in notas if n not in escolhidas and n > (escolhidas[-1] if escolhidas else -1)]
            if not restantes:
                break
            n = min(restantes, key=lambda v: abs(v - proxima))
        escolhidas.append(n)
        proxima = n + alcance + 1
    # a última pode passar da faixa mais do que precisa: fica se cobre o fim
    return [n for n in escolhidas if grave - ponta <= n <= agudo + ponta]


def reparte(notas: list[int], faixa: tuple[int, int]) -> dict[int, tuple[int, int]]:
    saida = {}
    for k, n in enumerate(notas):
        baixa = faixa[0] if k == 0 else (notas[k - 1] + n) // 2 + 1
        alta = faixa[1] if k == len(notas) - 1 else (n + notas[k + 1]) // 2
        if baixa <= alta:
            saida[n] = (baixa, alta)
    return saida


def candidatas(ins: Instrumento, por_camada: dict[int, dict[int, list[Tomada]]], alvo: int, camada: int) -> list[Tomada]:
    """Gravações que servem à tecla, da melhor escolha para a pior: a nota, outras cordas, vizinhas e, por fim, outra força."""
    perto = [n for d in range(ins.vizinhas + 1) for n in dict.fromkeys((alvo - d, alvo + d))]
    forcas = sorted(por_camada, key=lambda c: (abs(c - camada), c))
    return [t for c in forcas for n in perto for t in por_camada[c].get(n, [])[:3]]


def monta_camada(ins: Instrumento, por_camada: dict[int, dict[int, list[Tomada]]], camada: int) -> list[Zona]:
    alvos = escolhe_notas([n for notas in por_camada.values() for n in notas], ins.faixa, ins.alcance, ins.alcance_ponta)
    zonas: list[Zona] = []
    for alvo in alvos:
        prontas: list[Zona] = []
        erros: dict[str, str] = {}
        for t in candidatas(ins, por_camada, alvo, camada):
            if any(z.tomada.nota == t.nota for z in zonas):
                continue
            # outra intensidade só entra quando as gravações da própria não servem
            if t.camada != camada and prontas and (ins.tipo == "decay" or any(z.loop.medidas.aprovada() for z in prontas)):
                break
            try:
                prontas.append(trata(t, ins))
            except ValueError as erro:
                erros[f"{nome_nota(t.nota)}_{t.camada}"] = str(erro)
                continue
            ultima = prontas[-1]
            if ultima.nota_final > ALTURA_CLARA if ins.tipo == "decay" else ultima.loop.medidas.defeito() == 0:
                break
        if not prontas:
            print(f"  {ins.id}: sem gravação boa em {nome_nota(alvo)} ({erros})", flush=True)
            continue
        zonas.append(max(prontas, key=lambda z: z.nota_final))
        if zonas[-1].tomada.camada != camada:
            print(f"  {ins.id}: {nome_nota(alvo)} na intensidade {camada} usa a gravação da {zonas[-1].tomada.camada}", flush=True)
    zonas.sort(key=lambda z: z.tomada.nota)
    faixas = reparte([z.tomada.nota for z in zonas], ins.faixa)
    zonas = [z for z in zonas if z.tomada.nota in faixas]
    for z in zonas:
        z.baixa, z.alta = faixas[z.tomada.nota]
    return zonas


def doma_estalo(x: np.ndarray, janela: float) -> np.ndarray:
    """Baixa só o estalo da baqueta que passa da crista máxima. O ganho desce e volta em 3 ms, e o resto da nota não muda."""
    lado = 0.0 if x.shape[1] == 2 else 3.0  # o motor toca o mono 3 dB mais baixo em cada lado
    teto = 10 ** ((comum.lufs_janela(x, janela) + CRISTA_MAXIMA + lado) / 20)
    nivel = np.abs(signal.resample_poly(x, 4, 1, axis=0)).reshape(len(x), -1).max(axis=1)
    if nivel.max() <= teto:
        return x
    n = int(0.0015 * TAXA)
    ganho = ndimage.minimum_filter1d(np.minimum(1.0, teto / np.maximum(nivel, 1e-9)), 2 * n + 1)
    pesos = np.hanning(2 * n + 3)[1:-1]
    return x * np.convolve(np.pad(ganho, n, mode="edge"), pesos / pesos.sum(), mode="valid")[:, None]


def grava(caminho, x: np.ndarray, janela: float) -> float:
    """Escreve o FLAC no nível de arquivo e devolve o gainDb que leva ao alvo."""
    x = doma_estalo(x, janela)
    ganho = NIVEL_ARQUIVO - comum.lufs_janela(x, janela)
    ganho = min(ganho, PICO_MAXIMO - comum.pico_verdadeiro(x))
    y = x * 10 ** (ganho / 20)
    sf.write(caminho, y, TAXA, format="FLAC", subtype="PCM_24", compression_level=1.0)
    return ALVO_LUFS - comum.lufs_janela(y, janela)


def monta(id_: str) -> str:
    ins = POR_ID[id_]
    por_camada: dict[int, dict[int, list[Tomada]]] = {}
    for t in ins.fonte():
        if (t.nota, t.camada) not in ins.sem:
            por_camada.setdefault(t.camada, {}).setdefault(t.nota, []).append(t)
    provisoria = SAIDA.parent / f".{id_}.novo"
    shutil.rmtree(provisoria, ignore_errors=True)
    provisoria.mkdir(parents=True)
    cortes = CORTES_FORCA[len(por_camada)]
    mapa = {"id": id_, "kind": ins.tipo, "gainDb": 0.0, "releaseSeconds": ins.solta, "zones": []}
    medidas, gravadas = {}, {}
    for k, camada in enumerate(sorted(por_camada)):
        for z in monta_camada(ins, por_camada, camada):
            origem = (z.tomada.arquivo, z.tomada.inicio)
            if origem not in gravadas:
                arquivo = f"{nome_nota(z.tomada.nota)}_{k + 1}.flac"
                gravadas[origem] = (arquivo, grava(provisoria / arquivo, z.audio, ins.janela))
                medidas[arquivo] = z.ruido
            arquivo, ganho = gravadas[origem]
            de = 1 if k == 0 else cortes[k - 1] + 1
            # gravação usada também na intensidade de baixo, para as mesmas teclas: uma zona só
            igual = next((y for y in mapa["zones"] if (y["file"], y["low"], y["high"], y["velHigh"]) == (arquivo, z.baixa, z.alta,
                                                                                                         de - 1)), None)
            if igual:
                igual["velHigh"] = cortes[k]
                continue
            zona = {"file": arquivo, "root": z.tomada.nota, "cents": round(z.cents, 1), "low": z.baixa, "high": z.alta,
                    "velLow": de, "velHigh": cortes[k], "gainDb": round(ganho, 2), "frames": len(z.audio), "channels": z.audio.shape[1]}
            if z.loop:
                zona |= {"loopStart": z.loop.inicio, "loopEnd": z.loop.fim}
            mapa["zones"].append(zona)
    ficha = CACHE / "medidas" / f"{id_}.json"
    ficha.parent.mkdir(parents=True, exist_ok=True)
    ficha.write_text(json.dumps(medidas))
    return publica(id_, provisoria, mapa) + f", {len(mapa['zones'])} zonas"


def monta_conjunto(id_: str) -> str:
    """Bateria: cada peça com suas intensidades e repetições, todas no mesmo volume, que o gainDb da peça leva ao nível da mistura."""
    provisoria = SAIDA.parent / f".{id_}.novo"
    shutil.rmtree(provisoria, ignore_errors=True)
    provisoria.mkdir(parents=True)
    mapa: dict = {"id": id_, "gainDb": 0.0, "pieces": []}
    escritos: dict[str, str] = {}
    for p in CONJUNTOS[id_].pecas:
        # o tratamento é o de uma nota que morre sozinha, sem altura
        ins = Instrumento(id_, (60, 60), "decay", list, (), canais=p.canais, altura=None, corte=p.corte / hz(60), janela=0.1,
                          dura=(p.dura, p.dura))
        camadas = []
        for golpes in p.camadas():
            sons = [trata(Tomada(g.arquivo, 60, 1, g.inicio, g.fim), ins).audio for g in golpes[:p.repete]]
            camadas.append([comum.reamostra(x, round(TAXA * 2 ** (p.altura / 12))) if p.altura else x for x in sons])
        todos = [x for c in camadas for x in c]
        nivel = min([NIVEL_BATIDA] + [PICO_MAXIMO - comum.pico_verdadeiro(x) + comum.lufs_janela(x, 0.1) for x in todos])
        cortes = CORTES_FORCA[len(camadas)]
        peca = {"drum": p.tecla, "choke": p.cala, "gainDb": round(p.nivel - nivel, 2), "pan": p.lado, "layers": []}
        for k, sons in enumerate(camadas):
            lista = []
            for r, x in enumerate(sons):
                y = x * 10 ** ((nivel - comum.lufs_janela(x, 0.1)) / 20)
                # o bumbo leve usa os mesmos golpes fracos do bumbo: um arquivo só
                nome = escritos.setdefault(hashlib.sha1(y.tobytes()).hexdigest(), f"{p.tecla}_{k + 1}{'abcd'[r]}.flac")
                if not (provisoria / nome).exists():
                    sf.write(provisoria / nome, y, TAXA, format="FLAC", subtype="PCM_24", compression_level=1.0)
                lista.append({"file": nome, "frames": len(y), "channels": y.shape[1]})
            peca["layers"].append({"velLow": 1 if k == 0 else cortes[k - 1] + 1, "velHigh": cortes[k], "files": lista})
        mapa["pieces"].append(peca)
    return publica(id_, provisoria, mapa) + f", {len(mapa['pieces'])} peças"


def publica(id_: str, provisoria, mapa: dict) -> str:
    """Troca a pasta pronta de uma vez, para nunca deixar um instrumento pela metade."""
    (provisoria / "map.json").write_text(json.dumps(mapa, ensure_ascii=False, indent=1) + "\n")
    destino = SAIDA / id_
    shutil.rmtree(destino, ignore_errors=True)
    destino.parent.mkdir(parents=True, exist_ok=True)
    provisoria.rename(destino)
    return f"{id_}: {sum(a.stat().st_size for a in destino.iterdir()) / 1e6:.1f} MB"


def creditos() -> None:
    """Um item por fonte usada; um timbre feito de duas bibliotecas aparece duas vezes."""
    lista = []
    for item in [*LISTA, *CONJUNTOS.values()]:
        if not (SAIDA / item.id / "map.json").exists():
            continue
        feito = ["recorte", "conversão para 48 kHz e 24 bits", "filtro abaixo da nota", "redução do ruído de sala nas gravações baixas",
                 "volume igualado"]
        if isinstance(item, Instrumento):
            feito += ["ataques lentos encurtados por ganho",
                      "loop com cruzamento gravado e nível igualado"] if item.tipo == "sustain" else ["fim suavizado"]
            feito += [item.feito] if item.feito else []
        else:
            feito += ["fim suavizado"] + ([TOM_MEDIO] if any(p.altura for p in item.pecas) else [])
        lista += [{"id": item.id, "instrumento": c.instrumento, "biblioteca": c.biblioteca, "autor": c.autor, "licenca": c.licenca,
                   "url": c.url,
                   "alteracoes": "; ".join(feito)} for c in item.creditos]
    (SAIDA / "creditos.json").write_text(json.dumps(lista, ensure_ascii=False, indent=1) + "\n")


def main() -> int:
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument("ids", nargs="*")
    args.add_argument("--processos", type=int, default=4)
    a = args.parse_args()
    ids = a.ids or [*POR_ID, *CONJUNTOS]
    falhas = 0
    with concurrent.futures.ProcessPoolExecutor(min(a.processos, 4)) as fila:
        futuros = {fila.submit(monta_conjunto if i in CONJUNTOS else monta, i): i for i in ids}
        for f in concurrent.futures.as_completed(futuros):
            try:
                print(f.result(), flush=True)
            except Exception as erro:  # um instrumento com problema não impede os outros
                falhas += 1
                print(f"FALHOU {futuros[f]}: {erro!r}", file=sys.stderr, flush=True)
    creditos()
    return 1 if falhas else 0


if __name__ == "__main__":
    sys.exit(main())
