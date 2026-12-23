package app.ressoa.theory.compose

/**
 * Gerador próprio (SplitMix64): a mesma semente dá a mesma música em qualquer aparelho e em qualquer versão do Kotlin.
 * [fork] abre um acaso independente por assunto, para que mudar o baixo não mude a melodia.
 */
class Rng(private val seed: Long) {
    private var state = seed

    fun nextLong(): Long {
        state += GOLDEN
        return mix(state)
    }

    fun nextInt(bound: Int): Int {
        require(bound > 0) { "limite inválido: $bound" }
        return ((nextLong() ushr 33) % bound).toInt()
    }

    fun nextDouble(): Double = (nextLong() ushr 11) * DOUBLE_UNIT

    fun chance(probability: Double): Boolean = nextDouble() < probability

    fun <T> pick(items: List<T>): T = items[nextInt(items.size)]

    /** Sorteio com peso; peso zero ou negativo nunca sai, a não ser que todos sejam assim. */
    fun <T> weighted(items: List<T>, weight: (T) -> Double): T {
        val weights = items.map { weight(it).coerceAtLeast(0.0) }
        val total = weights.sum()
        if (total <= 0.0) return pick(items)
        var left = nextDouble() * total
        items.forEachIndexed { i, item ->
            left -= weights[i]
            if (left < 0) return item
        }
        return items.last()
    }

    fun fork(label: String): Rng = Rng(mix(seed xor (label.hashCode().toLong() * GOLDEN)))

    private companion object {
        const val GOLDEN = -0x61c8864680b583ebL
        const val DOUBLE_UNIT = 1.0 / (1L shl 53)

        fun mix(value: Long): Long {
            var z = value
            z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
            z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
            return z xor (z ushr 31)
        }
    }
}
