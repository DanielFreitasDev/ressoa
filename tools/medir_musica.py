"""Confere, na saída de som do computador, se uma música tocada no emulador tem as notas que estão na partitura.

Uso: tools/.venv/bin/python tools/medir_musica.py id gravacao.wav referencia.wav [segundos]

A referência é a mesma partitura tocada pelo motor no computador (`tools/estudio.sh wav id INSTRUMENTS ref.wav 150`, em que 150 é o
grave do alto-falante do celular). São duas provas:

1. a gravação e a referência são o mesmo som, trecho a trecho de meio segundo;
2. cada nota da melodia está na gravação, na hora e na altura escritas, sem usar a referência.

Os pedaços que o emulador enfia no som saem antes (`emenda`, em `medir_saida.py`). Em um computador ocupado, o caminho até a gravação também
perde blocos de 256 amostras, tamanho que nem o app nem o Android usam. Por isso cada trecho se alinha sozinho, o que tem um pulo no meio se
compara com os dois lados emendados, e os pulos são contados à parte.

Uma prova que aceita qualquer coisa não prova nada: as duas são repetidas com tudo um semitom acima, e aí quase nada pode passar.
"""

import json
import pathlib
import sys

import numpy as np
import soundfile as sf
from scipy.signal import butter, resample_poly, sosfiltfilt

from medir_saida import emenda

RAIZ = pathlib.Path(__file__).resolve().parents[1]
MUSICAS = RAIZ / "songs/src/main/assets/songs"
TAXA = 48000
JANELA = TAXA // 2
# A partir daqui dois trechos são o mesmo som. O mesmo trecho um semitom acima fica perto de zero.
IGUAL = 0.9
# Quanto a altura medida pode fugir da escrita: menos de um quarto de semitom não confunde nota com vizinha.
CENTS = 25


def abre(caminho: str) -> np.ndarray:
    x, taxa = sf.read(caminho, always_2d=True)
    mono = emenda(x, menor=4)[0].mean(axis=1)
    if taxa != TAXA:
        mono = resample_poly(mono, TAXA, taxa)
    # Fora do que o celular reproduz, a comparação mediria o filtro do caminho e não a nota.
    return sosfiltfilt(butter(4, [120, 9000], "bandpass", fs=TAXA, output="sos"), mono)


def encaixe(trecho: np.ndarray, som: np.ndarray) -> tuple[int, float]:
    """Onde `trecho` mais se parece com `som`, e quanto (1 é igual)."""
    n = len(som) + len(trecho)
    tamanho = 1 << int(np.ceil(np.log2(n)))
    c = np.fft.irfft(np.fft.rfft(som, tamanho) * np.conj(np.fft.rfft(trecho, tamanho)), tamanho)[:len(som) - len(trecho) + 1]
    soma = np.concatenate([[0.0], np.cumsum(som * som)])
    energia = np.sqrt(np.maximum(soma[len(trecho):] - soma[:-len(trecho)], 1e-12) * max(float(np.dot(trecho, trecho)), 1e-12))
    r = c / energia
    k = int(np.argmax(r))
    return k, float(r[k])


def costura(trecho: np.ndarray, som: np.ndarray, antes: int, depois: int) -> float:
    """Quanto `trecho` se parece com `som` quando a gravação pula no meio dele: `antes` e `depois` são os lugares de cada lado do pulo."""
    x, y = som[antes:antes + len(trecho)], som[depois:depois + len(trecho)]
    if min(len(x), len(y)) < len(trecho):
        return 0.0

    def cortado(a: np.ndarray, b: np.ndarray) -> np.ndarray:
        return np.concatenate([[0.0], np.cumsum(a)]) + b.sum() - np.concatenate([[0.0], np.cumsum(b)])

    energia = np.sqrt(np.maximum(cortado(x * x, y * y), 1e-12) * max(float(np.dot(trecho, trecho)), 1e-12))
    return float(np.max(cortado(x * trecho, y * trecho) / energia))


def relogio(musica: dict):
    marcas = sorted(musica.get("tempos") or [{"tick": 0, "bpm": 120.0}], key=lambda t: t["tick"])

    def segundos(tique: float) -> float:
        t = 0.0
        for i, m in enumerate(marcas):
            fim = marcas[i + 1]["tick"] if i + 1 < len(marcas) else float("inf")
            if tique <= m["tick"]:
                break
            t += (min(tique, fim) - m["tick"]) / 480 * 60 / m["bpm"]
        return t

    return segundos


def melodia(musica: dict, ate: float) -> list[tuple[float, float, int]]:
    """Começo, fim e altura das notas da melodia que duram o bastante para medir."""
    segundos = relogio(musica)
    notas = []
    for faixa in musica["tracks"]:
        if faixa["role"] != "MELODY":
            continue
        n = faixa["notes"]
        for i in range(0, len(n), 4):
            a, b = segundos(n[i]), segundos(n[i] + n[i + 1])
            if b <= ate and b - a >= 0.09:
                notas.append((a, b, n[i + 2]))
    return sorted(notas)


def desvio(som: np.ndarray, de: float, ate: float, altura: int) -> float | None:
    """Cents entre a nota escrita e o pico mais perto dela. Nulo se ali não há pico que se destaque."""
    a, b = int((de + 0.015) * TAXA), int(min(ate, de + 0.35) * TAXA)
    x = som[a:b]
    if len(x) < 2400:
        return None
    n = 1 << 17
    espectro = np.abs(np.fft.rfft(x * np.hanning(len(x)), n))
    certo = 440 * 2 ** ((altura - 69) / 12)
    melhor = None
    # O primeiro harmônico às vezes é mais fraco que o segundo: vale o que aparecer com destaque.
    for h in (1, 2, 3):
        f = certo * h
        if f > 8000 or f < 120:
            continue
        perto = slice(int(f * 2 ** (-0.6 / 12) * n / TAXA), int(f * 2 ** (0.6 / 12) * n / TAXA) + 2)
        volta = slice(int(f * 2 ** (-2.5 / 12) * n / TAXA), int(f * 2 ** (2.5 / 12) * n / TAXA) + 2)
        k = perto.start + int(np.argmax(espectro[perto]))
        if espectro[k] < 0.35 * espectro[volta].max():
            continue
        cents = 1200 * np.log2(k * TAXA / n / f)
        if melhor is None or abs(cents) < abs(melhor):
            melhor = float(cents)
    return melhor


def main() -> int:
    id_, gravacao, referencia = sys.argv[1:4]
    pedido = float(sys.argv[4]) if len(sys.argv) > 4 else 15.0
    som, ref = abre(gravacao), abre(referencia)
    musica = json.loads((MUSICAS / f"{id_}.json").read_text(encoding="utf-8"))

    # Os primeiros segundos dizem onde a música está na gravação. São vários pedaços, porque o emulador pode ter perdido som bem em um deles.
    voz = np.abs(ref[:int(pedido * TAXA)])
    comeco = int(np.argmax(voz > 0.05 * voz.max()))
    quanto, atraso = max((r, k - a) for a in range(comeco, comeco + 4 * TAXA, TAXA) for k, r in [encaixe(ref[a:a + 2 * TAXA], som)])
    if quanto < 0.6:
        print(f"{id_}: não achei a música na gravação (semelhança {quanto:.2f})")
        return 2

    ate = min(pedido, (len(som) - atraso) / TAXA)
    agudo = 2 ** (1 / 12)
    semelhancas, trocadas, lugares = {}, {}, {}

    def acima(trecho: np.ndarray) -> np.ndarray:
        return np.interp(np.arange(JANELA / agudo) * agudo, np.arange(JANELA), trecho)

    for n, a in enumerate(range(comeco, int(ate * TAXA) - JANELA, JANELA)):
        trecho = ref[a:a + JANELA]
        if np.sqrt(np.mean(trecho ** 2)) < 1e-4:
            continue
        de = max(0, a + atraso - 4800)
        perto = som[de:a + atraso + JANELA + 4800]
        k, r = encaixe(trecho, perto)
        semelhancas[n], trocadas[n] = r, encaixe(acima(trecho), perto)[1]
        lugares[n] = de + k - a
        if r > IGUAL:
            atraso = lugares[n]
    certos = [n for n, r in semelhancas.items() if r > IGUAL]
    for n in set(semelhancas) - set(certos):
        antes, depois = max((c for c in certos if c < n), default=None), min((c for c in certos if c > n), default=None)
        if antes is None or depois is None:
            continue
        a = comeco + n * JANELA
        trecho, lados = ref[a:a + JANELA], (a + lugares[antes], a + lugares[depois])
        semelhancas[n] = max(semelhancas[n], costura(trecho, som, *lados))
        trocadas[n] = max(trocadas[n], costura(acima(trecho), som, *lados))
    s = np.array(list(semelhancas.values()))
    pulos = int(np.sum(np.abs(np.diff([lugares[n] for n in certos])) > 48))
    iguais = float(np.mean(s > IGUAL))
    falsos = float(np.mean(np.array(list(trocadas.values())) > IGUAL))
    print(f"{id_}: {len(s)} trechos de meio segundo, {iguais:.0%} iguais à referência, mediana {np.median(s):.4f}, pior {s.min():.3f}; "
          f"pulos da gravação: {pulos}")

    def confere(mais: int) -> tuple[int, list]:
        certas, erros = 0, []
        for a, b, altura in melodia(musica, ate):
            lado = lugares.get(int((a * TAXA - comeco) // JANELA), atraso) / TAXA
            cents = desvio(som, a + lado, b + lado, altura + mais)
            if cents is not None and abs(cents) <= CENTS:
                certas += 1
            else:
                erros.append((round(a, 2), altura, None if cents is None else round(cents)))
        return certas, erros

    certas, erros = confere(0)
    total = certas + len(erros)
    enganos = confere(1)[0]
    print(f"  melodia: {certas} de {total} notas na hora e na altura escritas" + (f"; fora: {erros[:8]}" if erros else ""))
    print(f"  um semitom acima: {falsos:.0%} dos trechos e {enganos} de {total} notas passariam")
    passa = iguais >= 0.9 and certas == total and total > 0 and falsos < 0.1 and enganos <= total / 5
    print("  passa" if passa else "  NÃO PASSA")
    return 0 if passa else 1


if __name__ == "__main__":
    raise SystemExit(main())
