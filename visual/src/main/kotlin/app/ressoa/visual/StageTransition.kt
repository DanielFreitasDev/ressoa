package app.ressoa.visual

/**
 * A troca de um efeito por outro. No Android há duas camadas em threads diferentes (OpenGL embaixo, AGSL em cima); as duas perguntam
 * aqui quem está em cena e quanto da troca já passou, e por isso andam juntas.
 *
 * O relógio da troca só começa quando o efeito novo avisa em [ready] que já desenhou: compilar um shader leva um tempo, e até lá o
 * antigo continua na tela.
 */
class StageTransition(first: EffectId, private val durationNanos: Long = 800_000_000L) {
    /** Quem está em cena. [from] só existe durante a troca; [startNanos] vale zero enquanto o novo se prepara. */
    class Scene(val from: EffectId?, val to: EffectId, val startNanos: Long) {
        val changing: Boolean get() = from != null
    }

    @Volatile
    private var scene = Scene(null, first, 0L)
    private var wanted = first

    /** Pede um efeito. No meio de uma troca, espera ela acabar; de vários pedidos, vale o último. */
    @Synchronized
    fun request(effect: EffectId) {
        wanted = effect
        if (!scene.changing && scene.to != effect) scene = Scene(scene.to, effect, 0L)
    }

    /** O efeito novo já desenhou pelo menos um quadro. */
    @Synchronized
    fun ready(effect: EffectId, nanos: Long) {
        val s = scene
        if (s.changing && s.to == effect && s.startNanos == 0L) scene = Scene(s.from, s.to, nanos)
    }

    /** A cena no instante [nanos]. */
    @Synchronized
    fun at(nanos: Long): Scene {
        val s = scene
        if (s.changing && s.startNanos != 0L && nanos - s.startNanos >= durationNanos) {
            scene = if (wanted == s.to) Scene(null, s.to, 0L) else Scene(s.to, wanted, 0L)
        }
        return scene
    }

    /** Quanto de [Scene.to] já chegou, de 0 a 1, com começo e fim suaves. */
    fun progress(scene: Scene, nanos: Long): Float {
        if (!scene.changing) return 1f
        if (scene.startNanos == 0L) return 0f
        val t = ((nanos - scene.startNanos).toFloat() / durationNanos).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
