"""Provas do app instalado em um emulador ou celular ligado por USB: o que só dá para ver com o Android de verdade embaixo.

Uso: SERIAL=emulator-5590 tools/.venv/bin/python tools/aparelho.py <prova> [opções]

  abertura [vezes]         tempo de abrir do zero até a primeira tela (padrão: 10 vezes)
  quadros [segundos]       quadros por segundo da tela e tempo entre quadros, com o que estiver aberto (padrão: 20 s)
  efeitos [segundos]       o mesmo em cada um dos 12 efeitos, com a eletrônica mais rápida tocando (padrão: 10 s em cada)
  memoria                  memória do app agora
  pesadas                  memória nas músicas com mais gravações, com o piano inteiro aberto por cima, somadas as imagens de tela
  acaso [eventos]          toques ao acaso com o `monkey` (padrão: 100.000)
  toca [minutos]           toca uma música em laço e acompanha som, memória, quedas e o tempo de cálculo (padrão: 120)
  tema [vezes]             troca claro e escuro com o seno de 60 Hz soando (padrão: 6 vezes)
  ligacao [vezes]          uma ligação no meio da música (padrão: 5 vezes)
  interrupcoes [minutos]   ligação, outro app tocando, fone tirado, rotação, tela apagada pelos minutos pedidos (padrão: 10), o botão
                           da caixinha depois de uma pausa desse tamanho e com o app encerrado, e app reaberto. O outro app é a
                           versão de testes do próprio Ressoa (`:app:installDebug`)
  defora                   o widget e o botão das Configurações rápidas com o app fora da memória. Antes, ponha o widget na tela inicial
  trocas                   filma as trocas de tela e procura o quadro em que algo pisca ou pula. Com o som parado, "Reduzir efeitos"
                           desligado e o computador calmo: ocupado, ele grava poucos quadros
  copia <apk>              cópia do Android, como quem troca de celular: cria música e timbre, copia, desinstala, instala o APK e
                           restaura. Apaga o que o app tem guardado. Só em emulador, que deixa ler o banco para comparar

O som é medido na saída virtual `ressoa_teste`, que `tools/emulador.sh` cria. Cada prova sai com erro se algo não passar.
"""

import io
import os
import re
import statistics
import subprocess
import sys
import tempfile
import threading
import time
from datetime import datetime, timedelta

import numpy as np
import soundfile as sf
from PIL import Image

import passeio
from medir_saida import emenda, grava, trecho_inteiro

APP = "io.github.danielfreitasdev.ressoa"
OUTRO = f"{APP}.teste"
TELA = f"{APP}/app.ressoa.MainActivity"
SERIAL = os.environ.get("SERIAL", "emulator-5590")
NUMERO = "5585999990000"
ADB = os.path.join(os.environ.get("ANDROID_HOME", os.path.expanduser("~/Android/Sdk")), "platform-tools/adb")

AREAS = ("Frequência", "Notas", "Criar", "Músicas")
EFEITOS = ("Placa", "Osciloscópio", "Água", "Alto-falante", "Lissajous", "Cordas", "Formas", "Rio de notas", "Aurora", "Dunas",
           "Constelação", "Fogos")

# As que pedem mais gravações do catálogo, pelo tamanho dos arquivos dos instrumentos delas.
PESADAS = (("Odeon", "Brasil"), ("Atraente", "Brasil"), ("Maple Leaf Rag", "Mundo"))
# O efeito que mais ocupa a placa de vídeo, medido no computador pelo `VideoMemoryTest`. Nenhum número do Android o mostra no emulador.
EFEITO_MB = 30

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
    """As quedas e os travamentos do app, com o erro na linha seguinte à do nome dele. As ferramentas do Android também caem: não contam."""
    linhas = adb("logcat", "-d", "-b", "crash,main,system").splitlines()
    marcas = (f"Process: {APP},", f">>> {APP} <<<", f"ANR in {APP}")
    return [" / ".join(linhas[i:i + 2]) for i, linha in enumerate(linhas) if any(marca in linha for marca in marcas)]


def memoria() -> dict[str, int]:
    """Megabytes por parte. PSS divide entre os apps o que eles usam juntos: é o número que o Android cobra do app."""
    # O Android desiste em 10 segundos se ninguém pedir mais, e em um emulador ocupado a conta passa disso.
    texto = sh(f"dumpsys -t 90 meminfo {APP}")
    achados = {nome: re.search(padrao, texto) for nome, padrao in {
        "PSS": r"TOTAL PSS:\s+(\d+)", "RSS": r"TOTAL RSS:\s+(\d+)", "Java": r"Java Heap:\s+(\d+)", "nativo": r"Native Heap:\s+(\d+)",
        "gráficos": r"Graphics:\s+(\d+)"}.items()}
    return {nome: int(m.group(1)) // 1024 for nome, m in achados.items() if m}


def imagens() -> int:
    """Megabytes das imagens de tela do app. O `meminfo` do emulador não as conta."""
    tamanhos = re.findall(r"name:(?:VRI\[MainActivity\]|[^\n]*" + re.escape(APP) + r")[^\n]*size:([\d.]+)KiB", sh("dumpsys SurfaceFlinger"))
    return round(sum(map(float, tamanhos)) / 1024)


def pesadas() -> None:
    piores = []
    for titulo, prateleira in PESADAS:
        passeio.musica(titulo, prateleira)
        if not tocando():
            sh("cmd media_session dispatch play")
        passeio.efeito("Alto-falante")
        confere(f"{titulo} toca", espera(tocando, 5))
        so_ela = memoria()
        sh("input keyevent KEYCODE_BACK")
        passeio.area("Notas")
        time.sleep(4)
        com_piano, telas = memoria(), imagens()
        piores.append(max(so_ela["PSS"], com_piano["PSS"]) + telas + EFEITO_MB)
        print(f"  {titulo}: {so_ela['PSS']} MB, com o piano {com_piano['PSS']} MB, imagens de tela {telas} MB, com o efeito {piores[-1]} MB")
    confere("memória até 400 MB com tudo somado", max(piores) <= 400, f"até {max(piores)} MB")


def volume(segundos: float = 2.0) -> float:
    """O quanto sai na saída de som do computador, em dBFS."""
    with tempfile.NamedTemporaryFile(suffix=".wav") as arquivo:
        grava(segundos, arquivo.name)
        x, _ = sf.read(arquivo.name, always_2d=True)
    return 20 * np.log10(max(float(np.sqrt(np.mean(x ** 2))) if len(x) else 0.0, 1e-6))


def sessao() -> tuple[str, float]:
    """O que o Android sabe do nosso tocador: estado e ponto da música em segundos."""
    bloco = re.split(rf"package={re.escape(APP)}(?![\w.])", sh("dumpsys media_session"))
    if len(bloco) < 2:
        return "sem sessão", 0.0
    m = re.search(r"state=PlaybackState \{state=(\w+).*?position=(\d+)", bloco[1])
    if not m:
        return "sem estado", 0.0
    # O Android 13 escreve o estado só como número.
    return {"1": "STOPPED", "2": "PAUSED", "3": "PLAYING"}.get(m.group(1), m.group(1)), int(m.group(2)) / 1000


def fecha_saida(sem_falhas: bool = False) -> None:
    """Para o som e lê o que o app anotou ao fechar a saída: falhas, e quanto do tempo de cada bloco o cálculo gastou."""
    sh("cmd media_session dispatch pause")
    linhas: list[str] = []

    def anotou() -> bool:
        linhas[:] = [linha for linha in adb("logcat", "-d", "-s", "Ressoa:I").splitlines() if "saída fechada" in linha]
        return bool(linhas)

    if not espera(anotou, 30, 1.0):
        return confere("o app anotou o fechamento da saída", False)
    for linha in linhas:
        m = re.search(r"saída fechada: (\d+) blocos, (\d+) falhas, 99% deles prontos em até (\d+)% do tempo", linha)
        if m:
            blocos, falhou, parte = map(int, m.groups())
            print(f"  saída de som: {blocos} blocos, {falhou} falhas")
            if sem_falhas:
                confere("nenhum bloco atrasado", falhou == 0)
            confere("99% dos blocos prontos antes da metade do tempo", parte <= 50, f"até {parte}%")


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
    # Sem resposta do Android não há medida: contar como zero faria a mediana parecer melhor.
    if min(tempos) <= 0:
        return confere("o Android informou o tempo de todas as aberturas", False, f"{tempos}")
    tempos.sort()
    print(f"abertura do zero, {vezes} vezes: mediana {statistics.median(tempos):.0f} ms, de {tempos[0]} a {tempos[-1]} ms")
    confere("abre em até 1 s", statistics.median(tempos) <= 1000)


def quadros(segundos: float = 20.0) -> None:
    """Lê do SurfaceFlinger, o programa do Android que junta as camadas na tela, o tempo entre um quadro mostrado e o seguinte.

    O palco costuma ser uma camada própria, e é dele que se cobra a fluidez: a janela com os botões só se redesenha quando algo muda nela.
    Sem essa camada, o efeito é dos que se desenham na própria janela, como a Água, e vale ela."""
    sh("dumpsys SurfaceFlinger --timestats -clear -enable")
    time.sleep(segundos)
    texto = sh("dumpsys SurfaceFlinger --timestats -dump -disable")
    camadas = {}
    for bloco in texto.split("layerName = ")[1:]:
        nome = bloco.splitlines()[0]
        vaos = re.search(r"present2present histogram is as below:\s*\n(.*)", bloco)
        pares = [(int(a), int(b)) for a, b in re.findall(r"(\d+)ms=(\d+)", vaos.group(1))] if vaos else []
        soma = sum(b for _, b in pares)
        if APP not in nome or soma < segundos * 5:
            continue
        conta, p95 = 0, 0
        for ms, quantos in pares:
            conta += quantos
            if conta >= 0.95 * soma:
                p95 = ms
                break
        perdidos = re.search(r"droppedFrames = (\d+)", bloco)
        media = sum(a * b for a, b in pares) / soma
        camada = "camada do palco" if "SurfaceView" in nome else "janela"
        print(f"  {camada}: {soma / segundos:.1f} quadros por segundo, entre quadros {media:.1f} ms em média e até {p95} ms em 95%, "
              f"perdidos {perdidos.group(1) if perdidos else '?'}")
        camadas["SurfaceView" in nome] = soma / segundos
    palco = camadas.get(True, camadas.get(False, 0.0))
    confere("60 quadros por segundo", palco >= 59, f"{palco:.0f}")


def efeitos(segundos: float = 10.0) -> None:
    passeio.musica("Motor a Mil", "Eletrônica")
    if not tocando():
        # Ela já tocava de antes, e o toque na linha dela a pausou.
        sh("cmd media_session dispatch play")
    for nome in EFEITOS:
        passeio.efeito(nome)
        print(f"  {nome}", flush=True)
        confere("a música segue tocando", tocando())
        quadros(segundos)
    passeio.efeito("Automático")


def acaso(eventos: int = 100_000) -> None:
    """Em voltas de mil toques, cada uma em uma área, em pé ou deitado. O app fica preso na tela, sem a cortina do Android e sem os gestos
    de sair: solto, o resto dos toques cairia neles. E reabre a cada volta: de Brincar só se sai segurando dois cantos por dois segundos."""
    adb("logcat", "-b", "all", "-c")
    sh("cmd statusbar collapse; cmd statusbar disable-for-setup true")
    voltas, feitos, pesos = -(-eventos // 1000), 0, []
    for volta in range(voltas):
        sh(f"am force-stop {APP}")
        abre()
        area = AREAS[volta % len(AREAS)]
        achou = espera(lambda: toque(area), 20, 1.0)
        tarefa = re.search(rf"\* Task\{{\w+ #(\d+) [^\n]*:{re.escape(APP)} ", sh("dumpsys activity activities"))
        if not achou or not tarefa:
            print(f"  volta {volta + 1}: {area} não abriu", flush=True)
            break
        sh(f"settings put system accelerometer_rotation 0; settings put system user_rotation {volta // len(AREAS) % 2}")
        sh(f"am task lock {tarefa.group(1)}")
        # O sorteio muda a cada volta, mas é o mesmo em toda execução: uma queda se repete com o número da volta.
        texto = sh(f"monkey -p {APP} --throttle 5 --pct-touch 60 --pct-motion 22 --pct-pinchzoom 3 --pct-trackball 2 --pct-nav 8 "
                   f"--pct-majornav 5 --pct-syskeys 0 --pct-appswitch 0 --pct-flip 0 --pct-anyevent 0 "
                   f"--ignore-security-exceptions -s {20261224 + volta} 1000 2>&1")
        m = re.search(r"Events injected: (\d+)", texto)
        feitos += int(m.group(1)) if m else 0
        achadas = quedas()
        if achadas or "CRASH" in texto or "NOT RESPONDING" in texto:
            print(f"  volta {volta + 1}, em {area}: " + "; ".join(achadas[:3] or texto.splitlines()[-6:]), flush=True)
            break
        if volta % 10 == 9 or volta == voltas - 1:
            pesos.append(memoria().get("PSS", 0))
            print(f"  {feitos} toques, {pesos[-1]} MB", flush=True)
    sh("am task lock stop; cmd statusbar disable-for-setup false")
    sh("settings put system user_rotation 0")
    confere(f"{eventos} toques ao acaso sem travar nem cair", feitos >= eventos and not quedas(), f"{feitos} feitos")
    confere("memória até 400 MB", max(pesos, default=0) <= 400, f"até {max(pesos, default=0)} MB")


def segundos_de_som() -> dict[datetime, float]:
    """Os últimos minutos de som que o Android misturou, em dBFS por segundo. A ponte de som do emulador às vezes para depois de meia hora,
    e o computador grava silêncio com o app tocando: aqui se mede antes dela."""
    historia: dict[datetime, float] = {}
    for trecho in re.findall(r"history \(resolution: 1000\.0 ms\):\n((?: +\d\d-\d\d .*\n)+)", sh("dumpsys media.audio_flinger")):
        for hora, valores in re.findall(r"(\d\d-\d\d \d\d:\d\d:\d\d)\.\d+:(.*)", trecho):
            comeco = datetime.strptime(f"2000-{hora}", "%Y-%m-%d %H:%M:%S")
            # Cada vez em que a saída soou vem entre colchetes, com a energia somada no fim.
            niveis = re.findall(r"-inf|-?\d+\.\d+", re.sub(r"\] *sum.*", "", valores))
            historia |= {comeco + timedelta(seconds=i): float(v) for i, v in enumerate(niveis)}
    return historia


def toca(minutos: int = 120) -> None:
    """A música já deve estar tocando, em laço."""
    adb("logcat", "-b", "all", "-c")
    confere("há música tocando", tocando())
    pid = processo()
    antes = max(segundos_de_som(), default=datetime.min)
    linhas, som = [], {}
    comeco = time.monotonic()
    for minuto in range(minutos + 1):
        som |= {quando: v for quando, v in segundos_de_som().items() if quando > antes}
        m = memoria()
        linhas.append(m)
        if minuto % 10 == 0:
            print(f"  {minuto:3d} min: {len(som)} segundos de som, memória {m}, {sessao()[0]}", flush=True)
        if minuto < minutos:
            time.sleep(max(0.0, comeco + 60 * (minuto + 1) - time.monotonic()))
    mudos, seguidos = sum(v < -60 for v in som.values()), 0
    vez = 0
    for quando in sorted(som):
        vez = vez + 1 if som[quando] < -60 else 0
        seguidos = max(seguidos, vez)
    confere("o Android contou o som de ponta a ponta", len(som) >= 0.97 * 60 * minutos, f"{len(som)} segundos")
    # Entre o fim da música e a volta ao começo há um respiro.
    confere("o som não parou nenhuma vez", bool(som) and seguidos <= 3, f"{mudos} segundos em silêncio, até {seguidos} seguidos")
    confere("é o mesmo processo do começo ao fim", processo() == pid)
    confere("nenhuma queda no registro do Android", not quedas())
    fecha_saida()
    # O começo aquece caches e compila código: a conta de vazamento vai do décimo minuto ao fim.
    meio = [m["PSS"] for m in linhas[min(10, minutos // 4):] if "PSS" in m]
    horas = max(len(meio) - 1, 1) / 60
    subida = float(np.polyfit(np.arange(len(meio)), meio, 1)[0]) * 60 if len(meio) > 2 else 0.0
    print(f"  PSS de {min(meio)} a {max(meio)} MB em {horas:.1f} h, {subida:+.1f} MB por hora")
    confere("memória até 400 MB", max(meio) <= 400)
    confere("memória não cresce sem parar", subida < 10, f"{subida:+.1f} MB por hora")


def claridade() -> float:
    """O quanto a tela está clara, de 0 a 255."""
    imagem = subprocess.run([ADB, "-s", SERIAL, "exec-out", "screencap", "-p"], capture_output=True, check=False).stdout
    return float(np.mean(np.asarray(Image.open(io.BytesIO(imagem)).convert("L"))))


def som_puro(segundos: float, durante=None) -> tuple[int, float]:
    """Grava um som parado enquanto [durante] acontece. Devolve quantos cortes o app fez e o maior silêncio, em milissegundos."""
    with tempfile.NamedTemporaryFile(suffix=".wav") as arquivo:
        outro = threading.Thread(target=durante) if durante else None
        if outro:
            outro.start()
        grava(segundos, arquivo.name)
        if outro:
            outro.join()
        x, taxa = sf.read(arquivo.name, always_2d=True)
    mono = x.mean(axis=1)
    # O volume a cada 5 ms, sobre uma volta e meia do seno de 60 Hz: silêncio é ficar 20 dB abaixo do normal.
    passo, janela = taxa // 200, taxa // 40
    volumes = np.array([np.sqrt(np.mean(mono[i:i + janela] ** 2)) for i in range(0, len(mono) - janela, passo)])
    mudo, maior = 0, 0
    for baixo in volumes < 0.1 * np.median(volumes):
        mudo = mudo + 1 if baixo else 0
        maior = max(maior, mudo)
    # No começo o gravador ainda está se ligando à saída.
    return trecho_inteiro(emenda(x[taxa // 5:])[0].mean(axis=1))[2], maior * 5.0


def tema(vezes: int = 6) -> None:
    """O seno de 60 Hz já deve estar soando na Frequência, com o app no tema do sistema."""
    confere("há som na saída", volume(1.0) > -60)
    adb("logcat", "-c")

    def troca() -> None:
        for vez in range(vezes):
            sh(f"cmd uimode night {'no' if vez % 2 else 'yes'}")
            time.sleep(1.4)

    # O emulador às vezes pula um pedaço do som por conta própria. Um defeito do app apareceria em todas as gravações.
    for _ in range(3):
        cortes, silencio = som_puro(vezes * 1.5 + 1, troca)
        print(f"  {vezes} trocas: {cortes} cortes, silêncio de até {silencio:.0f} ms")
        if cortes == 0 and silencio <= 10:
            break
    confere("uma gravação inteira sem nenhum corte", cortes == 0 and silencio <= 10)

    # Fotografar a tela engasga o som do emulador: a claridade fica para depois da gravação.
    vistas = []
    for vez in range(4):
        sh(f"cmd uimode night {'no' if vez % 2 else 'yes'}")
        time.sleep(1.0)
        vistas.append(claridade())
    print("  claridade da tela depois de cada troca: " + ", ".join(f"{v:.0f}" for v in vistas))
    confere("a tela muda em até 1 s", min(vistas[1::2]) > max(vistas[0::2]) + 60)
    fecha_saida(sem_falhas=True)


def ligacao(vezes: int = 5) -> None:
    """Cada ligação cala a música, e o fim dela a traz de volta do mesmo ponto, sem ninguém tocar em nada."""
    sh("cmd audio set-ringer-mode NORMAL")
    campainha = re.search(r"-> (\d+)", sh("cmd audio get-stream-volume 2"))
    # Baixa, a campainha fica bem abaixo da música, e a gravação mostra se ela parou. Calada, o Android nem tiraria o som do app.
    sh("cmd audio set-volume 2 1")
    paradas, voltas, pontos = [], [], []
    try:
        for _ in range(vezes):
            musica = volume(1.5)
            adb("emu", "gsm", "call", NUMERO)
            # Com o computador cheio, o telefone do emulador leva vários segundos para começar a tocar.
            if not espera(lambda: "mCallState=1" in sh("dumpsys telephony.registry"), 30, 0.2):
                return confere("o telefone toca", False)
            paradas.append(espera(lambda: volume(0.6) < musica - 20, 8, 0.1))
            ponto = sessao()[1]
            time.sleep(2)
            paradas[-1] = paradas[-1] and volume(1.0) < musica - 20 and sessao()[1] == ponto
            adb("emu", "gsm", "cancel", NUMERO)
            voltas.append(espera(tocando, 12) and espera(lambda: volume(0.6) > musica - 12, 5, 0.1))
            pontos.append(sessao()[1] - ponto)
            time.sleep(3)
    finally:
        adb("emu", "gsm", "cancel", NUMERO)
        if campainha:
            sh(f"cmd audio set-volume 2 {campainha[1]}")
    confere("a ligação cala a música", all(paradas), f"{sum(paradas)} de {vezes}")
    confere("o som volta sozinho quando ela acaba", all(voltas), f"{sum(voltas)} de {vezes}")
    confere("do ponto em que parou", all(0 <= p < 8 for p in pontos), ", ".join(f"{p:.1f} s" for p in pontos))


def toque(texto: str) -> bool:
    """Toca na peça da tela com este texto ou esta descrição."""
    lugar = passeio.acha(texto, espera=1.0)
    if lugar:
        sh(f"input tap {lugar[0]} {lugar[1]}")
    return bool(lugar)


def outro_app() -> None:
    if OUTRO not in sh(f"pm list packages {OUTRO}"):
        return confere("versão de testes instalada para fazer o papel do outro app", False)
    sh(f"am start -W -n {OUTRO}/app.ressoa.MainActivity")
    time.sleep(4)
    if not espera(lambda: toque("Tocar"), 15, 2.0):
        return confere("o outro app começou a tocar", False)
    confere("outro app tocando para a música", espera(lambda: not tocando(), 5), sessao()[0])
    time.sleep(1.5)
    som = volume()
    confere("e só o outro soa", som > -60, f"{som:.1f} dBFS")
    sh(f"am force-stop {OUTRO}")
    time.sleep(3)
    # O outro app tomou o som de vez: voltar sozinha, minutos depois, seria um susto.
    confere("ela não volta sozinha quando ele acaba", not tocando(), sessao()[0])
    abre()
    sh("cmd media_session dispatch play")
    confere("a tecla tocar a traz de volta", espera(tocando, 5), sessao()[0])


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


def castigo(ligado: bool) -> None:
    """Fora da tela e sem o serviço certo, o Android 17 cala o app sem avisar. Com o castigo ligado, ele o derruba."""
    sh("cmd audio set-hardening throw" if ligado else "cmd audio clear-hardening")
    # A documentação dá outro nome ao comando, e o Android aceita calado o que não conhece.
    estado = re.search(r"mHardeningOverride=(\d)", sh("dumpsys audio"))
    if ligado and estado:
        confere("o Android 17 derruba quem toca sem serviço", estado[1] == "3")


def botao(quando: str, meio) -> None:
    """Pausa, deixa acontecer o [meio] e aperta o botão de tocar da caixinha."""
    sh("cmd media_session dispatch pause")
    espera(lambda: not tocando(), 5)
    ponto = sessao()[1]
    meio()
    sh("cmd media_session dispatch play-pause")
    confere(f"{quando}, o botão da caixinha traz a música de volta", espera(tocando, 10), sessao()[0])
    confere("do ponto em que ela parou", abs(sessao()[1] - ponto) < 12, f"de {ponto:.0f} s para {sessao()[1]:.0f} s")
    som = volume()
    confere("e com som", som > -60, f"{som:.1f} dBFS")


def pausa_longa(minutos: float) -> None:
    """Dez minutos depois da pausa, o Android encerra o serviço do som."""

    def dorme() -> None:
        sh("input keyevent KEYCODE_SLEEP")
        time.sleep(minutos * 60)

    botao(f"depois de {minutos:g} min em pausa", dorme)
    sh("input keyevent KEYCODE_WAKEUP")
    sh("wm dismiss-keyguard")


def encerra() -> None:
    """Tira o app da memória como o Android faz quando ela falta. Só em emulador: precisa do `su`."""
    sh("input keyevent KEYCODE_HOME")
    time.sleep(2)
    sh(f"su 0 kill -9 {processo()}")
    time.sleep(5)


def de_fora() -> None:
    """O widget, que já deve estar na tela inicial à vista, e o botão das Configurações rápidas, com o app fora da memória."""

    def widget() -> tuple[str, str]:
        """O que ele oferece agora, "Tocar" ou "Parar", e onde tocar nele."""
        for peca in passeio.pecas():
            for nome in passeio.nomes(peca):
                if re.match(r"(Tocar|Parar) .* Hz", nome):
                    return nome.split()[0], " ".join(re.findall(r"\d+", peca["center"]))
        return "nada", ""

    def liga_e_desliga(nome: str, aperta) -> None:
        aperta()
        confere(f"{nome} liga o som com o app fora da memória", espera(lambda: volume(1.0) > -60, 10))
        aperta()
        confere("e desliga", espera(lambda: volume(1.0) < -70, 10))

    adb("logcat", "-b", "all", "-c")
    encerra()
    castigo(True)
    try:
        oferece, lugar = widget()
        confere("o widget está na tela inicial, em repouso", oferece == "Tocar", oferece)
        liga_e_desliga("o widget", lambda: sh(f"input tap {lugar}"))
        sh(f"input tap {lugar}")
        confere("com som, ele oferece parar", espera(lambda: widget()[0] == "Parar", 10), widget()[0])
        encerra()
        confere("encerrado com som, o app se cala e o widget volta ao repouso", widget()[0] == "Tocar" and volume() < -70, widget()[0])
        encerra()
        azulejo = f"{APP}/app.ressoa.FavoriteTile"
        sh(f"cmd statusbar add-tile {azulejo}")
        time.sleep(2)
        liga_e_desliga("o botão das Configurações rápidas", lambda: sh(f"cmd statusbar click-tile {azulejo}"))
        sh(f"cmd statusbar remove-tile {azulejo}")
    finally:
        castigo(False)
    confere("nenhuma queda no registro do Android", not quedas())


def encerrado() -> None:
    botao("encerrado na pausa", encerra)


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
    castigo(True)
    try:
        ligacao()
        outro_app()
        fone_tirado()
        rotacao()
        tela_apagada(minutos)
        confere("ainda toca depois de acender a tela", tocando(), sessao()[0])
        pausa_longa(minutos + 1)
        encerrado()
        reaberto()
    finally:
        castigo(False)
    confere("nenhuma queda no registro do Android", not quedas())


def filma(segundos: int, faz) -> np.ndarray:
    """Os quadros do palco, pequenos e em cinza, enquanto [faz] mexe no app. O Android só manda um quadro quando algo muda na tela.

    A parte de baixo da tela fica de fora: ali as gavetas deslizam, e uma linha de texto que passa se parece com um lampejo."""
    largura, altura = 120, 260
    no_celular = "/sdcard/ressoa_trocas.mp4"
    camera = subprocess.Popen([ADB, "-s", SERIAL, "shell",
                               f"screenrecord --size 480x1040 --bit-rate 12000000 --time-limit {segundos} {no_celular}"])
    time.sleep(1.3)
    faz()
    camera.wait()
    with tempfile.TemporaryDirectory() as pasta:
        filme = os.path.join(pasta, "trocas.mp4")
        adb("pull", no_celular, filme)
        sh(f"rm {no_celular}")
        cru = subprocess.run(["ffmpeg", "-nostdin", "-v", "error", "-i", filme, "-vf", f"scale={largura}:{altura}", "-vsync", "passthrough",
                              "-f", "rawvideo", "-pix_fmt", "gray", "-"], capture_output=True, check=True).stdout
    return np.frombuffer(cru, np.uint8).reshape(-1, altura, largura).astype(np.float32)[:, 20:100]


def lampejos(filme: np.ndarray) -> list[int]:
    """Os quadros em que um pedaço do palco muda e, em até três quadros, volta ao que era. Na média do palco inteiro isso some.

    Só conta o brilho que não havia ali por perto: quando as Cordas sobem com uma gaveta, uma linha sai de um ponto e a seguinte chega nele."""
    lado = 10
    n, altura, largura = filme.shape
    luz = filme.reshape(n, altura // lado, lado, largura // lado, lado).mean(axis=(2, 4))
    perto = [np.pad(luz, ((0, 0), (1, 1), (1, 1)), mode="edge")[:, y:y + luz.shape[1], x:x + luz.shape[2]] for y in range(3) for x in range(3)]
    menor, maior = np.min(perto, axis=0), np.max(perto, axis=0)

    def novo(i: int, antes: int) -> np.ndarray:
        """Quanto a luz do quadro [i] sai do que havia em volta no quadro [antes]."""
        return np.maximum(np.maximum(luz[i] - maior[antes], menor[antes] - luz[i]), 0)

    achados = set()
    for dura in (1, 2, 3):
        for i in range(1, n - dura):
            mudou = np.minimum(novo(i, i - 1), novo(i + dura - 1, i + dura))
            if ((mudou > 12) & (abs(luz[i + dura] - luz[i - 1]) < 4)).sum() >= 6:
                achados.add(i)
    return sorted(achados)


def maior_salto(filme: np.ndarray) -> float:
    """De tudo o que muda no palco, a parte que muda no pior quadro."""
    passos = abs(np.diff(filme, axis=0)).mean(axis=(1, 2))
    return float(passos.max() / passos.sum())


def trocas() -> None:
    largura, altura = passeio.tela()
    palco = f"input tap {largura // 2} {int(altura * 0.29)}"

    def olha(nome: str, faz, segundos: int = 5) -> np.ndarray:
        filme = filma(segundos, faz)
        piscou = lampejos(filme)
        confere(f"{nome}, sem piscar", len(filme) > 15 and not piscou, f"{len(filme)} quadros" + (f", pisca em {piscou}" if piscou else ""))
        return filme

    passeio.area("Frequência")
    time.sleep(2)
    for nome, comando in (("a tela cheia abre", f"{palco}; sleep 0.1; {palco}"), ("a tela cheia fecha", "input keyevent 4")):
        salto = maior_salto(olha(nome, lambda: sh(comando)))
        confere(f"{nome}, com a figura deslizando", salto < 0.15, f"{salto:.0%} do caminho no pior quadro")
    for area, peca in (("Frequência", "Ajustes"), ("Frequência", "Efeito: "), ("Frequência", "Notas"), ("Notas", "Timbre: "),
                       ("Músicas", "Caixinha")):
        passeio.area(area)
        time.sleep(1.5)
        x, y = passeio.acha(peca)
        olha(f"em {area}, {peca.rstrip(': ')} abre e fecha", lambda: sh(f"input tap {x} {y}; sleep 1.5; input keyevent 4"))
    passeio.toca("Brincar", pausa=1.0)
    passeio.toca_se("Começar", pausa=2.0)
    dedos = os.path.join(os.path.dirname(os.path.abspath(__file__)), "dedos.py")
    cantos = [sys.executable, dedos, "2600", "128,128", f"{largura - 128},128"]
    olha("Brincar fecha", lambda: subprocess.run(cantos, check=True, stdout=subprocess.DEVNULL), segundos=8)


def guardado() -> tuple[str, str]:
    """O que o app tem no disco: o banco em texto e a soma dos ajustes."""
    sh(f"am force-stop {APP}")
    time.sleep(1.5)
    pasta = f"/data/data/{APP}"
    banco = sh(f"su 0 sqlite3 {pasta}/databases/ressoa.db .dump")
    return banco, sh(f"su 0 md5sum {pasta}/files/datastore/settings.preferences_pb")[:32]


def copia(apk: str) -> None:
    passeio.limpa()
    passeio.area("Criar")
    time.sleep(6)
    passeio.toca("Salvar", pausa=1.5)
    passeio.toca_se("Pronto", pausa=1.5)
    passeio.area("Notas")
    passeio.toca("Timbre: ", pausa=1.2)
    passeio.toca("Criar timbre", pausa=2.5)
    passeio.toca("Inventar", pausa=2.0)
    passeio.toca("Salvar", pausa=1.5)
    passeio.toca_se("Pronto", pausa=1.5)
    passeio.area("Músicas")
    passeio.aba("Clássicos")
    passeio.toca("Favorita", pausa=1.0)
    passeio.area("Frequência")
    passeio.toca("Ajustes", pausa=1.2)
    passeio.toca("Escuro", pausa=1.5)
    banco, ajustes = guardado()
    linhas = [sum(linha.startswith(f"INSERT INTO {tabela} ") for linha in banco.replace('"', "").splitlines())
              for tabela in ("songs", "timbres", "catalog_marks")]
    confere("há uma música, um timbre e uma favorita guardados", linhas == [1, 1, 1] and len(ajustes) == 32, str(linhas))

    # O Android não copia um app encerrado à força. Na vida real ele foi usado e ficou para trás.
    abre()
    time.sleep(3)
    sh("input keyevent KEYCODE_HOME")
    time.sleep(4)
    usado = re.search(r"^\s*\*\s*(\S+)", sh("bmgr list transports"), re.M)
    sh("bmgr enable true")
    sh("bmgr transport com.android.localtransport/.LocalTransport")
    try:
        resposta = sh(f"bmgr backupnow {APP}")
        confere("o Android fez a cópia", f"Package {APP} with result: Success" in resposta)
        adb("uninstall", APP)
        confere("desinstalar apaga tudo", not sh(f"su 0 ls -d /data/data/{APP} 2>/dev/null").strip())
        adb("logcat", "-b", "all", "-c")
        confere("o APK instala", "Success" in adb("install", apk))
        # Em um celular novo é o Android que devolve os dados, ao instalar. Pedida de novo, a volta mostra o que acontece com o widget na tela
        # inicial: o Android o manda se redesenhar enquanto o app está aberto só para receber os dados.
        for quando, pede in (("ao instalar", None), ("pedida de novo", f"bmgr restore 1 {APP}")):
            if pede:
                adb("logcat", "-b", "all", "-c")
                sh(pede)
            time.sleep(4)
            confere(f"volta {quando}: nenhuma queda", not quedas())
            banco_novo, ajustes_novos = guardado()
            confere(f"volta {quando}: o banco é idêntico", banco_novo == banco, f"{len(banco)} e {len(banco_novo)} letras")
            confere(f"volta {quando}: os ajustes são idênticos", ajustes_novos == ajustes)
    finally:
        if usado:
            sh(f"bmgr transport {usado.group(1)}")


PROVAS = {"abertura": (abertura, int), "quadros": (quadros, float), "efeitos": (efeitos, float), "acaso": (acaso, int), "toca": (toca, int),
          "tema": (tema, int), "ligacao": (ligacao, int), "interrupcoes": (interrupcoes, float),
          "memoria": (lambda: print(memoria()), None), "pesadas": (pesadas, None),
          "defora": (de_fora, None), "trocas": (trocas, None), "copia": (copia, str)}


def main() -> int:
    if len(sys.argv) < 2 or sys.argv[1] not in PROVAS:
        print(__doc__)
        return 64
    if not processo() and sys.argv[1] != "abertura":
        abre()
        time.sleep(4)
    if SERIAL.startswith("emulator-"):
        # Zerado, ele sai com o volume em um terço, perto demais do chiado dele. Em um celular, o volume é de quem o segura.
        sh("cmd audio set-volume 3 15")
    prova, tipo = PROVAS[sys.argv[1]]
    print(f"{sys.argv[1]} em {sh('getprop ro.product.model').strip()}, Android {sh('getprop ro.build.version.release').strip()}")
    prova(*[tipo(x) for x in sys.argv[2:3]] if tipo else [])
    print(f"{len(falhas)} falhas" + (": " + "; ".join(falhas) if falhas else ""))
    return 1 if falhas else 0


if __name__ == "__main__":
    raise SystemExit(main())
