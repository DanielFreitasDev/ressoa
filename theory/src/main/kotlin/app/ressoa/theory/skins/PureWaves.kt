package app.ressoa.theory.skins

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Kit
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TimbreFamily
import app.ressoa.theory.Timbres
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import app.ressoa.theory.mix.withGain

/** O mesmo arranjo, tocado só com formas de onda. Cada função recebe uma onda que se distingue das outras. */
internal class PureWaves(private val layers: Layers) {
    private val used = mutableSetOf<String>()

    fun dress(): Song {
        // As ondas brilhantes só vão até certa altura; melodia que passa dela fica com a onda que a alcança inteira.
        val wanted = leadWave(layers.melodyTimbre)
        val lead = pick(if (layers.melody.any { it.pitch > rangeOf(wanted).last }) "triangle" else wanted)
        val melody = layers.song.tracks.firstOrNull { it.role == Role.MELODY }
        val tracks = layers.song.tracks.sortedBy { if (it === melody) 0 else 1 }.map { t ->
            when (t.role) {
                Role.MELODY -> wave(t, lead)
                Role.COUNTER -> wave(t, pick("triangle", "sine", "pulse", "saw"))
                Role.HARMONY -> wave(t, pick("sine", "triangle", "pulse"))
                Role.ARPEGGIO -> wave(t, pick("pulse", "square", "triangle"), delay = 0.2f)
                // Serra filtrada é o som de camada clássico: muito harmônico, amaciado e sempre em movimento.
                Role.PAD -> wave(t, "saw", cut = 2600f, chorus = 0.35f)
                    .copy(automation = listOf(layers.breathe(AutomationTarget.LOW_PASS_HZ, 700f, 2600f)))
                Role.BASS -> wave(t, "triangle").let { it.copy(sound = it.sound.copy(reverb = 0.03f, mono = true)) }
                Role.SUB -> wave(t, "sub").let { it.copy(sound = it.sound.copy(reverb = 0f, mono = true)) }
                Role.DRUMS -> t.copy(timbre = Kit.WAVES.id, automation = emptyList(), sound = TrackSound(reverb = 0.06f))
                Role.EFFECTS -> glide(t)
            }
        }
        return layers.song.copy(tracks = tracks)
    }

    private fun leadWave(timbre: String): String = when {
        timbre == "clarinet" -> "square"
        timbre == "flute" || timbre == "synth-flute" -> "triangle"
        else -> when (Timbres[timbre]?.family) {
            TimbreFamily.BOWED, TimbreFamily.WIND, TimbreFamily.LEADS -> "saw"
            TimbreFamily.BELLS -> "sine"
            TimbreFamily.PLUCKED -> "triangle"
            else -> "pulse"
        }
    }

    private fun pick(vararg options: String): String = (options.firstOrNull { it !in used } ?: options.first()).also { used += it }

    private fun wave(track: Track, wave: String, cut: Float = brightness(wave), delay: Float = 0f, chorus: Float = 0f): Track {
        val notes = if (Timbres[track.timbre]?.sustains == false) track.notes.map(::fade) else track.notes
        // O ganho original compensava o instrumento, que saiu: a mistura das roupagens acha o da onda. As curvas de volume ficam.
        val kept = track.withGain(0f).automation.filter { it.target == AutomationTarget.GAIN_DB || it.target == AutomationTarget.PAN }
        // Onda pura parada cansa. As brilhantes abrem e fecham um pouco; as lisas, que não têm brilho para mexer, respiram no volume.
        val moving = when {
            cut > 0 -> kept + layers.breathe(AutomationTarget.LOW_PASS_HZ, cut * 0.6f, cut)
            kept.none { it.target == AutomationTarget.GAIN_DB } ->
                kept + layers.breathe(AutomationTarget.GAIN_DB, -1.2f, 0.6f, barsEach = 2)
            else -> kept
        }
        return track.copy(
            timbre = wave,
            notes = fitTrack(notes, wave),
            sound = TrackSound(pan = track.sound.pan, reverb = 0.22f, delay = delay, chorus = chorus, highCutHz = cut),
            automation = moving,
        )
    }

    /** Corda e tecla morrem sozinhas; a onda não. Nota longa de piano termina quando o piano já teria sumido. */
    private fun fade(n: Note): Note {
        val longest = layers.ticksOf(if (n.pitch < 48) 1.8 else 1.2, n.start)
        return n.copy(length = minOf(n.length, longest).coerceAtLeast(1))
    }

    private fun brightness(wave: String): Float = if (wave == "saw" || wave == "square" || wave == "pulse") 5200f else 0f

    /** Efeitos de ruído viram um seno que escorrega uma oitava. */
    private fun glide(track: Track): Track {
        val rising = track.timbre != "fx-downlifter" && track.timbre != "fx-impact"
        val points = track.notes.sortedBy { it.start }.flatMap {
            listOf(it.start to if (rising) -12f else 0f, it.end - 1 to if (rising) 0f else -12f)
        }
        return wave(track, "sine").copy(automation = listOf(lane(AutomationTarget.PITCH_SEMITONES, points)))
    }
}
