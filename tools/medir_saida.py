"""Grava a saída virtual de som do emulador e mede a frequência que está saindo de verdade.

Uso: tools/.venv/bin/python tools/medir_saida.py [segundos] [esperada_hz] [arquivo.wav]

Só com os segundos, mostra o que mediu. Com a frequência esperada, sai com erro se passar de 0,1 Hz.
"""

import os
import subprocess
import sys
import tempfile

import numpy as np
import soundfile as sf

SAIDA = os.environ.get("SAIDA", "ressoa_teste")


def grava(segundos: float, destino: str) -> None:
    """Grava só a saída de teste. Sem ela, o gravador cairia sozinho em outra do computador, até no microfone."""
    saidas = subprocess.run(["pactl", "list", "short", "sinks"], capture_output=True, text=True, check=True).stdout
    if SAIDA not in saidas.split():
        sys.exit(f"a saída {SAIDA} não existe: ligue o emulador com tools/emulador.sh")
    comando = ["timeout", "--signal=INT", str(segundos), "pw-record", "--target", SAIDA, "-P", "{ stream.capture.sink=true }",
               "--rate", "48000", "--channels", "2", "--format", "f32", destino]
    subprocess.run(comando, capture_output=True, check=False)


def frequencia(x: np.ndarray, taxa: int) -> float:
    """Pico da FFT refinado pela diferença de fase entre duas janelas vizinhas: erro bem menor que 0,001 Hz em som puro."""
    n = min(len(x) // 2, 1 << 17)
    passo = n // 4
    meio = (len(x) - n - passo) // 2
    janela = np.blackman(n)
    a = np.fft.rfft(x[meio:meio + n] * janela)
    b = np.fft.rfft(x[meio + passo:meio + passo + n] * janela)
    k = int(np.argmax(np.abs(a[1:]))) + 1
    esperado = 2 * np.pi * k * passo / n
    desvio = np.angle(b[k]) - np.angle(a[k]) - esperado
    desvio -= 2 * np.pi * round(desvio / (2 * np.pi))
    return (esperado + desvio) / (2 * np.pi * passo) * taxa


def emenda(x: np.ndarray, menor: int = 2) -> tuple[np.ndarray, int]:
    """Os dois canais sem os pedaços que o emulador enfia neles, e quantos eram.

    Quando a ponte de som do emulador se atrasa, ela completa a saída com um chiado de ±2 passos de 16 bits, quase sempre 34 amostras a cada
    quatro blocos do Android. O som do app continua depois dele no ponto exato em que parou, e o app não anota falha nenhuma. O corte que
    ainda sobrar aqui não é desse tipo.

    Um som puro no volume máximo nunca passa duas amostras seguidas nesse nível, nos dois canais. Música pode passar: use [menor] 4.
    """
    chiado = np.all(np.abs(np.abs(x) * 32768 - 2) < 0.25, axis=1)
    alto = np.abs(x).max(axis=1)
    bordas = np.flatnonzero(np.diff(np.concatenate([[0], chiado.astype(np.int8), [0]])))
    fica = np.ones(len(x), bool)
    enfiados = 0
    for a, b in zip(bordas[::2], bordas[1::2]):
        # Em um trecho quase calado, o próprio som pode ficar nesse nível por um instante: ali só sai o que é longo.
        cercado = max(alto[max(0, a - 60):a].max(initial=0), alto[b:b + 60].max(initial=0)) > 2e-3
        if b - a >= (menor if cercado else 16):
            fica[a:b] = False
            enfiados += 1
    return x[fica], enfiados


def trecho_inteiro(x: np.ndarray) -> tuple[int, int, int]:
    """Maior trecho sem corte, e quantos cortes há na gravação.

    Num som puro, cada amostra se calcula pelas duas anteriores; onde a conta não fecha, algum pedaço se perdeu ou se repetiu.
    """
    n = len(x)
    giro = float(np.dot(x[1:-1], x[2:] + x[:-2]) / max(np.dot(x[1:-1], x[1:-1]), 1e-20))
    resto = np.abs(x[2:] - giro * x[1:-1] + x[:-2])
    ruins = np.where(resto > max(8 * np.median(resto), 1e-3 * np.max(np.abs(x))))[0] + 1
    bordas = np.concatenate([[0], ruins, [n - 1]])
    vaos = np.diff(bordas)
    k = int(np.argmax(vaos))
    return int(bordas[k]) + 2, int(bordas[k + 1]) - 2, int(np.sum(vaos[1:-1] > 480)) + (1 if len(ruins) else 0)


def main() -> int:
    segundos = float(sys.argv[1]) if len(sys.argv) > 1 else 4.0
    esperada = float(sys.argv[2]) if len(sys.argv) > 2 else None
    arquivo = sys.argv[3] if len(sys.argv) > 3 else tempfile.NamedTemporaryFile(suffix=".wav", delete=False).name
    grava(segundos, arquivo)
    x, taxa = sf.read(arquivo, always_2d=True)
    pico = float(np.max(np.abs(x))) if len(x) else 0.0
    if pico < 1e-4:
        print(f"silêncio na saída (pico {pico:.6f}, {len(x) / taxa:.2f} s gravados)")
        return 2
    # No começo o gravador ainda está se ligando à saída.
    inteiro, enfiados = emenda(x[taxa // 5:])
    onda = inteiro.mean(axis=1)
    inicio, fim, cortes = trecho_inteiro(onda)
    duracao = (fim - inicio) / taxa
    print(f"gravação de {len(x) / taxa:.2f} s em {arquivo}, pico {20 * np.log10(pico):.1f} dBFS; "
          f"pedaços enfiados pelo emulador: {enfiados}, cortes no som do app: {cortes}")
    if duracao < 0.5:
        print(f"NÃO PASSA: o maior trecho sem corte tem só {duracao:.2f} s")
        return 2
    hz = frequencia(onda[inicio:fim], taxa)
    print(f"{hz:.4f} Hz, medidos em {duracao:.2f} s seguidos sem corte")
    if esperada is None:
        return 0
    erro = abs(hz - esperada)
    print(f"esperado {esperada:g} Hz, erro {erro:.4f} Hz: {'passa' if erro <= 0.1 else 'NÃO PASSA'}")
    return 0 if erro <= 0.1 else 1


if __name__ == "__main__":
    raise SystemExit(main())
