package app.ressoa.theory.compose

import app.ressoa.theory.Key

/** O que a pessoa escolhe antes de pedir a música. */
data class ComposeRequest(
    val style: Style,
    val mood: Mood,
    /** Duração desejada; fora de [Forms.SECONDS], vale o limite mais próximo. */
    val seconds: Int,
    val seed: Long,
    val key: Key? = null,
    /** Alturas que abrem a melodia, em número MIDI. O tom sai delas quando [key] não vem. */
    val seedNotes: List<Int>? = null,
    /** O nome da música sai em inglês. As notas não mudam. */
    val english: Boolean = false,
)
