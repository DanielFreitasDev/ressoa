package app.ressoa.songs.tones

import org.junit.Assume.assumeTrue
import java.io.File
import kotlin.test.Test

/**
 * Escreve os toques em `src/main/assets/tones` e o som e as medidas deles em `build/toques`. Só roda quando pedido, com o motor já
 * compilado por tools/motor.sh. `RESSOA_TOQUES` leva `todos` ou alguns ids separados por vírgula:
 *
 *     RESSOA_TOQUES=todos tools/g.sh :songs:testDebugUnitTest --tests '*RecordTones*' --rerun
 */
class RecordTones {
    @Test
    fun `grava os toques`() {
        val asked = System.getenv("RESSOA_TOQUES").orEmpty()
        assumeTrue(asked.isNotEmpty())
        Tones.record(Tones.folder, File("build/toques"), if (asked == "todos") emptySet() else asked.split(',').toSet())
    }
}
