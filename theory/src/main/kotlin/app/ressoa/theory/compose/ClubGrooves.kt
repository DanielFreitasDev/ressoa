package app.ressoa.theory.compose

import app.ressoa.theory.Drum.*

/**
 * Levadas de pista, cada uma com o baixo que nasceu com ela. O comentário diz o que faz o gênero ser reconhecido.
 *
 * Fontes: tamborzão, transcrição de Caceres, Ferrari e Palombini (Revista do IEB 58, 2014, figura 5); jungle e drum and bass,
 * MusicRadar ("How to program 6 different jungle and drum 'n' bass grooves"); 2-step, Native Instruments e Reason Studios;
 * amapiano, Roland e Beats To Rap On; galope do psytrance, Bonedo; chute do hardstyle, EDMProd; demais, verbetes da Wikipédia
 * em inglês sobre cada gênero.
 */
object ClubGrooves {
    private const val FOUR = "X...X...X...X..."
    private const val BACK = "....X.......X..."
    private const val OFF = "..x...x...x...x."

    // Bumbo reto, palma no 2 e no 4, chimbal aberto no contratempo e o aro que "quebra" por cima.
    val CHICAGO = listOf(
        Feel(
            Groove(
                lines = listOf(KICK to FOUR, CLAP to BACK, HAT_OPEN to OFF, HAT_CLOSED to "o,.oo,.oo,.oo,.o"),
                light = listOf(KICK to FOUR, HAT_CLOSED to "..x,..x,..x,..x,"),
                fill = listOf(KICK to "X...X...X..xX...", CLAP to "....X.......X.xx", HAT_OPEN to OFF, SNARE to "..........o..oo."),
                extra = listOf(RIM to "x..x..x...x.x...", TAMBOURINE to "o.xoo.xoo.xoo.xo"),
            ),
            listOf("R..8R..8..R.8..5", "R..8R.8...R.8.a.", "R.8.R..8.8..R.8."),
        ),
    )

    // O mesmo chão do house, mais leve: aro no lugar da caixa, chimbal com balanço, muito espaço.
    val DEEP = listOf(
        Feel(
            Groove(
                lines = listOf(KICK to "X...x...X...x...", CLAP to "....x.......x...", HAT_OPEN to "..o...o...o...x.",
                    HAT_CLOSED to ",.o,,.o,,.o,,.o,"),
                light = listOf(KICK to "x...x...x...x...", HAT_CLOSED to "..o...o...o...o."),
                fill = listOf(KICK to "X...x...X.....x.", CLAP to "....x.......x...", RIM to "...x..x...x..x.x",
                    HAT_CLOSED to "..o,..o,..o,..o,"),
                extra = listOf(RIM to "...x..x......x..|...x..x...x.....", SHAKER to "o,xoo,xoo,xoo,xo",
                    CONGA_OPEN to "..............o.|.........o....x."),
            ),
            listOf("R-----..R-.R--..|R-----..R-..5-a-", "R---..5-R-....R-|R---..5-R-..8-5-"),
        ),
    )

    // Bateria seca de 909 e um baixo de semicolcheias com acentos e oitavas: quem conversa é o filtro.
    val ACID = listOf(
        Feel(
            Groove(
                lines = listOf(KICK to FOUR, CLAP to BACK, HAT_OPEN to OFF, HAT_CLOSED to "xx.xxx.xxx.xxx.x"),
                light = listOf(KICK to FOUR, HAT_CLOSED to "x.o.x.o.x.o.x.o."),
                fill = listOf(KICK to "X...X...X...X.x.", CLAP to "....X..x....X.x.", SNARE to "..........x.xxxx",
                    HAT_OPEN to "..x...x........."),
                extra = listOf(RIDE to "..x...x...x...x.", SNARE_ALT to "...o..o....o..o."),
            ),
            listOf("R.r8.Rr.R8.r.R7.|R.r8.Rr.R8.r5.8.", "Rr.8R.r.R.8rR.7.|Rr.8R.r.R8.rR.a."),
        ),
    )

    // Chimbal de semicolcheias com suingue e acorde metálico fora do tempo.
    val DETROIT = listOf(
        Feel(
            Groove(
                lines = listOf(KICK to FOUR, SNARE to "....x.......x...", HAT_OPEN to OFF, HAT_CLOSED to "xo.ooo.oxo.ooo.o"),
                light = listOf(KICK to FOUR, HAT_CLOSED to "x.o.o.o.x.o.o.o."),
                fill = listOf(KICK to "X...X...X..x..x.", SNARE to "....x..x..x.x..x", HAT_CLOSED to "xo.ooo.o........",
                    TOM_LOW to "............x.x."),
                extra = listOf(RIDE to "x.x.x.x.x.x.x.x.", RIM to "...x..x...x..x..|...x..x....x..x."),
            ),
            listOf("R.r..R.r..R.R.8.|R.r..R.r..R.R.5.", "R..r..r.R..r..8."),
        ),
    )

    // Bumbo distorcido em todos os tempos; o que se ouve entre um e outro é a cauda grave, em três semicolcheias.
    val HARD_TECHNO = listOf(
        Feel(
            Groove(
                lines = listOf(KICK to FOUR, HAT_OPEN to "..X...X...X...X.", HAT_CLOSED to "o.xoo.xoo.xoo.xo", CLAP to BACK),
                light = listOf(KICK to FOUR, HAT_CLOSED to "..x...x...x...x."),
                fill = listOf(KICK to "X...X...X.......", HAT_OPEN to "..X...X.........", CLAP to "....X.......X.X.",
                    TOM_LOW to "........x..x..x."),
                extra = listOf(RIDE to "x.x.x.x.x.x.x.x.", SNARE to ".......o..o....o|.......o..o..o.o"),
            ),
            listOf(".rRr.rRr.rRr.rRr"),
        ),
    )

    // Bumbo reto e contido, chimbal fino; o movimento vem do arpejo.
    val MELODIC = listOf(
        Feel(
            Groove(
                lines = listOf(KICK to FOUR, HAT_OPEN to "..x...x...x...x.", HAT_CLOSED to ",,.,,,.,,,.,,,.,", CLAP to "....o.......o..."),
                light = listOf(KICK to "X...X...X...X...", HAT_CLOSED to "..o...o...o...o."),
                fill = listOf(KICK to "X...X...X...X...", HAT_OPEN to "..x...x...x.....", CLAP to "....o.......o.oo",
                    TOM_MID to "..........x..x.."),
                extra = listOf(RIDE to "..x...x...x...x.", TOM_LOW to "...x......x.....|...x......x..x..", SHAKER to "o,o,o,o,o,o,o,o,"),
            ),
            listOf("..R-..R-..R-..R-|..R-..R-..R-..8-", "R-.R..R-R-.R..8-"),
        ),
    )

    // Poucas peças, cada uma no seu canto do compasso; a graça está no detalhe que muda.
    val MINIMAL = listOf(
        Feel(
            Groove(
                lines = listOf(
                    KICK to FOUR, HAT_CLOSED to "..x...o...x...o.", RIM to "...x......o..x..|...x..o......x..",
                        WOODBLOCK to ".......o........|.........o.....o",
                ),
                light = listOf(KICK to FOUR, HAT_CLOSED to "..o...o...o...o."),
                fill = listOf(KICK to "X...X...X.....x.", RIM to "...x..x..x.x..xx", HAT_OPEN to "......x........."),
                extra = listOf(CLAP to "....x.......x...", SHAKER to ",,o,,,o,,,o,,,o,", CONGA_MUTE to "..........x....o|......o...x....."),
            ),
            listOf("R.....r.R..r....|R.....r.R..r..8.", "R..r....R.....5.|R..r....R..r..a."),
        ),
    )

    // Chimbal aberto no contratempo e baixo que rola entre os bumbos.
    val TRANCE = listOf(
        Feel(
            Groove(
                lines = listOf(KICK to FOUR, CLAP to BACK, HAT_OPEN to "..X...X...X...X.", HAT_CLOSED to "x,.,x,.,x,.,x,.,"),
                light = listOf(KICK to FOUR, HAT_CLOSED to "..x...x...x...x."),
                fill = listOf(KICK to "X...X...X...X...", CLAP to "....X.......X...", HAT_OPEN to "..X...X...X.....",
                    SNARE to "..........x.xxxx"),
                extra = listOf(RIDE to "x...x...x...x...", TAMBOURINE to "o.xoo.xoo.xoo.xo"),
            ),
            listOf(".rRr.rRr.rRr.rR8", "..R...R...R...R8"),
        ),
    )

    // Galope: um bumbo e três notas curtas de baixo em cada tempo, a primeira mais fraca.
    val PSY = listOf(
        Feel(
            Groove(
                lines = listOf(KICK to FOUR, HAT_OPEN to "..x...x...x...x.", HAT_CLOSED to "o.ooo.ooo.ooo.oo", CLAP to "....x.......x..."),
                light = listOf(KICK to FOUR, HAT_CLOSED to "..o...o...o...o."),
                fill = listOf(KICK to "X...X...X.......", HAT_OPEN to "..x...x.........", SNARE to "........x..x..xx",
                    TOM_HIGH to "..........x..x.."),
                extra = listOf(RIDE to "..x...x...x...x.", SHAKER to "xoo,xoo,xoo,xoo,", CONGA_MUTE to "...x..x..x....x."),
            ),
            listOf(".rRR.rRR.rRR.rRR", ".rRR.rRR.rRR.rR7"),
        ),
    )

    // Chão de house com percussão que se soma aos poucos; o baixo empurra em grupos de três.
    val PROGRESSIVE = listOf(
        Feel(
            Groove(
                lines = listOf(KICK to FOUR, CLAP to BACK, HAT_OPEN to OFF, HAT_CLOSED to "o.ooo.ooo.ooo.oo"),
                light = listOf(KICK to FOUR, HAT_CLOSED to "..o...o...o...o."),
                fill = listOf(KICK to "X...X...X.......", CLAP to "....X...X..X..XX", HAT_OPEN to "..x...x........."),
                extra = listOf(SHAKER to "o,xoo,xoo,xoo,xo", RIDE to "x...x...x...x..."),
            ),
            listOf("R--R--R-R--R--R-", "R--R--R-R--R--8-", "..R-..R-..R-..5-"),
        ),
    )

    // Baixo rasgado em primeiro plano, sincopado contra o bumbo reto.
    val ELECTRO_HOUSE = listOf(
        Feel(
            Groove(
                lines = listOf(KICK to FOUR, CLAP to BACK, HAT_OPEN to OFF, HAT_CLOSED to "o..oo..oo..oo..o"),
                light = listOf(KICK to FOUR, HAT_CLOSED to "..x...x...x...x."),
                fill = listOf(KICK to "X...X...X..X..X.", CLAP to "....X...x..x..x.", SNARE to "............xxxx"),
                extra = listOf(TAMBOURINE to "..x...x...x...x.", COWBELL to "...x......x.....|...x......x..x.."),
            ),
            listOf("R.R..R.RR.R..8.5|R.R..R.RR.R.8.7.", "RR.8R..RR.8.R.R.|RR.8R..R8.R.5.a."),
        ),
    )

    // Drop quase vazio: bumbo enorme e melodia curta. A subida longa é que faz o tamanho.
    val BIG_ROOM = listOf(
        Feel(
            Groove(
                lines = listOf(KICK to FOUR, CLAP to "....x.......x..."),
                light = listOf(KICK to FOUR, HAT_CLOSED to "..o...o...o...o."),
                fill = listOf(KICK to "X...X...X..X..X.", CLAP to "....x..........."),
                extra = listOf(HAT_OPEN to "..X...X...X...X.", RIDE to "x.x.x.x.x.x.x.x."),
            ),
            listOf("R-..R-..R-..R-..", "R-..R-..R-..R-R-"),
        ),
    )

    // Bateria de disco: chimbal aberto no contratempo, pandeiro em semicolcheias e baixo que anda em oitavas.
    val FRENCH = listOf(
        Feel(
            Groove(
                lines = listOf(KICK to FOUR, CLAP to BACK, HAT_OPEN to "..X...X...X...X.", TAMBOURINE to "xoxoxoxoxoxoxoxo"),
                light = listOf(KICK to FOUR, HAT_CLOSED to "x.x.x.x.x.x.x.x."),
                fill = listOf(KICK to "X...X...X...X...", CLAP to "....X.......X...", SNARE to "......x..x.xx.xx",
                    HAT_OPEN to "..X............."),
                extra = listOf(HAT_CLOSED to "xx.xxx.xxx.xxx.x", COWBELL to "x..x..x...x.x..."),
            ),
            listOf("R.8R.8R.R.8.5.a.|R.8R.8R.R.8.7.5.", "R..RR.8...RR8.5.|R..RR.8.3.5.R.a."),
        ),
    )

    // Bumbo reto e rápido, baixo só no contratempo, chimbal aberto junto: pula sozinho.
    val EURO = listOf(
        Feel(
            Groove(
                lines = listOf(KICK to FOUR, CLAP to BACK, HAT_OPEN to "..X...X...X...X.", HAT_CLOSED to "x.o.x.o.x.o.x.o."),
                light = listOf(KICK to FOUR, HAT_OPEN to "..o...o...o...o."),
                fill = listOf(KICK to "X...X...X...X...", CLAP to "....X.......X.x.", SNARE to "........x.x.xxxx",
                    HAT_OPEN to "..X...X........."),
                extra = listOf(TAMBOURINE to "o.xoo.xoo.xoo.xo", RIDE to "x...x...x...x..."),
            ),
            listOf("..R...R...R...R8", "..R8..R8..R8..R8"),
        ),
    )

    // Bumbo distorcido e afinado nos quatro tempos, com o "baixo reverso" respondendo no contratempo.
    val HARDSTYLE = listOf(
        Feel(
            Groove(
                lines = listOf(KICK to FOUR, HAT_OPEN to "..x...x...x...x.", CLAP to BACK),
                light = listOf(KICK to FOUR, HAT_CLOSED to "..o...o...o...o."),
                fill = listOf(KICK to "X...X...X.X.X.X.", CLAP to "....X.......X...", SNARE to "............xxxx"),
                extra = listOf(RIDE to "x...x...x...x...", HAT_CLOSED to "xx.xxx.xxx.xxx.x"),
            ),
            listOf("..R-..R-..R-..R-", "..R-..R-..R-..5-"),
        ),
    )

    // O mesmo bumbo, muito mais depressa, com rajadas no fim da frase.
    val HARDCORE = listOf(
        Feel(
            Groove(
                lines = listOf(KICK to FOUR, HAT_OPEN to "..X...X...X...X.", CLAP to "....x.......x..."),
                light = listOf(KICK to FOUR, HAT_CLOSED to "..x...x...x...x."),
                fill = listOf(KICK to "X...X...X.X.XXXX", CLAP to "....x.......X...", HAT_OPEN to "..X...X........."),
                extra = listOf(RIDE to "x.x.x.x.x.x.x.x.", SNARE to "......x...x....."),
            ),
            listOf("..R-..R-..R-..R-", "..R-..R-..5-..R-"),
        ),
    )

    // Dois passos: bumbo no 1 e na colcheia antes da segunda caixa; caixa no 2 e no 4; notas fantasmas entre elas.
    val DRUM_AND_BASS = listOf(
        Feel(
            Groove(
                lines = listOf(
                    KICK to "X.........X.....", SNARE to "....X..,.,..X...|....X..,.,..X..,", HAT_CLOSED to "x.o.x.o.x.o.x.oo",
                        HAT_OPEN to "................|..............x.",
                ),
                light = listOf(KICK to "X.........x.....", HAT_CLOSED to "x.o.x.o.x.o.x.o."),
                fill = listOf(KICK to "X.....X...X.....", SNARE to "....X..o.o..X.xx", HAT_CLOSED to "x.o.x.o.x.o....."),
                extra = listOf(RIDE to "x...x...x...x...", SHAKER to "o,xoo,xoo,xoo,xo", SNARE_ALT to ".......o.o.....o"),
            ),
            listOf("R---------R-----|R---------R---a-", "R-----..r-R---5-|R---------R-----"),
        ),
    )

    // Break fatiado e remontado: quatro compassos diferentes, caixa que foge do lugar e sub de reggae por baixo.
    val JUNGLE = listOf(
        Feel(
            Groove(
                lines = listOf(
                    KICK to "X.........x.....|X.x.......x..x..|X.....x...x.....|X..x.......x....",
                    SNARE to "....X..o.o..X..o|....X..o.o....X.|....X..o..o.X.o.|......X..o..X.xo",
                    HAT_CLOSED to "x.x.x.x.x.x.x.x.|x.x.x.x.xox.x.x.|x.x.x.xox.x.x.x.|x.x.x.x.x.xox.x.",
                    HAT_OPEN to "................|..............x.|................|..........x.....",
                ),
                light = listOf(KICK to "X.........x.....", HAT_CLOSED to "x.o.x.o.x.o.x.o.", RIM to "....x..o....x..."),
                fill = listOf(KICK to "X..x............", SNARE to "....X.oo..X.Xxxx", HAT_CLOSED to "x.x.x.x.x.x....."),
                extra = listOf(RIDE to "x...x...x...x...", CONGA_OPEN to "...x..x....x....|..x..x....x..x..",
                    SNARE_ALT to "..o...o....o...."),
            ),
            listOf(
                "R-----..r-R-..5-|R-r-..5---R--r--|R-----R-..5-R---|R--R--..5-.R--5-",
                "R---..5-..R-....|R-r-....R-5-....|R-....R-..5-R-..|R--r--5-...R----",
            ),
        ),
    )

    // Caixa no 2 e no 4, bumbo que se adianta e nunca pisa os quatro tempos.
    val BREAKBEAT = listOf(
        Feel(
            Groove(
                lines = listOf(
                    KICK to "X.....x...x.....|X..x......x..x..", SNARE to "....X..o.o..X...|....X..o....X..o",
                        HAT_CLOSED to "x.x.x.x.x.x.x.x.", HAT_OPEN to "..............x.",
                ),
                light = listOf(KICK to "X.........x.....", HAT_CLOSED to "x.o.x.o.x.o.x.o."),
                fill = listOf(KICK to "X.....x.X..x....", SNARE to "....X..x..x.X.xx", HAT_CLOSED to "x.x.x.x.x......."),
                extra = listOf(TAMBOURINE to "x.xxx.xxx.xxx.xx", COWBELL to "..x..x....x.....", CONGA_OPEN to "...x.....x.....x"),
            ),
            listOf("R.R...8...R...5.|R..R....R.R..8a.", "R-....R...R.8.R.|R-.R......R..5a."),
        ),
    )

    // 2-step: o bumbo falta no 3, a caixa segura o 2 e o 4, e os pratos balançam em tercina.
    val GARAGE = listOf(
        Feel(
            Groove(
                lines = listOf(
                    KICK to "X.........X.....|X......x..X.....", CLAP to BACK, HAT_CLOSED to "o.xo.oxoo.xo.oxo",
                        HAT_OPEN to "......x.......x.", RIM to ".......x.x.....x|...x.....x......",
                ),
                light = listOf(KICK to "X.........x.....", HAT_CLOSED to "..xo..xo..xo..xo"),
                fill = listOf(KICK to "X......x..X.....", CLAP to "....X.......X..x", RIM to ".......x.x.x..xx",
                    HAT_CLOSED to "o.xo.oxoo......."),
                extra = listOf(SHAKER to "xo,oxo,oxo,oxo,o", WOODBLOCK to "...x......x..x..", SNARE_ALT to ".......o.......o"),
            ),
            listOf("R..R..5...R..8..|R..8......R.5.7.", "R..8..R...R...5.|..R....R..R..3a."),
        ),
    )

    // Meio tempo: caixa só no terceiro tempo, muito ar, e o baixo balança por cima do silêncio.
    val DUBSTEP = listOf(
        Feel(
            Groove(
                lines = listOf(
                    KICK to "X.............x.|X.....x.........", SNARE to "........X.......", CLAP to "........x.......",
                        HAT_CLOSED to "o.....o...x..o..|o..o......x...oo",
                ),
                light = listOf(KICK to "X...............", RIM to "........x.......", HAT_CLOSED to "o...o...o...o..."),
                fill = listOf(KICK to "X.....x.......x.", SNARE to "........X..x..xx", HAT_CLOSED to "o.....o........."),
                extra = listOf(HAT_OPEN to "....x.......x...", SHAKER to "o.x.o.x.o.x.o.x."),
            ),
            listOf("R-------R-----R-|R-----R-R---5---", "R-----------R-R-|R-----R-8---R-a-"),
        ),
    )

    // Meio tempo com 808 longo; os pratos dobram e triplicam em rajadas.
    val TRAP = listOf(
        Feel(
            Groove(
                lines = listOf(
                    KICK to "X.....x.......x.|..x...x...x.....",
                    SNARE to "........X.......", CLAP to "........x.......",
                    HAT_CLOSED to "x...x...x...x...x...x...x.x.xxxx|x...x...x...xxxxx...x...x...x...",
                    HAT_OPEN to "................|..............x.",
                ),
                light = listOf(KICK to "X.............x.", RIM to "........x.......", HAT_CLOSED to "x.o.x.o.x.o.x.o."),
                fill = listOf(
                    KICK to "X.....x...x.....", SNARE to "........X...x.xx", CLAP to "........x.......",
                    // As duas últimas colcheias viram tercinas de fusa.
                    HAT_CLOSED to "x.....x.....x.....x.....xxxxxxxxxxxx............",
                ),
                extra = listOf(TAMBOURINE to "....x.......x...", COWBELL to "...x......x.....", HAT_PEDAL to "..o...o...o...o."),
            ),
            listOf("R-----R-------R-|--R---R---5-----", "R-----R-------8-|..R---R---R---a-"),
        ),
    )

    // Meio tempo claro; quem marca a pulsação são os acordes, que abrem e fecham.
    val FUTURE = listOf(
        Feel(
            Groove(
                lines = listOf(
                    KICK to "X.....x.........|X.........x...x.", SNARE to "........X.......", CLAP to "........X.......",
                        HAT_CLOSED to "x.o.x.o.x.o.x.oo|x.o.x.o.x.o.xxxx",
                ),
                light = listOf(KICK to "X...............", HAT_CLOSED to "x...o...x...o..."),
                fill = listOf(KICK to "X.....x...x.....", SNARE to "........X...xxxx", HAT_OPEN to "....x..........."),
                extra = listOf(HAT_OPEN to "....x.......x...", SHAKER to "x,o,x,o,x,o,x,o,", RIDE to "x.......x......."),
            ),
            listOf("R-----R---------|R---------R---R-", "R-----R-----..5-|R---------R---a-"),
        ),
    )

    // 808 de cauda comprida, caixa no 2 e no 4, chimbal de semicolcheias com buracos de propósito.
    val MIAMI = listOf(
        Feel(
            Groove(
                lines = listOf(
                    KICK to "X.....x...x.....|X..x......x.....", SNARE to BACK, CLAP to "....x.......x...",
                        HAT_CLOSED to "xxx.xxxxx.xxxx.x", COWBELL to "................|x..x..x.........",
                ),
                light = listOf(KICK to "X.........x.....", HAT_CLOSED to "x.x.x.x.x.x.x.x."),
                fill = listOf(KICK to "X.....x...x...x.", SNARE to "....X..x..x.X.xx", HAT_CLOSED to "xxx.xxx........."),
                extra = listOf(HAT_OPEN to "......x.......x.", TOM_LOW to "...........x..x.", CLAVES to "x..x..x...x.x..."),
            ),
            listOf("R-----R---R-----|R--R------R-----", "R-----R---5-----|R--R------R---5-"),
        ),
    )

    // Batida de máquina: bumbo que tropeça sempre no mesmo lugar, caixa firme e cowbell.
    val ELECTRO = listOf(
        Feel(
            Groove(
                lines = listOf(
                    KICK to "X..x......x.....|X..x......x..x..", SNARE to BACK, HAT_CLOSED to "x.xxx.xxx.xxx.xx",
                        COWBELL to "..x...x..x......|..x...x..x...x..",
                ),
                light = listOf(KICK to "X.........x.....", HAT_CLOSED to "x.x.x.x.x.x.x.x."),
                fill = listOf(KICK to "X..x..x...x.....", SNARE to "....X.....x.x.xx", TOM_HIGH to "........x..x....",
                    TOM_LOW to ".............x.."),
                extra = listOf(CLAP to "....x.......x..x", HAT_OPEN to "......x.......x.", RIM to "x..x..x..x..x..."),
            ),
            listOf("R.RR..8.R.R.8.7.|R.RR..8.R.R.5.a.", "R..R.R8...R.R.8.|R..R.R8...RR5.7."),
        ),
    )

    // Caixa enorme no 2 e no 4, bumbo no 1 e no 3, tons no fim da frase, baixo de colcheias sem parar.
    val SYNTHWAVE = listOf(
        Feel(
            Groove(
                lines = listOf(KICK to "X.......X.......|X.......X.....x.", SNARE to BACK, HAT_CLOSED to "x.o.x.o.x.o.x.o."),
                light = listOf(KICK to "X.......x.......", HAT_CLOSED to "o...o...o...o..."),
                fill = listOf(KICK to "X.......X.......", SNARE to "....X.......X...", TOM_HIGH to "......xx........",
                    TOM_MID to "........x.xx....", TOM_LOW to ".............xxx"),
                extra = listOf(HAT_OPEN to "..x...x...x...x.", TAMBOURINE to "....x.......x...", COWBELL to "x...x...x...x..."),
            ),
            listOf("R.R.R.R.R.R.R.R.", "R.R.8.R.R.R.8.R.", "RrR.RrR.RrR.RrR."),
        ),
    )

    // "Tum pa-pá pum pá": bumbo no 1 com o tom, dois tapas de atabaque, tom sozinho no 3 e o atabaque grave no 4.
    val TAMBORZAO = listOf(
        Feel(
            Groove(
                lines = listOf(
                    KICK to "X.....x...x.....", TOM_MID to "x...x...x.......", TOM_LOW to "............x...",
                    CONGA_MUTE to "...X..X.........", CONGA_LOW to "............X.x.",
                ),
                light = listOf(KICK to "X.....x.........", CONGA_MUTE to "...x..x.........", CONGA_LOW to "............x..."),
                fill = listOf(
                    KICK to "X.....x...x.....", TOM_MID to "x...x...x..x....", CONGA_MUTE to "...X..X..x.x....",
                        CONGA_LOW to "............X.xx", SNARE to "............x.xx",
                ),
                extra = listOf(HAT_CLOSED to "x.x.x.x.x.x.x.x.", CLAP to "...x..x.....x...", CONGA_OPEN to ".......o.o.....o"),
            ),
            listOf("R--...R-..R-....", "R-....R---R-..5-|R--...R-..R-...."),
        ),
    )

    // Chão de house bem seco; o baixo gordo e arrastado é o protagonista, com sete ataques por compasso.
    val BRAZILIAN_BASS = listOf(
        Feel(
            Groove(
                lines = listOf(KICK to FOUR, CLAP to BACK, HAT_CLOSED to "..x...x...x...x."),
                light = listOf(KICK to FOUR, HAT_CLOSED to "..o...o...o...o."),
                fill = listOf(KICK to "X...X...X.......", CLAP to "....X.......X..X", SNARE to "..........x..x.."),
                extra = listOf(HAT_OPEN to "..x...x...x...x.", SHAKER to "o.ooo.ooo.ooo.oo", RIM to "...x..x....x..x."),
            ),
            listOf("R--R--R-R--R--8-|R--R--R-R-8-5-a-", "R-R..R8-R-R..R5-|R-R..R8-R-..8-7-"),
        ),
    )

    // Ganzá em todas as semicolcheias, aro em clave e o tambor grave afinado que responde fora do tempo.
    val AMAPIANO = listOf(
        Feel(
            Groove(
                lines = listOf(KICK_SOFT to "X...x...x...x...", SHAKER to "x,oxx,oxx,oxx,ox", RIM to "...x..x...x...x.",
                    HAT_CLOSED to "..o...o...o...o."),
                light = listOf(KICK_SOFT to "x...x...x...x...", SHAKER to "o,ooo,ooo,ooo,oo"),
                fill = listOf(KICK_SOFT to "X...x...x.......", SHAKER to "x,oxx,oxx.......", RIM to "...x..x...x.x.xx",
                    SNARE to "..........o.x.xx"),
                extra = listOf(CLAP to "....x.......x...", CONGA_OPEN to ".......x.x.....x|..x....x.....x..",
                    WOODBLOCK to "x..x......x....."),
            ),
            listOf("R..R....R..R..8.|r.R...8.R.8..5..", "..R.R..8R..8..R.|R..8..R.R.5.8.7."),
        ),
    )

    // Compasso largo: bumbo que chega atrasado, caixa funda, e muito eco no espaço que sobra.
    val DOWNTEMPO = listOf(
        Feel(
            Groove(
                lines = listOf(KICK to "X......x..x.....|X......x........", SNARE to "....X.......X...", HAT_CLOSED to "x.o.x.o.x.oox.o.",
                    SHAKER to "..,o..,o..,o..,o"),
                light = listOf(KICK to "X.........x.....", HAT_CLOSED to "..o...o...o...o."),
                fill = listOf(KICK to "X......x..x.....", SNARE to "....X..o.o..X.o.", HAT_OPEN to "..............x."),
                extra = listOf(RIDE to "x...x...x...x...", CONGA_LOW to "...x......x.....|......x......x..", RIM to ".......o.......o"),
            ),
            listOf("R------R--R-....|R------R....5-a-", "R------R--5-R-..|R------R--------"),
        ),
    )
}
