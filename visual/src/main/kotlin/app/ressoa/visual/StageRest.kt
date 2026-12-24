package app.ressoa.visual

/**
 * O pedido que uma camada do palco já atendeu, e quanto falta para a cena se arrumar.
 *
 * Em silêncio a cena descansa e a camada para de desenhar, mas a tela em volta ainda mexe nela: uma gaveta que abre empurra a areia que
 * estava ali, e a areia leva um tempo para sair. Dormir logo depois do pedido novo a deixaria parada embaixo do texto.
 *
 * O tempo é o da cena, e não o do relógio: com o palco coberto por outra tela, a areia também para no meio do caminho.
 */
class StageRest {
    private var applied: Any? = null
    private var left = 0f

    /** Conta [delta] segundos de cena. Verdade se [request] é novo para esta camada, que passa a tê-lo como atendido. */
    fun takes(request: Any, delta: Float): Boolean {
        left -= delta
        if (request == applied) return false
        applied = request
        left = SETTLING
        return true
    }

    /** A superfície mudou de tamanho: tudo se aplica de novo. */
    fun forget() {
        applied = null
    }

    /** Verdade se [request] já foi atendido e a cena teve tempo de se arrumar. */
    fun settled(request: Any) = request == applied && left <= 0f

    private companion object {
        /** Do meio da maior gaveta até a borda, a areia leva pouco mais de um segundo. */
        const val SETTLING = 2.5f
    }
}
