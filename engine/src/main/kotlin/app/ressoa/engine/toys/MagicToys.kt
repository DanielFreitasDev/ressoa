package app.ressoa.engine.toys

import app.ressoa.engine.LfoShape.DRIFT
import app.ressoa.engine.WaveKind.BROWN_NOISE
import app.ressoa.engine.WaveKind.PINK_NOISE
import app.ressoa.engine.WaveKind.PULSE
import app.ressoa.engine.WaveKind.SAW_UP
import app.ressoa.engine.WaveKind.SINE
import app.ressoa.engine.WaveKind.SQUARE
import app.ressoa.engine.WaveKind.TRIANGLE
import app.ressoa.engine.WaveKind.WHITE_NOISE

/** Sininhos, instrumentos e encantos. As sequências de notas são desenhos próprios, e não trechos de músicas. */
internal val magicToys = toys(ToyGroup.MAGIC) {
    // Caixinha de música: dentes de metal afinados na pentatônica, com parcial de barra presa (6,27) no ataque.
    toy("caixinha", "Caixinha", "Music box", 1046.5, gain = 0.47, look = 3.0) {
        spoken("Uma caixinha de música girando", "A music box turning")
        val upper = notes(0, 7, 4, 9, 7, 4, 2, 0, 4, 7, 12, 9, 7, 2, 4, -3)
        layer(SINE, 1046.5)
            .steps(4.0, "9.79.8769.798.76", upper, jitter = 0.04, chance = 0.88, soften = 0.15, seed = 80).envelope(0.001, 0.0, 1.3)
        layer(SINE, 2093.0, 0.25)
            .steps(4.0, "9.79.8769.798.76", upper, jitter = 0.04, chance = 0.88, soften = 0.15, seed = 80).envelope(0.001, 0.0, 0.7)
        layer(SINE, 6561.0, 0.06)
            .steps(4.0, "9.79.8769.798.76", upper, jitter = 0.04, chance = 0.88, soften = 0.15, seed = 80).envelope(0.001, 0.0, 0.15)
        layer(SINE, 523.25, 0.6)
            .steps(4.0, "9..6..8.7..6..8.", notes(0, 0, 0, 7, 0, 0, 4, 0, -3, 0, 0, 4, 0, 0, 7), jitter = 0.04, seed = 80)
            .envelope(0.001, 0.0, 1.8)
        layer(WHITE_NOISE, gain = 0.12).bandPass(3200.0, 3.0).steps(16.0, "9333", soften = 0.4).envelope(0.001, 0.0, 0.012)
    }
    // Varinha mágica: dezesseis sininhos subindo cada vez mais devagar, com brilho espalhado depois.
    toy("varinha", "Varinha mágica", "Magic wand", 1200.0, gain = 0.219, sparse = true) {
        spoken("Uma varinha mágica: plim!", "A magic wand: ting!")
        val climb = notes(0, 2, 4, 7, 9, 12, 14, 16, 19, 21, 24, 26, 28)
        layer(SINE, 1200.0).steps(24.0, "6677788899999...", climb, warp = 0.25, seed = 81, rest = 0.7).envelope(0.002, 0.0, 0.75)
        layer(SINE, 1207.0, 0.5)
            .pan(0.6).steps(24.0, "6677788899999...", climb, warp = 0.25, seed = 81, rest = 0.7, delay = 0.03).envelope(0.002, 0.0, 0.9)
        layer(SINE, 1200.0, 0.4)
            .pan(-0.6).steps(24.0, "6677788899999...", climb.map { it + 7 }, warp = 0.25, seed = 81, rest = 0.7, delay = 0.05)
            .envelope(0.002, 0.0, 0.5)
        layer(SINE, 4200.0, 0.14).steps(19.0, "9", jitter = 0.6, chance = 0.6, detune = 9.0, soften = 0.8).envelope(0.001, 0.0, 0.25)
        layer(WHITE_NOISE, gain = 0.05).bandPass(5200.0, 2.0).swell(1.3, 0.9)
    }
    // Sino de igreja: os cinco parciais clássicos (0,5 : 1 : 1,2 : 1,5 : 2), sendo a terça menor o que dá a cor.
    toy("sino", "Sino", "Church bell", 220.0, gain = 0.508, sparse = true, look = 4.0) {
        spoken("O sino da igreja: dom, dom", "A church bell: dong, dong")
        partials(220.0, 5.0, 0.5 to 0.5, 1.0 to 0.75, 1.183 to 0.65, 1.506 to 0.3, 2.0 to 1.0, 3.01 to 0.5, 4.17 to 0.3) {
            steps(0.36, "98", jitter = 0.03, soften = 0.1, seed = 82)
        }
        layer(PINK_NOISE, gain = 0.35)
            .bandPass(1600.0, 1.0).steps(0.36, "98", jitter = 0.03, soften = 0.1, seed = 82).envelope(0.001, 0.0, 0.06)
    }
    // Gongo: parciais desencontrados; os graves nascem com a pancada e o brilho floresce meio segundo depois.
    toy("gongo", "Gongo", "Gong", 98.0, gain = 0.525, sparse = true, look = 5.0) {
        spoken("Um gongo enorme: gonnnng", "A huge gong: gonnng")
        fun LayerBuilder.strike() = steps(0.19, "9", soften = 0.1, seed = 83)
        layer(SINE, 98.0).drive(0.4).strike().envelope(0.008, 0.2, 5.5).drop(0.8, 0.3)
        layer(SINE, 147.6, 0.6).strike().envelope(0.02, 0.2, 5.0).tremolo(1.7, 0.4)
        layer(SINE, 233.0, 0.55).strike().envelope(0.06, 0.2, 4.4).tremolo(2.3, 0.5)
        layer(SINE, 341.0, 0.45).strike().envelope(0.16, 0.2, 3.8).tremolo(3.1, 0.5)
        layer(SINE, 523.0, 0.35).fm(1.414, 1.3).strike().envelope(0.3, 0.2, 3.2)
        layer(SINE, 811.0, 0.25).fm(1.73, 1.8).strike().envelope(0.45, 0.2, 2.6)
        layer(PINK_NOISE, gain = 0.3).bandPass(1700.0, 0.8).strike().envelope(0.4, 0.1, 2.2)
        layer(BROWN_NOISE, gain = 0.6).lowPass(400.0).strike().envelope(0.003, 0.0, 0.12)
    }
    // Moeda de videogame: duas notas quadradas coladas, a segunda uma quinta acima e mais longa.
    toy("moedas", "Moedas", "Coins", 1000.0, gain = 0.288, sparse = true) {
        spoken("Moedas de videogame: plin, plin", "Video game coins: bling, bling")
        val pattern = "87......87..87.."
        val pair = notes(0, 7, 0, 0, 0, 0, 0, 0, 0, 7, 0, 0, 0, 7)
        layer(SQUARE, 1000.0, 0.8).lowPass(5000.0).steps(12.0, pattern, pair).envelope(0.001, 0.05, 0.45)
        layer(SQUARE, 1003.0, 0.3).lowPass(4000.0).pan(0.6).steps(12.0, pattern, pair).envelope(0.001, 0.05, 0.45)
        layer(SINE, 2000.0, 0.3).steps(12.0, pattern, pair).envelope(0.001, 0.0, 0.3)
    }
    // Fliperama: arpejo de ondas quadradas, baixo e chiado, como em um chip de três canais.
    toy("fliperama", "Fliperama", "Arcade", 262.0, gain = 0.417, look = 2.6) {
        spoken("Um joguinho de fliperama", "An old arcade game")
        layer(SQUARE, 524.0, 0.7)
            .lowPass(5000.0).steps(13.0, "9999999999999999", notes(0, 4, 7, 12, 0, 4, 7, 12, -3, 0, 4, 9, 5, 9, 12, 17))
            .envelope(0.001, 0.045, 0.06)
        layer(PULSE, 262.0, 0.6)
            .width(0.25).lowPass(3800.0).pan(0.4)
            .steps(6.5, "9.99.9.8.99.9.98", notes(12, 0, 16, 19, 0, 24, 0, 19, 0, 21, 16, 0, 12, 0, 14, 7)).envelope(0.001, 0.09, 0.08)
        layer(TRIANGLE, 131.0).steps(6.5, "9.99", notes(0, 0, 0, 7)).envelope(0.001, 0.1, 0.06)
        layer(WHITE_NOISE, gain = 0.35).bandPass(3200.0, 0.8).steps(6.5, "2.9.").envelope(0.001, 0.0, 0.06)
    }
    // Fantasma: voz de teremim, com vibrato lento, escorregando por notas distantes, e um sopro frio atrás.
    toy("fantasma", "Fantasma", "Ghost", 440.0, gain = 0.265, look = 5.0) {
        spoken("Um fantasma assombrando: uuuuh", "A ghost haunting: wooooh")
        fun LayerBuilder.wail() =
            steps(1.5, "79999986.7999876", notes(0, 5, 8, 7, 3, 1, 0, -4, 0, 3, 8, 12, 11, 7, 3, -1), detune = 0.8, seed = 84, glide = 1.0)
            .envelope(0.3, 0.6, 0.9).vibrato(5.3, 0.6)
        layer(SINE, 440.0).wail()
        layer(TRIANGLE, 440.0, 0.35).wail().tremolo(5.3, 0.3)
        layer(SAW_UP, 440.0, 0.25).bandPass(700.0, 4.0).wail()
        layer(PINK_NOISE, gain = 0.5).bandPass(480.0, 5.0).pan(-0.5).filterMove(0.3, 0.8, DRIFT).swell(0.4, 0.8)
        layer(PINK_NOISE, gain = 0.3).bandPass(1100.0, 6.0).pan(0.5).filterMove(0.23, 0.7, DRIFT).swell(0.5, 0.9)
    }
    // Harpa: dedos correndo pelas cordas, subindo e descendo a escala pentatônica; cada corda continua soando.
    toy("harpa", "Harpa", "Harp", 262.0, gain = 0.64, look = 3.0) {
        spoken("Uma harpa subindo e descendo", "A harp sweeping up and down")
        val run = notes(0, 2, 4, 7, 9, 12, 14, 16, 19, 16, 14, 12, 9, 7, 4, 2)
        layer(TRIANGLE, 262.0).steps(9.0, "9677878898788767", run, jitter = 0.08, soften = 0.2, seed = 85).envelope(0.002, 0.0, 0.9)
        layer(TRIANGLE, 524.0, 0.6)
            .pan(0.5).steps(9.0, "9677878898788767", run, jitter = 0.08, soften = 0.2, seed = 85, delay = 0.055).envelope(0.002, 0.0, 0.8)
        layer(SAW_UP, 262.0, 0.3)
            .lowPass(900.0).steps(9.0, "9677878898788767", run, jitter = 0.08, soften = 0.2, seed = 85).envelope(0.001, 0.0, 0.3)
            .filterPunch(1.8, 0.05)
        layer(TRIANGLE, 131.0, 0.7).pan(-0.4).steps(1.125, "9787", notes(0, -3, 5, 7), jitter = 0.05).envelope(0.003, 0.0, 2.4)
        layer(PINK_NOISE, gain = 0.12).bandPass(1800.0, 2.0).steps(9.0, "9", soften = 0.5).envelope(0.001, 0.0, 0.015)
    }
    // Sino de vento: tubos de metal (parciais 1 : 2,76 : 5,4) tocados ao acaso, em rajadas.
    toy("sinodevento", "Sino de vento", "Wind chimes", 880.0, gain = 0.773, look = 3.0) {
        spoken("Um sino de vento balançando na varanda", "Wind chimes swaying on the porch")
        val tubes = notes(0, 7, 4, 12, 2, 9, 16, 7, 14, 4, 19, 12, 0, 9, 16, 2)
        layer(SINE, 880.0).steps(4.3, "9786978698769867", tubes, jitter = 0.8, chance = 0.6, soften = 0.6).envelope(0.001, 0.0, 2.2)
        layer(SINE, 880.0, 0.8)
            .pan(0.6).steps(3.1, "9786978698769867", tubes, jitter = 0.8, chance = 0.6, soften = 0.5, seed = 86).envelope(0.001, 0.0, 2.4)
        layer(SINE, 2429.0, 0.3)
            .pan(0.6).steps(3.1, "9786978698769867", tubes, jitter = 0.8, chance = 0.6, soften = 0.5, seed = 86).envelope(0.001, 0.0, 0.9)
        layer(SINE, 1174.7, 0.8)
            .pan(-0.6).steps(2.3, "9786978698769867", tubes.reversed(), jitter = 0.8, chance = 0.7, soften = 0.5, seed = 87)
            .envelope(0.001, 0.0, 2.4)
        layer(SINE, 3242.0, 0.25)
            .pan(-0.6).steps(2.3, "9786978698769867", tubes.reversed(), jitter = 0.8, chance = 0.7, soften = 0.5, seed = 87)
            .envelope(0.001, 0.0, 0.8)
        layer(PINK_NOISE, gain = 0.12).bandPass(700.0, 1.0).filterMove(0.3, 0.8, DRIFT).swell(0.5, 0.9)
    }
    // Berimbau: arame com duas notas a um tom de distância, a pedra que faz o arame zunir e o chocalho do caxixi.
    toy("berimbau", "Berimbau", "Berimbau", 150.0, gain = 0.706, sparse = true, look = 2.4) {
        spoken("Um berimbau na roda de capoeira", "A berimbau, the capoeira bow")
        val tones = notes(0, 0, 0, 0, 2, 0, 0, 0, 0, 0, 0, 0, 2, 0, 2, 0)
        fun LayerBuilder.strike(seed: Int = 88) = steps(7.6, "9...8...9.7.8.7.", tones, jitter = 0.03, soften = 0.1, seed = seed)
        layer(SAW_UP, 150.0).lowPass(900.0).strike().envelope(0.001, 0.01, 0.8).filterPunch(1.8, 0.08)
        layer(SAW_UP, 150.0, 0.7).bandPass(1500.0, 4.0).strike().envelope(0.001, 0.0, 0.6).filterMove(1.9, 0.6)
        layer(SINE, 150.0, 0.7).strike().envelope(0.002, 0.02, 0.9)
        layer(SAW_UP, 159.0, 0.5)
            .bandPass(2200.0, 2.0).steps(7.6, "..99..........9.", jitter = 0.03, soften = 0.2, seed = 88).envelope(0.001, 0.02, 0.09)
        layer(WHITE_NOISE, gain = 0.35)
            .bandPass(4300.0, 1.2).steps(7.6, "9.558.559.7.8.5.", jitter = 0.03, seed = 88).envelope(0.012, 0.005, 0.06)
    }
    // Cuíca: a vareta esfregada faz a voz do tambor escorregar entre 350 e 800 Hz, em ritmo de samba.
    toy("cuica", "Cuíca", "Cuica drum", 430.0, gain = 0.653, sparse = true) {
        spoken("Uma cuíca chorando no samba", "A cuica squeaking a samba")
        fun LayerBuilder.rub() = steps(
            8.4, "9.99.9.8.99.99.7", notes(0, 0, 8, 9, 0, 0, 0, 8, 0, -2, 7, 0, 8, 10, 0, 1),
            detune = 0.8, soften = 0.2, seed = 89, glide = 0.6,
        ).envelope(0.012, 0.06, 0.07).drop(-4.0, 0.03)
        layer(TRIANGLE, 430.0).rub()
        layer(SAW_UP, 430.0, 0.6).bandPass(1000.0, 1.5).rub()
        layer(SAW_UP, 215.0, 0.3).bandPass(700.0, 2.0).rub()
        layer(PINK_NOISE, gain = 0.2).bandPass(1500.0, 1.5).rub()
        layer(SINE, 68.0, 0.8).drive(0.6).steps(4.2, "4.9.", soften = 0.1).envelope(0.003, 0.03, 0.4).drop(6.0, 0.03)
    }
    // Batucada: surdo no segundo tempo, caixa em semicolcheias, tamborim, chocalho e agogô.
    toy("batucada", "Batucada", "Samba drums", 62.0, gain = 2.35) {
        spoken("Uma batucada de carnaval", "Carnival samba drums")
        layer(SINE, 62.0)
            .drive(0.8).steps(8.4, "5...9..44...9...", notes(5, 0, 0, 0, 0, 0, 0, 5, 5), soften = 0.1).envelope(0.003, 0.04, 0.45)
            .drop(8.0, 0.03)
        layer(PINK_NOISE, gain = 0.6)
            .bandPass(1900.0, 0.8).drive(0.5).steps(8.4, "9447944794479474", soften = 0.2).envelope(0.001, 0.002, 0.07).follow(0.4)
        layer(SINE, 210.0, 0.5)
            .drive(0.5).steps(8.4, "9447944794479474", soften = 0.2).envelope(0.001, 0.0, 0.06).drop(5.0, 0.01).follow(0.4)
        layer(SINE, 760.0, 0.6)
            .pan(0.5).steps(8.4, "9.9.99.9.9.99.9.", soften = 0.15).envelope(0.001, 0.002, 0.06).drop(4.0, 0.008).follow(0.4)
        layer(PINK_NOISE, gain = 0.5)
            .pan(-0.5).bandPass(4500.0, 1.0).steps(8.4, "8585", soften = 0.2).envelope(0.015, 0.0, 0.05).follow(0.4)
        layer(SINE, 920.0, 0.35)
            .pan(-0.4).steps(8.4, "9..9.9..9.99..9.", notes(0, 0, 0, 5, 0, 5, 0, 0, 0, 0, 5, 5, 0, 0, 0)).envelope(0.001, 0.0, 0.2)
            .follow(0.4)
        layer(SINE, 2510.0, 0.12)
            .pan(-0.4).steps(8.4, "9..9.9..9.99..9.", notes(0, 0, 0, 5, 0, 5, 0, 0, 0, 0, 5, 5, 0, 0, 0)).envelope(0.001, 0.0, 0.1)
            .follow(0.4)
        layer(PULSE, 124.0, 0.25).width(0.2).lowPass(700.0).steps(8.4, "....9.......9...").envelope(0.002, 0.0, 0.1)
    }
    // Didgeridoo: lábios vibrando a 70 Hz em um tubo comprido; a boca do músico move as ressonâncias em ritmo.
    toy("didgeridoo", "Didgeridoo", "Didgeridoo", 70.0, gain = 0.878) {
        spoken("Um didgeridoo australiano: uôôn-uôn", "An Australian didgeridoo: wah-ooh-wow")
        layer(PULSE, 70.0).width(0.2).lowPass(260.0, 1.5).drive(0.7).wander(0.9, 0.3).swell(2.6, 0.35)
        layer(SAW_UP, 70.0, 0.9).bandPass(620.0, 5.0).drive(0.5).wander(0.9, 0.3).filterMove(1.3, 0.9)
        layer(SAW_UP, 70.0, 0.7).bandPass(1500.0, 7.0).drive(0.5).wander(0.9, 0.3).filterMove(2.6, 0.7)
        layer(SAW_UP, 70.0, 0.35).bandPass(1100.0, 6.0).wander(0.9, 0.3).filterMove(0.65, 1.0)
        layer(PINK_NOISE, gain = 0.15).bandPass(900.0, 1.0).tremolo(1.3, 0.8)
        layer(SAW_UP, 210.0, 0.4).bandPass(1000.0, 2.0).steps(2.6, ".....9..").envelope(0.03, 0.12, 0.1).drop(8.0, 0.08)
    }
    // Taça cantando: dedo molhado na borda; tom quase puro com batimento lento e um roçar de leve.
    toy("taca", "Taça cantando", "Singing glass", 740.0, gain = 0.415, look = 4.0) {
        spoken("Um dedo molhado fazendo a taça cantar", "A wet finger making a glass sing")
        layer(SINE, 740.0).tremolo(1.9, 0.35).swell(0.35, 0.5).wander(0.8, 0.08)
        layer(SINE, 742.1, 0.6).pan(0.5).swell(0.27, 0.6).wander(0.6, 0.08)
        layer(SINE, 1702.0, 0.22).tremolo(3.8, 0.4).swell(0.5, 0.8)
        layer(SINE, 1110.0, 0.4).pan(-0.6).steps(0.21, "9", delay = 2.0).envelope(1.5, 1.0, 3.0).tremolo(2.3, 0.4)
        layer(PINK_NOISE, gain = 0.1).bandPass(2900.0, 2.0).tremolo(1.9, 0.8)
    }
}
