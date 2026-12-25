package app.ressoa.design

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.SectionMark
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * A forma de uma música inteira: onde cada compasso começa, o quanto ela é cheia em cada risco da fita e onde as seções trocam. Tudo
 * de 0 a 1. Os riscos ficam em [lines]: um por compasso ou, em uma música de poucos compassos, mais de um.
 */
@Immutable
class SongShape(val bars: FloatArray, val fullness: FloatArray, val sections: List<Section>, val lines: FloatArray = bars) {
    /** Um trecho da música. [names] vai do nome inteiro ao mais curto que ainda se entende. */
    @Immutable
    class Section(val names: List<String>, val from: Float, val to: Float) {
        val label: String get() = names.first()
    }

    /** O compasso, contado do zero, em que [at] cai. */
    fun barAt(at: Float): Int = bars.indexOfLast { it <= at + 1e-4f }.coerceAtLeast(0)

    /** O começo de compasso mais perto de [at]. */
    fun nearestBar(at: Float): Float = bars.minByOrNull { abs(it - at) } ?: at

    /** O começo de compasso onde fica quem anda [by] a partir de [from]. Com compassos compridos, é o vizinho, e nunca o mesmo lugar. */
    fun step(from: Float, by: Float): Float {
        val near = nearestBar((from + by).coerceIn(0f, 1f))
        if ((near - from) * by.sign >= abs(by) / 2) return near
        return if (by > 0) bars.firstOrNull { it > from + 1e-4f } ?: from else bars.lastOrNull { it < from + by / 2 } ?: 0f
    }

    companion object {
        /** A fita de quando a música ainda está abrindo: só o sulco, sem compasso nenhum. */
        val NONE = SongShape(FloatArray(1), FloatArray(1), emptyList())

        /** Com menos riscos que isto, a fita não desenha a música. */
        private const val FEW = 24

        fun of(song: Song, english: Boolean = false): SongShape {
            val map = TempoMap(song)
            val total = map.seconds(song.lengthTicks).coerceAtLeast(0.001)
            fun part(tick: Int) = (map.seconds(tick) / total).toFloat().coerceIn(0f, 1f)
            // Mesmo sem nada para tocar, a fita tem um compasso: o toque e as setas contam com ele.
            val starts = map.barStarts(song.lengthTicks).ifEmpty { listOf(0) }
            // Poucos compassos se dividem pelas batidas.
            val beats = generateSequence(song.meters.firstOrNull()?.beats ?: 4) { it * 2 }
            val split = if (starts.size >= FEW) 1 else beats.first { it * starts.size >= FEW }
            val lines = starts.flatMapIndexed { i, from ->
                val length = (starts.getOrNull(i + 1) ?: song.lengthTicks) - from
                List(split) { from + length * it / split }
            }
            // Cheio é ter muita nota forte ao mesmo tempo: soma a força de cada nota pelo tempo que ela ocupa cada risco.
            val weight = FloatArray(lines.size)
            for (track in song.tracks) for (note in track.notes) {
                val end = note.start + if (track.role == Role.DRUMS) Song.PPQ / 4 else note.length
                var i = lines.binarySearch(note.start).let { if (it >= 0) it else -it - 2 }.coerceIn(lines.indices)
                while (i < lines.size && lines[i] < end) {
                    val ticks = minOf(end, lines.getOrNull(i + 1) ?: song.lengthTicks) - maxOf(note.start, lines[i])
                    weight[i++] += note.velocity / 127f * sqrt(ticks.coerceAtLeast(0).toFloat() / Song.PPQ)
                }
            }
            val top = weight.maxOrNull()?.takeIf { it > 0 } ?: 1f
            val marks = song.sections.sortedBy { it.tick }
            return SongShape(
                FloatArray(starts.size) { part(starts[it]) },
                FloatArray(lines.size) { sqrt(weight[it] / top) },
                marks.mapIndexed { i, mark ->
                    val end = marks.getOrNull(i + 1)?.let { part(it.tick) } ?: 1f
                    Section(sectionNames(mark, english), part(mark.tick), end)
                },
                FloatArray(lines.size) { part(lines[it]) },
            )
        }
    }
}

/**
 * Os nomes da seção quando a música não traz um próprio, que é sempre em português: o de sempre e, se houver, um mais curto.
 *
 * Só música de pista tem "drop". Em uma que dá nome às próprias partes ([told]), como o Clair de Lune, o ponto alto é o auge.
 */
private fun SectionKind.titles(english: Boolean, told: Boolean): List<String> = when (this) {
    SectionKind.INTRO -> listOf("Intro")
    SectionKind.A -> if (english) listOf("Theme", "Tune") else listOf("Tema")
    SectionKind.B -> if (english) listOf("Part 2") else listOf("Parte 2", "Meio")
    SectionKind.C -> if (english) listOf("Part 3") else listOf("Parte 3", "Meio")
    SectionKind.BRIDGE -> listOf(if (english) "Bridge" else "Ponte")
    SectionKind.BUILD -> if (english) listOf("Build", "Rise") else listOf("Subida", "Sobe")
    SectionKind.DROP -> listOf(if (!told) "Drop" else if (english) "Peak" else "Auge")
    SectionKind.BREAK -> if (english) listOf("Break", "Rest") else listOf("Pausa")
    SectionKind.OUTRO -> if (english) listOf("Ending", "End") else listOf("Final", "Fim")
}

/** Do nome que veio com a música ao mais curto: "Tema com a orquestra", "Tema". */
internal fun sectionNames(mark: SectionMark, english: Boolean): List<String> {
    // "A" e "A'" são letras de análise musical, que pouca gente lê.
    val told = mark.label.isNotBlank() && !LETTERS.matches(mark.label)
    val kind = mark.kind.titles(english, told)
    if (english || !told) return kind
    val head = mark.label.substringBefore(',').substringBefore(':').takeIf { ' ' in it }
    val words = mark.label.lowercase().split(' ', ',', ':', '!').toSet()
    val gist = GISTS.firstOrNull { it in words }?.replaceFirstChar(Char::uppercase)
    return (listOfNotNull(mark.label, head, gist) + kind).fold(emptyList()) { kept, name ->
        if (kept.isEmpty() || name.length < kept.last().length) kept + name else kept
    }
}

private val LETTERS = Regex("[A-Z]'*")

/** Palavras que sozinhas já dizem que parte é, da mais útil para a menos. */
private val GISTS = listOf(
    "refrão", "estrofe", "tema", "trio", "coda", "resposta", "episódio", "cadência", "fanfarra", "motivo", "solo", "coro", "chamada",
    "orquestra", "banda", "marcha", "valsa", "galope", "cortejo", "canto", "volta", "eco", "palmas", "cordas", "metais", "sopros",
    "sinos", "harpa", "piano", "órgão", "cravo", "violino", "violinos", "violoncelo", "viola", "violas", "violão", "flauta", "oboé",
    "clarinete", "trompa", "trompas", "trompete", "sanfona", "rabeca", "tambores", "todos",
)

/** O nome mais completo que cabe no trecho de cada seção em uma fita de [width] pixels, ou nulo se nem o mais curto couber. */
fun SongShape.fittingNames(
    text: TextMeasurer, width: Float, spare: Float, cuts: List<TextStyle> = RessoaType.tinyCuts,
): List<TextLayoutResult?> = sections.map { section ->
    val room = (section.to - section.from) * width - spare
    // A letra estreita só entra quando a normal não cabe.
    section.names.firstNotNullOfOrNull { name ->
        cuts.firstNotNullOfOrNull { cut -> text.measure(name, cut, maxLines = 1).takeIf { it.size.width <= room } }
    }
}

/**
 * A fita da música: riscos da altura do que toca em cada ponto, com as seções marcadas e a agulha do agora. Tocar ou arrastar leva a
 * música para aquele ponto, encaixando no compasso.
 *
 * Com [loop], o trecho repetido fica entre dois limites, que [onLoop] deixa arrastar. [timeText] diz por extenso um ponto da fita.
 */
@Composable
fun Ribbon(
    shape: SongShape,
    position: () -> Float,
    onSeek: (Float) -> Unit,
    accent: () -> Color,
    description: String,
    timeText: (place: Float) -> String,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    loop: ClosedFloatingPointRange<Float>? = null,
    onLoop: ((ClosedFloatingPointRange<Float>) -> Unit)? = null,
) {
    val m = Ressoa.material
    val haptic = LocalHapticFeedback.current
    val text = rememberTextMeasurer()
    // Com a letra do Android no máximo, os nomes não podem tomar a altura dos riscos.
    val cuts = RessoaType.tinyCuts.map { it.upTo(15.dp) }
    val style = cuts.first()
    val seek by rememberUpdatedState(onSeek)
    val reloop by rememberUpdatedState(onLoop)
    val range by rememberUpdatedState(loop)
    val current = remember { floatArrayOf(-1f) }

    fun tick(bar: Float) {
        if (bar != current[0]) haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        current[0] = bar
    }

    Spacer(
        modifier
            .fillMaxWidth()
            .height(height)
            .movingPlace(description, position, timeText) { from, by -> shape.step(from, by).also { if (it != from) onSeek(it) } }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val at = shape.barAt(position())
                when (event.key) {
                    Key.DirectionRight -> onSeek(shape.bars[(at + 1).coerceAtMost(shape.bars.lastIndex)])
                    Key.DirectionLeft -> onSeek(shape.bars[(at - 1).coerceAtLeast(0)])
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusable()
            .pointerInput(shape) {
                fun at(x: Float) = (x / size.width).coerceIn(0f, 1f)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val held = range
                    val change = reloop
                    val reach = 24.dp.toPx() / size.width
                    val x = at(down.position.x)
                    if (held != null && change != null && minOf(abs(x - held.start), abs(x - held.endInclusive)) < reach) {
                        // Pegou uma das pontas do trecho: ela anda de compasso em compasso e não cruza a outra.
                        val first = abs(x - held.start) <= abs(x - held.endInclusive)
                        horizontalDrag(down.id) {
                            it.consume()
                            val bar = shape.nearestBar(at(it.position.x))
                            val now = range ?: held
                            val next = if (first) bar..now.endInclusive else now.start..bar
                            if (next.start < next.endInclusive) {
                                tick(bar)
                                change(next)
                            }
                        }
                    } else {
                        shape.nearestBar(x).let { tick(it); seek(it) }
                        horizontalDrag(down.id) { drag ->
                            drag.consume()
                            shape.nearestBar(at(drag.position.x)).let { if (it != current[0]) { tick(it); seek(it) } }
                        }
                    }
                    current[0] = -1f
                }
            }
            .drawWithCache {
                val labels = shape.fittingNames(text, size.width, 4.dp.toPx(), cuts)
                // A seção que está tocando sempre diz o nome, o mais completo que não tome a fita toda.
                val spoken = shape.sections.map { section ->
                    section.names.map { text.measure(it, style, maxLines = 1) }
                        .let { all -> all.firstOrNull { it.size.width <= size.width * 0.4f } ?: all.last() }
                }
                // A altura não depende de quais nomes couberam: a fita não muda de tamanho de uma música para outra.
                val under = if (shape.sections.isEmpty()) 0f else text.measure("A", style, maxLines = 1).size.height + 2.dp.toPx()
                val bottom = size.height - under
                val tall = bottom - 6.dp.toPx()
                val step = size.width / shape.lines.size
                val thick = (step * 0.42f).coerceIn(1.dp.toPx(), 4.dp.toPx())
                val fine = 1.dp.toPx()
                onDrawBehind {
                    val now = position().coerceIn(0f, 1f)
                    val color = accent()
                    val inside = loop
                    engravedLine(m, bottom + fine)
                    if (inside != null) {
                        drawRect(
                            color.copy(alpha = 0.12f), Offset(inside.start * size.width, 0f),
                            Size((inside.endInclusive - inside.start) * size.width, bottom),
                        )
                    }
                    if (shape !== SongShape.NONE) {
                        shape.lines.forEachIndexed { i, from ->
                            val x = from * size.width + step / 2
                            val h = maxOf(tall * shape.fullness[i], fine * 2)
                            drawLine(if (from <= now) color else m.outline, Offset(x, bottom - fine), Offset(x, bottom - h), thick)
                        }
                    }
                    val here = shape.sections.indexOfLast { now >= it.from }
                    val said = spoken.getOrNull(here)
                    val from = if (said == null) {
                        0f
                    } else {
                        (shape.sections[here].from * size.width + 3.dp.toPx()).coerceAtMost(size.width - said.size.width)
                    }
                    if (said != null) drawText(said, m.grain, Offset(from, bottom + 2.dp.toPx()))
                    shape.sections.forEachIndexed { i, section ->
                        val x = section.from * size.width
                        if (i > 0) drawLine(m.resting, Offset(x, bottom - 8.dp.toPx()), Offset(x, bottom + 3.dp.toPx()), fine)
                        val label = labels[i]?.takeIf { i != here } ?: return@forEachIndexed
                        val at = x + 3.dp.toPx()
                        val covered = said != null && at < from + said.size.width + 4.dp.toPx() &&
                            at + label.size.width + 4.dp.toPx() > from
                        if (!covered) drawText(label, m.resting, Offset(at, bottom + 2.dp.toPx()))
                    }
                    if (inside != null) {
                        for (edge in listOf(inside.start, inside.endInclusive)) {
                            val x = (edge * size.width).coerceIn(2.dp.toPx(), size.width - 2.dp.toPx())
                            drawRoundRect(color, Offset(x - 2.dp.toPx(), 0f), Size(4.dp.toPx(), bottom), CornerRadius(2.dp.toPx()))
                        }
                    }
                    val x = (now * size.width).coerceIn(fine, size.width - fine)
                    drawLine(m.grain, Offset(x, 0f), Offset(x, bottom), 2.dp.toPx(), StrokeCap.Round)
                }
            },
    )
}
