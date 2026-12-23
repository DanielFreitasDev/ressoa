package app.ressoa.feature.play

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Os bichos em poucas linhas de areia. A cara cabe em um círculo de raio 1 em volta da origem. As partes que se mexem sozinhas
 * são a boca, os olhos e as duas orelhas; o resto é a cabeça.
 */
internal object Faces {
    const val HEAD = 0
    const val MOUTH = 1
    const val EYES = 2
    const val LEFT_EAR = 3
    const val RIGHT_EAR = 4
    const val PARTS = 5

    private const val STEP = 0.021f

    private fun face(seed: Int, lines: FigureBuilder.() -> Unit) = figure(seed, STEP, STEP * 0.42f) {
        dust()
        lines()
    }

    /** Um pouco de areia espalhada dentro da cara dá corpo ao desenho. */
    private fun FigureBuilder.dust() {
        weight = 0.3f
        fill(0f, 0.08f, 0.50f, 0.56f, 0.13f)
        weight = 1f
    }

    /** Faz a mesma linha dos dois lados: [side] vale -1 à esquerda e 1 à direita. */
    private inline fun FigureBuilder.both(leftPart: Int = part, rightPart: Int = part, draw: FigureBuilder.(Float) -> Unit) {
        val before = part
        part = leftPart
        draw(-1f)
        part = rightPart
        draw(1f)
        part = before
    }

    private fun FigureBuilder.eyes(x: Float, y: Float, r: Float) {
        part = EYES
        both { side -> eye(side * x, y, r, r * 1.15f) }
        part = HEAD
    }

    /** Uma boca que abre: a elipse fica achatada em um risco até o bicho falar. */
    private fun FigureBuilder.mouth(y: Float, rx: Float, ry: Float, tongue: Boolean = true) {
        part = MOUTH
        arc(0f, y, rx, ry)
        arc(0f, y, rx * 0.97f, ry * 0.94f)
        if (tongue) arc(0f, y + ry * 0.95f, rx * 0.55f, ry * 0.55f, 195f, 345f)
        part = HEAD
    }

    val cow = face(101) {
        bend(-0.34f, -0.60f, -0.56f, -0.40f, -0.44f, 0.02f, -0.46f, 0.26f)
        bend(0.34f, -0.60f, 0.56f, -0.40f, 0.44f, 0.02f, 0.46f, 0.26f)
        bend(-0.34f, -0.60f, -0.18f, -0.70f, 0.18f, -0.70f, 0.34f, -0.60f)
        arc(0f, 0.44f, 0.56f, 0.32f)
        both { side ->
            bend(side * 0.30f, -0.62f, side * 0.44f, -0.76f, side * 0.62f, -0.80f, side * 0.56f, -1.02f)
            bend(side * 0.42f, -0.52f, side * 0.62f, -0.60f, side * 0.78f, -0.80f, side * 0.56f, -1.02f)
            fill(side * 0.22f, 0.36f, 0.07f, 0.05f, 4f)
        }
        both(LEFT_EAR, RIGHT_EAR) { side ->
            bend(side * 0.47f, -0.40f, side * 0.72f, -0.66f, side * 1.04f, -0.56f, side * 1.08f, -0.34f)
            bend(side * 0.47f, -0.28f, side * 0.72f, -0.10f, side * 0.98f, -0.16f, side * 1.08f, -0.34f)
        }
        weight = 0.42f
        fill(0.25f, -0.27f, 0.20f, 0.25f, 0.9f, turn = 14f)
        weight = 1f
        eyes(0.24f, -0.20f, 0.062f)
        mouth(0.62f, 0.24f, 0.20f)
    }

    val dog = face(102) {
        bend(-0.52f, -0.48f, -0.30f, -0.74f, 0.30f, -0.74f, 0.52f, -0.48f)
        bend(-0.52f, 0.02f, -0.60f, 0.46f, -0.34f, 0.72f, 0f, 0.72f)
        bend(0.52f, 0.02f, 0.60f, 0.46f, 0.34f, 0.72f, 0f, 0.72f)
        both(LEFT_EAR, RIGHT_EAR) { side ->
            bend(side * 0.50f, -0.50f, side * 0.92f, -0.72f, side * 1.10f, -0.10f, side * 0.92f, 0.28f)
            bend(side * 0.92f, 0.28f, side * 0.70f, 0.44f, side * 0.58f, 0.10f, side * 0.52f, -0.28f)
            weight = 0.55f
            fill(side * 0.80f, -0.12f, 0.17f, 0.36f, 0.55f, turn = side * -10f)
            weight = 1f
        }
        fill(0f, 0.08f, 0.15f, 0.10f, 2.6f)
        line(0f, 0.16f, 0f, 0.30f)
        both { side -> bend(0f, 0.30f, side * 0.06f, 0.42f, side * 0.26f, 0.42f, side * 0.32f, 0.28f) }
        eyes(0.24f, -0.18f, 0.07f)
        both { side -> bend(side * 0.14f, -0.38f, side * 0.20f, -0.44f, side * 0.30f, -0.43f, side * 0.35f, -0.36f) }
        mouth(0.47f, 0.17f, 0.21f)
    }

    val cat = face(103) {
        bend(-0.66f, -0.34f, -0.90f, 0.14f, -0.66f, 0.66f, 0f, 0.66f)
        bend(0.66f, -0.34f, 0.90f, 0.14f, 0.66f, 0.66f, 0f, 0.66f)
        bend(-0.24f, -0.56f, -0.10f, -0.60f, 0.10f, -0.60f, 0.24f, -0.56f)
        both(LEFT_EAR, RIGHT_EAR) { side ->
            bend(side * 0.66f, -0.34f, side * 0.70f, -0.60f, side * 0.68f, -0.84f, side * 0.62f, -1.0f)
            bend(side * 0.62f, -1.0f, side * 0.48f, -0.86f, side * 0.34f, -0.70f, side * 0.24f, -0.56f)
            weight = 0.6f
            line(side * 0.55f, -0.80f, side * 0.53f, -0.52f)
            line(side * 0.55f, -0.80f, side * 0.38f, -0.60f)
            weight = 1f
        }
        both { side ->
            line(side * 0.36f, 0.20f, side * 0.98f, 0.08f)
            line(side * 0.36f, 0.27f, side * 1.02f, 0.28f)
            line(side * 0.36f, 0.34f, side * 0.96f, 0.48f)
            bend(0f, 0.22f, side * 0.03f, 0.36f, side * 0.18f, 0.36f, side * 0.22f, 0.26f)
        }
        fill(0f, 0.15f, 0.07f, 0.05f, 3.5f)
        // O risco no meio do olho é o que faz um gato ser gato.
        part = EYES
        both { side ->
            arc(side * 0.29f, -0.08f, 0.13f, 0.12f)
            eye(side * 0.29f, -0.08f, 0.045f, 0.105f, 0.13f, 0.12f)
        }
        part = HEAD
        weight = 0.75f
        for (i in -1..1) line(i * 0.10f, -0.56f, i * 0.07f, -0.38f)
        weight = 1f
        mouth(0.43f, 0.12f, 0.14f)
    }

    val sheep = face(104) {
        val curls = 13
        for (i in 0 until curls) {
            val a = Math.toRadians(152.0 + 236.0 * i / (curls - 1))
            val cx = 0.66f * cos(a).toFloat()
            val cy = -0.26f + 0.60f * sin(a).toFloat()
            arc(cx, cy, 0.17f, 0.17f, -70f, 250f, Math.toDegrees(a).toFloat())
        }
        weight = 0.6f
        for (i in 0 until 7) arc(-0.42f + 0.14f * i, -0.62f + 0.045f * abs(i - 3), 0.10f, 0.10f, 10f, 200f, i * 50f)
        weight = 1f
        bend(-0.36f, -0.30f, -0.42f, 0.24f, -0.28f, 0.70f, 0f, 0.72f)
        bend(0.36f, -0.30f, 0.42f, 0.24f, 0.28f, 0.70f, 0f, 0.72f)
        bend(-0.36f, -0.30f, -0.18f, -0.44f, 0.18f, -0.44f, 0.36f, -0.30f)
        both(LEFT_EAR, RIGHT_EAR) { side ->
            bend(side * 0.38f, -0.04f, side * 0.62f, -0.10f, side * 0.92f, 0.06f, side * 0.90f, 0.28f)
            bend(side * 0.38f, 0.08f, side * 0.58f, 0.30f, side * 0.76f, 0.36f, side * 0.90f, 0.28f)
        }
        eyes(0.18f, -0.04f, 0.055f)
        both { side -> line(side * 0.09f, 0.29f, side * 0.015f, 0.36f) }
        line(0f, 0.36f, 0f, 0.43f)
        mouth(0.52f, 0.12f, 0.13f)
    }

    val duck = face(105) {
        arc(0f, -0.14f, 0.58f, 0.60f, -205f, 25f)
        bend(-0.42f, 0.42f, -0.40f, 0.58f, -0.52f, 0.74f, -0.68f, 0.88f)
        bend(0.42f, 0.42f, 0.40f, 0.58f, 0.52f, 0.74f, 0.68f, 0.88f)
        // O topete.
        bend(0f, -0.73f, -0.04f, -0.90f, -0.16f, -1.0f, -0.24f, -0.96f)
        bend(0f, -0.73f, 0.02f, -0.92f, 0.04f, -1.04f, 0.14f, -1.06f)
        // Bico de cima; o de baixo é a parte que abre.
        bend(-0.48f, 0.24f, -0.50f, 0.04f, -0.16f, 0.06f, 0f, -0.08f)
        bend(0.48f, 0.24f, 0.50f, 0.04f, 0.16f, 0.06f, 0f, -0.08f)
        bend(-0.48f, 0.24f, -0.38f, 0.46f, 0.38f, 0.46f, 0.48f, 0.24f)
        weight = 0.6f
        fill(0f, 0.22f, 0.36f, 0.12f, 0.5f)
        weight = 1f
        both { side -> fill(side * 0.09f, 0.10f, 0.026f, 0.020f, 5f) }
        eyes(0.27f, -0.28f, 0.075f)
        part = MOUTH
        bend(-0.38f, 0.34f, -0.26f, 0.66f, 0.26f, 0.66f, 0.38f, 0.34f)
        bend(-0.36f, 0.34f, -0.24f, 0.63f, 0.24f, 0.63f, 0.36f, 0.34f)
        part = HEAD
    }

    val frog = face(106) {
        bend(-0.78f, -0.18f, -1.02f, 0.30f, -0.62f, 0.70f, 0f, 0.70f)
        bend(0.78f, -0.18f, 1.02f, 0.30f, 0.62f, 0.70f, 0f, 0.70f)
        bend(-0.20f, -0.40f, -0.08f, -0.44f, 0.08f, -0.44f, 0.20f, -0.40f)
        both { side ->
            arc(side * 0.46f, -0.46f, 0.29f, 0.30f, if (side < 0) 130f else -200f, if (side < 0) 380f else 50f)
            bend(0f, 0.14f, side * 0.34f, 0.16f, side * 0.62f, 0.08f, side * 0.74f, -0.06f)
            fill(side * 0.09f, -0.06f, 0.022f, 0.018f, 5f)
        }
        part = EYES
        both { side ->
            arc(side * 0.46f, -0.46f, 0.16f, 0.16f)
            eye(side * 0.46f, -0.46f, 0.12f, 0.06f, 0.16f, 0.16f)
        }
        part = HEAD
        weight = 0.55f
        for ((x, y) in listOf(-0.62f to 0.30f, -0.46f to 0.44f, 0.60f to 0.32f, 0.44f to 0.46f)) arc(x, y, 0.055f, 0.045f)
        weight = 1f
        mouth(0.30f, 0.46f, 0.26f)
    }

    val owl = face(107) {
        bend(-0.62f, -0.62f, -0.92f, 0.0f, -0.80f, 0.90f, 0f, 0.92f)
        bend(0.62f, -0.62f, 0.92f, 0.0f, 0.80f, 0.90f, 0f, 0.92f)
        bend(-0.36f, -0.72f, -0.14f, -0.62f, 0.14f, -0.62f, 0.36f, -0.72f)
        both(LEFT_EAR, RIGHT_EAR) { side ->
            bend(side * 0.62f, -0.62f, side * 0.68f, -0.80f, side * 0.72f, -0.92f, side * 0.74f, -1.04f)
            bend(side * 0.74f, -1.04f, side * 0.60f, -0.96f, side * 0.46f, -0.84f, side * 0.36f, -0.72f)
        }
        both { side ->
            arc(side * 0.31f, -0.28f, 0.30f, 0.31f)
            weight = 0.5f
            arc(side * 0.31f, -0.28f, 0.24f, 0.25f)
            weight = 1f
        }
        part = EYES
        both { side ->
            arc(side * 0.29f, -0.27f, 0.155f, 0.16f)
            eye(side * 0.29f, -0.27f, 0.105f, 0.11f, 0.155f, 0.16f)
        }
        part = HEAD
        weight = 0.7f
        // As penas do peito, em telhado.
        for (row in 0 until 3) for (k in 0..(3 - row)) arc((k - (3 - row) / 2f) * 0.24f, 0.36f + row * 0.17f, 0.11f, 0.11f, 10f, 170f)
        weight = 1f
        bend(-0.09f, -0.10f, -0.05f, -0.14f, 0.05f, -0.14f, 0.09f, -0.10f)
        both { side -> line(side * 0.09f, -0.10f, 0f, 0.06f) }
        part = MOUTH
        bend(-0.08f, 0.02f, -0.07f, 0.22f, 0.07f, 0.22f, 0.08f, 0.02f)
        part = HEAD
    }

    val pig = face(108) {
        arc(0f, 0.04f, 0.74f, 0.70f)
        both(LEFT_EAR, RIGHT_EAR) { side ->
            bend(side * 0.20f, -0.62f, side * 0.34f, -0.86f, side * 0.62f, -1.0f, side * 0.84f, -0.90f)
            bend(side * 0.84f, -0.90f, side * 0.90f, -0.66f, side * 0.84f, -0.44f, side * 0.64f, -0.32f)
            // A ponta dobrada para a frente.
            weight = 0.8f
            bend(side * 0.84f, -0.90f, side * 0.66f, -0.76f, side * 0.56f, -0.56f, side * 0.58f, -0.38f)
            weight = 1f
        }
        arc(0f, 0.16f, 0.31f, 0.22f)
        both { side -> fill(side * 0.11f, 0.16f, 0.052f, 0.085f, 3.4f) }
        eyes(0.34f, -0.20f, 0.060f)
        weight = 0.5f
        both { side -> fill(side * 0.50f, 0.18f, 0.12f, 0.10f, 0.8f) }
        weight = 1f
        mouth(0.52f, 0.17f, 0.12f)
    }

    /** O grandão grave do jogo. A tromba é a parte da boca: levanta quando ele soa. */
    val elephant = figure(109, 0.0125f, 0.0062f) {
        weight = 0.3f
        fill(0f, -0.24f, 0.44f, 0.46f, 0.12f)
        weight = 1f
        bend(-0.42f, -0.56f, -0.24f, -0.80f, 0.24f, -0.80f, 0.42f, -0.56f)
        bend(-0.42f, -0.56f, -0.52f, -0.30f, -0.48f, 0.06f, -0.22f, 0.26f)
        bend(0.42f, -0.56f, 0.52f, -0.30f, 0.48f, 0.06f, 0.22f, 0.26f)
        both(LEFT_EAR, RIGHT_EAR) { side ->
            bend(side * 0.42f, -0.54f, side * 0.72f, -0.88f, side * 1.18f, -0.70f, side * 1.14f, -0.20f)
            bend(side * 1.14f, -0.20f, side * 1.10f, 0.24f, side * 0.72f, 0.36f, side * 0.46f, 0.02f)
            weight = 0.6f
            bend(side * 0.60f, -0.46f, side * 0.84f, -0.64f, side * 1.02f, -0.46f, side * 0.98f, -0.16f)
            bend(side * 0.98f, -0.16f, side * 0.92f, 0.10f, side * 0.74f, 0.16f, side * 0.60f, -0.02f)
            weight = 1f
        }
        both { side ->
            bend(side * 0.27f, 0.20f, side * 0.36f, 0.36f, side * 0.42f, 0.46f, side * 0.54f, 0.50f)
            bend(side * 0.20f, 0.26f, side * 0.30f, 0.46f, side * 0.40f, 0.54f, side * 0.54f, 0.50f)
        }
        eyes(0.27f, -0.24f, 0.05f)
        part = MOUTH
        bend(-0.15f, -0.06f, -0.15f, 0.36f, -0.16f, 0.60f, -0.04f, 0.84f)
        bend(0.15f, -0.06f, 0.14f, 0.36f, 0.10f, 0.56f, 0.18f, 0.72f)
        bend(-0.04f, 0.84f, 0.04f, 0.94f, 0.22f, 0.92f, 0.28f, 0.80f)
        bend(0.18f, 0.72f, 0.21f, 0.76f, 0.26f, 0.76f, 0.28f, 0.80f)
        weight = 0.7f
        for (i in 0 until 5) bend(-0.145f, 0.10f + i * 0.13f, -0.06f, 0.16f + i * 0.13f, 0.06f, 0.16f + i * 0.13f, 0.13f, 0.10f + i * 0.13f)
        weight = 1f
        part = HEAD
    }

    /** O pequenino agudo do jogo, de lado, com o bico para a esquerda. */
    val bird = figure(110, 0.040f, 0.015f) {
        bend(-0.62f, -0.40f, -0.50f, -0.86f, 0.10f, -0.86f, 0.16f, -0.34f)
        bend(0.16f, -0.34f, 0.40f, -0.20f, 0.74f, -0.14f, 1.12f, -0.36f)
        bend(1.12f, -0.36f, 0.96f, 0.40f, 0.40f, 0.76f, -0.06f, 0.70f)
        bend(-0.06f, 0.70f, -0.62f, 0.60f, -0.76f, 0.04f, -0.62f, -0.40f)
        bend(0.02f, 0.02f, 0.26f, -0.06f, 0.56f, 0.02f, 0.74f, 0.12f)
        bend(0.02f, 0.02f, 0.06f, 0.40f, 0.44f, 0.46f, 0.74f, 0.12f)
        line(-0.10f, 0.70f, -0.12f, 0.98f)
        line(0.14f, 0.68f, 0.14f, 0.98f)
        line(-0.64f, -0.36f, -0.98f, -0.34f)
        line(-0.62f, -0.50f, -0.98f, -0.34f)
        part = EYES
        eye(-0.30f, -0.44f, 0.075f, 0.085f)
        part = MOUTH
        line(-0.64f, -0.33f, -0.92f, -0.16f)
        line(-0.60f, -0.18f, -0.92f, -0.16f)
        part = HEAD
    }
}
