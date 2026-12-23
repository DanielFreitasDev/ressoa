"""Medidas e tratamentos de áudio usados por quem monta e por quem valida os instrumentos."""

from __future__ import annotations

import math

import numpy as np
from scipy import ndimage, signal

TAXA = 48000
ALVO_LUFS = -18.0


def hz(midi: float) -> float:
    return 440.0 * 2 ** ((midi - 69) / 12)


def midi(freq: float) -> float:
    return 69 + 12 * math.log2(freq / 440)


def db(x) -> np.ndarray:
    return 20 * np.log10(np.maximum(np.abs(x), 1e-12))


def reamostra(x: np.ndarray, de: int, para: int = TAXA) -> np.ndarray:
    """Conversão polifásica com 120 dB de rejeição: 44,1 -> 48 kHz usa a razão exata 160/147."""
    if de == para:
        return x
    mdc = math.gcd(int(de), int(para))
    sobe, desce = para // mdc, de // mdc
    maior = max(sobe, desce)
    meia = 48 * maior
    filtro = signal.firwin(2 * meia + 1, 0.94 / maior, window=("kaiser", 12.0))
    return signal.resample_poly(x, sobe, desce, axis=0, window=filtro)


def passa_altas(x: np.ndarray, corte: float, ordem: int = 4) -> np.ndarray:
    return signal.sosfilt(signal.butter(ordem, corte, "highpass", fs=TAXA, output="sos"), x, axis=0)


# ---------- volume percebido ----------

# Coeficientes da ITU-R BS.1770-4 para 48 kHz (prateleira de agudos e passa-altas de 38 Hz).
_K = np.array([[1.53512485958697, -2.69169618940638, 1.19839281085285, 1.0, -1.69065929318241, 0.73248077421585],
               [1.0, -2.0, 1.0, 1.0, -1.99004745483398, 0.99007225036621]])


def lufs_janela(x: np.ndarray, janela: float) -> float:
    """LUFS da janela mais forte. Estéreo soma a energia dos dois lados, como manda a BS.1770."""
    x = x.reshape(len(x), -1)
    if len(x) < janela * TAXA:
        x = np.vstack([x, np.zeros((int(janela * TAXA) - len(x) + 1, x.shape[1]))])
    y = signal.sosfilt(_K, x, axis=0)
    e = np.concatenate([[0.0], np.cumsum((y * y).sum(axis=1))])
    n = int(janela * TAXA)
    return float(-0.691 + 10 * math.log10(max((e[n:] - e[:-n]).max() / n, 1e-15)))


def pico_verdadeiro(x: np.ndarray) -> float:
    """Pico em dBFS com 4x de sobreamostragem: pega o pico entre duas amostras."""
    return float(db(np.abs(signal.resample_poly(x, 4, 1, axis=0)).max()))


def envelope(x: np.ndarray, janela: float = 0.005, passo: float = 0.001) -> np.ndarray:
    """Nível RMS em janelas curtas. Devolve um valor por passo, alinhado ao começo da janela."""
    x = x.reshape(len(x), -1)
    e = np.concatenate([[0.0], np.cumsum((x * x).mean(axis=1))])
    n, p = max(1, int(janela * TAXA)), max(1, int(passo * TAXA))
    i = np.arange(0, max(1, len(x) - n), p)
    return np.sqrt(np.maximum((e[np.minimum(i + n, len(x))] - e[i]) / n, 0))


# ---------- altura ----------

def sustentacao(x: np.ndarray, espera: float, nota: float) -> tuple[int, int]:
    """Parte estável da nota: do fim do ataque até o músico soltar, no nível geral e também nos agudos.

    Nas cordas a nota segue ressoando depois do arco parar; são os harmônicos altos que denunciam.
    """
    agudos = signal.sosfilt(signal.butter(4, min(5 * hz(nota), 9000), "highpass", fs=TAXA, output="sos"), x, axis=0)
    a = int(espera / 0.01)
    fim = len(x) // 480
    for sinal, queda in ((x, 5), (agudos, 11)):
        e = db(envelope(sinal, 0.08, 0.01))
        if len(e) < a + 30:
            raise ValueError("nota curta demais")
        firme = np.quantile(e[e > e.max() - 25], 0.6)
        baixos = np.flatnonzero(e[a:] < firme - queda)
        # uma falha curta não acaba a nota; a soltura, sim
        for k in baixos:
            if (e[a + k:a + k + 12] < firme - queda + 1).all():
                fim = min(fim, a + int(k) - 3)
                break
    return int(espera * TAXA), max(0, int(fim * 0.01 * TAXA))


def _peso_ouvido(f: np.ndarray) -> np.ndarray:
    """Região que domina a percepção de altura: em torno de 700 Hz, com quatro oitavas de largura."""
    return np.exp(-0.5 * (np.log2(np.maximum(f, 1) / 700) / 1.6) ** 2)


def _pico(mag_db: np.ndarray, df: float, centro: float, cents: float) -> tuple[float, float] | None:
    a, b = int(centro * 2 ** (-cents / 1200) / df), int(centro * 2 ** (cents / 1200) / df) + 2
    a = max(a, 1)
    if b >= len(mag_db) - 1 or b - a < 2:
        return None
    k = a + int(np.argmax(mag_db[a:b]))
    if k in (a, b - 1):
        return None
    y0, y1, y2 = mag_db[k - 1], mag_db[k], mag_db[k + 1]
    den = y0 - 2 * y1 + y2
    return (k + (0.5 * (y0 - y2) / den if den else 0)) * df, float(y1)


def _espectro(x: np.ndarray) -> tuple[np.ndarray, float]:
    n = max(1 << 18, 1 << math.ceil(math.log2(len(x) * 4)))
    return db(np.fft.rfft(x * np.hanning(len(x)), n)), TAXA / n


def _harmonicos(x: np.ndarray, nota: float, busca: float, partes: int) -> tuple[np.ndarray, np.ndarray]:
    """Desvio em cents e peso de cada harmônico, pela força e pela região em que o ouvido decide a altura."""
    mag, df = _espectro(x)
    f0 = hz(nota)
    grade = np.arange(-busca, busca + 1, 4.0)
    ordens = np.arange(1, partes + 1)
    ordens = ordens[ordens * f0 < 9000]
    peso = _peso_ouvido(ordens * f0)
    teto = mag.max()
    pontos = []
    for c in grade:
        k = np.round(ordens * f0 * 2 ** (c / 1200) / df).astype(int)
        raio = np.maximum(1, (k * 0.0012).astype(int))
        pontos.append(sum(w * max(mag[a - r:a + r + 1].max() - teto + 60, 0) for a, r, w in zip(k, raio, peso)))
    centro = f0 * 2 ** (grade[int(np.argmax(pontos))] / 1200)
    desvios, pesos = [], []
    for n, w in zip(ordens, peso):
        achado = _pico(mag, df, n * centro, 30)
        if achado and achado[1] > teto - 45:
            desvios.append(1200 * math.log2(achado[0] / (n * f0)))
            pesos.append(w * 10 ** ((achado[1] - teto) / 40))
    if not desvios:
        raise ValueError(f"nenhum harmônico achado perto da nota {nota}")
    return np.array(desvios), np.array(pesos)


def desvio_harmonico(x: np.ndarray, nota: float, busca: float = 70, partes: int = 24) -> float:
    """Quantos cents o som está acima de `nota`, pela posição dos harmônicos no espectro.

    Em cordas de piano, cujos harmônicos são esticados, a média pesada dá a altura percebida, não a do 1º.
    """
    d, w = _harmonicos(x, nota, busca, partes)
    meio = float(np.average(d, weights=w))
    perto = np.abs(d - meio) < 25
    return float(np.average(d[perto], weights=w[perto])) if perto.any() else meio


def centroide(x: np.ndarray) -> float:
    """Centro dos parciais no primeiro segundo, em Hz: a medida mais simples de brilho.

    Só conta o que se destaca das frequências vizinhas. Sem isso, o chiado de uma gravação baixa passaria por brilho.
    """
    t = x[:TAXA].mean(axis=1)
    m = np.abs(np.fft.rfft(t * np.hanning(len(t)), 1 << 16))
    f = np.fft.rfftfreq(1 << 16, 1 / TAXA)
    fundo = ndimage.median_filter(m, 1093)    # 800 Hz: bem mais largo que um parcial curto ou com vibrato
    m[(m < 5 * fundo) | (m < m.max() / 1000)] = 0
    return float((f * m).sum() / m.sum())


def dispersao(x: np.ndarray, nota: float) -> float:
    """Quanto os harmônicos discordam entre si, em cents. Alta, a altura é incerta até para o ouvido."""
    d, w = _harmonicos(x, nota, 70, 12)
    return float(np.sqrt(np.average((d - np.average(d, weights=w)) ** 2, weights=w)))


def desvio_parcial(x: np.ndarray, nota: float, razao: float = 1.0, busca: float = 70) -> float:
    """Cents acima de `nota` medidos em um só modo de vibração (barras, sinos, tambores)."""
    mag, df = _espectro(x)
    achado = _pico(mag, df, hz(nota) * razao, busca)
    if not achado:
        raise ValueError(f"nenhum pico perto da nota {nota} (razão {razao})")
    return 1200 * math.log2(achado[0] / (hz(nota) * razao))


def desvio_centro(x: np.ndarray, nota: float) -> float:
    """Altura de palhetas ou cordas em dupla, que batem entre si: o centro de energia de cada harmônico, não o maior pico."""
    mag, df = _espectro(x)
    meio = desvio_harmonico(x, nota)
    teto, desvios, pesos = mag.max(), [], []
    for n in range(1, 17):
        f = n * hz(nota)
        if f > 9000:
            break
        a, b = (int(f * 2 ** ((meio + c) / 1200) / df) for c in (-38, 39))
        potencia = 10 ** (mag[a:b] / 10)
        k = np.arange(a, b)
        if mag[a:b].max() > teto - 45:
            desvios.append(1200 * math.log2((k * potencia).sum() / potencia.sum() * df / f))
            pesos.append(float(_peso_ouvido(np.array([f]))[0]) * 10 ** ((mag[a:b].max() - teto) / 40))
    return float(np.average(desvios, weights=pesos))


def desvio_nsdf(x: np.ndarray, nota: float, busca: float = 90) -> float:
    """Medida independente para o validador: período pela autocorrelação normalizada, na mediana de vários quadros."""
    periodo = TAXA / hz(nota)
    quadro = int(max(8 * periodo, 0.06 * TAXA))
    b = signal.butter(2, min(max(hz(nota) * 6, 2500), 15000), "lowpass", fs=TAXA, output="sos")
    x = signal.sosfilt(b, x)

    def melhor_atraso(t: np.ndarray, centro: float, raio: float) -> tuple[float, float]:
        a0 = max(2, int(centro - raio) - 1)
        r = []
        for a in range(a0, min(int(centro + raio) + 3, len(t) - quadro)):
            p, q = t[:quadro], t[a:a + quadro]
            r.append(2 * (p @ q) / (p @ p + q @ q + 1e-20))
        if len(r) < 3:
            return centro, 0.0
        k = min(max(int(np.argmax(r)), 1), len(r) - 2)
        den = r[k - 1] - 2 * r[k] + r[k + 1]
        return a0 + k + (0.5 * (r[k - 1] - r[k + 1]) / den if den else 0), r[k]

    # medir vários períodos de uma vez dá precisão; chegar lá dobrando evita contar um período a mais ou a menos
    voltas = 2 ** max(0, int(math.log2(0.03 * TAXA / periodo)))
    folga = int(periodo * voltas * 1.1) + 8
    saida = []
    forte = np.abs(x).max() * 0.01
    for i in range(0, max(1, len(x) - quadro - folga), quadro // 2):
        t = x[i:i + quadro + folga]
        if len(t) < quadro + folga or np.sqrt((t * t).mean()) < forte:
            continue
        atual, r = melhor_atraso(t, periodo, periodo * (2 ** (busca / 1200) - 1))
        v = 1
        while v < voltas:
            v *= 2
            atual, r = melhor_atraso(t, atual * 2, max(1.5, 0.08 * periodo))
        if r > 0.5:
            saida.append(1200 * math.log2(periodo * v / atual))
    if not saida:
        raise ValueError(f"sem periodicidade clara perto da nota {nota}")
    return float(np.median(saida))


def desvio_fase(x: np.ndarray, nota: float, razao: float = 1.0) -> float:
    """Medida independente para barras e sinos: isola o modo e lê a velocidade de rotação da fase."""
    f = hz(nota) * razao
    t = np.arange(len(x)) / TAXA
    largura = max(f * 0.045, 6.0)
    z = signal.sosfiltfilt(signal.butter(3, largura, "lowpass", fs=TAXA, output="sos"), x * np.exp(-2j * np.pi * f * t))
    borda = int(0.03 * TAXA) if len(z) > 0.15 * TAXA else len(z) // 6
    z = z[borda:-borda]
    fase = np.unwrap(np.angle(z))
    inclina = np.polyfit(np.arange(len(z)) / TAXA, fase, 1, w=np.abs(z))[0]
    return 1200 * math.log2((f + inclina / (2 * np.pi)) / f)


def desvio_dedilhado(x: np.ndarray, nota: float) -> float:
    """A mesma média de harmônicos de `desvio_harmonico`, mas com cada frequência lida pelo avanço da fase entre dois instantes.

    Para o pizzicato, que dura décimos de segundo: a janela e os pesos são os mesmos, só a leitura da frequência muda.
    """
    janela = np.hanning(len(x) - len(x) // 10)
    t = np.arange(len(janela)) / TAXA

    def projeta(f: float, cents: float) -> tuple[float, float]:
        g = f * 2 ** (cents / 1200)
        onda = janela * np.exp(-2j * np.pi * g * t)
        # até 20 ciclos entre os dois instantes: mais que isso, a fase daria uma volta despercebida
        salto = int(min(len(x) // 10, 20 * TAXA / f))
        a, b = x[:len(janela)] @ onda, x[salto:salto + len(janela)] @ onda
        giro = float(np.angle(b * np.conj(a) * np.exp(-2j * np.pi * g * salto / TAXA))) * TAXA / (2 * np.pi * salto)
        return abs(a), 1200 * math.log2(max(g + giro, 1) / f)

    ordens = [n for n in range(1, 13) if n * hz(nota) < 9000]
    peso = _peso_ouvido(np.array(ordens) * hz(nota))
    # partida: a altura em que os harmônicos, juntos, são mais fortes. O 1º sozinho engana, puxado pela caixa do instrumento
    partida = float(max(range(-105, 106, 10), key=lambda c: sum(p * math.sqrt(projeta(n * hz(nota), c)[0]) for n, p in zip(ordens, peso))))
    desvios: list[float] = []
    forcas: list[float] = []
    pesos: list[float] = []
    for n, p in zip(ordens, peso):
        centro = partida
        for _ in range(3):
            forca, centro = projeta(n * hz(nota), centro)
        if not forca or forcas and (forca < max(forcas) / 180 or abs(centro - partida) > 30):
            continue
        desvios.append(centro)
        forcas.append(forca)
        pesos.append(float(p) * math.sqrt(forca))
    if not desvios:
        raise ValueError(f"nenhum harmônico firme na nota {nota}")
    d, w = np.array(desvios), np.array(pesos)
    meio = float(np.average(d, weights=w))
    perto = np.abs(d - meio) < 25
    return float(np.average(d[perto], weights=w[perto])) if perto.any() else meio


def desvio_corda(x: np.ndarray, nota: float) -> float:
    """O mesmo que `desvio_harmonico` procura (a altura que o ouvido tira dos harmônicos), medido pelo giro da fase.

    A autocorrelação não serve para cordas grossas de piano: os harmônicos esticados não têm período comum.
    """
    desvios, pesos = [], []
    for n in range(1, 13):
        f = n * hz(nota)
        if f > 6000:
            break
        centro = 0.0
        for _ in range(3):   # cada passada parte da estimativa da anterior
            centro = float(np.clip(centro + desvio_fase(x, nota, n * 2 ** (centro / 1200)), -120, 120))
        banda = signal.sosfiltfilt(signal.butter(2, [f * 0.97, f * 1.04], "bandpass", fs=TAXA, output="sos"), x)
        desvios.append(centro)
        pesos.append(float(_peso_ouvido(np.array([f]))[0]) * math.sqrt(np.sqrt((banda ** 2).mean())))
    d, w = np.array(desvios), np.array(pesos)
    meio = float(np.average(d, weights=w))
    perto = np.abs(d - meio) < 25
    return float(np.average(d[perto], weights=w[perto])) if perto.any() else meio


def desvio_tambor(x: np.ndarray, nota: float) -> float:
    """Pele de tambor: o modo principal vem em dupla, um pouco acima e abaixo. Um banco de filtros estreitos acha o mais forte."""
    # zeros em volta deixam o filtro assentar sem inventar som nas pontas
    x = np.pad(x, TAXA // 2)
    t = np.arange(len(x)) / TAXA
    melhor = (0.0, 0.0)
    for c in range(-66, 67, 6):
        f = hz(nota) * 2 ** (c / 1200)
        z = signal.sosfiltfilt(signal.butter(2, 1.2, "lowpass", fs=TAXA / 64, output="sos"),
                               signal.resample_poly(x * np.exp(-2j * np.pi * f * t), 1, 64), padtype=None)
        energia = float((np.abs(z) ** 2).sum())
        if energia > melhor[0]:
            fase = np.unwrap(np.angle(z))
            inclina = np.polyfit(np.arange(len(z)) * 64 / TAXA, fase, 1, w=np.abs(z))[0]
            melhor = (energia, 1200 * math.log2((f + inclina / (2 * np.pi)) / hz(nota)))
    return melhor[1]


def desvio_palheta(x: np.ndarray, nota: float) -> float:
    """O mesmo que `desvio_centro` procura, medido no tempo: a frequência instantânea de cada harmônico, pesada pela energia."""
    desvios, pesos = [], []
    t = np.arange(len(x)) / TAXA
    for n in range(1, 13):
        f = n * hz(nota)
        if f > 9000:
            break
        f *= 2 ** (15 / 1200)
        z = signal.sosfiltfilt(signal.butter(4, max(f * 0.022, 5.0), "lowpass", fs=TAXA, output="sos"), x * np.exp(-2j * np.pi * f * t))
        z = z[2400:-2400]
        giro = np.angle(z[1:] * np.conj(z[:-1])) * TAXA / (2 * np.pi)
        energia = np.abs(z[1:]) ** 2
        media = float((giro * energia).sum() / energia.sum())
        desvios.append(1200 * math.log2((f + media) / (n * hz(nota))))
        pesos.append(float(_peso_ouvido(np.array([f]))[0]) * math.sqrt(np.sqrt(energia.mean())))
    return float(np.average(desvios, weights=pesos))


def trecho_da_altura(x: np.ndarray, modo: str) -> np.ndarray:
    """Parte da nota em que o ouvido decide a altura, para notas que morrem sozinhas."""
    if modo == "pizzicato":
        # dura de 50 ms a 1 s, conforme a corda: vale enquanto soa
        e = db(envelope(x, 0.01, 0.005))
        fim = int(np.argmax((e < e.max() - 30) & (np.arange(len(e)) > 14))) or len(e)
        return x[int(0.006 * TAXA):int(min(fim * 0.005, 0.6) * TAXA)].mean(axis=1)
    if modo == "tambor" and len(x) > 1.6 * TAXA:
        # a pele golpeada forte começa mais aguda e assenta em um quarto de segundo
        return x[int(0.25 * TAXA):int(1.6 * TAXA)].mean(axis=1)
    if modo == "tambor":
        # tambor abafado: acaba antes disso, e a janela de cima mediria quase só silêncio
        e = db(envelope(x, 0.03, 0.005))
        fim = int(np.argmax((e < e.max() - 30) & (np.arange(len(e)) > np.argmax(e)))) or len(e)
        return x[int(0.03 * TAXA):int(fim * 0.005 * TAXA)].mean(axis=1)
    return x[int(0.03 * TAXA):int(1.6 * TAXA)].mean(axis=1)
