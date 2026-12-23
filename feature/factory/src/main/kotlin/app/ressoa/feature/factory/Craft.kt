package app.ressoa.feature.factory

import androidx.compose.runtime.Immutable
import app.ressoa.engine.Patch
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.factory.SavedTimbre
import app.ressoa.engine.factory.TimbreDesign
import app.ressoa.engine.factory.ToneTimbre

/** Um som que cabe na bancada, com tudo o que a tela precisa dele. [patch] e [wave] fazem contas: fora da thread da interface. */
@Immutable
internal sealed interface Craft {
    /** Como `UserTimbres` o guarda. */
    val kind: String
    val json: String

    fun patch(): Patch

    /** Um ciclo, de -1 a 1. */
    fun wave(points: Int): FloatArray

    /** Um desenho da Fábrica, que os controles mudam. */
    data class Drawn(val design: TimbreDesign) : Craft {
        override val kind get() = SavedTimbre.DESIGN
        override val json: String by lazy(LazyThreadSafetyMode.PUBLICATION) { design.toJson() }
        override fun patch() = design.patch()
        override fun wave(points: Int) = design.wave(points)
    }

    /** O que veio da área Frequência por Virar nota: soa como lá, e por isso não tem barras para mexer. */
    data class Tone(val tone: ToneSettings) : Craft {
        override val kind get() = SavedTimbre.TONE
        override val json: String by lazy(LazyThreadSafetyMode.PUBLICATION) { ToneTimbre.toJson(tone) }
        override fun patch() = ToneTimbre.patch(tone)
        override fun wave(points: Int) = tone.wave(points)
    }

    companion object {
        /** Nulo quando o timbre é de uma versão mais nova do app. */
        fun read(kind: String, json: String): Craft? = when (kind) {
            SavedTimbre.DESIGN -> TimbreDesign.fromJson(json)?.let(::Drawn)
            SavedTimbre.TONE -> ToneTimbre.fromJson(json)?.let(::Tone)
            else -> null
        }
    }
}
