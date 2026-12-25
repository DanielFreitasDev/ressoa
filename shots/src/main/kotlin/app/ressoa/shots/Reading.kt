package app.ressoa.shots

import android.content.res.Resources
import android.view.accessibility.AccessibilityNodeProvider.HOST_VIEW_ID
import androidx.collection.IntObjectMap
import androidx.collection.MutableIntIntMap
import androidx.compose.ui.layout.LayoutInfo
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import org.robolectric.RuntimeEnvironment
import org.robolectric.util.ReflectionHelpers.ClassParameter.from
import org.robolectric.util.ReflectionHelpers.callInstanceMethod
import org.robolectric.util.ReflectionHelpers.callStaticMethod
import java.io.File

/** O que o leitor de tela diz ao passar por tudo o que está à vista, na ordem, um texto para cada parada. */
fun ComposeTestRule.heard(): List<String> =
    onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().flatMap { it.owner.readingOrder() }.map { it.spoken() }

/** Escreve em [file] o que o leitor de tela diz ao passar por tudo, uma linha para cada parada. Devolve o que sairia errado. */
internal fun ComposeTestRule.readAloud(file: File): List<String> {
    val windows = onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().map { it.owner.readingOrder() }
    file.parentFile?.mkdirs()
    file.writeText(windows.joinToString("\n\n") { stops -> stops.joinToString("\n") { it.spoken() } } + "\n")
    val pieces = onAllNodes(SemanticsMatcher("qualquer peça") { true }, useUnmergedTree = true).fetchSemanticsNodes()
    return pieces.mapNotNull { it.misread() } + windows.flatMap { stops ->
        stops.filter { it.spoken().isBlank() }.map { "parada sem nada a dizer, em ${it.boundsInRoot}" } +
            pieces.mapNotNull { it.brokenBy(stops) } + stops.brokenRows()
    }
}

/** O que esta peça faria o leitor dizer errado. */
private fun SemanticsNode.misread(): String? {
    if (size.height == 0 || size.width == 0 || isPart()) return null
    val named = SemanticsProperties.ContentDescription in config
    val acts = SemanticsActions.OnClick in config || SemanticsActions.SetProgress in config
    val inside = parts().flatMap { it.words() }
    val name = words() + inside
    val choices = children.filter { SemanticsProperties.Selected in it.config }
    return when {
        acts && name.isEmpty() -> "sem nome, em $boundsInRoot"
        // O texto de dentro se soma à descrição, e ele diz os dois.
        named && inside.isNotEmpty() && (acts || config.isMergingSemanticsOfDescendants) -> "diz duas vezes: $name"
        splitsName && SemanticsProperties.Text in config -> "diz duas vezes: $name"
        acts && inside.isNotEmpty() && !config.isMergingSemanticsOfDescendants -> "para em cada parte: $name"
        // Um grupo com nome que não é lista vira uma parada a mais, lida antes de toda a tela.
        named && !acts && !config.isMergingSemanticsOfDescendants && !config.isClearingSemantics && children.isNotEmpty() && !isGroup ->
            "grupo fora de ordem: $name"
        // O Compose numera as peças de uma escolha dentro da fileira de cada uma.
        SemanticsProperties.CollectionInfo !in config && isGroup && choices.distinctBy { it.layoutInfo.parentInfo }.size > 1 ->
            "conta por fileira: ${choices.map { it.words() }}"
        // Uma lista que rola só tem as peças à vista, e a conta do Compose passa por cima da que a peça traz.
        choices.isNotEmpty() && SemanticsProperties.SelectableGroup in config && SemanticsProperties.IndexForKey in config ->
            "conta só o que está à vista: ${choices.map { it.words() }}"
        else -> null
    }
}

private val SemanticsNode.isGroup get() = SemanticsProperties.SelectableGroup in config || SemanticsProperties.CollectionInfo in config

/** O que é lido no meio deste grupo sem ser dele. */
private fun SemanticsNode.brokenBy(stops: List<SemanticsNode>): String? {
    if (!isGroup) return null
    val own = stops.indices.filter { i -> stops[i].isInside(this) }
    val stranger = (own.firstOrNull() ?: return null).rangeTo(own.last()).firstOrNull { it !in own } ?: return null
    return "“${stops[stranger].spoken()}” é lido no meio de “${stops[own.first()].spoken()}” e “${stops[own.last()].spoken()}”"
}

/**
 * O que é lido entre duas vizinhas de uma fileira, e fica em cima ou embaixo delas, e quem é lido depois da vizinha da direita. O Compose
 * junta as fileiras que se sobrepõem e lê tudo da esquerda para a direita. Quem escreve a ordem à mão, com `traversalIndex`, a confere em
 * um teste da própria tela, com [heard].
 */
private fun List<SemanticsNode>.brokenRows(): List<String> {
    val sisters = HashMap<LayoutInfo, MutableList<Int>>()
    return indices.mapNotNull { i ->
        val next = this[i]
        if (SemanticsProperties.TraversalIndex in next.config) return@mapNotNull null
        val earlier = sisters.getOrPut(next.layoutInfo.parentInfo ?: return@mapNotNull null) { ArrayList() }
        // Em uma grade, a irmã lida logo antes pode ser de outra fileira: vale a última que está na altura desta.
        val before = earlier.lastOrNull { this[it] isBeside next }
        earlier += i
        val first = this[before ?: return@mapNotNull null]
        if (next.boundsInRoot.right <= first.boundsInRoot.left) {
            return@mapNotNull "“${next.spoken()}” é lido depois de “${first.spoken()}”, que está à direita"
        }
        val stranger = subList(before + 1, i).firstOrNull { !(it isBeside first) && !(it isBeside next) } ?: return@mapNotNull null
        "“${stranger.spoken()}” é lido no meio da fileira de “${first.spoken()}” e “${next.spoken()}”"
    }
}

/** Metade da mais baixa das duas está na altura da outra. */
private infix fun SemanticsNode.isBeside(other: SemanticsNode): Boolean {
    val a = boundsInRoot
    val b = other.boundsInRoot
    return minOf(a.bottom, b.bottom) - maxOf(a.top, b.top) >= minOf(a.height, b.height) / 2
}

private fun SemanticsNode.isInside(group: SemanticsNode) = generateSequence(parent) { it.parent }.any { it.id == group.id }

/** Mais ou menos o que o TalkBack diz ao parar nesta peça. */
private fun SemanticsNode.spoken(): String = listOfNotNull(
    config.getOrNull(SemanticsProperties.StateDescription),
    "escolhido".takeIf { config.getOrNull(SemanticsProperties.Selected) == true },
    config.getOrNull(SemanticsProperties.ToggleableState)?.toString(),
    (words() + parts().flatMap { it.words() }).joinToString(", ").ifEmpty { null },
    config.getOrNull(SemanticsProperties.Role)?.toString(),
    "título".takeIf { SemanticsProperties.Heading in config },
    "desligado".takeIf { SemanticsProperties.Disabled in config },
).joinToString(" · ")

private fun SemanticsNode.words(): List<String> {
    val name = config.getOrNull(SemanticsProperties.ContentDescription)
    val text = config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
    return if (splitsName) text + name.orEmpty() else name ?: text
}

/** Se houver algo dentro da peça, mesmo calado, o Compose entrega a descrição em uma peça à parte. O leitor diz o texto e depois ela. */
private val SemanticsNode.splitsName
    get() = SemanticsProperties.ContentDescription in config && config.isMergingSemanticsOfDescendants && !config.isClearingSemantics &&
        children.isNotEmpty()

/** O que está dentro da peça e é lido junto com ela. A árvore dos testes traz também o que a peça escondeu do leitor. */
private fun SemanticsNode.parts(): List<SemanticsNode> =
    if (config.isClearingSemantics) emptyList()
    else children.filter { !it.config.isMergingSemanticsOfDescendants }.flatMap { listOf(it) + it.parts() }

/** Está dentro de uma peça que diz por ela, ou que a escondeu. */
private fun SemanticsNode.isPart(): Boolean = generateSequence(parent) { it.parent }.any {
    it.config.isClearingSemantics || it.config.isMergingSemanticsOfDescendants && !config.isMergingSemanticsOfDescendants
}

private val SemanticsNode.owner get() = (root as ViewRootForTest).semanticsOwner

/**
 * As paradas do leitor de tela nesta janela, na ordem. A conta é a do Compose, que só a faz com o leitor ligado e não a mostra. Ligá-lo em
 * todas as capturas mudaria as telas.
 */
private fun SemanticsOwner.readingOrder(): List<SemanticsNode> {
    val seen = callStaticMethod<IntObjectMap<Any>>(
        Class.forName("androidx.compose.ui.semantics.SemanticsOwnerKt"), "getAllUncoveredSemanticsNodesToIntObjectMap",
        from(SemanticsOwner::class.java, this), from(Int::class.javaPrimitiveType, HOST_VIEW_ID),
        from(Function1::class.java, { _: SemanticsNode -> false }),
    )
    val next = MutableIntIntMap()
    val before = MutableIntIntMap()
    callStaticMethod<Any?>(
        Class.forName("androidx.compose.ui.platform.AndroidComposeViewAccessibilityDelegateCompat_androidKt"), "setTraversalValues",
        from(IntObjectMap::class.java, seen), from(MutableIntIntMap::class.java, next), from(MutableIntIntMap::class.java, before),
        from(Resources::class.java, RuntimeEnvironment.getApplication().resources),
    )
    val order = ArrayList<SemanticsNode>()
    var id = HOST_VIEW_ID
    next.forEachKey { if (it !in before) id = it }
    while (true) {
        seen[id]?.let { order += callInstanceMethod<SemanticsNode>(it, "getSemanticsNode") }
        id = next.getOrDefault(id, HOST_VIEW_ID)
        if (id == HOST_VIEW_ID) return order
    }
}
