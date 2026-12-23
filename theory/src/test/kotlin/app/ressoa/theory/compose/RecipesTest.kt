package app.ressoa.theory.compose

import app.ressoa.theory.ScaleKind
import app.ressoa.theory.Timbres
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Confere as receitas dos estilos: erro de digitação numa levada ou numa progressão aparece aqui. */
class RecipesTest {
    @Test
    fun `são 48 estilos com nomes e receitas próprias`() {
        assertEquals(18, Styles.songs.size)
        assertEquals(30, ClubStyles.all.size)
        assertEquals(48, Styles.all.size)
        assertEquals(48, Styles.all.map { it.id }.distinct().size)
        assertEquals(48, Styles.all.map { it.feels }.distinct().size)
        Styles.all.forEach { assertEquals(it, Styles[it.id]) }
    }

    @Test
    fun `toda pergunta para na dominante e toda resposta volta à tônica`() {
        for (style in Styles.all) for (mode in style.modes) {
            val book = mode.harmony
            (book.a + book.b).forEach { period ->
                val question = Roman.phrase(period.question, 0)
                val answer = Roman.phrase(period.answer, 0)
                assertEquals(4, question.size, period.question)
                assertEquals(4, answer.size, period.answer)
                assertEquals(HarmonicFunction.DOMINANT, HarmonicFunction.of(question.last().last(), 0), "${style.id}: ${period.question}")
                assertCloses(answer.flatten(), "${style.id}: ${period.answer}")
            }
            book.outro.forEach { assertCloses(Roman.phrase(it, 0).flatten(), "${style.id}: $it") }
        }
    }

    private fun assertCloses(chords: List<app.ressoa.theory.Chord>, where: String) {
        assertEquals(
            listOf(HarmonicFunction.DOMINANT, HarmonicFunction.TONIC), chords.takeLast(2).map { HarmonicFunction.of(it, 0) }, where,
        )
    }

    @Test
    fun `ritmos, levadas e baixos cabem na célula do estilo`() {
        for (style in Styles.all) {
            val cell = style.cellTicks
            val book = style.rhythms
            (book.motifs + book.links + book.half + book.full).forEach { assertTrue(Grid.parse(it, cell).isNotEmpty(), it) }
            book.motifs.forEach { assertTrue(Grid.parse(it, cell).size >= 3, "motivo curto demais em ${style.id}: $it") }
            style.feels.forEach { feel ->
                feel.bass.flatMap { it.split('|') }.forEach { assertTrue(Grid.parse(it, cell).isNotEmpty(), "${style.id}: $it") }
                feel.groove?.run { lines + light + fill + extra }.orEmpty().forEach { (drum, text) ->
                    // Uma peça pode calar numa das células, mas não em todas.
                    assertTrue(text.split('|').flatMap { Grid.parse(it, cell) }.isNotEmpty(), "$drum: $text")
                }
            }
            style.layers.map { it.part }.filterIsInstance<Part.Comp>().flatMap { it.patterns }
                .forEach { text -> text.split('|').forEach { Grid.parse(it, cell) } }
        }
    }

    @Test
    fun `os timbres existem`() {
        for (style in Styles.all) for (layer in style.layers) for (id in layer.timbres) {
            if (layer.part != Part.Drums) assertNotNull(Timbres[id], "${style.id}: $id") else assertNotNull(app.ressoa.theory.Kit.byId(id))
        }
    }

    @Test
    fun `numerais romanos viram acordes`() {
        assertEquals("Lám7(9)", Roman.chord("ii9", 7).label())
        assertEquals("Sol7/Si", Roman.chord("V7/3", 0).label())
        assertEquals("Fá/Dó", Roman.chord("IV/1", 0).label())
        assertEquals("Fá♯°7", Roman.chord("#iv°7", 0).label())
    }

    @Test
    fun `a escala local troca o grau que o acorde altera`() {
        val overDominant = LocalScale.of(9, ScaleKind.NATURAL_MINOR, Roman.chord("V7", 9))
        assertTrue(8 in overDominant && 7 !in overDominant && 9 in overDominant)
        val overMinorFour = LocalScale.of(0, ScaleKind.MAJOR, Roman.chord("iv", 0))
        assertTrue(8 in overMinorFour && 9 !in overMinorFour && 7 in overMinorFour)
    }
}
