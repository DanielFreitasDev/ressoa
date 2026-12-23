package app.ressoa.engine.factory

import app.ressoa.engine.Patch

/** Como cada tipo de timbre do usuário é guardado: o `kind` e o `json` de `UserTimbres.save`. */
object SavedTimbre {
    /** Um [TimbreDesign], da Fábrica. */
    const val DESIGN = "design"

    /** Um [app.ressoa.engine.ToneSettings], de Virar nota. */
    const val TONE = "tone"

    /** O som guardado, para `SoundBank.put`. Nulo se o tipo é de uma versão mais nova do app ou se o texto não é um timbre. */
    fun patch(kind: String, json: String): Patch? = when (kind) {
        DESIGN -> TimbreDesign.fromJson(json)?.patch()
        TONE -> ToneTimbre.fromJson(json)?.let(ToneTimbre::patch)
        else -> null
    }
}
