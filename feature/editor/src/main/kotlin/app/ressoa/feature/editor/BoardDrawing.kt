package app.ressoa.feature.editor

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import app.ressoa.design.Material
import app.ressoa.design.SongShape
import app.ressoa.design.noteName
import app.ressoa.theory.Drum
import app.ressoa.theory.Note
import app.ressoa.theory.Pitch
import app.ressoa.theory.Song
import kotlin.math.floor

/** As cores dos blocos prontas para o desenho: uma linha por nota, da mais fraca à mais forte. */
internal class Paints(val m: Material) {
    private val block = Array(128 * LEVELS) { i ->
        val note = m.note(i / LEVELS)
        lerp(m.plate, note, 0.60f + 0.40f * (i % LEVELS) / (LEVELS - 1))
    }
    private val edge = Array(block.size) { lerp(block[it], Color.White, if (m.isDark) 0.30f else 0.38f) }
    val lit = Array(128) { if (m.isDark) lerp(m.note(it), Color.White, 0.45f) else lerp(m.note(it), Color.Black, 0.18f) }

    val ghost = lerp(m.plate, m.resting, if (m.isDark) 0.32f else 0.28f)

    /** Fileira fora do tom da música: um pouco mais funda. */
    val outside = if (m.isDark) Color.Black.copy(alpha = 0.42f) else m.outline.copy(alpha = 0.34f)
    val beyond = if (m.isDark) Color.Black.copy(alpha = 0.45f) else m.outline.copy(alpha = 0.42f)
    val bar = if (m.isDark) lerp(m.outline, m.resting, 0.28f) else lerp(m.outline, m.resting, 0.45f)
    val beat = if (m.isDark) m.outline else m.outline.copy(alpha = 0.95f)
    val fine = m.outline.copy(alpha = if (m.isDark) 0.45f else 0.5f)
    val whiteKey = if (m.isDark) lerp(m.raised, m.grain, 0.18f) else Color(0xFFF9FAFB)
    val whiteKeyLine = if (m.isDark) Color(0xFF08090A) else m.outline
    val blackKey = if (m.isDark) Color(0xFF0A0B0C) else Color(0xFF2B3036)
    /** O nome escrito na tecla branca. No escuro ela é clareada, e a tinta de repouso sumiria nela. */
    val keyInk = if (m.isDark) lerp(m.resting, m.grain, 0.65f) else m.resting
    /** A tecla que soa. No claro as notas agudas são claras demais para o nome escrito nelas. */
    val litKey = Array(128) { if (m.isDark) m.note(it) else lerp(m.note(it), Color.Black, 0.06f) }
    val blackKeyEdge = lerp(blackKey, Color.White, 0.18f)

    fun block(pitch: Int, velocity: Int): Color = block[at(pitch, velocity)]
    fun edge(pitch: Int, velocity: Int): Color = edge[at(pitch, velocity)]

    private fun at(pitch: Int, velocity: Int) = pitch * LEVELS + (velocity * LEVELS / 128)

    private companion object {
        const val LEVELS = 8
    }
}

/** Os textos da régua, medidos uma vez por música. */
internal class RulerText(song: Song, bars: Bars, english: Boolean, measurer: TextMeasurer, number: TextStyle, name: TextStyle) {
    val bars: Array<TextLayoutResult> = Array(bars.starts.size) { measurer.measure("${it + 1}", number, maxLines = 1) }
    val sections: Array<TextLayoutResult>
    val sectionAt: IntArray
    val chords: Array<TextLayoutResult>
    val chordAt: IntArray
    val line: Int = maxOf(this.bars[0].size.height, measurer.measure("Á♯", name, maxLines = 1).size.height)

    init {
        val marks = song.sections.sortedBy { it.tick }
        sectionAt = IntArray(marks.size) { marks[it].tick }
        // Os mesmos nomes da fita, na mesma ordem. Eles não dependem das notas, que são o que custa medir.
        val named = SongShape.of(song.copy(tracks = emptyList()), english).sections
        sections = Array(marks.size) { measurer.measure(named[it].label, name, maxLines = 1) }
        val chordMarks = song.chords.sortedBy { it.tick }
        val measured = HashMap<String, TextLayoutResult>()
        chordAt = IntArray(chordMarks.size) { chordMarks[it].tick }
        chords = Array(chordMarks.size) { i ->
            val shown = chordMarks[i].chord.label(song.key, english)
            measured.getOrPut(shown) { measurer.measure(noteName(shown), number, maxLines = 1) }
        }
    }
}

/** Fileiras do tom, compassos, tempos e grade: os riscos da placa por baixo das notas. */
internal fun DrawScope.drawRollLines(view: BoardView, bars: Bars, song: Song, grid: Grid, p: Paints) {
    val scale = song.key.scale
    val highest = view.pitchAt(0f)
    for (pitch in view.low.coerceAtLeast(0)..highest) {
        val y = view.y(pitch)
        if (pitch !in scale) drawRect(p.outside, Offset(0f, y), Size(size.width, view.row))
        // Um risco por oitava, na tônica, para o olho não se perder.
        if (pitch.mod(12) == scale.tonic) drawLine(p.bar, Offset(0f, y + view.row), Offset(size.width, y + view.row), 1.dp.toPx())
    }
    drawTimeLines(view, bars, grid, p)
}

/** Um risco a cada [step] tiques dentro do compasso que vai de [start] a [end]. */
private fun DrawScope.drawEvery(view: BoardView, step: Int, start: Int, end: Int, color: Color) {
    var at = start + maxOf(1, ((view.left - start) / step).toInt()) * step
    while (at < end) {
        val x = view.x(at)
        if (x > size.width) break
        drawLine(color, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
        at += step
    }
}

private fun DrawScope.drawTimeLines(view: BoardView, bars: Bars, grid: Grid, p: Paints) {
    val thin = 1.dp.toPx()
    val closest = 7.dp.toPx()
    var bar = bars.index(view.left.toInt())
    val from = -thin
    while (bar < bars.starts.size && view.x(bars.starts[bar]) < size.width) {
        val start = bars.starts[bar]
        val end = bars.end(bar)
        val beat = bars.beat(bar)
        if (grid.ticks * view.scale >= closest) drawEvery(view, grid.ticks, start, end, p.fine)
        if (beat * view.scale >= closest) drawEvery(view, beat, start, end, p.beat)
        val x = view.x(start)
        if (x >= from) {
            drawLine(p.m.groove, Offset(x - thin, 0f), Offset(x - thin, size.height), thin)
            drawLine(p.bar, Offset(x, 0f), Offset(x, size.height), thin * 1.4f)
        }
        bar++
    }
    val end = view.x(bars.length)
    if (end < size.width) drawRect(p.beyond, Offset(maxOf(end, 0f), 0f), Size(size.width - maxOf(end, 0f), size.height))
}

/** As outras faixas, sem cor e fininhas, para escrever uma ouvindo com os olhos o que as outras fazem. */
internal fun DrawScope.drawGhosts(view: BoardView, marks: Marks, p: Paints) {
    val tall = view.row * 0.34f
    val inset = (view.row - tall) / 2
    marks.between(view.left, view.right) { i ->
        val y = view.y(marks.pitch[i])
        if (y > -view.row && y < size.height) {
            val x = view.x(marks.start[i])
            drawRect(p.ghost, Offset(x, y + inset), Size((view.x(marks.end[i]) - x - 1f).coerceAtLeast(1.5f), tall))
        }
    }
}

/** Os blocos da faixa. Cada um tem a altura da tecla dele, a cor da nota e o brilho da força. */
internal fun DrawScope.drawBlocks(view: BoardView, marks: Marks, chosen: Set<Note>, p: Paints) {
    val gap = if (view.row > 10.dp.toPx()) 1.dp.toPx() else 0.5.dp.toPx()
    val tall = view.row - gap
    val least = 3.dp.toPx()
    val round = CornerRadius(minOf(3.dp.toPx(), tall / 4))
    val detailed = tall > 9.dp.toPx()
    val light = 1.2.dp.toPx()
    val ring = Stroke(2.dp.toPx())
    val handle = 14.dp.toPx()
    val picking = chosen.isNotEmpty()
    marks.between(view.left, view.right) { i ->
        val pitch = marks.pitch[i]
        val y = view.y(pitch)
        if (y > -view.row && y < size.height) {
            // Uma nota muito maior que a tela não precisa ser desenhada inteira.
            val x = maxOf(view.x(marks.start[i]), -OFF)
            val wide = (minOf(view.x(marks.end[i]), size.width + OFF) - x - gap).coerceAtLeast(least)
            val velocity = marks.velocity[i]
            val at = Offset(x, y)
            val box = Size(wide, tall)
            if (detailed) {
                drawRoundRect(p.block(pitch, velocity), at, box, round)
                drawLine(p.edge(pitch, velocity), Offset(x + round.x, y + light / 2), Offset(x + wide - round.x, y + light / 2), light)
            } else {
                drawRect(p.block(pitch, velocity), at, box)
            }
            if (picking && marks.notes[i] in chosen) {
                drawRoundRect(p.m.grain, at, box, round, style = ring)
                if (wide > handle * 1.6f) {
                    val grip = x + wide - handle * 0.45f
                    drawLine(p.m.onNote, Offset(grip, y + tall * 0.28f), Offset(grip, y + tall * 0.72f), light * 1.3f)
                }
            }
        }
    }
}

private const val OFF = 24f

/** As notas que soam em [tick], acesas por cima das outras. */
internal fun DrawScope.drawSounding(view: BoardView, marks: Marks, tick: Double, p: Paints) {
    val round = CornerRadius(3.dp.toPx())
    val swell = 1.5.dp.toPx()
    marks.between(tick, tick + 1) { i ->
        if (marks.start[i] <= tick) {
            val y = view.y(marks.pitch[i])
            val x = maxOf(view.x(marks.start[i]), -OFF)
            val wide = (minOf(view.x(marks.end[i]), size.width + OFF) - x).coerceAtLeast(4f)
            drawRoundRect(p.lit[marks.pitch[i]], Offset(x - swell, y - swell), Size(wide + swell * 2, view.row + swell), round)
        }
    }
}

internal fun DrawScope.drawArea(view: BoardView, area: Area, m: Material) {
    val left = view.x(area.fromTick)
    val top = view.y(area.high)
    val box = Size(view.x(area.toTick) - left, view.y(area.low) + view.row - top)
    drawRect(m.grain.copy(alpha = 0.10f), Offset(left, top), box)
    drawRect(m.grain, Offset(left, top), box, style = Stroke(1.5.dp.toPx()))
}

/** O teclado de pé: cada tecla tem a altura do bloco dela. */
internal fun DrawScope.drawKeys(view: BoardView, p: Paints, names: Array<TextLayoutResult>, sounding: (Int) -> Boolean) {
    val short = size.width * 0.60f
    val thin = 1.dp.toPx()
    drawRect(p.whiteKey)
    for (pitch in view.low.coerceAtLeast(0)..view.pitchAt(0f)) {
        val y = view.y(pitch)
        val on = sounding(pitch)
        val name = names[pitch]
        if (isBlack(pitch)) {
            // Atrás da preta, duas brancas se encontram.
            drawLine(p.whiteKeyLine, Offset(short, y + view.row / 2), Offset(size.width, y + view.row / 2), thin)
            drawRect(if (on) p.litKey[pitch] else p.blackKey, Offset(0f, y), Size(short, view.row - thin / 2))
            drawLine(p.blackKeyEdge, Offset(0f, y + thin / 2), Offset(short, y + thin / 2), thin)
        } else {
            if (on) drawRect(p.litKey[pitch], Offset(0f, y), Size(size.width, view.row))
            if (!isBlack(pitch - 1)) drawLine(p.whiteKeyLine, Offset(0f, y + view.row), Offset(size.width, y + view.row), thin)
            // Com as teclas baixas só cabe o nome dos Dós, que são os que orientam.
            if (name.size.height <= view.row * 1.12f || pitch.mod(12) == 0 && name.size.height <= view.row * 2) {
                val ink = if (on) p.m.onNote else p.keyInk
                drawText(name, ink, Offset(size.width - name.size.width - 4.dp.toPx(), y + (view.row - name.size.height) / 2))
            }
        }
    }
    drawLine(p.m.groove, Offset(size.width - thin / 2, 0f), Offset(size.width - thin / 2, size.height), thin)
}

internal fun isBlack(pitch: Int): Boolean = when (pitch.mod(12)) {
    1, 3, 6, 8, 10 -> true
    else -> false
}

internal fun keyNames(english: Boolean, measurer: TextMeasurer, style: TextStyle): Array<TextLayoutResult> =
    Array(128) { measurer.measure(Pitch.name(it, english), style, maxLines = 1) }

/** A régua: seções e compassos em cima, acordes embaixo. Sem [chords], fica só a linha de cima. */
internal fun DrawScope.drawRuler(view: BoardView, bars: Bars, text: RulerText, m: Material, p: Paints, chords: Boolean = true) {
    val thin = 1.dp.toPx()
    val pad = 4.dp.toPx()
    val second = size.height - text.line - 2.dp.toPx()
    val every = barsPerNumber(view, bars, 30.dp.toPx())
    var sectionEnd = -1f
    for (i in text.sectionAt.indices) {
        val next = text.sectionAt.getOrNull(i + 1)?.let(view::x) ?: view.x(bars.length)
        val x = view.x(text.sectionAt[i])
        if (next < 0f) continue
        if (x > size.width) break
        val label = text.sections[i]
        drawLine(m.resting, Offset(x, 0f), Offset(x, size.height), thin * 1.6f)
        // O nome da seção fica à vista enquanto houver um pedaço dela na tela.
        val at = maxOf(x + pad, pad).coerceAtMost(next - label.size.width - pad)
        if (at >= x) {
            drawText(label, m.grain, Offset(at, 2.dp.toPx()))
            sectionEnd = at + label.size.width + pad
        }
        for (bar in bars.index(maxOf(text.sectionAt[i], view.left.toInt()))..bars.starts.lastIndex) {
            val place = view.x(bars.starts[bar])
            if (place > minOf(next, size.width) || text.sectionAt.getOrElse(i + 1) { Int.MAX_VALUE } <= bars.starts[bar]) break
            drawBarNumber(text, bar, place, every, sectionEnd, m, p)
        }
    }
    // Antes da primeira seção, ou sem nenhuma.
    val named = text.sectionAt.firstOrNull() ?: Int.MAX_VALUE
    for (bar in bars.index(view.left.toInt())..bars.starts.lastIndex) {
        val place = view.x(bars.starts[bar])
        if (place > size.width || bars.starts[bar] >= named) break
        drawBarNumber(text, bar, place, every, -1f, m, p)
    }
    if (chords) drawChords(view, text, second, m)
    drawLine(m.groove, Offset(0f, size.height - thin), Offset(size.width, size.height - thin), thin)
    drawLine(p.bar, Offset(0f, size.height), Offset(size.width, size.height), thin)
}

private fun DrawScope.drawChords(view: BoardView, text: RulerText, y: Float, m: Material) {
    val pad = 4.dp.toPx()
    var free = -1f
    val first = text.chordAt.binarySearch(view.left.toInt()).let { if (it >= 0) it else maxOf(-it - 2, 0) }
    for (i in first..text.chordAt.lastIndex) {
        val next = text.chordAt.getOrNull(i + 1)?.let(view::x) ?: size.width
        val x = view.x(text.chordAt[i])
        if (x > size.width) break
        val label = text.chords[i]
        val at = maxOf(x + pad, pad).coerceAtMost(next - label.size.width - pad)
        if (at < x || at < free) continue
        drawText(label, m.resting, Offset(at, y))
        free = at + label.size.width + pad
    }
}

private fun DrawScope.drawBarNumber(text: RulerText, bar: Int, x: Float, every: Int, taken: Float, m: Material, p: Paints) {
    if (x < -40.dp.toPx()) return
    drawLine(p.bar, Offset(x, size.height * 0.62f), Offset(x, size.height), 1.dp.toPx())
    val at = x + 4.dp.toPx()
    if (bar % every == 0 && at > taken) drawText(text.bars[bar], m.resting, Offset(at, 2.dp.toPx()))
}

/** De quantos em quantos compassos cabe um número. */
private fun barsPerNumber(view: BoardView, bars: Bars, room: Float): Int {
    val wide = bars.ticks(bars.index(view.left.toInt())) * view.scale
    var every = 1
    while (every < 64 && wide * every < room) every *= 2
    return every
}

/** A agulha do agora, com a ponta na régua. */
internal fun DrawScope.drawNeedle(x: Float, ruler: Float, color: Color, tip: Path) {
    if (x < -8.dp.toPx() || x > size.width + 8.dp.toPx()) return
    val half = 5.5.dp.toPx()
    drawLine(color, Offset(x, ruler), Offset(x, size.height), 2.dp.toPx())
    tip.rewind()
    tip.moveTo(x - half, ruler - half * 1.5f)
    tip.lineTo(x + half, ruler - half * 1.5f)
    tip.lineTo(x, ruler + 1.dp.toPx())
    tip.close()
    drawPath(tip, color)
}

/** A folga em cima e embaixo de um passo, menor quando a fileira é baixa. */
private fun DrawScope.stepPad(view: BoardView): Float = minOf(5.dp.toPx(), view.stepRow * 0.12f)

/** As casas dos passos: uma fileira de furos por peça, mais fundos no começo de cada tempo. */
internal fun DrawScope.drawStepHoles(view: BoardView, bars: Bars, rows: Int, grid: Grid, m: Material, p: Paints) {
    val gap = 2.dp.toPx()
    val pad = stepPad(view)
    val round = CornerRadius(3.dp.toPx())
    val light = if (m.isDark) m.outline.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.9f)
    val strong = if (m.isDark) lerp(m.panel, m.outline, 0.55f) else lerp(m.outline, m.plate, 0.05f)
    val weak = if (m.isDark) lerp(m.plate, m.panel, 0.9f) else lerp(m.outline, m.plate, 0.52f)
    val firstRow = floor(view.down / view.stepRow).toInt()
    for (row in firstRow until rows) {
        val y = row * view.stepRow - view.down
        if (y > size.height) break
        if (row > 0) drawLine(p.fine, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
    }
    forEachStep(view, bars, grid) { from, to, onBeat, _ ->
        val x = view.x(from) + gap / 2
        val wide = (view.x(to) - view.x(from) - gap).coerceAtLeast(1f)
        for (row in firstRow until rows) {
            val y = row * view.stepRow - view.down
            if (y > size.height) break
            val at = Offset(x, y + pad)
            val box = Size(wide, view.stepRow - pad * 2)
            drawRoundRect(light, at.copy(y = at.y + 1.dp.toPx()), box, round)
            drawRoundRect(if (onBeat) strong else weak, at, box, round)
        }
    }
    val thin = 1.dp.toPx()
    val bottom = minOf(rows * view.stepRow - view.down, size.height)
    for (bar in bars.index(view.left.toInt())..bars.starts.lastIndex) {
        val x = view.x(bars.starts[bar])
        if (x > size.width) break
        if (x >= 0) drawLine(p.m.resting, Offset(x, 0f), Offset(x, bottom), thin)
    }
    val end = view.x(bars.length)
    if (end < size.width) drawRect(p.beyond, Offset(maxOf(end, 0f), 0f), Size(size.width - maxOf(end, 0f), bottom))
}

/** Cada passo à vista: onde começa, onde acaba, se abre um tempo e o número dele no compasso. */
internal inline fun DrawScope.forEachStep(
    view: BoardView, bars: Bars, grid: Grid, each: (from: Int, to: Int, onBeat: Boolean, column: Int) -> Unit
) {
    var bar = bars.index(view.left.toInt())
    while (bar < bars.starts.size && view.x(bars.starts[bar]) < size.width) {
        val start = bars.starts[bar]
        val end = bars.end(bar)
        var column = ((view.left - start) / grid.ticks).toInt().coerceAtLeast(0)
        while (start + column * grid.ticks < end) {
            val from = start + column * grid.ticks
            if (view.x(from) > size.width) break
            each(from, minOf(from + grid.ticks, end), (from - start) % bars.beat(bar) == 0, column)
            column++
        }
        bar++
    }
}

/** As batidas: um pino em cada furo, da altura da força. Duas batidas no mesmo passo dividem a casa. */
internal fun DrawScope.drawHits(view: BoardView, bars: Bars, rows: List<Drum>, marks: Marks, grid: Grid, m: Material) {
    val pad = stepPad(view)
    val room = view.stepRow - pad * 2
    val round = CornerRadius(3.dp.toPx())
    val body = if (m.isDark) lerp(m.raised, m.grain, 0.72f) else lerp(m.grain, m.resting, 0.25f)
    val shine = lerp(body, Color.White, if (m.isDark) 0.55f else 0.25f)
    val light = 1.4.dp.toPx()
    marks.between(view.left - grid.ticks, view.right) { i ->
        forHit(view, bars, rows, marks, grid, i) { x, y, wide ->
            val tall = room * (0.22f + 0.78f * marks.velocity[i] / 127f)
            val top = y + pad + room - tall
            drawRoundRect(body, Offset(x, top), Size(wide, tall), round)
            if (wide > round.x * 2) drawLine(
                shine, Offset(x + round.x, top + light / 2), Offset(x + wide - round.x, top + light / 2), light
            )
        }
    }
}

/** A batida que soa em [tick] enche a casa inteira, seja qual for a força. */
internal fun DrawScope.drawStruck(view: BoardView, bars: Bars, rows: List<Drum>, marks: Marks, grid: Grid, tick: Double, m: Material) {
    val pad = stepPad(view) * 0.8f
    marks.between(tick - STRIKE, tick + 1) { i ->
        if (marks.start[i] <= tick && tick < marks.start[i] + STRIKE) {
            forHit(view, bars, rows, marks, grid, i) { x, y, wide ->
                drawRoundRect(
                    m.grain, Offset(x - 1.dp.toPx(), y + pad), Size(wide + 2.dp.toPx(), view.stepRow - pad * 2), CornerRadius(3.dp.toPx())
                )
            }
        }
    }
}

/** Tiques em que uma batida fica acesa. */
internal const val STRIKE = Song.PPQ / 4

/** O lugar da batida [i], se ela aparece. A próxima batida da mesma peça, se cair na mesma casa, fica com o resto dela. */
private inline fun DrawScope.forHit(
    view: BoardView, bars: Bars, rows: List<Drum>, marks: Marks, grid: Grid, i: Int, each: (x: Float, y: Float, wide: Float) -> Unit
) {
    val row = rows.indexOfFirst { it.midi == marks.pitch[i] }
    val y = row * view.stepRow - view.down
    if (row < 0 || y < -view.stepRow || y > size.height) return
    val start = marks.start[i]
    var to = minOf(bars.floor(start, grid) + grid.ticks, bars.end(bars.index(start)))
    var next = i + 1
    while (next < marks.size && marks.start[next] < to) {
        if (marks.pitch[next] == marks.pitch[i] && marks.start[next] > start) to = marks.start[next]
        next++
    }
    val gap = 2.dp.toPx()
    val x = view.x(start) + gap / 2
    each(x, y, (view.x(to) - view.x(start) - gap).coerceAtLeast(1.5.dp.toPx()))
}

/** A coluna das peças: o desenho de cada uma, visto de cima, e o nome. Em fileiras baixas só cabe o desenho; o toque diz o nome. */
internal fun DrawScope.drawPieces(
    view: BoardView, rows: List<Drum>, names: List<TextLayoutResult>, m: Material, struck: (Drum) -> Boolean
) {
    val glyph = minOf(22.dp.toPx(), view.stepRow * 0.8f)
    clipRect {
        rows.forEachIndexed { row, drum ->
            val y = row * view.stepRow - view.down
            if (y > -view.stepRow && y < size.height) {
                val name = names[row]
                val named = glyph + name.size.height < view.stepRow
                val block = if (named) glyph + 1.dp.toPx() + name.size.height else glyph
                val top = y + (view.stepRow - block) / 2
                drawDrum(drum, Offset(size.width / 2, top + glyph / 2), glyph, if (struck(drum)) m.grain else m.resting)
                if (named) drawText(
                    name, if (struck(drum)) m.grain else m.resting, Offset((size.width - name.size.width) / 2, top + glyph + 1.dp.toPx())
                )
                if (row > 0) drawLine(m.outline.copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
        }
    }
    drawLine(m.groove, Offset(size.width, 0f), Offset(size.width, size.height), 2.dp.toPx())
}
