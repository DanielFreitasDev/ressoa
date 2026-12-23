package app.ressoa.data

import app.ressoa.theory.compose.ComposeRequest
import app.ressoa.theory.compose.Mood
import app.ressoa.theory.compose.Styles
import kotlinx.serialization.Serializable

/** O pedido que deu origem a uma música. Fica guardado com ela: a mesma receita dá a mesma música, e dela saem as parecidas. */
@Serializable
data class Recipe(
    val style: String,
    val mood: Mood,
    val seconds: Int,
    val seed: Long,
    /** As notas que a pessoa escolheu para abrir a melodia, em número MIDI. */
    val notes: List<Int> = emptyList(),
) {
    /** Nulo se o estilo não existe mais nesta versão do app. */
    fun request(): ComposeRequest? = Styles[style]?.let { ComposeRequest(it, mood, seconds, seed, seedNotes = notes.ifEmpty { null }) }
}
