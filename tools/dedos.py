"""Encosta vários dedos na tela ao mesmo tempo, segura e solta. O `input` do Android só sabe usar um.

Uso: SERIAL=emulator-5590 python3 tools/dedos.py <milissegundos> x,y [x,y …]

  dedos.py 2600 128,128 1312,128            sai de Brincar: dois cantos por mais de dois segundos
  dedos.py 1500 300,900>300,1500 900,1200   o primeiro dedo anda enquanto o segundo fica parado

O comando `uinput` do Android cria um painel de toque de mentira. Registrar o painel leva perto de um segundo por chamada.
"""

import json
import os
import re
import subprocess
import sys

SERIAL = os.environ.get("SERIAL", "emulator-5590")
ADB = os.path.join(os.environ.get("ANDROID_HOME", os.path.expanduser("~/Android/Sdk")), "platform-tools/adb")

# Códigos do Linux para eventos de toque (linux/input-event-codes.h).
EV_SYN, EV_KEY, EV_ABS = 0, 1, 3
BTN_TOUCH = 330
SLOT, TOUCH_MAJOR, X, Y, TRACKING_ID, PRESSURE = 47, 48, 53, 54, 57, 58
PASSO_MS = 16


def shell(*partes: str, entrada: str | None = None) -> str:
    feito = subprocess.run([ADB, "-s", SERIAL, "shell", *partes], input=entrada, capture_output=True, text=True, check=False)
    return feito.stdout + feito.stderr


def tela() -> tuple[int, int]:
    m = re.search(r"cur=(\d+)x(\d+)", shell("dumpsys window displays"))
    if not m:
        raise SystemExit(f"{SERIAL} não respondeu com o tamanho da tela")
    return int(m.group(1)), int(m.group(2))


def painel(largura: int, altura: int) -> dict:
    limites = {SLOT: 9, TOUCH_MAJOR: 255, X: largura - 1, Y: altura - 1, TRACKING_ID: 65535, PRESSURE: 255}
    return {
        "id": 1, "command": "register", "name": "Dedos de teste", "vid": 0x18D1, "pid": 0xABCD, "bus": "usb",
        # 100 a 103 e 110 são os pedidos UI_SET_* do uinput: tipos de evento, teclas, eixos e o aviso de que é uma tela.
        "configuration": [
            {"type": 100, "data": [EV_KEY, EV_ABS]}, {"type": 101, "data": [BTN_TOUCH]}, {"type": 103, "data": list(limites)},
            {"type": 110, "data": [1]},
        ],
        "abs_info": [
            {"code": eixo, "info": {"value": 0, "minimum": 0, "maximum": maior, "fuzz": 0, "flat": 0, "resolution": 0}}
            for eixo, maior in limites.items()
        ],
    }


def eventos(lista: list[int]) -> dict:
    return {"id": 1, "command": "inject", "events": lista + [EV_SYN, 0, 0]}


def espera(ms: int) -> dict:
    return {"id": 1, "command": "delay", "duration": ms}


def roteiro(ms: int, caminhos: list[list[tuple[int, int]]]) -> list[dict]:
    desce, sobe = [], []
    for i, caminho in enumerate(caminhos):
        x, y = caminho[0]
        desce += [EV_ABS, SLOT, i, EV_ABS, TRACKING_ID, 100 + i, EV_ABS, X, x, EV_ABS, Y, y, EV_ABS, TOUCH_MAJOR, 40, EV_ABS, PRESSURE, 90]
        sobe += [EV_ABS, SLOT, i, EV_ABS, TRACKING_ID, -1]
    passos = [painel(*tela()), espera(1500), eventos(desce + [EV_KEY, BTN_TOUCH, 1])]
    if any(len(c) > 1 for c in caminhos):
        quantos = max(1, ms // PASSO_MS)
        for passo in range(1, quantos + 1):
            anda = []
            for i, caminho in enumerate(caminhos):
                (x0, y0), (x1, y1) = caminho[0], caminho[-1]
                anda += [EV_ABS, SLOT, i, EV_ABS, X, x0 + (x1 - x0) * passo // quantos, EV_ABS, Y, y0 + (y1 - y0) * passo // quantos]
            passos += [espera(ms // quantos), eventos(anda)]
    else:
        passos.append(espera(ms))
    return passos + [eventos(sobe + [EV_KEY, BTN_TOUCH, 0]), espera(300)]


def main() -> int:
    if len(sys.argv) < 3:
        print(__doc__)
        return 64
    caminhos = [[(int(x), int(y)) for x, y in (ponto.split(",") for ponto in dedo.split(">"))] for dedo in sys.argv[2:]]
    ms = int(sys.argv[1])
    resposta = shell("uinput", "-", entrada="\n".join(json.dumps(p) for p in roteiro(ms, caminhos))).strip()
    if resposta:
        print(resposta[:600], file=sys.stderr)
        return 1
    print(f"{len(caminhos)} dedos por {ms} ms")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
