package app.ressoa.theory.compose

import app.ressoa.theory.Drum.*

/**
 * Levadas com o baixo que combina com cada uma.
 *
 * Baião e xote seguem as bases de zabumba e triângulo transcritas por Roberto Kauffmann (UNIRIO, "Bases de zabumba e
 * triângulo"); o samba segue o quarteto de João Carlos Almeida (Unesp, "Teleco teco"). Na zabumba, o surdo abafado faz a
 * maceta presa, o surdo aberto faz a maceta solta e o aro faz o bacalhau.
 */
object Grooves {
    private val BAIAO_GROOVE = Groove(
        lines = listOf(
            SURDO_MUTE to "x.......x.......",
            SURDO to "...X.......X....",
            RIM to "......x.......x.",
            TRIANGLE_MUTE to "xo.oxo.oxo.oxo.o",
            TRIANGLE_OPEN to "..X...x...X...x.",
        ),
        light = listOf(
            SURDO_MUTE to "x.......x.......", SURDO to "...x.......x....", TRIANGLE_MUTE to "xo.oxo.oxo.oxo.o",
            TRIANGLE_OPEN to "..X...x...X...x.",
        ),
        // Quarto compasso da base: o bacalhau antecipa e a maceta solta fecha a frase.
        fill = listOf(
            SURDO_MUTE to "x.......x.......",
            SURDO to "...X.......Xx.X.",
            RIM to "......x..x......",
            TRIANGLE_MUTE to "xo.oxo.oxo.oxo.o",
            TRIANGLE_OPEN to "..X...x...X...x.",
        ),
    )
    val BAIAO = listOf(Feel(BAIAO_GROOVE, listOf("R--5--8-R--5--a-", "R--R--5-R--R--5-", "R--8--5-R--8--a-")))

    private val XOTE_GROOVE = Groove(
        lines = listOf(
            SURDO_MUTE to "x.......x.......",
            RIM to "..X.......X.....",
            SURDO to "...xX.x....xX.x.",
            TRIANGLE_MUTE to "xo.oxo.oxo.oxo.o",
            TRIANGLE_OPEN to "..x...x...x...x.",
        ),
        light = listOf(
            SURDO_MUTE to "x.......x.......", SURDO to "....x.x.....x.x.", TRIANGLE_MUTE to "xo.oxo.oxo.oxo.o",
            TRIANGLE_OPEN to "..x...x...x...x.",
        ),
        fill = listOf(
            SURDO_MUTE to "x.......x..x....",
            RIM to "..X......xX.x...",
            SURDO to "...xX.x......xx.",
            TRIANGLE_MUTE to "xo.oxo.oxo.oxo.o",
            TRIANGLE_OPEN to "..x...x...x...x.",
        ),
    )
    val XOTE = listOf(Feel(XOTE_GROOVE, listOf("R--R5-5-R--R5-a-", "R--55-8-R--55-a-", "R---5-5-R---5-a-")))

    private val SAMBA_GROOVE = Groove(
        lines = listOf(
            // O surdo grave fala no segundo tempo; no primeiro, a mão abafa.
            SURDO_MUTE to "x..o....x..o....",
            SURDO to "....X..o....X..o",
            TAMBORIM to "x,x,xx,x,x,x,xx,",
            TAMBOURINE to "xooxXooxxooxXoox",
            SHAKER to "xooxxooxxooxxoox",
        ),
        light = listOf(
            SURDO_MUTE to "x.......x.......", SURDO to "....x.......x...", TAMBORIM to "o.o.oo.o.o.o.oo.", SHAKER to "xooxxooxxooxxoox",
        ),
        fill = listOf(
            SURDO_MUTE to "x..o....x.......",
            SURDO to "....X..x..x.X.xx",
            TAMBORIM to "x,x,xx,x,x,x,xx,",
            TAMBOURINE to "xooxXooxxxxxXxxx",
            SHAKER to "xooxxooxxooxxoox",
        ),
    )
    val SAMBA = listOf(Feel(SAMBA_GROOVE, listOf("R--r5--5R--r5--a", "R--r5--5R--55--a", "R---5--5R---5--a")))

    /** Dois compassos em colcheias; o aro faz a clave da bossa. */
    private val BOSSA_GROOVE = Groove(
        lines = listOf(
            KICK to "x..ox..ox..ox..o",
            RIM to "x..x..x...x..x..",
            HAT_CLOSED to "xoxoxoxoxoxoxoxo",
        ),
        light = listOf(KICK to "x..ox..ox..ox..o", RIM to "o..o..o...o..o..", HAT_CLOSED to "o,o,o,o,o,o,o,o,"),
        fill = listOf(
            KICK to "x..ox..ox..ox..o",
            RIM to "x..x..x...x.x.xo",
            HAT_CLOSED to "xoxoxoxoxoxoxox.",
            HAT_OPEN to "...............o",
        ),
    )
    val BOSSA = listOf(Feel(BOSSA_GROOVE, listOf("R--55--RR--55--a", "R--55--5R--55--5", "R---5--rR---5--a")))

    private val CIRANDA_GROOVE = Groove(
        lines = listOf(
            // O bombo solta no primeiro tempo e abafa nos outros três: é o passo da roda.
            SURDO to "X...............",
            SURDO_MUTE to "....x...x...x...",
            SNARE to "x,oox,oox,oox,ox",
            SHAKER to "xooxxooxxooxxoox",
        ),
        light = listOf(SURDO to "x...............", SURDO_MUTE to "....o...o...o...", SHAKER to "xooxxooxxooxxoox"),
        fill = listOf(
            SURDO to "X.............x.",
            SURDO_MUTE to "....x...x...x...",
            SNARE to "x,oox,ooxoxoxxxx",
            SHAKER to "xooxxooxxooxxoox",
        ),
    )
    val CIRANDA = listOf(Feel(CIRANDA_GROOVE, listOf("R-------5---R---", "R-------R---5---", "R---5---R---a---")))

    private val MARCH_GROOVE = Groove(
        lines = listOf(
            KICK to "X...x...X...x...",
            SNARE to "o.xoX.x.o.xoX.xo",
            HAT_CLOSED to "..x...x...x...x.",
        ),
        light = listOf(KICK to "x...o...x...o...", HAT_CLOSED to "..x...x...x...x."),
        fill = listOf(
            KICK to "X...x...X...x...",
            SNARE to "o.xoX.x.xxxxX.X.",
            HAT_CLOSED to "..x...x.........",
        ),
        crash = true,
    )
    val MARCH = listOf(Feel(MARCH_GROOVE, listOf("R---5---R---5---", "R---5---R---a---")))

    private val WALTZ_GROOVE = Groove(
        lines = listOf(KICK_SOFT to "x.....x.....", RIDE to "..x.x...x.x.", SNARE to "..o.o...o.o."),
        light = listOf(KICK_SOFT to "o.....o.....", RIDE to "..o.o...o.o."),
        fill = listOf(KICK_SOFT to "x.....x.....", RIDE to "..x.x...x.x.", SNARE to "..o.o...oooo"),
    )
    val WALTZ = listOf(Feel(WALTZ_GROOVE, listOf("R-----5-----", "R-....5-....", "R-----R---a-")))

    private val ROCK_STRAIGHT = Groove(
        lines = listOf(KICK to "X.....x.X.x.....", SNARE to "....X.......X...", HAT_CLOSED to "x.o.x.o.x.o.x.o."),
        light = listOf(KICK to "x.......x.......", RIM to "....x.......x...", HAT_CLOSED to "x.o.x.o.x.o.x.o."),
        fill = listOf(
            KICK to "X.....x.X.x.....", SNARE to "....X.......xx..", HAT_CLOSED to "x.o.x.o.x.......",
            TOM_HIGH to "..........xx....", TOM_LOW to "..............xx",
        ),
        crash = true,
    )
    private val ROCK_PUSHED = Groove(
        lines = listOf(
            KICK to "X..x..x.X.....x.", SNARE to "....X.......X...", HAT_OPEN to "x...x...x...x...", HAT_CLOSED to "..o...o...o...o.",
        ),
        light = ROCK_STRAIGHT.light,
        fill = listOf(KICK to "X..x..x.X.......", SNARE to "....X...x.x.xxxx", HAT_CLOSED to "x.o.x.o........."),
        crash = true,
    )
    val ROCK = listOf(
        Feel(ROCK_STRAIGHT, listOf("R-R-R-R-R-R-R-a-", "R-----R-R-R-5-a-")),
        Feel(ROCK_PUSHED, listOf("R--R--R-R-R-R-a-", "R--R--R-R---5-a-")),
    )

    /** O bumbo guarda silêncio no primeiro tempo e cai no segundo e no quarto, junto com o aro. */
    private val ONE_DROP = Groove(
        lines = listOf(KICK to "....X.......X...", RIM to "....X.......X...", HAT_CLOSED to "x.o.x.oox.o.x.o."),
        light = listOf(KICK to "....x.......x...", HAT_CLOSED to "x.o.x.o.x.o.x.o."),
        fill = listOf(
            KICK to "....X.......X...", RIM to "....X.......X...", SNARE to "..........oxx.xo", HAT_CLOSED to "x.o.x.oox.......",
            HAT_OPEN to "..............x.",
        ),
    )
    private val STEPPERS = Groove(
        lines = listOf(KICK to "X...x...X...x...", RIM to "....x..x....x...", HAT_CLOSED to "x.o.x.oox.o.x.o."),
        light = ONE_DROP.light,
        fill = listOf(KICK to "X...x...X...x...", SNARE to "....x..x..x.xoxo", HAT_CLOSED to "x.o.x.oox......."),
    )
    val REGGAE = listOf(
        Feel(ONE_DROP, listOf("..R-R-..5-3-R---", "..R-8-5-..5-R---", "R---R-3-5---5---")),
        Feel(STEPPERS, listOf("R---R-5-..R-5-3-", "R---5---R-3-5---")),
    )

    private val LOFI_GROOVE = Groove(
        lines = listOf(KICK to "X......x..x.....", SNARE to "....X.......X..,", HAT_CLOSED to "x.o.x.o.x.o.x.oo"),
        light = listOf(KICK to "x.........x.....", RIM to "....x.......x...", HAT_CLOSED to "o.,.o.,.o.,.o.,."),
        fill = listOf(
            KICK to "X......x..x...x.", SNARE to "....X..o.o..X...", HAT_CLOSED to "x.o.x.o.x.o.x...", HAT_OPEN to "..............x.",
        ),
    )
    val LOFI = listOf(Feel(LOFI_GROOVE, listOf("R------R--5-....", "R-----.R--R---a-", "R-------..R-5---")))

    private val HOUSE_GROOVE = Groove(
        lines = listOf(
            KICK to "X...X...X...X...", CLAP to "....X.......X...", HAT_OPEN to "..x...x...x...x.", HAT_CLOSED to "o,.oo,.oo,.oo,.o",
        ),
        light = listOf(KICK to "X...X...X...X...", HAT_CLOSED to "..x...x...x...x."),
        fill = listOf(
            KICK to "X...X...X...X...", CLAP to "....X.......X.xx", HAT_OPEN to "..x...x...x...x.", HAT_CLOSED to "o,.oo,.oo,.oo,.o",
        ),
        crash = true,
    )
    val HOUSE = listOf(Feel(HOUSE_GROOVE, listOf("..R-..R-..R-..8-", "R-.R..R-..R-5-a-", "..R-..R8..R-..5-")))

    /** Dois compassos em meio tempo: caixa no terceiro tempo, 808 junto com o bumbo e pratos que disparam em rajada. */
    private val TRAP_GROOVE = Groove(
        lines = listOf(
            KICK to "X.....x.......x.....x...........",
            SNARE to "........X...............X.......",
            CLAP to "........x...............x.......",
            HAT_CLOSED to "x...x...x...x...x.x.x.x.x...x..." + "x...x...x...x...x...oooxxxxxx...",
            HAT_OPEN to "......................x.........",
        ),
        light = listOf(
            KICK to "X.............x.................", SNARE to "........x...............x.......",
            HAT_CLOSED to "x.o.x.o.x.o.x.o.x.o.x.o.x.o.x.o.",
        ),
        fill = listOf(
            KICK to "X.....x.......x.....x.....x.....",
            SNARE to "........X...............X...x.xx",
            CLAP to "........x...............x.......",
            HAT_CLOSED to "x...x...x...x...x.x.x.x.x...x..." + "xxxxxxxxx...x...x...x...........",
            HAT_OPEN to "............................x...",
        ),
        crash = true,
    )
    val TRAP = listOf(
        Feel(
            TRAP_GROOVE, listOf("R-----R-------R-----5-----------", "R-------------R-----R-----a-----", "R-----R-------R-----R-----------"),
        ),
    )

    private val EPIC_GROOVE = Groove(
        lines = listOf(
            KICK to "X.......X...x...", TOM_LOW to "x..x..x.x..x..x.", TOM_MID to "..o..o....o..o..", SNARE to "....o.oo....o.oo",
        ),
        light = listOf(KICK to "x...............", TOM_LOW to "x.....o.o......."),
        fill = listOf(
            KICK to "X.......X...x...", TOM_LOW to "x..x..x.x.x.x.x.", TOM_MID to "..o..o...x.x.x.x", SNARE to "oooooooooooooxxx",
        ),
        crash = true,
    )
    val EPIC = listOf(Feel(EPIC_GROOVE, listOf("R-------R---R---", "R---R---R---R---", "R-------R-----a-")))

    private val SUSPENSE_GROOVE = Groove(
        // Coração batendo e relógio andando.
        lines = listOf(KICK_SOFT to "x.x.....x.x.....", WOODBLOCK to "x...o...x...o...", SHAKER to "..,...,...,...,."),
        light = listOf(WOODBLOCK to "o...,...o...,..."),
        fill = listOf(KICK_SOFT to "x.x.....x.x.....", WOODBLOCK to "x...o...x...o...", SNARE to ",,,,,,,,oooooooo"),
    )
    val SUSPENSE = listOf(Feel(SUSPENSE_GROOVE, listOf("R-------r-------", "R-r-....R-r-....", "R---------------")))

    private val CHIP_GROOVE = Groove(
        lines = listOf(KICK to "X.....x.X.x.....", SNARE to "....X.......X...", HAT_CLOSED to "x.x.x.x.x.x.x.x."),
        light = listOf(KICK to "x.......x.......", HAT_CLOSED to "x...x...x...x..."),
        fill = listOf(KICK to "X.....x.X.......", SNARE to "....X...x.x.xxxx", HAT_CLOSED to "x.x.x.x........."),
    )
    val CHIP = listOf(Feel(CHIP_GROOVE, listOf("R-8-R-8-R-8-R-8-", "R-R-8-R-R-R-8-a-", "R---5---R-8-5-a-")))

    private val AMBIENT_GROOVE = Groove(lines = listOf(KICK_SOFT to "o...............", SHAKER to "....,.......,..."))
    val AMBIENT = listOf(Feel(AMBIENT_GROOVE, listOf("R---------------")))

    private val BOOM_GROOVE = Groove(
        lines = listOf(KICK to "X.......X.....x.", CLAP to "....X.......X...", HAT_CLOSED to "x.o.x.o.x.o.x.o."),
        light = listOf(KICK to "X.......x.......", HAT_CLOSED to "..o...o...o...o."),
        fill = listOf(KICK to "X.......X.......", CLAP to "....X.......X.xx", HAT_CLOSED to "x.o.x.o.x.o.xxxx"),
        crash = false,
    )
    val BOOM = listOf(Feel(BOOM_GROOVE, listOf("R-------R-------", "R---------------", "R-----------R---")))

    val NONE = listOf(Feel(null, listOf("R-----------", "R-------5---")))
}
