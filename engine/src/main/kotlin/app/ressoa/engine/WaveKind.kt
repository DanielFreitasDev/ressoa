package app.ressoa.engine

import kotlinx.serialization.Serializable

/** Formas de onda da área Frequência. A ordem é a do motor. */
@Serializable
enum class WaveKind(val pt: String, val en: String) {
    SINE("Senoidal", "Sine"),
    TRIANGLE("Triangular", "Triangle"),
    SQUARE("Quadrada", "Square"),
    SAW_UP("Serra subindo", "Rising saw"),
    SAW_DOWN("Serra descendo", "Falling saw"),
    PULSE("Pulso", "Pulse"),
    HALF_SINE("Meia-onda", "Half wave"),
    STAIRS("Escada", "Stairs"),
    WHITE_NOISE("Ruído branco", "White noise"),
    PINK_NOISE("Ruído rosa", "Pink noise"),
    BROWN_NOISE("Ruído marrom", "Brown noise"),
    DRAWN("Sua onda", "Your wave"),
    ;

    val isNoise: Boolean get() = this == WHITE_NOISE || this == PINK_NOISE || this == BROWN_NOISE

    /** Um ciclo, de -1 a 1, calculado pela mesma função que gera o som. */
    fun cycle(points: Int, width: Float = 0.25f): FloatArray =
        FloatArray(points).also { NativeEngine.idealWave(ordinal, width, it) }
}
