---
name: bug-funcao-que-o-android-antigo-nao-tem
description: lista.removeLast() fechava o app no Android 13 e 14, porque o Kotlin a ligava à função do Java 21; nenhum teste via
type: bug
category: ambiente
date: 2026-12-25
---

**Sintoma:** no Android 13, o app fechava ao compor alguns estilos e ao vestir músicas de Eletrônica: `NoSuchMethodError:
ArrayList.removeLast()`. Reaberto, ele fechava de novo ao tocar a música que ficou guardada.

**Causa:** `removeLast()` existe no Kotlin e, desde o Java 21, também no Java. O compilador prefere a do Java quando a enxerga, e os módulos
sem Android enxergavam o Java 21 da máquina. No celular, essa função só existe do Android 15 em diante.

**Por que ninguém viu:** os testes rodam no Java do computador, que tem a função. O emulador de todo dia é o Android 17, que também tem. E
o aviso `NewApi` do Android não olha módulos só de Kotlin.

**Correção:** `-Xjdk-release=17` em `ressoa.kotlin-jvm`: a função do Java 21 some da vista do compilador, e a do Kotlin volta a valer.

**Como não repetir:** `tools/funcoes_novas.py` lê o APK pronto e compara cada chamada com a versão do Android em que a função nasceu. Rode-o
antes de publicar. E faça as jornadas também no Android mais antigo que o app aceita.

**Evidência:** no APK com o defeito, a ferramenta aponta só essas chamadas, entre 112 mil. Achado por quem executou os roteiros de
`docs/jornadas/` no Android 13.
