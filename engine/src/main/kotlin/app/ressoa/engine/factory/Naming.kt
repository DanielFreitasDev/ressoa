package app.ressoa.engine.factory

import app.ressoa.theory.compose.Rng
import kotlin.math.log2

/** Dá a cada som um nome que combina com o que foi medido nele. */
internal class Naming {
    private val recent = ArrayDeque<String>()

    /** Um nome que não saiu nas últimas [MEMORY] vezes. */
    fun name(recipe: Recipe, design: TimbreDesign, check: SoundCheck, rng: Rng): Pair<String, String> {
        val traits = traits(recipe, design, check)
        val options = traits.flatMap { trait -> trait.words.flatMap { word -> NOUNS.getValue(recipe).map { it to word } } }
            .filter { (noun, word) -> !word.clashes(noun) }
        val fresh = options.filter { (noun, word) ->
            val whole = word.after(noun)
            whole !in recent && recent.takeLast(NEARBY).none { it.endsWith(whole.substringAfter(' ')) }
        }
        val (noun, word) = rng.pick(fresh.ifEmpty { options.filter { (n, w) -> w.after(n) != recent.lastOrNull() } })
        val pt = word.after(noun)
        recent.addLast(pt)
        if (recent.size > MEMORY) recent.removeFirst()
        return pt to "${word.en} ${noun.en}"
    }

    private fun traits(recipe: Recipe, d: TimbreDesign, check: SoundCheck): List<Trait> {
        val low = log2(recipe.center.start)
        val place = (log2(check.center) - low) / (log2(recipe.center.endInclusive) - low)
        val moving = d[Knob.SWAY_BRIGHT] > 0.3f || d[Knob.SWAY_VOLUME] > 0.2f
        return buildList {
            if (place > 0.66f) add(Trait.BRIGHT)
            if (place < 0.33f) add(Trait.DEEP)
            if (d[Knob.METAL] > 0.4f) add(Trait.METALLIC)
            if (d[Knob.DIRT] > 0.25f) add(Trait.ROUGH)
            if (d[Knob.BREATH] > 0.12f) add(Trait.AIRY)
            if (moving) add(if (d[Knob.SWAY_SPEED] > 3f) Trait.NERVOUS else Trait.SWAYING)
            if (!d.sustains && check.tail < 0.35f) add(Trait.SHORT)
            if (d[Knob.RELEASE] > 1.5f) add(Trait.LONG)
            if (place in 0.2f..0.6f && check.roughness < 0.25f && d[Knob.DIRT] < 0.1f) add(Trait.SOFT)
            if (isEmpty()) add(Trait.PLAIN)
        }
    }

    private class Noun(val pt: String, val en: String, val feminine: Boolean = false)

    /** Uma qualidade. [f] só difere de [m] quando concorda com o nome; expressões como "de gelo" servem aos dois. */
    private class Word(val m: String, val f: String, val en: String) {
        constructor(both: String, en: String) : this(both, both, en)

        fun after(noun: Noun) = "${noun.pt} ${if (noun.feminine) f else m}"
        fun clashes(noun: Noun) = noun.en.lowercase() == en.lowercase()
    }

    private enum class Trait(vararg val words: Word) {
        BRIGHT(
            Word("de gelo", "Ice"), Word("de cristal", "Crystal"), Word("brilhante", "Bright"), Word("de prata", "Silver"),
            Word("claro", "clara", "Clear"), Word("de estrela", "Starlight"), Word("da manhã", "Morning"),
        ),
        DEEP(
            Word("fundo", "funda", "Deep"), Word("escuro", "escura", "Dark"), Word("da noite", "Night"), Word("de veludo", "Velvet"),
            Word("da caverna", "Cave"), Word("de lã", "Woolen"), Word("submerso", "submersa", "Sunken"),
        ),
        SOFT(
            Word("macio", "macia", "Soft"), Word("de algodão", "Cotton"), Word("doce", "Sweet"), Word("quente", "Warm"),
            Word("de mel", "Honey"), Word("de madeira", "Wooden"), Word("redondo", "redonda", "Round"),
        ),
        ROUGH(
            Word("áspero", "áspera", "Rough"), Word("de ferrugem", "Rusty"), Word("de areia", "Sandy"), Word("rasgado", "rasgada", "Torn"),
            Word("de pedra", "Stone"), Word("de brasa", "Ember"),
        ),
        METALLIC(Word("de bronze", "Bronze"), Word("de ferro", "Iron"), Word("de cobre", "Copper"), Word("de lata", "Tin")),
        AIRY(Word("de vento", "Windy"), Word("de neblina", "Misty"), Word("de ar", "Airy"), Word("de bambu", "Bamboo")),
        SWAYING(Word("do mar", "Ocean"), Word("de maré", "Tidal"), Word("que balança", "Swaying"), Word("de rede", "Hammock")),
        NERVOUS(
            Word("elétrico", "elétrica", "Electric"), Word("nervoso", "nervosa", "Nervous"), Word("que pisca", "Blinking"),
            Word("trêmulo", "trêmula", "Trembling"),
        ),
        SHORT(
            Word("curto", "curta", "Short"), Word("de gota", "Raindrop"), Word("ligeiro", "ligeira", "Quick"), Word("saltitante", "Bouncy"),
        ),
        LONG(Word("distante", "Distant"), Word("sem fim", "Endless"), Word("de catedral", "Cathedral"), Word("de sonho", "Dream")),
        PLAIN(Word("simples", "Simple"), Word("da casa", "House"), Word("sereno", "serena", "Calm"), Word("franco", "franca", "Honest")),
    }

    private companion object {
        const val MEMORY = 40

        /** Nomes vizinhos também não repetem a qualidade: "Sino de gelo" e "Corda de gelo" seguidos parecem o mesmo som. */
        const val NEARBY = 5

        val NOUNS = mapOf(
            Recipe.BELL to listOf(Noun("Sino", "bell"), Noun("Carrilhão", "chimes")),
            Recipe.MUSIC_BOX to listOf(Noun("Caixinha", "music box", feminine = true), Noun("Sininho", "little bell")),
            Recipe.MALLET to listOf(Noun("Lâmina", "mallet", feminine = true), Noun("Tambor", "drum")),
            Recipe.STRING to listOf(Noun("Corda", "string", feminine = true), Noun("Harpa", "harp", feminine = true)),
            Recipe.BLIP to listOf(Noun("Dedilhado", "pluck"), Noun("Pingo", "drop")),
            Recipe.KEYS to listOf(Noun("Teclado", "keys"), Noun("Piano", "piano")),
            Recipe.ORGAN to listOf(Noun("Órgão", "organ")),
            Recipe.WIND to listOf(Noun("Flauta", "flute", feminine = true), Noun("Sopro", "breath")),
            Recipe.BRASS to listOf(Noun("Clarim", "bugle"), Noun("Trompa", "horn", feminine = true)),
            Recipe.BOWED to listOf(Noun("Arco", "bow"), Noun("Orquestra", "orchestra", feminine = true)),
            Recipe.PAD to listOf(Noun("Camada", "pad", feminine = true), Noun("Nuvem", "cloud", feminine = true), Noun("Véu", "veil")),
            Recipe.LEAD to listOf(Noun("Solo", "lead"), Noun("Voz", "voice", feminine = true)),
            Recipe.BASS to listOf(Noun("Baixo", "bass"), Noun("Grave", "low end")),
            Recipe.ROBOT to listOf(Noun("Robô", "robot"), Noun("Máquina", "machine", feminine = true)),
        )
    }
}
