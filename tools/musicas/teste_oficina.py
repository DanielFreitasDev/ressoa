"""Testes da oficina: as levadas fecham, as contas do arranjo batem e o validador pega o que está errado.

Uso: tools/.venv/bin/python tools/musicas/teste_oficina.py
Os testes do validador estragam de propósito uma música pronta; eles precisam da pasta fontes/.
"""

import json
import pathlib
import sys
import tempfile
import unittest
from fractions import Fraction as F

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import valida  # noqa: E402
from arranjo import Acorde, Som, cifra, pedal, progressao, separa_baixo  # noqa: E402
from levadas import LEVADAS, acordes, baixo, camada, contracanto, dedilhado, percussao, sem_choques  # noqa: E402


class Cifras(unittest.TestCase):
    def test_le_cifra(self):
        self.assertEqual(cifra("F#m7(b5)"), Acorde(6, "HALF_DIMINISHED"))
        self.assertEqual(cifra("Bb/D"), Acorde(10, "MAJOR", 2))
        with self.assertRaises(ValueError):
            cifra("Hx9")

    def test_progressao_divide_o_compasso(self):
        self.assertEqual([t for t, _ in progressao("G | Am D7 | %", F(2))], [0, 2, 3])


class Levadas(unittest.TestCase):
    def test_tudo_cabe_no_trecho_e_no_registro(self):
        for genero, lev in LEVADAS.items():
            fim = 4 * lev.compasso
            harmonia = progressao("Ebmaj7 | Cm7 F7 | Bb/D | Gdim7", lev.compasso)
            with self.subTest(genero):
                partes = [(baixo(genero, harmonia, F(0), fim), 33, 52), (acordes(genero, harmonia, F(0), fim), 55, 74),
                          (dedilhado(genero, harmonia, F(0), fim), 52, 76), (camada(harmonia, F(0), fim), 52, 72)]
                for sons, grave, agudo in partes:
                    self.assertTrue(sons)
                    self.assertTrue(all(0 <= s.inicio and s.fim <= fim and s.duracao > 0 for s in sons))
                    self.assertTrue(all(grave <= s.altura <= agudo for s in sons))
                self.assertTrue(all(s.inicio < fim for s in percussao(genero, F(0), fim)))

    def test_acorde_so_tem_notas_da_cifra(self):
        harmonia = progressao("Am7 | D7 | G | C#dim", F(2))
        for s in acordes("choro", harmonia, F(0), F(8)):
            atual = [a for t, a in harmonia if t <= s.inicio][-1]
            self.assertIn(s.altura % 12, atual.classes)

    def test_acompanhamento_fica_abaixo_da_melodia(self):
        harmonia = progressao("G | D7", F(2))
        melodia = [Som(F(k), F(1), 72) for k in range(4)]
        self.assertTrue(all(s.altura < 72 for s in acordes("samba", harmonia, F(0), F(4), melodia=melodia)))

    def test_contracanto_nao_se_sobrepoe(self):
        linha = contracanto(progressao("G | C | D7 | G", F(2)), F(0), F(8), (55, 67), [])
        self.assertTrue(all(a.fim <= b.inicio for a, b in zip(linha, linha[1:])))

    def test_tira_semitom_contra_a_melodia(self):
        melodia = [Som(F(0), F(1), 71), Som(F(1), F(1), 72)]
        self.assertEqual(sem_choques([Som(F(0), F(2), 59), Som(F(0), F(1), 60)], melodia), [Som(F(0), F(1), 59)])


class Piano(unittest.TestCase):
    def test_pedal_segura_ate_a_troca(self):
        self.assertEqual(pedal([Som(F(0), F(1, 4), 45), Som(F(1, 4), F(1, 4), 52)], [F(0), F(3, 2)]),
                         [Som(F(0), F(3, 2), 45), Som(F(1, 4), F(5, 4), 52)])

    def test_separa_o_baixo_de_cada_compasso(self):
        graves, resto = separa_baixo([Som(F(0), F(1), 45), Som(F(1), F(1), 52), Som(F(2), F(1), 40)], F(2))
        self.assertEqual([s.altura for s in graves], [45, 40])
        self.assertEqual([s.altura for s in resto], [52])


@unittest.skipUnless((valida.FONTES / "musicas").is_dir(), "a pasta fontes/ não está nesta máquina")
class Validador(unittest.TestCase):
    """Cada teste estraga a Ciranda de um jeito e espera a reprovação certa."""
    ID, NUMERO = "ciranda-cirandinha", 64

    def erros(self, estraga) -> str:
        d = json.loads((valida.MUSICAS / f"{self.ID}.json").read_text(encoding="utf-8"))
        estraga(d)
        original = valida.MUSICAS
        with tempfile.TemporaryDirectory() as pasta:
            valida.MUSICAS = pathlib.Path(pasta)
            try:
                (valida.MUSICAS / f"{self.ID}.json").write_text(json.dumps(d), encoding="utf-8")
                return " | ".join(valida.confere(self.ID, self.NUMERO).erros)
            finally:
                valida.MUSICAS = original

    @staticmethod
    def faixa(d: dict, papel: str) -> dict:
        return next(t for t in d["tracks"] if t["role"] == papel)

    def test_a_musica_boa_passa(self):
        self.assertEqual(self.erros(lambda d: None), "")

    def test_nota_trocada(self):
        def estraga(d):
            self.faixa(d, "MELODY")["notes"][4 * 10 + 2] += 1
        self.assertIn("diferentes da fonte", self.erros(estraga))

    def test_nota_a_mais_e_nota_a_menos(self):
        def tira(d):
            del self.faixa(d, "MELODY")["notes"][40:44]
        self.assertIn("não toca nada", self.erros(tira))

        def poe(d):
            notas = self.faixa(d, "MELODY")["notes"]
            notas[41] //= 2
            notas[44:44] = [notas[40] + notas[41], notas[41], notas[42], 80]
        self.assertIn("não estão na fonte", self.erros(poe))

    def test_nota_alongada(self):
        def estraga(d):  # some a respiração: a nota antes da pausa passa do que está escrito
            notas = self.faixa(d, "MELODY")["notes"]
            k = next(i for i in range(0, len(notas) - 4, 4) if notas[i] + notas[i + 1] < notas[i + 4])
            notas[k:k + 2] = [notas[k], notas[k + 1] * 2]
            notas[k + 4:k + 8] = []
        self.assertIn("diferentes da fonte", self.erros(estraga))

    def test_dinamica_chapada(self):
        def estraga(d):
            for t in d["tracks"]:
                t["notes"][3::4] = [90 if t["role"] == "MELODY" else 60] * (len(t["notes"]) // 4)
        self.assertIn("chapada", self.erros(estraga))

    def test_faixa_do_timbre(self):
        self.assertIn("sai da faixa", self.erros(lambda d: self.faixa(d, "MELODY").update(timbre="cello")))

    def test_tom_errado(self):
        self.assertIn("tom declarado", self.erros(lambda d: d["keys"][0]["key"].update(tonic=9)))

    def test_compasso_que_nao_fecha(self):
        self.assertIn("não fecha", self.erros(lambda d: d.update(lengthTicks=d["lengthTicks"] + 240)))

    def test_silencio_no_meio(self):
        def estraga(d):
            for t in d["tracks"]:
                n = t["notes"]
                t["notes"] = [x for i in range(0, len(n), 4) if not 9600 <= n[i] < 14400 for x in n[i:i + 4]]
        self.assertIn("silêncio", self.erros(estraga))

    def test_falta_de_baixo(self):
        self.assertIn("falta a faixa BASS", self.erros(lambda d: d["tracks"].remove(self.faixa(d, "BASS"))))

    def test_falta_de_ritardando(self):
        self.assertIn("ritardando", self.erros(lambda d: d.update(tempos=[{"tick": 0, "bpm": 94}])))

    def test_falta_de_final(self):
        self.assertIn("OUTRO", self.erros(lambda d: d["sections"].pop()))


if __name__ == "__main__":
    unittest.main()
