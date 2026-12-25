"""Passeia pelo app em um emulador ou celular e fotografa cada tela nos dois temas, com som tocando.

Uso: SERIAL=emulator-5590 tools/.venv/bin/python tools/passeio.py <pasta> [começo do nome de uma parada ...]

Sem nomes, faz o passeio inteiro. `--lista` mostra as paradas, `--claro` e `--escuro` fazem um tema só, `--deitado` vira o emulador de lado, e
`--limpo` apaga antes o que o app guardou, para as escolhas serem as de quem acabou de instalar. Cada foto sai como `<parada>-<tema>.png`, no
tamanho da tela. O app precisa estar instalado, no tema do celular e em português. O passeio só toca em textos que a pessoa vê ou que o leitor
de tela lê: se um deles sumir, a parada falha e o passeio diz qual.
"""

import json
import os
import re
import subprocess
import sys
import threading
import time

APP = "io.github.danielfreitasdev.ressoa"
SERIAL = os.environ.get("SERIAL", "emulator-5590")
ADB = os.path.join(os.environ.get("ANDROID_HOME", os.path.expanduser("~/Android/Sdk")), "platform-tools/adb")
PARADAS = {}
DE_DEDO = set()

DO_MAIOR = ("Dó4", "Mi4", "Sol4", "Dó5")

# As abas de Músicas, na ordem da faixa.
ABAS = ("Favoritas", "Clássicos", "Natal", "Brasil", "Mundo", "Eletrônica", "Toques", "Do meu celular")

# Por quanto as esperas são esticadas. Com a máquina ocupada, o emulador demora a responder, e isso não é defeito do app.
folga = 1.0


def espera_um_pouco(segundos: float) -> None:
    time.sleep(segundos * folga)


def adb(*partes: str) -> bytes:
    return subprocess.run([ADB, "-s", SERIAL, *partes], capture_output=True, check=False).stdout


def sh(comando: str) -> str:
    return adb("shell", comando).decode(errors="replace")


def tela() -> tuple[int, int]:
    m = re.search(r"cur=(\d+)x(\d+)", sh("dumpsys window displays"))
    return int(m.group(1)), int(m.group(2))


def pecas() -> list[dict]:
    """O que está na tela, em ordem, com texto, descrição e centro. A Android CLI não espera a tela parar: aqui ela nunca para."""
    comando = ["android", "layout", "--no-idle", "--flat", f"--device={SERIAL}"]
    texto = subprocess.run(comando, capture_output=True, text=True, check=False).stdout
    achadas: list[dict] = []

    def anda(no) -> None:
        if isinstance(no, dict):
            if "center" in no:
                achadas.append(no)
            for filho in no.values():
                anda(filho)
        elif isinstance(no, list):
            for filho in no:
                anda(filho)

    comeco = min((i for i in (texto.find("["), texto.find("{")) if i >= 0), default=-1)
    if comeco >= 0:
        anda(json.loads(texto[comeco:]))
    return achadas


def nomes(peca: dict) -> list[str]:
    return [t for t in (peca.get("text"), peca.get("content-desc")) if t]


def centro(todas: list[dict], texto: str, vez: int = 0) -> tuple[int, int] | None:
    """O centro da peça chamada [texto]. Sem uma igual, vale a que começa assim, e depois a que contém."""
    for combina in (lambda n: n == texto, lambda n: n.startswith(texto), lambda n: texto in n):
        certas = [p for p in todas if not p.get("off-screen") and any(combina(n) for n in nomes(p))]
        if len(certas) > vez:
            x, y = map(int, re.findall(r"-?\d+", certas[vez]["center"]))
            return x, y
    return None


def limites(texto: str) -> tuple[int, int, int, int]:
    """Esquerda, alto, direita e baixo da peça cuja descrição começa com [texto]."""
    if not acha(texto):
        raise Falta(texto)
    peca = next(p for p in pecas() if any(n.startswith(texto) for n in nomes(p)))
    x0, y0, x1, y1 = map(int, re.findall(r"-?\d+", peca["bounds"]))
    return x0, y0, x1, y1


def acha(texto: str, vez: int = 0, espera: float = 8.0) -> tuple[int, int] | None:
    fim = time.monotonic() + espera * folga
    while True:
        lugar = centro(pecas(), texto, vez)
        if lugar:
            return lugar
        if time.monotonic() > fim:
            return None
        time.sleep(0.4)


class Falta(Exception):
    """Uma peça que a parada esperava não está na tela."""


def toca(texto: str, vez: int = 0, espera: float = 8.0, pausa: float = 0.7) -> None:
    lugar = acha(texto, vez, espera)
    if not lugar:
        raise Falta(texto)
    sh(f"input tap {lugar[0]} {lugar[1]}")
    espera_um_pouco(pausa)


def toca_se(texto: str, pausa: float = 0.7) -> bool:
    lugar = acha(texto, espera=0.0)
    if lugar:
        sh(f"input tap {lugar[0]} {lugar[1]}")
        espera_um_pouco(pausa)
    return bool(lugar)


def rola_ate(texto: str, na_altura_de: str | None = None, vezes: int = 8) -> None:
    """Empurra a tela para cima, ou a faixa em que está [na_altura_de] para o lado, até [texto] aparecer inteiro."""
    if acha(texto, espera=0.0):
        return
    largura, altura = tela()
    # A faixa anda e a peça que marcava a altura sai da tela: o lugar dela só se procura uma vez.
    faixa = acha(na_altura_de) if na_altura_de else None
    if na_altura_de and not faixa:
        raise Falta(na_altura_de)
    for _ in range(vezes):
        if acha(texto, espera=0.0):
            return
        if faixa:
            sh(f"input swipe {largura * 3 // 4} {faixa[1]} {largura // 4} {faixa[1]} 260")
        else:
            sh(f"input swipe {largura // 2} {altura * 3 // 4} {largura // 2} {altura * 2 // 5} 260")
        espera_um_pouco(0.9)
    raise Falta(texto)


def dedo(x: float, y: float, segundos: float = 0.0) -> None:
    """Toca em uma fração da tela, ou segura o dedo ali sem prender o passeio."""
    largura, altura = tela()
    ponto = f"{int(x * largura)} {int(y * altura)}"
    if segundos:
        threading.Thread(target=sh, args=(f"input swipe {ponto} {ponto} {int(segundos * 1000)}",), daemon=True).start()
        time.sleep(0.5)
    else:
        sh(f"input tap {ponto}")


def acorde(*teclas: str) -> None:
    """Toca em cada tecla, uma logo depois da outra, e segura a última: as notas ainda soam juntas na hora da foto."""
    largura, altura = tela()
    todas = pecas()
    pontos = []
    for tecla in teclas:
        lugar = centro(todas, tecla)
        if not lugar:
            raise Falta(tecla)
        pontos.append(lugar)
    sh("; ".join(f"input tap {x} {y}" for x, y in pontos[:-1]))
    dedo(pontos[-1][0] / largura, pontos[-1][1] / altura, segundos=5)


def gira(deitado: bool) -> None:
    """Vira o sensor do emulador, como a mão viraria o celular: a rotação presa nas configurações se perde a cada leitura da tela."""
    sh("settings put system accelerometer_rotation 1")
    for _ in range(4):
        largura, altura = tela()
        if (largura > altura) == deitado:
            return
        adb("emu", "rotate")
        time.sleep(3.0)
    raise Falta("a tela deitada" if deitado else "a tela em pé")


def limpa() -> None:
    """Deixa o app como quem acabou de instalar o encontra, em português."""
    sh(f"pm clear {APP}")
    sh(f"cmd locale set-app-locales {APP} --locales pt-BR")


def abre() -> None:
    """Do zero, para uma parada não herdar a tela da outra."""
    sh(f"am force-stop {APP}")
    sh(f"am start -W -n {APP}/app.ressoa.MainActivity")
    if not acha("Frequência", espera=20.0):
        raise Falta("Frequência")


def area(nome: str) -> None:
    abre()
    if nome != "Frequência":
        toca(nome, pausa=1.2)


def som() -> None:
    """Liga o som da Frequência."""
    toca("Tocar", pausa=2.5)


def digitar() -> None:
    """Abre o teclado de números tocando no número grande."""
    toca("Toque para digitar outra frequência", pausa=1.0)


def hertz(numero: str) -> None:
    """Escolhe a frequência digitando, como a pessoa faz."""
    digitar()
    teclas = pecas()
    for tecla in (*numero, "Pronto"):
        x, y = centro(teclas, tecla) or (0, 0)
        if not x:
            raise Falta(tecla)
        sh(f"input tap {x} {y}")
        time.sleep(0.15)
    time.sleep(0.8)


def efeito(nome: str) -> None:
    toca("Efeito: ", pausa=1.0)
    rola_ate(nome)
    toca(nome, pausa=0.8)
    sh("input keyevent KEYCODE_BACK")
    time.sleep(1.5)


def aba(nome: str) -> None:
    """Abre uma aba de Músicas. A faixa para na aba da última vez, e a procurada pode estar de qualquer lado dela."""
    largura, _ = tela()
    for _ in range(12):
        vistas = {}
        for peca in pecas():
            for n in nomes(peca):
                if n in ABAS and not peca.get("off-screen"):
                    vistas[n] = [int(v) for v in re.findall(r"-?\d+", peca["center"])]
        if nome in vistas:
            sh(f"input tap {vistas[nome][0]} {vistas[nome][1]}")
            espera_um_pouco(1.0)
            return
        if vistas:
            primeira = min(vistas, key=ABAS.index)
            de, ate = (3, 1) if ABAS.index(nome) > ABAS.index(primeira) else (1, 3)
            altura = vistas[primeira][1]
            sh(f"input swipe {largura * de // 4} {altura} {largura * ate // 4} {altura} 260")
        espera_um_pouco(0.9)
    raise Falta(nome)


def musica(titulo: str, prateleira: str) -> None:
    area("Músicas")
    aba(prateleira)
    rola_ate(titulo)
    toca(titulo, pausa=6.0)


def parada(nome: str, segura: bool = False):
    """[segura]: a foto depende de um dedo na tela ou de um som curto, então a parada é refeita para o segundo tema."""
    def guarda(funcao):
        PARADAS[nome] = funcao
        if segura:
            DE_DEDO.add(nome)
        return funcao
    return guarda


# ---- Frequência ----

@parada("frequencia")
def _():
    area("Frequência")
    hertz("60")
    som()


@parada("frequencia-digitar")
def _():
    area("Frequência")
    digitar()


@parada("frequencia-misturar")
def _():
    area("Frequência")
    hertz("220")
    som()
    toca("Misturar")
    toca("Mais uma", pausa=2.0)


@parada("frequencia-movimento")
def _():
    area("Frequência")
    som()
    toca("Movimento")
    toca("Vibrato", pausa=2.0)


@parada("frequencia-brincadeiras")
def _():
    area("Frequência")
    toca("Brincadeiras")
    toca("Helicóptero")
    toca("Ver todas as brincadeiras", pausa=2.0)


@parada("frequencia-desenhar")
def _():
    area("Frequência")
    toca("Onda")
    rola_ate("Desenhar", na_altura_de="Senoidal")
    toca("Desenhar", pausa=1.2)
    x0, y0, x1, y1 = limites("Prancheta")
    margem, alto = (x1 - x0) // 8, y1 - y0
    sh(f"input swipe {x0 + margem} {y0 + alto * 3 // 4} {x1 - margem} {y0 + alto // 4} 700")
    time.sleep(1.0)


# ---- Notas ----

@parada("notas-teclado", segura=True)
def _():
    area("Notas")
    toca("Teclado")
    acorde(*DO_MAIOR)
    time.sleep(0.4)


@parada("notas-grade", segura=True)
def _():
    area("Notas")
    toca("Grade")
    acorde(*DO_MAIOR)
    time.sleep(0.4)


@parada("notas-teremim", segura=True)
def _():
    area("Notas")
    toca("Teremim")
    dedo(0.55, 0.40, 5)
    time.sleep(1.2)


@parada("notas-bateria", segura=True)
def _():
    area("Notas")
    toca("Bateria")
    acorde("Tom médio", "Tom grave")


@parada("fabrica", segura=True)
def _():
    area("Notas")
    toca("Teclado")
    toca("Timbre: ")
    toca("Criar timbre", pausa=1.5)
    toca("Inventar", pausa=4.0)
    toca("Ouvir o timbre", pausa=1.2)


# ---- Criar ----

@parada("criar-compor")
def _():
    area("Criar")
    time.sleep(5.0)
    toca_se("Tocar", pausa=4.0)


@parada("criar-quatro-notas")
def _():
    area("Criar")
    time.sleep(3.0)
    toca("Compor a partir de 4 notas suas", pausa=1.2)


@parada("criar-camadas")
def _():
    area("Criar")
    time.sleep(5.0)
    # A areia sai devagar do lugar que as camadas ocupam.
    toca("Camadas", pausa=1.0)
    toca_se("Tocar", pausa=5.0)


@parada("criar-minhas-musicas")
def _():
    area("Criar")
    time.sleep(5.0)
    if toca_se("Salvar"):
        toca_se("Pronto")
    toca("Minhas músicas", pausa=1.2)


@parada("editor")
def _():
    area("Criar")
    time.sleep(5.0)
    toca("Camadas", pausa=1.5)
    toca("Editar", pausa=2.5)
    toca("Tocar", pausa=1.0)
    # O começo da música tem poucas notas, e a foto é do meio dela. Deitado não há fita para tocar: espera a música chegar lá.
    if not toca_se("Música inteira", pausa=3.0):
        time.sleep(15.0)


# ---- Músicas ----

@parada("musicas")
def _():
    area("Músicas")
    aba("Clássicos")


@parada("musicas-tocador")
def _():
    musica("Für Elise", "Clássicos")


@parada("musicas-ficha")
def _():
    musica("Odeon", "Brasil")
    rola_ate("Ficha", na_altura_de="Roupagem")
    toca("Ficha", pausa=1.0)


@parada("musicas-junto")
def _():
    musica("Ode à Alegria", "Clássicos")
    rola_ate("Junto", na_altura_de="Roupagem")
    toca("Junto", pausa=3.0)


@parada("musicas-eletronica")
def _():
    area("Músicas")
    aba("Eletrônica")


@parada("musicas-toques")
def _():
    area("Músicas")
    aba("Toques")


@parada("compartilhar")
def _():
    musica("Für Elise", "Clássicos")
    toca("Compartilhar", pausa=2.5)


# ---- Caixinha, Ajustes e Brincar ----

@parada("caixinha")
def _():
    area("Frequência")
    toca("Caixinha", pausa=2.0)


@parada("ajustes")
def _():
    area("Frequência")
    toca("Ajustes", pausa=1.2)


@parada("creditos")
def _():
    area("Frequência")
    toca("Ajustes", pausa=1.0)
    rola_ate("Créditos")
    toca("Créditos", pausa=1.2)


@parada("efeitos")
def _():
    area("Frequência")
    som()
    toca("Efeito: ", pausa=1.5)


def brincando(cenario: str, *dedos: tuple[float, float]) -> None:
    """Os toques vão em um comando só: um por vez, o primeiro já teria sumido quando o último chegasse."""
    area("Frequência")
    toca("Brincar", pausa=1.2)
    # Só na primeira vez, uma gaveta explica a saída.
    toca_se("Começar")
    toca(cenario, pausa=2.0)
    largura, altura = tela()
    sh("; ".join(f"input tap {int(x * largura)} {int(y * altura)}; sleep 0.1" for x, y in dedos))


@parada("brincar-fogos", segura=True)
def _():
    brincando("Fogos", (0.5, 0.62), (0.2, 0.5), (0.8, 0.46), (0.48, 0.33), (0.78, 0.7), (0.22, 0.72), (0.2, 0.28), (0.8, 0.27), (0.5, 0.5))


@parada("brincar-bichos", segura=True)
def _():
    brincando("Bichos", (0.13, 0.36), (0.63, 0.48), (0.37, 0.6), (0.87, 0.72), (0.13, 0.84), (0.63, 0.36), (0.37, 0.84))


# ---- os 12 efeitos, cada um na área em que estreia ----

def na_frequencia(nome: str, numero: str):
    def _():
        area("Frequência")
        hertz(numero)
        som()
        efeito(nome)
    return _


def na_musica(nome: str, titulo: str, prateleira: str):
    def _():
        musica(titulo, prateleira)
        efeito(nome)
        time.sleep(8.0)
    return _


def nas_notas(nome: str):
    def _():
        area("Notas")
        toca("Teclado")
        efeito(nome)
        acorde(*DO_MAIOR)
        time.sleep(0.6)
    return _


for _nome, _funcao in {
    "efeito-placa": na_frequencia("Placa", "880"),
    "efeito-osciloscopio": na_frequencia("Osciloscópio", "220"),
    "efeito-agua": na_frequencia("Água", "440"),
    "efeito-alto-falante": na_frequencia("Alto-falante", "60"),
    "efeito-lissajous": nas_notas("Lissajous"),
    "efeito-cordas": nas_notas("Cordas"),
    "efeito-formas": nas_notas("Formas"),
    "efeito-rio": na_musica("Rio de notas", "Cânone em Ré", "Clássicos"),
    "efeito-aurora": na_musica("Aurora", "Clair de Lune", "Clássicos"),
    "efeito-dunas": na_musica("Dunas", "Na Gruta do Rei da Montanha", "Clássicos"),
    "efeito-constelacao": na_musica("Constelação", "Für Elise", "Clássicos"),
    "efeito-fogos": na_musica("Fogos", "Can-Can", "Clássicos"),
}.items():
    parada(_nome, segura=_funcao.__qualname__.startswith("nas_notas"))(_funcao)


def vai(nome: str) -> str | None:
    """Faz a parada e devolve o que faltou. A segunda tentativa, com mais folga, separa a tela lenta da tela errada."""
    global folga
    falta = None
    for folga in (1.0, 2.5):
        try:
            PARADAS[nome]()
            falta = None
            break
        except Falta as erro:
            falta = str(erro)
            print(f"  {nome}: não achei \"{falta}\" com folga {folga}", flush=True)
    folga = 1.0
    return falta


def main() -> int:
    argumentos = [a for a in sys.argv[1:] if not a.startswith("--")]
    if "--lista" in sys.argv:
        print("\n".join(PARADAS))
        return 0
    if not argumentos:
        print(__doc__)
        return 64
    pasta, pedidos = argumentos[0], argumentos[1:]
    os.makedirs(pasta, exist_ok=True)
    temas = [t for t in ("escuro", "claro") if f"--{t}" in sys.argv] or ["escuro", "claro"]
    escolhidas = [n for n in PARADAS if not pedidos or any(n.startswith(p) for p in pedidos)]
    faltas = []
    # Na primeira tela cheia, o Android explica como sair dela, por cima do app. A explicação não faz parte das fotos.
    sh("settings put secure immersive_mode_confirmations confirmed")
    if "--limpo" in sys.argv:
        limpa()
    abre()  # a tela inicial do celular não deita
    gira("--deitado" in sys.argv)
    for nome in escolhidas:
        for vez, tema in enumerate(temas):
            sh(f"cmd uimode night {'yes' if tema == 'escuro' else 'no'}")
            # O segundo tema troca com a tela aberta e o som tocando, como o celular faz ao anoitecer.
            falta = vai(nome) if vez == 0 or nome in DE_DEDO else espera_um_pouco(2.5)
            if falta:
                faltas.append(f"{nome} ({tema}): não achei \"{falta}\"")
                print("  FALTA", faltas[-1], flush=True)
            with open(os.path.join(pasta, f"{nome}-{tema}.png"), "wb") as arquivo:
                arquivo.write(adb("exec-out", "screencap", "-p"))
            print(f"  {nome}-{tema}", flush=True)
    gira(False)
    sh(f"am force-stop {APP}")
    print(f"{len(escolhidas) * len(temas)} fotos, {len(faltas)} paradas com falta")
    return 1 if faltas else 0


if __name__ == "__main__":
    raise SystemExit(main())
