package app.ressoa.theory.mix

import app.ressoa.theory.Kit
import kotlin.math.pow

/** O comportamento medido de cada timbre e de cada peça de bateria. */
internal object TimbreLevels {
    private val all: Map<String, TimbreLevel> by lazy { LEVELS.trim().lines().associate(::read) }

    /** Um timbre criado pela pessoa não foi medido: vale o de um som comum que se sustenta. */
    operator fun get(id: String): TimbreLevel = all[id] ?: all.getValue(if (Kit.byId(id) != null) Kit.ACOUSTIC.id else NEUTRAL)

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
