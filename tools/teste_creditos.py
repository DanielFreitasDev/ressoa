"""Testes dos créditos: nenhum som, fonte de letra ou biblioteca do APK fica de fora, e os arquivos gerados estão em dia.

Uso: tools/.venv/bin/python tools/teste_creditos.py

A lista de bibliotecas é conferida contra o APK pela tarefa `:app:confereBibliotecas`, que roda em `check` e em todo `assembleRelease`.
"""

import json
import pathlib
import re
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import creditos  # noqa: E402
from creditos import RAIZ, lista  # noqa: E402


class Creditos(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.textos = creditos.textos()
        cls.app = lista.le(creditos.SAIDA_APP)
        cls.documento = creditos.SAIDA_TEXTO.read_text(encoding="utf-8")

    def test_todo_som_do_aplicativo_tem_credito(self):
        """Cada pasta ou arquivo de gravação em samples/ aparece na tela e no documento."""
        pasta = creditos.GRAVACOES.parent
        gravados = {p.relative_to(pasta).parts[0].split(".")[0] for p in pasta.rglob("*.flac")}
        citados = {s["id"] for r in self.app["recordings"] for s in r["sounds"]}
        self.assertTrue(gravados)
        self.assertEqual(gravados - citados, set())
        for som in citados:
            self.assertIn(f"(`{som}`)", self.documento)

    def test_toda_fonte_de_letra_tem_credito(self):
        arquivos = [p.name for ext in ("ttf", "otf") for p in RAIZ.glob(f"*/src/main/res/font/*.{ext}")]
        self.assertEqual(arquivos, [self.textos["arquivo_da_fonte"]])
        self.assertIn(self.app["font"]["name"], self.documento)

    def test_toda_biblioteca_do_apk_tem_credito(self):
        pecas = {p for b in self.app["libraries"] for p in b["parts"]}
        for coordenada in (creditos.PASTA / "bibliotecas.txt").read_text().split():
            self.assertIn(coordenada, pecas)
            self.assertIn(f"`{coordenada}`", self.documento)

    def test_todo_codigo_embutido_no_motor_tem_credito(self):
        terceiros = {p.stem for p in creditos.DR_FLAC.parent.glob("*.h")}
        self.assertEqual(terceiros - {b["name"] for b in self.app["libraries"]}, set())

    def test_o_texto_da_licenca_do_dr_flac_e_o_do_codigo(self):
        texto = (creditos.APP / "licenses/dr-flac.txt").read_text(encoding="utf-8").strip()
        self.assertIn(texto, creditos.DR_FLAC.read_text(encoding="utf-8"))

    def test_nenhum_nome_da_gravacao_se_perde(self):
        for c in lista.le(creditos.GRAVACOES):
            nomes = next(r["names"] for r in self.app["recordings"] if r["library"] == c["biblioteca"])
            self.assertTrue(all(n in self.documento for n in nomes))
            if c["licenca"].startswith("CC BY"):
                self.assertEqual(sorted(nomes), sorted(re.split(r", | e ", c["autor"])))

    def test_estao_em_dia(self):
        if not lista.FONTES.is_dir():
            self.skipTest("a pasta fontes/ não está nesta máquina")
        self.assertEqual(creditos.json_do_app(self.textos), creditos.SAIDA_APP.read_text(encoding="utf-8"), "rode tools/creditos.py")
        self.assertEqual(creditos.documento(self.textos), self.documento, "rode tools/creditos.py")


if __name__ == "__main__":
    unittest.main()
