"""Testes do comparador de temas: ele precisa aprovar o que é igual e reprovar o que é diferente.

Uso: tools/.venv/bin/python tools/musicas/teste_compara_tema.py
"""

import json
import pathlib
import sys
import tempfile
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from compara_tema import confere  # noqa: E402

CABECALHO = "X:1\nT:t\nM:{m}\nL:{l}\nK:{k}\n"
# Brilha, brilha, estrelinha: 28 notas nos dois primeiros versos
ESTRELA = "CCGG|AAG2|FFEE|DDC2|GGFF|EED2|GGFF|EED2|"


def abc(corpo: str, m="4/4", l="1/4", k="C") -> str:
    return CABECALHO.format(m=m, l=l, k=k) + corpo + "\n"


class ComparaTema(unittest.TestCase):
    def roda(self, a: str, b: str, **extra_b) -> dict:
        with tempfile.TemporaryDirectory() as d:
            pasta = pathlib.Path(d)
            (pasta / "a.abc").write_text(a, encoding="utf-8")
            (pasta / "b.abc").write_text(b, encoding="utf-8")
            (pasta / "fonte.json").write_text(json.dumps(
                {"tema": {"a": {"arquivo": "a.abc"}, "b": {"arquivo": "b.abc", **extra_b}}}), encoding="utf-8")
            return confere(pasta / "fonte.json")

    def test_fontes_iguais_sao_aprovadas(self):
        r = self.roda(abc(ESTRELA), abc(ESTRELA))
        self.assertTrue(r["aprovado"])
        self.assertEqual(r["diferencas"], [])

    def test_outro_tom_e_o_mesmo_tema(self):
        r = self.roda(abc(ESTRELA), abc("GGdd|eed2|ccBB|AAG2|ddcc|BBA2|ddcc|BBA2|", k="G"))
        self.assertTrue(r["aprovado"])
        self.assertEqual(r["transposicao"], 7)

    def test_notacao_em_valores_menores_e_o_mesmo_tema(self):
        r = self.roda(abc(ESTRELA), abc(ESTRELA, m="2/4", l="1/8"))
        self.assertTrue(r["aprovado"])
        self.assertEqual(r["escala_de_tempo"], "2")

    def test_staccato_escrito_com_pausa_e_o_mesmo_tema(self):
        r = self.roda(abc(ESTRELA), abc(ESTRELA.replace("AAG2", "AAGz")))
        self.assertTrue(r["aprovado"])

    def test_nota_ligada_entre_compassos_conta_uma_vez(self):
        ligada = abc("CCGG|AAG2-|G2FF|EEDD|C4|")
        self.assertEqual(self.roda(ligada, ligada)["notas"], [14, 14])
        self.assertFalse(self.roda(ligada, abc("CCGG|AAG2|G2FF|EEDD|C4|"))["aprovado"])

    def test_uma_nota_errada_reprova_e_mostra_o_compasso(self):
        r = self.roda(abc(ESTRELA), abc(ESTRELA.replace("FFEE", "FFED")))
        self.assertFalse(r["aprovado"])
        self.assertTrue(any("c.3" in (x["a"] or "") for x in r["diferencas"]))

    def test_ritmo_errado_reprova_mesmo_com_as_notas_certas(self):
        r = self.roda(abc(ESTRELA), abc(ESTRELA.replace("AAG2", "A3/2A/2G2")))
        self.assertEqual(r["intervalos"], 1.0)
        self.assertFalse(r["aprovado"])

    def test_acompanhamento_abaixo_da_melodia_nao_entra(self):
        com_acordes = abc(ESTRELA.replace("CCGG", "[CEG][CEG][GBd][GBd]").replace("AAG2", "[Acf][Acf][GBd]2"))
        r = self.roda(abc(ESTRELA), com_acordes, linha="inferior")
        self.assertTrue(r["aprovado"])

    def test_compassos_pedidos_contam_a_partir_de_um(self):
        # b tem os mesmos quatro primeiros compassos e depois muda: só o trecho 1-4 pode ser aprovado
        outra = abc("CCGG|AAG2|FFEE|DDC2|CEGc|c4|CEGc|c4|")
        self.assertFalse(self.roda(abc(ESTRELA), outra)["aprovado"])
        self.assertEqual(self.roda(abc(ESTRELA[:20]), outra, compassos="1-4")["notas"], [14, 14])
        self.assertTrue(self.roda(abc(ESTRELA[:20]), outra, compassos="1-4")["aprovado"])

    def test_anacruse_continua_sendo_o_compasso_zero(self):
        com_anacruse = abc("G|CCGG|AAG2|FFEE|DDC2|")
        self.assertTrue(self.roda(abc(ESTRELA[:20]), com_anacruse, compassos="1-4")["aprovado"])

    def test_tema_curto_demais_nao_vale_como_prova(self):
        with self.assertRaises(ValueError):
            self.roda(abc("CDE2|"), abc("CDE2|"))


if __name__ == "__main__":
    unittest.main()
