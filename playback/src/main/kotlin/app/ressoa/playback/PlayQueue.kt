package app.ressoa.playback

import kotlin.random.Random

/** O que vem quando a música acaba. */
enum class PlayOrder { LIST, SHUFFLE, SAME }

/** Ordem de tocar: a da lista ou embaralhada, sem repetir nenhuma antes de todas passarem. */
class PlayQueue<T>(private val random: Random = Random.Default) {
    private var items: List<T> = emptyList()
    private var order: List<Int> = emptyList()
    private var at = -1

    val size: Int get() = items.size
    val current: T? get() = order.getOrNull(at)?.let(items::get)

    var shuffle: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            arrange(order.getOrNull(at) ?: return)
        }

    fun open(list: List<T>, index: Int) {
        items = list
        arrange(index.coerceIn(list.indices))
    }

    /** Anda na fila e devolve a nova atual. Com [around], do fim volta para o começo; sem, devolve nulo e fica onde está. */
    fun step(by: Int, around: Boolean): T? {
        if (items.isEmpty()) return null
        val next = at + by
        if (next !in items.indices && !around) return null
        at = next.mod(items.size)
        return current
    }

    /** Troca a atual por outra versão dela, no mesmo lugar da fila. */
    fun swap(item: T) {
        val place = order.getOrNull(at) ?: return
        items = items.toMutableList().also { it[place] = item }
    }

    /**
     * Troca a lista inteira sem sair da atual; [same] diz se duas são a mesma. Se foi a atual que saiu, a vez é da que viria depois dela
     * e, sem nenhuma adiante, da que veio antes. As que já tocaram não voltam antes da hora.
     */
    fun renew(list: List<T>, same: (T, T) -> Boolean) {
        if (at < 0) return
        fun place(old: Int): Int? = list.indexOfFirst { same(it, items[old]) }.takeIf { it >= 0 }
        val now = (order.drop(at) + order.take(at).reversed()).firstNotNullOfOrNull(::place)
        val heard = order.take(at).mapNotNull(::place) - setOfNotNull(now)
        items = list
        order = when {
            now == null -> emptyList()
            shuffle -> heard + now + (list.indices - heard.toSet() - now).shuffled(random)
            else -> list.indices.toList()
        }
        at = order.indexOf(now)
    }

    private fun arrange(first: Int) {
        order = if (shuffle) listOf(first) + (items.indices - first).shuffled(random) else items.indices.toList()
        at = order.indexOf(first)
    }
}
