package app.ressoa.benchmark

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.uiAutomator
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Abertura e fluidez da versão final. Rode com `tools/g.sh :benchmark:connectedBenchmarkReleaseAndroidTest`. */
@RunWith(AndroidJUnit4::class)
class SpeedBenchmark {
    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun startupWithoutProfile() = startup(CompilationMode.None())

    @Test
    fun startupWithProfile() = startup(CompilationMode.Partial(BaselineProfileMode.Require))

    @Test
    fun framesInTone() = frames(Path.TONE)

    @Test
    fun framesInSongs() = frames(Path.SONGS)

    @Test
    fun framesInCompose() = frames(Path.COMPOSE)

    private fun startup(mode: CompilationMode) = rule.measureRepeated(
        packageName = APP,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = mode,
        startupMode = StartupMode.COLD,
        iterations = 10,
        setupBlock = { pressHome() },
    ) {
        uiAutomator { startApp(APP) }
    }

    private fun frames(path: Path) = rule.measureRepeated(
        packageName = APP,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(BaselineProfileMode.Require),
        startupMode = StartupMode.WARM,
        iterations = 3,
        setupBlock = {
            uiAutomator {
                speakPortuguese()
                startApp(APP)
            }
        },
    ) {
        uiAutomator { path.steps(this) }
    }
}
