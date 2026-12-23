package app.ressoa.data

import app.ressoa.theory.compose.ComposeRequest
import app.ressoa.theory.compose.Mood
import app.ressoa.theory.compose.Styles
import kotlinx.serialization.Serializable

/**
 * O pedido que deu origem a uma música, guardado com ela. Em uma recém-composta, a mesma receita dá a mesma música; em uma refeita ou
 * parecida, que dependem também da música de onde partiram, diz com que estilo e clima seguir mexendo.
 */
@Serializable
data class Recipe(
    val style: String,
    val mood: Mood,
    val seconds: Int,
    val seed: Long,
    /** As notas que a pessoa escolheu para abrir a melodia, em número MIDI. */
    val notes: List<Int> = emptyList(),
) {
    /** Nulo se o estilo não existe mais nesta versão do app. [english] escolhe o idioma do nome que a música ganha. */
    fun request(english: Boolean = false): ComposeRequest? =
        Styles[style]?.let { ComposeRequest(it, mood, seconds, seed, seedNotes = notes.ifEmpty { null }, english = english) }
}
