---
name: bug-relogio-branco-no-tema-claro
description: Com o app em "Claro" e o Android escuro, a biblioteca de janela pintava o relógio de branco a cada giro ou troca de tema
type: bug
category: telas
date: 2026-12-25
---

**Sintoma:** com o app em "Claro" e o Android escuro, ou o contrário, o relógio e a linha dos gestos sumiam: branco sobre branco, ou preto
sobre preto. Bastava o Android mudar de tema ou o celular girar.

**Causa:** duas contas decidiam a mesma cor. O tema do app a escrevia só quando ele próprio mudava. A `enableEdgeToEdge()` da
`androidx.activity` 1.13 põe na janela uma vista escondida que a escreve de novo a cada mudança de configuração, e olha só para o tema do
Android.

**Correção:** `edgeToEdge`, em `Theme.kt`, entrega à biblioteca uma conta que consulta a escolha do app. Ela guarda a conta da **primeira**
chamada: chamar de novo com outro estilo pinta uma vez, e o giro seguinte volta à conta antiga.

**Como não repetir:** o defeito foi visto em uma foto de 58 e procurado como falha rara do Android: vinte trocas de tema não o repetiram. A
pergunta que o achou foi "quem mais escreve isto?". Teste a opção do app sempre contra a do Android, e não só as duas iguais.

**Evidência:** no emulador, antes da correção, relógio ilegível nas seis combinações de tema trocado e posição. `BarsTest` gira o app em
cada um dos três temas com o Android escuro.
