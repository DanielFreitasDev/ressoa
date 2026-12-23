package app.ressoa.playback

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Range
import androidx.annotation.RequiresApi
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** O motor de vibração do celular. As forças vão de 0 a 1. */
interface Shaker {
    /** Uma batida só, que nasce forte e some em cerca de 150 ms. */
    fun thump(level: Float, hz: Float)

    /** Um tremor parado, para notas longas. Some sozinho em [HUM_MILLIS] se não for renovado. */
    fun hum(level: Float, hz: Float)

    fun stop()

    companion object {
        const val HUM_MILLIS = 1_500L

        /** O melhor que este celular sabe fazer, ou nulo se ele não vibra. */
        fun of(context: Context): Shaker? {
            val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator
            return when {
                !vibrator.hasVibrator() -> null
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && vibrator.areEnvelopeEffectsSupported() -> EnvelopeShaker(vibrator)
                vibrator.hasAmplitudeControl() -> SteppedShaker(vibrator)
                else -> TapShaker(vibrator)
            }
        }
    }
}

private abstract class PhoneShaker(protected val vibrator: Vibrator) : Shaker {
    // Quem desliga a vibração de mídia nos ajustes do Android desliga esta também.
    private val attributes = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA)

    protected fun play(effect: VibrationEffect) = vibrator.vibrate(effect, attributes)

    override fun stop() = vibrator.cancel()
}

/** Força e frequência desenhadas ponto a ponto: a batida desce de tom como a de um bumbo, e o tremor segue a nota do baixo. */
@RequiresApi(Build.VERSION_CODES.BAKLAVA)
private class EnvelopeShaker(vibrator: Vibrator) : PhoneShaker(vibrator) {
    private val step = vibrator.envelopeEffectInfo.minControlPointDurationMillis

    /** O motor só faz diferença perto da ressonância dele. Fora da faixa que ele alcança, o Android ignora o efeito inteiro. */
    private val reach: Range<Float> = vibrator.frequencyProfile.let { profile ->
        val full = Range(profile?.minFrequencyHz ?: DEFAULT_HZ, profile?.maxFrequencyHz ?: DEFAULT_HZ)
        profile?.getFrequencyRange(profile.maxOutputAccelerationGs * 0.35f) ?: full
    }

    override fun thump(level: Float, hz: Float) {
        val low = reach.clamp(hz)
        play(
            VibrationEffect.WaveformEnvelopeBuilder()
                .setInitialFrequencyHz(reach.clamp(low * 1.5f))
                .addControlPoint(level, low, max(step, 12))
                .addControlPoint(level * 0.6f, low, max(step, 45))
                .addControlPoint(0f, low, max(step, 90))
                .build(),
        )
    }

    override fun hum(level: Float, hz: Float) {
        val at = reach.clamp(hz)
        play(
            VibrationEffect.WaveformEnvelopeBuilder()
                .addControlPoint(level, at, max(step, 25))
                .addControlPoint(level, at, min(Shaker.HUM_MILLIS, vibrator.envelopeEffectInfo.maxControlPointDurationMillis))
                .addControlPoint(0f, at, max(step, 50))
                .build(),
        )
    }

    private companion object {
        const val DEFAULT_HZ = 150f
    }
}

/** Sem controle de frequência, a força anda em degraus curtos. */
private class SteppedShaker(vibrator: Vibrator) : PhoneShaker(vibrator) {
    override fun thump(level: Float, hz: Float) = steps(longArrayOf(10, 40, 40, 40), level, 0.8f, 1f, 0.55f, 0.2f)

    override fun hum(level: Float, hz: Float) = steps(longArrayOf(25, Shaker.HUM_MILLIS, 40), level, 0.6f, 1f, 0.4f)

    private fun steps(millis: LongArray, level: Float, vararg shape: Float) =
        play(VibrationEffect.createWaveform(millis, IntArray(shape.size) { (shape[it] * level * 255).roundToInt().coerceIn(1, 255) }, -1))
}

/** O motor só liga e desliga: marca as batidas com um toque curto. Um tremor contínuo na força máxima cansaria a mão. */
private class TapShaker(vibrator: Vibrator) : PhoneShaker(vibrator) {
    override fun thump(level: Float, hz: Float) {
        if (level > 0.3f) play(VibrationEffect.createOneShot(28, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    override fun hum(level: Float, hz: Float) = Unit
}
