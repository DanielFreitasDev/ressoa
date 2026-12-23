"""Onde ficam as gravações originais e onde sai o resultado."""

from __future__ import annotations

import os
import pathlib
import subprocess

# Os scripts já dividem o trabalho em processos; threads do BLAS dentro de cada um só disputariam a CPU.
os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")

REPO = pathlib.Path(__file__).resolve().parents[2]


def _fontes() -> pathlib.Path:
    """`fontes/` fica fora do git, na cópia principal do repositório, e é compartilhada pelas worktrees."""
    if "RESSOA_FONTES" in os.environ:
        return pathlib.Path(os.environ["RESSOA_FONTES"])
    comum = subprocess.run(["git", "-C", str(REPO), "rev-parse", "--path-format=absolute", "--git-common-dir"],
                           capture_output=True, text=True, check=True).stdout.strip()
    return pathlib.Path(comum).parent / "fontes"


FONTES = _fontes()
SONS = FONTES / "sons"
BIBLIOTECAS = FONTES / "bibliotecas"
IOWA = BIBLIOTECAS / "iowa"
VCSL_EXTRA = BIBLIOTECAS / "vcsl-extra"
CELESTA = BIBLIOTECAS / "celesta-bickford"
SAIDA = REPO / "samples" / "src" / "main" / "assets" / "samples"
# Arquivos de trabalho que podem ser apagados a qualquer momento.
CACHE = pathlib.Path(os.environ.get("RESSOA_SONS_CACHE", FONTES / "cache-sons"))
