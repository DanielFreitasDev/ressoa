---
name: bug-tabela-apagada-cedo
description: Apagar uma onda meio segundo depois de trocá-la não protege a camada que estava calada; ela só a larga quando volta a soar.
type: bug
category: motor
date: 2026-12-23
---

**Sintoma:** depois de trocar o desenho da onda com o som parado, o próximo "tocar" começava com o desenho antigo por 25 ms. Ele já
tinha sido apagado: o som saía da memória solta.

**Causa:** a passagem de uma onda para outra só anda enquanto a camada soa. O motor contava meio segundo do próprio tempo e apagava a
tabela antiga, mas a camada calada ainda guardava a passagem inteira por fazer.

**Correção:** a camada calada chega de uma vez ao que foi pedido (`settle`), e a tabela só é apagada quando ninguém mais a usa
(`ToneGenerator::uses`).

**Como não repetir:** para apagar algo que o áudio usa, perguntar "quem ainda aponta para isto?", e não "quanto tempo passou?".

**Evidência:** `desenho trocado com o som parado, ou com a onda desligada, começa sozinho, sem nada do anterior`, em `testes_tom.cpp`:
0,62 do volume novo vinha do antigo; agora, 0,0003.
