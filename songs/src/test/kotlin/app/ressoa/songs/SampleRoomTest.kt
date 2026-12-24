package app.ressoa.songs

import app.ressoa.engine.SoundBank
import app.ressoa.theory.Song
import java.io.File
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** O teto de memória das gravações é baixo, para o app não pesar no celular. Ele não pode calar uma música em que alguém toca junto. */
class SampleRoomTest {
    @Test
    fun `com o piano inteiro aberto por cima, nenhuma musica perde gravacoes`() {
        val samples = File("../samples/src/main/assets/samples")
        var opened = 0
        val bank = SoundBank({ path -> File(samples, path).inputStream().also { if (path.endsWith(".flac")) opened++ } })
        val lists = setOf("catalogo.json", "eletronica.json", "volumes.json")
        val files = File("src/main/assets/songs").listFiles { file -> file.name !in lists }!!
        assertTrue(files.size >= 150, "só achei ${files.size} músicas")
        var most = 0L
        for (file in files) {
            val song = Song.decode(file.readText())
            assertEquals(emptyList(), bank.prepare(song).let { it.noRoom + it.broken }, song.id)
            assertEquals(emptyList(), bank.prepare("piano").let { it.noRoom + it.broken }, "piano por cima de ${song.id}")
            opened = 0
            bank.prepare(song)
            assertEquals(0, opened, "${song.id} perdeu gravações quando o piano abriu")
            most = maxOf(most, bank.bytes)
        }
        println("gravações abertas ao mesmo tempo: até ${most / (1024 * 1024)} MB em ${files.size} músicas com o piano inteiro")
    }
}
