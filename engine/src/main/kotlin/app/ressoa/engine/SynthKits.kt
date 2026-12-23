package app.ressoa.engine

import app.ressoa.theory.Drum
import app.ressoa.theory.Kit

/** As peças de bateria feitas só de frequências. Todo conjunto tem todas as peças de [Drum]: nenhuma levada fica muda. */
object SynthKits {
    operator fun get(kit: Kit): Map<Drum, SynthPiece> = when (kit) {
        Kit.TR808 -> KitClassics.tr808
        Kit.TR909 -> KitClassics.tr909
        Kit.SYNTHWAVE -> KitClassics.synthwave
        Kit.LOFI -> KitClassics.lofi
        Kit.TECHNO -> KitClub.techno
        Kit.HARD -> KitClub.hard
        Kit.BREAKS -> KitClub.breaks
        Kit.TRAP -> KitClub.trap
        Kit.TAMBORZAO -> KitClub.tamborzao
        Kit.CHIP -> KitWaves.chip
        Kit.WAVES -> KitWaves.waves
        Kit.ACOUSTIC, Kit.BRAZIL, Kit.ORCHESTRA -> extras(kit)
    }

    /** Peças que uma bateria gravada não tem. */
    fun extras(kit: Kit): Map<Drum, SynthPiece> = when (kit) {
        Kit.ACOUSTIC -> KitPercussion.hands.filterKeys { it in NOT_IN_ACOUSTIC }
        Kit.BRAZIL -> KitPercussion.plates
        Kit.ORCHESTRA -> KitPercussion.plates.filterKeys { it !in ORCHESTRA_PLATES } +
            KitPercussion.hands.filterKeys { it in NOT_IN_ORCHESTRA } +
            KitClub.breaks.filterKeys { it == Drum.CLAP || it == Drum.TOM_MID }
        else -> emptyMap()
    }

    private val NOT_IN_ACOUSTIC = setOf(
        Drum.AGOGO_HIGH, Drum.AGOGO_LOW, Drum.GUIRO, Drum.CUICA_LOW, Drum.CUICA_HIGH, Drum.SURDO_MUTE, Drum.SURDO, Drum.TAMBORIM,
    )

    /** Gravados na orquestra; os chimbais não. */
    private val ORCHESTRA_PLATES = setOf(Drum.CRASH, Drum.RIDE)
    private val NOT_IN_ORCHESTRA = NOT_IN_ACOUSTIC - Drum.GUIRO +
        setOf(Drum.COWBELL, Drum.CONGA_MUTE, Drum.CONGA_OPEN, Drum.CONGA_LOW, Drum.SHAKER)
}
