"""Procura no APK pronto as funções que o Android mais antigo aceito pelo app ainda não tem. Chamar uma delas fecha o app nesse aparelho.

Uso: python3 tools/funcoes_novas.py <app.apk> [mapping.txt]

Os testes não veem esse defeito: eles rodam no Java do computador, que é mais novo, e o emulador principal é o Android mais recente. O caso
típico é `lista.removeLast()`, que o Kotlin liga à função do Java 21, presente só do Android 15 em diante.

Uma função nova só vale atrás de uma pergunta pela versão do sistema: quem chama, ou todos os que chamam quem chama, lê `SDK_INT`. Sem ela,
sai com erro. As bibliotecas às vezes perguntam mais longe ou de outro jeito: as delas saem como aviso, para se olhar. O `mapping.txt`
devolve os nomes às classes do APK assinado.
"""

import functools
import glob
import os
import re
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as xml
import zipfile

SDK = os.environ.get("ANDROID_HOME", os.path.expanduser("~/Android/Sdk"))


def mais_novo(padrao: str) -> str:
    return max(glob.glob(os.path.join(SDK, padrao)), key=lambda p: [int(n) for n in re.findall(r"\d+", p)])


class Android:
    """Em que versão do Android cada função apareceu, contando o que ela herda."""

    def __init__(self):
        self.classes = {c.get("name"): c for c in xml.parse(mais_novo("platforms/android-*/data/api-versions.xml")).getroot()}
        self.metodos = {nome: {m.get("name"): float(m.get("since", 1)) for m in c.iter("method")} for nome, c in self.classes.items()}

    @functools.cache
    def desde(self, classe: str, funcao: str) -> float | None:
        c = self.classes.get(classe)
        if c is None:
            return None
        achadas = [self.metodos[classe][funcao]] if funcao in self.metodos[classe] else []
        for mae in (*c.iter("extends"), *c.iter("implements")):
            herdada = self.desde(mae.get("name"), funcao)
            if herdada:
                achadas.append(max(herdada, float(mae.get("since", 1))))
        return max(min(achadas), float(c.get("since", 1))) if achadas else None


def chamadas(apk: str):
    """De quem cada classe herda, quem a monta, o que ela mesma define, quem chama o quê, e quem pergunta a versão do sistema."""
    despeja = mais_novo("build-tools/*/dexdump")
    maes, montada_por, definidas, feitas, pergunta = {}, {}, set(), set(), set()
    with tempfile.TemporaryDirectory() as pasta, zipfile.ZipFile(apk) as z:
        for dex in (n for n in z.namelist() if re.fullmatch(r"classes\d*\.dex", n)):
            saida = subprocess.run([despeja, "-d", z.extract(dex, pasta)], capture_output=True, check=True).stdout
            classe = quem = ""
            em_interfaces = False
            for linha in saida.decode("utf-8", "replace").splitlines():
                if m := re.match(r"  Class descriptor  : 'L(.+);'", linha):
                    classe = m[1]
                elif m := re.match(r"  Superclass        : 'L(.+);'", linha):
                    maes[classe] = [m[1]]
                elif linha.startswith("  Interfaces "):
                    em_interfaces = True
                elif em_interfaces and (m := re.match(r"    #\d+ +: 'L(.+);'", linha)):
                    maes[classe].append(m[1])
                elif m := re.match(r"[0-9a-f]+: +\|\[[0-9a-f]+\] (.+)\.([^.:]+):(\(\S+)", linha):
                    em_interfaces = False
                    quem = f"{m[1]}.{m[2]}{m[3]}"
                    definidas.add(quem)
                elif "SDK_INT" in linha:
                    pergunta.add(quem)
                elif m := re.search(r": new-instance v\d+, L([^;]+);", linha):
                    montada_por.setdefault(m[1].replace("/", "."), set()).add(quem)
                elif m := re.search(r"\|[0-9a-f]+: invoke-\S+ \{.*\}, L([^;]+);\.([^:]+):(\S+)", linha):
                    feitas.add((quem, m[1], m[2] + m[3]))
    return maes, montada_por, definidas, feitas, pergunta


def nomes(mapa: str | None) -> dict[str, str]:
    if not mapa:
        return {}
    with open(mapa, encoding="utf-8") as linhas:
        return dict(reversed(m.groups()) for m in (re.match(r"(\S+) -> (\S+):$", linha) for linha in linhas) if m)


def main() -> int:
    if len(sys.argv) < 2:
        print(__doc__)
        return 64
    ficha = subprocess.run([mais_novo("build-tools/*/aapt2"), "dump", "badging", sys.argv[1]], capture_output=True, text=True).stdout
    minimo = int(re.search(r"(?:minSdkVersion|sdkVersion):'(\d+)'", ficha)[1])
    android, original = Android(), nomes(sys.argv[2] if len(sys.argv) > 2 else None)
    maes, montada_por, definidas, feitas, pergunta = chamadas(sys.argv[1])
    de_quem = {}
    for quem, classe, funcao in feitas:
        de_quem.setdefault(f"{classe.replace('/', '.')}.{funcao}", set()).add(quem)

    def sem_pergunta(quem: str, longe: int = 0) -> set[str]:
        """Os caminhos até a função em que ninguém pergunta a versão, cada um pelo nome de quem está mais longe."""
        # Se todos os que montam a classe perguntam antes, tudo o que ela faz está protegido.
        monta = montada_por.get(quem.split("(")[0].rsplit(".", 1)[0])
        if quem in pergunta or monta and monta <= pergunta:
            return set()
        if longe == 3 or not de_quem.get(quem):
            return {quem}
        return set().union(*(sem_pergunta(q, longe + 1) for q in de_quem[quem]))

    def dono(quem: str) -> str:
        classe, metodo = quem.split("(")[0].rsplit(".", 1)
        return original.get(classe, classe) + "." + metodo

    @functools.cache
    def no_android(classe: str, funcao: str) -> str | None:
        """A classe do Android a que a chamada chega: pela mãe ou, se ela não tem a função, por uma interface, como faz a lista do Compose."""
        if classe in android.classes:
            return classe if android.desde(classe, funcao) else None
        # Uma classe do app que define a função não chega à do Android: é o caso da fila do Kotlin, que também tem `removeLast`.
        if classe not in maes or f"{classe.replace('/', '.')}.{funcao}" in definidas:
            return None
        return next((achada for mae in maes[classe] if (achada := no_android(mae, funcao))), None)

    erros, vistas = 0, 0
    for quem, chamada, funcao in sorted(feitas):
        classe = no_android(chamada, funcao)
        if not classe:
            continue
        desde = android.desde(classe, funcao)
        if not desde or desde <= minimo:
            continue
        vistas += 1
        if soltos := sem_pergunta(quem):
            # O compilador junta chamadas repetidas em uma peça com nome sem sentido: quem importa é quem usa a peça.
            perto = de_quem.get(quem, {quem}) if "Synthetic" in dono(quem) else {quem}
            # As bibliotecas do Kotlin procuram a função antes de usá-la, sem falar em versão.
            do_kotlin = all(dono(q).startswith(("kotlin.", "kotlinx.")) for q in perto)
            culpado = any(dono(q).startswith("app.ressoa") for q in perto) or classe.startswith("java") and not do_kotlin
            erros += culpado
            print(f"  {'ERRO ' if culpado else 'aviso'} API {desde:g}: {classe.replace('/', '.')}.{funcao}")
            print(f"        em {', '.join(sorted(set(map(dono, perto))))}")
    print(f"{len(feitas)} chamadas, {vistas} a funções mais novas que a API {minimo}, {erros} sem proteção")
    return 1 if erros else 0


if __name__ == "__main__":
    raise SystemExit(main())
