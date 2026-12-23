package app.ressoa.engine.toys

import app.ressoa.engine.ToneParam
import kotlin.math.log2

/** Prateleiras da área Brincar, na ordem em que aparecem. */
enum class ToyGroup(val pt: String, val en: String) {
    RUMBLE("Treme-treme", "Rumble"),
    ANIMALS("Bichos", "Animals"),
    SPACE("Espaço", "Space"),
    HOME("Casa e rua", "Home and street"),
    NATURE("Natureza", "Nature"),
    MAGIC("Música e magia", "Music and magic"),
    SILLY("Palhaçada", "Silly"),
}

/**
 * Um som pronto, gerado na hora pelo motor: `engine.loadScene(toy.layers)` e `engine.playTone(true)`.
 *
 * Para a roda de frequência, mostre [baseHz] e, a cada giro, mande [transpose] de cada camada no parâmetro
 * [ToneParam.TRANSPOSE]: a cena inteira sobe ou desce sem recomeçar.
 */
data class Toy(
    val id: String,
    val pt: String,
    val en: String,
    val group: ToyGroup,
    /** Frequência que dá o caráter do som: a que a roda mostra e muda. */
    val baseHz: Double,
    /** Volume calibrado para todas as brincadeiras soarem igualmente fortes. Já está em [layers]. */
    val gain: Float,
    /** Tem silêncios no meio (batidas, chamados): o volume é o do trecho mais forte, e não o da média. */
    val sparse: Boolean,
    /** Duração do trecho que o retrato mostra. */
    val portraitSeconds: Float,
    /** Frases curtas para o leitor de tela. */
    val spokenPt: String,
    val spokenEn: String,
    /** Um mapa de [ToneParam] para valor por camada, no formato de `AudioEngine.loadScene`. */
    val layers: List<Map<Int, Float>>,
    /** Quanto cada camada acompanha a roda: 1 por inteiro, 0 parada. */
    val follow: List<Float>,
) {
    /** Até onde a roda pode ir sem descaracterizar o som. */
    val minHz: Double get() = baseHz / 2
    val maxHz: Double get() = baseHz * 2

    /** Semitons que a camada [layer] deve subir para a brincadeira ficar em [hz]. */
    fun transpose(layer: Int, hz: Double): Float = (12 * log2(hz.coerceIn(minHz, maxHz) / baseHz)).toFloat() * follow[layer]

    /** A cena já na frequência [hz], para carregar de uma vez. */
    fun layersAt(hz: Double): List<Map<Int, Float>> = layers.mapIndexed { i, layer -> layer + (ToneParam.TRANSPOSE to transpose(i, hz)) }
}

/** Todas as brincadeiras, agrupadas na ordem de [ToyGroup]. */
object Toys {
    /** Rampa de ligar para `AudioEngine.setToneRamp`: curta, para não engolir a primeira batida, e ainda sem estalo. */
    const val RAMP_SECONDS = 0.02f

    val all: List<Toy> = listOf(rumbleToys, animalToys, spaceToys, homeToys, natureToys, magicToys, sillyToys).flatten()

    private val byId = all.associateBy { it.id }

    operator fun get(id: String): Toy? = byId[id]

    fun of(group: ToyGroup): List<Toy> = all.filter { it.group == group }
}
