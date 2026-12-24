"""Testes da lista de músicas: ninguém do catálogo fica de fora, ela está em dia e toda obra está em domínio público.

Uso: tools/.venv/bin/python tools/musicas/teste_lista.py
"""

import datetime
import json
import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import lista  # noqa: E402


class Lista(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.texto = lista.SAIDA.read_text(encoding="utf-8")
        cls.musicas, cls.eletronicas = lista.catalogo("catalogo"), lista.catalogo("eletronica")

    def test_toda_musica_do_catalogo_esta_na_lista(self):
        for m in self.musicas:
            with self.subTest(m["id"]):
                self.assertIn(f"\n### {m['numero']}. {lista.pt(m['title'])}\n", self.texto)
                for endereco in lista.enderecos(m["source"]):
                    self.assertIn(f"(<{endereco}>)", self.texto)

    def test_toda_eletronica_esta_na_lista(self):
        for m in self.eletronicas:
            with self.subTest(m["id"]):
                self.assertIn(f"\n| {m['numero']} | {lista.pt(m['title'])} |", self.texto)

    def test_toda_cantiga_brasileira_diz_a_versao_escolhida(self):
        versoes = lista.le(lista.VERSOES)
        self.assertLessEqual({int(n) for n in versoes}, {m["numero"] for m in self.musicas})
        for m in self.musicas:
            if m["category"] == "brasil-infantil":
                with self.subTest(m["id"]):
                    self.assertIn(str(m["numero"]), versoes)

    def test_nenhuma_anotacao_interna_vai_para_o_app(self):
        for m in self.musicas:
            with self.subTest(m["id"]):
                self.assertEqual(m["sourceLicense"], lista.licenca(m["sourceLicense"]))

    def test_nenhuma_pendente(self):
        self.assertEqual(self.texto.count("**Aprovada.**"), len(self.musicas))
        self.assertNotIn("PENDENTE", self.texto)

    @unittest.skipUnless(lista.FONTES.is_dir(), "a pasta fontes/ não está nesta máquina")
    def test_a_lista_esta_em_dia(self):
        self.assertEqual(lista.documento(), self.texto, "rode tools/musicas/lista.py")


class Dominio(unittest.TestCase):
    def test_toda_obra_do_catalogo_e_livre(self):
        self.assertEqual(lista.protegidas(lista.catalogo("catalogo"), datetime.date.today().year), [])

    def test_acusa_a_obra_protegida(self):
        obra = {"id": "x", "composer": "Richard Strauss", "year": "1896"}
        self.assertEqual(lista.protegidas([obra], 2020), [])
        self.assertEqual(lista.protegidas([obra], 2019), ["x: Richard Strauss morreu em 1949, livre a partir de 2020"])
        self.assertEqual(lista.protegidas([obra | {"composer": "Tradicional", "year": "1931"}], 2026),
                         ["x: publicada em 1931, livre nos Estados Unidos a partir de 2027"])


class Origem(unittest.TestCase):
    def test_a_versao_aponta_para_a_musica_do_tema(self):
        musicas = lista.catalogo("catalogo")
        for m in musicas:
            self.assertIs(lista.tema_de(m, musicas), m)
        renomeada = {"id": "versao", "source": musicas[0]["source"].replace("Wikipedia", "Wikipédia (en)")}
        self.assertIs(lista.tema_de(renomeada, musicas), musicas[0])
        self.assertIsNone(lista.tema_de({"id": "original", "source": ""}, musicas))

    def test_os_estilos_tem_nome(self):
        nomes = lista.estilos()
        for m in lista.catalogo("eletronica"):
            if not m["source"]:
                self.assertIn(m["style"], nomes)


if __name__ == "__main__":
    unittest.main()
