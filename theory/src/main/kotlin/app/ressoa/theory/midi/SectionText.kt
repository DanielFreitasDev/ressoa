package app.ressoa.theory.midi

import app.ressoa.theory.SectionKind
import app.ressoa.theory.SectionMark

/** Seção como marcador de texto, legível em qualquer programa de música: `DROP` ou `B: Refrão`. */
internal object SectionText {
    fun write(mark: SectionMark): String = if (mark.label.isBlank()) mark.kind.name else "${mark.kind.name}: ${mark.label}"

    fun read(tick: Int, text: String): SectionMark? {
        val kind = SectionKind.entries.firstOrNull { it.name == text.substringBefore(':').trim() } ?: return null
        return SectionMark(tick, kind, text.substringAfter(':', "").trim())
    }
}
