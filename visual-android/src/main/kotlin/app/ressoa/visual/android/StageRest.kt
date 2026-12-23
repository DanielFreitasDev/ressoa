package app.ressoa.visual.android

/**
 * O pedido que uma camada do palco já atendeu, e desde quando.
 *
 * Em silêncio a cena descansa e a camada para de desenhar, mas a tela em volta ainda mexe nela: uma gaveta que abre empurra a areia que
 * estava ali, e a areia leva um tempo para sair. Dormir logo depois do pedido novo a deixaria parada embaixo do texto.
 */
internal class StageRest {
    private var applied: StageRequest? = null
    private var settlesAt = 0L

    /** Verdade se [request] é novo para esta camada, que passa a tê-lo como atendido. */
    fun takes(request: StageRequest, present: Long): Boolean {
        if (request == applied) return false
        applied = request
        settlesAt = present + SETTLING_NANOS
        return true
    }

    /** A superfície mudou de tamanho: tudo se aplica de novo. */
    fun forget() {
        applied = null
    }

    /** Verdade se [request] já foi atendido e a cena teve tempo de se arrumar. */
    fun settled(request: StageRequest, nanos: Long) = request == applied && nanos >= settlesAt

    private companion object {
        /** Do meio da maior gaveta até a borda, a areia leva pouco mais de um segundo. */
        const val SETTLING_NANOS = 2_500_000_000L
    }
}
