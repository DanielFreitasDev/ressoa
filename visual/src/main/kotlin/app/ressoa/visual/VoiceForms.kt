package app.ressoa.visual

import app.ressoa.engine.SoundShape
import app.ressoa.engine.WaveKind
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.TimbreFamily
import app.ressoa.theory.Timbres

/**
 * A forma de cada som do motor, para o timbre aparecer no desenho. Corda de arco é uma serra e clarinete é quase uma quadrada também na
 * física; os outros seguem a família.
 */
internal object VoiceForms {
    private class Form(val sine: Float, val triangle: Float, val square: Float, val saw: Float, val noise: Float = 0f)

    private val sine = Form(1f, 0f, 0f, 0f)
    private val triangle = Form(0f, 1f, 0f, 0f)
    private val square = Form(0f, 0f, 1f, 0f)
    private val saw = Form(0f, 0f, 0f, 1f)
    private val noise = Form(0f, 0f, 0f, 0f, 1f)
    private val struck = Form(0.5f, 0f, 0.5f, 0f)
    private val soft = Form(0.5f, 0.5f, 0f, 0f)
    private val round = Form(0.5f, 0f, 0f, 0.5f)
    private val blown = Form(0.3f, 0f, 0f, 0.7f)
    private val mixed = Form(0.4f, 0.2f, 0.2f, 0.2f)

    private val waves = WaveKind.entries.map(::ofWave).toTypedArray()

    /** Pela ordem de [Timbres.all], que é a dos números em [SoundShape]. */
    private val timbres = Array(Timbres.all.size) { ofTimbre(checkNotNull(SoundShape.id(SoundShape.TIMBRES + it))) }

    /** Preenche o timbre de [v], com o `hz` que veio do motor. [shape] é o número do som na fotografia do motor. */
    fun describe(v: SoundVoice, shape: Int) {
        val kit = shape - SoundShape.KITS
        val form = when {
            kit in Kit.entries.indices -> drum(v)
            shape in waves.indices -> waves[shape]
            else -> timbres.getOrNull(shape - SoundShape.TIMBRES) ?: mixed
        }
        v.role = if (kit in Kit.entries.indices) Role.DRUMS else Role.MELODY
        v.sine = form.sine
        v.triangle = form.triangle
        v.square = form.square
        v.saw = form.saw
        v.noise = form.noise
    }

    /**
     * Peças de síntese trazem a altura de verdade: as graves, como o bumbo, são quase um seno. As gravadas vêm sem altura, e nem dá para
     * saber qual peça é: contam como ruído.
     */
    private fun drum(v: SoundVoice): Form {
        if (v.hz < 20.0) v.hz = UNPITCHED_HZ
        return if (v.hz < KICK_HZ) sine else noise
    }

    private fun ofWave(wave: WaveKind): Form = when (wave) {
        WaveKind.SINE -> sine
        WaveKind.TRIANGLE -> triangle
        WaveKind.SQUARE, WaveKind.PULSE, WaveKind.STAIRS -> square
        WaveKind.SAW_UP, WaveKind.SAW_DOWN -> saw
        WaveKind.HALF_SINE -> round
        WaveKind.WHITE_NOISE, WaveKind.PINK_NOISE, WaveKind.BROWN_NOISE -> noise
        WaveKind.DRAWN -> mixed
    }

    private fun ofTimbre(id: String): Form = when (id) {
        "sine", "sub", "theremin", "flute", "synth-flute", "bass-808", "timpani", "surdo" -> sine
        "triangle" -> triangle
        "square", "pulse", "clarinet", "chip-lead", "chip-bass", "chip-arp" -> square
        "saw", "supersaw", "fx-siren" -> saw
        else -> when (Timbres[id]?.family) {
            TimbreFamily.KEYS, TimbreFamily.PLUCKED, TimbreFamily.PADS -> soft
            TimbreFamily.BOWED, TimbreFamily.LEADS -> saw
            TimbreFamily.WIND -> blown
            TimbreFamily.BELLS -> struck
            TimbreFamily.BASS -> round
            TimbreFamily.PERCUSSION, TimbreFamily.EFFECTS -> noise
            TimbreFamily.WAVES, null -> mixed
        }
    }

    private const val KICK_HZ = 130.0
    private const val UNPITCHED_HZ = 1800.0
}
