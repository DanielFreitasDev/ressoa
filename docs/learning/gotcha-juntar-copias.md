---
name: gotcha-juntar-copias
description: Duas cópias resolveram a mesma coisa em lugares diferentes; juntas, os testes passavam e a tela ficava errada.
type: gotcha
category: processo
date: 2026-12-23
---

**Sintoma:** com o celular deitado, as gavetas de Criar e da Fábrica apareciam com metade da largura, por cima de botões cortados. Todos os
testes passavam.

**Causa:** a peça comum (`PlateSheet`) aprendeu a ocupar só a coluna dos controles, enquanto as duas telas, em outras cópias, já faziam essa
conta por fora. A largura foi reduzida duas vezes. O git não acusa conflito, porque os arquivos são diferentes.

**Como não repetir:** depois de juntar uma cópia, regravar as capturas e abrir as que mudaram, inclusive as de tela deitada. A regra de
posição mora só na peça comum: quem chama não passa largura nem alinhamento.
