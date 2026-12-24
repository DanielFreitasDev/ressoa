---
name: bug-tela-espera-as-gravacoes
description: Trocar de timbre várias vezes seguidas em Notas travava o app, porque a tela esperava os instrumentos anteriores abrirem.
type: bug
category: som
date: 2026-12-24
---

**Sintoma:** nos toques ao acaso, o Android avisou que o app não respondia havia 5 segundos, em Notas. Na mão, a tela engasga a cada timbre
novo que se escolhe enquanto outro ainda abre. A versão 0.9.0 saiu assim.

**Causa:** `SampleLibrary` tinha uma trava só. `prepare` a segurava do primeiro ao último arquivo de um instrumento, e montar outro, que é o
que a tela faz ao trocar de timbre, pedia a mesma trava. Além disso, quem desistia de um timbre continuava na fila até o fim dele.

**Correção:** a trava das listas nunca é segurada enquanto se lê ou abre um arquivo. Outra, em ordem de chegada, deixa abrir um arquivo por
vez, e então um instrumento pequeno não espera o fim de um grande. Quem desiste para no arquivo em que está (`going`). E a brincadeira que
virou nota, que precisa ser gravada antes, só vai para o canal depois de pronta (`SoundBank.ready`).

**Como não repetir:** antes de pôr `@Synchronized` em uma função que lê arquivo, procure quem mais usa a trava. Se a tela usa, separe em duas.
Para provar sem depender da velocidade da máquina, o teste entrega uma fonte que só abre o arquivo quando ele manda.

**Evidência:** `OpeningTest` e `InstrumentsTest`: cinco testes novos falham com a trava única e passam com as duas.
