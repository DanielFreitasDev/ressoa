package app.ressoa.feature.editor

import android.graphics.RenderNode
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import app.ressoa.design.Material
import app.ressoa.feature.editor.Bench.Companion.FIRST_LIGHT
import app.ressoa.songs.SongCatalog
import app.ressoa.theory.Role
import app.ressoa.visual.StageTheme
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.test.assertTrue

/**
 * Quanto a tela gasta para desenhar um quadro da placa enquanto ela rola, em uma música do catálogo com mais de cinco mil notas em
 * mais de três minutos. É a parte que roda na linha da interface: gravar os comandos que a placa de vídeo executa.
 */
@RunWith(RobolectricTestRunner::class)
class BoardDrawTimeTest {
    private val song = runBlocking { SongCatalog { File("../../songs/src/main/assets", it).inputStream() }.load(FIRST_LIGHT) }
    private val density = Density(3f)
    private val size = Size(1_080f, 1_500f)
    private val bars = Bars(song)
    private val marks = song.tracks.map { Marks(it.notes) }
    private val material = Material(StageTheme.DARK)
    private val paints = Paints(material)
    private val text = RulerText(
        song, bars, false, TextMeasurer(
            createFontFamilyResolver(ApplicationProvider.getApplicationContext()), density, LayoutDirection.Ltr, 0
        ),
        TextStyle(fontSize = 11.sp), TextStyle(fontSize = 12.sp),
    )
    private val node = RenderNode("placa")

    private fun view(zoom: Float) = BoardView().apply {
        resize(size.width, size.height, density.density, bars.ticks(0))
        bound(bars.starts.last(), 0)
        center(48..72)
        zoomTime(zoom, 0f)
        zoomPitch(zoom.coerceAtLeast(0.4f), 0f)
    }

    /** O tempo do meio, em milissegundos, de gravar um quadro enquanto a placa atravessa a música. */
    private fun median(view: BoardView, draw: DrawScope.() -> Unit): Double {
        val scope = CanvasDrawScope()
        val times = LongArray(FRAMES * 2) { frame ->
            view.moveTo(song.lengthTicks.toDouble() * (frame % FRAMES) / FRAMES)
            val began = System.nanoTime()
            val canvas = node.beginRecording(size.width.toInt(), size.height.toInt())
            scope.draw(density, LayoutDirection.Ltr, Canvas(canvas), size, draw)
            node.endRecording()
            System.nanoTime() - began
        }
        // A primeira volta só esquenta a máquina virtual.
        return times.drop(FRAMES).sorted()[FRAMES / 2] / 1e6
    }

    @Test
    fun `quadro com cinco mil notas cabe em cento e vinte por segundo`() {
        val notes = song.tracks.sumOf { it.notes.size }
        assertTrue(notes > 5_000 && song.seconds > 180, "$notes notas em ${song.seconds} s")
        val busiest = song.tracks.indices.filter { song.tracks[it].role != Role.DRUMS }.maxBy { song.tracks[it].notes.size }
        for ((name, zoom) in listOf("de perto" to 1f, "de longe" to 0.01f)) {
            val view = view(zoom)
            val took = median(view) {
                drawRollLines(view, bars, song, Grid.SIXTEENTH, paints)
                for (i in marks.indices) if (i != busiest) drawGhosts(view, marks[i], paints)
                drawBlocks(view, marks[busiest], emptySet(), paints)
                drawRuler(view, bars, text, material, paints)
            }
            val shown = marks.sumOf { track -> var n = 0; track.between(view.left, view.right) { n++ }; n }
            println("desenho $name: %.3f ms por quadro, $notes notas na música, $shown no último quadro".format(took))
            assertTrue(took < FRAME_MILLIS, "$name levou $took ms")
        }
    }

    private companion object {
        const val FRAMES = 200
        const val FRAME_MILLIS = 1_000 / 120.0
    }
}
