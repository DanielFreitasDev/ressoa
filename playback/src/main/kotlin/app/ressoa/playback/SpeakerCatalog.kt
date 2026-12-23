package app.ressoa.playback

/**
 * Grave mínimo que o fabricante anuncia para cada caixinha, em Hz. As fontes estão em `docs/fontes/caixinhas.json`.
 *
 * O número anunciado é otimista: nele o som já caiu bastante. Quem protege a caixa começa a reduzir um pouco acima dele.
 */
object SpeakerCatalog {
    data class Model(val name: String, val lowHz: Double)

    val models: List<Model> = """
        JBL Go=180; JBL Go 2=180; JBL Go 3=110; JBL Go 4=90; JBL Go Essential=180; JBL Go Essential 2=180
        JBL Clip 3=120; JBL Clip 4=100; JBL Clip 5=95
        JBL Flip 4=70; JBL Flip 5=65; JBL Flip 6=63; JBL Flip 7=60; JBL Flip Essential=65; JBL Flip Essential 2=65
        JBL Charge 4=60; JBL Charge 5=60; JBL Charge 6=56; JBL Pulse 4=70; JBL Pulse 5=58
        JBL Xtreme 2=55; JBL Xtreme 3=53.5; JBL Xtreme 4=44; JBL Grip=70; JBL Wind 3=110; JBL Wind 3S=110
        JBL Boombox=50; JBL Boombox 2=50; JBL Boombox 3=40; JBL Boombox 3 Wi-Fi=60; JBL Boombox 4=37
        JBL PartyBox Encore=50; JBL PartyBox Encore Essential=50; JBL PartyBox Encore 2=40; JBL PartyBox On-The-Go=50
        JBL PartyBox On-The-Go 2=40; JBL PartyBox On-The-Go Essential=50; JBL PartyBox Club 120=40; JBL PartyBox 110=45
        JBL PartyBox 310=45; JBL PartyBox 520=40; JBL PartyBox 710=35; JBL PartyBox Stage 320=40
        Marshall Emberton II=60; Marshall Emberton III=65; Marshall Willen II=75; Marshall Middleton=50; Marshall Kilburn II=52
        Marshall Stockwell II=60; UE BOOM 3=90; UE MEGABOOM 3=60; UE HYPERBOOM=45; Soundcore Motion+=50; Soundcore Boom 2=45
        Xiaomi Sound Outdoor=60; Edifier MP230=70; Tribit StormBox Micro 2=70; Tribit StormBox 2=70; Philips TAS2505=120
    """.split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        .map { Model(it.substringBefore('='), it.substringAfter('=').toDouble()) }

    private val byLength = models.sortedByDescending { it.name.length }

    /**
     * Reconhece a caixinha pelo nome que ela mostra no Bluetooth, como "JBL Flip 7" ou "EMBERTON II de Ana". O nome mais comprido
     * ganha, senão "JBL Go 4" seria lida como "JBL Go".
     */
    fun match(bluetoothName: String): Model? {
        val name = bluetoothName.words()
        return byLength.firstOrNull { model ->
            val full = model.name.words()
            name.holds(full) || (full.first() in OPTIONAL_BRANDS && name.holds(full.drop(1)))
        }
    }

    private fun String.words() = lowercase().split(' ', '-', '_').filter { it.isNotEmpty() }

    private fun List<String>.holds(other: List<String>) = other.isNotEmpty() && windowed(other.size).any { it == other }

    /** Marcas que costumam aparecer no Bluetooth só com o nome do modelo. */
    private val OPTIONAL_BRANDS = setOf("marshall", "ue", "edifier", "tribit", "philips")
}
