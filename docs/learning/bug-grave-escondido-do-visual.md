---
name: bug-grave-escondido-do-visual
description: O acerto para caixa pequena tirava o grave antes da cópia do visual, e o bumbo sumia do desenho e da vibração.
type: bug
category: som
date: 2026-12-23
---

**Sintoma:** com o alto-falante do celular, os efeitos quase não reagiam ao bumbo e a vibração ficava fraca. Com fone, tudo certo.

**Causa:** o alto-falante do celular não toca abaixo de uns 150 Hz, então o motor troca esse grave por harmônicos. A cópia do som para o
visual saía depois da troca: a 50 Hz ela trazia 44,5 dB a menos.

**Correção:** a cópia sai antes do acerto e passa pelo mesmo atraso e pelo mesmo limite de volume, para continuar combinando com o que se
ouve (`Mixer::reinforce` e o segundo par do `Limiter`).

**Como não repetir:** o que depende do conteúdo da música (visual, vibração, medidores) lê o som antes de qualquer acerto para a saída.

**Evidência:** teste "caixa pequena" em `host/testes_mesa.cpp`: 50 Hz a −44,5 dB no ouvido e a 0,0 dB na cópia do visual.
