---
name: bug-som-velho-no-banco
description: Um som montado fora da trava era guardado mesmo depois de a receita dele mudar, e o timbre da pessoa tocava como outro.
type: bug
category: som
date: 2026-12-24
---

**Sintoma:** de vez em quando, a brincadeira que virou nota tocava como um assobio comum, até o app fechar. Um teste falhava uma vez em
muitas.

**Causa:** o banco monta cada som fora da trava, para a tela não esperar. A montagem do som neutro começava, o timbre da pessoa chegava, e
o neutro era guardado por último, no lugar dele.

**Correção:** antes de guardar, `SoundBank.sound` confere se a receita ainda é a que ele usou. Se mudou, joga fora e monta de novo.

**Como não repetir:** quem trabalha fora da trava precisa conferir, ao voltar, se o pedido ainda vale. Para provar sem sorte, faça a troca
acontecer dentro da própria montagem: no teste, a leitura do arquivo do som entrega o timbre novo. E antes de culpar o acaso, compare os
dois vetores que o `assertContentEquals` escreve na falha: aqui, o som errado era idêntico ao neutro.

**Evidência:** `SoundBankTest`, `o timbre que chega enquanto o som antigo e montado fica no lugar dele`: falhava sempre, agora passa.
