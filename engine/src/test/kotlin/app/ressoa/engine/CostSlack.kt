package app.ressoa.engine

import java.io.File

/**
 * Quanto o limite de custo de um teste pode esticar. Ele foi medido em um Ryzen 5 4600G, e lá não estica nada. Em outro processador a
 * proporção entre as contas é outra, com o mesmo código: fora daqui, o teste só acusa o que ficou uma vez e meia mais caro. O motor em
 * C++ usa a mesma regra, em `host/palco.h`.
 */
internal val costSlack: Double by lazy {
    val processor = File("/proc/cpuinfo")
    val measured = processor.exists() && processor.useLines { lines -> lines.any { it.startsWith("model name") && "Ryzen 5 4600G" in it } }
    if (measured) 1.0 else 1.5
}
