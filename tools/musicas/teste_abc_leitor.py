"""Testes do leitor de ABC e da retirada de enfeites do LilyPond.

Cada teste é um defeito já visto: a nota errada passava calada para a música.
Uso: tools/.venv/bin/python tools/musicas/teste_abc_leitor.py
"""

import pathlib
import sys
import tempfile
import unittest
from fractions import Fraction as F

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from abc_leitor import le_abc  # noqa: E402
from partitura import carrega, notas  # noqa: E402

CABECALHO = "X:1\nT:t\nM:4/4\nL:1/4\nK:C\n"


def alturas(corpo: str, parte=0, cabecalho=CABECALHO) -> list[int]:
    return [n.altura for n in notas(le_abc(cabecalho + corpo + "\n"), parte)]


def ritmo(corpo: str, parte=0, cabecalho=CABECALHO) -> list[tuple[int, F]]:
    return [(n.altura, n.duracao) for n in notas(le_abc(cabecalho + corpo + "\n"), parte)]


class Acidentes(unittest.TestCase):
    def test_acidente_vale_ate_o_fim_do_compasso(self):
        self.assertEqual(alturas("^c c d c|c4|"), [73, 73, 74, 73, 72])

    def test_bequadro_cancela_e_tambem_vale_ate_o_fim_do_compasso(self):
        self.assertEqual(alturas("^F F =F F|"), [66, 66, 65, 65])

    def test_acidente_vale_so_na_sua_oitava(self):
        self.assertEqual(alturas("^c C c2|"), [73, 60, 73])

    def test_acidente_dentro_de_acorde_vale_para_as_notas_seguintes(self):
        self.assertEqual(alturas("[A^c]2 c2|"), [69, 73, 73])

    def test_ligadura_leva_o_acidente_para_o_outro_compasso(self):
        self.assertEqual(ritmo("^f4-|f2 f2|"), [(78, F(6)), (77, F(2))])

    def test_armadura(self):
        self.assertEqual(alturas("f c =f f|f4|", cabecalho=CABECALHO.replace("K:C", "K:D")), [78, 73, 77, 77, 78])


class Ligaduras(unittest.TestCase):
    def test_ligadura_depois_de_acorde(self):
        self.assertEqual(ritmo("[CE]4-|[CE]2 G2|"), [(60, F(6)), (64, F(6)), (67, F(2))])

    def test_ligadura_de_uma_so_nota_do_acorde(self):
        self.assertEqual(ritmo("[C-E]4|[CG]2 G2|"), [(60, F(6)), (64, F(4)), (67, F(2)), (67, F(2))])

    def test_ligadura_que_atravessa_tres_compassos(self):
        self.assertEqual(ritmo("G4-|G4-|G2 A2|"), [(67, F(10)), (69, F(2))])

    def test_curva_de_expressao_nao_e_ligadura(self):
        self.assertEqual(len(alturas("(G2 G2)|")), 2)


class Ritmo(unittest.TestCase):
    def test_pontuado(self):
        self.assertEqual(ritmo("A>B A<B|"), [(69, F(3, 2)), (71, F(1, 2)), (69, F(1, 2)), (71, F(3, 2))])

    def test_pontuado_seguido_de_enfeite(self):
        self.assertEqual(ritmo("A>{g}B c2|"), [(69, F(3, 2)), (71, F(1, 2)), (72, F(2))])

    def test_pontuado_duplo(self):
        self.assertEqual(ritmo("A>>B|"), [(69, F(7, 4)), (71, F(1, 4))])

    def test_pontuado_em_acorde(self):
        self.assertEqual(ritmo("[Ac]>B|"), [(69, F(3, 2)), (72, F(3, 2)), (71, F(1, 2))])

    def test_enfeite_nao_ocupa_tempo(self):
        self.assertEqual(ritmo("{/d}c2 {de}c2|"), [(72, F(2)), (72, F(2))])

    def test_quialteras(self):
        self.assertEqual([d for _, d in ritmo("(3ABc A2|")], [F(2, 3)] * 3 + [F(2)])
        self.assertEqual([d for _, d in ritmo("(10:4:10ABcdefgabc'|")], [F(2, 5)] * 10)

    def test_barras_de_fracao(self):
        self.assertEqual([d for _, d in ritmo("A/ A// A/4 A3/2 A|")], [F(1, 2), F(1, 4), F(1, 4), F(3, 2), F(1)])

    def test_acorde_com_duracoes_diferentes_anda_pela_primeira(self):
        self.assertEqual(ritmo("[c/2A] d/2 e|"), [(69, F(1)), (72, F(1, 2)), (74, F(1, 2)), (76, F(1))])


class Campos(unittest.TestCase):
    def test_tom_em_linha_muda_a_armadura_so_daquela_voz(self):
        corpo = "V:1\nf4|[K:D]f4|\nV:2\nF4|F4|"
        self.assertEqual(alturas(corpo, 0), [77, 78])
        self.assertEqual(alturas(corpo, 1), [65, 65])

    def test_vozes_em_linha(self):
        corpo = "[V:1] c d e f|g4|\n[V:2] C2 G,2|C4|\n[V:1] c4|\n[V:2] C4|"
        self.assertEqual(alturas(corpo, 0), [72, 74, 76, 77, 79, 72])
        self.assertEqual(alturas(corpo, 1), [60, 55, 60, 60])

    def test_figura_padrao_declarada_depois_do_tom(self):
        self.assertEqual(ritmo("A2|", cabecalho="X:1\nT:t\nM:4/4\nV:1\nK:C treble\nL:1/4\n"), [(69, F(2))])

    def test_compasso_cheio_no_fim_da_linha_se_fecha_sozinho(self):
        self.assertEqual([n.compasso for n in notas(le_abc(CABECALHO + "c4|^d4\nd4\n"))], [1, 2, 3])
        self.assertEqual(alturas("^d4\nd4|"), [75, 74])
        self.assertEqual(alturas("^d4\n|d4|"), [75, 74])

    def test_simbolo_desconhecido_e_erro(self):
        with self.assertRaises(ValueError):
            alturas("c d ? e|")

    def test_duas_musicas_no_mesmo_arquivo_e_erro(self):
        with self.assertRaises(ValueError):
            le_abc(CABECALHO + "c4|\n\n" + CABECALHO + "d4|\n")

    def test_numeracao_dos_compassos(self):
        com = notas(le_abc(CABECALHO + "G|c4|d4|\n"))
        sem = notas(le_abc(CABECALHO + "|:c4|d4:|\n"))
        self.assertEqual([n.compasso for n in com], [0, 1, 2])
        self.assertEqual([n.compasso for n in sem], [1, 2])


class EnfeiteDoLilyPond(unittest.TestCase):
    def test_apojatura_nao_vira_nota(self):
        ly = "\\score { \\relative c' { \\time 3/4 \\appoggiatura b8 c4 \\grace { d16 e } f4 g } \\layout {} \\midi {} }\n"
        with tempfile.TemporaryDirectory() as d:
            p = pathlib.Path(d) / "enfeite.ly"
            p.write_text(ly, encoding="utf-8")
            self.assertEqual([(n.altura, n.duracao) for n in notas(carrega(p))], [(60, F(1)), (65, F(1)), (67, F(1))])

    def test_enfeite_calado_continua_guiando_a_oitava(self):
        ly = "\\score { \\relative c' { c4 \\grace { g'8 } d'4 c2 } \\layout {} \\midi {} }\n"
        with tempfile.TemporaryDirectory() as d:
            p = pathlib.Path(d) / "enfeite.ly"
            p.write_text(ly, encoding="utf-8")
            self.assertEqual([n.altura for n in notas(carrega(p))], [60, 74, 72])


if __name__ == "__main__":
    unittest.main()
