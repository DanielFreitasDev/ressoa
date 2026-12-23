package app.ressoa.feature.factory

import androidx.compose.runtime.Immutable
import app.ressoa.engine.Instrument
import app.ressoa.engine.SoundShape
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.factory.SavedTimbre
import app.ressoa.engine.factory.TimbreDesign
import app.ressoa.engine.factory.ToneTimbre
import app.ressoa.engine.factory.ToyNote
import app.ressoa.engine.factory.ToyTimbre
import kotlin.math.roundToInt

/** Um som que cabe na bancada, com tudo o que a tela precisa dele. [instrument] e [wave] fazem contas: fora da thread da interface. */
@Immutable
internal sealed interface Craft {
    /** Como `UserTimbres` o guarda. */
    val kind: String
    val json: String

    /** A tecla em que ele se mostra melhor. A frase usa notas inteiras, e nenhuma parte dela pode sair do que se ouve bem. */
    val note: Int get() = Bench.MIDDLE_C

    fun instrument(): Instrument

    /** Um ciclo, de -1 a 1. */
    fun wave(points: Int): FloatArray

    /** Um desenho da Fábrica, que os controles mudam. */
    data class Drawn(val design: TimbreDesign) : Craft {
        override val kind get() = SavedTimbre.DESIGN
        override val json: String by lazy(LazyThreadSafetyMode.PUBLICATION) { design.toJson() }
        override fun instrument() = Instrument.synth(design.patch(), SoundShape.CUSTOM)
        override fun wave(points: Int) = design.wave(points)
    }

    /** As ondas da área Frequência, por Virar nota: soam como lá, e por isso não têm barras para mexer. */
    data class Tone(val tone: ToneSettings) : Craft {
        override val kind get() = SavedTimbre.TONE
        override val json: String by lazy(LazyThreadSafetyMode.PUBLICATION) { ToneTimbre.toJson(tone) }
        override val note get() = ToneTimbre.note(tone).roundToInt().coerceIn(24, 96)
        override fun instrument() = Instrument.synth(ToneTimbre.patch(tone), SoundShape.CUSTOM)
        override fun wave(points: Int) = ToneTimbre.wave(tone, points)
    }

    /** Uma brincadeira da área Frequência, também por Virar nota. É uma gravação do motor: nem barras ela pode virar. */
    data class Toy(val toy: ToyNote) : Craft {
        override val kind get() = SavedTimbre.TOY
        override val json: String by lazy(LazyThreadSafetyMode.PUBLICATION) { ToyTimbre.toJson(toy) }
        override val note get() = ToyTimbre.key(toy).roundToInt()
        override fun instrument() = ToyTimbre.instrument(toy, SoundShape.CUSTOM)
        override fun wave(points: Int) = ToyTimbre.wave(toy, points)
    }

    companion object {
        /** Nulo quando o timbre é de uma versão mais nova do app. Um som sem onda nenhuma não é timbre, e a chamada falha. */
        fun read(kind: String, json: String): Craft? = when (kind) {
            SavedTimbre.DESIGN -> TimbreDesign.fromJson(json)?.let(::Drawn)
            SavedTimbre.TONE -> ToneTimbre.fromJson(json)?.let { tone ->
                require(tone.voices.isNotEmpty()) { "som sem ondas" }
                Tone(tone)
            }
            SavedTimbre.TOY -> ToyTimbre.fromJson(json)?.let(::Toy)
            else -> null
        }
    }
}
