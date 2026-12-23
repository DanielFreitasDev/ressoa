package app.ressoa.engine.factory

import app.ressoa.engine.Patch

/** Como cada tipo de timbre do usuário é guardado: o `kind` e o `json` de `UserTimbres.save`. Quem o toca é `SoundBank.put`. */
object SavedTimbre {
    /** Um [TimbreDesign], da Fábrica. */
    const val DESIGN = "design"

    /** Um [app.ressoa.engine.ToneSettings], de Virar nota. */
    const val TONE = "tone"

    /** Uma [ToyNote], de Virar nota com uma brincadeira. */
    const val TOY = "toy"

    /** Os ajustes de síntese. Nulo se o tipo é de uma versão mais nova do app, se o texto não é um timbre ou é uma gravação ([TOY]). */
    fun patch(kind: String, json: String): Patch? = when (kind) {
        DESIGN -> TimbreDesign.fromJson(json)?.patch()
        TONE -> ToneTimbre.fromJson(json)?.let(ToneTimbre::patch)
        else -> null
    }

    /**
     * Um ciclo do som, de -1 a 1, que é o desenho dele nas listas. Nulo se este app não conhece o timbre. Demora: fora da thread da tela.
     */
    fun wave(kind: String, json: String, points: Int): FloatArray? = when (kind) {
        DESIGN -> TimbreDesign.fromJson(json)?.wave(points)
        TONE -> ToneTimbre.fromJson(json)?.let { ToneTimbre.wave(it, points) }
        TOY -> ToyTimbre.fromJson(json)?.let { ToyTimbre.wave(it, points) }
        else -> null
    }
}
