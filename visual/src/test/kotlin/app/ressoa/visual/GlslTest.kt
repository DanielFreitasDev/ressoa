package app.ressoa.visual

import app.ressoa.visual.gl.FullScreen
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlDissolve
import app.ressoa.visual.gl.GlProgram
import java.io.File
import java.io.IOException
import java.lang.reflect.Proxy
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue

/**
 * A placa de vídeo do computador aceita mais do que a norma permite, e cada marca de celular é rígida em um ponto diferente. Aqui os
 * programas dos efeitos passam pelo compilador de referência da Khronos e pelos limites que todo aparelho com OpenGL ES 3.1 garante. Não
 * precisa de placa nenhuma: um [Gl] de mentira anota o que cada efeito manda compilar.
 */
class GlslTest {
    private class Program(val name: String, val parts: Map<String, String>)

    private val programs: List<Program> by lazy {
        val all = Effects.all.flatMap { entry ->
            recorded(entry.id.name.lowercase()) { gl ->
                val shader = entry.shader
                // A água é escrita para a Skia; aqui vai a versão que o laboratório desenha.
                if (shader == null) Effects.createGl(entry.id).create(gl)
                else GlProgram.draw(gl, FullScreen.VERTEX, ShaderSource.glsl(shader()))
            }
        }
        all + recorded("troca") { GlDissolve(it) }
    }

    private fun recorded(name: String, create: (Gl) -> Unit): List<Program> {
        val kinds = ArrayList<Int>()
        val sources = HashMap<Int, String>()
        val linked = ArrayList<MutableList<Int>>()
        val gl = Proxy.newProxyInstance(Gl::class.java.classLoader, arrayOf(Gl::class.java)) { _, method, args ->
            when (method.name) {
                "createShader" -> kinds.apply { add(args[0] as Int) }.lastIndex
                "shaderSource" -> sources[args[0] as Int] = args[1] as String
                "createProgram" -> linked.apply { add(ArrayList()) }.lastIndex
                "attachShader" -> linked[args[0] as Int].add(args[1] as Int)
                else -> when (method.returnType) {
                    Boolean::class.javaPrimitiveType -> true
                    Int::class.javaPrimitiveType -> 1
                    String::class.java -> ""
                    else -> null
                }
            }
        } as Gl
        create(gl)
        return linked.mapIndexed { i, shaders ->
            Program("$name-$i", shaders.associate { STAGES.getValue(kinds[it]) to sources.getValue(it) })
        }
    }

    @Test
    fun `o compilador de referencia aceita todos os programas`() {
        assertTrue(programs.size > 30, "só ${programs.size} programas")
        assumeTrue("falta o glslangValidator (pacote glslang-tools)", installed())
        val folder = File("build/glsl").apply { mkdirs() }
        val problems = programs.mapNotNull { program ->
            val files = program.parts.map { (stage, source) -> File(folder, "${program.name}.$stage").apply { writeText(source) }.path }
            val (code, said) = run(listOf("glslangValidator", "-l") + files)
            if (code == 0) null else "${program.name}:\n$said"
        }
        assertEquals("", problems.joinToString("\n"))
    }

    /** Mali não lê bloco de dados no vértice, e a norma só garante 128 pontos por grupo de cálculo. */
    @Test
    fun `nenhum programa passa do que todo aparelho garante`() {
        for (program in programs) for ((stage, source) in program.parts) {
            val code = source.lines().joinToString("\n") { it.substringBefore("//") }
            val group = Regex("""local_size_\w\s*=\s*(\d+)""").findAll(code).fold(1) { all, m -> all * m.groupValues[1].toInt() }
            assertTrue(group <= 128, "${program.name}.$stage: grupo de $group")
            val block = Regex("""\bbuffer\s+\w+\s*\{""").containsMatchIn(code)
            assertTrue(!block || stage == "comp", "${program.name}.$stage lê um bloco de dados")
        }
    }

    /** Contas que a norma deixa sem resultado: a placa do computador responde o esperado, e outra pode responder "não é número". */
    @Test
    fun `nenhum programa faz conta sem resultado definido`() {
        for (program in programs) for ((stage, source) in program.parts) {
            val code = source.lines().joinToString("\n") { it.substringBefore("//") }
            for (args in calls(code, "smoothstep")) {
                val (from, to) = args.take(2).map { it.toDoubleOrNull() }
                assertTrue(from == null || to == null || from < to, "${program.name}.$stage: transição ao contrário em $args")
            }
            for (args in calls(code, "pow")) {
                assertTrue(args[1] != "2.0", "${program.name}.$stage: a base de pow$args pode ser negativa; use o produto")
            }
            assertTrue("BitsToFloat" !in code, "${program.name}.$stage guarda inteiro nos bits de um decimal: use Glsl.PAIR")
        }
    }

    /** Os argumentos de cada chamada de [name]. */
    private fun calls(code: String, name: String): List<List<String>> = Regex("""\b$name\(""").findAll(code).map { call ->
        val args = arrayListOf(StringBuilder())
        var depth = 1
        var at = call.range.last + 1
        while (depth > 0) {
            val c = code[at++]
            if (c == '(') depth++
            if (c == ')') depth--
            if (c == ',' && depth == 1) args += StringBuilder() else if (depth > 0) args.last().append(c)
        }
        args.map { it.trim().toString() }
    }.toList()

    private fun installed() = try {
        run(listOf("glslangValidator", "--version")).first == 0
    } catch (_: IOException) {
        false
    }

    private fun run(command: List<String>): Pair<Int, String> {
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        val said = process.inputStream.bufferedReader().readText()
        check(process.waitFor(30, TimeUnit.SECONDS)) { "$command não terminou" }
        return process.exitValue() to said
    }

    private companion object {
        val STAGES = mapOf(Gl.VERTEX_SHADER to "vert", Gl.FRAGMENT_SHADER to "frag", Gl.COMPUTE_SHADER to "comp")
    }
}
