"""Leitor de notação ABC (padrão 2.1) que devolve uma partitura do music21.

Existe porque o leitor do music21 erra notas sem avisar: esquece o acidente antes do fim do compasso,
perde ligadura depois de acorde, erra o ritmo pontuado (">") seguido de enfeite e mistura vozes escritas
em linha ("[V:1]"). O que este leitor não entende vira erro, nunca nota calada.
"""

from __future__ import annotations

import re
from dataclasses import dataclass, field, replace
from fractions import Fraction

from music21 import bar, chord, harmony, key, metadata, meter, note, pitch, stream, tempo, tie

MODOS = {"": 0, "maj": 0, "ion": 0, "mix": -1, "dor": -2, "m": -3, "min": -3, "aeo": -3, "phr": -4, "loc": -5, "lyd": 1}
QUINTAS = {"F": -1, "C": 0, "G": 1, "D": 2, "A": 3, "E": 4, "B": 5}
ORDEM_SUSTENIDOS = "FCGDAEB"
ACIDENTES = {"^": 1, "^^": 2, "_": -1, "__": -2, "=": 0}
QUIALTERA_SIMPLES = {2: 3, 3: 2, 4: 3, 6: 2, 8: 3}

NOTA = r"(?P<ac>\^\^|\^|__|_|=)?(?P<letra>[A-Ga-g])(?P<oit>[,']*)(?P<dur>\d*/*\d*)"
RX_NOTA = re.compile(NOTA)
RX_CAMPO_EM_LINHA = re.compile(r"\[([A-Za-z]):\s*([^\]]*)\]")
RX_BARRA = re.compile(r"\.?(?::*\|+[:\]]*:*|::+|\[\|\]?:?)(?:\s*\[?(?P<casa>[1-9][\d,\-]*))?|\[(?P<casa2>[1-9][\d,\-]*)")
RX_QUIALTERA = re.compile(r"\((\d+)(?::(\d*))?(?::(\d*))?")
RX_PAUSA = re.compile(r"(?P<tipo>[zxZX])(?P<dur>\d*/*\d*)")


@dataclass
class _Nota:
    inicio: Fraction
    duracao: Fraction
    alturas: list[pitch.Pitch]  # vazio = pausa
    ligadas: list[bool]
    enfeite: bool = False


@dataclass
class _Compasso:
    inicio: Fraction
    notas: list[_Nota] = field(default_factory=list)
    cifras: list[tuple[Fraction, str]] = field(default_factory=list)
    andamentos: list[tuple[Fraction, float]] = field(default_factory=list)
    formula: tuple[int, int] | None = None
    armadura: int | None = None
    duracao: Fraction = Fraction(0)
    barra_esquerda: str = ""
    barra_direita: str = ""
    casa: str = ""


@dataclass
class _Voz:
    nome: str
    unidade: Fraction | None = None
    formula: tuple[int, int] | None = (4, 4)
    armadura: dict[str, int] = field(default_factory=dict)
    quintas: int = 0
    transpoe: int = 0
    andamento: float | None = None
    compassos: list[_Compasso] = field(default_factory=list)
    acidentes: dict[tuple[str, int], int] = field(default_factory=dict)
    ligadura_pendente: dict[tuple[str, int], int] = field(default_factory=dict)
    fator: Fraction = Fraction(1)  # ritmo pontuado que ainda vale para a próxima nota
    quialtera: tuple[int, Fraction] = (0, Fraction(1))  # notas que faltam, razão
    abre_com: str = ""
    casa: str = ""
    muda_formula: bool = True
    muda_armadura: bool = True

    def le_unidade(self) -> Fraction:
        if self.unidade is not None:
            return self.unidade
        a, b = self.formula or (4, 4)
        return Fraction(1, 16) if Fraction(a, b) < Fraction(3, 4) else Fraction(1, 8)

    def atual(self) -> _Compasso:
        if not self.compassos or self.compassos[-1].barra_direita:
            anterior = self.compassos[-1] if self.compassos else None
            inicio = anterior.inicio + anterior.duracao if anterior else Fraction(0)
            c = _Compasso(inicio, barra_esquerda=self.abre_com, casa=self.casa)
            c.formula = self.formula if self.muda_formula else None
            c.armadura = self.quintas if self.muda_armadura else None
            self.abre_com = self.casa = ""
            self.muda_formula = self.muda_armadura = False
            self.compassos.append(c)
        return self.compassos[-1]


def _duracao(texto: str) -> Fraction:
    """"3/2", "/", "//", "/4", "2" e "" viram o múltiplo da unidade."""
    m = re.fullmatch(r"(\d*)(/*)(\d*)", texto)
    numerador = Fraction(int(m[1]) if m[1] else 1)
    if not m[2]:
        return numerador
    if m[3]:
        return numerador / int(m[3])
    return numerador / 2 ** len(m[2])


def _le_formula(valor: str) -> tuple[int, int] | None:
    v = valor.strip()
    if v in ("C", "c"):
        return 4, 4
    if v in ("C|", "c|"):
        return 2, 2
    m = re.match(r"\(?([\d+]+)\)?\s*/\s*(\d+)", v)
    if not m:
        return None  # M:none, sem compasso
    return sum(int(x) for x in m[1].split("+")), int(m[2])


def _aplica_tom(voz: _Voz, valor: str) -> None:
    v = valor.strip()
    transpoe = re.search(r"transpose\s*=\s*(-?\d+)", v)
    oitava = re.search(r"octave\s*=\s*(-?\d+)", v)
    if transpoe or oitava:
        voz.transpoe = int(transpoe[1]) if transpoe else 12 * int(oitava[1])
    if re.match(r"none\b|HP\b|Hp\b", v):
        quintas, mapa = 0, {}
        if v[:2].upper() == "HP":
            quintas, mapa = 2, {"F": 1, "C": 1}
    else:
        m = re.match(r"([A-G])([#b]?)\s*([A-Za-z]*)", v)
        if not m:
            if transpoe or oitava or re.match(r"(clef=|treble|bass|alto|tenor)", v):
                return  # só a clave mudou
            raise ValueError(f"tom ABC não reconhecido: K:{valor}")
        modo = m[3].lower()
        modo = "" if re.match(r"(clef|treble|bass|alto|tenor|exp|octave|transpose|middle)", modo) else modo
        modo = modo if modo == "m" else modo[:3]
        if modo not in MODOS:
            raise ValueError(f"modo ABC não reconhecido: K:{valor}")
        quintas = QUINTAS[m[1]] + 7 * (m[2] == "#") - 7 * (m[2] == "b") + MODOS[modo]
        mapa = {n: 1 for n in ORDEM_SUSTENIDOS[:max(quintas, 0)]}
        mapa |= {n: -1 for n in ORDEM_SUSTENIDOS[::-1][:max(-quintas, 0)]}
        for ac, letra in re.findall(r"(?<=\s)(\^\^|\^|__|_|=)([A-Ga-g])(?=\s|$)", v):
            mapa[letra.upper()] = ACIDENTES[ac]
    voz.armadura, voz.quintas, voz.muda_armadura = mapa, quintas, True
    if voz.compassos and not voz.compassos[-1].barra_direita and not voz.compassos[-1].notas:
        voz.compassos[-1].armadura, voz.muda_armadura = quintas, False


def _aplica_campo(voz: _Voz, letra: str, valor: str) -> None:
    if letra == "K":
        _aplica_tom(voz, valor)
    elif letra == "M":
        voz.formula, voz.muda_formula = _le_formula(valor), True
    elif letra == "L":
        a, _, b = valor.strip().partition("/")
        voz.unidade = Fraction(int(a), int(b or 1))
    elif letra == "Q":
        m = re.search(r"(\d+)\s*/\s*(\d+)\s*=\s*([\d.]+)", valor)
        if m:
            voz.andamento = float(m[3]) * int(m[1]) * 4 / int(m[2])
        elif re.fullmatch(r"\s*[\d.]+\s*", valor):
            voz.andamento = float(valor) * float(voz.le_unidade() * 4)


class _Leitor:
    def __init__(self) -> None:
        self.modelo = _Voz("1")
        self.vozes: dict[str, _Voz] = {}
        self.atual: _Voz | None = None
        self.titulo = ""

    def voz(self, valor: str) -> _Voz:
        nome = valor.split()[0] if valor.split() else "1"
        if nome not in self.vozes:
            m = self.modelo
            v = replace(m, nome=nome, armadura=dict(m.armadura), compassos=[], acidentes={}, ligadura_pendente={})
            self.vozes[nome] = v
        v = self.vozes[nome]
        transpoe = re.search(r"transpose\s*=\s*(-?\d+)", valor)
        oitava = re.search(r"octave\s*=\s*(-?\d+)", valor)
        if transpoe:
            v.transpoe = int(transpoe[1])
        elif oitava:
            v.transpoe = 12 * int(oitava[1])
        return v

    def campo(self, letra: str, valor: str) -> None:
        if letra == "V":
            self.atual = self.voz(valor)
        elif letra in "KMLQ":
            # sem voz escolhida, o campo é da música inteira
            for v in [self.atual] if self.atual else [self.modelo, *self.vozes.values()]:
                _aplica_campo(v, letra, valor)

    def le(self, texto: str) -> None:
        no_corpo = False
        for bruta in texto.splitlines():
            linha = re.sub(r"(?<!\\)%.*", "", bruta).rstrip()
            if not linha.strip():
                continue
            campo = re.match(r"([A-Za-z+]):\s*(.*)", linha)
            if campo:
                letra, valor = campo[1], campo[2]
                if letra == "T" and not self.titulo:
                    self.titulo = valor.strip()
                if letra == "V" and not no_corpo:
                    self.voz(valor)  # declaração no cabeçalho
                    continue
                self.campo(letra, valor)
                if letra == "K" and not no_corpo:  # o tom fecha o cabeçalho
                    no_corpo = True
                    if len(self.vozes) == 1:
                        self.atual = next(iter(self.vozes.values()))
                continue
            if no_corpo:
                self.musica(linha.rstrip("\\"))
                if not linha.endswith("\\"):
                    self.fecha_compasso_cheio()

    def musica(self, linha: str) -> None:
        i = 0
        while i < len(linha):
            i = self.simbolo(linha, i)

    def fecha_compasso_cheio(self) -> None:
        """Muita gente não escreve a barra no fim da linha: compasso completo ali é compasso fechado."""
        v = self.atual
        if v is None or not v.compassos or v.formula is None:
            return
        comp = v.compassos[-1]
        if not comp.barra_direita and comp.duracao == Fraction(4 * v.formula[0], v.formula[1]):
            comp.barra_direita = "|"
            v.acidentes = {}

    def simbolo(self, s: str, i: int) -> int:
        c = s[i]
        if c.isspace() or c in "`$\\)y*;":
            return i + 1
        if self.atual is None:
            self.atual = self.voz("1")
        v = self.atual
        if c == '"':
            fim = s.index('"', i + 1)
            texto = s[i + 1:fim].strip()
            if texto and texto[0] not in "^_<>@":
                comp = v.atual()
                comp.cifras.append((comp.duracao, texto))
            return fim + 1
        if c in "!+":
            fim = s.find(c, i + 1)
            return fim + 1 if fim > 0 else i + 1
        m = RX_CAMPO_EM_LINHA.match(s, i)
        if m:
            self.campo(m[1], m[2])
            return m.end()
        m = RX_BARRA.match(s, i)
        if m:
            self.barra(v, m)
            return m.end()
        if c == "&":
            raise ValueError("sobreposição de vozes com '&' não é aceita; escreva como outra voz")
        if c == "{":
            fim = s.index("}", i)
            self.enfeites(v, s[i + 1:fim])
            return fim + 1
        m = RX_QUIALTERA.match(s, i)
        if m:
            p = int(m[1])
            composto = v.formula is not None and v.formula[0] in (6, 9, 12)
            q = int(m[2]) if m[2] else QUIALTERA_SIMPLES.get(p, 3 if composto else 2)
            v.quialtera = (int(m[3]) if m[3] else p, Fraction(q, p))
            return m.end()
        if c == "(":
            return i + 1 + (s[i + 1:i + 2] in ("'", ","))  # "('" e "(," só dizem o lado da curva
        if c in "<>":
            return self.pontuado(v, s, i)
        if c == "-":
            self.liga(v)
            return i + 1
        if c == "[":
            return self.acorde(v, s, i)
        m = RX_PAUSA.match(s, i)
        if m:
            self.pausa(v, m)
            return m.end()
        m = RX_NOTA.match(s, i)
        if m:
            self.som(v, [self.altura(v, m)], _duracao(m["dur"]), [False])
            return m.end()
        if c in ".~" or "H" <= c <= "W" or "h" <= c <= "w":
            return i + 1  # articulação ou enfeite de uma letra
        raise ValueError(f"símbolo ABC desconhecido {c!r} em {s[max(0, i - 15):i + 15]!r}")

    def altura(self, v: _Voz, m: re.Match) -> pitch.Pitch:
        letra = m["letra"].upper()
        oitava = 4 + m["letra"].islower() + m["oit"].count("'") - m["oit"].count(",")
        onde = (letra, oitava)
        if m["ac"]:
            alteracao = v.acidentes[onde] = ACIDENTES[m["ac"]]
        elif onde in v.ligadura_pendente:
            alteracao = v.ligadura_pendente[onde]  # a ligadura leva o acidente para além da barra
        else:
            alteracao = v.acidentes.get(onde, v.armadura.get(letra, 0))
        p = pitch.Pitch(step=letra, octave=oitava)
        if alteracao:
            p.accidental = pitch.Accidental(alteracao)
        return p

    def som(self, v: _Voz, alturas: list[pitch.Pitch], multiplo: Fraction, ligadas: list[bool]) -> None:
        self.avanca(v, [(multiplo, alturas, ligadas)], multiplo)
        v.ligadura_pendente = {}
        self.anota_ligaduras(v)

    def anota_ligaduras(self, v: _Voz) -> None:
        for n in reversed(v.compassos[-1].notas):
            if n.enfeite:
                continue
            for p, l in zip(n.alturas, n.ligadas):
                if l:
                    v.ligadura_pendente[(p.step, p.octave)] = int(p.alter)
            break

    def avanca(self, v: _Voz, camadas: list, multiplo: Fraction) -> None:
        """Põe na voz os sons que começam juntos e anda o relógio pela duração do primeiro."""
        comp = v.atual()
        faltam, razao = v.quialtera
        escala = v.le_unidade() * 4 * v.fator * (razao if faltam else 1)
        v.fator = Fraction(1)
        if faltam:
            v.quialtera = (faltam - 1, razao)
        if v.andamento is not None:
            comp.andamentos.append((comp.duracao, v.andamento))
            v.andamento = None
        for m, alturas, ligadas in camadas:
            comp.notas.append(_Nota(comp.duracao, m * escala, alturas, list(ligadas)))
        comp.duracao += multiplo * escala

    def acorde(self, v: _Voz, s: str, i: int) -> int:
        fim = s.index("]", i)
        dentro, pos, itens = s[i + 1:fim], 0, []
        while pos < len(dentro):
            m = RX_NOTA.match(dentro, pos)
            if not m:
                if dentro[pos] in " .~()!+" or "H" <= dentro[pos] <= "w":
                    pos += 1
                    continue
                raise ValueError(f"acorde ABC não reconhecido: [{dentro}]")
            pos = m.end()
            ligada = dentro[pos:pos + 1] == "-"
            pos += ligada
            itens.append((_duracao(m["dur"]), self.altura(v, m), ligada))
        fora = re.compile(r"\d*/*\d*").match(s, fim + 1)
        externo = _duracao(fora[0])
        camadas: dict[Fraction, tuple[list, list]] = {}
        for d, p, ligada in itens:
            alturas, ligadas = camadas.setdefault(d * externo, ([], []))
            alturas.append(p)
            ligadas.append(ligada)
        if itens:
            self.avanca(v, [(d, a, l) for d, (a, l) in camadas.items()], itens[0][0] * externo)
            v.ligadura_pendente = {}
            self.anota_ligaduras(v)
        return fora.end()

    def pausa(self, v: _Voz, m: re.Match) -> None:
        if m["tipo"] in "zx":
            self.som(v, [], _duracao(m["dur"]), [])
            return
        a, b = v.formula or (4, 4)
        for k in range(int(m["dur"] or 1)):  # Z4 = quatro compassos de pausa
            if k:
                v.atual().barra_direita = "|"
                v.acidentes = {}
            self.som(v, [], Fraction(a, b) / v.le_unidade(), [])

    def enfeites(self, v: _Voz, dentro: str) -> None:
        comp = v.atual()
        for m in RX_NOTA.finditer(dentro.lstrip("/")):
            comp.notas.append(_Nota(comp.duracao, _duracao(m["dur"]) * v.le_unidade() * 4, [self.altura(v, m)], [False], enfeite=True))

    def _ultimas(self, v: _Voz) -> list[_Nota]:
        """O último som (com todas as camadas de um acorde de durações diferentes), mesmo se já passou a barra."""
        for comp in reversed(v.compassos):
            reais = [n for n in comp.notas if not n.enfeite]
            if reais:
                return [n for n in reais if n.inicio == reais[-1].inicio]
        return []

    def pontuado(self, v: _Voz, s: str, i: int) -> int:
        fim = i
        while s[fim:fim + 1] == s[i]:
            fim += 1
        curto = Fraction(1, 2 ** (fim - i))
        primeiro, v.fator = (2 - curto, curto) if s[i] == ">" else (curto, 2 - curto)
        comp = v.compassos[-1]
        sons = self._ultimas(v)
        if not sons or sons[0] not in comp.notas:
            raise ValueError(f"ritmo pontuado sem nota antes em {s!r}")
        comp.duracao = sons[0].inicio + (comp.duracao - sons[0].inicio) * primeiro
        for n in sons:
            n.duracao *= primeiro
        return fim

    def liga(self, v: _Voz) -> None:
        for n in self._ultimas(v):
            n.ligadas = [True] * len(n.alturas)
        if v.compassos:
            for comp in reversed(v.compassos):
                if any(not n.enfeite for n in comp.notas):
                    for n in self._ultimas(v):
                        for p in n.alturas:
                            v.ligadura_pendente[(p.step, p.octave)] = int(p.alter)
                    break

    def barra(self, v: _Voz, m: re.Match) -> None:
        texto = re.sub(r"[\d,\-\s.]", "", m[0])
        casa = m["casa"] or m["casa2"] or ""
        so_casa = m["casa2"] is not None
        if v.compassos and not v.compassos[-1].barra_direita:
            comp = v.compassos[-1]
            if comp.notas:
                if so_casa and comp.duracao == 0:
                    comp.casa = casa
                    return
                comp.barra_direita = "|" if so_casa else texto
        elif v.compassos and v.compassos[-1].barra_direita and texto and not so_casa:
            v.compassos[-1].barra_direita += texto  # "|" seguido de "|:" no começo da outra linha
        v.acidentes = {}
        v.fator = Fraction(1)
        if casa:
            v.casa = casa
        if texto.endswith(":") and not so_casa:
            v.abre_com = "|:"


def _para_music21(leitor: _Leitor) -> stream.Score:
    placar = stream.Score()
    placar.metadata = metadata.Metadata(title=leitor.titulo)
    for v in leitor.vozes.values():
        compassos = [c for c in v.compassos if any(not n.enfeite for n in c.notas)]
        if not compassos:
            continue
        p = stream.Part(id=v.nome)
        p.partName = v.nome
        cifras = []
        a, b = next((c.formula for c in v.compassos if c.formula), None) or (4, 4)
        anacruse = v.compassos[0].formula is not None and compassos[0].duracao < Fraction(4 * a, b)
        abertas: dict[int, note.NotRest] = {}
        for k, c in enumerate(compassos):
            m = stream.Measure(number=k if anacruse else k + 1)
            if c.formula:
                m.timeSignature = meter.TimeSignature(f"{c.formula[0]}/{c.formula[1]}")
            if c.armadura is not None:
                m.keySignature = key.KeySignature(c.armadura)
            if k == 0 and anacruse:
                m.paddingLeft = Fraction(4 * a, b) - c.duracao
            for quando, bpm in c.andamentos:
                m.insert(quando, tempo.MetronomeMark(number=bpm, referent=1.0))
            for quando, texto in c.cifras:
                cifras.append((c.inicio + quando, texto))
                try:
                    simbolo = harmony.ChordSymbol(re.sub(r"(?<=[A-G])b", "-", re.sub("[()]", "", texto)))
                    m.insert(quando, simbolo)
                except Exception:  # cifra livre: continua disponível, como texto, em `cifras`
                    pass
            for n in c.notas:
                m.insert(n.inicio, _elemento(n, v.transpoe, abertas))
            if c.barra_esquerda.endswith(":"):
                m.leftBarline = bar.Repeat(direction="start")
            if c.barra_direita.startswith(":"):
                m.rightBarline = bar.Repeat(direction="end")
            elif c.barra_direita.startswith(("||", "|]")):
                m.rightBarline = bar.Barline("double" if c.barra_direita.startswith("||") else "final")
            m.editorial.casa = c.casa
            p.insert(c.inicio, m)
        p.editorial.cifras = cifras
        placar.insert(0, p)
    if not placar.parts:
        raise ValueError("nenhuma nota no arquivo ABC")
    return placar


def _elemento(n: _Nota, transpoe: int, abertas: dict) -> note.GeneralNote:
    if not n.alturas:
        r = note.Rest(quarterLength=n.duracao)
        abertas.clear()
        return r
    alturas = [p.transpose(transpoe) if transpoe else p for p in n.alturas]
    notas = [note.Note(p, quarterLength=n.duracao) for p in alturas]
    if n.enfeite:
        return notas[0].getGrace()
    novas = {}
    for x, ligada in zip(notas, n.ligadas):
        vem = abertas.pop(x.pitch.midi, None)
        if vem is not None:
            x.tie = tie.Tie("continue" if ligada else "stop")
        elif ligada:
            x.tie = tie.Tie("start")
        if ligada:
            novas[x.pitch.midi] = x
    abertas.clear()
    abertas.update(novas)
    return notas[0] if len(notas) == 1 else chord.Chord(notas, quarterLength=n.duracao)


def le_abc(texto: str) -> stream.Score:
    if len(re.findall(r"^X:", texto, re.M)) > 1:
        raise ValueError("o arquivo tem várias músicas; separe a que interessa em um arquivo próprio")
    leitor = _Leitor()
    leitor.le(texto)
    return _para_music21(leitor)
