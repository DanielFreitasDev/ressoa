package app.ressoa.engine.factory

import app.ressoa.theory.TimbreFamily
import app.ressoa.theory.compose.Rng
import kotlin.math.abs

/** Um timbre que o inventor criou, já medido e aprovado. */
data class Invented(
    val design: TimbreDesign,
    val family: TimbreFamily,
    val pt: String,
    val en: String,
    /** A nota em que ele se mostra melhor: use-a para tocar a prévia. */
    val note: Int,
)

/**
 * Cria timbres sozinho. Sorteia por receitas musicais, toca o resultado fora do tempo real em três alturas e descarta o que sair
 * estridente, abafado, fraco, desafinado ou parecido demais com o que já mostrou.
 *
 * A mesma [seed] dá a mesma sequência de respostas. Guarde um inventor por tela aberta, e não um por toque: é ele que se lembra
 * do que já mostrou. [invent] e [relatives] demoram (décimos de segundo): chame fora da thread da interface, uma de cada vez.
 */
class Inventor(seed: Long) {
    private val rng = Rng(seed)
    private val naming = Naming()
    private val lately = ArrayDeque<Pair<Recipe, SoundCheck>>()

    /** Tudo o que a sessão já mostrou, inventado ou parente. Cada medida ocupa poucos KB. */
    private val shown = ArrayList<SoundCheck>()

    /** Quantos sorteios foram medidos e quantos descartados, por motivo. */
    internal var tried = 0
        private set
    internal val refused = HashMap<Refusal, Int>()

    /** Um timbre novo, de um jeito que não saiu nas últimas [REST] vezes: quem aperta o botão espera surpresa. */
    @Synchronized
    fun invent(): Invented {
        val last = lately.takeLast(REST).map { it.first }
        // Com muita coisa já mostrada, pode não haver lugar vago: aí vale o mais diferente dos que apareceram.
        var spare: (() -> Invented)? = null
        var farthest = Float.NEGATIVE_INFINITY
        var repeats = 0
        while (true) {
            // Outra receita a cada tentativa: nenhuma família azarada prende o botão.
            val recipe = rng.pick(Recipe.entries.filter { it !in last })
            val design = recipe.build(rng)
            val check = listen(design, recipe) ?: continue
            if (lately.any { (_, other) -> check.distance(other) < LEAST_NEW }) {
                refuse(Refusal.ALIKE)
                continue
            }
            val near = shown.minOfOrNull(check::distance) ?: Float.MAX_VALUE
            if (near >= LEAST_OLD) {
                if (holds(design, recipe)) return show(design, recipe, check)
                continue
            }
            refuse(Refusal.ALIKE)
            if (near > farthest && holds(design, recipe)) {
                farthest = near
                spare = { show(design, recipe, check) }
            }
            // Quem quase não se distingue de um antigo só serve se a sessão já encheu mesmo.
            if (++repeats >= (if (farthest >= LEAST_KIN) PATIENCE else 3 * PATIENCE) && spare != null) return spare()
        }
    }

    private fun show(design: TimbreDesign, recipe: Recipe, check: SoundCheck): Invented {
        lately.addLast(recipe to check)
        if (lately.size > REST) lately.removeFirst()
        shown += check
        return invented(design, recipe, check)
    }

    /**
     * Quatro parentes de [of], diferentes entre si e dele: um mais claro, um mais escuro, um com outro começo e fim e um com outro
     * corpo. Serve a qualquer desenho, também aos feitos à mão.
     */
    @Synchronized
    fun relatives(of: TimbreDesign): List<Invented> {
        val recipe = Recipe.closest(of)
        val origin = measure(of, recipe.middle)
        val found = ArrayList<Pair<TimbreDesign, SoundCheck>>()
        for (path in Kinship.entries) {
            var strength = 1f
            var best: Pair<TimbreDesign, SoundCheck>? = null
            var miss = Float.MAX_VALUE
            for (attempt in 0 until KIN_ATTEMPTS) {
                val design = path.vary(of, strength, rng)
                if (design == of) continue
                val check = measure(design, recipe.middle)
                tried++
                val near = check.distance(origin)
                val nearest = found.minOfOrNull { it.second.distance(check) } ?: Float.MAX_VALUE
                val away = maxOf(LEAST_KIN - near, near - MOST_KIN, LEAST_KIN - nearest, 0f) + 10 * worse(check, origin, recipe)
                if (away < miss) {
                    miss = away
                    best = design to check
                }
                if (away <= 0f) break
                strength = (strength * if (near > MOST_KIN) 0.7f else 1.3f).coerceIn(0.1f, 4f)
            }
            found += best ?: (of.with(Knob.CUT, of[Knob.CUT] * 0.7f) to origin)
        }
        shown += found.map { it.second }
        return found.map { (design, check) -> invented(design, recipe, check) }
    }

    private fun invented(design: TimbreDesign, recipe: Recipe, check: SoundCheck): Invented {
        val (pt, en) = naming.name(recipe, design, check, rng)
        return Invented(design, recipe.family, pt, en, recipe.middle.toInt())
    }

    private fun measure(design: TimbreDesign, note: Float) =
        SoundCheck.of(design.patch(), note, DesignSound.steady(design), DesignSound.holdSeconds(design))

    /** A medida na nota do meio, se o desenho passar nela. É a que mais reprova, e por isso vem antes das outras duas. */
    private fun listen(design: TimbreDesign, recipe: Recipe): SoundCheck? {
        tried++
        val middle = measure(design, recipe.middle)
        val why = fault(middle) ?: taste(middle, recipe) ?: return middle
        return refuse(why)
    }

    /** O desenho também soa bem na nota mais grave e na mais aguda da receita. */
    private fun holds(design: TimbreDesign, recipe: Recipe) = listOf(recipe.notes.first(), recipe.notes.last()).all { note ->
        val fault = fault(measure(design, note))
        if (fault != null) refuse(fault)
        fault == null
    }

    private fun refuse(why: Refusal): SoundCheck? {
        refused.merge(why, 1, Int::plus)
        return null
    }

    /** Quanto um parente ficou pior que o original no que incomoda o ouvido. Zero se não piorou ou se continua bom. */
    private fun worse(check: SoundCheck, origin: SoundCheck, recipe: Recipe): Float {
        val broken = if (fault(check) != null && fault(origin) == null) 1f else 0f
        val taste = if (taste(check, recipe) != null && taste(origin, recipe) == null) 0.5f else 0f
        return broken + taste
    }

    internal enum class Refusal { WEAK, LOUD, OUT_OF_TUNE, OFFSET, CLICK, SHRILL, MUFFLED, ROUGH, ALIKE }

    internal companion object {
        /** Distância mínima até os últimos inventados, em dB. */
        const val LEAST_NEW = 7f

        /** Até o resto da sessão basta ser claramente outro som: a memória dele já esfriou, e exigir mais faz o botão demorar. */
        const val LEAST_OLD = 5f

        /** Um parente difere do original o bastante para se ouvir, e menos do que dois sons de famílias diferentes. */
        const val LEAST_KIN = 3f
        const val MOST_KIN = 11f
        private const val KIN_ATTEMPTS = 8

        /** Quantos jeitos, dos 14, esperam a vez. Com menos, os mais recusados (o baixo) quase não aparecem. */
        private const val REST = 10

        /** Quantos sorteios bons, mas parecidos com algo antigo, valem a espera de quem apertou o botão. */
        private const val PATIENCE = 4

        /** Defeitos que valem para qualquer som. */
        fun fault(check: SoundCheck): Refusal? = when {
            check.loudness < DesignSound.TARGET_LUFS - 1.8 -> Refusal.WEAK
            check.loudness > DesignSound.TARGET_LUFS + 1.8 || check.peakDb > -5f -> Refusal.LOUD
            abs(check.cents) > 4f -> Refusal.OUT_OF_TUNE
            check.offsetDb > -60f -> Refusal.OFFSET
            check.clickDb > 6f -> Refusal.CLICK
            else -> null
        }

        /** O que não combina com a família. */
        fun taste(check: SoundCheck, recipe: Recipe): Refusal? = when {
            check.center > recipe.center.endInclusive || check.presence > recipe.presence || check.air > recipe.air -> Refusal.SHRILL
            check.center < recipe.center.start -> Refusal.MUFFLED
            check.roughness > recipe.roughness -> Refusal.ROUGH
            else -> null
        }
    }
}
