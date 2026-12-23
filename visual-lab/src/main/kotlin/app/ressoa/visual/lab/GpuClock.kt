package app.ressoa.visual.lab

import org.lwjgl.opengles.EXTDisjointTimerQuery
import org.lwjgl.opengles.GLES
import org.lwjgl.opengles.GLES20
import org.lwjgl.opengles.GLES30

/**
 * Tempo de cada quadro medido dentro da placa de vídeo.
 *
 * O relógio do computador contaria também a espera por processador, que numa máquina ocupada passa do próprio desenho.
 */
class GpuClock : AutoCloseable {
    private val spent = ArrayList<Double>()
    private val onGpu = GLES.getCapabilities().GL_EXT_disjoint_timer_query
    private val query = if (onGpu) EXTDisjointTimerQuery.glGenQueriesEXT() else 0

    fun measure(draw: () -> Unit) {
        val start = System.nanoTime()
        if (onGpu) EXTDisjointTimerQuery.glBeginQueryEXT(EXTDisjointTimerQuery.GL_TIME_ELAPSED_EXT, query)
        draw()
        if (onGpu) EXTDisjointTimerQuery.glEndQueryEXT(EXTDisjointTimerQuery.GL_TIME_ELAPSED_EXT)
        GLES20.glFinish()
        val nanos = if (onGpu) {
            EXTDisjointTimerQuery.glGetQueryObjectui64EXT(query, GLES30.GL_QUERY_RESULT)
        } else {
            System.nanoTime() - start
        }
        spent += nanos / 1e6
    }

    /** Em milissegundos e em ordem. O começo compila shaders; o que interessa é o ritmo depois dele. */
    private val steady get() = spent.drop(minOf(30, spent.size / 2)).sorted()

    val median: Double get() = steady.let { it[it.size / 2] }

    fun summary(): String {
        val steady = steady
        val where = if (onGpu) "na GPU" else "no relógio do computador"
        return "${spent.size} quadros; $where, mediana ${"%.2f".format(steady[steady.size / 2])} ms e " +
            "95% abaixo de ${"%.2f".format(steady[steady.size * 95 / 100])} ms"
    }

    override fun close() {
        if (onGpu) EXTDisjointTimerQuery.glDeleteQueriesEXT(query)
    }
}
