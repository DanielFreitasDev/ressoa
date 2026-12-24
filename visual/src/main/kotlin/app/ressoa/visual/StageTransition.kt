package app.ressoa.visual

/**
 * A troca de um efeito por outro. No Android há duas camadas em threads diferentes (OpenGL embaixo, AGSL em cima); as duas perguntam
 * aqui quem está em cena e quanto da troca já passou, e por isso andam juntas.
 *
 * O relógio da troca só começa quando o efeito novo avisa em [ready] que já desenhou: compilar um shader leva um tempo, e até lá o
 * antigo continua na tela. Quem vai entrar pode estar na camada que dorme: [onStart] avisa a cada troca que começa, para acordá-la.
 */
class StageTransition(first: EffectId, private val durationNanos: Long = 800_000_000L, private val onStart: () -> Unit = {}) {
    /** Quem está em cena. [from] só existe durante a troca; [startNanos] vale zero enquanto o novo se prepara. */
    class Scene internal constructor(val from: EffectId?, val to: EffectId, val startNanos: Long, internal val order: Order?) {
        val changing: Boolean get() = from != null
    }

    /** Um pedido de troca: não antes de [notBefore], em [duration] nanossegundos. */
    internal class Order(val effect: EffectId, val notBefore: Long, val duration: Long)

    private var scene = Scene(null, first, 0L, null)
    private var wanted = Order(first, 0L, durationNanos)

    /**
     * Pede um efeito. No meio de uma troca, espera ela acabar; de vários pedidos, vale o último. Com [endNanos], a troca termina nesse
     * instante, ou assim que der; um corte ([cut]) dura um quarto do tempo normal.
     */
    @Synchronized
    fun request(effect: EffectId, endNanos: Long = 0L, cut: Boolean = false) {
        if (effect == wanted.effect) return
        val duration = if (cut) durationNanos / 4 else durationNanos
        val order = Order(effect, if (endNanos == 0L) 0L else endNanos - duration, duration)
        wanted = order
        if (!scene.changing && scene.to != effect) start(order)
    }

    private fun start(order: Order) {
        scene = Scene(scene.to, order.effect, 0L, order)
        onStart()
    }

    /** O efeito novo já desenhou pelo menos um quadro. */
    @Synchronized
    fun ready(effect: EffectId, nanos: Long) {
        val s = scene
        if (s.changing && s.to == effect && s.startNanos == 0L) scene = Scene(s.from, s.to, maxOf(nanos, s.order!!.notBefore), s.order)
    }

    /** O aparelho não consegue desenhar [effect]: ele sai sem ter aparecido, quem estava em cena fica, e a troca segue para [instead]. */
    @Synchronized
    fun refuse(effect: EffectId, instead: EffectId) {
        if (wanted.effect == effect) wanted = Order(instead, 0L, durationNanos)
        if (scene.to != effect) return
        val kept = scene.from ?: instead
        scene = Scene(null, kept, 0L, null)
        if (wanted.effect != kept) start(wanted)
    }

    /** A cena no instante [nanos]. */
    @Synchronized
    fun at(nanos: Long): Scene {
        val s = scene
        if (s.changing && s.startNanos != 0L && nanos - s.startNanos >= s.order!!.duration) {
            if (wanted.effect == s.to) scene = Scene(null, s.to, 0L, null) else start(wanted)
        }
        return scene
    }

    /** Quanto de [Scene.to] já chegou, de 0 a 1, com começo e fim suaves. */
    fun progress(scene: Scene, nanos: Long): Float {
        if (!scene.changing) return 1f
        if (scene.startNanos == 0L) return 0f
        val t = ((nanos - scene.startNanos).toFloat() / scene.order!!.duration).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
