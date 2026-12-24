"""O caminho completo: o que se faz na tela sai certo na saída de som do computador e volta igual depois.

Uso: SERIAL=emulator-5590 tools/.venv/bin/python tools/caminho.py hertz|notas|salvar

  hertz   digita 20, 60, 440, 1.000 e 10.000 Hz na Frequência e mede cada um: erro de até 0,1 Hz
  notas   toca o começo de sete músicas e confere as notas com a partitura (`tools/medir_musica.py`)
  salvar  compõe, salva, encerra o app, reabre e compara a música nota por nota, pelo arquivo que ele compartilha

O app começa como recém-instalado: uma segunda onda ou um vibrato que ficou ligado mudaria a medida. Para `notas`, o estúdio toca a mesma
partitura no computador e serve de referência: monte-o antes com `tools/g.sh :studio:installDist`.
"""

import json
import pathlib
import shlex
import subprocess
import sys
import threading
import time

import numpy as np
import soundfile as sf

from medir_saida import grava
from passeio import APP, Falta, aba, acha, adb, area, centro, hertz, limpa, pecas, rola_ate, sh, som, toca

RAIZ = pathlib.Path(__file__).resolve().parents[1]
PASTA = RAIZ / "build/caminho"
FREQUENCIAS = (20, 60, 440, 1000, 10000)
# As eletrônicas daqui têm melodia desde o começo: quase todas as outras passam meio minuto só com ritmo e acordes.
MUSICAS = {
    "fur-elise": ("Für Elise", "Clássicos"), "ode-a-alegria": ("Ode à Alegria", "Clássicos"), "canone-em-re": ("Cânone em Ré", "Clássicos"),
    "odeon": ("Odeon", "Brasil"), "eb36-sonata-ao-luar-synthwave": ("Sonata ao Luar Synthwave", "Eletrônica"),
    "eb41-fada-acucarada-trap": ("Dança da Fada Açucarada Trap", "Eletrônica"),
    "eb45-the-entertainer-electro-swing": ("The Entertainer Electro Swing", "Eletrônica"),
}
# Quanto da música se confere, e a folga para ela abrir em um emulador ocupado.
TRECHO, FOLGA = 15.0, 9.0
# O emulador anuncia a saída como o alto-falante do celular, que o app trata a partir deste grave.
GRAVE = "150"
BAIXADOS = "/sdcard/Download/Ressoa"


def mede(programa: str, *argumentos: str) -> bool:
    return subprocess.run([sys.executable, "-W", "ignore", str(RAIZ / "tools" / programa), *argumentos], check=False).returncode == 0


def confere_hertz() -> list[str]:
    area("Frequência")
    erradas = []
    for pedida in FREQUENCIAS:
        hertz(str(pedida))
        if not centro(pecas(), "Parar"):
            som()
        print(f"{pedida} Hz:", flush=True)
        if not mede("medir_saida.py", "6", str(pedida), str(PASTA / f"{pedida}hz.wav")):
            erradas.append(f"{pedida} Hz")
    return erradas


def referencia(musica: str) -> pathlib.Path:
    ref = PASTA / f"ref-{musica}.wav"
    partitura = RAIZ / f"songs/src/main/assets/songs/{musica}.json"
    if not ref.exists() or ref.stat().st_mtime < partitura.stat().st_mtime:
        subprocess.run([str(RAIZ / "tools/estudio.sh"), "wav", musica, "INSTRUMENTS", str(ref), GRAVE], check=True)
    return ref


def confere_notas() -> list[str]:
    erradas = []
    for musica, (titulo, prateleira) in MUSICAS.items():
        ref, gravacao = referencia(musica), PASTA / f"{musica}.wav"
        area("Músicas")
        aba(prateleira)
        rola_ate(titulo)
        # A gravação começa antes do toque: a primeira nota também se confere.
        gravador = threading.Thread(target=grava, args=(TRECHO + FOLGA, str(gravacao)))
        gravador.start()
        toca(titulo, pausa=0.0)
        gravador.join()
        if not mede("medir_musica.py", musica, str(gravacao), str(ref), str(TRECHO)):
            erradas.append(titulo)
    return erradas


def exporta(nome: str) -> dict:
    """A música que está na tela, pelo arquivo `.ressoa` que o app salva na pasta Download."""
    antes = set(sh(f"ls {BAIXADOS}").splitlines())
    toca("Compartilhar", pausa=1.5)
    # O primeiro "Ressoa" é o nome do app, atrás da gaveta.
    toca("Ressoa", vez=1, pausa=1.0)
    toca("Salvar")
    fim = time.monotonic() + 30
    while not (novos := set(sh(f"ls {BAIXADOS}").splitlines()) - antes):
        if time.monotonic() > fim:
            raise Falta("arquivo .ressoa salvo")
        time.sleep(0.5)
    time.sleep(1.0)
    arquivo, salvo = PASTA / f"{nome}.ressoa", f"{BAIXADOS}/{novos.pop()}"
    adb("pull", salvo, str(arquivo))
    # O app não salva duas vezes a mesma música: com este arquivo no lugar, a próxima cópia não nasceria.
    sh(f"rm {shlex.quote(salvo)}")
    return json.loads(arquivo.read_text(encoding="utf-8"))


def confere_salvar() -> list[str]:
    area("Criar")
    # A primeira música sai sozinha, sorteada.
    toca("Salvar", espera=30.0, pausa=1.5)
    toca("Pronto", pausa=1.5)
    antes = exporta("antes")
    titulo, notas = antes["song"]["title"], sum(len(faixa["notes"]) // 4 for faixa in antes["song"]["tracks"])
    sh(f"am force-stop {APP}")

    area("Criar")
    toca("Minhas músicas", pausa=1.5)
    # O primeiro é o título no alto da tela; a linha da lista vem depois.
    toca(titulo, vez=1)
    if not acha("Pausar", espera=30.0):
        raise Falta("a música tocando")
    gravacao = PASTA / "salva.wav"
    grava(6.0, str(gravacao))
    volume = 20 * np.log10(max(float(np.sqrt(np.mean(sf.read(gravacao)[0] ** 2))), 1e-9))
    depois = exporta("depois")
    print(f"{titulo}: {notas} notas, {len(antes['song']['tracks'])} faixas; depois de reaberta soa a {volume:.1f} dBFS")
    return [erro for erro, houve in (("a música voltou diferente", antes != depois), ("a música voltou muda", volume < -40)) if houve]


def main() -> int:
    provas = {"hertz": confere_hertz, "notas": confere_notas, "salvar": confere_salvar}
    if len(sys.argv) != 2 or sys.argv[1] not in provas:
        print(__doc__)
        return 64
    PASTA.mkdir(parents=True, exist_ok=True)
    limpa()
    # Um emulador zerado sai com o volume em um terço, e o som fica perto demais do chiado dele.
    sh("cmd audio set-volume 3 15")
    erradas = provas[sys.argv[1]]()
    print("NÃO PASSA: " + ", ".join(erradas) if erradas else "passa")
    return 1 if erradas else 0


if __name__ == "__main__":
    raise SystemExit(main())
