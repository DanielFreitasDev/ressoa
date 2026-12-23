package app.ressoa.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.textAsString
import androidx.test.uiautomator.uiAutomator
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Grava quais partes do app o Android deve deixar compiladas já na instalação. Rode com um aparelho ligado:
 * `tools/g.sh :app:generateBaselineProfile`.
 */
@RunWith(AndroidJUnit4::class)
class ProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startup() = rule.collect(packageName = APP, includeInStartupProfile = true) {
        uiAutomator {
            speakPortuguese()
            startApp(APP)
            onElement { textAsString() == "Hz" }
        }
    }

    @Test
    fun paths() = rule.collect(packageName = APP) {
        uiAutomator {
            speakPortuguese()
            startApp(APP)
            Path.entries.forEach { it.steps(this) }
        }
    }
}
