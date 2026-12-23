"""Tabela de configuração: de onde vem cada timbre e como ele é tratado.

Os ids e as faixas são os de `Timbres.kt`; `valida.py` confere um contra o outro.
"""

from __future__ import annotations

import json
import pathlib
from collections.abc import Callable
from dataclasses import dataclass, field

import naipe
import recortes
from caminhos import CELESTA, IOWA, SONS, VCSL_EXTRA


@dataclass(frozen=True)
class Tomada:
    """Uma nota gravada: arquivo e trecho, em quadros da taxa original."""
    arquivo: pathlib.Path
    nota: int
    camada: int
    inicio: int = 0
    fim: int = -1


@dataclass(frozen=True)
class Credito:
    instrumento: str
    biblioteca: str
    autor: str
    licenca: str
    url: str


@dataclass(frozen=True)
class Instrumento:
    id: str
    faixa: tuple[int, int]
    tipo: str                                  # "sustain" ou "decay"
    fonte: Callable[[], list[Tomada]]
    creditos: tuple[Credito, ...]
    alcance: int = 2                           # semitons que uma gravação cobre para cada lado
    alcance_ponta: int = 5
    canais: int = 1                            # 1 = um só microfone; 2 = estéreo da gravação
    lado: int = 0                              # microfone usado quando `canais` é 1
    altura: tuple[str, float] | None = ("harmonico", 1.0)   # como medir a afinação; None = sem altura
    corte: float = 0.6                         # passa-altas, em fração da frequência da nota
    janela: float = 0.4                        # janela da medida de volume, em segundos
    solta: float = 0.25
    # sustain
    loop: tuple[float, float] = (1.0, 1.8)     # menor e maior duração da volta
    cruza: float = 0.35
    ataque: float = 0.35                       # quanto esperar depois do ataque para começar a usar a sustentação
    # decay: duração em segundos na nota mais grave e na mais aguda
    dura: tuple[float, float] = (4.0, 1.5)
    vizinhas: int = 0                          # notas vizinhas que podem substituir uma gravação ruim
    sem: tuple[tuple[int, int], ...] = ()      # (nota, camada) descartadas, com o motivo no comentário da linha
    feito: str = ""                            # o que foi mudado além do comum a todos, para os créditos
    excecao: str = ""                          # por que as regras gerais de esticamento não valem aqui


VSCO = ("VSCO 2 Community Edition", "Versilian Studios (Sam Gossner, Simon Dalzell) e colaboradores", "CC0 1.0",
        "https://github.com/sgossner/VSCO-2-CE")
def BRID(instrumento: str) -> tuple[Credito, ...]:
    return (Credito(instrumento, "Brazilian Rhythmic Instruments Dataset (BRID)",
                    "Lucas S. Maia, Pedro D. de Tomaz Júnior, Magdalena Fuentes, Martín Rocamora, Luiz W. P. Biscainho, "
                    "Maurício V. M. da Costa, Sara Cohen", "CC BY 4.0", "https://zenodo.org/records/14051323"),)


VCSL = ("Versilian Community Sample Library (VCSL)", "Versilian Studios e colaboradores", "CC0 1.0", "https://github.com/sgossner/VCSL")
PERMISSAO_IOWA = "Livre para qualquer projeto, sem restrições (permissão da Universidade de Iowa)"
SITE_IOWA = "https://theremin.music.uiowa.edu/MIS.html"


def _iowa(instrumento: str, nome: str = "") -> tuple[Credito, ...]:
    return (Credito(instrumento, "University of Iowa Musical Instrument Samples",
                    "Lawrence Fritts, University of Iowa Electronic Music Studios",
                    PERMISSAO_IOWA, nome or SITE_IOWA),)


# ---------- de onde vêm as tomadas ----------

def pesquisa(pasta: str, camadas: dict[int, int], articulacao: str = "", repeticao: int = 1,
             notas: tuple[int, int] = (0, 127)) -> Callable[[], list[Tomada]]:
    """Gravações de `fontes/sons`, com `camadas` ligando a intensidade da fonte à camada do instrumento."""
    def le() -> list[Tomada]:
        ficha = json.loads((SONS / pasta / "fonte.json").read_text())
        saida = []
        for a in ficha["amostras"]:
            if a["intensidade"] not in camadas or a["nota_midi"] is None or a["repeticao"] != repeticao:
                continue
            if not notas[0] <= a["nota_midi"] <= notas[1]:
                continue
            if articulacao and articulacao not in a["articulacao"]:
                continue
            taxa = a.get("taxa_hz", ficha["taxa_hz"])
            inicio = a.get("inicio_quadro", int(a.get("inicio_s", 0) * taxa))
            fim = a.get("fim_quadro", int(a["fim_s"] * taxa) if "fim_s" in a else -1)
            # nota com uma só intensidade serve a todas as camadas
            unica = a["intensidades_total"] == 1 and len(camadas) > 1
            for camada in (sorted(set(camadas.values())) if unica else [camadas[a["intensidade"]]]):
                saida.append(Tomada(SONS / pasta / a["arquivo"], a["nota_midi"], camada, inicio, fim))
        return saida
    return le


def iowa(pasta: str, prefixo: str, camadas: dict[str, int], cordas: dict[str, tuple[int, int]] | None = None,
         harmonico: bool = True, notas: tuple[int, int] = (0, 127)) -> Callable[[], list[Tomada]]:
    """Gravações de Iowa. `cordas` diz em que corda cada região é tocada, como faria um músico na 1ª posição.

    A mesma nota em outra corda entra depois, para o caso de a preferida não servir.
    """
    def le() -> list[Tomada]:
        preferidas, outras = [], []
        for arquivo in sorted((IOWA / pasta).glob(prefixo + "*.aif*")):
            partes = arquivo.name.split(".")
            camada = next((camadas[p] for p in partes if p in camadas), None)
            if camada is None or arquivo.suffix == ".part":
                continue
            corda = next((p for p in partes if p.startswith("sul")), "")
            for nota, r in recortes.notas(arquivo, harmonico).items():
                if not notas[0] <= nota <= notas[1]:
                    continue
                certa = not cordas or cordas.get(corda, (1, 0))[0] <= nota <= cordas.get(corda, (1, 0))[1]
                (preferidas if certa else outras).append(Tomada(arquivo, nota, camada, r.inicio, r.fim))
        return preferidas + outras
    return le


def celesta() -> list[Tomada]:
    arquivo = CELESTA / "Celeste Samples Source - H4n Pro.wav"
    return [Tomada(arquivo, n, 1, r.inicio, r.fim) for n, r in recortes.notas(arquivo, False, (60, 108)).items()]


def agogo() -> list[Tomada]:
    pasta = SONS / "agogo"
    return ([Tomada(pasta / f"agogoBell3_{a}.wav", 77, k) for k, a in ((1, "f_2"), (2, "ff_1"), (3, "ff_2"))]
            + [Tomada(VCSL_EXTRA / f"Agogo_Low_v{a}_rr1_Mid.wav", 84, k) for k, a in ((1, 1), (2, 2), (3, 2))])


def vcsl(padrao: str, notas: dict[str, int], camadas: dict[str, int]) -> Callable[[], list[Tomada]]:
    """Arquivos avulsos da VCSL: `padrao` com {nota} e {camada}."""
    def le() -> list[Tomada]:
        return [Tomada(VCSL_EXTRA / padrao.format(nota=n, camada=c), midi, camada)
                for n, midi in notas.items() for c, camada in camadas.items()]
    return le


def naipe_de_cordas() -> list[Tomada]:
    return [Tomada(naipe.grava(n, camada, dinamica), n, camada)
            for n in (39, 46, 53, 60, 67, 74, 81, 88, 93) for camada, dinamica in ((1, "mf"), (2, "ff"))]


def trechos(pasta: str, escolhas: dict[str, int], camadas: tuple[int, ...] = (1, 2, 3), repeticoes: int = 1) -> Callable[[], list[Tomada]]:
    """Golpes sem nota escrita na ficha: `escolhas` liga cada articulação à tecla em que ela fica."""
    def le() -> list[Tomada]:
        ficha = json.loads((SONS / pasta / "fonte.json").read_text())
        return [Tomada(SONS / pasta / a["arquivo"], escolhas[a["articulacao"]], a["intensidade"], a.get("inicio_quadro", 0),
                       a.get("fim_quadro", -1))
                for a in ficha["amostras"] if a["articulacao"] in escolhas and a["repeticao"] <= repeticoes and a["intensidade"] in camadas]
    return le


def junta(*fontes: Callable[[], list[Tomada]]) -> Callable[[], list[Tomada]]:
    return lambda: [t for f in fontes for t in f()]


SONS_24 = "gravação original em 24 bits"
TRES = {"pp": 1, "mf": 2, "ff": 3}
VIOLINO = {"sulG": (55, 61), "sulD": (62, 68), "sulA": (69, 75), "sulE": (76, 103)}
VIOLA = {"sulC": (48, 54), "sulG": (55, 61), "sulD": (62, 68), "sulA": (69, 93)}
CELLO = {"sulC": (36, 42), "sulG": (43, 49), "sulD": (50, 56), "sulA": (57, 84)}
BAIXO = {"sulC": (24, 27), "sulE": (28, 32), "sulA": (33, 37), "sulD": (38, 42), "sulG": (43, 67)}

LISTA: list[Instrumento] = [
    Instrumento("piano", (21, 108), "decay", pesquisa("piano", {1: 1, 2: 2, 3: 3}),
                (Credito("Piano de cauda Yamaha C5", "Salamander Grand Piano V3", "Alexander Holm", "CC BY 3.0",
                         "https://github.com/sfzinstruments/SalamanderGrandPiano"),),
                altura=("corda", 1.0), alcance=1, canais=2, dura=(11.0, 1.6), solta=0.2),
    Instrumento("harpsichord", (29, 89), "decay", pesquisa("cravo", {1: 1}), (Credito("Cravo francês", *VCSL),),
                alcance=2, canais=2, dura=(6.0, 2.0), solta=0.1),
    Instrumento("celesta", (60, 108), "decay", celesta,
                (Credito("Celesta Mustel", "A Sampled Celesta", "Neil Bickford", "CC0 1.0",
                         "https://gitlab.com/echoparallax/a-sampled-celesta"),),
                alcance=1, canais=2, altura=("parcial", 1.0), dura=(4.0, 1.2), solta=0.4),
    Instrumento("glockenspiel", (72, 108), "decay", iowa("avulsos", "bells.plastic", {"mf": 1, "ff": 2}, harmonico=False),
                _iowa("Glockenspiel"), altura=("parcial", 1.0), dura=(4.5, 2.0), solta=0.6, vizinhas=1),
    Instrumento("vibraphone", (53, 89), "decay", iowa("avulsos", "Vibraphone.sustain", {"mf": 1, "ff": 2}, harmonico=False),
                _iowa("Vibrafone"), altura=("parcial", 1.0), dura=(5.5, 4.0), solta=0.5, vizinhas=1),
    Instrumento("marimba", (36, 96), "decay", iowa("avulsos", "Marimba.yarn", TRES, harmonico=False),
                _iowa("Marimba"), altura=("parcial", 1.0), dura=(3.0, 0.8), solta=0.3, vizinhas=1,
                sem=((38, 1), (38, 2))),            # a barra bate em duas alturas
    Instrumento("xylophone", (65, 108), "decay", iowa("avulsos", "xylophone.hardrubber", TRES, harmonico=False),
                _iowa("Xilofone"), altura=("parcial", 1.0), dura=(1.6, 0.6), janela=0.1, solta=0.3, vizinhas=1),
    Instrumento("tubular-bells", (60, 79), "decay", pesquisa("sinos-tubulares", {1: 1, 2: 2}), (Credito("Sinos tubulares", *VCSL),),
                altura=("parcial", 2.0), corte=0.35, alcance=1, dura=(6.5, 5.5), solta=1.5),
    Instrumento("kalimba", (57, 88), "decay", pesquisa("kalimba", {1: 1}), (Credito("Kalimba da Tanzânia", *VCSL),),
                altura=("parcial", 1.0), dura=(3.0, 1.5), solta=0.4),
    Instrumento("guitar", (40, 83), "decay", pesquisa("violao", {1: 1, 2: 2, 3: 3}),
                _iowa("Violão Raimundo 118, tocado por Brian Penkrot"), dura=(5.0, 2.0), solta=0.2, vizinhas=1),
    Instrumento("harp", (24, 103), "decay", pesquisa("harpa", {1: 1, 2: 2}), (Credito("Harpa de concerto", *VCSL),),
                dura=(5.0, 1.2), solta=0.6),
    Instrumento("ukulele", (57, 90), "decay", pesquisa("cavaquinho-ou-ukulele", {1: 1}),
                (Credito("Ukulele", "FreePats Ukulele", "Mateusz Dąbrowski / FreePats", "CC0 1.0",
                         "https://github.com/freepats/ukulele1"),),
                alcance=1, alcance_ponta=6, dura=(2.6, 1.0), solta=0.15,
                excecao="a gravação mais aguda é a nota 84 e a faixa do timbre vai até 90"),
    Instrumento("pizzicato", (36, 91), "decay",
                junta(iowa("cordas", "Cello.pizz", TRES, {"sulC": (36, 42), "sulG": (43, 49), "sulD": (50, 55), "sulA": (1, 0)},
                           notas=(36, 55)),
                      iowa("cordas", "Viola.pizz", TRES, {"sulC": (1, 0), "sulG": (56, 61), "sulD": (1, 0), "sulA": (1, 0)},
                           notas=(56, 61)),
                      iowa("cordas", "Violin.pizz", TRES, {"sulG": (1, 0), "sulD": (62, 68), "sulA": (69, 75), "sulE": (76, 96)},
                           notas=(62, 96))),
                _iowa("Pizzicato de violoncelo, viola e violino"), altura=("pizzicato", 1.0), dura=(1.8, 0.6), janela=0.1, solta=0.2,
                vizinhas=1,
                sem=((52, 1), (53, 1), (54, 1))),   # fundamental e harmônicos discordam em até 35 cents
    Instrumento("violin", (55, 100), "sustain", iowa("cordas", "Violin.arco", TRES, VIOLINO), _iowa("Violino"), vizinhas=1),
    Instrumento("viola", (48, 88), "sustain", iowa("cordas", "Viola.arco", TRES, VIOLA), _iowa("Viola"), vizinhas=1),
    Instrumento("cello", (36, 79), "sustain", iowa("cordas", "Cello.arco", TRES, CELLO), _iowa("Violoncelo"), vizinhas=1),
    Instrumento("double-bass", (28, 62), "sustain", iowa("cordas", "Bass.arco", TRES, BAIXO), _iowa("Contrabaixo"), vizinhas=1),
    Instrumento("flute", (60, 96), "sustain", pesquisa("flauta", {1: 1, 2: 2}), (Credito("Flauta", *VSCO),), solta=0.15),
    Instrumento("clarinet", (50, 91), "sustain", pesquisa("clarinete", {1: 1, 2: 2, 3: 3}), (Credito("Clarinete", *VSCO),), solta=0.15),
    Instrumento("oboe", (58, 88), "sustain", pesquisa("oboe", {1: 1, 2: 2}), (Credito("Oboé", *VSCO),), ataque=1.0, solta=0.15),
    Instrumento("bassoon", (34, 74), "sustain", pesquisa("fagote", {1: 1, 2: 2}), (Credito("Fagote", *VSCO),), alcance=3, solta=0.15),
    Instrumento("saxophone", (49, 81), "sustain", pesquisa("saxofone", {1: 1, 2: 2}), (Credito("Saxofone tenor", *VCSL),), solta=0.15),
    Instrumento("trumpet", (54, 86), "sustain", pesquisa("trompete", {1: 1, 2: 2}), (Credito("Trompete", *VSCO),), solta=0.15),
    # Iowa não tem as notas graves nas três intensidades; a VSCO não tem as do meio para cima.
    Instrumento("horn", (36, 77), "sustain",
                junta(pesquisa("trompa", {1: 1, 2: 2, 3: 3}, notas=(36, 59)), iowa("avulsos", "Horn", TRES, notas=(61, 77))),
                (Credito("Trompa, notas graves", *VSCO), *_iowa("Trompa, notas médias e agudas")), solta=0.2, vizinhas=1),
    Instrumento("trombone", (40, 72), "sustain", pesquisa("trombone", {1: 1, 2: 2, 3: 3}), (Credito("Trombone", *VSCO),), solta=0.15),
    Instrumento("tuba", (28, 58), "sustain", pesquisa("tuba", {1: 1, 2: 2, 3: 3}), (Credito("Tuba", *VSCO),), solta=0.15,
                sem=((29, 1), (29, 2), (29, 3)),    # a altura oscila 40 cents dentro da nota
                excecao="a gravação firme mais grave é a nota 34, e a faixa começa na 28"),
    # O registro cheio e o de 8 pés fazem as duas intensidades: tecla de órgão não tem força.
    Instrumento("pipe-organ", (36, 96), "sustain",
                junta(pesquisa("orgao-de-tubos", {1: 1, 2: 2}),
                      # um tubo de 4 pés soa uma oitava acima da tecla: cobre o que falta acima da nota 88
                      vcsl("RenOrgan_4foot_Room_{nota}_rr1.wav", {"G#4": 92, "C5": 96}, {"1": 1, "2": 2})),
                (Credito("Órgão renascentista", *VCSL),), ataque=0.5, solta=0.35),
    Instrumento("accordion", (41, 89), "sustain", pesquisa("sanfona-ou-acordeao", {1: 1}),
                (Credito("Acordeão de botão Hohner", "FreePats Button Accordion", "Jeff Stauffer", "CC0 1.0",
                         "https://freepats.zenvoid.org/Organ/accordion.html"),), altura=("dupla", 1.0), solta=0.12, ataque=0.1, cruza=0.2,
                         vizinhas=1,
                excecao="o instrumento gravado vai da nota 47 à 79 e a faixa do timbre é maior"),
    Instrumento("string-ensemble", (36, 96), "sustain", naipe_de_cordas,
                _iowa("Naipe montado com solos de violino, viola, violoncelo e contrabaixo"), alcance=3, canais=2, loop=(1.1, 1.6),
                feito="soma de quatro solos por nota, com pequenas diferenças de altura, tempo e posição",
                altura=("dupla", 1.0),
                corte=0.6, ataque=0.4, solta=0.35),
    Instrumento("timpani", (38, 60), "decay",
                junta(pesquisa("timpano", {1: 1, 2: 2, 3: 3}),
                      vcsl("Timpani5_Hit_v{camada}_rr1_Sum.wav", {"": 55}, {"2": 1, "3": 2, "4": 3})),
                (Credito("Tímpanos", *VCSL),), altura=("tambor", 1.0), corte=0.5, dura=(3.5, 2.5), solta=0.6,
                sem=((46, 1), (46, 2), (46, 3), (53, 1))),   # pele desigual: soa em duas alturas ao mesmo tempo
    Instrumento("surdo", (36, 60), "decay", trechos("surdo", {"aberto": 37}), BRID("Surdo de primeira"),
                altura=("tambor", 1.0), corte=0.4, dura=(1.0, 1.0), janela=0.1, solta=0.3,
                excecao="há um só surdo gravado; as teclas acima soam como surdos menores, pela mudança de velocidade"),
    Instrumento("pandeiro", (48, 72), "decay",
                trechos("pandeiro", {"grave (polegar)": 51, "dedos/platinela": 59, "agudo (tapa/platinela)": 67}, repeticoes=3),
                BRID("Pandeiro"),
                altura=None, corte=0.2, dura=(0.6, 0.35), janela=0.1, solta=0.2,
                excecao="sem altura definida: polegar, dedos e tapa ocupam regiões do teclado"),
    Instrumento("agogo", (60, 84), "decay", agogo, (Credito("Agogô", *VSCO), Credito("Agogô (campana aguda)", *VCSL)),
                altura=("parcial", 1.0), corte=0.4, dura=(1.6, 1.4), janela=0.1, solta=0.4,
                excecao="as campanas gravadas soam nas notas 77 e 84; as teclas abaixo soam como campanas maiores"),
]
POR_ID = {i.id: i for i in LISTA}
