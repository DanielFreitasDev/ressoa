# Ressoa

Android app that turns frequencies into notes, notes into music and every sound into moving matter. The full request is
`PROMPT.md` (Portuguese). It is the source of truth and stays out of Git, because it has personal details. Status and proof of each item:
`docs/PROGRESSO.md`. Plan: `docs/PLANO.md`.

## Commands

- `tools/motor.sh [filter]` builds the C++ engine on Linux and runs its tests. `RTSAN=1`, `ASAN=1` and `VALGRIND=1` run them
  under those checkers.
- `tools/g.sh <gradle args>` runs Gradle, one build at a time across all worktrees (JDK 21 in `JAVA_HOME`).
  Example: `tools/g.sh :theory:test --console=plain -q`.
- `tools/exclusivo.sh emulador <cmd>` serializes emulator use.
- `tools/.venv/bin/python tools/musicas/teste_compara_tema.py` tests the score comparator.

## Decisions you cannot see in the code

- Identifiers in English; comments, docs, commit messages and UI text in Brazilian Portuguese. English is the second UI language.
- The engine is the same C++20 on the phone and on Linux. Kotlin tests load `build/host/libressoa.so`, so run `tools/motor.sh` first.
- Audio thread: no allocation, no locks, no files, no logs. Heavy objects travel by pointer through the command queue and
  are freed by the control thread.
- `:visual` has no Android imports: effects run on the PC GPU through `:visual-lab` so frames can be reviewed without the emulator.
- Never write a melody from memory. Every catalogue theme is checked against a second source by `tools/musicas/compara_tema.py`.
- Do not loosen a test to make it pass. Improve the measurement or fix the cause.
- Secrets and the signing key live outside the repository.

## Style

- Comments explain why, briefly. No comment that repeats the code.
- Kotlin: official style, 4 spaces, lines up to 140 columns. C++: Google style, 2 spaces, lines up to 140 columns.
