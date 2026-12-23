"""Tabela dos conjuntos de bateria: que gravações formam cada peça, o volume, o lado e a duração de cada uma."""

from __future__ import annotations

import json
import pathlib
from collections.abc import Callable
from dataclasses import dataclass

from caminhos import IOWA, SONS, VCSL_EXTRA
from instrumentos import BRID, VCSL, VSCO, Credito, _iowa

AVULSOS = IOWA / "avulsos"
FREEPATS = ("FreePats World Percussion", "FreePats (Xavimart, Gonzalo e Roberto)", "CC0 1.0",
            "https://freepats.zenvoid.org/Percussion/world-and-rare-percussion.html")


@dataclass(frozen=True)
class Golpe:
    arquivo: pathlib.Path
    inicio: int = 0
    fim: int = -1


@dataclass(frozen=True)
class Peca:
    """`camadas` vai do golpe mais fraco ao mais forte; cada uma tem as repetições que se alternam."""
    tecla: int
    nivel: float                    # LUFS na janela de 100 ms mais forte, com o ouvido no conjunto inteiro
    camadas: Callable[[], list[list[Golpe]]]
    dura: float = 1.0
    lado: float = 0.0               # -1 = esquerda, 1 = direita
    canais: int = 1
    cala: int = 0
    repete: int = 3                 # quantas repetições guardar, no máximo
    altura: float = 0.0             # semitons mudados na velocidade, quando a fonte não tem a peça
    corte: float = 30.0             # passa-altas, em Hz


@dataclass(frozen=True)
class Conjunto:
    id: str
    pecas: tuple[Peca, ...]
    creditos: tuple[Credito, ...]

    @property
    def niveis(self) -> dict[int, float]:
        return {p.tecla: p.nivel for p in self.pecas}


def ficha(pasta: str, articulacao: str, intensidades: tuple[int, ...] = (1, 2, 3)) -> Callable[[], list[list[Golpe]]]:
    """Golpes da pesquisa de fontes, uma camada por intensidade."""
    def le() -> list[list[Golpe]]:
        amostras = [a for a in json.loads((SONS / pasta / "fonte.json").read_text())["amostras"] if a["articulacao"] == articulacao]
        saida = [[Golpe(SONS / pasta / a["arquivo"], a.get("inicio_quadro", 0), a.get("fim_quadro", -1))
                  for a in amostras if a["intensidade"] == i][:3] for i in intensidades]
        if not all(saida):
            raise ValueError(f"{pasta}: falta uma intensidade de {articulacao}")
        return saida
    return le


def arquivos(pasta: pathlib.Path, *camadas: str) -> Callable[[], list[list[Golpe]]]:
    """Cada camada é uma lista de nomes separados por espaço."""
    return lambda: [[Golpe(pasta / nome) for nome in camada.split()] for camada in camadas]


BATERIA = "bateria-acustica"
CONGA = "atabaque-ou-conga"
# O mesmo conjunto de mão serve à bateria e à percussão brasileira.
MAO = (
    Peca(39, -18, ficha("palmas", "palmas"), 0.35, 0.15),
    Peca(56, -20, ficha("cowbell", "batida"), 0.8, 0.25),
    Peca(62, -18, ficha(CONGA, "conga aguda abafada"), 0.5, -0.3),
    Peca(63, -17, ficha(CONGA, "conga aguda aberta", (1,)), 0.8, -0.3),
    Peca(64, -17, ficha(CONGA, "conga grave aberta"), 1.0, -0.15),
    Peca(70, -24, ficha("shaker-ou-ganza", "chacoalhada rápida", (1, 2)), 0.4, 0.35),
    Peca(75, -21, ficha("clave", "batida"), 0.4, -0.35),
    Peca(76, -20, arquivos(AVULSOS, "6.5wb.pp.aif", "6.5wb.mf.aif", "6.5wb.ff.aif"), 0.5, 0.3),
    Peca(80, -25, ficha("triangulo", "abafado", (1, 2)), 0.6, 0.4, cala=2, corte=300),
    Peca(81, -24, ficha("triangulo", "aberto"), 3.0, 0.4, cala=2, corte=300),
)

CONJUNTOS: dict[str, Conjunto] = {c.id: c for c in (
    Conjunto("kit-acoustic", (
        Peca(36, -14, ficha(BATERIA, "bumbo"), 0.6, canais=2),
        Peca(35, -16, ficha(BATERIA, "bumbo", (1, 2)), 0.6, canais=2),
        Peca(38, -15, ficha(BATERIA, "caixa"), 0.6, canais=2),
        Peca(40, -15, ficha(BATERIA, "aro (rimshot)"), 0.6, canais=2, repete=2),
        Peca(37, -20, ficha(BATERIA, "aro (cross stick)"), 0.3, canais=2, repete=2),
        Peca(41, -15, ficha(BATERIA, "surdo (tom grave)"), 1.3, canais=2, repete=2),
        Peca(45, -15, ficha(BATERIA, "tom agudo"), 0.9, canais=2, altura=-3.0, repete=2),
        Peca(50, -15, ficha(BATERIA, "tom agudo"), 1.1, canais=2, repete=2),
        Peca(42, -23, ficha(BATERIA, "chimbal fechado"), 0.3, canais=2, cala=1, corte=120),
        Peca(44, -25, ficha(BATERIA, "chimbal no pedal"), 0.35, canais=2, cala=1, repete=2, corte=120),
        Peca(46, -21, ficha(BATERIA, "chimbal aberto"), 1.0, canais=2, cala=1, repete=2, corte=120),
        Peca(49, -18, ficha(BATERIA, "prato de ataque", (1, 3)), 2.0, canais=2, repete=2, corte=80),
        Peca(51, -22, ficha(BATERIA, "prato de condução"), 1.2, canais=2, repete=2, corte=120),
        Peca(54, -22, arquivos(AVULSOS, "tambourine2.normal.pp.aif", "tambourine2.normal.mf.aif", "tambourine2.normal.ff.aif"), 0.5, -0.4,
             corte=200),
        *MAO,
    ), (Credito("Bateria acústica", "Virtuosity Drums", "Versilian Studios e Karoryfer Samples", "CC0 1.0",
                "https://github.com/sfzinstruments/virtuosity_drums"),
        Credito("Cowbell, atabaques (congas), clave e triângulo", *VSCO), Credito("Palmas e chocalho", *FREEPATS),
        *_iowa("Pandeirola e bloco de madeira"))),
    Conjunto("kit-brazil", (
        Peca(36, -14, ficha("zabumba", "maçaneta (grave)"), 1.0, canais=2),
        Peca(35, -16, ficha("zabumba", "maçaneta (grave)", (1, 2)), 1.0, canais=2),
        Peca(41, -17, ficha("zabumba", "vareta (bacalhau)"), 0.8, canais=2),
        Peca(38, -16, ficha("caixa", "centro"), 0.6, canais=2),
        Peca(40, -16, ficha("caixa", "aro (rimshot)", (1, 2)), 0.5, canais=2),
        Peca(37, -21, ficha("caixa", "clique de aro", (1,)), 0.4, 0.1),
        Peca(45, -17, ficha("bongo", "bongô 2"), 0.6, -0.2),
        Peca(50, -17, ficha("bongo", "bongô 1"), 0.5, -0.2),
        Peca(54, -19, ficha("pandeiro", "agudo (tapa/platinela)"), 0.35, -0.35, corte=60),
        Peca(67, -20, ficha("agogo", "agogoBell2", (1, 2)), 0.9, 0.3, corte=200),
        Peca(68, -20, ficha("agogo", "agogoBell3"), 0.9, 0.3, corte=200),
        Peca(73, -21, ficha("reco-reco", "raspada longa"), 0.6, 0.35, corte=150),
        Peca(78, -18, ficha("cuica", "grave"), 0.8, -0.25),
        Peca(79, -18, ficha("cuica", "agudo"), 0.6, -0.25),
        Peca(86, -16, ficha("surdo", "abafado"), 0.5),
        Peca(87, -14, ficha("surdo", "aberto"), 1.1),
        Peca(88, -18, ficha("tamborim", "baqueta"), 0.35, 0.25, corte=100),
        *MAO,
    ), (*BRID("Surdo, pandeiro, tamborim, cuíca e reco-reco"),
        Credito("Zabumba, caixa, atabaques (congas), agogô, cowbell, clave e triângulo", *VSCO),
        Credito("Palmas, chocalho e bongô", *FREEPATS),
        *_iowa("Bloco de madeira"))),
    Conjunto("kit-orchestra", (
        Peca(36, -14, arquivos(VCSL_EXTRA, "BDrumNew_hit_v3_rr1_Sum.wav BDrumNew_hit_v3_rr2_Sum.wav",
                               "BDrumNew_hit_v5_rr1_Sum.wav BDrumNew_hit_v5_rr2_Sum.wav",
                               "BDrumNew_hit_v7_rr1_Sum.wav BDrumNew_hit_v7_rr2_Sum.wav"),
             2.5, corte=22),
        Peca(35, -17, arquivos(VCSL_EXTRA, "BDrumNew_hit_v2_rr1_Sum.wav BDrumNew_hit_v2_rr2_Sum.wav",
                               "BDrumNew_hit_v3_rr1_Sum.wav BDrumNew_hit_v3_rr2_Sum.wav"), 1.8, corte=22),
        Peca(38, -16, arquivos(VCSL_EXTRA, "Snare2_HitSN_v3_rr1_Mid.wav Snare2_HitSN_v3_rr2_Mid.wav",
                               "Snare2_HitSN_v6_rr1_Mid.wav Snare2_HitSN_v6_rr2_Mid.wav",
                               "Snare2_HitSN_v9_rr1_Mid.wav Snare2_HitSN_v9_rr2_Mid.wav"),
             0.9, canais=2),
        Peca(40, -16, ficha("caixa", "centro"), 0.6, canais=2),
        Peca(37, -21, arquivos(VCSL_EXTRA, "Snare2_stick_v1_rr1_Mid.wav Snare2_stick_v1_rr2_Mid.wav"), 0.5, 0.1),
        Peca(41, -16, arquivos(VCSL_EXTRA, "TomL_HitM_v2_rr1_Mid.wav TomL_HitM_v2_rr2_Mid.wav",
                               "TomL_HitM_v3_rr1_Mid.wav TomL_HitM_v3_rr2_Mid.wav",
                               "TomL_HitM_v4_rr1_Mid.wav TomL_HitM_v4_rr2_Mid.wav"), 1.8, canais=2),
        Peca(50, -16, arquivos(VCSL_EXTRA, "TomH_HitM_v2_rr1_Mid.wav TomH_HitM_v2_rr2_Mid.wav",
                               "TomH_HitM_v3_rr1_Mid.wav TomH_HitM_v3_rr2_Mid.wav",
                               "TomH_HitM_v4_rr1_Mid.wav TomH_HitM_v4_rr2_Mid.wav"), 1.6, canais=2),
        Peca(49, -16, arquivos(AVULSOS, "18orchcrash.germanic.pp.aif 18orchcrash.viennese.pp.aif",
                               "18orchcrash.germanic.mf.aif 18orchcrash.viennese.mf.aif",
                               "18orchcrash.germanic.ff.aif 18orchcrash.viennese.ff.aif"), 4.0, canais=2, corte=80),
        Peca(51, -21, arquivos(AVULSOS, "21ride.stick.normal.pp.aif", "21ride.stick.normal.mf.aif", "21ride.stick.normal.ff.aif"), 3.0,
             canais=2, corte=120),
        Peca(54, -20, arquivos(AVULSOS, "tambourine1.normal.pp.aif tambourine3.normal.pp.aif",
                               "tambourine1.normal.mf.aif tambourine3.normal.mf.aif",
                               "tambourine1.normal.ff.aif tambourine3.normal.ff.aif"), 0.7, -0.3, corte=200),
        Peca(73, -21, arquivos(AVULSOS, "guiro.away.pp.aif", "guiro.away.mf.aif guiro.toward.mf.aif",
                               "guiro.away.ff.aif guiro.toward.ff.aif"),
             0.9, 0.35, corte=150),
        Peca(75, -21, arquivos(AVULSOS, "clave4.pp.aif clave6.pp.aif", "clave4.mf.aif clave6.mf.aif", "clave4.ff.aif clave6.ff.aif"), 0.4,
             -0.35, corte=300),
        Peca(76, -20, arquivos(AVULSOS, "8.5wb.pp.aif", "8.5wb.mf.aif", "8.5wb.ff.aif"), 0.5, 0.3, corte=150),
        Peca(80, -25, arquivos(VCSL_EXTRA, "Triangle1_HitFM_v1_rr1_Mid.wav Triangle1_HitFM_v1_rr2_Mid.wav",
                               "Triangle1_hitFM_v2_rr1_Mid.wav Triangle1_hitFM_v2_rr2_Mid.wav"), 0.8, 0.4, cala=2, corte=300),
        Peca(81, -23, arquivos(AVULSOS, "6triangle.pp.aif", "6triangle.mf.aif", "6triangle.ff.aif"), 4.0, 0.4, cala=2, corte=300),
    ), (Credito("Bumbo sinfônico, caixa, tons e triângulo abafado", *VCSL), Credito("Caixa 2", *VSCO),
        *_iowa("Pratos, pandeirola, güiro, clave, bloco de madeira e triângulo"))),
)}
