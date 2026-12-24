---
name: bug-fim-de-arquivo-contado-duas-vezes
description: A fila de arquivos do celular às vezes pulava uma faixa: o fim da anterior era visto de novo enquanto ela fechava.
type: bug
category: som
date: 2026-12-24
---

**Sintoma:** o teste da fila com um arquivo sumido falhava de vez em quando, com a fila uma posição à frente do esperado.

**Causa:** `FileDeck` olha a cada instante se o arquivo da vez acabou e, se acabou, passa ao próximo. Abrir o próximo começa por fechar o
decodificador antigo, e isso pode demorar. Enquanto demorava, o arquivo acabado continuava na mão do tocador, e a pergunta seguinte
recebia a mesma resposta: a fila andava outra vez.

**Correção:** com um arquivo sendo aberto, o tocador não pergunta pelo fim de nenhum.

**Como não repetir:** quem age sobre um estado que só muda mais tarde precisa lembrar que já agiu. E um teste que falha de vez em quando é
uma pista: aqui, o defeito era do app, e bastou um leitor de teste que demora 300 ms a fechar para ele aparecer sempre.

**Evidência:** `DeckFailureTest`, "a fila anda um arquivo por vez, mesmo se o anterior demora a fechar".
