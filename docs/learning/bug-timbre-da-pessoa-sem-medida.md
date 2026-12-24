---
name: bug-timbre-da-pessoa-sem-medida
description: O volume das músicas sai de uma tabela com os timbres do app, e um timbre criado pela pessoa era contado como outro.
type: bug
category: som
date: 2026-12-24
---

**Sintoma:** uma música com um timbre da Fábrica, compartilhada logo depois de abrir o app, saía 11 LU mais fraca que as outras.

**Causa:** `AutoMix.level` estima o volume com a medida de cada timbre. A dos timbres da pessoa se faz no celular, na hora em que ela troca
o som de uma faixa, e se perde quando o app fecha. Sem a medida, a conta usa a de um som comum.

**Correção:** quem vai calcular o volume chama antes `UserSounds.measure(song)`. Só a primeira vez demora.

**Como não repetir:** teste com um timbre criado, em um app recém-aberto, sem tocar a música antes. Use um som que entra devagar: é o que
fica mais longe do comum.

**Evidência:** `SharedVolumeTest`: -26,9 LUFS antes. `RecordingTest`: -18,6 antes. Agora os dois ficam em -16, com 1,5 de folga.
