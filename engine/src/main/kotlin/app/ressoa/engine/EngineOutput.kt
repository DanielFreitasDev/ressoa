package app.ressoa.engine

/** Por onde o som do motor sai. No celular é a saída de áudio; nos testes, uma saída muda que só conta o tempo. */
interface EngineOutput : AutoCloseable {
    val running: Boolean

    /** Tempo entre o motor calcular uma amostra e ela ser ouvida. */
    val latencyMillis: Double

    /** Quantas vezes o som falhou por falta de amostras desde que a saída abriu. */
    val dropouts: Int

    /** Ajuste manual, em segundos, somado ao atraso que o aparelho informa. Serve às caixinhas que informam errado. */
    var syncOffset: Float

    /**
     * Abre a saída. Com [live], o menor atraso que o aparelho permite, para tocar com o dedo; sem ele, um buffer folgado, que
     * gasta menos bateria. Chamar de novo com o mesmo valor não faz nada.
     */
    fun start(live: Boolean): Boolean

    fun stop()

    /** Amostra do motor que chega ao ouvido no instante [nanos] (relógio de `System.nanoTime`). */
    fun audibleFrame(nanos: Long): Long
}
