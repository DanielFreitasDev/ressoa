"""Provas do app instalado em um emulador ou celular ligado por USB: o que só dá para ver com o Android de verdade embaixo.

Uso: SERIAL=emulator-5590 tools/.venv/bin/python tools/aparelho.py <prova> [opções]

  abertura [vezes]         tempo de abrir do zero até a primeira tela (padrão: 10 vezes)
  quadros [segundos]       quadros por segundo da tela e tempo entre quadros, com o que estiver aberto (padrão: 20 s)
  memoria                  memória do app agora
  acaso [eventos]          toques ao acaso com o `monkey` (padrão: 100.000)
  toca [minutos]           toca uma música em laço e acompanha som, memória e quedas (padrão: 120)
  interrupcoes [minutos]   ligação, fone tirado, rotação, tela apagada pelos minutos pedidos (padrão: 10), app encerrado e reaberto

O som é medido na saída virtual `ressoa_teste`, que `tools/emulador.sh` cria. Cada prova sai com erro se algo não passar.
"""

import os
import re
import statistics
import subprocess
import sys
import tempfile
import time

import numpy as np
import soundfile as sf

from medir_saida import grava

APP = "io.github.danielfreitasdev.ressoa"
TELA = f"{APP}/app.ressoa.MainActivity"
SERIAL = os.environ.get("SERIAL", "emulator-5590")
ADB = os.path.join(os.environ.get("ANDROID_HOME", os.path.expanduser("~/Android/Sdk")), "platform-tools/adb")

falhas: list[str] = []


def adb(*partes: str) -> str:
    return subprocess.run([ADB, "-s", SERIAL, *partes], capture_output=True, text=True, check=False).stdout


def sh(comando: str) -> str:
    return adb("shell", comando)


def confere(nome: str, passou: bool, detalhe: str = "") -> None:
    print(f"  {'passa' if passou else 'NÃO PASSA'}: {nome}" + (f" ({detalhe})" if detalhe else ""), flush=True)
    if not passou:
        falhas.append(nome)


def processo() -> str:
    return sh(f"pidof {APP}").strip()


def espera(condicao, segundos: float, passo: float = 0.5) -> bool:
    fim = time.monotonic() + segundos
    while time.monotonic() < fim:
        if condicao():
            return True
        time.sleep(passo)
    return False


def quedas() -> list[str]:
    return [linha for linha in adb("logcat", "-d", "-b", "crash,main,system").splitlines()
            if ("FATAL EXCEPTION" in linha or "ANR in " + APP in linha or "Fatal signal" in linha)]


def memoria() -> dict[str, int]:
    """Megabytes por parte. PSS divide entre os apps o que eles usam juntos: é o número que o Android cobra do app."""
    texto = sh(f"dumpsys meminfo {APP}")
    achados = {nome: re.search(padrao, texto) for nome, padrao in {
        "PSS": r"TOTAL PSS:\s+(\d+)", "RSS": r"TOTAL RSS:\s+(\d+)", "Java": r"Java Heap:\s+(\d+)", "nativo": r"Native Heap:\s+(\d+)",
        "gráficos": r"Graphics:\s+(\d+)"}.items()}
    return {nome: int(m.group(1)) // 1024 for nome, m in achados.items() if m}


def volume(segundos: float = 2.0) -> float:
    """O quanto sai na saída de som do computador, em dBFS."""
    with tempfile.NamedTemporaryFile(suffix=".wav") as arquivo:
        grava(segundos, arquivo.name)
        x, _ = sf.read(arquivo.name, always_2d=True)
    return 20 * np.log10(max(float(np.sqrt(np.mean(x ** 2))) if len(x) else 0.0, 1e-6))


def sessao() -> tuple[str, float]:
    """O que o Android sabe do nosso tocador: estado e ponto da música em segundos."""
    bloco = sh("dumpsys media_session").split(f"package={APP}")
    if len(bloco) < 2:
        return "sem sessão", 0.0
    m = re.search(r"state=PlaybackState \{state=(\w+).*?position=(\d+)", bloco[1])
    return (m.group(1), int(m.group(2)) / 1000) if m else ("sem estado", 0.0)


def tocando() -> bool:
    return sessao()[0].startswith("PLAYING")


def abre() -> int:
    texto = sh(f"am start -W -n {TELA}")
    m = re.search(r"TotalTime: (\d+)", texto)
    return int(m.group(1)) if m else -1


def abertura(vezes: int = 10) -> None:
    tempos = []
    for _ in range(vezes):
        sh(f"am force-stop {APP}")
        time.sleep(1.5)
        tempos.append(abre())
        time.sleep(1.0)
    tempos.sort()
    print(f"abertura do zero, {vezes} vezes: mediana {statistics.median(tempos):.0f} ms, de {tempos[0]} a {tempos[-1]} ms")
    confere("abre em até 1 s", statistics.median(tempos) <= 1000)


def quadros(segundos: float = 20.0) -> None:
    """Lê do SurfaceFlinger, o programa do Android que junta as camadas na tela, o tempo entre um quadro mostrado e o seguinte."""
    sh("dumpsys SurfaceFlinger --timestats -clear -enable")
    time.sleep(segundos)
    texto = sh("dumpsys SurfaceFlinger --timestats -dump -disable")
    achou = False
    for bloco in texto.split("layerName = ")[1:]:
        nome = bloco.splitlines()[0]
        total = re.search(r"totalFrames = (\d+)", bloco)
        if APP not in nome or not total or int(total.group(1)) < segundos * 5:
            continue
        vaos = re.search(r"present2present histogram is as below:\s*\n(.*)", bloco)
        pares = [(int(a), int(b)) for a, b in re.findall(r"(\d+)ms=(\d+)", vaos.group(1))] if vaos else []
        soma = sum(b for _, b in pares)
        if not soma:
            continue
        achou = True
        conta, p95 = 0, 0
        for ms, quantos in pares:
            conta += quantos
            if conta >= 0.95 * soma:
                p95 = ms
                break
        perdidos = re.search(r"droppedFrames = (\d+)", bloco)
        media = sum(a * b for a, b in pares) / soma
        print(f"  {nome[:70]}: {soma / segundos:.1f} quadros por segundo, entre quadros {media:.1f} ms em média e até {p95} ms em 95%, "
              f"perdidos {perdidos.group(1) if perdidos else '?'}")
        confere("60 quadros por segundo", soma / segundos >= 59)
    if not achou:
        confere("camada do app na tela", False)


def acaso(eventos: int = 100_000) -> None:
    adb("logcat", "-b", "all", "-c")
    antes = memoria()
    # Sem teclas do sistema nem de volume: a prova é o nosso app, e não o Android.
    texto = sh(f"monkey -p {APP} --throttle 5 --pct-syskeys 0 --pct-anyevent 0 --pct-appswitch 1 --pct-majornav 0 "
               f"--ignore-security-exceptions -s 20261223 {eventos} 2>&1")
    m = re.search(r"Events injected: (\d+)", texto)
    feitos = int(m.group(1)) if m else 0
    confere(f"{eventos} toques ao acaso sem travar", feitos >= eventos and "CRASH" not in texto and "NOT RESPONDING" not in texto,
            f"{feitos} feitos")
    achadas = quedas()
    confere("nenhuma queda no registro do Android", not achadas, "; ".join(achadas[:3]))
    print(f"  memória: {antes} antes, {memoria()} depois")


def toca(minutos: int = 120) -> None:
    """A música já deve estar tocando, em laço."""
    adb("logcat", "-b", "all", "-c")
    confere("há música tocando", tocando())
    pid = processo()
    linhas, mudos = [], 0
    for minuto in range(minutos + 1):
        som, m = volume(2.0), memoria()
        mudos += som < -70
        linhas.append(m)
        if minuto % 10 == 0:
            print(f"  {minuto:3d} min: som {som:.1f} dBFS, memória {m}, {sessao()[0]}", flush=True)
        if minuto < minutos:
            time.sleep(max(0.0, 60 - 2.8))
    confere("o som não parou nenhuma vez", mudos == 0, f"{mudos} medidas mudas")
    confere("é o mesmo processo do começo ao fim", processo() == pid)
    confere("nenhuma queda no registro do Android", not quedas())
    # O começo aquece caches e compila código: a conta de vazamento vai do décimo minuto ao fim.
    meio = [m["PSS"] for m in linhas[min(10, minutos // 4):] if "PSS" in m]
    horas = max(len(meio) - 1, 1) / 60
    subida = float(np.polyfit(np.arange(len(meio)), meio, 1)[0]) * 60 if len(meio) > 2 else 0.0
    print(f"  PSS de {min(meio)} a {max(meio)} MB em {horas:.1f} h, {subida:+.1f} MB por hora")
    confere("memória até 400 MB", max(meio) <= 400)
    confere("memória não cresce sem parar", subida < 10, f"{subida:+.1f} MB por hora")


def ligacao() -> None:
    adb("emu", "gsm", "call", "5585999990000")
    confere("a ligação para a música", espera(lambda: not tocando(), 8), sessao()[0])
    time.sleep(2)
    adb("emu", "gsm", "cancel", "5585999990000")
    confere("a música volta quando a ligação acaba", espera(tocando, 12), sessao()[0])
    time.sleep(1.5)
    som = volume()
    confere("e o som volta junto", som > -60, f"{som:.1f} dBFS")


def fone_tirado() -> None:
    """Quando o fone sai ou a caixinha desliga, o Android avisa que o som passaria ao alto-falante do celular: a música tem de parar."""
    adb("root")
    time.sleep(2)
    adb("wait-for-device")
    resposta = sh("am broadcast -a android.media.AUDIO_BECOMING_NOISY")
    if "Broadcast completed" not in resposta:
        confere("aviso de fone tirado enviado", False, resposta.strip()[-120:])
        return
    confere("tirar o fone para a música", espera(lambda: not tocando(), 5), sessao()[0])
    time.sleep(3)
    confere("e ela não volta sozinha", not tocando(), sessao()[0])
    sh("cmd media_session dispatch play")
    confere("a tecla tocar a traz de volta", espera(tocando, 5), sessao()[0])


def rotacao() -> None:
    sh("settings put system accelerometer_rotation 0")
    antes = sessao()[1]
    comeco = time.monotonic()
    for lado in (1, 3, 0):
        sh(f"settings put system user_rotation {lado}")
        time.sleep(2.5)
    som = volume()
    andou, passou = sessao()[1] - antes, time.monotonic() - comeco
    confere("girar não para a música", tocando() and som > -60, f"{som:.1f} dBFS")
    print(f"  em {passou:.1f} s de relógio a música andou {andou:.1f} s")


def tela_apagada(minutos: float) -> None:
    sh("input keyevent KEYCODE_SLEEP")
    mudos, medidas = 0, 0
    fim = time.monotonic() + minutos * 60
    while time.monotonic() < fim:
        som = volume(2.0)
        medidas += 1
        mudos += som < -70
        time.sleep(min(28.0, max(0.0, fim - time.monotonic())))
    confere(f"toca {minutos:g} min com a tela apagada", mudos == 0 and medidas > 0, f"{medidas} medidas, {mudos} mudas")
    sh("input keyevent KEYCODE_WAKEUP")
    sh("wm dismiss-keyguard")


def reaberto() -> None:
    sh("input keyevent KEYCODE_HOME")
    time.sleep(2)
    sh(f"am force-stop {APP}")
    time.sleep(1)
    confere("encerrar o app cala o som", volume() < -70)
    ms = abre()
    confere("o app reabre", ms > 0 and bool(processo()), f"{ms} ms")


def interrupcoes(minutos: float = 10.0) -> None:
    """A música já deve estar tocando, em laço."""
    adb("logcat", "-b", "all", "-c")
    confere("há música tocando", tocando())
    ligacao()
    fone_tirado()
    rotacao()
    tela_apagada(minutos)
    confere("ainda toca depois de acender a tela", tocando(), sessao()[0])
    reaberto()
    confere("nenhuma queda no registro do Android", not quedas())


PROVAS = {"abertura": (abertura, int), "quadros": (quadros, float), "acaso": (acaso, int), "toca": (toca, int),
          "interrupcoes": (interrupcoes, float), "memoria": (lambda: print(memoria()), None)}


def main() -> int:
    if len(sys.argv) < 2 or sys.argv[1] not in PROVAS:
        print(__doc__)
        return 64
    if not processo() and sys.argv[1] != "abertura":
        abre()
        time.sleep(4)
    prova, tipo = PROVAS[sys.argv[1]]
    print(f"{sys.argv[1]} em {sh('getprop ro.product.model').strip()}, Android {sh('getprop ro.build.version.release').strip()}")
    prova(*[tipo(x) for x in sys.argv[2:3]] if tipo else [])
    print(f"{len(falhas)} falhas" + (": " + "; ".join(falhas) if falhas else ""))
    return 1 if falhas else 0


if __name__ == "__main__":
    raise SystemExit(main())
