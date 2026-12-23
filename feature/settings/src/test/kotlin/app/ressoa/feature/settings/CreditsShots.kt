package app.ressoa.feature.settings

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.test.core.app.ApplicationProvider
import app.ressoa.shots.Look
import app.ressoa.shots.Shots
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CreditsShots {
    @get:Rule
    val shots = Shots()

    private val credits = readCredits()
    private val looks = Look.main + Look.ENGLISH

    /** A lista aberta no item [first]: é longa demais para uma captura só. */
    private fun list(name: String, looks: List<Look>, first: Int) = shots.take(name, looks) {
        CreditsContent(credits, {}, Modifier.fillMaxSize(), LazyListState(first))
    }

    @Test
    fun `quem gravou os instrumentos`() = list("creditos", Look.all, 0)

    @Test
    fun `os outros instrumentos`() = list("creditos-instrumentos", looks, 4)

    @Test
    fun partituras() = list("creditos-partituras", looks, credits.recordings.size + 2)

    @Test
    fun `letra e bibliotecas`() = list("creditos-bibliotecas", looks, credits.recordings.size + credits.references.size + 15)

    @Test
    fun `licenca de uma biblioteca`() = shots.take("creditos-licenca", looks) {
        LicensePage(credits.license(credits.libraries.first().license), credits.libraries.first(), {})
    }
}

internal fun readCredits(): Credits =
    ApplicationProvider.getApplicationContext<Context>().assets.open("${Credits.FOLDER}/credits.json").use(Credits::read)
