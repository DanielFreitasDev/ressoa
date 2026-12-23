package app.ressoa.feature.play

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.lang.management.ManagementFactory

/** Quanto custa um quadro com a cena cheia: mover a matéria e montar a malha, que é o que a thread da tela faz a cada quadro. */
@RunWith(RobolectricTestRunner::class)
class FrameTimeTest {
    /** Conta só o trabalho desta thread: o relógio de parede somaria o que os outros programas do computador fazem no meio. */
    private val clock = ManagementFactory.getThreadMXBean()

    @Test
    fun `com a cena cheia, o quadro cabe em 120 por segundo`() {
        val report = StringBuilder()
        var worst = 0.0
        var crowded = 0
        for (place in Place.entries) {
            val rig = Rig(576f, 1248f)
            rig.open(place)
            val state = rig.state
            val top = state.arc.bottom
            val dice = Dice(3)
            val times = ArrayList<Long>()
            var most = 0
            repeat(900) { k ->
                val f = k / 6 % FINGERS
                if (k % 6 == 0) {
                    state.up(f.toLong())
                    state.down(f.toLong(), rig.width * dice.next(), top + (rig.height - top) * dice.next())
                }
                val start = clock.currentThreadCpuTime
                state.step(1f / 120)
                state.mesh.clear()
                state.world.fill(state.mesh)
                times += clock.currentThreadCpuTime - start
                most = maxOf(most, state.mesh.count)
                // O motor anda junto para a fila de comandos não encher.
                rig.engine.render(400)
            }
            // Os primeiros quadros ainda rodam sem compilar.
            val settled = times.drop(300).sorted()
            val typical = settled[settled.size / 2] / 1e6
            val slow = settled[settled.size * 95 / 100] / 1e6
            report.append("$place: típico ${"%.2f".format(typical)} ms, 95%% ${"%.2f".format(slow)} ms, $most grãos\n".replace("%%", "%"))
            worst = maxOf(worst, typical)
            crowded = maxOf(crowded, most)
        }
        println(report)
        assertTrue("a malha encheu:\n$report", crowded < GrainMesh.MAX)
        // Um celular é umas três vezes mais lento que este computador, e o quadro de 120 por segundo tem 8,3 ms.
        assertTrue("caro demais:\n$report", worst < 2.7)
    }
}
