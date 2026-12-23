package app.ressoa.theory.mix

import app.ressoa.theory.Kit
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow

/** O comportamento medido de cada timbre e de cada peça de bateria. */
object TimbreLevels {
    private val all: Map<String, TimbreLevel> by lazy { LEVELS.trim().lines().associate(::read) }
    private val heard = ConcurrentHashMap<String, TimbreLevel>()

    /**
     * Um timbre criado pela pessoa vale o que [set] guardou e, antes disso, o de um som comum que se sustenta. O comum serve para não
     * errar feio, mas não para trocar de timbre: um som que entra devagar ou morre sozinho fica até 11 LU longe dele.
     */
    internal operator fun get(id: String): TimbreLevel =
        all[id] ?: heard[id] ?: all.getValue(if (Kit.byId(id) != null) Kit.ACOUSTIC.id else NEUTRAL)

    /** Guarda a medida de um timbre criado pela pessoa, feita por quem tem o motor. Vale até o app fechar. */
    operator fun set(id: String, level: TimbreLevel) {
        heard[id] = level
    }

    /** Uma linha: id, dB por dobro de força, segundos de solta e, para cada altura, a energia acumulada em dB. */
    private fun read(line: String): Pair<String, TimbreLevel> {
        val (head, curves) = line.split(" | ", limit = 2)
        val (id, touch, release) = head.split(' ')
        val byPitch = curves.split(" | ").map { it.split(' ') }
        return id to TimbreLevel(
            pitches = IntArray(byPitch.size) { byPitch[it][0].toInt() },
            energy = Array(byPitch.size) { k -> DoubleArray(TimbreLevel.TIMES.size) { 10.0.pow(byPitch[k][it + 1].toDouble() / 10) } },
            touch = touch.toDouble(),
            release = release.toDouble(),
        )
    }

    private const val NEUTRAL = "lead-soft"
}
