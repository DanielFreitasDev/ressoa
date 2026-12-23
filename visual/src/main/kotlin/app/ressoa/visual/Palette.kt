package app.ressoa.visual

import app.ressoa.theory.Pitch

/** Os dois materiais do app: placa preta com areia clara e placa de alumínio com limalha de ferro. */
enum class StageTheme(
    val plate: Int,
    val panel: Int,
    val outline: Int,
    /** Grão com som. */
    val grain: Int,
    /** Grão parado. */
    val grainResting: Int,
    private val noteLightness: Double,
) {
    DARK(0xFF0B0C0D.toInt(), 0xFF15171A.toInt(), 0xFF2A2E33.toInt(), 0xFFECE7DC.toInt(), 0xFF8B8A84.toInt(), 0.76),
    LIGHT(0xFFDFE2E5.toInt(), 0xFFEEF0F2.toInt(), 0xFFC3C8CD.toInt(), 0xFF1E2226.toInt(), 0xFF565D64.toInt(), 0.48),
    ;

    val isDark: Boolean get() = this == DARK

    /** As mesmas cores em luz linear, prontas para os shaders. */
    val plateColor = LinearColor.fromArgb(plate)
    val grainColor = LinearColor.fromArgb(grain)
    val grainRestingColor = LinearColor.fromArgb(grainResting)

    /**
     * Cor da altura: Dó em 25°, mais 30° a cada semitom. A oitava aguda clareia e a grave escurece, pouco o bastante para a
     * mesma nota continuar reconhecível. Aceita altura quebrada: 60 Hz fica entre Lá♯ e Si, e a cor também.
     */
    fun note(midi: Double): LinearColor {
        val hue = (HUE_OF_C + 30.0 * midi) % 360.0
        val octaves = ((midi - 60.0) / 12.0).coerceIn(-4.0, 4.0)
        val lightness = (noteLightness + octaves * if (isDark) 0.022 else 0.018).coerceIn(0.30, 0.90)
        return Oklch.toLinear(lightness, MAX_CHROMA, hue)
    }

    fun frequency(hz: Double): LinearColor = note(Pitch.hzToMidi(hz.coerceIn(1.0, 24_000.0)))

    companion object {
        const val HUE_OF_C = 25.0
        const val MAX_CHROMA = 0.15
    }
}
