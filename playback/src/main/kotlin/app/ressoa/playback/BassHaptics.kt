package app.ressoa.playback

import app.ressoa.engine.AudioEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * O celular vibra junto com o grave, venha ele de uma onda, de uma música, de um arquivo ou do dedo.
 *
 * Cada bumbo ou nota de baixo dá uma batida; um grave que se sustenta vira um tremor parado. Mandar uma vibração nova corta a que
 * estava em curso e deixa um vão que a mão sente, então só vai para o motor o que mudou de verdade.
 */
class BassHaptics(private val hub: SoundHub, scope: CoroutineScope, private val shaker: Shaker?) {
    /** O que o usuário escolheu em Ajustes. */
    val enabled = MutableStateFlow(false)

    private val bass = BassLine(hub.engine)
    private var felt = -1L
    private var sinceThump = 1f
    private var sinceHum = 1f

    /** Força do tremor em curso, ou 0. */
    private var humming = 0f

    init {
        if (shaker != null) scope.launch {
            combine(enabled, hub.awake, hub.still, hub.muted) { on, awake, still, muted -> on && awake && !still && !muted }
                .distinctUntilChanged()
                .collectLatest { if (it) withContext(Dispatchers.Default) { follow() } }
        }
    }

    private suspend fun follow(): Nothing {
        try {
            while (true) {
                step(System.nanoTime(), STEP_MILLIS / 1000f)
                delay(STEP_MILLIS)
            }
        } finally {
            quiet()
        }
    }

    /** Olha o grave que será ouvido quando a vibração pedida agora chegar à mão. */
    internal fun step(nanos: Long, delta: Float) {
        bass.update()
        // Sem som calculado não há o que sentir, e dar o instante zero por visto perderia o bumbo que abre a música.
        val ready = bass.end - PEAK
        if (ready < 0) return
        val at = hub.audibleFrame(nanos + LEAD_NANOS).coerceIn(0, ready)
        // Depois de um tempo parado, o que passou não volta à mão.
        val beat = if (at > felt) bass.beatBetween(maxOf(felt, at - LATE), at) else 0f
        felt = at
        val level = bass.levelAt(at)
        sinceThump += delta
        sinceHum += delta
        when {
            beat > QUIET && sinceThump > 0.1f -> {
                shaker?.thump(strength(beat), bass.hzAt(at))
                sinceThump = 0f
                humming = 0f
            }
            // Passada a batida, o que ainda soa forte é uma nota longa.
            level > QUIET && sinceThump > THUMP_SECONDS -> {
                val changed = abs(level - humming) > humming * 0.35f && sinceHum > 0.25f
                if (humming == 0f || changed || sinceHum > Shaker.HUM_MILLIS / 1000f) {
                    shaker?.hum(strength(level) * HUM_SHARE, bass.hzAt(at))
                    humming = level
                    sinceHum = 0f
                }
            }
            level < QUIET * 0.6f && humming > 0f -> quiet()
        }
    }

    private fun quiet() {
        if (humming > 0f) shaker?.stop()
        humming = 0f
    }

    /** Mede contra o grave mais forte da própria música: gravações têm volumes bem diferentes. Em música baixinha, vibra pouco. */
    private fun strength(level: Float) = (level / maxOf(bass.top, SOFT)).coerceIn(0.1f, 1f)

    private companion object {
        const val STEP_MILLIS = 8L

        /** O motor leva uns 25 ms para embalar. */
        const val LEAD_NANOS = 25_000_000L

        /** Uma batida chega ao auge uns 10 ms depois de começar, e a força dela só se conhece aí. */
        const val PEAK = AudioEngine.SAMPLE_RATE / 100
        const val LATE = AudioEngine.SAMPLE_RATE / 10
        const val THUMP_SECONDS = 0.16f

        /** Grave mais fraco que [QUIET] mal se ouve; até [SOFT], a vibração acompanha o volume dele. */
        const val QUIET = 0.03f
        const val SOFT = 0.12f

        /** Um tremor contínuo pesa bem mais na mão do que uma batida de mesma força. */
        const val HUM_SHARE = 0.55f
    }
}
