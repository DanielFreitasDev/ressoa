package app.ressoa.visual

import app.ressoa.engine.SongCompiler
import app.ressoa.engine.SongScore
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A placa de vídeo reserva lugar para um número certo de estrelas e de fios. O "Inverno", com um fio a mais, fechava o app. */
class StarMapTest {
    private fun score(pitches: List<Int>): SongScore {
        val notes = pitches.mapIndexed { i, pitch -> Note(i * 240, 200, pitch, 90) }
        val song = Song(id = "teste", title = "Teste", lengthTicks = pitches.size * 240, tracks = listOf(Track(Role.MELODY, "sine", notes)))
        return SongCompiler.compile(song).score
    }

    private fun check(name: String, score: SongScore): StarMap {
        val stars = StarMap(score)
        assertTrue(stars.size <= StarMap.STARS, "$name: ${stars.size} estrelas")
        assertTrue(stars.from.size <= StarMap.LINKS, "$name: ${stars.from.size} fios")
        assertEquals((0 until stars.size).toSet(), stars.star.toSet(), "$name: há estrela sem nota, ou nota sem estrela")
        return stars
    }

    @Test
    fun `o ceu de toda musica do app cabe no lugar dele`() {
        val lists = setOf("catalogo.json", "eletronica.json", "volumes.json", "toques.json")
        val files = listOf("songs", "tones").flatMap { folder ->
            File("../songs/src/main/assets/$folder").listFiles { file -> file.name !in lists }!!.toList()
        }
        assertTrue(files.size > 200, "só ${files.size} músicas")
        val largest = files.map { it.nameWithoutExtension to check(it.name, SongCompiler.compile(Song.decode(it.readText())).score) }
            .sortedByDescending { (_, stars) -> stars.from.size }
        val first = largest.take(5).joinToString { (name, stars) -> "$name, ${stars.size} estrelas e ${stars.from.size} fios" }
        println("os maiores céus: $first")
    }

    /** Um arquivo MIDI traz qualquer coisa, e a melodia dele pode usar todas as teclas. */
    @Test
    fun `nem a melodia mais variada passa do lugar que o ceu tem`() {
        val random = Random(4)
        val wild = mapOf(
            "todas as notas, subindo" to (0..127).toList(),
            "todas as notas, fora de ordem" to (0..127).shuffled(random),
            "todas as notas, duas vezes" to (0..127).shuffled(random) + (0..127).shuffled(random),
            "cinco mil sorteios" to List(5_000) { random.nextInt(128) },
            "um tema que volta entre notas soltas" to List(60) { round -> listOf(60, 64, 67, 72, 71, 67) + (round * 2 % 128) }.flatten(),
        )
        for ((name, pitches) in wild) check(name, score(pitches))
    }

    @Test
    fun `a frase que volta passa pelas mesmas estrelas`() {
        val phrase = listOf(60, 62, 64, 65, 67, 69, 71, 72, 69, 65, 62, 67)
        val stars = check("frase", score(phrase + List(4) { 48 + it } + phrase))
        // As primeiras notas da volta ainda têm outro passado: o contexto delas é o que veio antes.
        val (first, again) = stars.star.take(phrase.size) to stars.star.takeLast(phrase.size)
        assertTrue(first.zip(again).drop(6).all { (a, b) -> a == b }, "$first e depois $again")
    }
}
