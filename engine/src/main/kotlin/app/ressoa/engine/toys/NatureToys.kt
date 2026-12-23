package app.ressoa.engine.toys

import app.ressoa.engine.LfoShape.DRIFT
import app.ressoa.engine.LfoShape.STEPS
import app.ressoa.engine.WaveKind.BROWN_NOISE
import app.ressoa.engine.WaveKind.PINK_NOISE
import app.ressoa.engine.WaveKind.SINE
import app.ressoa.engine.WaveKind.WHITE_NOISE

/** Água, ar e fogo. */
internal val natureToys = toys(ToyGroup.NATURE) {
    // Chuva: chiado fino e contínuo mais pingos soltos; cada pingo na poça prende uma bolha, que soa subindo de altura.
    toy("chuva", "Chuva", "Rain", 1400.0, gain = 3.0) {
        spoken("Chuva caindo no telhado", "Rain falling on the roof")
        layer(PINK_NOISE, gain = 0.8).bandPass(1900.0, 0.45).swell(0.5, 0.25)
        layer(PINK_NOISE, gain = 0.4).bandPass(420.0, 0.8).swell(0.7, 0.3)
        layer(WHITE_NOISE, gain = 0.9)
            .bandPass(2600.0, 3.0).makeup(2.0).steps(47.0, "9", jitter = 0.9, chance = 0.7, soften = 0.9).envelope(0.001, 0.0, 0.018)
        layer(WHITE_NOISE, gain = 0.8)
            .bandPass(1500.0, 4.0).pan(-0.5).steps(29.0, "9", jitter = 0.9, chance = 0.6, soften = 0.9).envelope(0.001, 0.0, 0.03)
        layer(SINE, 1400.0, 0.5)
            .pan(0.5).steps(17.0, "9", jitter = 0.9, chance = 0.6, detune = 9.0, soften = 0.8).envelope(0.002, 0.0, 0.05).drop(-4.0, 0.03)
        layer(SINE, 800.0, 0.5)
            .pan(-0.4).steps(9.0, "9", jitter = 0.9, chance = 0.6, detune = 7.0, soften = 0.8).envelope(0.002, 0.0, 0.07).drop(-4.0, 0.04)
    }
    // Vento uivando nas frestas: ruído em faixas estreitas que passeiam entre 300 e 1200 Hz e mudam de força.
    toy("vento", "Vento", "Wind", 520.0, gain = 3.28, look = 5.0) {
        spoken("O vento uivando lá fora", "The wind howling outside")
        layer(WHITE_NOISE).bandPass(520.0, 11.0).makeup(9.0).filterMove(0.6, 1.3, DRIFT).swell(0.6, 0.8)
        layer(WHITE_NOISE, gain = 0.7).bandPass(860.0, 13.0).makeup(9.0).pan(0.6).filterMove(0.47, 1.1, DRIFT).swell(0.71, 0.9)
        layer(PINK_NOISE, gain = 0.25).pan(-0.6).bandPass(380.0, 1.0).swell(0.5, 0.7)
        layer(BROWN_NOISE, gain = 0.1).lowPass(200.0).drive(0.5).swell(0.7, 0.8)
        layer(PINK_NOISE, gain = 0.3).bandPass(2300.0, 0.7).swell(0.33, 0.95)
    }
    // Ondas na praia: a cada 7 s a água cresce, quebra com estrondo e volta chiando na areia.
    toy("mar", "Mar", "Sea waves", 420.0, gain = 2.38, look = 8.0) {
        spoken("As ondas do mar quebrando na praia", "Waves breaking on the beach")
        fun LayerBuilder.wave(delay: Double) = steps(0.145, "9", jitter = 0.15, soften = 0.2, seed = 70, delay = delay)
        layer(PINK_NOISE).bandPass(420.0, 0.6).makeup(1.8).wave(0.0).envelope(1.7, 0.4, 5.0).filterPunch(-0.8, 1.2)
        layer(PINK_NOISE).bandPass(1500.0, 0.6).makeup(1.8).wave(1.2).envelope(0.7, 0.4, 5.5)
        layer(WHITE_NOISE, gain = 0.8).bandPass(2900.0, 0.7).wave(1.9).envelope(1.2, 0.8, 5.0)
        layer(BROWN_NOISE, gain = 0.25).lowPass(150.0).drive(0.8).wave(1.2).envelope(0.25, 0.2, 2.8)
        layer(PINK_NOISE, gain = 0.35).bandPass(700.0, 0.6).swell(0.23, 0.8)
        layer(PINK_NOISE, gain = 0.5).pan(-0.7).bandPass(700.0, 0.6).steps(0.11, "9", jitter = 0.2, delay = 3.5).envelope(2.2, 0.5, 5.0)
    }
    // Fogueira: estalos secos sorteados, chiado baixo e o sopro da chama.
    toy("fogueira", "Fogueira", "Campfire", 1900.0, gain = 7.24, look = 1.6) {
        spoken("Uma fogueira estalando", "A crackling campfire")
        layer(WHITE_NOISE)
            .bandPass(1900.0, 2.0).makeup(1.0).drive(1.0).steps(14.0, "9", jitter = 0.95, chance = 0.45, soften = 0.95)
            .envelope(0.001, 0.0, 0.014)
        layer(WHITE_NOISE, gain = 0.8)
            .bandPass(3400.0, 2.5).makeup(1.0).drive(0.9).pan(0.5).steps(31.0, "9", jitter = 0.95, chance = 0.5, soften = 0.95)
            .envelope(0.001, 0.0, 0.009)
        layer(PINK_NOISE)
            .bandPass(800.0, 2.0).makeup(1.0).drive(0.8).pan(-0.4).steps(4.0, "9", jitter = 0.95, chance = 0.5, soften = 0.8)
            .envelope(0.001, 0.002, 0.035)
        layer(BROWN_NOISE, gain = 0.12).lowPass(240.0).drive(0.4).tremolo(7.0, 0.5, STEPS).swell(1.7, 0.5)
        layer(PINK_NOISE, gain = 0.34).bandPass(1300.0, 0.5).swell(2.3, 0.7)
    }
    // Riacho: centenas de bolhas por minuto, cada uma um toque curto entre 400 e 2500 Hz que sobe de altura.
    toy("riacho", "Riacho", "Stream", 700.0, gain = 1.53, look = 1.6) {
        spoken("Um riacho correndo entre as pedras", "A stream running over the stones")
        layer(SINE, 700.0)
            .steps(21.0, "9", jitter = 0.9, chance = 0.7, detune = 7.0, soften = 0.8).envelope(0.004, 0.0, 0.085).drop(-3.5, 0.05)
        layer(SINE, 1150.0, 0.7)
            .pan(0.5).steps(27.0, "9", jitter = 0.9, chance = 0.7, detune = 7.0, soften = 0.8).envelope(0.003, 0.0, 0.055)
            .drop(-3.5, 0.035)
        layer(SINE, 480.0, 0.9)
            .pan(-0.5).steps(13.0, "9", jitter = 0.9, chance = 0.7, detune = 5.0, soften = 0.7).envelope(0.005, 0.0, 0.12)
            .drop(-3.5, 0.07)
        layer(SINE, 1900.0, 0.35)
            .pan(-0.2).steps(23.0, "9", jitter = 0.9, chance = 0.6, detune = 6.0, soften = 0.8).envelope(0.002, 0.0, 0.035)
            .drop(-3.0, 0.02)
        layer(PINK_NOISE, gain = 0.35).bandPass(900.0, 0.6).tremolo(11.0, 0.5, DRIFT)
        layer(PINK_NOISE, gain = 0.14).highPass(2200.0).swell(1.3, 0.5)
    }
    // Goteira em uma caverna: cada gota faz um "plic" que sobe de altura e volta em eco dos dois lados.
    toy("goteira", "Goteira", "Dripping tap", 1050.0, gain = 1.17, sparse = true) {
        spoken("Uma goteira pingando: plic, ploc", "A dripping tap: plip, plop")
        fun LayerBuilder.drip(delay: Double) =
            steps(1.6, "98.9", notes(0, -5, 0, 3), jitter = 0.18, detune = 2.5, soften = 0.25, seed = 71, delay = delay)
        layer(SINE, 1050.0).drip(0.0).envelope(0.002, 0.006, 0.13).drop(-8.0, 0.022)
        layer(SINE, 2150.0, 0.2).drip(0.0).envelope(0.001, 0.0, 0.05).drop(-6.0, 0.015)
        layer(PINK_NOISE, gain = 0.25).bandPass(3000.0, 2.0).drip(0.0).envelope(0.001, 0.0, 0.015)
        layer(SINE, 1050.0, 0.32).pan(-0.8).drip(0.17).envelope(0.004, 0.006, 0.2).drop(-8.0, 0.022)
        layer(SINE, 1050.0, 0.18).pan(0.8).drip(0.31).envelope(0.006, 0.006, 0.28).drop(-8.0, 0.022)
        layer(SINE, 1050.0, 0.09).pan(-0.4).drip(0.52).envelope(0.01, 0.006, 0.4).drop(-8.0, 0.022)
    }
    // Bolhas grandes debaixo d'água: "blub", de 200 a 600 Hz, em grupos.
    toy("bolhas", "Bolhas", "Bubbles", 300.0, gain = 1.16, look = 1.6) {
        spoken("Bolhas subindo no aquário: blub, blub", "Bubbles rising in a fish tank: blub, blub")
        layer(SINE, 300.0).steps(7.0, "9998..98", jitter = 0.4, detune = 4.0, soften = 0.4).envelope(0.01, 0.015, 0.1).drop(-10.0, 0.045)
        layer(SINE, 450.0, 0.8)
            .pan(0.5).steps(9.0, "99..989.", jitter = 0.5, detune = 5.0, soften = 0.5).envelope(0.008, 0.01, 0.08).drop(-9.0, 0.035)
        layer(SINE, 210.0, 0.9)
            .pan(-0.4).steps(3.4, "9.98.", jitter = 0.4, detune = 3.0, soften = 0.3).envelope(0.015, 0.02, 0.14).drop(-10.0, 0.06)
        layer(SINE, 820.0, 0.35)
            .steps(15.0, "9", jitter = 0.9, chance = 0.4, detune = 7.0, soften = 0.6).envelope(0.004, 0.0, 0.05).drop(-7.0, 0.025)
        layer(BROWN_NOISE, gain = 0.12).lowPass(420.0).swell(0.8, 0.5)
    }
}
