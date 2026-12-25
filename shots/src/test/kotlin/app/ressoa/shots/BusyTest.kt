package app.ressoa.shots

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.junit.Test
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.test.assertEquals

class BusyTest {
    /** A captura da medição da Caixinha saía um passo adiantada: o relógio do teste seguia antes de a curva chegar. */
    @Test
    fun `quem ainda nao entregou o resultado segue ocupado`() {
        val queue = ConcurrentLinkedQueue<Runnable>()
        val screen = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                queue += block
            }
        }
        val scope = CoroutineScope(screen + Job())
        var late = 0
        repeat(20_000) {
            val task = scope.launch { withContext(Dispatchers.Default) {} }
            queue.remove().run()
            while (scope.coroutineContext.job.isBusyOn(Dispatchers.Default)) Thread.onSpinWait()
            // Às vezes a conta acaba antes de a tarefa parar para esperar por ela, e não há o que entregar.
            if (task.isCompleted) return@repeat
            if (queue.isEmpty()) late++
            while (queue.isEmpty()) Thread.onSpinWait()
            queue.remove().run()
        }
        assertEquals(0, late, "vezes em que o resultado ainda estava a caminho")
    }
}
