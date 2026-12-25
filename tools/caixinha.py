"""Provas do app com uma caixinha Bluetooth ligada, medidas no som que chega a ela e no que o celular lhe conta.

Uso: SERIAL=emulator-5590 tools/.venv/bin/python tools/caixinha.py [prova ...]

  som         60 Hz, 440 Hz e 1 kHz escolhidos na tela chegam com a frequência certa
  protecao    com "Proteger a caixinha", 60 Hz sai mais baixo em uma caixinha que não alcança 60 Hz
  treme       o Treme-caixa toca na frequência do ponto dela
  botoes      pausar e tocar pelos botões dela: o app obedece, ela fica sabendo, e lê o nome da música
  rajada      as batidas de uma rajada da bateria caem no tempo
  palmas      as palmas da Sincronia caem a cada segundo exato
  nota        a primeira nota depois que a saída de som se fechou chega inteira
  encerrado   o botão dela traz a música de volta depois de o Android encerrar o app
  entra       ela liga no meio da música, que vai do celular para ela sem parar nem recomeçar
  some        ela desliga no meio da música: o app pausa, nada soa no celular, e o botão dela retoma na volta

Sem nomes, faz todas, em uns seis minutos. Antes, deixe `tools/caixinha_virtual.py` rodando e o app instalado, em português. `APP` troca o
pacote, para provar a versão de testes. Sai com erro se algo não passar.
"""

import json
import os
import re
import socket
import subprocess
import sys
import tempfile
import time

import numpy as np

import aparelho
import passeio
from aparelho import confere, falhas

APP = os.environ.get("APP", passeio.APP)
aparelho.APP = passeio.APP = APP
aparelho.TELA = f"{APP}/app.ressoa.MainActivity"
TAXA = 44_100
MUSICA = ("Für Elise", "Clássicos")
BATERIAS = ("808", "909", "Techno", "Bumbo pesado", "Bateria quebrada", "Trap", "Lo-fi", "Tamborzão", "Anos 80", "8-bit", "Só ondas",
            "Bateria acústica", "Percussão brasileira", "Percussão de orquestra")


def pede(comando: str):
    """Fala com a caixinha virtual."""
    with socket.create_connection(("127.0.0.1", 7655), 20) as canal:
        linhas = canal.makefile("rw", encoding="utf-8")
        linhas.write(comando + "\n")
        linhas.flush()
        resposta = json.loads(linhas.readline())
    if isinstance(resposta, dict) and "erro" in resposta:
        raise RuntimeError(f"{comando}: {resposta['erro']}")
    return resposta


def pareia(nome: str) -> bool:
    """A cada vez que a caixinha virtual liga, o rádio simulado lhe dá outro endereço, e o Android a vê como nova."""
    passeio.sh("cmd bluetooth_manager enable")
    passeio.sh("am start -W -a android.settings.BLUETOOTH_PAIRING_SETTINGS")
    # Ligado agora, o Bluetooth do emulador ainda reinicia uma vez antes de procurar.
    passeio.toca(nome, espera=90, pausa=2.0)

    def aceita() -> bool:
        """O nome inteiro: a tela por trás da pergunta também começa por "Pair"."""
        botao = next((p["center"] for p in passeio.pecas() if {"Pair", "Parear"} & set(passeio.nomes(p))), None)
        if botao:
            passeio.sh("input tap " + " ".join(re.findall(r"\d+", botao)))
        return botao is not None

    aparelho.espera(aceita, 20)
    time.sleep(4)
    passeio.sh("input keyevent KEYCODE_HOME")
    return aparelho.espera(lambda: pede("estado")["celular"] and "BLUETOOTH" in passeio.sh("cmd audio get-current-output-device"), 30)


def grava(segundos: float, durante=None) -> np.ndarray:
    """O lado esquerdo do que chega à caixinha enquanto [durante] acontece."""
    with tempfile.TemporaryDirectory() as pasta:
        sbc = os.path.join(pasta, "som.sbc")
        pede(f"grava {sbc}")
        if durante:
            durante()
        time.sleep(segundos)
        pede("grava")
        if not os.path.getsize(sbc):
            return np.zeros(TAXA // 100, np.float32)
        abre = ["ffmpeg", "-nostdin", "-v", "error", "-f", "sbc", "-i", sbc, "-ar", str(TAXA), "-f", "f32le", "-c:a", "pcm_f32le", "-"]
        cru = subprocess.run(abre, capture_output=True, check=True).stdout
    return np.frombuffer(cru, "<f4").reshape(-1, 2)[:, 0]


def db(valor: float) -> float:
    return 20 * float(np.log10(max(valor, 1e-9)))


def pico(x: np.ndarray) -> float:
    return db(float(np.abs(x).max()))


def frequencia(x: np.ndarray) -> float:
    """O pico do espectro, acertado entre os dois vizinhos."""
    n = 1 << 21
    espectro = np.abs(np.fft.rfft(x * np.hanning(len(x)), n))
    i = int(espectro.argmax())
    a, b, c = np.log(espectro[i - 1:i + 2] + 1e-20)
    return (i + 0.5 * (a - c) / (a - 2 * b + c)) * TAXA / n


def batidas(x: np.ndarray, longe_ms: int, iguais: bool) -> np.ndarray:
    """O segundo em que cada batida curta começa. Sendo [iguais], o começo é acertado pela semelhança com uma delas."""
    ms = TAXA // 1000
    curva = np.maximum.reduceat(np.abs(x), np.arange(0, len(x), ms))
    forte = np.percentile(curva, 99) * 0.3
    comecos, i = [], 5
    while i < len(curva) - 40:
        if curva[i] > forte and curva[i - 5:i - 1].max() < curva[i:i + 3].max() * 0.5:
            comecos.append(i * ms + int(np.argmax(np.abs(x[i * ms:(i + 1) * ms]) > forte)))
            i += longe_ms
        else:
            i += 1
    if len(comecos) < 4 or not iguais:
        return np.array(comecos) / TAXA
    modelo = x[comecos[2] - 2 * ms:comecos[2] + 8 * ms]
    certos = []
    for comeco in comecos:
        de = comeco - 5 * ms
        if de >= 0 and len(trecho := x[de:de + len(modelo) + 6 * ms]) > len(modelo):
            certos.append((de + int(np.correlate(trecho, modelo, "valid").argmax())) / TAXA)
    return np.array(certos)


def intervalos(nome: str, x: np.ndarray, certo_ms: float | None, folga_ms: float, longe_ms: int, iguais: bool) -> None:
    d = np.diff(batidas(x, longe_ms, iguais)) * 1000
    if len(d) < 4:
        confere(nome, False, "poucas batidas na gravação")
        return
    certo = certo_ms or float(np.median(d))
    detalhe = f"{len(d) + 1} batidas, intervalo de {np.median(d):.2f} ms, de {d.min():.2f} a {d.max():.2f}, desvio de {np.std(d):.2f} ms"
    confere(nome, bool(np.abs(d - certo).max() <= folga_ms), detalhe)


def sessao() -> str:
    return aparelho.sessao()[0]


def poe_a_tocar() -> None:
    passeio.musica(*MUSICA)
    # Se ela já era a do tocador pequeno, o toque no nome só abriu a tela dela.
    if sessao() != "PLAYING":
        passeio.toca("Tocar", pausa=2.0)
    if not aparelho.espera(lambda: sessao() == "PLAYING", 8):
        raise passeio.Falta("a música tocando")


def escolhe(hertz: str) -> None:
    passeio.area("Frequência")
    time.sleep(2)
    passeio.hertz(hertz)
    passeio.toca("Tocar", pausa=4.0)


def abre_caixinha(aba: str) -> None:
    passeio.toca("Caixinha", pausa=2.5)
    passeio.toca(aba, pausa=1.5)


def som() -> None:
    for hertz in ("60", "440", "1000"):
        escolhe(hertz)
        x = grava(6)[TAXA // 2:-TAXA // 2]
        passeio.toca("Parar")
        achada = frequencia(x)
        confere(f"{hertz} Hz chega à caixinha", abs(achada - float(hertz)) < 0.01, f"{achada:.3f} Hz, pico de {pico(x):.1f} dBFS")


def protecao() -> None:
    escolhe("60")
    abre_caixinha("Proteção")
    protegida = pico(grava(3)[TAXA // 2:])
    passeio.toca("Proteger a caixinha")
    passeio.toca("Desligar", pausa=2.0)
    solta = pico(grava(3)[TAXA // 2:])
    passeio.toca("Proteger a caixinha", pausa=2.0)
    de_novo = pico(grava(3)[TAXA // 2:])
    detalhe = f"60 Hz com pico de {protegida:.1f} dBFS, {solta:.1f} sem ela e {de_novo:.1f} ligada de novo"
    confere("a proteção baixa o que a caixinha não alcança", solta - protegida > 6 and abs(de_novo - protegida) < 0.5, detalhe)


def treme() -> None:
    passeio.area("Frequência")
    abre_caixinha("Treme-caixa")
    passeio.toca("Tocar o treme-caixa", pausa=4.0)
    x = grava(5)[TAXA // 2:-TAXA // 2]
    passeio.toca("Parar")
    # O ponto está escrito na tela: "153,4 Hz, Ré♯3, −24 cents".
    escrito = next((m for p in passeio.pecas() for n in passeio.nomes(p) if (m := re.match(r"([\d.,]+) Hz, ", n))), None)
    certo = float(escrito.group(1).replace(".", "").replace(",", ".")) if escrito else 0.0
    achada = frequencia(x)
    confere("o Treme-caixa toca no ponto dela", abs(achada - certo) < 0.1, f"{achada:.2f} Hz para {certo} Hz, pico de {pico(x):.1f} dBFS")


def botoes() -> None:
    poe_a_tocar()
    time.sleep(3)
    ficha = pede("ficha")
    detalhe = f"{ficha['TITLE']}, {ficha['ARTIST_NAME']}, {ficha['duracao_ms'] / 1000:.0f} s"
    confere("ela lê o nome da música", ficha["TITLE"] == MUSICA[0], detalhe)

    def vai_e_volta(onde: str) -> None:
        for botao, faz, certo, limite in (("pausa", "pausar", "PAUSED", 4.0), ("toca", "tocar", "PLAYING", 2.0)):
            inicio = time.monotonic()
            pede(botao)
            soube = aparelho.espera(lambda certo=certo: pede("ficha")["estado"] == certo, 12, passo=0.1)
            demora = time.monotonic() - inicio
            time.sleep(3)
            passou = soube and demora < limite and sessao() == certo and pede("ficha")["estado"] == certo
            confere(f"{onde}: o botão de {faz} vale, e ela fica sabendo", passou, f"em {demora:.1f} s")

    vai_e_volta("no tocador")
    passeio.toca("Junto", pausa=2.0)
    vai_e_volta("em Junto")
    passeio.sh("input keyevent KEYCODE_SLEEP")
    time.sleep(3)
    vai_e_volta("com a tela apagada")
    passeio.sh("input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard")
    pede("pausa")


def segura(peca: str, milissegundos: int) -> list[str]:
    """O comando que encosta um dedo de verdade na peça: o `input tap` do Android não segura."""
    x, y = passeio.acha(peca) or (0, 0)
    return [sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), "dedos.py"), str(milissegundos), f"{x},{y}"]


def rajada() -> None:
    passeio.area("Notas")
    passeio.toca("Bateria", pausa=1.5)
    a_vista = next((k for k in BATERIAS if passeio.acha(k, espera=0.0)), BATERIAS[0])
    passeio.rola_ate("808", na_altura_de=a_vista)
    passeio.toca("808", pausa=1.5)
    # Uma peça curta e seca: em um chiado, como o do chimbal, a medida sozinha já erra 2 ms.
    dedo = subprocess.Popen(segura("Aro", 11_000), stdout=subprocess.DEVNULL)
    time.sleep(2.5)
    intervalos("a rajada cai no tempo", grava(7), None, 1.0, longe_ms=20, iguais=True)
    dedo.wait()


def palmas() -> None:
    passeio.area("Frequência")
    abre_caixinha("Sincronia")
    passeio.toca("Bater palmas", pausa=2.5)
    x = grava(9)
    passeio.toca("Parar as palmas")
    # Cada palma é um chiado diferente: vale o primeiro instante dela.
    intervalos("as palmas caem a cada segundo", x, 1000.0, 2.0, longe_ms=500, iguais=False)


def nota() -> None:
    passeio.area("Notas")
    passeio.toca("Teclado", pausa=1.5)
    aperta = segura("Lá4", 1_500)
    confere("a saída se fecha no silêncio", aparelho.espera(lambda: pede("estado")["fluxo"] == "parado", 60, passo=1.0))
    time.sleep(2)
    forcas = []
    for _ in range(2):
        som_dela = grava(2, durante=lambda: subprocess.run(aperta, stdout=subprocess.DEVNULL, check=False))
        curva = np.maximum.reduceat(np.abs(som_dela), np.arange(0, len(som_dela), TAXA // 100))
        comeco = int(np.argmax(curva > curva.max() * 0.1))
        forcas.append((db(float(curva[comeco:comeco + 5].max())), int((curva > curva.max() * 0.1).sum()) * 10))
    (forca, dura), (forca_2, dura_2) = forcas
    confere("a primeira nota chega inteira", abs(forca - forca_2) < 1.0 and dura > dura_2 - 100,
            f"ataque de {forca:.1f} dBFS e {dura} ms de som; a segunda, {forca_2:.1f} dBFS e {dura_2} ms")


def encerrado() -> None:
    poe_a_tocar()
    time.sleep(4)
    pede("pausa")
    time.sleep(4)
    passeio.sh("input keyevent KEYCODE_HOME")
    time.sleep(2)
    aparelho.encerra()
    pede("toca")
    time.sleep(6)
    alto = pico(grava(3))
    voltou = sessao() == "PLAYING" and alto > -30
    confere("o botão dela traz a música de volta com o app encerrado", voltou, f"pico de {alto:.1f} dBFS")
    pede("pausa")


def entra() -> None:
    celular = pede("estado")["celular"]
    poe_a_tocar()
    pede("desliga")
    aparelho.espera(lambda: sessao() == "PAUSED", 5, passo=0.2)
    passeio.sh("cmd media_session dispatch play")
    confere("sem ela, a música sai no celular", aparelho.espera(lambda: aparelho.volume(1) > -50, 10))
    antes, relogio = aparelho.sessao()[1], time.monotonic()
    pede(f"liga {celular}")
    chegou = aparelho.espera(lambda: pico(grava(1)) > -30, 20)
    confere("ela liga, e a música passa a sair nela", chegou, f"em até {time.monotonic() - relogio:.0f} s")
    depois, passou = aparelho.sessao()[1], time.monotonic() - relogio
    confere("sem parar", sessao() == "PLAYING", sessao())
    confere("nem recomeçar", abs(depois - antes - passou) < 4, f"em {passou:.1f} s de relógio, andou {depois - antes:.1f} s")
    pede("pausa")


def some() -> None:
    poe_a_tocar()
    time.sleep(3)
    celular = pede("estado")["celular"]
    pede("desliga")
    confere("a música pausa quando ela desliga", aparelho.espera(lambda: sessao() == "PAUSED", 3, passo=0.2))
    alto = aparelho.volume(4)
    confere("nada soa no celular", alto < -70, f"{alto:.1f} dBFS")
    pede(f"liga {celular}")
    time.sleep(6)
    confere("ela volta, e a música espera", sessao() == "PAUSED")
    pede("toca")
    time.sleep(4)
    alto = pico(grava(2))
    confere("o botão dela retoma", sessao() == "PLAYING" and alto > -30, f"pico de {alto:.1f} dBFS")
    pede("pausa")


PROVAS = {f.__name__: f for f in (som, protecao, treme, botoes, rajada, palmas, nota, encerrado, entra, some)}


def main() -> int:
    pedidas = sys.argv[1:] or list(PROVAS)
    if any(p not in PROVAS for p in pedidas):
        print(__doc__)
        return 64
    estado = pede("estado")
    if not estado["celular"] and not pareia(estado["nome"]):
        print("a caixinha virtual não ligou ao celular")
        return 1
    passeio.sh("cmd audio set-volume 3 15")
    print(f"{APP} com {estado['nome']}")
    for prova in pedidas:
        try:
            PROVAS[prova]()
        except (passeio.Falta, RuntimeError) as erro:
            confere(prova, False, f"parou em: {erro}")
    print(f"{len(falhas)} falhas" + (": " + "; ".join(falhas) if falhas else ""))
    return 1 if falhas else 0


if __name__ == "__main__":
    raise SystemExit(main())
