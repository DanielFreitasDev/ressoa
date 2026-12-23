---
name: bug-qualidade-automatica-cega
description: A qualidade automática media o atraso contra o menor intervalo já visto, e um aparelho sempre lento nunca parecia atrasado.
type: bug
category: visual
date: 2026-12-23
---

**Sintoma:** em um celular simulado que não dá conta do efeito desde o primeiro quadro, todos os quadros atrasavam e a qualidade seguia no
máximo. No sentido contrário, a tela que passava de 120 para 60 Hz para poupar bateria derrubava a qualidade para o mínimo, de vez.

**Causa:** a régua era o menor intervalo entre quadros já visto, tirado do próprio aparelho. Quem é lento desde o começo nunca mostra um
intervalo curto, então nada parece atrasado. E uma troca legítima de ritmo da tela parece atraso para sempre.

**Correção:** o ritmo da tela vem do sistema: em `Choreographer.FrameData.frameTimelines`, a distância entre os dois primeiros instantes
previstos. `QualityGovernor` compara cada quadro com ele, desce rápido, sobe devagar e lembra, por efeito, o nível que já atrasou.

**Como não repetir:** uma régua tirada do que está sendo medido não mostra o erro que está lá desde o começo. Procure uma referência de
fora, e teste com um aparelho simulado lento, e não só com o computador, que sobra.

**Evidência:** `QualityTest`. Em dez minutos simulados, a regra antiga deixava 100% dos quadros atrasados; a nova, de 0,08% a 0,21%.
