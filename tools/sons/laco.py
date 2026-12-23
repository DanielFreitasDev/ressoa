"""Loop sem emenda: escolhe o trecho, grava o cruzamento no arquivo e iguala nível e brilho dentro dele.

O motor só pula de `fim` para `inicio`. Para isso funcionar, o final do loop termina exatamente com o áudio
que vem antes de `inicio`, e depois de `fim` o arquivo segue com uma cópia do começo do loop.
"""

from __future__ import annotations

from dataclasses import dataclass

import numpy as np
from scipy import ndimage, signal

from comum import TAXA, db, hz

COLA = int(0.012 * TAXA)      # emenda final, entre dois trechos já praticamente iguais
GUARDA = int(0.055 * TAXA)    # fim do loop em que só soa a cópia do trecho anterior a `inicio`
ESPERA = int(0.8 * TAXA)       # quanto o loop pode começar mais tarde em busca de um trecho melhor
SOBRA = 256                   # quadros depois de `fim`, para a interpolação do motor

_JANELA, _SALTO = 4096, 1024
# limites das faixas, em múltiplos da frequência da nota: os primeiros harmônicos ficam cada um na sua
_FAIXAS = np.array([0, 1.5, 2.5, 4.5, 8.5, 16.5, 32.5, 64.5])


@dataclass
class Loop:
    audio: np.ndarray
    inicio: int
    fim: int
    semelhanca: float
    medidas: Emenda


def _pares(x: np.ndarray, nota: float, de: int, ate: int, curto: float, longo: float, cruza: int,
           espera: int) -> list[tuple[int, int, float]]:
    """Pares (início, fim) cujas vizinhanças mais se parecem na forma de onda e no nível, do melhor para o pior."""
    mono = x.mean(axis=1)
    # realça os agudos: é neles que uma troca de fase aparece como mudança de timbre
    realce = signal.sosfilt(signal.butter(1, min(3 * hz(nota), 4000), "highpass", fs=TAXA, output="sos"), mono) + 0.25 * mono
    meia = int(max(0.09 * TAXA, 6 * TAXA / hz(nota)))
    minimo, maximo = int(curto * TAXA), int(longo * TAXA)
    nivel = np.concatenate([[0], np.cumsum(realce ** 2)])
    achados = []
    primeiro = max(de + cruza, meia)
    ultimo = min(ate, len(x) - meia)
    passo = int(0.02 * TAXA)
    for s in range(primeiro, max(primeiro + 1, min(ultimo - minimo, primeiro + espera)), passo):
        a, b = s + minimo, min(s + maximo, ultimo)
        if b - a < TAXA // 100:
            break
        molde = realce[s - meia:s + meia]
        alvo = realce[a - meia:b + meia]
        cruzada = signal.fftconvolve(alvo, molde[::-1], mode="valid")
        energia = nivel[a - meia + 2 * meia:b + meia + 1] - nivel[a - meia:b - meia + 1]
        propria = molde @ molde + 1e-20
        n = min(len(cruzada), len(energia))
        r = cruzada[:n] / np.sqrt(energia[:n] * propria + 1e-20)
        degrau = np.abs(10 * np.log10((energia[:n] + 1e-20) / propria))
        # loops mais longos repetem menos vezes por segundo e chamam menos atenção; começo cedo economiza memória
        pontos = r - 0.02 * degrau + 0.04 * (a + np.arange(n) - s) / TAXA - 0.05 * (s - primeiro) / TAXA
        k = int(np.argmax(pontos))
        achados.append((float(pontos[k]), s, a + k, float(r[k])))
    if not achados:
        raise ValueError("sustentação curta demais para um loop")
    saida: list[tuple[int, int, float]] = []
    for _, s, e, r in sorted(achados, reverse=True):
        if all(abs(s - v[0]) > 0.07 * TAXA or abs(e - v[1]) > 0.15 * TAXA for v in saida):
            saida.append((s, e, r))
    return saida


def _cruzamento(n: int, semelhanca: float) -> tuple[np.ndarray, np.ndarray]:
    """Pesos que mantêm a potência constante para dois sinais com essa semelhança (1 = iguais, 0 = sem relação)."""
    t = 0.5 - 0.5 * np.cos(np.pi * np.linspace(0, 1, n))
    sai, entra = np.cos(t * np.pi / 2), np.sin(t * np.pi / 2)
    ajuste = 1 / np.sqrt(1 + 2 * max(semelhanca, 0) * sai * entra)
    return (sai * ajuste)[:, None], (entra * ajuste)[:, None]


def _atrasos(sai: np.ndarray, entra: np.ndarray, nota: float) -> np.ndarray:
    """Quanto `entra` está atrasado em relação a `sai`, em quadros, ao longo do cruzamento.

    Dois trechos da mesma nota nunca têm a mesma altura exata. Em meio segundo a diferença vira meia volta de
    fase, e a soma quase some. Seguir o atraso permite corrigir isso antes de misturar.
    """
    periodo = TAXA / hz(nota)
    filtro = signal.butter(2, min(5 * hz(nota), 9000), "lowpass", fs=TAXA, output="sos")
    a, b = (signal.sosfiltfilt(filtro, v.mean(axis=1)) for v in (sai, entra))
    meia = int(max(0.012 * TAXA, 1.5 * periodo))
    raio = max(2, int(0.45 * periodo) + 1)
    centros = np.arange(meia + 2 * raio, len(a) - meia - 2 * raio, int(0.004 * TAXA))
    if len(centros) < 4:
        return np.zeros(len(a))

    def mede_em(c: int, palpite: float) -> tuple[float, float]:
        p = a[c - meia:c + meia]
        d0 = int(round(palpite))
        ds = np.arange(d0 - raio, d0 + raio + 1)
        ds = ds[(c - meia + ds >= 0) & (c + meia + ds <= len(b))]
        if len(ds) < 3:
            return palpite, 0.0
        r = np.array([p @ (q := b[c - meia + d:c + meia + d]) / np.sqrt((p @ p) * (q @ q) + 1e-20) for d in ds])
        # perto do palpite conta um pouco mais, para não pular um período
        k = int(np.argmax(r - 0.1 * ((ds - palpite) / raio) ** 2))
        if 0 < k < len(r) - 1:
            den = r[k - 1] - 2 * r[k] + r[k + 1]
            return ds[k] + (0.5 * (r[k - 1] - r[k + 1]) / den if den else 0), float(r[k])
        return float(ds[k]), float(r[k])

    # o par foi escolhido para coincidir no fim do cruzamento: o seguimento anda de lá para trás
    valor, d, seguro = 0.0, np.zeros(len(centros)), np.zeros(len(centros))
    for i in range(len(centros) - 1, -1, -1):
        novo, r = mede_em(int(centros[i]), valor)
        if r > 0.6:
            valor = novo
        d[i], seguro[i] = valor, max(r, 0.05)
    base = np.polynomial.chebyshev.chebvander(np.linspace(-1, 1, len(centros)), 5)
    pesos, *_ = np.linalg.lstsq(base * seguro[:, None], d * seguro, rcond=None)
    return np.interp(np.arange(len(a)), centros, base @ pesos)


def _desloca(x: np.ndarray, posicoes: np.ndarray) -> np.ndarray:
    """Lê `x` em posições fracionárias, com 4x de sobreamostragem para não perder agudos."""
    fino = signal.resample_poly(x, 4, 1, axis=0, window=("kaiser", 10.0))
    return np.column_stack([ndimage.map_coordinates(fino[:, c], [posicoes * 4], order=3, mode="nearest") for c in range(x.shape[1])])


def _mistura(x: np.ndarray, s: int, e: int, cruza: int, nota: float, semelhanca: float) -> np.ndarray:
    """Cruzamento entre o fim do loop e o trecho que vem antes do começo, já com as fases alinhadas."""
    n = cruza - GUARDA
    folga = 400
    sai, entra = x[e - cruza - folga:e - GUARDA + folga], x[s - cruza - folga:s - GUARDA + folga]
    if s - cruza - folga < 0 or e - GUARDA + folga > len(x):
        folga = 0
        sai, entra = x[e - cruza:e - GUARDA], x[s - cruza:s - GUARDA]
    atraso = _atrasos(sai, entra, nota)[folga:folga + n]
    # cada lado se desloca só onde quase não soa; onde soa sozinho, fica como foi gravado
    w = 0.5 - 0.5 * np.cos(np.pi * np.linspace(0, 1, n))
    i = np.arange(n) + folga
    a = _desloca(sai, i - atraso * w)
    b = _desloca(entra, i + atraso * (1 - w))
    g_sai, g_entra = _cruzamento(n, semelhanca)
    return a * g_sai + b * g_entra


def _iguala(z: np.ndarray, inicio: int, volta: int, rampa: int, nota: float) -> np.ndarray:
    """Tira a variação lenta de nível de cada faixa de frequência, com ganhos que se repetem a cada volta."""
    canais = []
    for c in range(z.shape[1]):
        _, _, e = signal.stft(z[:, c], TAXA, nperseg=_JANELA, noverlap=_JANELA - _SALTO)
        canais.append(e)
    e = np.array(canais)
    f = np.fft.rfftfreq(_JANELA, 1 / TAXA)
    t = np.arange(e.shape[2]) * _SALTO
    energia = (np.abs(e) ** 2).sum(axis=0)
    dentro = (t >= inicio) & (t < inicio + volta)
    fase = ((t - inicio) % volta) / volta
    centros, ganhos = [], []
    total = energia[:, dentro].mean(axis=1).sum()
    # nas notas graves as faixas não podem ser mais finas do que a análise enxerga
    limites = np.append(_FAIXAS * max(hz(nota), 60), 24000.0)
    limites = np.append(limites[limites < 20000], 24000.0)
    for a, b in zip(limites[:-1], limites[1:]):
        linhas = (f >= a) & (f < b)
        faixa = energia[linhas].sum(axis=0)
        if faixa[dentro].mean() < total * 1e-7:
            continue
        # curva lenta e periódica: média e as primeiras harmônicas da volta
        ordem = max(2, int(volta / TAXA * 2.6))   # até 2,6 Hz: mais lento que qualquer vibrato
        base = [np.ones(dentro.sum())] + [g(2 * np.pi * k * fase[dentro]) for k in range(1, ordem + 1) for g in (np.cos, np.sin)]
        y = 0.5 * np.log(faixa[dentro] + 1e-20)
        pesos, *_ = np.linalg.lstsq(np.array(base).T, y, rcond=None)
        curva = sum(p * v for p, v in zip(pesos[1:], [g(2 * np.pi * k * fase) for k in range(1, ordem + 1) for g in (np.cos, np.sin)]))
        # o ganho vale no centro de energia da faixa, que é onde está o harmônico
        peso = energia[linhas][:, dentro].sum(axis=1)
        centros.append(np.exp((peso * np.log(np.maximum(f[linhas], 20))).sum() / peso.sum()))
        ganhos.append(np.exp(np.clip(-curva, -1.0, 1.0)))
    if not centros:
        return z
    ganho = np.array(ganhos)
    # antes do loop os ganhos entram aos poucos, para o ataque ficar como foi tocado
    entrada = np.clip((t - (inicio - GUARDA - rampa)) / rampa, 0, 1)
    ganho = ganho ** entrada
    linha = np.log2(np.maximum(f, 20))
    mapa = np.array([np.interp(linha, np.log2(centros), ganho[:, k]) for k in range(ganho.shape[1])]).T
    saida = np.empty_like(z)
    for c in range(z.shape[1]):
        _, y = signal.istft(e[c] * mapa, TAXA, nperseg=_JANELA, noverlap=_JANELA - _SALTO)
        saida[:, c] = y[:len(z)]
    return saida


def _grava(x: np.ndarray, nota: float, s: int, e: int, semelhanca: float, cruza: int) -> Loop:
    volta = e - s
    corpo = x[s:e].copy()
    corpo[-cruza:-GUARDA] = _mistura(x, s, e, cruza, nota, semelhanca)
    corpo[-GUARDA:] = x[s - GUARDA:s]
    longo = np.vstack([x[:s], corpo, corpo, corpo])
    igual = _iguala(longo, s, volta, rampa=int(0.2 * TAXA), nota=nota)
    final = igual[:e].copy()
    t = np.linspace(0, 1, COLA)[:, None]
    final[-COLA:] = final[-COLA:] * (1 - t) + final[s - COLA:s] * t
    audio = np.vstack([final, final[s:s + SOBRA]])
    return Loop(audio, s, e, semelhanca, mede(audio, s, e))


def monta(x: np.ndarray, nota: float, de: int, ate: int, curto: float = 1.0, longo: float = 2.2, cruza: float = 0.35) -> Loop:
    """`x` começa no ataque; `de`..`ate` é a sustentação aproveitável, em quadros.

    A semelhança das pontas não garante uma volta parelha: os melhores pares são montados e medidos, e fica
    o primeiro sem defeito, ou o de menor defeito.
    """
    cruza_q = int(cruza * TAXA)
    while cruza_q > 0.12 * TAXA and ate - de < cruza_q + int((curto + 0.1) * TAXA):
        cruza_q = int(cruza_q * 0.8)
    melhor, vistos = None, set()
    for espera, cruza_q in ((ESPERA, cruza_q), (3 * ESPERA, cruza_q), (3 * ESPERA, max(int(0.6 * cruza_q), int(0.12 * TAXA)))):
        for s, e, r in _pares(x, nota, de, ate, curto, longo, cruza_q, espera)[:6]:
            if (s, e) in vistos:
                continue
            vistos.add((s, e))
            novo = _grava(x, nota, s, e, r, cruza_q)
            if melhor is None or novo.medidas.defeito() < melhor.medidas.defeito():
                melhor = novo
            if melhor.medidas.defeito() == 0:
                return melhor
    return melhor


def desenrola(audio: np.ndarray, inicio: int, fim: int, voltas: int = 3) -> np.ndarray:
    """O que o motor toca: o começo e `voltas` repetições do loop."""
    return np.vstack([audio[:fim]] + [audio[inicio:fim]] * (voltas - 1))


# ---------- medidas da emenda ----------

# Degrau de nível: 1 dB é o menor que se percebe em som contínuo. Se a nota já varia mais que isso sozinha
# (arco, sopro, vibrato), vale o maior degrau natural dela.
DEGRAU_DB = 1.0
# Brilho: diferença média por terço de oitava entre janelas vizinhas de 60 ms. O chiado do arco já dá de 2 a 4 dB.
BRILHO_DB = 2.0
TIMBRE_DB = 2.5         # espectro médio do cruzamento contra o do resto da volta: acusa harmônico que some por fase
ESTALO = 1.5            # salto na emenda / maior salto de dentro do loop; um degrau de verdade passa de 3
RESPIRACAO_DB = 3.0     # variação de nível em janelas de 200 ms ao longo da volta
SOLAVANCO_DB = 1.5      # janelas de 60 ms: o maior desvio contra o que 80% da volta já varia
TRECHO_EMENDA = 0.42   # segundos antes de `fim` em que o cruzamento foi gravado, com folga


@dataclass
class Emenda:
    nivel_db: float         # maior degrau de nível entre janelas vizinhas de 60 ms na região da emenda
    nivel_natural: float    # o mesmo, no resto da volta
    brilho_db: float        # diferença do espectro por terço de oitava entre janelas vizinhas, na emenda
    brilho_natural: float
    timbre_db: float        # espectro médio da região da emenda contra o do resto da volta
    estalo: float           # salto na emenda dividido pelo maior salto dentro do loop
    respiracao_db: float    # variação lenta de nível ao longo de uma volta
    solavanco_db: float     # um pulo de nível que se destaca dos outros balanços da volta e volta a cada repetição

    def limites(self) -> dict[str, tuple[float, float]]:
        """Medida e limite de cada item. O natural da própria nota conta: um degrau igual aos dela não se destaca."""
        return {"degrau": (self.nivel_db, max(DEGRAU_DB, self.nivel_natural)),
                "brilho": (self.brilho_db, max(BRILHO_DB, 1.25 * self.brilho_natural)),
                "timbre": (self.timbre_db, TIMBRE_DB), "estalo": (self.estalo, ESTALO), "respiração": (self.respiracao_db, RESPIRACAO_DB),
                "solavanco": (self.solavanco_db, SOLAVANCO_DB)}

    def aprovada(self) -> bool:
        return all(v <= m for v, m in self.limites().values())

    def defeito(self) -> float:
        """Quanto passa de 92% dos limites, somado. Zero quando não há o que melhorar."""
        return sum(max(0.0, v / (0.92 * m) - 1) for v, m in self.limites().values())


def _tercos(t: np.ndarray) -> np.ndarray:
    n = len(t)
    p = (np.abs(np.fft.rfft(t * np.hanning(n)[:, None], axis=0)) ** 2).sum(axis=1)
    f = np.fft.rfftfreq(n, 1 / TAXA)
    limites = 100 * 2 ** (np.arange(0, 23) / 3)
    soma = np.concatenate([[0], np.cumsum(p)])
    i = np.searchsorted(f, limites)
    return soma[i[1:]] - soma[i[:-1]]


def _distancia(a: np.ndarray, b: np.ndarray) -> float:
    """Diferença média em dB entre dois espectros, contando só o que está a até 50 dB do mais forte."""
    teto = max(a.max(), b.max())
    piso = teto * 1e-5
    d = 10 * np.log10((a + piso) / (b + piso))
    w = np.maximum(a, b) > piso
    return float(np.sqrt((d[w] ** 2).mean())) if w.any() else 0.0


def mede(audio: np.ndarray, inicio: int, fim: int) -> Emenda:
    """Compara a região da emenda, onde o cruzamento foi gravado, com o que a nota faz sozinha no resto da volta."""
    z = desenrola(audio, inicio, fim, 3)
    volta = fim - inicio
    janela = int(0.06 * TAXA)
    limite = fim - int(TRECHO_EMENDA * TAXA)

    def degrau(c: int) -> float:
        a, b = z[c - janela:c], z[c:c + janela]
        return float(abs(db(np.sqrt((a ** 2).mean())) - db(np.sqrt((b ** 2).mean()))))

    def brilho(c: int) -> float:
        return _distancia(_tercos(z[c - janela:c]), _tercos(z[c:c + janela]))

    passo = int(0.01 * TAXA)
    fora = range(max(janela, inicio - int(0.2 * TAXA)), limite - janela, passo)
    dentro = [*range(limite + janela, fim + janela // 2, passo), fim]
    residuo = np.abs(np.diff(z, 3, axis=0)).max(axis=1)      # quase nulo em onda suave, grande em um degrau
    comum = np.quantile(residuo[inicio:fim - 10], 0.9995)
    bloco = int(0.1 * TAXA)
    giro = audio[inicio:fim]
    n = np.array([np.sqrt((np.take(giro, np.arange(k, k + 2 * bloco), axis=0, mode="wrap") ** 2).mean()) for k in range(0, volta,
                                                                                                                        bloco // 2)])

    curto = int(0.06 * TAXA)
    e = db(np.array([np.sqrt((np.take(giro, np.arange(k, k + curto), axis=0, mode="wrap") ** 2).mean()) for k in range(0, volta,
                                                                                                                       curto // 4)]))
    balanco = np.abs(e - np.median(e))

    def espectro(a: int, b: int) -> np.ndarray:
        return np.mean([_tercos(z[c:c + 2 * janela]) for c in range(a, b - 2 * janela, janela)], axis=0)

    return Emenda(max(map(degrau, dentro)), max(map(degrau, fora)),
                  float(np.quantile([brilho(c) for c in dentro], 0.9)), float(np.quantile([brilho(c) for c in fora], 0.95)),
                  _distancia(espectro(limite, fim), espectro(inicio, limite)),
                  float(residuo[fim - 5:fim + 5].max() / (comum + 1e-12)), float(np.ptp(db(n))),
                  float(balanco.max() - np.quantile(balanco, 0.8)))
