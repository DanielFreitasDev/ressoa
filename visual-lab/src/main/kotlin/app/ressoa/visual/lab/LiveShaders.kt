package app.ressoa.visual.lab

import java.io.File

/**
 * Relê os shaders dos arquivos `.kt` sem recompilar: ajustar uma cor não pode custar minutos de Gradle.
 *
 * Todo shader do projeto é um `const val NOME = """..."""`. Aqui o texto compilado de cada um é trocado pelo que está no arquivo agora.
 * Vale só para o texto dos shaders; mudou Kotlin ou criou constante nova, precisa compilar.
 */
object LiveShaders {
    private val changes = ArrayList<Pair<String, String>>()

    fun load(sources: File) {
        changes.clear()
        sources.walk().filter { it.extension == "kt" }.forEach { file ->
            val text = file.readText()
            val pack = Regex("""^package ([\w.]+)""", RegexOption.MULTILINE).find(text)?.groupValues?.get(1) ?: return@forEach
            val owners = Regex("""^(?:class|object) (\w+)""", RegexOption.MULTILINE).findAll(text).toList()
            Regex("const val (\\w+) = \"\"\"(.*?)\"\"\"", RegexOption.DOT_MATCHES_ALL).findAll(text).forEach { match ->
                val (name, fresh) = match.destructured
                // A constante é da última classe aberta antes dela: um arquivo pode ter duas com o mesmo nome.
                val owner = owners.lastOrNull { it.range.first < match.range.first }?.groupValues?.get(1) ?: return@forEach
                val compiled = runCatching {
                    Class.forName("$pack.$owner").getDeclaredField(name).apply { isAccessible = true }.get(null) as String
                }.getOrNull()
                if (compiled != null && compiled != fresh) changes += compiled to fresh
            }
        }
        if (changes.isNotEmpty()) println("shaders relidos do código: ${changes.size}")
    }

    fun refresh(source: String): String = changes.fold(source) { text, (old, new) -> text.replace(old, new) }
}
