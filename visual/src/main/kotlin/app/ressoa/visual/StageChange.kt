package app.ressoa.visual

import kotlin.math.abs

/**
 * O palco de agora ao lado do que ele era no quadro anterior. Comparando os dois, a areia sabe que pedaço acaba de se abrir e já aparece
 * nele no lugar certo, como se sempre tivesse estado embaixo do texto que saiu.
 */
internal class StageChange {
    /** As áreas cobertas em unidades do palco: as de agora e, a partir de [StageSettings.COVERS], as de antes. */
    val covered = FloatArray(StageSettings.COVERS * 8)
    var count = 0
        private set
    var countBefore = 0
        private set

    /** A tela nas mesmas unidades, agora e antes: esquerda, topo, direita e base. */
    val screen = FloatArray(8)

    /** O palco trocou de lugar de uma vez, como ao abrir a tela cheia com efeitos reduzidos. Deslizando, cada passo é bem menor. */
    var jumped = false
        private set

    /** Lê o palco deste quadro. Verdade se ele mudou. */
    fun read(space: StageSpace): Boolean {
        val before = covered.size / 2
        covered.copyInto(covered, before, 0, before)
        screen.copyInto(screen, 4, 0, 4)
        countBefore = count
        space.covered.copyInto(covered)
        count = space.coveredCount
        screen[0] = space.x(0f)
        screen[1] = space.y(0f)
        screen[2] = space.x(space.width.toFloat())
        screen[3] = space.y(space.height.toFloat())
        jumped = (0 until 4).any { abs(screen[it] - screen[it + 4]) > JUMP }
        return count != countBefore || (0 until 4).any { screen[it] != screen[it + 4] } ||
            (0 until count * 4).any { covered[it] != covered[it + before] }
    }

    private companion object {
        const val JUMP = 0.25f
    }
}
