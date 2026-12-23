package app.ressoa.feature.create

import app.ressoa.playback.Layer
import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track

/** Volume de uma camada: o da faixa mais alta dela, em decibéis. */
internal fun Song.gain(layer: Layer): Float = tracks.filter { it.role in layer.roles }.maxOfOrNull { it.sound.gainDb } ?: 0f

/** A faixa que dá nome ao timbre da camada. Só ela troca de som: o sub, por exemplo, não vira o mesmo instrumento que o baixo. */
internal fun Song.voice(layer: Layer): Track? = tracks.firstOrNull { it.role in layer.roles }

/** A camada inteira sobe ou desce junta: a diferença entre as faixas dela é parte do arranjo. */
internal fun Song.withGain(layer: Layer, db: Float): Song {
    val shift = db - gain(layer)
    return copy(tracks = tracks.map { if (it.role in layer.roles) it.louder(shift) else it })
}

internal val Track.movesGain: Boolean get() = automation.any { it.target == AutomationTarget.GAIN_DB }

private fun Track.louder(db: Float): Track = copy(
    sound = sound.copy(gainDb = sound.gainDb + db),
    automation = automation.map { lane ->
        if (lane.target != AutomationTarget.GAIN_DB) lane else lane.copy(points = lane.points.map { it.copy(value = it.value + db) })
    },
)

/** Uma camada refeita entra no volume que a pessoa já tinha acertado para ela. */
internal fun Song.withGainsOf(old: Song): Song {
    val before = old.tracks.groupBy { it.role }
    val seen = HashMap<Role, Int>()
    return copy(
        tracks = tracks.map { track ->
            val nth = seen.merge(track.role, 1, Int::plus)!! - 1
            val was = before[track.role]?.getOrNull(nth) ?: return@map track
            if (was.sound.gainDb == track.sound.gainDb) track else track.louder(was.sound.gainDb - track.sound.gainDb)
        },
    )
}
