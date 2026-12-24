package app.ressoa.shots

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlin.coroutines.ContinuationInterceptor

/**
 * Alguma tarefa daqui está em uma das [threads] de fundo. O relógio do teste anda sozinho: quem não espera por elas deixa a pressa do
 * computador decidir em que quadro o resultado chega à tela.
 */
fun Job.isBusyOn(vararg threads: CoroutineDispatcher): Boolean = children.any { task ->
    (task as? CoroutineScope)?.coroutineContext?.get(ContinuationInterceptor) in threads || task.isBusyOn(*threads)
}
