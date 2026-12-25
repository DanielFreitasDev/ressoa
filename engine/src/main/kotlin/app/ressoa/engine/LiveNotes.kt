package app.ressoa.engine

/** Notas tocadas na hora (teclado, brincadeiras), em canais que a música não usa. */
class LiveNotes internal constructor(private val engine: AudioEngine) {
    private var next = 0

    /**
     * Começa uma nota e devolve o número dela, para soltar ou deslizar depois. [pitch] é o número MIDI, com fração, e
     * [velocity] vai de 0 a 1.
     *
     * [at] é a amostra em que ela deve sair, na conta de [EventReader.frames]. Um pedido vale quando a saída busca mais som, e isso
     * acontece em soluços de até dezenas de milissegundos: quem marca ritmo pede um pouco antes e diz a amostra. Soltar a nota antes da
     * hora a desmarca.
     */
    fun start(pitch: Float, velocity: Float = 0.8f, channel: Int = FIRST_CHANNEL, at: Long = NOW): Int {
        check(channel)
        // O canal vai dentro do número. O limite é o maior inteiro que os avisos, em ponto flutuante, levam sem perder nada.
        val serial = synchronized(this) { next = next % ((1 shl 21) - 1) + 1; next }
        val id = serial * CHANNELS + channel - FIRST_CHANNEL
        engine.send(Cmd.LIVE_START, channel, id, low(at), pitch.toDouble(), velocity.toDouble())
        return id
    }

    fun release(id: Int, at: Long = NOW) = engine.send(Cmd.LIVE_RELEASE, channelOf(id), id, low(at))

    /** Leva a nota até [pitch] em [seconds], sem novo ataque. */
    fun slide(id: Int, pitch: Float, seconds: Float = 0.05f) =
        engine.send(Cmd.LIVE_SLIDE, channelOf(id), id, x = pitch.toDouble(), y = seconds.toDouble())

    /** Curva de altura do canal inteiro, em semitons. */
    fun bend(semitones: Float, channel: Int = FIRST_CHANNEL): Boolean {
        check(channel)
        return engine.send(Cmd.LIVE_BEND, channel, x = semitones.toDouble())
    }

    /** De 0 a 1; cada timbre decide o que fazer com ela. */
    fun modulation(amount: Float, channel: Int = FIRST_CHANNEL): Boolean {
        check(channel)
        return engine.send(Cmd.LIVE_MODULATION, channel, x = amount.toDouble())
    }

    fun releaseAll(channel: Int = FIRST_CHANNEL): Boolean {
        check(channel)
        return engine.send(Cmd.LIVE_RELEASE_ALL, channel)
    }

    /** Volume, envios e os outros controles do canal. */
    fun setChannel(control: ChannelControl, value: Float, channel: Int = FIRST_CHANNEL): Boolean {
        check(channel)
        return engine.send(Cmd.CHANNEL_CONTROL, channel, control.ordinal, x = value.toDouble())
    }

    /** O motor recebe só a metade de baixo do número, e nela o zero quer dizer agora: a amostra que cai nele espera a seguinte. */
    private fun low(at: Long): Int = if (at == NOW) 0 else at.toInt().let { if (it == 0) 1 else it }

    private fun check(channel: Int) = require(channel in FIRST_CHANNEL until FIRST_CHANNEL + CHANNELS) { "canal ao vivo $channel" }

    companion object {
        const val FIRST_CHANNEL = 16
        const val CHANNELS = 8

        /** Nenhuma nota. Soltar ou deslizar este número não faz nada. */
        const val NONE = 0

        /** Assim que o pedido chegar ao motor. */
        const val NOW = 0L

        fun channelOf(id: Int): Int = FIRST_CHANNEL + id % CHANNELS
    }
}
