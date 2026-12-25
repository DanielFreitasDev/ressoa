package app.ressoa.shots

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.assertTrue

/**
 * Cancela tudo o que corre neste escopo e só volta depois de parar de verdade. É nesse fim que as preferências largam o arquivo delas:
 * quem abre outro app de mentira antes disso põe os dois em briga, e o erro estoura no teste seguinte, que não tem nada com isso.
 *
 * Vale também para o motor: feche-o só depois daqui. Uma corrotina cancelada ainda solta a música ou o arquivo que era dela, e, atrasada,
 * ela mandaria isso ao motor do teste seguinte, que costuma nascer no mesmo endereço de memória.
 */
fun CoroutineScope.stopAll() {
    val stopped = AtomicBoolean()
    // Registrado por último, só é avisado depois de as preferências terem largado o arquivo. O `isCompleted` chega antes.
    coroutineContext.job.invokeOnCompletion { stopped.set(true) }
    cancel()
    val limit = System.nanoTime() + 30_000_000_000
    while (!stopped.get()) {
        assertTrue(System.nanoTime() < limit, "o que corria neste escopo não parou")
        Thread.sleep(2)
        ShadowLooper.idleMainLooper()
    }
}
