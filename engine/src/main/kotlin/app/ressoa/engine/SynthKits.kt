package app.ressoa.engine

import app.ressoa.theory.Drum
import app.ressoa.theory.Kit

/** As peças de bateria feitas só de frequências. */
object SynthKits {
    operator fun get(kit: Kit): Map<Drum, SynthPiece> = basic

    /** Peças que uma bateria gravada não tem. */
    fun extras(kit: Kit): Map<Drum, SynthPiece> = emptyMap()

    private val basic = mapOf(
        Drum.KICK to SynthPiece(
            patch {
                osc(0) { hz = 48f; fixedPhase() }
                amp { attack = 0f; decay = 0.5f; sustain = 0f }
                drop(26f, 0.02f)
                gain = 6f
            },
        ),
        Drum.SNARE to SynthPiece(
            patch {
                osc(0) { hz = 190f; fixedPhase(); decay = 0.1f; sustain = 0f }
                osc(1) { wave = OscWave.WHITE_NOISE; level = 0.8f }
                filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 180f }
                amp { attack = 0f; decay = 0.2f; sustain = 0f }
            },
        ),
        Drum.HAT_CLOSED to SynthPiece(
            patch {
                osc(0) { wave = OscWave.METAL; hz = 400f }
                filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 7_000f }
                amp { attack = 0f; decay = 0.05f; sustain = 0f }
            },
            choke = 1,
        ),
    )
}
