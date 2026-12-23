package app.ressoa.feature.settings

import app.ressoa.songs.Words
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.InputStream

/** De quem é tudo o que o app usa. O arquivo sai de `tools/creditos.py`: não se escreve à mão. */
@Serializable
internal class Credits(
    val recordings: List<Recording>,
    val scores: List<Collection>,
    val references: List<Reference>,
    val font: Library,
    val libraries: List<Library>,
    val licenses: List<License>,
) {
    fun license(id: String): License = licenses.first { it.id == id }

    /** Gravações de um mesmo acervo. [license] é uma das licenças com texto no app; sem ela, [terms] diz a permissão. */
    @Serializable
    class Recording(
        val names: List<String>,
        val house: Words? = null,
        val library: String,
        val url: String,
        val license: String? = null,
        val terms: Words? = null,
        val sounds: List<Sound>,
    )

    /** Um instrumento gravado: [id] é o do timbre ou o da bateria no app. */
    @Serializable
    class Sound(val id: String, val name: Words)

    /** Acervo de partituras, com o número de músicas que passaram por ele e as licenças abertas das edições. */
    @Serializable
    class Collection(val name: Words, val url: String, val songs: Int, val licenses: List<String>)

    /** Texto que ensinou a sintetizar um som ou a escrever um ritmo. */
    @Serializable
    class Reference(val title: String, val author: String, val place: String, val url: String, val use: Words)

    /** Um projeto de código aberto, ou a letra. [parts] são as peças dele no APK, com a versão. */
    @Serializable
    class Library(val name: String, val author: String, val license: String, val url: String, val parts: List<String> = emptyList())

    @Serializable
    class License(val id: String, val name: String, val url: String)

    companion object {
        const val FOLDER = "credits"

        fun read(file: InputStream): Credits = Json.decodeFromString(file.bufferedReader().readText())

        fun licensePath(id: String) = "$FOLDER/licenses/$id.txt"
    }
}

/** Os parágrafos e itens de uma licença sem as quebras de linha de terminal: na tela, quem quebra a linha é a largura do celular. */
internal fun licenseParagraphs(text: String): List<String> =
    text.trim().split(Regex("""\n\s*\n|\n(?=\s*\* )"""))
        .map { it.lines().joinToString(" ") { line -> line.trim() } }
        .filter { it.any(Char::isLetterOrDigit) }

/** O endereço como se lê em voz alta: sem protocolo, sem `www` e sem a barra do fim. */
internal fun shortAddress(url: String): String = url.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')
