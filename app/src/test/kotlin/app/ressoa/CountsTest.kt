package app.ressoa

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.ressoa.engine.WaveKind
import app.ressoa.engine.toys.Toys
import app.ressoa.songs.SongCatalog
import app.ressoa.songs.SongCategory
import app.ressoa.songs.ToneCatalog
import app.ressoa.theory.Kit
import app.ressoa.theory.Timbres
import app.ressoa.theory.compose.Styles
import app.ressoa.theory.skins.Skin
import app.ressoa.visual.Effects
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals

/** O que vem no app, contado nas mesmas listas que as telas leem. `tools/contar.sh` imprime a tabela. */
@RunWith(RobolectricTestRunner::class)
class CountsTest {
    private class Line(val name: String, val has: Int, val asked: Int)

    @Test
    fun `o que foi pedido esta no app`() = runBlocking {
        val assets = ApplicationProvider.getApplicationContext<Application>().assets
        val songs = SongCatalog(assets).songs()
        val club = songs.filter { it.category == SongCategory.ELECTRONIC }
        // As cenas e os jogos são internos de Brincar: só os nomes interessam aqui.
        val places = Class.forName("app.ressoa.feature.play.Place").enumConstants.orEmpty().map { "$it" }
        val games = places.filter { it in setOf("SEQUENCE", "HIGH_LOW", "FIND") }
        val lines = listOf(
            Line("músicas", songs.size - club.size, 100),
            Line("eletrônicas originais", club.count { it.number <= ORIGINALS }, ORIGINALS),
            Line("versões eletrônicas de clássicos", club.count { it.number > ORIGINALS }, 20),
            Line("timbres", Timbres.all.size, 60),
            Line("baterias", Kit.entries.size, 1),
            Line("ondas", WaveKind.entries.size, 11),
            Line("brincadeiras", Toys.all.size, 48),
            Line("toques e avisos", ToneCatalog(assets).tones().size, 40),
            Line("estilos para compor", Styles.all.size, 40),
            Line("efeitos visuais", Effects.all.size, 12),
            Line("roupagens", Skin.entries.size, 6),
            Line("cenários de Brincar", places.size - games.size, 6),
            Line("jogos de Brincar", games.size, 3),
        )
        println("CONTAGEM %-34s %5s %7s".format("", "tem", "pedido"))
        lines.forEach { println("CONTAGEM %-34s %5d %7d".format(it.name, it.has, it.asked)) }
        assertEquals(emptyList(), lines.filter { it.has < it.asked }.map { it.name })
        val catalogs = listOf(
            songs.map { it.id }, Timbres.all.map { it.id }, Toys.all.map { it.id }, Styles.all.map { it.id }, Effects.all.map { it.id },
        )
        for (ids in catalogs) {
            assertEquals(ids.size, ids.toSet().size, "há repetidos na conta")
        }
    }

    private companion object {
        const val ORIGINALS = 30
    }
}
