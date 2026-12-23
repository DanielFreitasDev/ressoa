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
from arranjo import Acorde, Arranjo, Som, cifra, nome_da_fonte, pedal, progressao, separa_baixo, uma_voz  # noqa: E402
from levadas import LEVADAS, acordes, baixo, camada, contracanto, dedilhado, percussao, segue_acorde, sem_choques  # noqa: E402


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


class Fichas(unittest.TestCase):
    def test_o_nome_da_fonte_serve_as_duas_linguas(self):
        for site, nome in (("Wikipédia (en)", "Wikipedia"), ("Wikipédia em inglês", "Wikipedia"), ("craigsapp (GitHub)", "GitHub craigsapp"),
                           ("Internet Archive (imagem, piano)", "Internet Archive"), ("GitHub, coleção de John Chambers", "John Chambers ABC")):
            self.assertEqual(nome_da_fonte(site), nome)

    def test_autor_e_pais_so_se_repetem_quando_mudam_de_lingua(self):
        class Fonte:
            ficha = {"a": {"site": "A", "url": "a"}, "b": {"site": "B", "url": "b"}}
        dados = (0, "teste", "", "", "mundo", (0, False), (4, 4), 60, "", "", Fonte())
        conhecido = Arranjo(*dados, compositor="Scott Joplin", ano="1899").ficha()
        self.assertEqual((conhecido["composer"], conhecido["year"], "country" in conhecido), ("Scott Joplin", "1899", False))
        popular = Arranjo(*dados, pais=("Brasil", "Brazil")).ficha()
        self.assertEqual((popular["composer"], popular["year"], popular["country"]),
                         ({"pt": "Tradicional", "en": "Traditional"}, "", {"pt": "Brasil", "en": "Brazil"}))

    def test_toda_curiosidade_tem_fonte(self):
        pasta = pathlib.Path(__file__).resolve().parent
        fontes = json.loads((pasta / "curiosidades.json").read_text(encoding="utf-8"))
        catalogo = json.loads((valida.MUSICAS / "catalogo.json").read_text(encoding="utf-8"))
        self.assertEqual({m["id"] for m in catalogo}, set(fontes))
        for id, lista in fontes.items():
            self.assertTrue(lista and all(f["nome"] and f["endereco"].startswith("https://") for f in lista), id)


class AcordeFinal(unittest.TestCase):
    def arranjo(self, dura: F) -> Arranjo:
        a = Arranjo(0, "teste", "", "", "mundo", (0, False), (4, 4), 60, "", "", None)
        a.fim = F(4) + max(F(4), dura)
        for papel, altura in (("MELODY", 72), ("BASS", 36)):
            a.faixa(papel, "piano", papel).poe([Som(F(0), F(4), altura), Som(F(4), dura, altura)])
        a.faixa("ARPEGGIO", "harp", "harpa").poe([Som(F(4) + k, F(1), 60 + k) for k in range(int(dura))] or [Som(F(3), F(1), 60)])
        return a

    def test_prende_o_acorde_curto_ate_o_tempo_pedido(self):
        a = self.arranjo(F(1, 2))
        a.acorde_final(2.5)
        self.assertEqual([f.sons[-1].fim for f in a.faixas[:2]], [F(13, 2)] * 2)
        self.assertEqual((a.faixas[2].sons[-1].fim, a.fim), (F(4), F(8)))

    def test_corta_o_acorde_que_se_arrasta(self):
        a = self.arranjo(F(8))
        a.acorde_final(4)
        self.assertEqual({f.sons[-1].fim for f in a.faixas}, {F(8)})
        self.assertEqual((len(a.faixas[2].sons), a.fim), (4, F(8)))


class Enfeites(unittest.TestCase):
    def setUp(self):
        self.a = Arranjo(0, "teste", "", "", "mundo", (0, False), (4, 4), 100, "", "", None)
        self.f = self.a.faixa("MELODY", "piano", "Melodia")
        self.f.poe([Som(F(0), F(1), 60), Som(F(1), F(1), 64)])

    def sons(self):
        return [(s.inicio, s.duracao, s.altura) for s in sorted(self.f.sons, key=lambda s: s.inicio)]

    def test_apojatura_vem_antes_e_a_nota_fica_no_lugar(self):
        self.a.apojatura(F(1), [65, 67])
        self.assertEqual(self.sons()[1:], [(F(3, 4), F(1, 8), 65), (F(7, 8), F(1, 8), 67), (F(1), F(1), 64)])
        self.assertEqual(self.a.enfeites, [{"em": 360, "de": 480}, {"em": 420, "de": 480}])

    def test_trinado_comeca_e_termina_na_nota_escrita(self):
        self.a.trinado(F(1), 2, F(1, 4))
        self.assertEqual(self.sons()[1:], [(F(1), F(1, 4), 64), (F(5, 4), F(1, 4), 66), (F(3, 2), F(1, 2), 64)])

    def test_mordente_da_uma_volta(self):
        self.a.mordente(F(0), -1)
        self.assertEqual([x[2] for x in self.sons()], [60, 59, 60, 64])

    def test_nota_curta_nao_aceita_trinado(self):
        with self.assertRaises(ValueError):
            self.a.trinado(F(0), 2, F(1, 2))


@unittest.skipUnless((valida.FONTES / "musicas").is_dir(), "a pasta fontes/ não está nesta máquina")
class Validador(unittest.TestCase):
    """Cada teste estraga a Ciranda de um jeito e espera a reprovação certa."""
    ID, NUMERO = "ciranda-cirandinha", 64

    def erros(self, estraga) -> str:
        d = json.loads((valida.MUSICAS / f"{self.ID}.json").read_text(encoding="utf-8"))
        prova = json.loads((valida.CONFERENCIAS / f"{self.ID}.json").read_text(encoding="utf-8"))
        self.enfeites = []
        estraga(d)
        originais = valida.MUSICAS, valida.CONFERENCIAS
        with tempfile.TemporaryDirectory() as musicas, tempfile.TemporaryDirectory() as provas:
            valida.MUSICAS, valida.CONFERENCIAS = pathlib.Path(musicas), pathlib.Path(provas)
            try:
                (valida.MUSICAS / f"{self.ID}.json").write_text(json.dumps(d), encoding="utf-8")
                (valida.CONFERENCIAS / f"{self.ID}.json").write_text(json.dumps(prova | {"enfeites": self.enfeites}), encoding="utf-8")
                return " | ".join(valida.confere(self.ID, self.NUMERO).erros)
            finally:
                valida.MUSICAS, valida.CONFERENCIAS = originais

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

    def test_enfeite_declarado_passa_e_nota_errada_nao_se_esconde_nele(self):
        def mordente(altura, dura):
            def estraga(d):
                notas = self.faixa(d, "MELODY")["notes"]
                t, longa, escrita, forca = notas[40:44]
                notas[40:44] = [t, 30, escrita, forca, t + 30, dura, altura(escrita), forca, t + 30 + dura, longa - 30 - dura, escrita, forca]
                self.enfeites = [{"em": t + 30, "de": t}, {"em": t + 30 + dura, "de": t}]
            return estraga
        self.assertEqual(self.erros(mordente(lambda x: x + 2, 30)), "")
        self.assertIn("enfeite", self.erros(mordente(lambda x: x + 14, 30)))
        self.assertIn("enfeite", self.erros(mordente(lambda x: x + 2, 150)))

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


class Vozes(unittest.TestCase):
    def test_uma_voz_corta_a_nota_onde_a_proxima_entra(self):
        sons = uma_voz([Som(F(2), F(1), 62), Som(F(0), F(5), 60)])
        self.assertEqual([(s.inicio, s.duracao) for s in sons], [(0, 2), (2, 1)])

    def test_o_baixo_vai_para_a_fundamental_quando_o_acorde_troca(self):
        harmonia = [(F(0), cifra("Em7")), (F(1), cifra("A7"))]
        sons = segue_acorde([Som(F(0), F(2), 35)], harmonia)
        self.assertEqual([(s.inicio, s.duracao, s.altura) for s in sons], [(0, 1, 35), (1, 1, 33)])

    def test_a_nota_que_cabe_no_acorde_so_muda_na_cadencia_firme(self):
        harmonia = [(F(0), cifra("Bm7b5")), (F(1), cifra("E7"))]
        self.assertEqual(len(segue_acorde([Som(F(0), F(2), 35)], harmonia)), 1)
        self.assertEqual([s.altura for s in segue_acorde([Som(F(0), F(2), 35)], harmonia, firmes=(F(1),))], [35, 40])


if __name__ == "__main__":
    unittest.main()
