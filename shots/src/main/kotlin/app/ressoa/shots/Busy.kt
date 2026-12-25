package app.ressoa.shots

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlin.coroutines.ContinuationInterceptor

/**
 * Alguma tarefa daqui está em uma das [threads] de fundo. O relógio do teste anda sozinho: quem não espera por elas deixa a pressa do
 * computador decidir em que quadro o resultado chega à tela.
 */
fun Job.isBusyOn(vararg threads: CoroutineDispatcher): Boolean = hasTaskOn(threads) || isDelivering()

private fun Job.hasTaskOn(threads: Array<out CoroutineDispatcher>): Boolean = children.any { task ->
    (task as? CoroutineScope)?.coroutineContext?.get(ContinuationInterceptor) in threads || task.hasTaskOn(threads)
}

/**
 * Quem termina uma conta sai da lista de tarefas um instante antes de entregar o resultado. Com o computador cheio, a thread pode parar bem
 * ali: enquanto uma delas corre, o resultado ainda pode não ter chegado.
 */
private fun isDelivering(): Boolean {
    val all = generateSequence(Thread.currentThread().threadGroup) { it.parent }.last()
    val threads = arrayOfNulls<Thread>(all.activeCount() + 64)
    all.enumerate(threads)
    return threads.any { it?.state == Thread.State.RUNNABLE && it.name.startsWith("DefaultDispatcher-worker") }
}
