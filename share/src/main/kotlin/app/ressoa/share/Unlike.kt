package app.ressoa.share

import android.content.res.Resources
import android.icu.text.ListFormatter
import app.ressoa.playback.Changes
import app.ressoa.playback.Layer
import app.ressoa.theory.skins.Skin
import kotlin.math.abs
import kotlin.math.roundToInt

/** O que vai diferente da música original, em uma linha curta. Nulo quando ela vai como foi escrita. */
internal fun Changes.line(words: Resources): String? {
    val locale = words.configuration.locales[0]
    val list = ListFormatter.getInstance(locale)
    val with = buildList {
        val percent = (speed * 100).roundToInt()
        if (percent != 100) add(words.getString(R.string.with_speed, percent))
        if (semitones != 0) {
            val direction = if (semitones > 0) R.plurals.with_semitones_up else R.plurals.with_semitones_down
            add(words.getQuantityString(direction, abs(semitones), abs(semitones)))
        }
        if (skin != Skin.INSTRUMENTS) add(words.getString(R.string.with_skin, if (locale.language == "pt") skin.pt else skin.en))
        if (varied) add(words.getString(R.string.with_variation))
    }.ifEmpty { null }?.let(list::format)
    val without = silent.sorted().map { words.getString(it.label) }.ifEmpty { null }?.let(list::format)
    return when {
        with != null && without != null -> words.getString(R.string.unlike_both, with, without)
        with != null -> words.getString(R.string.unlike_with, with)
        without != null -> words.getString(R.string.unlike_without, without)
        else -> null
    }
}

private val Layer.label: Int
    get() = when (this) {
        Layer.MELODY -> R.string.without_melody
        Layer.CHORDS -> R.string.without_chords
        Layer.BASS -> R.string.without_bass
        Layer.DRUMS -> R.string.without_drums
        Layer.EXTRAS -> R.string.without_extras
    }
