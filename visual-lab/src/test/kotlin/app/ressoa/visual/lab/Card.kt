package app.ressoa.visual.lab

import org.junit.Assume.assumeTrue

/**
 * Pula o teste onde não há placa de vídeo. O processador também desenha certo, mas cem vezes mais devagar: um teste de dez segundos leva
 * sete minutos, e os que medem o tempo da placa não teriam o que medir.
 */
fun LabContext.needsCard() = assumeTrue("sem placa de vídeo, este teste demoraria demais", onCard)
